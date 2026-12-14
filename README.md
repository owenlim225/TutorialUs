<img src="app/src/main/res/drawable-nodpi/brand.png" alt="TutorialUs icon" width="88">

# TutorialUs

Record an Android walkthrough, review the steps, and export an editing project with the original footage, separate audio, and illustrated guides.
TutorialUs works offline without an account or a hosted AI service.

**1.0.0-rc4** · Android 10+ · ARM64 · Release candidate

## Make a tutorial

1. Open **Tutorial** beside Recordings to practice with the sample project in English or Filipino.
2. Choose **New recording**, select the audio sources, and match the orientation to your game or app.
3. Select the app directly in Android's sharing picker. Wait for the timer before starting.
4. Tap the timer to pause, mark a step, or stop. Review suggested scenes and correct titles, frames, and captions in the editor.
5. Select **Export → Production ZIP**. Find the finished archive in **Downloads → TutorialUs**.

## Inside a production ZIP

| File or folder | Purpose |
| --- | --- |
| `media/gameplay.mp4` | Original screen recording, copied without a second video encode |
| `media/game.m4a`, `media/narration.m4a` | Separate sound tracks when captured |
| `timeline.json`, `manifest.json` | Step times, framing metadata, and project summary |
| `tutorial.md`, `guide/` | Markdown, HTML, and PDF guides when steps are available |
| `screenshots/`, `annotated/` | Source frames and reviewed images |
| `transcript/` | Narration text and subtitles when available |

Extract the archive with its folder structure intact.
For new recordings, bring the silent MP4 and the available audio tracks into your editor together.
Use the timeline to plan cuts and detail insets for a reel or long-form video.

**Before sharing**, check the source files.
Covering text in a reviewed screenshot leaves the original footage, clean frames, audio, and transcripts unchanged.

## Build locally

Use Windows PowerShell or PowerShell on Windows, Node.js with built-in fetch, and Unity Hub's Android toolchain for **6000.3.25f1** in its default installation directory.
The app uses Java and C++.
The build scripts use the bundled OpenJDK, NDK, CMake 3.22.1, Android platform 36, build tools 36.0.0, and bundletool 1.17.2.

Run these commands from the repository root.

```powershell
& ./app/setup-debug-key.ps1
node app/prepare.cjs
node app/build.cjs
& ./app/verify.ps1
```

The setup script keeps an existing development key.
A new key cannot update an installation signed with a different key.
Export any recordings you need before uninstalling.

Preparation downloads and checks the SHA-256 digests of the [pinned inputs](app/prepare.cjs), then builds the native speech engine.
The build produces a locally signed APK and an unsigned Android App Bundle under `app/build/`.
Keep the development key out of production.

## Testing and limitations

The verification script checks signing, alignment, bundle structure, permissions, and timeline behavior.
See the [device test instructions](app/README.md) for the separate instrumentation package and release checklist.

- Scene changes and visible touch dots are suggestions. Use manual marks when precision matters.
- Game audio depends on Android playback capture support. Actual frame rate depends on the device and source app.
- Review automatic captions before publishing. Digital zoom cannot restore detail absent from the recording.

## Repository map

- [Android application](app/src/main) contains capture, processing, editor, tour, and export code.
- [Native speech bridge](app/speech.cpp) connects Android to whisper.cpp.
- [Development guide](app/README.md) covers device testing and distribution checks.
- [Security and privacy](SECURITY.md) explains how to handle test data and report problems.
- [Third-party components](THIRD_PARTY.md) lists model and library sources.
- [Legacy prototype](prototype) preserves the early recorder for reference. It shares the current application ID.
