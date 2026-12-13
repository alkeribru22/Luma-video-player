# Luma Video Player

Luma is a lightweight Android app for watching local videos and listening to music offline. Pick a few files, play one, and return later to continue where you left off. Luma works without an account and has no ads or analytics.

**Android 8.0+ · Java · Version 1.6 · Early build**

[![Download Luma APK](https://img.shields.io/badge/Download_APK-Android_8.0%2B-BAFA91?style=for-the-badge&logo=android)](https://raw.githubusercontent.com/alkeribru22/Luma-video-player/downloads/Luma-1.6-preview.apk)

**[Download Luma 1.6 Preview (.apk)](https://raw.githubusercontent.com/alkeribru22/Luma-video-player/downloads/Luma-1.6-preview.apk)** · Debug-signed build · Untested on physical devices

<details>
<summary>Verify the APK with SHA-256</summary>

`4d153814627faaf9b610c1b86b39c86470884b4466b6fdbeb9f7c04ea592019f`

</details>

## Getting started

1. Download the APK above on your Android device, open it from Downloads, and tap **Install**. Then open Luma.
2. In **Folders**, tap **Allow access** to browse videos grouped by folder. Open a folder to see durations and saved positions. Tap the back arrow or use Android Back to return. Tap the refresh icon to rescan, or the sort icon to change the order.
3. Tap a video to play it. If you prefer to skip library access, tap **Choose files manually**.
4. Tap the back arrow to return. Partially watched videos show a resume time when playback history is enabled.

**Fill screen** uses the full display, including the cutout area where Android allows it. The image keeps its proportions and the edges may be cropped. Existing size preferences are preserved. To change them, open **More → Settings → Player → Default video size**. Choose **Best fit** to see the full frame. Borders in the video file itself may require extra pinch zoom.

Video rows and folders show previews when Android can decode them. Manage these under **Media library → Thumbnails** and **Media library → Folders**.

## More → Settings

Use the floating bottom bar to switch between **Folders**, **Music** and **More**. Tap **Settings** in More.

| Section | Options |
| --- | --- |
| Appearance | Dark, AMOLED black, Light or Follow system, with green or blue accents |
| Media library | Last played and New badges, scan folders, history, thumbnails and sorting |
| Player | Material You controls, timeout, size, resume, speed, autoplay, tunneling, PiP, background play, brightness memory, track memory and orientation |
| Gestures | Independent seek, brightness and volume sensitivity, pinch, pan, double-tap, long press and skip interval |
| Audio | Language, focus, pause on disconnect, system volume panel, stereo balance and boost |
| Music player | Choose songs, shuffle, repeat, playback speed and background play |
| Subtitle | Language, encoding, system captions, font, bold, size, background, embedded styles and position |
| General | Import, export, cache deletion, history clearing, startup screen and reset |
| About | Version, update check and an empty Donation section |

### Music and background play

Tap the center **Music** tab and choose **Allow music access**. Android 13 and later ask for audio access separately from video access. Older versions use shared storage read access. Only folders with indexed audio appear.

Open a folder and tap a song to start there with the folder as your queue. The list shows artist and duration, and the player displays embedded artwork when available. To select individual tracks instead, use **More → Choose audio files**. Use **Queue** and the previous and next buttons to navigate. Music background playback defaults to on. Video background playback is opt-in under Player. Press Home to continue listening. Returning to the library ends playback. Background playback uses a media foreground service and a wake lock. Android may restrict notification visibility.

### Library and settings backups

**New** marks videos added within seven days. **Watch history** lists up to 100 recently played videos. Manage folders controls which indexed folders appear in the library. Hybrid smart samples frames around the chosen position and later in the clip to avoid very dark or bright previews.

Use **General → Export settings** to save JSON. Import validates the values and asks before replacing preferences. Backups omit history, media paths, folder exclusions, per-file selections and saved brightness. Reset keeps history and files. Delete thumbnail cache clears Luma’s in-memory previews.

### Audio and subtitles

Select **Tracks → Open SRT or WebVTT file** during playback. Set the encoding before opening a file. Turn off system caption style and embedded styles to prioritize your own font and background. Preferred languages depend on track metadata. Android hardware and output devices determine whether tunneling, stereo processing and volume boost are available. Boost defaults to off. Start at low volume.

You can also choose Luma from **Open with** in a file manager that shares video content with other apps.

## Playback controls

| Action | Control |
| --- | --- |
| Show or hide controls | Tap the video once |
| Pause or continue | Tap the center button |
| Skip back or ahead (default 10 seconds) | Double-tap the left or right half, or use the skip buttons |
| Jump to a specific moment | Drag the timeline |
| Check playback time | Elapsed time is on the left. Tap the right timestamp to switch between total and remaining time |
| Resize the picture | Choose Best fit, Fill screen, Stretch or 100% original (1:1 pixels) |
| Zoom freely | Pinch to 400% and pan with two fingers. Fill screen and Stretch stop at 100% when zooming out. Other modes allow 25% |
| Temporary 2× speed | Hold the picture, then release to restore speed |
| Seek | Swipe horizontally and release to jump |
| Brightness and volume | Swipe vertically on the left for window brightness or on the right for system media volume |
| Audio and captions | Tap Tracks to choose supported embedded tracks |
| Orientation | Tap Rotate to switch portrait and landscape |
| Adjust speed | Tap **1×** and select 0.5×, 0.75×, 1×, 1.25×, 1.5×, or 2× |
| Watch while using another app | Tap **PiP** on devices with picture-in-picture support |

The player uses a dark interface and hides controls automatically during playback.

## Privacy and file access

Folder browsing reads Android’s video index. Android 13 and newer use video permission. On Android 14 and newer, you can limit access to selected videos. Android 8–12 require the older shared storage read permission to browse folders. You can decline and use the system file picker instead. Change access in Android settings under Apps → Luma → Permissions.

Luma uses internet permission for **More → Settings → About → Check for updates**. This manual check reads version.txt from the GitHub downloads branch. If a newer preview exists you can open the APK download in a browser. Installation requires your approval. Local playback works offline. Preferences, watch history, track choices and resume positions are local. Audio settings permission supports audio processing. Older versions may have saved file references and names. For offline playback, choose files already stored on your device.

## Compatibility and troubleshooting

- **A video will not open.** If you moved the file or Android revoked access, add it again. If playback still fails, try an MP4 with H.264 video and AAC audio. The device’s Android media codecs determine which formats work.
- **PiP is missing or unavailable.** Check device support and the app’s picture-in-picture permission in Android settings.
- **The library feels slow.** Large collections can use substantial memory. Try adding fewer videos at a time.

Only indexed videos that Android allows Luma to read appear in Folders. External subtitle loading supports SRT and WebVTT. Playback and gestures still need testing on a physical device.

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

Luma uses AndroidX Media3 ExoPlayer 1.4.1. The project was inspired by [Next Player](https://f-droid.org/packages/dev.anilbeesetti.nextplayer/).

## Reporting issues

[Open an issue](https://github.com/alkeribru22/Luma-video-player/issues) with your device model, Android version, steps to reproduce the problem, and what happened. For playback errors, include the video format and codecs if known. You can leave out personal filenames and videos.
