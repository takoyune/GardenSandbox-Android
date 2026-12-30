<div align="center">

# GardenSandbox-Android

**Standalone Local Private Server APK for *Muv-Luv Girls Garden X* (`1.0.82`)**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(arm64--v8a)-3DDC84?logo=android&logoColor=white)](#installation)
[![Game Version](https://img.shields.io/badge/Client-1.0.82%20(v96)-blue)](#whats-inside-1082-private)
[![Price](https://img.shields.io/badge/Price-100%25%20FREE-success)](#notice--takoyune)
[![Local Server](https://img.shields.io/badge/Local%20Server-127.0.0.1%3A5055-informational)](#features)
[![Scenes](https://img.shields.io/badge/Bundled%20Scenes-1%2C203%20.bin-orange)](https://github.com/takoyune/GardenSandbox-Scenes)

</div>

> [!IMPORTANT]
> ### Notice — TakoYune
> This project and APK are **100% FREE**.  
> **If you paid for this APK, you got scammed!**  
> Made by **TakoYune**, Android version now maintained by **Zuu Workshop**

> [!WARNING]
> ### Maintenance Notice
> **TakoYune**, the original creator, has handed over **GardenSandbox-Android** to **Zuu Workshop** ([@zuubii](https://github.com/zuubii)) and is focusing development on the **PC client** ([GardenSandbox](https://github.com/takoyune/GardenSandbox)). The Android version continues here, still **100% FREE** — a **Local Server / Not Offline** build: your server, data, and save run on your phone, and internet is needed at startup and for assets that are not cached yet. This is a fan project, not official and not affiliated with EROLabs or Muv-Luv.

---

## Why GardenSandbox-Android?

Runs the **private game server entirely on your Android phone** — no laptop, no Termux, no USB/ADB tunnel, and no root required. Install it **right next to** the official EROLabs APK and switch between them anytime.

> [!NOTE]
> **Internet is still needed at startup** (and the first time you load new characters/assets): the bundled EROLabs SDK runs a remote endpoint check on launch, and full `.bundle` / Spine assets cache on-device as you view them. Your game API, `master_data.bin`, unlocked roster, saves, and all `1,157` story `.bin` scripts run locally on `127.0.0.1:5055`.

---

## What's Inside (`1.0.82-private`)

| Metric | Value |
|---|---|
| **Base Client** | `1.0.82` (`versionCode 96`, `arm64-v8a`, target SDK 36) |
| **Package Name** | `com.takoyune.muvluvgg.priv` (`MuvLuv GGX (Private)`) |
| **Embedded Server** | Pure-Java HTTP/1.1 + MessagePack (`Lz4BlockArray`) on `127.0.0.1:5055` |
| **Master Data** | `168,187` rows (`1798515581_1798515581`) |
| **Unlocked Characters** | `101` (Lv. 100, Max Rarity, Max Affection) |
| **Unlocked Episodes** | `1,095` unlocked, **`1,203`** `.bin` scene scripts bundled locally ([added list](docs/SCENES_ADDED.md), `[Available]` / `[Missing]` labels) |
| **User Data Objects** | `7,271` hydrated objects (`26` party slots, `TALK`, `Tweety`, `GachaWish`, `Shop`, `Missions`, `Modules`, `Maze`, etc.) |
| **Currencies** | `999,999` Gems & `99,999,999` Gold |
| **Local Persistence** | Atomic JSON save (`readEpisodes`, `sceneBranches`, `locations`, `partyChars`, `exchangeCounts`, `shopBoughtCounts`, `viewedShopProducts`, `gachaWishes`, `charProgress`, `skillLevels`, `actuatorLevels`, `levelLink`, `moduleProgress`, `moduleGears`, `manualEpisodeProgress`) |

---

## How It Works

```mermaid
flowchart LR
    A["NoticeActivity (Launch)"] -->|"Starts loopback server"| B["Embedded Server (127.0.0.1:5055)"]
    A -->|"Continue"| C["Unity Client (1.0.81)"]
    C <-->|"MessagePack + JSON"| B
    B --> D["Bundled master_data.bin & 1,157 scenes"]
    B --> E["On-Device Save (private_save.json)"]
    B --> F["Validated CDN Cache (UnityFS)"]
    F -.->|"First load only (optional)"| G["Asset CDN"]
```

- The embedded server binds strictly to **loopback (`127.0.0.1:5055`)** and rejects non-local `Host` / `Origin` headers (`403 Forbidden`).
- Previously downloaded Addressables `.bundle` assets are validated (`UnityFS` header + `Content-Length`) and cached on-device automatically.

---

## Feature Matrix

| Area | Status | Notes |
|---|---|---|
| Standalone Boot & Login | Needs Internet | Embedded API runs on `127.0.0.1:5055`; EROLabs SDK checks endpoint on launch |
| Side-by-Side Install | Ready | Coexists with `com.erolabs.kms.muvluvgg` |
| Characters & Party | Ready | `99` chars unlocked; all `26` party slots hydrated |
| Episodes & Prologue | Ready | `1,157` bundled `.bin` scenes (raw + gzipped) — see [SCENES_ADDED.md](docs/SCENES_ADDED.md) |
| Group / Circle | Ready | `Local Brigade`, Circle Battle DTOs |
| Gacha & Wishlist | Ready | Real pull counts + `GachaWish` persistence |
| Exchange & Shop | Ready | `ExchangeThing` Tag 82/81 & `ShopProduct` persistence |
| Main Quest Battles | Ready | Local deterministic combat with `master_data.bin` enemies, `BFA/*` backdrops, saved party slots, and `Location.MaxSequence` progress (`Tag 75`) |
| Quest / Story Reset & Clear | Ready | Startup **Quest / Story** menu: Reset All (Main Quest + Episodes), Reset Episodes Only, or Clear All (Unlock-All) |
| Maze / Arena | Ready | Phase 1–4 Maze state machine, relic picks, local Arena battles |
| Rankings / Event War / Grand Prix | Local Stub | Populated local DTOs so tabs open cleanly |
| Module Gears & Level Reset | Ready | Local roll/accept deltas (`Tag 226`) & reset (`Tag 40`) |
| SignalR Realtime | Negotiate OK | Returns valid negotiate response (no live multiplayer) |
| Game Bundles / Spine Assets | First Load | Cached automatically on first view for local reuse |

---

## Installation

1. Download the latest `MuvLuvGirlsGardenX_PrivateServer.apk` from **Releases**.
2. Verify the SHA-256 checksum listed in [RELEASE_NOTES_v1.0.5.md](docs/RELEASE_NOTES_v1.0.5.md).
3. Install on an Android 7.0+ (`arm64-v8a`) device.
   - *Already have the official APK installed?* Keep it — this uses a separate package ID (`com.takoyune.muvluvgg.priv`) and separate save data.
   - *Play Protect or Xiaomi/HyperOS warning?* Allow installing from unknown sources (or tap **Install** on the USB prompt if installing via ADB).
4. Launch **MuvLuv GGX (Private)**, tap **Continue** on the TakoYune notice, select **Asia**, and tap **TOUCH TO START**.

---

## FAQ & Troubleshooting

<details>
<summary><b>Why does the app still need internet on startup?</b></summary>

Two reasons:
1. The bundled **EROLabs SDK** runs a remote endpoint resolution check during launch (`Cannot resolve destination host` if Wi-Fi and mobile data are both off).
2. Full Spine/Addressables `.bundle` assets are downloaded on first view and automatically cached on-device with `UnityFS` integrity verification.

The game API server, `master_data.bin`, unlocked roster, saves, and all `1,157` bundled story `.bin` scripts run locally on `127.0.0.1:5055`.
</details>

<details>
<summary><b>Will this affect or risk my official EROLabs account?</b></summary>

No. It uses a separate package ID (`com.takoyune.muvluvgg.priv`), separate app storage, and routes game API traffic to `127.0.0.1:5055` inside the app. It never logs into official game servers.
</details>

<details>
<summary><b>An episode shows [Missing] or a missing-scene notice. Why?</b></summary>

`1,157` scenes are bundled locally. Any scene not yet preserved is marked `[Missing]` and falls back cleanly to a placeholder frame pointing to `GardenSandbox-Scenes`. You can help fill in missing scenes — see [CONTRIBUTING.md](CONTRIBUTING.md)!
</details>

More fixes: [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)

---

## Embedded Server Source

The embedded Java server (`tools/server_java/`) and its PC tests are open-source in this repo so anyone can inspect, improve, and test the local server. The APK patcher script, signing keys, and game binaries are excluded.

### Compile & Test the Java Server
- **JDK 17** (`javac`, `java`)
- Supply your own `master_data.bin` and scenes folder inside a gitignored `local/` directory:
  ```powershell
  javac -encoding UTF-8 -Xlint:all -d build/test_classes tools/server_java/com/takoyune/*.java tools/server_java/Test*.java
  java -cp build/test_classes TestMsgPack local/master_data.bin
  java -cp build/test_classes TestSaveStore local/master_data.bin
  java -cp build/test_classes TestCharacterProgression local/master_data.bin
  java -cp build/test_classes TestModuleCap local/master_data.bin
  java -cp build/test_classes TestResetEpisodeProgress local/master_data.bin
  java -cp build/test_classes TestBattleSimulator local/master_data.bin
  java -cp build/test_classes TestServerLog
  java -cp build/test_classes TestLocalServer local/master_data.bin local/scenes
  ```

---

## Documentation

- [Release Notes (v1.0.5 / Game 1.0.82)](docs/RELEASE_NOTES_v1.0.5.md)
- [Release Notes (v1.0.4 / Game 1.0.81)](docs/RELEASE_NOTES_v1.0.4.md)
- [Added & Updated Scenes (`1,115` → `1,157`)](docs/SCENES_ADDED.md)
- [Release Notes (v1.0.3 / Game 1.0.81)](docs/RELEASE_NOTES_v1.0.3.md)
- [Release Notes (v1.0.2 / Game 1.0.81)](docs/RELEASE_NOTES_v1.0.2.md)
- [Release Notes (v1.0.1 / Game 1.0.81)](docs/RELEASE_NOTES_1.0.81.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)
- [API & Architecture Specification](docs/API_SPEC.md)
- [Contributing (Android Scene Dumps & Bug Reports)](CONTRIBUTING.md)
- [Changelog](CHANGELOG.md)

---

## Contributors & Special Thanks

Huge thank you to everyone helping improve **GardenSandbox-Android**!

<div align="center">

| Contributor | Contribution |
|---|---|
| <a href="https://github.com/zuubii"><img src="https://github.com/zuubii.png" width="64" height="64" alt="@zuubii" /><br /><b>@zuubii</b></a> | Fixed character progression & LevelLink persistence ([PR #2](https://github.com/takoyune/GardenSandbox-Android/pull/2)), optional manual episode tracking ([PR #6](https://github.com/takoyune/GardenSandbox-Android/pull/6)), and master-data module cap & gear validation ([PR #7](https://github.com/takoyune/GardenSandbox-Android/pull/7)) |

</div>

*Want your name here?* Submit a PR, report a detailed bug, or help contribute missing `.bin` scenes — see [CONTRIBUTING.md](CONTRIBUTING.md)!

---

## Related Projects

- [GardenSandbox](https://github.com/takoyune/GardenSandbox) — Local PC sandbox server & redirect plugin for *Muv-Luv Girls Garden X*.
- [GardenSandbox-Scenes](https://github.com/takoyune/GardenSandbox-Scenes) — Community-preserved `.bin` episode scene archive.

---

## Disclaimer

This repository is for software preservation, interoperability, and educational documentation. All original game assets and trademarks belong to their respective owners. **Signing keys, compiled game binaries, and personal save files are excluded from this repository.**
