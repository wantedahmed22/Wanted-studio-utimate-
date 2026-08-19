# WANTED STUDIOS ULTIMATE

Android video editor project with a Flask + FFmpeg rendering backend.

## Main folders
- `app/` — Android application
- `backend/` — Flask API and FFmpeg renderer
- `.github/workflows/` — automated Android/backend checks

## How the app connects
The app creates a project, uploads selected clips/music/reference, asks the backend to render, then downloads the finished MP4 into `Movies/WANTED STUDIOS ULTIMATE` on the phone.

The Backend URL can be changed inside the app.

### Common URLs
- Android emulator to local computer: `http://10.0.2.2:8080/`
- Physical phone on same Wi-Fi: `http://YOUR_COMPUTER_LAN_IP:8080/`
- Cloud deployment: use the provider's `https://...` URL

## GitHub Actions
The APK workflow uses Gradle 8.10.2 and Java 17. You can optionally set a repository variable named `WANTED_BACKEND_URL` to bake a deployed backend URL into the APK. If it is not set, the emulator URL is used as the default.

## Important
The rendering engine is a practical baseline editor, not a full computer-vision AI editor. Features such as advanced beat detection, tracking, masks and true reference-video style extraction still need dedicated algorithms/models if you want production-level behavior.


## App icon
The WANTED STUDIOS ULTIMATE launcher icon is included in the Android resources and is configured in `AndroidManifest.xml`.
