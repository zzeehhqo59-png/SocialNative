# SocialNative

Independent Android application that displays the real Facebook website in Android System WebView. Not affiliated with Meta or Facebook. It does not implement a Facebook private API or collect Facebook credentials.

## Initial implementation (0.1.0)
- Kotlin, Jetpack Compose, Material 3, AndroidX WebKit dependency; Android 8.0+.
- Native navigation: home, messages, notifications, menu; search and local settings.
- Real HTTPS Facebook URLs; no address bar, custom login form, injected JavaScript, or remote executable filters.
- System theme or local light/dark shell; website theme controlled by the website.
- File chooser, video fullscreen, origin-checked camera/microphone permission prompts, explicit external link handoff.
- Local cache clearing, session cookie persistence, WebView history and state restoration, page error recovery.
- No analytics, separate backend, or background polling.

## What has NOT been verified
- Facebook login / MFA, posting, feed smoothness, upload, Messenger, notifications page, calls and fullscreen video on actual Android hardware.
- Background push notifications or incoming call delivery: not implemented.
- WebRTC / Meta calling compatibility: unknown, do not claim supported.
- Downloads currently open the external browser with confirmation; no authenticated in-app downloader.
- Native shell theme uses local SharedPreferences; DataStore and ViewModel migration are future work.
- Website content is still Facebook's HTML. No guarantee that navigation endpoints remain available.
- No ad blocking or unsupported API; review applicable Meta terms and distribution requirements before publishing.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
GitHub Actions installs the pinned Gradle version and uploads the debug APK if checks pass. A debug APK is for compatibility testing, not a production release.

## Acceptance gates
1. Build, unit test and lint pass.
2. Login, MFA, feed, post, reaction, comments, Thai language, back navigation and session persistence verified on Android.
3. Messages, video and file uploads verified.
4. Measure startup, memory, scrolling, network and battery against official apps.
5. Investigate notification and call availability without unauthorized automated collection or bypass.
6. Security review and signed release build after approval.
