# Architecture

Two Gradle modules.

| Module | Holds | Depends on |
|---|---|---|
| `:core` | Project model, camera maths, timeline, template engine, variation rules, director ranking, beat detection, picture scoring, prompt parser | plain Kotlin |
| `:app` | GPU renderer, decoders, export, storage, Compose UI | `:core`, Android |

## One renderer
`FrameRenderer.render(project, ms, target)` is a pure function of the project and the time. The preview (`PreviewPlayer`), template thumbnails and covers (`Stills`) and the MP4 (`Exporter`) all call it, so what is previewed is what is exported; `EngineTest.a_acceptance_full_reel` compares the two.

Passes per frame: scene A (and B during a transition) → transition → glint and bloom at reduced size → colour, particles, grain → text and logo.

- Photos: `ImageDecoder`, bounded size, EXIF applied. Only visible and next scene stay in memory.
- Clips: `MediaCodec` to `SurfaceTexture`, last frame at or before the requested time. HDR clips ask the decoder for SDR (Android 12+).
- Export: `MediaCodec` surface input, `MediaMuxer`, then a check that the file opens, has the right size and length, and yields a frame. Only then is it copied to the gallery.
- Sound: decoded to PCM, mixed once, used by both preview and export.

A transition straddles its cut. Cut times therefore do not move when a transition changes, which is what makes beat alignment stable.

## Data
A project is one JSON document (`Project`) in Room; it references gallery files and never changes them. Settings, brand and taste memory are in DataStore. Templates are JSON: built-in ones in `assets/templates`, the owner's in private storage.

## Privacy
The manifest removes `INTERNET`. Cloud features cannot be added by accident; phase 4 would have to add the permission back deliberately.

## Product fidelity
On by default. Light effects multiply the pixels of the piece, so hue is kept; the colour grade is clamped (`Grade.faithful`), split toning is off, dispersion and metal shine are limited. ORBIT and depth moves shift pixels that were photographed. They never invent an unseen side.

## Media3 and OpenCV
Not used. The requested effects need a custom GPU pass per scene, and the platform `MediaCodec` API covers decode and encode without another layer. Picture scoring needed no more than a few hundred lines of Kotlin.
