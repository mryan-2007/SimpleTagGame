# Implementation guide

These are engineering defaults. PROJECT_SPEC.md records the player's choices.

## App boundaries

Use a single app module with separate packages for screen navigation,
camera, native vision, match rules, network protocol, audio and preferences.
Keep rule evaluation and message handling independent of Views for JVM tests.
Use a single host event queue, a monotonic clock and stable per-session IDs.
Use camera lifecycle binding and cancel stale work on activity teardown.

## Camera and matching

Use CameraX preview and analysis with a shared viewport. Map the visible
reticle through crop, rotation, zoom and stabilization transforms. Verify
alignment per device. Disable a stabilization mode if it breaks alignment.
Apply brightness and contrast to the display without altering profile colors.
Use one persistent C++ OpenCV engine through JNI and CMake. Pin the Android
OpenCV distribution, checksum, ABI set and license. Validate packaging of
native dependencies on both ARM ABIs and x86_64. Avoid duplicate C++ runtimes.
No full-frame conversions in the shot path. Honor YUV chroma strides, crop
and row padding. Retain only bounded, timestamped central samples. Close
ImageProxy in finally. Avoid per-frame allocation or work on the UI thread.

Estimate dominant saturated patch hue with circular distance. Ignore narrow
decorative stripes. For clothes use multiple normalized color distributions
and local pattern descriptors. Compare player-level best scores against
the second-best identity, reject weak or conflicting matches. Avoid treating
one shared clothing color as a player ID. Never assign a stale name as a hit.
At tap time use the most recent aligned sample for the displayed frame.
Reject stale, ambiguous or missing evidence. Do not wait for a 15 Hz tick.
An identically colored background can still produce a false positive.
Test it with real phones before claiming reliability. No range guarantee.

## Room and match

Use LAN discovery (Android NSD) to map a four-character room code to a
host endpoint. Handle code collisions and discovery failures. No public
relay. Use a maintained embedded WebSocket library compatible with Android.
Scope listeners and discovery to the current LAN and room lifetime. Use
authenticated session tokens after approval. Bound messages and reject
malformed or replayed commands. Follow current target-SDK LAN permissions.
Send appearance descriptors and small cropped lobby thumbnails only to
approved participants. Never broadcast camera frames or full gallery photos.
Remove room data on close. Keep HP private to the host and affected player.

Host orders shots and validates round ID, shot ID, sender, membership,
alive state, cooldown, ammunition and reload. Process misses too. The visual
observation is a client claim. Send one authoritative result per accepted
shot. Resolve the last opposing elimination immediately in host order and
ignore later commands. No draw. Do not label friendly kills as enemy kills.
Pause game clocks together. During intentional transfer, freeze, replicate
state, require acknowledgments, switch epoch and close the old host. On
unexpected host loss end play. A returning approved participant can reclaim
only their paused seat. No new admission during play.

## Decision reconciliation

Players mark themselves ready. The scoreboard opens in the pause menu.
Opening a local menu does not grant a guest authority to pause everyone.
Treat a true minimize as a disconnect. Handle the system photo picker as
a registration operation so opening it need not tear down a lobby.
Room options cannot change the fixed weapon or one-life rules.
