#!/usr/bin/env python3
"""Offline classifier and retry-schedule regression checks (sleep is a stub)."""
import runpy
from pathlib import Path
import unittest

retry = runpy.run_path(str(Path(__file__).with_name("maven-retry.py")))
retryable = retry["retryable"]
run_with_backoff = retry["run_with_backoff"]

MAVEN = "https://repo1.maven.org/maven2/org/robolectric/android-all-instrumented/14-robolectric-10818077-i6/android-all-instrumented-14-robolectric-10818077-i6.jar"
ERROR = f"java.io.IOException: Server returned HTTP response code: 429 for URL: {MAVEN}"
ROBO = f"""\
com.example.FooTest > first FAILED
    java.lang.AssertionError: Failed to fetch maven artifact org.robolectric:android-all-instrumented:14-robolectric-10818077-i6
        {ERROR}
com.example.FooTest > second FAILED
    java.lang.AssertionError: Failed to fetch maven artifact org.robolectric:android-all-instrumented:14-robolectric-10818077-i6
        {ERROR}
3 tests completed, 2 failed
> Task :app:testDebugUnitTest FAILED
FAILURE: Build failed with an exception.
Execution failed for task ':app:testDebugUnitTest'.
> There were failing tests.
"""
GRADLE = f"""\
> Task :app:compileDebugJavaWithJavac FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:compileDebugJavaWithJavac'.
> Could not resolve all files for configuration ':app:debugCompileClasspath'.
   > Could not GET '{MAVEN}'. Received status code 429 from server: Too Many Requests
"""

class MavenRetryTest(unittest.TestCase):
    def test_verified_maven_rate_limit(self):
        self.assertTrue(retryable(ROBO))
        self.assertTrue(retryable(GRADLE))

    def test_non429_or_unrelated_or_mixed_failures_stop(self):
        for log in (
            ROBO.replace("429", "403"), ROBO.replace("429", "500"),
            GRADLE.replace("repo1.maven.org/maven2", "example.org/download"),
            "HTTP status code 429 from services.gradle.org/distributions",
            ROBO.replace("    java.lang.AssertionError: Failed to fetch maven artifact org.robolectric:android-all-instrumented:14-robolectric-10818077-i6", "    java.lang.AssertionError: expected 1 was 2", 1),
            ROBO.replace("3 tests completed, 2 failed", "3 tests completed, 3 failed"),
            ROBO + "\n> Task :app:lintDebug FAILED\n",
            GRADLE + "\nFoo.java:12: error: incompatible types\n",
            GRADLE + "\nCould not find org.example:missing:1.\n",
            GRADLE + "\nBuild completed with 10 failures.\n",
            GRADLE + "\nCould not GET 'https://repo1.maven.org/maven2/nope'. Received status code 404 from server\n",
            "No unit test output",
        ):
            self.assertFalse(retryable(log), log)

    def trial(self, failures, expected_status, delays):
        observed, calls = [], []
        replies = iter(failures)
        def runner(command):
            calls.append(command)
            return next(replies)
        self.assertEqual(expected_status, run_with_backoff(["gradle", ":app:testDebugUnitTest"], runner, observed.append))
        self.assertEqual(delays, observed)
        self.assertEqual(len(delays) + 1, len(calls))
        self.assertTrue(all(call == calls[0] for call in calls))

    def test_success_after_backoffs(self):
        self.trial([(1, ROBO), (1, ROBO), (0, "")], 0, [60, 180])

    def test_exhaustion_preserves_final_status(self):
        self.trial([(1, GRADLE), (1, GRADLE), (1, GRADLE), (17, GRADLE)], 17, [60, 180, 600])

    def test_non429_immediate_or_after_one_retry(self):
        self.trial([(7, "compiler error")], 7, [])
        self.trial([(1, ROBO), (9, "ordinary test failure")], 9, [60])

if __name__ == "__main__":
    unittest.main()
