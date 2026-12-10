# Shomer standalone app compatibility and final checks

This lists the public package IDs and the declared minimum Android **API level** from app configuration. These are install requirements, **not tested device claims**. Use the intended Shomer build variant and a compatible certificate. Android 11 Flip 2 acceptance remains pending for every row. A failed upgrade due to a different certificate must not be handled by silently uninstalling user data.

| App repository | Package | Min API | Important setup or boundary |
| --- | --- | --- | --- |
| shomer-launcher | `com.shomer.launcher` | 30 | Set as Home; some shortcuts require Shomer companion apps. No stock Settings fallback for managed use. |
| DumberKit-Phone | `com.shomer.phone` | 26 | Default dialer for call handling. Platform-only recording and ROM settings features are not part of ordinary sideloading. |
| DumberKit-Contacts | `com.shomer.contacts` | 26 | Grant contacts access for device accounts; test file import confirmation. |
| flip-messages | `com.shomer.messages` | 23 | Default SMS app for primary SMS/MMS operation. Confirm any restore access separately. |
| DumberKit-Clock | `com.shomer.clock` | 26 | Check applicable alarm, notification, and full-screen permissions before relying on alarms. |
| DumberKit-Calculator | `com.shomer.calculator` | 26 | Offline. No currency feeds. |
| Siddur-For-TCL | `com.shomer.siddur` | 21 | Offline. Optional coarse location for city selection. |
| Yiddish-Calendar-for-TCL | `com.shomer.calendar` | 21 | Offline lookup; phone-event and location access only for the relevant features. |
| Authenticator | `com.shomer.authenticator` | 23 | Offline. Camera optional for QR; manage backup and password recovery separately. |
| aperture-blackberry | `com.shomer.camera` | 26 | Camera/microphone as needed. Google Lens is not part of the default build. |
| AudioRecorder | `com.shomer.recorder` | 26 | Microphone access. Use the Shomer recorder variant; verify interruption recovery. |
| G9 | `com.shomer.gallery` | 29 | Media access depends on Android version; test the trash and external content URIs. |
| D-PAD-Player | `com.shomer.music` | 21 | Media permission; optional limited catalog sharing for non-system external clients. |
| D-Mail | `com.shomer.email` (+ .plus, .pro, .gefilte) | 23 | Verify the chosen privacy flavor and explicit remote-content controls. |
| Vela-Maps | `com.shomer.maps` default | 26 | Download offline coverage and verify which routing service is in use; car integration is separate. |
| MaterialFiles | `com.shomer.files` | 23 | Local storage permissions vary. Legacy FTP behavior is unchanged; refer to fork-specific security guidance. |
| notes | `com.shomer.notes` | 27 | Local notes; confirm export and Android backup behavior. |
| list | `com.shomer.list` | 27 | Check that reminders can post; overdue items should remain visible if not. |
| books | `com.shomer.books` | 27 | Accessible EPUB and storage; test large/RTL books. |
| weather | `com.shomer.weather` | 27 | Network for weather updates; distinguish stale, unavailable and confirmed clear alerts. |
| print | `com.shomer.print` | 27 | Printer access on LAN. Prefer verified IPPS and confirm any trust exception. |
| video | `com.shomer.video` | 27 | Grant media access for playback, and authorize deletion separately if needed. |

See the [final Flip 2 acceptance checklist](flip2-final-checklist.md).

See also the [local verification record and work branches](docs/local-checks.md).
