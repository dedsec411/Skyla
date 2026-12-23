# Skyla USB lab

Use a single authorized Android phone with a current Skyla **debug** build installed, setup complete, wake listening active, and the lock screen enabled. Windows needs SDK platform-tools and Python 3.10 or newer. Keep personal screenshots and logs local.

The test receiver requires Android’s DUMP permission and is registered only in debug builds. Release builds do not accept these broadcasts. State and parse records omit transcripts, responses and contact details.

## Running later

* Run tests.bat starts the scenario runner on the existing installation. It does not change default apps, grant permissions, dismiss the system keyguard, or clear logcat. The runner requires a live service and a dry-run acknowledgment before testing.
* Phone checks.bat opens an optional manual checklist for fingerprint, calls, lock overlays and orbit gestures. An APK is optional and has to be supplied locally. Check the signer first.
* To analyze a saved run, use `python analyze.py results_YYYYMMDD_HHMMSS_fff` from this directory. Python writes summary.txt inside that folder. A failed AI request cannot count as success just because an agent printed a finish message.
* To install an explicitly selected local APK as an update, use the InstallApk parameter to run-tests.ps1. An incompatible signing key requires a matching signed build. Do not uninstall to work around it.

## Scenario format

Each line is kind, argument, wait in seconds, expectation, and optional HOME or BACK, separated by pipes. MARK starts a section. The Only parameter filters section names by regular expression. A bare expectation matches a CMD record, STATE matches a state record, and TAG:pattern matches that tag. Combine conditions with a tilde. NO_WAKE requires audio injection evidence. Missing audio is incomplete. No expectation means unscored. Visual behavior and successful delivery always need independent evidence.

The included scenarios use the original short lock sequence. A launch log only shows an attempted launch. Check the screenshot and the focus event separately. The folder includes the 59 available WAV files. The earlier long scenario suite and original analyzer were absent from the supplied lab folder. This analyzer is a replacement.

Only run trusted scenarios. Dry run covers selected actions. Screen input, preference changes, app launches, network requests, speech, and other effects can still happen. Avoid real recipients. Never use confirmation replies for live sending during a test.

IDLE records CPU samples and battery snapshots around the requested screen-off interval. A charging USB connection can mask drain. Leave battery results unreported until a controlled comparison is available.
