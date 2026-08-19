# Build WANTED STUDIOS ULTIMATE V4

The Android project can be built with GitHub Actions.

1. Upload this project to a GitHub repository.
2. Open **Actions**.
3. Run **Build WANTED STUDIOS ULTIMATE APK**.
4. Download the `wanted-studio-debug-apk` artifact.

## Backend requirement
The APK's AI render buttons call the backend. Deploy `backend/` to a server that has FFmpeg. The included `backend/Dockerfile` installs FFmpeg automatically.

For an emulator, the app defaults to `http://10.0.2.2:8000/`. For a real phone, change `BACKEND_URL` in `app/build.gradle.kts` to your deployed backend URL and rebuild. Use HTTPS for production.

## Rendering endpoints
- `POST /render` — beat-aware edit from clips + music.
- `POST /clone-edit` — analyzes a reference edit and applies its structural pacing to new clips, with optional enhancement.
- `POST /analyze` — returns music beats and a reference style fingerprint.
- `POST /suggest` — returns timeline suggestions.
