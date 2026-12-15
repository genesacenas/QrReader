# QR Reader

![QR Reader poster](docs/qrreader-poster.png)

An independent QR and barcode reader that can launch or
execute what a code carries. Developed by Bain Amigo.

Scan it. Launch it. Own it.

## Features
- Camera scanning (Camera2, ZXing decode)
- Pick an image file and decode the code inside it
- Classifies the payload: link, APK download, phone,
  email, text message, location, Wi-Fi, authenticator
- One-tap launch: DOWNLOAD APK, OPEN LINK, CALL,
  WRITE EMAIL, SEND TEXT, OPEN MAP, COPY PASSWORD
- Copy and rescan
- No account, no ads, no tracking. Camera and vibrate
  permissions only.

## Download
Latest APK from the Releases page:
https://github.com/genesacenas/QrReader/releases

Install over the old version; the permanent signing key
preserves identity across updates.

## Build
No Gradle. Plain build tools:
`sh build.sh` (aapt2 -> javac -> d8 -> zipalign -> apksigner)
with the Android SDK installed.

## Version history
- v1.3.2 — permanent signing key seated; README and
  release workflow standing.
- v1.3 — first source push; shared-reader crash fix
  (file road gets its own ZXing reader), guarded camera
  listener, crash witness shows the exception message.
- v1.2 — APK download classification and launch.

Old apps got reviews and updated immediately, other
people who use it can access the latest update.
This is the good of open-source: nothing is hidden.
