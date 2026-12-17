# SafePath UNIMAS

SafePath is a TMT3703 Android project for Apex Apps. It combines a campus spot feed, owner-managed reports, a local trusted-contact list, and a one-time Safe Walk location link. Use fictional records and contacts for development and assessment.

## Open and run

1. Extract the archive and open the `SafePathUNIMAS` folder containing `settings.gradle.kts` in Android Studio.
2. Install Android SDK Platform 35 in SDK Manager. Use a Gradle JDK compatible with Gradle 9.6.0 / AGP 9.5.3 (JDK 21, such as Android Studio's bundled JetBrains Runtime 21; `gradle/gradle-daemon-jvm.properties` selects Java 21 automatically). Keep the Gradle wrapper.
3. Let the Gradle sync finish. In Device Manager create an Android 14 / API 34 virtual device using a Google APIs or Google Play image.
4. Run the `app` configuration. With `app/google-services.json` present, the app connects to the `safepath-unimas` Firebase project; without `app/google-services.json`, the feed automatically starts in **Demo Mode** (demo report changes live in memory and reset when the app process restarts, while Room contacts persist on that device).
5. To build from the project root, run `.\gradlew.bat :app:assembleDebug` on Windows PowerShell or `./gradlew :app:assembleDebug` on macOS/Linux. Android Studio writes the APK to `app/build/outputs/apk/debug/`.

## Group Firebase setup

Member B registers Android application ID `com.apexapps.safepath` in the group's Firebase project (`safepath-unimas`), enables Anonymous Authentication, creates Firestore, and publishes the reviewed `firestore.rules` from this project to the group's test backend. Each teammate uses the shared Android configuration file at `app/google-services.json`, syncs, and rebuilds. Keep passwords, service-account keys and signing files outside the source archive. Removing `app/google-services.json` allows building and testing offline in Demo Mode.

Start a test from separate app installations on separate devices or emulators. Post one fictional report on the first device. Find it and acknowledge it on the second device. Check that the count increases once per account and that only the author can edit/delete it from My Reports. Reinstalling or clearing app data can create a different anonymous account, so use separate installs for ownership tests and keep the author's install when testing edits.

## Member files

Kotlin files live under `app/src/main/java/com/apexapps/safepath/`.

| Member | Owner files | Task |
|---|---|---|
| A | `TrustedContactsActivity.kt`, `TrustedContactStore.kt`, shared bottom navigation | Room contact CRUD and team integration |
| B | `ReportSpotActivity.kt`, `SpotReportRepository.kt`, `firestore.rules` | Report validation, Firebase setup, create and shared storage contract |
| C | `SafeWalkActivity.kt`, `LocationTracker.kt` | Foreground location and a one-time Sharesheet link |
| D | `SpotListActivity.kt`, `SpotFeedViewModel.kt`, report-category icons | Launcher, feed, filters, menu and acknowledgements |
| E | `MyReportsActivity.kt`, `MyReportsManager.kt` | Owner-only list, edits and deletion |

Member A owns integration for `SafePathActivity.kt` and `app/src/main/res/layout/view_bottom_navigation.xml`. To change a screen made with Android Views, edit the named Activity. To edit the XML navigation bar, open its layout in Android Studio and select **Code** or **Split**.

## Course submission details

Group repository URL: https://github.com/Battlestrike4664/MOBILE-APP-PROJECT.git

Open the course submission instructions before naming release artifacts. Build and sign the release bundle and APK with the group's own signing key. Test the APK on a clean API 34 device. The source archive should exclude generated build and Gradle cache directories. Disclose starter code and AI assistance in the final report and record each member's actual contributions and tests.
