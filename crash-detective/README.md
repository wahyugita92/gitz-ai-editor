# Gitz Crash Detective

Standalone Android logcat report analyzer for diagnosing crashes in Gitz AI Editor.

- Minimum Android version: 8.1 (API 27)
- Target package analyzed: `com.gitz.aieditor`
- Imports a logcat text file through Android's Storage Access Framework.
- Detects common crash signatures and exports a shareable text report.

## Important limitation

Android applications cannot freely read another application's full logcat stream on modern Android versions. This app therefore analyzes a log file that the user explicitly imports. Capture the log with Android Platform Tools (ADB) from a computer, then open the resulting `gitz-crash.txt` file in the app.

## Build

From the repository root:

```bash
gradle --no-daemon -p crash-detective assembleDebug
```
