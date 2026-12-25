#!/usr/bin/env python3
"""Retry only a verified Maven HTTP 429 during the existing Gradle CI command."""
import re
import subprocess
import sys
import time

DELAYS = (60, 180, 600)
# Known Maven endpoints, not arbitrary HTTP 429s or Gradle distribution download errors.
MAVEN_URL = re.compile(
    r"https?://(?:repo1\.maven\.org/maven2/|repo\.maven\.apache\.org/maven2/"
    r"|dl\.google\.com/dl/android/maven2/|maven\.google\.com/|plugins\.gradle\.org/m2/)",
    re.I,
)
HTTP_429 = re.compile(r"\b(?:HTTP(?: response)?(?: status)?(?: code)?[: ]+429|"
                      r"status code[: ]+429|429\s+Too Many Requests)\b", re.I)
HTTP_STATUS = re.compile(r"\b(?:HTTP(?: response)?(?: status)?(?: code)?|status code)[: ]+([1-5]\d{2})\b", re.I)
FAILED_TEST = re.compile(r"(?m)^[^\s>][^\n]* > [^\n]* FAILED\s*$")
FAILED_TASK = re.compile(r"(?m)^> Task (\S+) FAILED\s*$")
DEPENDENCY = re.compile(r"Could not (?:resolve|download|get resource|GET|HEAD)|Failed to fetch maven artifact", re.I)
ORDINARY = re.compile(r"(?im)^(?:[^\n]*\.java:\d+: error:|e: .*|[^\n]*Compilation failed\b|"
                     r"[^\n]*Lint found (?:fatal )?errors\b|[^\n]*OutOfMemoryError\b)"
                     r"|(?m:^\s*(?:java\.lang\.)?AssertionError:(?!\s*Failed to fetch maven artifact))"
                     r"|\b(?:Could not find|No matching variant|PKIX path building failed|"
                     r"UnknownHostException|ConnectException|SocketTimeoutException|Connection refused)\b")


def maven_429(log):
    return any(MAVEN_URL.search(line) and HTTP_429.search(line) for line in log.splitlines())


def retryable(log):
    if not log or not maven_429(log) or ORDINARY.search(log):
        return False
    if any(match.group(1) != "429" for match in HTTP_STATUS.finditer(log)):
        return False
    # Do not retry a mixed build with more than one failed task/failure section.
    tasks = FAILED_TASK.findall(log)
    multi = re.search(r"Build completed with (\d+) failures", log)
    if len(tasks) > 1 or (multi and int(multi.group(1)) > 1):
        return False

    # Robolectric emits a separate assertion plus nested root cause for every failed
    # test setup. One unrelated failing test is enough to stop the retries.
    failures = list(FAILED_TEST.finditer(log))
    counts = re.findall(r"(\d+) tests? completed,\s*(\d+) failed", log)
    if failures or counts:
        if not failures or not counts or int(counts[-1][1]) != len(failures):
            return False
        if tasks and not tasks[0].endswith("UnitTest"):
            return False
        for i, failure in enumerate(failures):
            end = failures[i + 1].start() if i + 1 < len(failures) else len(log)
            block = log[failure.end():end]
            if "Failed to fetch maven artifact" not in block or not maven_429(block):
                return False
        return True

    # Gradle's dependency-resolution error (before test execution) must itself
    # contain the Maven request/status; do not retry plain compiler/lint/test tasks.
    if re.search(r"There were failing tests|Execution failed for task .*lint", log, re.I):
        return False
    return any(DEPENDENCY.search(line) and MAVEN_URL.search(line) and HTTP_429.search(line)
               for line in log.splitlines())


def run_once(command):
    # Stream the same build output to CI while retaining enough context to classify
    # errors. If unusually large, fail without retry rather than classify a partial log.
    output, length = [], 0
    with subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, errors="replace", bufsize=1) as process:
        for line in process.stdout:
            print(line, end="", flush=True)
            length += len(line)
            if length <= 64 * 1024 * 1024:
                output.append(line)
        status = process.wait()
    if status < 0:
        status = 128 - status
    return status, "".join(output) if length <= 64 * 1024 * 1024 else None


def run_with_backoff(command, runner=run_once, sleeper=time.sleep):
    for attempt in range(len(DELAYS) + 1):
        status, log = runner(command)
        if status == 0 or attempt == len(DELAYS) or not retryable(log):
            return status
        delay = DELAYS[attempt]
        print(f"Verified Maven HTTP 429; attempt {attempt + 1}/4 failed. Retrying in {delay}s.",
              flush=True)
        sleeper(delay)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("Usage: maven-retry.py COMMAND [ARGS ...]")
    sys.exit(run_with_backoff(sys.argv[1:]))
