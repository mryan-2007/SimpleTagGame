# SimpleTag development rules

- Read PROJECT_SPEC.md and the current milestone only. Later round choices
  govern overlaps. Consult ARCHITECTURE.md for implementation decisions.
- Implement one requested stage per session. Keep the project runnable.
  Never mark physical tests passed without the player's report.
- Keep code lightweight. No cloud gameplay, ML inference, ARCore, Compose,
  separate server, hidden telemetry, new modes or experimental menus.
- Respect the CI contract in README.md. Use GitHub for Android builds.
  Do not run Android Gradle builds on the phone. Run affordable checks here.
- Protect local changes. Review the diff, stage explicit project paths only,
  never force push, never commit keys, APKs or phone data. Never inspect
  private key directories or print secrets. Only the delivery helper signs.
- Preserve tests. Diagnose failed runs from logs. Do not disable checks or
  blindly retry. Keep logs and replies brief. Report concrete blockers.
- Update PROGRESS.md and BUGS.md at each handoff. Confirm which tests were
  simulated, which ran in CI, and which still require real phones.
