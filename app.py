import json
import math
import os
import re
import subprocess
import uuid
from pathlib import Path

from flask import Flask, jsonify, request, send_file
from flask_cors import CORS

app = Flask(__name__)
CORS(app)

ROOT = Path(__file__).resolve().parent
DATA = ROOT / "data"
UPLOADS = DATA / "uploads"
PROJECTS = DATA / "projects"
OUTPUTS = DATA / "outputs"
for folder in (UPLOADS, PROJECTS, OUTPUTS):
    folder.mkdir(parents=True, exist_ok=True)


def safe_name(name: str) -> str:
    original = Path(name or "upload.bin").name
    cleaned = re.sub(r"[^A-Za-z0-9._-]+", "_", original).strip("._")
    return cleaned or "upload.bin"


def project_path(pid: str) -> Path:
    if not re.fullmatch(r"[A-Za-z0-9_-]{1,80}", pid):
        raise ValueError("invalid project id")
    return PROJECTS / f"{pid}.json"


def load_project(pid: str):
    path = project_path(pid)
    if not path.exists():
        return None, path
    return json.loads(path.read_text(encoding="utf-8")), path


def save_upload(file_storage):
    if not file_storage or not file_storage.filename:
        raise ValueError("missing file")
    path = UPLOADS / f"{uuid.uuid4().hex}_{safe_name(file_storage.filename)}"
    file_storage.save(path)
    return path


def ffprobe_duration(path: Path) -> float:
    try:
        result = subprocess.run(
            ["ffprobe", "-v", "error", "-show_entries", "format=duration",
             "-of", "default=noprint_wrappers=1:nokey=1", str(path)],
            check=True, capture_output=True, text=True
        )
        return max(0.0, float(result.stdout.strip()))
    except Exception:
        return 0.0


def run_ffmpeg(cmd):
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        detail = (result.stderr or result.stdout or "FFmpeg failed").strip()
        raise RuntimeError(detail[-1200:])


def smart_segments(video_paths, target=6.0):
    segments = []
    for video_path in video_paths:
        duration = ffprobe_duration(video_path)
        if duration <= 0:
            continue
        if duration <= target:
            segments.append((video_path, 0.0, duration))
            continue
        count = max(1, min(5, math.ceil(duration / 8)))
        span = min(target, duration)
        for index in range(count):
            start = max(0.0, min(duration - span, (duration - span) * index / max(1, count - 1)))
            segments.append((video_path, start, span))
    return segments


