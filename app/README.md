# TutorialUs 1.0.0-rc4

## Learn the controls

The eight-step tour starts once on first launch or the first upgrade to RC4.
Use Skip to dismiss it, or close the app mid-tour to resume the chapter later.
Tap Tutorial beside Recordings or open Settings and choose Help & Tutorials for chapter replay, language selection, practice and troubleshooting.
Filipino translates tutorial instructions while keeping references to the English controls.
The Star Dash demonstration uses three illustrated frames and simulated timestamps.
Practice does not capture the screen, request permissions or write an export.
Sample edits disappear on exit.
For a future major update, update the What's New content in Tour.java and increment Tour.RELEASE once.

Use `build/TutorialUs.apk` to update the original local installation on an ARM64 device running Android 10 or newer.
Keep the installed app and its data.
The package name `io.tutorialrecorder.prototype` and development signing key are unchanged so the existing private recordings remain available.
An uninstall can erase those recordings.
This build reads the original session directories and does not import arbitrary ZIP files.

## Record and export

1. Choose the capture mode, audio sources and quality. Use the game's orientation before capture.
2. Grant the requested Android permissions and select the screen to share. Keep passwords and private notifications out of view.
3. Drag the timer to move it. Tap it for pause, step, screenshot and stop controls. Use manual marks for actions that might be hard to detect.
4. After processing, open TutorialUs if Android leaves the game in front. Review the suggested steps, frames and transcript.
5. Choose Export and save to **Downloads / TutorialUs**. The library itself stays in private app storage.

Use Production ZIP for editing.
For new recordings the gameplay MP4 is silent and the available narration and game audio are separate M4A files.
Keep them together with the timeline, captions, guides and images.
Use detail insets at native scale to preserve fine text.
Zoom beyond the available pixels can soften the image.
Game audio depends on playback capture support.
Clean mode infers scene changes and enhanced mode looks for visible Android Show taps dots.
Neither provides a guaranteed input log.

**Privacy** Image redactions apply to reviewed frames.
Original media, clean frames and transcripts may contain private content.
Inspect the guide and text before sharing.
Deleting a project does not remove exported copies.

## Build on this workstation

The scripts use Node.js, Windows PowerShell and the Android tools from Unity 6000.3.25f1, including platform 36, build tools 36.0.0, CMake 3.22.1, NDK and OpenJDK.
Run the setup script to create a local development keystore under LocalAppData or keep the existing one.
The first preparation downloads pinned dependencies and checks SHA-256 hashes.
Run from the project root.

```powershell
& ./app/setup-debug-key.ps1
node app/prepare.cjs
node app/build.cjs
& ./app/verify.ps1
node app/build.cjs --checks
```

The checks APK is a separate package for synthetic tests.
On an authorized test device, run the following and inspect the instrumentation result for failures.

```powershell
adb install -r app/build/Checks.apk
adb shell am instrument -w io.tutorialrecorder.prototype.checks/io.tutorialrecorder.prototype.Checks
```

## Before distribution

Test a real CJC Race session with mic and game audio, pause, resume, mute and marks.
Check sync at the beginning and end, step accuracy, Taglish, notification stop, cancelled consent, low storage, interruption, large exports and offline recovery.
Inspect all eight exports, including raw media identity and guide redactions.
Verify large text, TalkBack, rotation, older OS versions and additional ARM64 devices.
Confirm the permanent Play package identity before first upload and plan a data migration if the signing identity changes.
Keep the development key out of production.
The AAB is unsigned and requires the publisher's upload key.
Complete the privacy notice, Data safety form, service declarations and Play testing before submission.
