# Release Notes — `v1.0.5` (Game `1.0.82`)

**Notice — TakoYune:** This application is 100% FREE. If you paid for this APK, you got scammed!

> [!WARNING]
> **Caution — Known Issue on the 2 New Year Characters**
> - **Dorothea Kirkland** *[Lady of New Year's Festivities]* (`121303`) and **Claudia Wagner** *[Bridge of Harmony into the New Year]* (`165301`) are unlocked, **but their skill data (`Tag 56` / `CharacterSkillMaster`) is still missing in the current `master_data.bin`** (and Claudia's `Tag 66` skill names are still blank).
> - Because Unity does not clear the previous character's skill panel when a character has no skill rows, opening **Skills** on those two characters may show the previous character's skills until the official server pushes a refreshed `master_data.bin`.
> - If you run into a **blank white screen** on startup, make sure you have internet on launch for the EROLabs SDK check, then send us your log using **Tools → Save Log to Downloads** or **Share Log**.

## Download & Checksum

| File | Size | SHA-256 |
|---|---|---|
| `MuvLuvGirlsGardenX_1.0.82_PrivateServer_v1.0.5.apk` | `269,323,440` bytes | `9eea604e5da5cf4c55a3d02985ccadaf96c149208ab92aad1407db450f2e4423` |

- Base client: **`1.0.82`** (`versionCode 96`, `arm64-v8a`, Android 7.0+).
- Package ID: `com.takoyune.muvluvgg.priv` (`MuvLuv GGX (Private)`) — installs side-by-side with the official APK.
- Signed with APK Signature Scheme `v2` + `v3`.
- Bundled content: `master_data.bin` (`168,187` rows, `1798515581_1798515581`), **`101` characters**, **`1,095` episodes**, **`7,271` user data objects**, and **`1,203`** `.bin` episode scripts.

## What's New

### Client & Master Data (`1.0.81` → `1.0.82`)
- Upgraded base client to **`1.0.82`** (`versionCode 96`).
- Synced `master_data.bin` (`168,187` rows, `1798515581_1798515581`): `+2` characters (`121303`, `165301`), `+5` Memory cards (`10035`, `20107`, `20108`, `30049`, `30050`), `+10` episodes, `+24` scene entries, `+2` BGMs (`79`, `80`), `+3` Home backgrounds (`173`–`175`), `+70` quests, `+6` locations.
- Added local stub handlers for the 3 new `1.0.82` mini-game endpoints (`/api/miniGame/{id}/waterfallDodge/{start,end,ranking/inCircle}`).

### Fixes
- **Memory Episode thumbnails & BGM album covers:** updated `assetsUrl` to the live `1.0.82` path (`69-71b17854-c4f7-4272-b037-23ca864b271d/BundleAssets/`).
- **Home character display & BGM persistence:** saved `homeBgSlots` (`Tag 3`), `homeBgCfg` (`Tag 190`), and `homeSoundtrack` (`Tag 4` + `GET /api/home/soundtrack/configuration`) in `private_save.json` and returned proper `present` deltas.
- **Bundled `.bin` scenes (`1,157` → `1,203`):** added `46` missing Character/Memory scenes and replaced `35` mismatched files against `GardenSandbox-Scenes/scenes_sha256.txt` (including all `18` `10350101`–`10351801.bin` fillers, `15` `1025*`–`1027*` Chapter 9 scripts, and `40005601/02`). Non-JP scripts only.

### Smart Device (`GardenSandbox` `v1.2.3` port)
- **TALK / Calls (`Tag 96`):** hydrated from `Mtag 94`, filtered against valid `Mtag 53` characters, added `POST /api/sns/talks/{id}/finish`, persisted `finishedTalks`.
- **Tweety SNS (`Tag 93` / `Tag 92`):** hydrated `Mtag 91` timelines and `Mtag 89` branch selections, filtered against valid `Mtag 53` characters, added all `/api/sns/*` routes, persisted `snsBranches`.

### Diagnostics (`ServerLog.java`)
- Added a rolling `local_server.log` (auto-rotates at `1 MB`, strips query strings, logs boot/device info, API requests, CDN `HIT`/`MISS` status codes, `BattleStart`, `PartySave`, `LevelLinkRemove`, and stack traces; never logs tokens).
- Added **`Tools → Save Log to Downloads`** (`Download/GardenSandbox_local_server.log`, zero permissions needed on Android 10+) and **`Share Log`** / **`Clear Log`** on the startup dialog.
