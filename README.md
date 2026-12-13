<p align="center"><img src="docs/logo.svg" width="112" alt="JSIP logo"></p>
<h1 align="center">JSIP</h1>
<p align="center">Your landline, on Android. An independent open-source SIP client.</p>
<p align="center"><a href="https://github.com/bhatrichit10-ux/jsip/actions/workflows/build.yml"><img alt="Build" src="https://github.com/bhatrichit10-ux/jsip/actions/workflows/build.yml/badge.svg"></a> <a href="../../releases"><img alt="Release" src="https://img.shields.io/github/v/release/bhatrichit10-ux/jsip?include_prereleases"></a> <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a></p>
<p align="center"><a href="../../releases">Download APK</a> · <a href="#set-up">Setup</a> · <a href="#local-api">API</a> · <a href="CONTRIBUTING.md">Contribute</a></p>

Compatible with supported JioFiber / AirFiber voice lines. Android 7.0+, ARM64.

> **Unofficial project.** JSIP is an independent community project. It is not made, endorsed or supported by
> Reliance Jio. JioFiber and AirFiber are trademarks of their owners, used here only to say which routers it works with.
> It uses the same local router interface the official apps use, on your own line. Use it at your own risk; it may not
> be covered by your service terms.

## Features

- **Set-up from your router.** Connect to the router's Wi-Fi, tap *Connect to router*, done. No OTP in the default mode.
- **Calls** over SIP/TLS with **AMR-WB, AMR-NB**, G.711 and other codecs; mute, speaker, and an in-call **keypad** for phone menus.
- **Phone-style interface** (Material 3): keypad, recents, and calling straight from your phone's contacts. SIP settings live in *Settings*.
- **Local API** for automation: start calls and read status from Termux, Tasker or your own apps (listens on `127.0.0.1` only, token required).
- **Runs in the background** with a small notification: stays registered, rings with a full-screen call alert, shows missed calls, and can start at boot.
- Hold, mute, **Bluetooth / headset / speaker routing**, a **block list**, and `tel:` links open the keypad.
- Registers automatically, and asks the router for fresh credentials if the old ones are rejected.
- Material 3 design with dynamic colour, spring feedback, expressive-style loading animations and a first-run setup guide.

## Requirements

- Android 7.0 or newer, 64-bit ARM (`arm64-v8a`).
- A JioFiber or AirFiber router **with the voice line enabled**, and the phone on that router's Wi-Fi.
- Tested on one JioFiber router running Juice firmware `JUICEJFV-2.2`. Other routers may behave differently.

## Install

1. Download the latest APK from the [Releases](../../releases) page.
2. Allow installing apps from your browser or file manager, and open the APK.
3. Open JSIP and allow the microphone (and contacts, if you want to call from them).

## Set up

1. Join your JioFiber router's Wi-Fi.
2. Open **Settings → JioFiber router**. Leave the mode on **Temporary (no OTP)** and tap **Connect to router**.
3. The status at the top of the app turns **Online** when the line is registered.

Leave the **Device name** as it is. The router ties your credentials to it (details below).

## Using it

- **Keypad** to dial. A 10-digit number gets `+91` added in front (change this under *Settings → Dialing*).
- **Recents** lists calls; tap to call back. **Contacts** calls from your phone's address book.
- During a call: **Mute**, **Speaker**, and **Keypad** to send tones to phone menus.

## Local API

Turn it on under **Settings → Local API** and copy the token. It listens on `http://127.0.0.1:<port>` (default 8765) and is
only reachable from the phone itself. Send the token as `Authorization: Bearer <token>`.

| Request | What it does |
|---|---|
| `GET /status` | Registration state and call state |
| `POST /call` with `{"to":"+91..."}` | Starts a call |
| `POST /hangup` | Ends the current call |
| `GET /messages` | Recent text messages (experimental) |
| `POST /sms` with `{"to":"...","text":"..."}` | Sends a SIP text message (experimental, **currently refused by JioFiber**) |

```
curl -H 'Authorization: Bearer TOKEN' -d '{"to":"+911234567890"}' http://127.0.0.1:8765/call
```

The API runs while the app (or its background service) is running.

## Known limitations

- **Text messages do not work.** The network only accepts the carrier SMS format (`application/vnd.3gpp.sms`), a binary format
  this app cannot send. The Messages tab is hidden behind *Settings → Experimental features*.
