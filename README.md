# Shomer Launcher

Package id: com.shomer.launcher.

A home screen for the TCL Flip 2 (240x320, keypad only, Android 11), built from scratch.
Fully D-pad driven; the key handling follows the shared thooton focus logic used by the other
Shomer apps (common/ui BaseActivity / SelectableAdapter, print's Screen stack, list's menu-on-release).

## ROM requirements

- Install the ordinary `com.shomer.launcher` APK. No platform signing, privileged-app placement or privapp-permissions XML is needed for the Home screen. Preserve its accepted signer for app updates.
- Set this app as the intended **Home** launcher through the ROM's default Home configuration or Android's Home picker. Keep a recoverable Home route until the Flip 2 passes keypad/boot acceptance. Do not remove stock system services merely because their launcher icons are filtered.
- Provide Shomer Phone, Messages, Contacts, Calendar and Settings for their dock, shortcuts and calls. Some links target those package names explicitly and do not fall back to stock UIs. Keep Android system Settings and providers for system dialogs, documents and contact data even if the stock icons are hidden.
- Notification badges and Alerts use the Android notification listener only when access is granted. Badges count active clearable notifications using the publisher-provided count or inbox items when available, without double-counting grouped children; an unknown summary shows a dot. They are not guaranteed mailbox unread totals. The DND tile and brightness settings require their separate Android access, and direct calls need the phone permission. The launcher can open without those grants. Do not grant them blanket access or read personal notifications for testing.
- Home dock arrows and softkeys open Alerts or Apps as before. Drawer D-pad traversal stops at its ends, with Left from the first grid app (or first list page) returning Home. Enable Apps → Loop to Home in Home settings to also return Home from the first Up and final Right/Down boundaries. Softkeys keep their original page and Home behavior. Preserve real D-pad, Back, OK and left/right soft-key delivery. Verify launcher selection, dock and drawer focus, End/Home behavior, Flip open/close and the missing-companion behavior on actual hardware.

## Build and test

Use JDK 17, Android SDK 34, Build Tools 34.0.0 and Gradle 8.7.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

The **Launcher tests** workflow runs the JVM checks, installs the debug launcher and a disposable two-entry fixture on Android 11, then checks D-pad focus in Apps and return to Home. It grants notification access only on the disposable emulator for synthetic grouped/inbox notification tests, revokes it at completion, and does not replace default Home, use real data, or publish APKs. Release packaging and physical Flip 2 testing remain manual.

## Standalone suite checks

See the [app compatibility and setup table](docs/standalone-compatibility.md) and
[pending Flip 2 acceptance checklist](docs/flip2-final-checklist.md). The table
records configured minimum API levels, not a claim that an APK passed hardware
testing. Use only the intended Shomer build variant; final release signing and
the physical-device pass remain separate.
