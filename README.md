<p align="center">
  <img src="phone/src/main/assets/jellycine_logo.png" alt="JellyCine" width="200">
</p>

<h1 align="center">JellyCine</h1>

<p align="center">
   A Jetpack Compose based client for <strong>Jellyfin</strong> and <strong>Emby</strong> — designed for phone, TV, and beyond.
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.jellycine.app">
    <img src="https://img.shields.io/badge/Google_Play-Download-34A853?style=for-the-badge&logo=google-play&logoColor=white" alt="Google Play">
  </a>
  <a href="https://github.com/sureshfizzy/JellyCine/releases">
    <img src="https://img.shields.io/badge/GitHub-APK_Download-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Releases">
  </a>
</p>

<p align="center">
  <a href="https://www.buymeacoffee.com/Sureshfizzy">
    <img src="https://img.shields.io/badge/Buy_Me_A_Coffee-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black" alt="Buy Me A Coffee">
  </a>
  <a href="https://www.patreon.com/c/sureshs/membership">
    <img src="https://img.shields.io/badge/Patreon-FF424D?style=for-the-badge&logo=patreon&logoColor=white" alt="Patreon">
  </a>
</p>

---

## Screenshots

### Phone

<div align="center">
  <img src="docs/screenshots/home-smart-rows.jpg" alt="Smart rows on Home" width="18%" />
  <img src="docs/screenshots/discover.jpg" alt="Discover" width="18%" />
  <img src="docs/screenshots/suggestions.jpg" alt="Search suggestions" width="18%" />
  <img src="docs/screenshots/memory.jpg" alt="Memory" width="18%" />
  <img src="docs/screenshots/screen-time.jpg" alt="Screen Time" width="18%" />
</div>

<div align="center">
  <img src="docs/screenshots/library-tabs-for-you.jpg" alt="Library Tabs" width="18%" />
  <img src="docs/screenshots/library-spotlight.jpg" alt="Library Spotlight" width="18%" />
  <img src="docs/screenshots/library-tabs-genres.jpg" alt="Genres" width="18%" />
  <img src="docs/screenshots/settings-home-layout.jpg" alt="Home Layout" width="18%" />
  <img src="docs/screenshots/settings-interface.jpg" alt="Interface settings" width="18%" />
</div>

<br>

<details>
<summary><b>TV</b></summary>

<div align="center">
  <img src="docs/screenshots/tv-home.jpg" alt="TV Home" width="48%" />
  <img src="docs/screenshots/tv-movies.jpg" alt="TV Movies" width="48%" />
</div>

<div align="center">
  <img src="docs/screenshots/tv-shows.jpg" alt="TV Shows" width="48%" />
  <img src="docs/screenshots/tv-discover.jpg" alt="TV Discover" width="48%" />
</div>

<div align="center">
  <img src="docs/screenshots/tv-search.jpg" alt="TV Search" width="48%" />
  <img src="docs/screenshots/tv-detail.jpg" alt="TV Details" width="48%" />
</div>

<div align="center">
  <img src="docs/screenshots/tv-favorites.jpg" alt="TV Favorites" width="48%" />
  <img src="docs/screenshots/tv-memory.jpg" alt="TV Memory" width="48%" />
</div>

<div align="center">
  <img src="docs/screenshots/tv-screentime.jpg" alt="TV Screen Time" width="48%" />
</div>

</details>

---

## Smart Recommendations

Smart rows on Home and in your movie and TV libraries learn what you like from your watch history. Your taste is worked out on your device, and nothing is sent to an outside service.

- Your taste comes from what you favorite, finish, rewatch or start. Recent watching counts more, and a movie you drop early counts against its genre
- With little history, ratings decide. Your taste takes over as you watch more
- **Top Picks for You** shows titles you haven't watched that fit your taste best, mixed across genres
- Genre and theme rows follow, with your best matching genres first. Seasonal rows only appear in season
- Rows you open more often show up more, and two low-ranked rows are slipped in on purpose so you find new things
- The mix changes once a day, and a row only shows if it has enough titles

---

## Layouts

Choose how Home and your libraries look in **Settings → Interface**.

- **Home:** show Recently Added as Libraries, Mixed, Tabs or By date, and hide titles you've already watched
- **Libraries:** open movies and TV shows as Tabs (For You, Genres, All) or as a Spotlight with featured titles on top

## Memory

A look back at what you've watched.

- **This week:** how long you watched, compared with last week
- **Your taste:** your top genres, when you watch most, and top picks from each genre
- **On this day:** what you watched on today's date in past years, when there is something to show

## Screen Time

See how much you watch, by week, month or year. Tap the card at the top of Memory to open it.

- **Charts:** your time per day, split into shows and movies, and how it changed from the last period
- **Peak Hours:** whether you watch in the morning, afternoon, evening or at night
- **Watched list:** everything you watched, which you can filter by tapping a day or a time of day

