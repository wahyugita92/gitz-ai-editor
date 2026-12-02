# Gitz AI Editor

An Android video editor focused on making talking-head editing easier, with online automatic transcription and offline caption editing.

## Current features
- Import and preview a video from device storage
- Auto Caption using Groq Whisper Large V3 Turbo with Indonesian as the default language
- Word-level timestamps for animated captions
- Manual caption text correction
- Caption font, color, position, and animation controls
- Preview and export editing workflow
- Android 8.1+ (API 27), Kotlin, Jetpack Compose, and Media3

## Auto Caption setup
1. Create a free Groq account at https://console.groq.com/.
2. Create an API key in the Groq console.
3. Open Gitz AI Editor settings and save the key.
4. Select a video and tap **Buat Auto Caption**.

The app sends extracted audio only, in short WAV chunks, to Groq. It does not upload the full video. The API key is encrypted locally with Android Keystore and is not embedded in the APK or repository.

Groq's free tier has usage and rate limits that may change. When the account reaches its limit, Auto Caption will show an error and can be retried after the limit resets. Manual caption editing, styling, preview, and export do not require the transcription API or internet access.

## Build
GitHub Actions builds a debug APK on every push to `main`, and can also be started manually from the Actions tab.
