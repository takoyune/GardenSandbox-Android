# Changelog

## v1.0.7 — Game `1.0.82` (2026-12-31)

### Added
- **Backup Save to Downloads** (Tools menu): exports a validated snapshot of `private_save.json` to the Downloads folder, fail-closed (nothing is written when no valid save exists; a partial file is removed if the write fails). Export only; progress is not changed. Keep the backup file private.
- **Bundled `.bin` scenes (`1,203` → `1,205`):** added the 2 Swimsuit Uruu scenes (`40008501`, `40008502`) from `GardenSandbox-Scenes` (non-JP), hash-verified against upstream.

### Changed
- **Dynamic scene mosaic reduced** (animated scenes): mosaic pixelation lowered and the mosaic keyword disabled, matching the uncensored result proven on a tester phone. Still images with censoring baked into the asset are unchanged.

---

## v1.0.5 — Game `1.0.82` (2026-12-30)

> **Caution:** The 2 new New Year characters (`121303` Dorothea Kirkland and `165301` Claudia Wagner) are missing `Tag 56` (`CharacterSkillMaster`) rows in the current `master_data.bin` (and Claudia's `Tag 66` skill names are still blank). Their **Skills** tab may show the previous character's skills until the official server pushes a refreshed `master_data.bin`.

### Added
- Upgraded base client to **`1.0.82`** (`versionCode 96`) and synced `master_data.bin` (`168,187` rows, `1798515581_1798515581`, `101` characters, `1,095` episodes, `7,271` user data objects).
- **Smart Device → TALK / Calls (`Tag 96`) & Tweety SNS (`Tag 93` / `Tag 92`):** filtered against valid `Mtag 53` characters, added all `/api/sns/*` routes, and persisted `finishedTalks` and `snsBranches`.
- **1.0.82 `waterfallDodge` mini-game:** added local stubs for `/api/miniGame/{id}/waterfallDodge/{start,end,ranking/inCircle}`.
- **Diagnostics (`ServerLog.java`, `TestServerLog.java`):** rolling `local_server.log` (1 MB rotation, CDN `HIT`/`MISS` status logging, never logs tokens) plus **Tools → Save Log to Downloads** (`Download/GardenSandbox_local_server.log`), **Share Log**, and **Clear Log**.

### Fixed
- **Memory Episode thumbnails & BGM album covers:** rotated `assetsUrl` to live `69-71b17854-c4f7-4272-b037-23ca864b271d/BundleAssets/`.
- **Home character display & BGM persistence:** persisted `homeBgSlots` (`Tag 3`), `homeBgCfg` (`Tag 190`), and `homeSoundtrack` (`Tag 4` + `GET /api/home/soundtrack/configuration`).
- **Bundled `.bin` scenes (`1,157` → `1,203`):** added `46` missing Character/Memory scenes and replaced `35` mismatched files against `GardenSandbox-Scenes/scenes_sha256.txt` (non-JP only).

---

## v1.0.4 — Game `1.0.81` (2026-12-27)

### Added
- **Bundled `.bin` scene sync (`1,115` → `1,157`):** added `42` new scenes (`38` Character Stories `40*` and `4` Memory Card Stories `50*`) and updated `10` existing scripts (cue frame fixes, official sprite IDs, and revised EN localization). Full list in [docs/SCENES_ADDED.md](docs/SCENES_ADDED.md).
- **Bundled `.bin` scene sync (`1,115` → `1,157`):** added `42` new scenes (`38` Character Stories `40*` and `4` Memory Card Stories `50*`) and updated `10` existing scripts (cue frame fixes, official sprite IDs, and revised EN localization). Full list in [docs/SCENES_ADDED.md](docs/SCENES_ADDED.md).
- **Main Quest battles** (`MasterBattleCatalog.java`, `BattleSimulator.java`, `GameplayHandlers.java`), ported from [GardenSandbox](https://github.com/takoyune/GardenSandbox) `v1.2.0`:
  - Uses real `master_data.bin` enemies, stats, and `MecanimScale` values on a deterministic turn-based engine that matches the `1.0.81` `IBattleEngineEvent[]` wire format (`PawnMasterView[19]`, `PawnSpawnMasterView[4]`, `PawnView[11]`, 2×3 formation grid).
  - Selects chapter and mode `BFA/*` battlefield backdrops automatically.
  - Advances Main Quest `Location.MaxSequence` (`Tag 75`) on battle wins and on story node completion (`POST /api/episodes/read` with `isSequenceUpdate`).
- **Quest / Story startup menu** (`NoticeActivity.java`, `SaveStore.java`, `LocalServer.java`), combining PR #6 with Main Quest controls:
  - **Reset All (Main Quest + Episodes):** sets Normal (`10001`) and Hard (`10002`) back to stage `0`, clears `readEpisodes` and `sceneBranches`, and turns on `manualEpisodeProgress`.
  - **Reset Episodes Only (Keep Stages):** PR #6 behavior from `@zuubii` — clears read marks and scene branches while leaving `Location` (`Tag 75`) unlocked.
  - **Clear All Quests & Episodes (Unlock-All):** turns `manualEpisodeProgress` off, marks every episode read, and restores all Main Quest stages to max.
- **Party saving & Tag `69` persistence** (`TabAndEconomyHandlers.java`, `SaveStore.java`): added `POST /api/party/{partyId}`, `unwrapPartySlots` for both wrapped and direct slot payloads, aligned Tag `69`/`70` IDs with hydrated `200001`/`300001` sequences, saved `"partyChars"` in `private_save.json`, and updated `GET /api/party/beforeBattle` to return the saved team.
- **Tests:** added `TestBattleSimulator.java` and `TestResetEpisodeProgress.java`.

### Fixed
- **Skill and OS level-up routing** (`TabAndEconomyHandlers.java`): moved `/api/character/skills/.../levelup` and `/api/character/.../operatingsystem/levelup` above character level-up and tightened the character route to `^/api/character/\d+/levelup$`.
- **Module level/tier caps and gear validation** (PR #7 by `@zuubii`, fixes #4): clamped module upgrades to master-data Tag `219`/`221` caps, made `levelUpModule` idempotent, and rejected unknown module IDs on gear roll/accept.
- **LevelLink remove deserialization** (`TabAndEconomyHandlers.java`): emitted `DeletedDataObject[]` tuples (`["LevelLinkSlot", id]`, `["LevelLinkSyncLevel", id]`) instead of full Tag `62` rows.
- **Module hydration & gear persistence** (`SaveStore.java`): hydrated Tag `225` modules and Tag `222`/`223`/`226` gears, and persisted `moduleProgress` and `moduleGears`.

---

## v1.0.3 — Game `1.0.81` (2026-12-25)

### Added
- **Character progression & LevelLink persistence** (PR #2 by `@zuubii`, fixes #1): persisted per-character level (cap `500`), rarity/limit break (cap `14`), affection, OS level, combat power, skill levels, actuator levels, and LevelLink state/slots in `private_save.json` with full delta responses.
- **`[Available]` / `[Missing]` episode labeling & sorting:** indexed `SceneMaster` (Tag `13`), prefixed `EpisodeMaster` (Tag `8`), offset `Order` (`0` vs `100,000`), stamped `Memory.ReceivedAt` (Tag `38`), and added native `MsgPack.encodeLz4BlockArray` (`Ext 98`).
- Updated missing-scene placeholder prompt to point contributors to `github.com/takoyune/GardenSandbox-Scenes`.

### Changed
- Removed all user-facing `"Offline"` wording across app dialogs, local circle/announcements, docs, and repo metadata.
- Published `MuvLuvGirlsGardenX_1.0.81_PrivateServer_v1.0.3.apk` (`263,642,279` B, `zipalign -c 4`, `apksigner v2+v3`, verified live on-device).

---

## v1.0.2 — Game `1.0.81` (2026-12-25)

### Changed
- Synced latest `master_data.bin` (`3,189,518` B, `1797924766_1798081200`, `165,736` rows; `1,085` unlocked episodes, `6,134` user data objects).
- Updated bundled local scenes from `1,107` to **`1,115` `.bin` files**:
  - **+8 new scenes:** `40009601`, `40009602`, `40012001`, `40012002`, `61083001`, `61083002`, `61083003`, `61083004`.
  - **`58` replaced scenes**, upgrading Main Story (`1028*`–`1032*`) and Event (`2022*`, `202305*`–`202308*`, `61077001`/`61077004`) scripts from tiny stubs to full scripts plus `15` refreshed `1025*`–`1027*` chapters.
- Published `MuvLuvGirlsGardenX_1.0.81_PrivateServer_v1.0.2.apk` (`263,638,183` B, `zipalign -c 4`, `apksigner v2+v3`).

---

## 1.0.81-private (2026-12-22)

### Added
- Upgraded base client target to **Muv-Luv Girls Garden X `1.0.81`** (`versionCode 95`, `targetSdkVersion 36`, `arm64-v8a`).
- Refreshed bundled `master_data.bin` (`164,719` rows, `1797481324_1797537599` / `20261217`) and expanded locally bundled episode scripts from `1,035` to **`1,107` `.bin` scenes**.
- Added full Battle, Maze (Phases 1–4 with fixed `RouteSelectionOption` and relic selection), and MG Battle (Arena) local handlers.
- Added Economy, Progression, and UI tab handlers: Gacha roll count & `GachaWish`, `ExchangeThing`, Shop, Items, Volunteers, Mining, Missions, Login Bonuses, Home background/soundtrack, Module Gear roll/accept, Character level reset, Party slot deltas, Rankings (`14`), Event War / Zartum War / Grand Prix, Announcements, Flashes, Friends, and BeforeBattle party.
- Added SignalR `POST /realtime/negotiate` response handler.
- Added **24+ missing user data object tags** (`6,127` hydrated objects total, up from `3,176`), including all `26` party slots and all `UnlockFunctionTutorial` entries.
- Added [CONTRIBUTING.md](CONTRIBUTING.md), [TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md), [RELEASE_NOTES_1.0.81.md](docs/RELEASE_NOTES_1.0.81.md), and Android `.github/ISSUE_TEMPLATE/` forms.

### Changed
- Expanded local atomic save persistence to preserve `readEpisodes`, `sceneBranches`, `exchangeCounts`, `shopBoughtCounts`, `viewedShopProducts`, and `gachaWishes`.
- Updated `assetsUrl` and master manifest version format for `1.0.81`.
- Hardened embedded loopback server (`127.0.0.1:5055`): `Host` / `Origin` validation (`403` for non-local requests), `Transfer-Encoding: chunked` & `Expect: 100-continue`, `HEAD` handling, `UnityFS` + `Content-Length` CDN cache validation, URL-decoded path traversal checks, and bounded worker thread pool.
- Polished startup `NoticeActivity`: dismisses dialog in `onDestroy()`, avoids leaking Activity context, and shows a Retry/Exit error dialog if local server startup fails.

### Verified
- Static & PC checks: `javac -Xlint:all` (`0` errors, `0` warnings), `TestMsgPack`, `TestSaveStore`, `TestLocalServer` (all endpoint, security, and traversal checks passed), `zipalign -c 4`, `apksigner verify -v` (v2 + v3).
- Public repo boundary check: `0` private files leaked.
- *Note:* Live on-device playthrough testing of `1.0.81` is tracked post-install.

---

## 1.0.77-private (2026-12-06)

### Added
- Standalone in-app local private server (`127.0.0.1:5055`) with pure-Java MessagePack (`Lz4BlockArray` + `Timestamp`) codec and UnlockAll master-data hydration (`97` characters, `1,055` episodes, `3,176` user data objects).
- Bundled `1,035` episode scene `.bin` scripts from `takoyune/GardenSandbox-Scenes` for local story/prologue playback.
- Automatic phone-side CDN cache for Addressables `.bundle` and `DirectAssets`.
- Native startup notice dialog (**"Notice — TakoYune"**: *"This application is 100% FREE. If you paid for this APK, you got scammed! Made by TakoYune"*).
- Side-by-side package ID (`com.takoyune.muvluvgg.priv`, label `MuvLuv GGX (Private)`) so it coexists with the official APK.
- Added `Circle` / `CircleBattle` DTO handlers for the **Group** tab.
- Added [API_SPEC.md](docs/API_SPEC.md) documenting the Android `1.0.77` protocol, headers, `349` API routes, and `1.0.75` vs `1.0.77` diff.
- Added Android episode scene contribution instructions (Shizuku + ZArchiver and ADB) to [README.md](README.md).
