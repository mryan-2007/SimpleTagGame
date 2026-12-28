# Bugs

No device reports yet. For each issue record version, phone, Android version,
steps, expected and observed behavior, test evidence and resolution.

Milestone 1 intake: “First stage. Do not start later stages.” No regression
or physical result was reported. Installation and menu checks on a real
phone remain pending.

Initial CI run 52224029722 stopped before compilation because sdkmanager
was outside PATH. The workflow now calls it from the runner's Android SDK.