def render(project, clips, music=None, width=1280, height=720):
    pid = project["id"]
    temp = OUTPUTS / f"{pid}_parts"
    temp.mkdir(parents=True, exist_ok=True)
    parts = []

    for index, (video_path, start, duration) in enumerate(smart_segments(clips)):
        part = temp / f"part_{index:03d}.mp4"
        video_filter = (
            f"scale={width}:{height}:force_original_aspect_ratio=decrease,"
            f"pad={width}:{height}:(ow-iw)/2:(oh-ih)/2,format=yuv420p,"
            "eq=contrast=1.03:saturation=1.04:brightness=0.01,"
            "unsharp=5:5:0.35:5:5:0"
        )
        run_ffmpeg([
            "ffmpeg", "-y", "-ss", str(start), "-i", str(video_path), "-t", str(duration),
            "-vf", video_filter, "-r", "30", "-an", "-c:v", "libx264", "-preset", "veryfast",
            "-crf", "22", "-movflags", "+faststart", str(part)
        ])
        parts.append(part)

    if not parts:
        raise RuntimeError("No usable video clips were supplied. Make sure the videos are valid.")

    concat = temp / "concat.txt"
    lines = []
    for part in parts:
        escaped = part.as_posix().replace("'", "'\\''")
        lines.append(f"file '{escaped}'\n")
    concat.write_text("".join(lines), encoding="utf-8")

    output = OUTPUTS / f"{pid}.mp4"
    cmd = ["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", str(concat)]
    if music:
        cmd += [
            "-stream_loop", "-1", "-i", str(music),
            "-filter_complex", "[1:a]volume=0.85[a]",
            "-map", "0:v:0", "-map", "[a]", "-shortest"
        ]
    else:
        cmd += ["-map", "0:v:0"]
    cmd += ["-c:v", "libx264", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", str(output)]
    run_ffmpeg(cmd)
    return output


@app.get("/health")
def health():
    ffmpeg_ok = subprocess.run(["ffmpeg", "-version"], capture_output=True).returncode == 0
    return jsonify({"ok": True, "app": "WANTED STUDIOS ULTIMATES ULTIMATE", "ffmpeg": ffmpeg_ok})


@app.post("/project")
def create_project():
    body = request.get_json(silent=True) or {}
    pid = uuid.uuid4().hex
    data = {
        "id": pid,
        "name": body.get("name", "Untitled Project"),
        "clips": [], "music": None, "reference": None,
        "style": "Cinematic", "enhance": True, "resolution": "720p",
        "history": [], "redo": []
    }
    path = project_path(pid)
    path.write_text(json.dumps(data, indent=2), encoding="utf-8")
    return jsonify(data)


@app.get("/project/<pid>")
def get_project(pid):
    try:
        project, _ = load_project(pid)
    except ValueError:
        return jsonify({"error": "invalid project id"}), 400
    if project is None:
        return jsonify({"error": "project not found"}), 404
    return jsonify(project)


@app.post("/upload/<pid>")
def upload(pid):
    try:
        project, path = load_project(pid)
    except ValueError:
        return jsonify({"error": "invalid project id"}), 400
    if project is None:
        return jsonify({"error": "project not found"}), 404

    kind = request.form.get("kind", "clip")
    if kind not in {"clip", "music", "reference"}:
        return jsonify({"error": "kind must be clip, music, or reference"}), 400
    files = request.files.getlist("file")
    if not files:
        return jsonify({"error": "no files supplied"}), 400

    saved = []
    for file in files:
        dest = save_upload(file)
        saved.append(str(dest))
        if kind == "clip":
            project["clips"].append(str(dest))
        elif kind == "music":
            project["music"] = str(dest)
        else:
            project["reference"] = str(dest)

    project["history"].append({"action": "upload", "kind": kind, "count": len(saved)})
    project["redo"] = []
    path.write_text(json.dumps(project, indent=2), encoding="utf-8")
    return jsonify({"project": project, "files": saved})


@app.post("/clone-edit/<pid>")
def clone_edit(pid):
    try:
        project, path = load_project(pid)
    except ValueError:
        return jsonify({"error": "invalid project id"}), 400
    if project is None:
        return jsonify({"error": "project not found"}), 404
    if not project["clips"]:
        return jsonify({"error": "add clips first"}), 400

    body = request.get_json(silent=True) or {}
    style = body.get("style", project.get("style", "Cinematic"))
    project["style"] = style
    project["enhance"] = bool(body.get("enhance", True))
    recipe = {
        "style": style,
        "reference": bool(project.get("reference")),
        "pacing": "reference-driven" if project.get("reference") else "balanced",
        "beat_sync": True,
        "enhance": project["enhance"]
    }
    project["style_recipe"] = recipe
    project["history"].append({"action": "clone_edit", "recipe": recipe})
    project["redo"] = []
    path.write_text(json.dumps(project, indent=2), encoding="utf-8")
    return jsonify(recipe)


@app.post("/render/<pid>")
def render_project(pid):
    try:
        project, path = load_project(pid)
    except ValueError:
        return jsonify({"error": "invalid project id"}), 400
    if project is None:
        return jsonify({"error": "project not found"}), 404

    body = request.get_json(silent=True) or {}
    resolution = body.get("resolution", project.get("resolution", "720p"))
    dimensions = {"480p": (854, 480), "720p": (1280, 720), "1080p": (1920, 1080)}
    width, height = dimensions.get(resolution, dimensions["720p"])

    try:
        output = render(
            project,
            [Path(x) for x in project["clips"]],
            Path(project["music"]) if project.get("music") else None,
            width, height
        )
    except Exception as exc:
        return jsonify({"error": str(exc)}), 500

    project["resolution"] = resolution
    project["history"].append({"action": "render", "resolution": resolution, "output": str(output)})
    project["redo"] = []
    path.write_text(json.dumps(project, indent=2), encoding="utf-8")
    return jsonify({"ok": True, "file": f"/output/{output.name}", "resolution": resolution})


@app.get("/output/<name>")
def output(name):
    filename = Path(name).name
    if filename != name or not filename.endswith(".mp4"):
        return jsonify({"error": "invalid output name"}), 400
    output_path = OUTPUTS / filename
    if not output_path.exists():
        return jsonify({"error": "output not found"}), 404
    return send_file(output_path, mimetype="video/mp4", as_attachment=True, download_name=filename)


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.getenv("PORT", "8080")))
