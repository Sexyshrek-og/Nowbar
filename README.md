# Nowbar (Android)

1. Install Android Studio, choose File > Open, select this folder, let Gradle sync.
2. Plug in your phone (USB debugging on) and press Run, or Build > Build APK(s) and copy the APK to your phone.
3. Allow notifications and microphone when asked.

On Android 16 (One UI 8) the ongoing notification is flagged as a promoted live update, so it can appear as a
status bar chip and on the lock screen. Samsung's own Now Bar is a private One UI feature that third-party apps
cannot draw into directly, so this is the closest supported version.

## Build without a PC (GitHub)
1. Create a free GitHub repo and upload everything in this folder, including the hidden .github folder.
2. Open the Actions tab, run "Build APK" (it also runs on every upload).
3. When it finishes, open the run and download the Nowbar-APK artifact, unzip it, and install the APK.
