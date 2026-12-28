# Progress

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

## Milestone 3 · 0.3.0

The player reported “Everything is alright. No problem” for milestone 2.
No model, Android version or individual camera results were supplied.

Added Wi-Fi NSD code lookup and an embedded WebSocket lobby with four seats,
host approvals, team controls, locking, kicks, manual ready, acknowledged
handoff and host loss. A system image picker has separate lifecycle routing.
Registration remains pending and Start stays gated. Use a trusted private
IPv4 Wi-Fi network. The debug camera preview leaves the room.

Termux ran 16 JVM tests including real loopback sockets and simulated
discovery and lifecycle events. Bash syntax, XML and whitespace checks passed.
GitHub Actions handles the Android build, lint, instrumentation and launch.
Physical step 3 is pending on two and four phones, including rejoining after
handoff and minimizing each role separately.

## Milestone 4 · 0.4.0

The milestone 3 player report was “The results are okay, no problems”.
No model, Android version or individual checks were supplied.

Host registration uses CameraX or the system picker, adjustable crops,
color previews and one to five samples. Approved peers receive descriptors
and tiny thumbnails in room state. Edits reset the affected Ready flag.
Both phones can open Camera preview for top-center identification. Fire
checks fresh central evidence without combat. Start remains a readiness gate.

Termux passed 17 JVM tests including simulated loopback profile synchronization,
conflicts and handoff. Bash, XML and whitespace checks passed. GitHub Actions
runs the Android build, lint, native synthetic fixtures, ABI checks and emulator
launch. Physical step 4 still needs two phones and a player report.

## Milestone 5 · 0.5.0

The player reported “All stuffs are ok” for milestone 4, requested removal
of clothing registration and detection, and deferred false-positive debugging
and detection improvements to milestone 9. No device details were given.

Start now opens Team Elimination with patch-only matching at touch-down,
private combat snapshots, host-ordered shots, pause, scoreboard, victory,
seat recovery, acknowledged transfer and fresh rematches. Ready requests
camera permission. A disconnected guest uses Reconnect on the same phone
while the room is paused. The host can resume after recovery or end the
match. Transfer leaves play paused for the new host.

Termux passed 22 JVM tests including fake clocks and loopback WebSockets,
Bash syntax, XML and whitespace checks. GitHub Actions runs Android build,
lint, packaging, synthetic camera and native fixtures, and emulator launch.
Physical step 5 is pending on two to four phones.
