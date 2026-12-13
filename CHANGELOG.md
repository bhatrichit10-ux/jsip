# Changelog

## 1.0.0-rc1

Release candidate.

- Router set-up: connect to a JioFiber/AirFiber router and get the line's credentials with no OTP (temporary mode), renewed automatically.
- Calls over SIP/TLS with AMR-WB and AMR-NB; mute, speaker and an in-call keypad.
- Material 3 interface: keypad, recents, contacts, and a Settings area for the SIP account and diagnostics.
- Local API (loopback only, token required) for calls and status.
- Background service with notifications, full-screen incoming-call alert, missed-call notices and start at boot.
- Hold, Bluetooth/headset/speaker routing, block list, `tel:` links, first-run set-up.
- Password and API token encrypted with the Android Keystore; router certificate remembered on first use.
- Optional SIP traffic capture for diagnosing problems.
- Experimental, off by default: permanent (OTP) set-up and text messaging. Neither works on the tested router.

Known limits: no IPv6, no video, no call waiting, text messaging refused by the network. See the README.
