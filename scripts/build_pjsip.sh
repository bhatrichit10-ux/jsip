#!/usr/bin/env bash
# Builds OpenSSL + PJSIP (arm64-v8a) and the pjsua2 Java bindings, copies them into the app.
set -euxo pipefail
ROOT="$(pwd)"
NDK="${ANDROID_HOME}/ndk/25.2.9519653"
export ANDROID_NDK_ROOT="$NDK"
API=24
PJ_VER=2.14.1
SSL_VER=3.0.15
WORK="$ROOT/build"; mkdir -p "$WORK"; cd "$WORK"
export PATH="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"

# ---- OpenSSL (static) ----
curl -fL "https://github.com/openssl/openssl/releases/download/openssl-$SSL_VER/openssl-$SSL_VER.tar.gz" | tar xz
( cd openssl-$SSL_VER
  ./Configure android-arm64 -D__ANDROID_API__=$API no-shared no-tests \
      --prefix="$WORK/ssl" --openssldir="$WORK/ssl"
  make -j"$(nproc)" build_libs
  make install_dev )

# ---- PJSIP ----
curl -fL "https://github.com/pjsip/pjproject/archive/refs/tags/$PJ_VER.tar.gz" | tar xz
PJ="$WORK/pjproject-$PJ_VER"
cd "$PJ"
cat > pjlib/include/pj/config_site.h <<'CS'
#define PJ_CONFIG_ANDROID 1
#include <pj/config_site_sample.h>
CS
TARGET_ABI=arm64-v8a ./configure-android --use-ndk-cflags --with-ssl="$WORK/ssl"
make dep && make -j"$(nproc)"

# ---- SWIG Java bindings + libpjsua2.so ----
SW="$PJ/pjsip-apps/src/swig"
make -C "$SW" || true
[ -d "$SW/java/android" ] && ( cd "$SW/java/android" && (make || ndk-build || true) ) || true

SO="$(find "$PJ" -name libpjsua2.so | head -1)"
EP="$(find "$PJ" -name Endpoint.java -path '*pjsua2*' | head -1)"
[ -n "$SO" ] && [ -n "$EP" ] || { echo "libpjsua2.so or Java bindings not found - see log above"; exit 1; }

mkdir -p "$ROOT/app/src/main/jniLibs/arm64-v8a" "$ROOT/app/src/main/java/org/pjsip/pjsua2"
cp "$SO" "$ROOT/app/src/main/jniLibs/arm64-v8a/"
cp "$(dirname "$EP")"/*.java "$ROOT/app/src/main/java/org/pjsip/pjsua2/"
CXX="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so"
[ -f "$CXX" ] && cp "$CXX" "$ROOT/app/src/main/jniLibs/arm64-v8a/" || true
echo "PJSIP build done"
