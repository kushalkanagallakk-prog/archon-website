# ARCHON for Android

Native Kotlin Android app for the ARCHON personal assistant.

## Build an APK with GitHub Actions

The workflow is at .github/workflows/android-build.yml.

1. Open the repository's **Actions** tab.
2. Select **Build ARCHON Android APK**.
3. Select **Run workflow**.
4. When the run succeeds, open the run and download the **archon-debug-apk** artifact.
5. Extract it and install app-debug.apk on your Android phone.

The workflow compiles the Android project in GitHub's hosted runner. Android Studio is not required on your PC for this cloud build.

## Enable the two wake phrases

ARCHON uses Picovoice Porcupine for on-device wake-word detection.

1. Create or sign in to a Picovoice account at https://console.picovoice.ai/.
2. Copy your AccessKey.
3. Create two custom English wake-word models for Android:
   - “Hey Archon”
   - “Archon”
4. Download the Android .ppn model files.
5. Add them to app/src/main/assets/wakewords/ using these exact names:
   - hey_archon_android.ppn
   - archon_android.ppn
6. Commit the two model files and run the GitHub Actions workflow again.
7. Open ARCHON on the phone, paste the AccessKey, save it, grant microphone and notification permissions, and tap **START ALWAYS-ON LISTENING**.

**Never commit your Picovoice AccessKey to GitHub.** The key is entered and stored locally inside the installed app.

## Current build scope

This first milestone includes:
- Dark ARCHON setup screen.
- Persistent microphone foreground service and ongoing notification with a Stop action.
- Porcupine integration for the two custom wake phrases.
- Speech recognition after wake-up.
- Spoken responses through Android TextToSpeech.

The current spoken response confirms the captured phrase. A connected AI backend, conversational memory, app actions, calls, and messaging are future milestones; they are not implemented yet.

## Screen-off and Android limitations

The microphone service must be started by the user while ARCHON is visible and microphone permission is granted. Android restricts starting microphone foreground services from the background. After it is started, the foreground service is designed to keep wake-word detection running while the screen is off, but battery managers and HyperOS may still stop it. For testing on a POCO F7, allow ARCHON background/autostart activity and set its battery usage to unrestricted where those settings are available.

Continuous microphone monitoring and its partial wake lock use battery. The persistent notification provides a Stop action. ARCHON does not bypass the lock screen, payment protections, or other Android security boundaries.
