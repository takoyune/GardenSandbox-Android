# Release Notes — `v1.0.4` (Game `1.0.81`)

**Notice — TakoYune:** This application is 100% FREE. If you paid for this APK, you got scammed!

## Download & Checksum

| File | Size | SHA-256 |
|---|---|---|
| `MuvLuvGirlsGardenX_1.0.81_PrivateServer_v1.0.4.apk` | `264,100,631` bytes | `55f3081d4c7b183bf0a2032b78b71987d4628161c7469e7a89547b43ac2dad85` |

- Package ID: `com.takoyune.muvluvgg.priv` (`MuvLuv GGX (Private)`) — installs side-by-side with the official APK.
- Signed with APK Signature Scheme `v2` + `v3`, verified on-device (`arm64-v8a`, Android 7.0+).
- Bundled content: `master_data.bin` (`165,736` rows, `1797924766_1798081200`) and **`1,157`** `.bin` episode scripts.

## What's New

### Bundled `.bin` Scenes (`1,115` → `1,157`)
- Added **`42` new** `.bin` scenes (`38` Character Stories `40*` and `4` Memory Card Stories `50*`) covering all `1,141` scenes from [`takoyune/GardenSandbox-Scenes`](https://github.com/takoyune/GardenSandbox-Scenes) plus `16` extra local scripts.
- Updated **`10` existing** scripts with cue frame fixes, official sprite IDs (`100303s`), and revised EN localization.
- Full list: [SCENES_ADDED.md](SCENES_ADDED.md).

### Main Quest Battles (ported from `GardenSandbox` `v1.2.0`)
- Added `MasterBattleCatalog.java` and `BattleSimulator.java` using real `master_data.bin` enemies, stats, and `MecanimScale` values on a deterministic turn-based engine matching the `1.0.81` `IBattleEngineEvent[]` wire format.
- Automatically selects chapter and mode `BFA/*` battlefield backdrops.
- Advances Main Quest `Location.MaxSequence` (`Tag 75`) on battle wins and story node completion (`POST /api/episodes/read` with `isSequenceUpdate`).

### Quest / Story Startup Menu (combines PR #6 by `@zuubii`)
Tap **Quest / Story** on the startup dialog to choose:
- **Reset All (Main Quest + Episodes):** resets Normal (`10001`) and Hard (`10002`) back to stage `0`, clears `readEpisodes` and `sceneBranches`, and enables `manualEpisodeProgress`.
- **Reset Episodes Only (Keep Stages):** PR #6 behavior — clears episode read marks and scene branches while keeping `Location` (`Tag 75`) unlocked.
- **Clear All Quests & Episodes (Unlock-All):** turns `manualEpisodeProgress` off, marks every episode read, and restores all Main Quest stages to max.

### Fixes
- **Party editing & persistence:** added `POST /api/party/{partyId}`, `unwrapPartySlots` for both wrapped and direct slot payloads, aligned Tag `69`/`70` IDs with hydrated `200001`/`300001` sequences, saved `"partyChars"` in `private_save.json`, and updated `GET /api/party/beforeBattle` to return the saved team.
- **Skill & OS level-up routing:** fixed route ordering so upgrading a skill or operating system no longer raises character level.
- **Module hydration, caps & gear validation (PR #7 by `@zuubii`):** hydrated Tag `225` modules and Tag `222`/`223`/`226` gears, clamped upgrades to master-data Tag `219`/`221` caps, made `levelUpModule` idempotent, and rejected unknown module IDs on gear roll/accept.
- **LevelLink remove fix:** emitted proper `DeletedDataObject[]` entries (`["LevelLinkSlot", id]`, `["LevelLinkSyncLevel", id]`) instead of full Tag `62` rows.

## Thanks
Special thanks to **@zuubii** for PR #2, PR #6, and PR #7!
