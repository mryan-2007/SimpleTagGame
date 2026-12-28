# Bugs

No device reports yet. For each issue record version, phone, Android version,
steps, expected and observed behavior, test evidence and resolution.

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
