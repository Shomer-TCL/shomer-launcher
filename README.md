# Shomer Launcher

Package id: com.shomer.launcher.

A home screen for the TCL Flip 2 (240x320, keypad only, Android 11), built from scratch.
Fully D-pad driven; the key handling follows the shared thooton focus logic used by the other
Shomer apps (common/ui BaseActivity / SelectableAdapter, print's Screen stack, list's menu-on-release).

## Build and test

Needs JDK 17, Android SDK 34 and Gradle 8.7 (paths in build.sh and local.properties).

    ./build.sh assembleDebug        # app/build/outputs/apk/debug/
    ./run-tests.sh                  # Robolectric tests; screenshots land in shots/

run-tests.sh runs JUnit in a plain JVM, because the build machine refuses loopback TCP,
which Gradle's own test workers need. On a normal machine `gradle testDebugUnitTest` works too.

Status: not yet tested on a real Flip.

## Standalone suite checks

See the [app compatibility and setup table](docs/standalone-compatibility.md) and
[pending Flip 2 acceptance checklist](docs/flip2-final-checklist.md). The table
records configured minimum API levels, not a claim that an APK passed hardware
testing. Use only the intended Shomer build variant; final release signing and
the physical-device pass remain separate.