---

## More Features

- Custom MPV player with HDR10, HDR10+ and Dolby Vision, ExoPlayer fallback and Google Cast
- In-app trailers, For You, Favorites and Awards, immersive search
- Home and Library layouts you can choose
- Seerr support
- Offline downloads with quality and audio track choice
- TV interface for D-pad and remote
- Jellyfin and Emby, Discord Rich Presence and an Admin Panel

---

## Platforms

| Platform | Status |
|----------|--------|
| Android Phone | Stable |
| Android TV | Stable |
| iOS | In Development |

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Kotlin 2.4, Coroutines, Flow |
| UI | Compose Multiplatform + Material 3 |
| DI | Hilt + KSP (Android) |
| Networking | Ktor 3 (OkHttp 5 on Android, Darwin on iOS) |
| Images | Coil 3 |
| Player | MPV (primary), Media3 ExoPlayer (fallback) |
| Multiplatform | Kotlin Multiplatform (Android + iOS) |

## Project Structure

```
phone/       — Android phone app: navigation, Cast, downloads, Discord, MPV player
tv/          — TV screens and D-pad navigation (Kotlin Multiplatform library)
  android/   — Android TV app that uses the tv module
shared/      — Compose UI for Android and iOS: Home, Memory, Screen Time, search,
               detail, player screens, theme and smart row recommendations
data/        — Jellyfin and Emby API, repositories, models and storage
core/        — Android player core (MPV, ExoPlayer, native code), auth and logging
ios/         — iOS app: Xcode project, SwiftUI host and MPV player
docs/        — Screenshots
```

---

## Getting Started

### Prerequisites

- Android Studio (latest stable)
- JDK 17
- Android SDK API 37 (the app supports Android 8.1 and up)
- Xcode, for the iOS app

### Build

```bash
# Phone
./gradlew :phone:assembleDebug

# TV
./gradlew :tv:android:assembleDebug
```

APK naming: `jellycine-phone-{debug|release}-<version>.apk` and `jellycine-tv-{debug|release}-<version>.apk`

For iOS, open `ios/JellyCine.xcodeproj` in Xcode and run. The build step runs Gradle to build the shared framework.

### Discord Rich Presence

Rich Presence shows the title you are playing on your Discord profile. It uses Discord’s Social SDK, shipped as `discord_partner_sdk.aar`.

That file is not in this repository. Discord’s [Social SDK Terms](https://support-dev.discord.com/hc/en-us/articles/30225844245271) allow the SDK inside an application. They do not allow publishing the SDK binary itself.

Official releases are built with the file present, so those APKs include Rich Presence. A clone does not, until you add it.

If the file is missing, the app still builds and runs. Gradle skips the Discord native library. Settings → Connections shows Seerr only, and playback does not start Rich Presence.

#### Add the SDK

The download is the same SDK for every Discord application. You do not need to change JellyCine’s application id. That id already lives in `DiscordRpcManager`.

1. Open the [Discord Developer Portal](https://discord.com/developers/applications) and sign in.
2. Open an application you manage. If you have none, create one and assign it to a [developer team](https://discord.com/developers/teams).
3. In that app’s sidebar, open **Discord Social SDK → Getting Started**, fill in the form, and submit it. Downloads stay locked until this is done.
4. Open **Discord Social SDK → Downloads**.
5. Pick the latest version and download the Android package. The file you need is `discord_partner_sdk.aar`. If the download is a zip, take that `.aar` out of the archive.
6. Copy it to this exact path, with this exact name:

```text
core/libs/discord_partner_sdk.aar
```

7. Sync Gradle, or rebuild from the repo root:

```bash
./gradlew :phone:assembleDebug
```

After you install that build, Discord is under **Settings → Connections**. The Discord app has to be installed on the device for the activity to show on your profile.

#### Update the SDK

1. Download a newer Android package from the same Downloads page.
2. Replace `core/libs/discord_partner_sdk.aar`. Do not rename it.
3. Clean `:core` so the previous native build is not reused, then rebuild:

```bash
./gradlew :core:clean :phone:assembleDebug
```

---

## Translating

<a href="https://weblate.jellycine.org/engage/jellycine/">
<img src="https://weblate.jellycine.org/widget/jellycine/multi-auto.svg" alt="Translation status" />
</a>

Help translate JellyCine into your language on [Weblate](https://weblate.jellycine.org/engage/jellycine/).

---

## Contributing

Issues and pull requests are welcome. For large feature work, open an issue first to align on scope.

For community discussions and support, see [Discussions](https://github.com/sureshfizzy/JellyCine/discussions).

---

## Privacy

See [PRIVACY](PRIVACY) for the current privacy policy.

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).