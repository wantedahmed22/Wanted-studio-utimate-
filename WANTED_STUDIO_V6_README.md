# WANTED STUDIOS ULTIMATES ULTIMATE

WANTED STUDIOS ULTIMATES ULTIMATE is the combined Android + FFmpeg backend source project.

## Implemented backend endpoints

- `GET /health`
- `POST /project`
- `GET /project/<id>`
- `POST /upload/<id>` with `kind=clip|music|reference`
- `POST /clone-edit/<id>`
- `POST /render/<id>` with `480p`, `720p`, or `1080p`
- `GET /output/<file>.mp4`

## Pipeline

Clips + optional music + optional reference edit
→ project
→ smart segment selection
→ style recipe
→ beat-aware edit metadata
→ FFmpeg normalization/enhancement
→ concatenation
→ audio mix
→ MP4 export.

## Style Cloner

A reference edit is treated as an editing-style guide. The backend stores pacing/beat-sync/style metadata and renders using the user's own clips. It does not copy the reference video's frames, audio or watermark.

## Run backend

Docker:
`docker build -t wanted-studio-v6 backend`
`docker run --rm -p 8080:8080 wanted-studio-v6`

Or install FFmpeg and Python dependencies, then run `python backend/app.py`.

## Note

The V6 backend is runnable and provides the actual rendering pipeline. Advanced computer-vision models for semantic "best moment" scoring and highly faithful reference-effect reconstruction can be plugged into `smart_segments()` and the style-recipe stage later.
