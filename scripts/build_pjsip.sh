#!/usr/bin/env bash
# Builds opencore-amr + vo-amrwbenc + OpenSSL + JFC-pjproject (arm64-v8a) and the pjsua2 Java bindings.
set -euxo pipefail
ROOT="$(pwd)"
NDK="${ANDROID_HOME}/ndk/25.2.9519653"
export ANDROID_NDK_ROOT="$NDK"
API=24
SSL_VER=3.0.15
AMR_VER=0.1.6
VOAMR_VER=0.1.3
WORK="$ROOT/build"; mkdir -p "$WORK"; cd "$WORK"
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
export PATH="$BIN:$PATH"

# ---- OpenSSL (static) ----
curl -fL "https://github.com/openssl/openssl/releases/download/openssl-$SSL_VER/openssl-$SSL_VER.tar.gz" | tar xz
( cd openssl-$SSL_VER
  ./Configure android-arm64 -D__ANDROID_API__=$API no-shared no-tests \
      --prefix="$WORK/ssl" --openssldir="$WORK/ssl"
  make -j"$(nproc)" build_libs
  make install_dev )

# ---- AMR-NB/WB codecs (static) ----
AMR="$WORK/amr"; mkdir -p "$AMR"
for pkg in "opencore-amr-$AMR_VER" "vo-amrwbenc-$VOAMR_VER"; do
  curl -fL "https://downloads.sourceforge.net/opencore-amr/$pkg.tar.gz" | tar xz
  ( cd "$pkg"
    CC="aarch64-linux-android$API-clang" CXX="aarch64-linux-android$API-clang++" \
    AR=llvm-ar RANLIB=llvm-ranlib CFLAGS="-O2 -fPIC" CXXFLAGS="-O2 -fPIC" \
    ./configure --host=aarch64-linux-android --prefix="$AMR" --disable-shared --enable-static
    make -j"$(nproc)"
    make install )
done

# ---- JFC-pjproject (pjproject + the router's +sip.instance patch) ----
git clone --depth 1 --branch jfc-rustone-2.17 https://github.com/JFC-Group/JFC-pjproject.git pjproject
PJ="$WORK/pjproject"
cd "$PJ"
cat > pjlib/include/pj/config_site.h <<'CS'
#define PJ_CONFIG_ANDROID 1
#include <pj/config_site_sample.h>
#define PJMEDIA_HAS_OPENCORE_AMRNB_CODEC 1
#define PJMEDIA_HAS_OPENCORE_AMRWB_CODEC 1
/* Release build: pjlib's assert() would abort the app on harmless NULL checks. */
#ifndef NDEBUG
#define NDEBUG 1
#endif
CS
TARGET_ABI=arm64-v8a ./configure-android --use-ndk-cflags --with-ssl="$WORK/ssl" \
    --with-opencore-amr="$AMR" --with-opencore-amrwbenc="$AMR"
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
CXXLIB="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so"
[ -f "$CXXLIB" ] && cp "$CXXLIB" "$ROOT/app/src/main/jniLibs/arm64-v8a/" || true
echo "PJSIP build done"
