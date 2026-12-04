# Shomer Launcher

Package id: com.shomer.launcher2. It cannot be com.shomer.launcher: the ROM (shomer-rom,
apps/gradle/launcher) already ships its own launcher under that id and the image build installs
it as the home screen, so the same id would clash.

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
