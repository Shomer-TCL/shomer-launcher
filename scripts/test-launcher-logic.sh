#!/bin/sh
# Run the layout and Bluetooth policy tests without Gradle, an Android SDK, or a device.
set -eu
: "${JUNIT_JAR:?Set JUNIT_JAR to your JUnit 4 jar}"
: "${HAMCREST_JAR:?Set HAMCREST_JAR to your Hamcrest Core jar}"
DIR="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
CLASSES="$(mktemp -d)"
trap 'rm -rf "$CLASSES"' EXIT
JAVA=java
JAVAC=javac
if [ -n "${JAVA_HOME:-}" ]; then
    JAVA="$JAVA_HOME/bin/java"
    JAVAC="$JAVA_HOME/bin/javac"
fi
MAIN="$DIR/app/src/main/java/com/shomer/launcher"
TEST="$DIR/app/src/test/java/com/shomer/launcher"
CP="$JUNIT_JAR:$HAMCREST_JAR"
"$JAVAC" --release 17 -cp "$CP" -d "$CLASSES" \
    "$MAIN/Arrange.java" "$MAIN/AppRules.java" "$MAIN/BuildInfo.java" "$MAIN/BluetoothTile.java" \
    "$TEST/LayoutPersistenceTest.java" "$TEST/BluetoothTileTest.java"
"$JAVA" -cp "$CLASSES:$CP" org.junit.runner.JUnitCore \
    com.shomer.launcher.LayoutPersistenceTest com.shomer.launcher.BluetoothTileTest
