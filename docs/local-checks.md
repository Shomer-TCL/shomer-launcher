# Standalone app verification record

This is the verification record for the work branches, not a release certification. No GitHub Actions were run. No default branch, release tag, GitHub release, or signing key was changed. No physical hardware was used.

| App | Local evidence |
| --- | --- |
| Authenticator | Android resources linked and all production Java compiled. JVM smoke exercised real OTP parsing and authenticated vault writes with a host shim. Six Android/Robolectric regressions were added; full Robolectric and Android Keystore behavior were not run. |
| Camera | Three source regressions passed; changed XML parsed and Android resources compiled. Complete Android tests could not resolve the Android Gradle plugin in this environment. |
| Weather | 116 core checks passed and app/core Java compiled against Android stubs. |
| Print | 201 core checks passed, including loopback TLS identity, no downgrade, and pin behavior. Android Java compiled against stubs; no real printer used. |
| G9 Gallery | Workflow assertions passed and Android resources compiled. Full application/lifecycle tests remain unverified. |
| MaterialFiles | Documents and links checked against source; Android resources compiled. Legacy FTP behavior was deliberately untouched. SFTP host-key verification is not implemented in this fork; documentation explains the limitation. |
| D-PAD Player | Five JVM media-policy tests passed; changed service passed focused Kotlin compile and Android resource compilation. Full Gradle and actual head-unit behavior remain unverified. |
| Launcher | Six local tests passed; Android resources linked and all production Java compiled against official Android 34. Two Robolectric companion-shortcut tests were added but not run. |
| Phone and Contacts | Six combined Kotlin/JUnit tests passed. Full APK, provider and telephony behavior remain unverified. |
| Messages | Three Kotlin/JUnit tests passed and changed resources compiled. SMS role, restarts, and MMS restore/attachment behavior still need an actual provider and device. |
| Clock | Six pure JVM cases passed and changed Android resources compiled. Actual alarm delivery still needs the final device pass. |
| Notes | 107 core checks passed. App Java compiled and resources linked against official Android 35. |
| List | 57 core checks passed. App Java compiled and resources linked against official Android 35. |
| Calculator | 21 JVM tests passed for expression evaluation, keypad state, history target selection, and localized display. Full Android input dispatch was not built. |
| Siddur | Five Luach JVM tests passed, including missing solar times and midnight. Added lifecycle/focus regression; it did not run in the full Android suite. |
| Yiddish Calendar | Three new nightfall tests passed. Combined suite: 18/19; the one failure was the existing theme default assertion (test expects 1, unchanged production default is 0). |
| D-Mail | Six focused JVM tests passed separately on each of four edition sources (24 runs). The limited compile used real JavaMail and Android 34 stubs with a Settings shim; full APK/WebView runtime remains unverified. |
| Vela Maps | 22 focused JVM tests passed; offline-store code passed a focused compile. Full app needs Android SDK 37. Android Auto and mounted SD behavior were not run. |
| Books | 197 JVM checks passed. Android Java compiled and resources linked against official Android 35. Reading sections remain in bounded memory. |
| Video | 15 JVM bookmark checks passed. Android Java compiled and resources linked against official Android 35. Android per-video deletion confirmation still needs a device pass. |
| AudioRecorder | Seven Kotlin/JUnit tests passed; call watcher compiled against SDK 36. Full app uses SDK 37; recorder behavior on OEM devices remains unverified. |

Gradle distribution and Android SDK 34–36 binaries were staged locally. Complete Android project tests could not resolve all Gradle dependencies in this environment; the focused checks above are not a substitute for the full builds and the [physical acceptance pass](flip2-final-checklist.md). No release certificates or production credentials are needed for the host tests.

## Work branches
- [AudioRecorder](https://github.com/Shomer-TCL/AudioRecorder/tree/shulem/standalone-app-fixes-20261210) — `bd6ea00`
- [Authenticator](https://github.com/Shomer-TCL/Authenticator/tree/shulem/standalone-app-fixes-20261210) — `89d2d9f`
- [D-Mail](https://github.com/Shomer-TCL/D-Mail/tree/shulem/standalone-app-fixes-20261210) — `44bf148`
- [D-PAD-Player](https://github.com/Shomer-TCL/D-PAD-Player/tree/shulem/standalone-app-fixes-20261210) — `1bfd1b4`
- [DumberKit-Calculator](https://github.com/Shomer-TCL/DumberKit-Calculator/tree/shulem/standalone-app-fixes-20261210) — `7d1f2a5`
- [DumberKit-Clock](https://github.com/Shomer-TCL/DumberKit-Clock/tree/shulem/standalone-app-fixes-20261210) — `2849101`
- [DumberKit-Contacts](https://github.com/Shomer-TCL/DumberKit-Contacts/tree/shulem/standalone-app-fixes-20261210) — `a01ba4a`
- [DumberKit-Phone](https://github.com/Shomer-TCL/DumberKit-Phone/tree/shulem/standalone-app-fixes-20261210) — `a6e17a2`
- [G9](https://github.com/Shomer-TCL/G9/tree/shulem/standalone-app-fixes-20261210) — `9e7fd95`
- [MaterialFiles](https://github.com/Shomer-TCL/MaterialFiles/tree/shulem/standalone-app-fixes-20261210) — `e40bfd3`
- [Siddur-For-TCL](https://github.com/Shomer-TCL/Siddur-For-TCL/tree/shulem/standalone-app-fixes-20261210) — `add7fe4`
- [Vela-Maps](https://github.com/Shomer-TCL/Vela-Maps/tree/shulem/standalone-app-fixes-20261210) — `1515334`
- [Yiddish-Calendar-for-TCL](https://github.com/Shomer-TCL/Yiddish-Calendar-for-TCL/tree/shulem/standalone-app-fixes-20261210) — `afe049a`
- [aperture-blackberry](https://github.com/Shomer-TCL/aperture-blackberry/tree/shulem/standalone-app-fixes-20261210) — `6c8be06`
- [books](https://github.com/Shomer-TCL/books/tree/shulem/standalone-app-fixes-20261210) — `31fb41f`
- [flip-messages](https://github.com/Shomer-TCL/flip-messages/tree/shulem/standalone-app-fixes-20261210) — `5136c04`
- [list](https://github.com/Shomer-TCL/list/tree/shulem/standalone-app-fixes-20261210) — `381c9b6`
- [notes](https://github.com/Shomer-TCL/notes/tree/shulem/standalone-app-fixes-20261210) — `b7b4793`
- [print](https://github.com/Shomer-TCL/print/tree/shulem/standalone-app-fixes-20261210) — `5596f80`
- [shomer-launcher](https://github.com/Shomer-TCL/shomer-launcher/tree/shulem/standalone-app-fixes-20261210) (includes this record)
- [video](https://github.com/Shomer-TCL/video/tree/shulem/standalone-app-fixes-20261210) — `bb5d929`
- [weather](https://github.com/Shomer-TCL/weather/tree/shulem/standalone-app-fixes-20261210) — `cbad0e3`
