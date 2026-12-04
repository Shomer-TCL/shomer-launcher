#!/bin/sh
# Builds and tests in one JVM (no forked Gradle daemon), sized for a 2 GB machine.
export JAVA_HOME="$HOME/opt/jdk"
export GRADLE_OPTS="-Xmx1g -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8"
exec "$HOME/opt/gradle-8.7/bin/gradle" --no-daemon --max-workers=2 "$@"
