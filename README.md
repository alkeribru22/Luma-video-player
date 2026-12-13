# Luma Video Player

Luma is a lightweight Android app for watching local videos offline. Pick a few files, play one, and return later to continue where you left off. Luma works without an account and has no ads or analytics.

**Android 8.0+ · Java · Version 1.2 · Early build**

[![Download Luma APK](https://img.shields.io/badge/Download_APK-Android_8.0%2B-BAFA91?style=for-the-badge&logo=android)](https://raw.githubusercontent.com/alkeribru22/Luma-video-player/downloads/Luma-1.2-preview.apk)

**[Download Luma 1.2 Preview (.apk)](https://raw.githubusercontent.com/alkeribru22/Luma-video-player/downloads/Luma-1.2-preview.apk)** · Debug-signed build · Untested on physical devices

<details>
<summary>Verify the APK with SHA-256</summary>

`9312a879b6872040bf5e815c751c60eded93d16381e4d2d750160323439219fc`

</details>

## Getting started

1. Download the APK above on your Android device, open it from Downloads, and tap **Install**. Then open Luma.
2. In **Folders**, tap **Allow access** to browse videos grouped by folder. Open a folder to see durations and saved positions. Tap the folder heading or Back to return. Tap **Folders** to refresh.
3. Tap a video in a folder or use **Open video** to play a single file with the system picker.
4. Tap **Library** to return. Partially watched videos show a resume time when playback history is enabled.

## More → Settings

Use the floating bottom bar to switch between **Folders** and **More**. Tap **Settings** in More.

| Section | Options |
| --- | --- |
| Appearance | Green or blue accent |
| Media library | Sort video titles A–Z or Z–A |
| Player | Default to Fit, Fill or Stretch |
| Gestures | Enable or disable double-tap seeking |
| Audio | Enable or mute video sound |
| Subtitle | Open Android caption preferences for compatible embedded tracks |
| General | Remember playback positions |
| About | App version and privacy summary |

You can also choose Luma from **Open with** in a file manager that shares video content with other apps.

## Playback controls

| Action | Control |
| --- | --- |
| Show or hide controls | Tap the video once |
| Pause or continue | Tap the center button |
| Skip back or ahead 10 seconds | Double-tap the left or right half, or use the skip buttons |
| Jump to a specific moment | Drag the timeline |
| Check playback time | Elapsed time is on the left. Tap the right timestamp to switch between total and remaining time |
| Resize the picture | Tap **Fit** for Fit, Fill (crop), or Stretch |
| Zoom freely | Pinch from 50% to 500%. Drag to pan and choose Fit to reset |
| Adjust speed | Tap **1×** and select 0.5×, 0.75×, 1×, 1.25×, 1.5×, or 2× |
| Watch while using another app | Tap **PiP** on devices with picture-in-picture support |

The player uses a dark interface and hides controls automatically during playback.

## Privacy and file access

Folder browsing reads Android’s video index. Android 13 and newer use video permission. On Android 14 and newer, you can limit access to selected videos. Android 8–12 require the older shared storage read permission to browse folders. You can decline and use the system file picker instead. Change access in Android settings under Apps → Luma → Permissions.

Luma requests no internet or write permission. It stores preferences and optional resume positions locally. Older versions may have saved file references and names. For offline playback, choose files already stored on your device.

## Compatibility and troubleshooting

- **A video will not open.** If you moved the file or Android revoked access, add it again. If playback still fails, try an MP4 with H.264 video and AAC audio. The device’s Android media codecs determine which formats work.
- **PiP is missing or unavailable.** Check device support and the app’s picture-in-picture permission in Android settings.
- **The library feels slow.** Large collections can use substantial memory. Try adding fewer videos at a time.

Only indexed videos that Android allows Luma to read appear in Folders. External subtitle files are unsupported. Playback and gestures still need testing on a physical device.

## Build and install

Install JDK 17, Gradle 8.9, and Android SDK Platform 34. Set ANDROID_HOME to your SDK directory. The project uses Android Gradle Plugin 8.7.3 and requires a local Gradle installation because it does not include a Gradle wrapper.

~~~sh
git clone https://github.com/alkeribru22/Luma-video-player.git
cd Luma-video-player
gradle :app:assembleDebug
~~~

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. To install it on a connected Android device with USB debugging enabled and Android SDK Platform-Tools installed, run the following command.

~~~sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
~~~

If an earlier build was signed with a different key, Android may require uninstalling it first. Uninstalling clears the library and playback history.

## Inside the project

| File | Purpose |
| --- | --- |
| [Main.java](app/src/main/java/dev/luma/player/Main.java) | Library, settings, playback, gestures, and saved positions |
| [AndroidManifest.xml](app/src/main/AndroidManifest.xml) | App entry point, video file handling, and picture-in-picture support |
| [app/build.gradle](app/build.gradle) | SDK versions, application ID, and build configuration |

Luma uses Android’s VideoView and MediaPlayer APIs. The project was inspired by [Next Player](https://f-droid.org/packages/dev.anilbeesetti.nextplayer/).

## Reporting issues

[Open an issue](https://github.com/alkeribru22/Luma-video-player/issues) with your device model, Android version, steps to reproduce the problem, and what happened. For playback errors, include the video format and codecs if known. You can leave out personal filenames and videos.