- **Permanent (OTP) mode is experimental** and is refused by routers that trust your network automatically, including the one it was tested on. Use Temporary mode.
- No IPv6, no video calls, no call waiting or conferencing (a second incoming call is rejected as busy).
- Incoming calls, hold and Bluetooth routing are implemented but have had little testing.
- Some short codes and service numbers may be refused by the network from a landline.

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| `Registration failed: 403` after changing the device name | The router ties the password to the device name. Reconnect to the router after any change, or use the name `localhost`. |
| `Registration failed: 503 connection abort` | The connection to the router dropped. The app retries on its own; tap *Register again* if it does not. |
| *No JioFiber router found* | The phone is not on the router's Wi-Fi, or Private DNS / a VPN is blocking local addresses. |
| Call fails with `403 Forbidden` | The network refused that number from your line. |
| `404`/`484` on a call | Number format. Try the full `+91...` form. |

For anything else, switch on **Settings → Diagnostics → Capture SIP traffic**, reopen the app, reproduce the problem, and copy the log.
It contains your phone number, so mask it before sharing.

## How it works

1. The router has a small provisioning server on port 8443. Asking it for credentials as an `eth` device with no `op_type`
   returns the line's SIP login (a "temporary" registration, renewed by the app).
2. The router identifies a device by a name. The app turns that name into a pseudo-MAC address, and the SIP registration announces
   the matching `+sip.instance`. A password issued for one name is refused for another.
3. The app registers over SIP/TLS through the router's own SIP proxy (port 5068), using PJSIP.

The build uses [JFC-pjproject](https://github.com/JFC-Group/JFC-pjproject), a PJSIP fork that sends the `+sip.instance` format the router expects.

## Building from source

Builds run in GitHub Actions; no local Android Studio is needed.

1. Fork or clone the repository and push it to GitHub.
2. *(Optional, for updates that install over each other.)* Create one signing key and store it as repository secrets:

   ```
   keytool -genkeypair -keystore jiosip.keystore -alias jiosip -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 jiosip.keystore        # paste into the secret KEYSTORE_B64
   # secret KEY_PASS = the password you chose (store and key password must match)
   ```

   Without the secrets development builds still work with a debug key; automatic publishing is skipped. The application ID is `com.richit.jsip`.
3. Open **Actions → Build → Run workflow**. The first run builds OpenSSL, the AMR libraries and PJSIP (about 20-30 minutes); later runs reuse the cache.
4. Download the `JSIP-apk` artifact.

**Releasing:** successful pushes to `main` publish signed pre-releases when signing secrets are configured. A `v*` tag publishes a stable release. Releases include APK, SHA-256 checksum and generated release notes. Development branches only upload artifacts. Verify downloaded files with `sha256sum -c SHA256SUMS`.

Local builds: `./gradlew assembleDebug`; run unit tests with `./gradlew testDebugUnitTest` after building the native dependencies. The wrapper pins Gradle 8.11.1.

## Security and privacy notes

- The SIP password and API token are encrypted with a key in the Android Keystore, and backups are off. Root access to the phone can still reach them.
- The router's HTTPS certificate is remembered the first time and refused if it later changes. The SIP connection to the router's proxy does not verify its (self-signed) certificate, so a hostile device on your LAN could impersonate it.
- The local API listens on loopback only and needs a token, but any app that knows the token can place calls.
- The app collects nothing and has no analytics. The only network traffic goes to your router.

## Credits

JSIP stands on the work of others. See [CREDITS.md](CREDITS.md) for the full list and licences. In particular:

- **[JFC-RusTone](https://github.com/JFC-Group/JFC-RusTone)** (JFC-Group), a desktop SIP softphone for JioFiber/AirFiber. Its source showed how the router's provisioning works, and its PJSIP fork makes the registration work.
- **[RusTone](https://github.com/itsyourap/RusTone)** by **itsyourap**, which JFC-RusTone is forked from, and the JioFiber SIP write-ups from the same author.
- The **[JFC SIP Configuration Tool](https://github.com/JFC-Group/JFC-SIP-Configuration-Tool)**, which first worked out how to get SIP credentials from these routers.
- **[PJSIP](https://www.pjsip.org)** by Teluu, **OpenSSL**, and **opencore-amr / vo-amrwbenc** for the AMR codecs.

## License

JSIP is free software under the [GNU General Public License v3.0](LICENSE). It links PJSIP, which is GPL-licensed, so
the whole app is distributed under the GPL and its source must stay available. The audio codecs carry their own licences,
and AMR (and H.264, if ever added) may be subject to patents in some countries; check what applies to you before redistributing builds.
