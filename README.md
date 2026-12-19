# QR Reader

An independent QR and barcode reader that can launch or
execute what a code carries. Developed by Bain Amigo.

![QR Reader decoding an APK download QR](docs/qrreader-apk-download.jpg)

## Features
- Camera scanning (Camera2, ZXing decode)
- Pick an image file and decode the code inside it
- Reads inverted (white-on-dark) and round-dot styled codes
- Classifies the payload: link, APK download, phone,
  email, text message, location, Wi-Fi, authenticator
- One-tap launch: DOWNLOAD APK, OPEN LINK, CALL,
  WRITE EMAIL, SEND TEXT, OPEN MAP, COPY PASSWORD
- Copy and rescan
- No account, no ads, no tracking. Camera and vibrate
  permissions only.

## Download
Latest APK from the Releases page. Install over the old
version; settings and identity are preserved by the
permanent signing key.

## Build
No Gradle. Plain build tools:
`sh build.sh` (aapt2 -> javac -> d8 -> zipalign -> apksigner)
with the Android SDK installed.

## Version history
- v1.3.3 — reads styled codes: light-on-dark (inverted),
  round-dot modules, circular finder eyes, worn centre.
  Camera tries both polarities plus a softened pass; the
  image-file road also tries other scales and regions.
- v1.3 — first source push; shared-reader crash fix
  (file road gets its own ZXing reader), guarded camera
  listener, crash witness shows the exception message.
- v1.2 — APK download classification and launch.
