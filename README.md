# Luma

Android 8+ local video player. Choose Add videos, select one or more documents, then tap a row to play. Tap the video to toggle controls. Double tap left or right to jump ten seconds. Use the speed button to change playback rate. PiP appears on compatible devices. Removing a row leaves the original file intact.

Uses Android VideoView and device codecs. Android 8.0 skips thumbnail extraction. No network or broad storage permission. Large libraries may consume substantial memory. No external subtitle loading or automatic folder scanning.

## Build

Use JDK 17, Gradle 8.9 and Android SDK 34. From this directory run gradle :app:assembleDebug or import into Android Studio with local Gradle 8.9. No wrapper or signing key included. A locally signed build may require uninstalling the supplied test APK first, which clears the library.

## Device checks

Try a local H.264/AAC MP4, pause, seek, rotate, switch apps, check resume after returning to Library, test PiP, and remove the entry. Check that unsupported files show an error.
