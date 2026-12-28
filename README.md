# SimpleTag · Start here

Development kit for the empty GitHub repository SimpleTagGame. It includes
the plan, native Android build workflow, delivery scripts and Codex prompts.
The first session creates the app. No app sources or APK are bundled here.

## One-time Termux setup

Save SimpleTag-Development.zip in Android Downloads. Use the GitHub account
that owns the existing empty repo. Skip storage setup if already granted.

    pkg update
    pkg install git gh codex unzip coreutils diffutils apksigner
    termux-setup-storage

Grant storage access before continuing. Check the two separate logins.

    gh auth status
    gh auth setup-git
    codex login status

If Codex needs sign-in, use codex login --device-auth. If pushing a workflow
is refused for missing OAuth scope, run gh auth refresh -h github.com -s workflow.
Use the browser login for gh if watch cannot access Actions checks.

    cd "$HOME"
    gh repo clone SimpleTagGame && cd SimpleTagGame
    unzip -n "$HOME/storage/downloads/SimpleTag-Development.zip"
    bash tools/setup.sh

Check the directory and origin before proceeding. If you already cloned the
empty repo, cd into it directly. Do not unpack over another project.
Setup checks origin and sets the unborn branch to main. It fills missing
Git identity fields locally from the GitHub account and noreply address.
It does not push. Review the workflow and prompts before the first launch.

## Start one stage

    cd "$HOME/SimpleTagGame"
    bash tools/start.sh 1

Approve the requested project actions in Codex. The prompt instructs Codex
to implement only stage 1, commit, push main, monitor CI, fix failures and
run the delivery helper when implemented. Keep Termux alive. Workflow runs
on each main push and can also be started from Actions. Only the milestone
helper downloads an APK. GitHub cannot wake a closed Termux session.

After delivery, use Files to open Download/SimpleTag/SimpleTag-v0.1.0.apk.
Confirm installation yourself. Run the matching TESTING.md check. Exit
the interactive session before starting stage 2 with bash tools/start.sh 2.
Repeat one stage at a time through 8. If a test fails, use the fix command.
Use /model to check availability. To override a missing model for one stage:

    ST_MODEL=gpt-6.2-sol bash tools/start.sh 4

## Recovery

    bash tools/start.sh fix
    bash tools/fetch-apk.sh
    gh run list --workflow android.yml --limit 3
    gh run view RUN_ID --log-failed

Run only the line you need. Replace RUN_ID with the run number from gh.
Use fetch after interrupted delivery on the same local main commit.
Do not open the CI test-signed artifact directly. Only install the locally
signed copy. A repeat version goes in its own run folder. Files are kept.
CI artifacts expire after 14 days. A manual run on main can rebuild HEAD.

## Signing

Android compilation happens on GitHub. The CI debug key and ephemeral
release test key exist to validate the package and run an emulator.
Termux verifies the exact commit, digest and APK, signs it under the
persistent dev or release key, checks that certificate, then verifies
the copy in Downloads. No GitHub signing secrets are required.
Signing files are created on first use in $HOME/.simpletag-signing/dev/
and $HOME/.simpletag-signing/release/. Each contains a PKCS12 keystore and
its password file. Back up both directories securely outside the repository
and shared storage before clearing Termux data. Never share them with
friends or paste them into a prompt. Distribute only the signed APK.
Loss of a signing identity can prevent updates over an existing install.

## CI contract for Codex

- App module :app. CI uses JDK 17, Gradle 8.13 and Android SDK on Ubuntu.
  Start with AGP 8.13.2, compatible Kotlin, compile/target SDK 36 and min
  SDK 29. Pin compatible NDK and CMake. Install missing pinned SDK packages
  in the workflow if needed. Keep a verified wrapper for desktop use.
- Read ST_VERSION for versionName (fallback root VERSION), ST_CODE for
  versionCode (fallback 1). No versionNameSuffix. Version 0.x selects
  debug and 1.x selects release. Keep applicationId app.simpletag.game
  and debug suffix .dev. Activity app.simpletag.game.MainActivity.
- Universal APK with libsimpletag.so in arm64-v8a, armeabi-v7a and x86_64.
  Standard app/build/outputs/apk/debug or release location, one APK only.
  Debug uses ordinary automatic signing. Leave optimized release unsigned
  for the included CI step. No keys in Gradle. CI tests debug including
  instrumented tests, then launches the actual packaged variant.
- Keep required tests green. CI expects a working app from stage 1. Push
  the workflow together with the app scaffold. A docs-only initial push
  would fail. Never treat simulated results as real hardware tests.
- Use the player decisions in PROJECT_SPEC.md. ROADMAP.md and TESTING.md
  set the sequence. The supplied implementation choices are engineering
  defaults. Keep the build, launcher and downloader consistent if changed.
