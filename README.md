# Janus

A small, fast Android app for retro handhelds that looks through your game library and offers you one game to play. It's built for anyone who has more games than they know what to do with.

- **Rolls one game at a time.** It picks a random system first, then a random game in it, so a 2,000-game SNES folder doesn't crowd out your 15 Switch ports. From there you can **Play**, **Reroll**, choose **Not tonight** or choose **Never**.
- **Roguelike mode (optional).** Janus deals three games from different systems and you pick one. You get 2 rerolls per draw, refilled when you play a pick and once a day. Playing picks in a row builds a run; skipping a draw ends it. Janus remembers your best run.
- **Journey mode (optional).** Mark games Tried, Playing, Beaten or Dropped, rate them out of 5 and add notes. The Journey tab shows how much of your library you've explored, overall and per system, milestones you've earned, and a timeline of what you've played and finished.
- **RetroAchievements (optional).** Connect your account with your username and Web API key to see achievement progress on each game, along with beaten and mastered awards. Cartridge games are matched by ROM hash, others by title. In Journey mode, a beaten or mastered award marks the game Beaten.
- **Knows what you've played.** It checks for save files and save states (RetroArch, DraStic, DuckStation, melonDS and others), ES-DE play counts, and games you launched from Janus. You can override any of these per game, and choose whether played games stay in the pool.
- **Launches games directly** using ES-DE's emulator definitions, so it works with whatever emulators you have installed. If ES-DE is set up, Janus reuses its emulator choices, scraped names and box art.
- **Works with any setup.** It supports any `ROMs/<system>` folder layout (ES-DE naming), Flash, PICO-8, Windows shortcuts (Winlator/GameHub/GameNative) and installed Android games.
- **Merges duplicates.** Regional versions collapse into one entry that launches your preferred region. Multi-disc sets (`.m3u`, `.cue`, `.gdi`) show up once, and BIOS files are hidden.
- **Dark only.** True-black for AMOLED screens, and fully usable with a controller.

## Controls

| Button | Action |
|---|---|
| A | Select |
| B | Back |
| X | Play the current pick (Roguelike: details of the highlighted card) |
| Y | Reroll |
| L1 / R1 | Switch tabs |

## Install

1. Download `app-release.apk` from Releases (or build it yourself, see below) and install it on your device.
2. Open Janus and grant **All files access** when asked. Janus only reads files: it never changes, uploads or deletes anything. It only goes online if you connect RetroAchievements, and then only to read your progress from retroachievements.org.
3. Pick your ROM folder. If ES-DE is installed, Janus detects it automatically.
4. Optionally tick any installed apps that are games.

## Notes on played detection

Android 13+ blocks every app from reading `Android/data/`. Emulators that keep saves there, or that name saves by game ID (PPSSPP, Yuzu-family emulators, Azahar), can't be matched to games automatically. For those games, Janus relies on ES-DE play history, its own launch history, or marking the game as played yourself. If your saves live somewhere unusual, you can add extra save folders in Settings.

## Build

Requirements: JDK 17+ and the Android SDK (API 34).

```bash
./gradlew :app:assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`.

## Credits

System and emulator launch definitions (`app/src/main/assets/esde/`) come from [ES-DE](https://es-de.org) and are used under the MIT License. See `app/src/main/assets/esde/LICENSE`.
