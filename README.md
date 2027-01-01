<p align="center">
<img src="app/src/main/res/playstore-icon.png" width=150>
</p>

<h1 align="center"><b>📱 HomeFeed - RSS Widget</b></h1>
<h4 align="center">A customizable RSS feed widget</h3>
<p align="center">

<div align="center" style="display: flex; justify-content: center; align-items: flex-start; gap: 12px; flex-wrap: wrap;">
    <a href="https://play.google.com/store/apps/details?id=com.byterdevs.rsswidget">
    <img src="https://raw.githubusercontent.com/pioug/google-play-badges/84247f16ddb0ebd9cfc2459085c2b6c7a43f3237/svg/en.svg" width="240" alt="Get it on Google Play"/>
  </a>
  <br/>
  <a href="https://f-droid.org/packages/com.byterdevs.rsswidget">
    <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" width="170" alt="Get it on F-Droid"/>
  </a>
  <a href="https://github.com/byter11/rss-widget/releases">
    <img src="assets/get-it-on-github.png" height="64" alt="Get it on Github" />
  </a>
  <br/>
</div>


## Features

- <b>Multi-Feed Support:</b> Consolidate multiple RSS and Atom feeds into a single, unified widget for a centralized news experience.
- <b>In-App Article Viewer:</b> Read articles in a theme-aware WebView with a compact toolbar for Back, Refresh, Open in browser, Reader mode, Invert colors, Bookmark, and Share. Links stay in the viewer with a warning before leaving the current site.
- <b>Reader Mode & Bookmarks:</b> Distraction-free reader view, persistent bookmarks, and a bookmark filter right on the widget header.
- <b>Rich Media Support:</b> High-quality image integration, including fallback to images embedded in `content:encoded`.
- <b>Material You Design:</b> Full support for Material Design 3 and dynamic coloring, automatically adapting to your system wallpaper and theme.
- <b>Backup & Restore:</b> Export and restore feeds, widget settings, and bookmarks as JSON, with support for older feed-only backups.
- <b>Debug Logs:</b> Optional debug mode with per-widget refresh logs and a themed Logs screen.

<b>Customization & Controls:</b>

- <b>Visual Flexibility:</b> Adjust widget opacity, customize headers, choose Normal or Bold title weight, set custom title/description colors, and toggle descriptions, images, and article sources.
- <b>Reading Management:</b> Optional dimming or hiding of read articles, bookmark filtering, 24-hour time, feed-title source labels, and flexible timestamp formats.
- <b>Advanced Refreshing:</b> Set custom background refresh intervals, active hours, or use a manual refresh button that can be hidden for a more minimalist look.
- <b>Data Persistence:</b> Built for reliability with local data storage, serialized background refreshes, and optimized network handling.

## Screenshots

| | | |
|---|---|---|
| ![](fastlane/metadata/android/en-US/images/phoneScreenshots/config.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/light.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/dark.png) |
| ![](fastlane/metadata/android/en-US/images/phoneScreenshots/compact.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/images.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/reader.png) |
| ![](fastlane/metadata/android/en-US/images/phoneScreenshots/webview.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/logs.png) | |

## Getting Started

### Prerequisites

- Android Studio Hedgehog or newer
- Android device or emulator (API 33+)

### Building

Clone the repository and open in Android Studio:

```sh
git clone https://github.com/yourusername/rsswidget.git
cd rsswidget
```

Build and run using Android Studio or:

```sh
./gradlew assembleDebug
```

## Dependencies

- AndroidX Core, AppCompat
- Material Components
- [Rome](https://rometools.github.io/rome/) (RSS parsing)
- [PrettyTime](https://www.ocpsoft.org/prettytime/) (date formatting)

## License

This project is licensed under the [Apache License 2.0](LICENSE).

## Acknowledgements

- [Rome](https://rometools.github.io/rome/)
- [PrettyTime](https://www.ocpsoft.org/prettytime/)
- AndroidX, Material Components
- [Readability.js](https://github.com/mozilla/readability)
