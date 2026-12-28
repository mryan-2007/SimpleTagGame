# Bugs

For each issue record version, phone, Android version, steps, expected and
observed behavior, test evidence and resolution.

Milestone 1 intake: “First stage. Do not start later stages.” No regression
or physical result was reported. Installation and menu checks on a real
phone remain pending.

Initial CI run 52224029722 stopped before compilation because sdkmanager
was outside PATH. The workflow now calls it from the runner's Android SDK.

Run 52224152738 passed CI. Termux delivery initially failed because
apksigner consumed the single-line password file twice. The helper now
passes the PKCS12 store password once so apksigner can reuse it for the
key. Retrying the same run signed and verified the downloaded APK.

Run 52224980962 hit an intermittent emulator window focus timeout in
Espresso. CI now explicitly wakes and unlocks the emulator before tests
and reports window focus on failure. Entry fields keep the app form
visible while the landscape keyboard is open.

## Milestone 2 intake

- The player wants fullscreen without the battery and notification strip or
  Android back, home and recents strip. Both bars now use immersive mode.
  Real-device confirmation is pending, including after returning from Settings.
- The player thought menu-button vibration felt light and expects stronger
  vibration in gameplay. Menu buttons use Android’s subtle system haptic.
  Taking damage and elimination still need their gameplay triggers and physical
  feedback checks. The report did not include the device model or Android version.
- Host transform testing caught an exact centered pixel falling one column short
  due to floating-point rounding on a wide viewport. Sampling now compensates
  for the matrix rounding at pixel edges and has a regression test.
- CI run 52229844769 rejected the mutable rotation field passed to CameraX.
  Both use cases now receive the current display rotation directly.
- CI run 52230215990 found a preview startup crash when immersive mode accessed
  the window before its content was installed. The preview now installs its
  content before enabling immersive mode.
- CI run 52230800271 timed out waiting for focus after entering immersive mode.
  CI now acknowledges Android’s first-use fullscreen tutorial on the emulator
  before instrumentation. The fullscreen and UI assertions still run.

## Milestone 3 · 0.3.0

- The milestone 2 player report was “Everything is alright. No problem”.
  No blocking regression was reported.
- Wi-Fi discovery, device isolation, permission recovery and handoff between
  physical phones remain unverified. Loopback tests cannot validate router
  multicast behavior. System picker routing is simulated until registration.

## Milestone 4 · 0.4.0

No blocking regression in the supplied milestone 3 report. A chair with
the same hue as a patch can show the same name. A shared pattern can also
fool the matcher. Use distinctive samples and avoid matching backgrounds.
Low light, distance, changing white balance or an obscured center can cause
misses. Check both phones for preview timestamp alignment at all zooms.
No real-world accuracy or range has been established.

Run 52237203407 stopped at lint because the legacy Back override skipped
ComponentActivity dispatch. MainActivity now registers a lifecycle callback
like the preview. The existing navigation tests exercise Back.

Run 52237605680 passed assembly and lint but the fixture type resolved to
Kotlin’s Target annotation. Imported the vision type explicitly. A host
calculation also showed equal-color split panels could score above threshold
against stripes. Increased the penalty for mismatched local transitions.

## Milestone 5 · 0.5.0

No blocking regression reported for milestone 4. The player flagged false
positives and requested deferral to milestone 9. Patch thresholds are unchanged.
Clothing registration and detection were removed. Identically colored objects
can still match. No accuracy or range claim has been verified on phones.

Recovery uses an in-memory seat credential. Stay on the disconnected lobby
screen and tap Reconnect after Wi-Fi returns. Leaving that screen or killing
the app loses the credential. End the match on the host if recovery fails.
Physical checks for recovery, transfer, haptics and tap alignment are pending.
