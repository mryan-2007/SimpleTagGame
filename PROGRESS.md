# Progress

Planning complete. Implementation has not started.
Next session — milestone 1. No APK, CI run or physical pass recorded.

Append one short entry per stage with version, change, checks and next
physical test. At the following session record the player's results.

## Milestone 1 · 0.1.0

Implemented the landscape menu and logo transition, session entry with
nickname and room code validation, local lobby screens, persistent volume
and vibration preferences, and JNI startup verification. LAN controls are
disabled until stage 3.

Local checks passed for all four JVM validation cases, the Termux JVM JNI
smoke test, Bash syntax, XML parsing, the wrapper checksum, and whitespace.

GitHub run 52224152738 passed JVM tests, lint, universal APK assembly and
verification, and the Android 35 x86_64 emulator test and packaged launch.
The Termux helper signed and saved the verified artifact to
Download/SimpleTag/SimpleTag-v0.1.0.apk after the delivery fix in BUGS.md.

Physical testing is pending. Follow TESTING.md step 1 and exercise both
local lobby paths. No physical test result was supplied.

## Milestone 2 · 0.2.0

Host Game → Continue → Camera preview opens the debug camera and HUD.
CameraX requests rear 1280×720 preview and YUV analysis in a shared viewport,
with resolution fallback, permission recovery, torch capability and supported
preview stabilization. The HUD has instant 1×/2×/3× zoom, a centered reticle,
preview ammunition and reload timing, a pause menu, and saved control positions,
sizes, opacity, reticle and camera display adjustments. System bars are hidden
throughout the app. The debug preview has no release entry or activity.

The player described milestone 1 as in place, reported light menu vibration,
expects stronger gameplay vibration, and requested fullscreen without the
status and navigation strips. The report did not give a phone model, Android
version or detailed checkpoint results. Damage and elimination feedback need
a real match and are outside this camera preview.

All 11 Termux JVM tests passed, including transforms and preview timing. Bash
syntax, Android XML and whitespace checks passed. GitHub builds and lints the
APK and runs device tests with a synthetic frame source for the camera HUD.
The Redmi A5 checkpoint still needs real-device confirmation of camera alignment
at both landscape rotations and all zooms, permission recovery, torch, immersive
display and saved HUD settings. No physical camera test has passed yet.
