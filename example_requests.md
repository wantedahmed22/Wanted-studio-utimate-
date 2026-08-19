# API test flow

1. Create a project:
`POST /project` with JSON `{"name":"My Anime Edit"}`

2. Upload clips:
`POST /upload/<id>` multipart with `kind=clip` and one or more `file` fields.

3. Upload music:
`POST /upload/<id>` multipart with `kind=music`.

4. Upload a reference edit:
`POST /upload/<id>` multipart with `kind=reference`.

5. Clone style:
`POST /clone-edit/<id>` JSON `{"style":"Anime"}`

6. Render:
`POST /render/<id>` JSON `{"resolution":"1080p"}`

7. Download the returned `/output/...mp4`.
