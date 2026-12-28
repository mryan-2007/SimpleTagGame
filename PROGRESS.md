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
