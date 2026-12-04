#!/bin/sh
# Runs the Robolectric unit tests in one plain JVM. Usage: ./run-tests.sh [TestClass ...]
cd "$(dirname "$0")"
./build.sh assembleDebug :app:writeTestCp || exit 1
CP=$(cat app/build/test-cp.txt); cd app
PROPS=$(cat build/test-props.txt | tr '\n' ' ')
if [ $# -eq 0 ]; then
  set -- $(cd src/test/java && find . -name '*Test.java' | sed 's|^\./||; s|\.java$||; s|/|.|g')
fi
exec "$HOME/opt/jdk/bin/java" -Xmx768m -Dfile.encoding=UTF-8 $PROPS -cp "$CP" org.junit.runner.JUnitCore "$@"
