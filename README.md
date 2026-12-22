# Lurt for Android

The same browser as the desktop build, one address bar wide: the platform's WebView
underneath, and a chrome written as a web page so it is the same interface.

## What is here

- `assets/ui/index.html` — the bar, the tabs and the panels.
- `assets/ui/start.html` — the new tab page: clock, one search box, eight tiles, Bing's
  picture of the day behind them.
- `assets/block.txt` — the block list, host names only, checked before a request leaves.
- `java/com/lurt/mobile/MainActivity.java` — windows, tabs, navigation, downloads.
- `java/com/lurt/mobile/Blocker.java` — the block list.
- `java/com/lurt/mobile/Scripts.java` — user scripts from the app's `scripts` folder.
- `java/com/lurt/mobile/Store.java` — settings, bookmarks, history, downloads.

## Building

Nothing but the Android SDK is needed: the workflow in `.github/workflows/build.yml`
builds a debug APK on every push and leaves it as an artifact. Locally,
`gradle :app:assembleDebug`.
