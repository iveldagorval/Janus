<p align="center">
  <img src="docs/banner.svg" alt="Janus: a random door into your game library" width="100%">
</p>

<p align="center">
  <a href="https://github.com/iveldagorval/Janus/releases/latest"><img src="https://img.shields.io/github/v/release/iveldagorval/Janus?style=flat-square&color=F2B544&label=download" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-11%2B-8B7CF6?style=flat-square" alt="Android 11+">
  <img src="https://img.shields.io/badge/controller-ready-F2B544?style=flat-square" alt="Controller ready">
  <img src="https://img.shields.io/badge/offline-first-8B7CF6?style=flat-square" alt="Offline first">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-F2B544?style=flat-square" alt="MIT License"></a>
</p>

<h3 align="center">Too many games, not sure what to play?</h3>

You built the perfect handheld. Thousands of games, every system you love, box art scraped and folders tidy. And then you spend twenty minutes scrolling and end up playing the same game again.

**Janus picks for you.** It looks through your whole library and offers you one game. Press a button and you're playing in the right emulator. Not feeling it? Roll again.

Named after the Roman god of doorways, who looks back and forward at once. Janus remembers what you've played and points you toward what's next.

<p align="center">
  <a href="https://github.com/iveldagorval/Janus/releases/latest"><b>⬇️ Download the latest APK</b></a>
</p>

---

## 🎲 Roll

The heart of Janus. Hit roll and a game lands.

- **Play** launches it straight into the right emulator, GameCube and all.
- **Reroll** if it isn't the night for it.
- **Not tonight** sets it aside for now. **Never** takes it out for good.

Rolls are fair across systems: Janus picks a system first, then a game in it. Your 2,000-game SNES folder won't drown out your 15 Switch ports. Want something specific? Choose which systems to roll from.

## ⚔️ Roguelike mode

Picking from everything is too easy. Turn on Roguelike mode and Janus **deals you three games** from different systems. Pick one to play and your run grows. Skip the draw and it's over.

You get **2 rerolls per draw**. They refill when you play a pick, and once a day. How long can you keep a run going? Janus remembers your best.

## 🗺️ Journey mode

Turn your backlog into a journey.

- Mark games **Tried**, **Playing**, **Beaten** or **Dropped**.
- **Rate** them out of five and leave notes, like where you left off.
- Watch your progress fill in **across your whole library and on every system**.
- Earn **milestones** as you go, and scroll back through a **timeline** of everything you've played and finished.

## 🏆 RetroAchievements

Already hunting achievements? Connect your [RetroAchievements](https://retroachievements.org) account and Janus shows your progress on every game, plus your beaten and mastered awards. Cartridge games are matched by ROM hash, everything else by title. In Journey mode, beating or mastering a game marks it **Beaten** for you.

It's completely optional, and your Web API key never leaves your device.

## 🧠 It already knows what you've played

Janus spots played games on its own by checking:

- **save files and save states** from RetroArch, DraStic, DuckStation, melonDS and more,
- **ES-DE play counts**,
- and **games you launched from Janus**.

Every game stays in your pool by default. Want a fresh start? Turn on **Leave out played games** and anything you've touched sits out of the rolls. You can override any game, either way.

## 🔌 Fits your setup

- **Works with ES-DE.** Janus reads ES-DE's emulator choices, scraped names and box art, and uses its emulator definitions to launch games. Any `ROMs/<system>` folder layout works.
- **Merges the clutter.** Regional versions become one entry that launches your preferred region. Multi-disc sets (`.m3u`, `.cue`, `.gdi`) show up once. BIOS files stay hidden.
- **Goes beyond ROMs.** Flash, PICO-8, Windows game shortcuts (Winlator, GameHub, GameNative) and installed Android games can all be rolled too.
- **Built for handhelds.** True black for AMOLED screens, and every screen works with a controller.

| Button | Action |
|:---:|---|
| **A** | Select |
| **B** | Back |
| **X** | Play the current pick (Roguelike: details of the highlighted card) |
| **Y** | Reroll |
| **L1 / R1** | Switch tabs |

## 🔒 Private by design

Janus **only reads** your files. It never changes, uploads or deletes anything. There are no sign-ups, ads or tracking. It only goes online if you connect RetroAchievements, and then only to read your progress.

---

## 🚀 Get started

1. Download **`Janus-<version>.apk`** from the [latest release](https://github.com/iveldagorval/Janus/releases/latest) and open it on your device. You may need to allow installs from unknown sources.
2. Grant **All files access** when asked. ES-DE asks for the same permission, so Janus can scan your folders quickly.
3. Pick your ROM folder. If ES-DE is installed, Janus finds its setup automatically.
4. Optionally, tick any installed apps that are games.
5. Roll. 🎲

Requires Android 11 or newer. Tested on the Retroid Pocket 6, and should work on any Android handheld.

<details>
<summary><b>Why doesn't Janus notice I've played some games?</b></summary>
<br>

Since Android 13, no app can read other apps' `Android/data/` folders. Some emulators keep their saves there, or name saves by game ID instead of title (PPSSPP, Yuzu-family emulators, Azahar), so Janus can't match those saves to games. For those games, Janus relies on ES-DE play history and its own launch history, or you can mark a game as played yourself. If your saves live somewhere unusual, add the folder in **Settings → Add save folder**.
</details>

## 🐛 Found a bug?

In Janus, go to **Settings → Report a bug**. It opens a form with your app version and device already filled in. You can also [open an issue](https://github.com/iveldagorval/Janus/issues/new/choose) from any device.

## 🛠️ Build it yourself

You need JDK 17+ and the Android SDK (API 34).

```bash
./gradlew :app:assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Without a release signing key, it's signed with the debug key, which is fine for sideloading your own build.

## 🙏 Credits

The system and emulator launch definitions (`app/src/main/assets/esde/`) come from [ES-DE](https://es-de.org) and are used under the MIT License. See `app/src/main/assets/esde/LICENSE`.

## 📄 License

Janus is free and open source under the [MIT License](LICENSE).
