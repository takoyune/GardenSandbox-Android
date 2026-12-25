# GardenSandbox-Android `v1.0.3` (Game `1.0.81`)

> **100% FREE — If you paid for this APK, you got scammed! Made by TakoYune**

Character progression persistence fix (thanks to **@zuubii** in PR #2!), **`[Available]` / `[Missing]`** episode labeling with native `Lz4BlockArray` encoding, and cleanup of user-facing wording.

## What's New in `v1.0.3`
- **Character Progression & LevelLink Persistence (PR #2 by @zuubii, fixes #1):**
  - Character level (capped at `500`), rarity / limit break (capped at `14`), affection, OS level, combat power, skill levels, actuator levels, and LevelLink state/slots now persist cleanly in `private_save.json` (existing saves remain compatible).
  - Added handlers for `levelups`, `{id}/levelup`, `rarity/activate`, `skills/{id}/{skillId}/levelup`, `operatingSystem/levelUp`, `levelReset`, `present`, `actuators/{id}/levelUp`, and all `6` LevelLink endpoints.
- **`[Available]` / `[Missing]` Episode Labeling & Sorting:**
  - Episodes with bundled `.bin` scripts are labeled **`[Available]`** and sorted first; unpreserved episodes are labeled **`[Missing]`** and show a clear prompt to contribute `.bin` files at `github.com/takoyune/GardenSandbox-Scenes`.
  - Encoded using native **`Lz4BlockArray` (`Ext 98`)** (`MsgPack.encodeLz4BlockArray`) matching Unity's format.
- **UI Text Cleanup:** Replaced remaining user-facing `"Offline"` labels with `"Local"`.

## Download Verification
| File | Size | SHA-256 |
|---|---|---|
| `MuvLuvGirlsGardenX_1.0.81_PrivateServer_v1.0.3.apk` | `263,642,279` bytes (`~251.4 MB`) | `be826c87ddf13fcde4453fd6f1f01473bf353416825a5fc94e22761b937dc8db` |

- Package ID: `com.takoyune.muvluvgg.priv` (`MuvLuv GGX (Private)`) — installs side-by-side with the official APK.
- Signed with APK Signature Scheme **v2 + v3** (same keystore — updates cleanly over `v1.0.2`).
- Requirements: Android 7.0+ (`minSdk 24`, `targetSdk 36`), `arm64-v8a`.
