# Credits and third-party licences

JioSip would not exist without the following projects. Thank you.

## Projects this app is built on

| Project | By | What it gave us | Licence |
|---|---|---|---|
| [JFC-RusTone](https://github.com/JFC-Group/JFC-RusTone) | JFC-Group | Reference implementation of the JioFiber/AirFiber router set-up (provisioning requests, device identity, SIP account settings) | GPL-3.0 |
| [JFC-pjproject](https://github.com/JFC-Group/JFC-pjproject) | JFC-Group | PJSIP fork used for the build; sends the `+sip.instance` format the router expects | GPL-2.0-or-later (as PJSIP) |
| [RusTone](https://github.com/itsyourap/RusTone) | itsyourap | The softphone JFC-RusTone is forked from; the design this app follows | GPL-3.0 |
| [JFC SIP Configuration Tool](https://github.com/JFC-Group/JFC-SIP-Configuration-Tool) | JFC-Group | First worked out how to get SIP credentials from JioFiber/AirFiber routers | see project |
| JioFiber SIP write-ups (JF-Home-Gateway) | itsyourap | Documentation of how the router's Juice server and the SIP flow behave | see project |
| [MicroSIP](https://www.microsip.org) | Oleg Golovanov | Inspiration for a small, fast softphone | GPL-2.0 |

## Libraries

| Library | Use | Licence |
|---|---|---|
| [PJSIP / pjproject](https://www.pjsip.org) (Teluu) | SIP, media and TLS; bundles libsrtp, Speex, iLBC, GSM, G.722.1, WebRTC audio processing | GPL-2.0-or-later |
| [OpenSSL](https://www.openssl.org) | TLS | Apache-2.0 |
| [opencore-amr](https://sourceforge.net/projects/opencore-amr/) | AMR-NB codec and AMR-WB decoder | Apache-2.0 |
| [vo-amrwbenc](https://sourceforge.net/projects/opencore-amr/) (VisualOn) | AMR-WB encoder | Apache-2.0 |
| [Jetpack Compose, Material 3, AndroidX](https://developer.android.com/jetpack) | User interface | Apache-2.0 |
| [Material icons](https://fonts.google.com/icons) | Icons | Apache-2.0 |
| Android SDK/NDK | Build | Apache-2.0 |

The licences of the libraries above are compatible with distributing this app under the GPL-3.0.

## Patents

AMR-NB/AMR-WB (and H.264, if it is ever added) may be covered by patents in some countries. Check what applies to you
before redistributing builds. The Android build also uses your phone's own hardware AMR codecs when they are present.

## Trademarks

Jio, JioFiber, AirFiber and JioJoin are trademarks of their respective owners. JioSip is not affiliated with or endorsed by them.
Names are used only to describe compatibility.
