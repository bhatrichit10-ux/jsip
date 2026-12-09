# JioSip
Minimal PJSIP-based Android SIP client with configurable +sip.instance, Contact params and extra REGISTER headers.

1. Upload this folder to a new GitHub repo (keep the `.github/workflows/build.yml` path).
2. Actions tab -> "Build APK" -> Run workflow (also runs on every push).
3. When it finishes, download `JioSip-apk` from the run page, unzip, install the APK.

First run builds OpenSSL + PJSIP (~15-30 min); later runs reuse the cache.
Phone must be on the Jio router's Wi-Fi when using the 192.168.29.1:5068 proxy.

## Router setup (JioJoin-style)
Open the app on the JioFiber Wi-Fi -> "1. Connect to router" -> enter the SMS OTP -> "2. Verify OTP".
The app fetches the SIP credentials from the router and registers automatically.
