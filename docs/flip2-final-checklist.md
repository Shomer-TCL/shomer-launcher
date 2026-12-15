# Flip 2 final acceptance (deferred; not run)
Record the hardware model, stock/managed ROM, Android/build version, package version, tester, result, and reproduction details. Use disposable test data, a spare phone, no production credentials, and a recovery copy. Do this only after implementation and local tests are closed.

| Area | Test before distribution |
| --- | --- |
| Shared keypad behavior | Cold launch, every visible action reachable, one focus move per key, focus restored after overlay, long vs short press, back/soft keys, rotate if supported, denied permissions, clean/migrated installs, low storage and interruption. |
| Launcher and core communication | Persist app layout and hidden items across disable/re-enable; Bluetooth rejected/external toggles; disabled/missing companion apps; default dialer/SMS role changes; call, missed call, voicemail, MMS and group MMS; VCF backup/restore, cancellation and account selection. |
| Clock, List and Notes | Reboot, Doze/DND/lock screen, DST, permission denial, snooze/dismiss, overdue reminders, malformed note file and backup recovery. |
| Siddur and Calendar | Hebrew rollover for selected city, DST/high latitude, missing zmanim, Israel/diaspora, GPS denied, reading-only without calendar access. |
| Authenticator and D-Mail | Dummy OTP vault, wrong password, interrupted write, legacy restoration and import review. Test every mail privacy flavor with controlled fixtures and remote content off. |
| Camera, Recorder, Gallery, Music, Video, Books | QR and optical lens behavior, logs contain no payload; external recorder interruption; SD/permissions, large/RTL book, media delete/trash/restore, playback resume and approved media clients. |
| Maps, Weather, Print, Files | Offline maps and interrupted downloads; no-alert vs stale and unavailable; validated and self-signed printer opt-in; legacy FTP mode as documented and explicit network destinations. |

## Launcher follow-up
- Preview a Home dock move, interrupt with a package refresh or leave and return. Check that only Place saves it, Back restores the original order, and disappearing apps never transfer a held action to another app.
- Change availability while Home or its options are open. Verify D-pad focus follows the same app when it survives, and Move does not retarget an app that took the old slot.
- Before dawn on a weekday, select a city whose civil date differs from the device clock. Check that the card uses that city’s sunrise and displays the time in the device’s zone.
- With access denied or revoked, verify that the brightness track only shows the value Android reports. Confirm Alerts and the Home clock refresh after returning from another app.

## Release boundary
Only the owner creates and uses the release key. Verify package/version/certificate and migration plan before public distribution. Do not enable GitHub Actions. Consult the repository’s rights/notice before distributing private-use APKs. No APK installation or hardware tests occurred during this implementation.
