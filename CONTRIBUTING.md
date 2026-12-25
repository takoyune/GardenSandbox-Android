# Contributing (Android)

Thank you for helping improve **GardenSandbox-Android** and preserve missing episode scenes!

> [!CAUTION]
> **Privacy & Safety Rule — Never Share:**
> - Official account credentials, auth tokens, cookies, or `private_save.json`
> - Full official APK dumps or paid store receipts
> - Any personal screenshots containing your real account code/ID

---

## 1. Submitting Missing Episode Scenes (Android)

Only `{sceneId}.bin` scene scripts are needed — no login tokens, saves, or personal data.

### First: Trigger the download on the official APK
1. Open the **official** app (`com.erolabs.kms.muvluvgg`).
2. Open and read the Memory / Episode you want to contribute so the game downloads the `.bin` script into its local cache.

### Option A: Phone-Only (No PC — Shizuku + ZArchiver)
Android 11+ hides `Android/data/` from normal file managers. To access it without root:
1. Enable **Developer Options** → **Wireless Debugging** on your Android device.
2. Install and start **Shizuku** (pair via Wireless Debugging).
3. Open **ZArchiver** → **Settings** → **Root** → set access type to **Shizuku**.
4. Navigate to:
   ```text
   Android/data/com.erolabs.kms.muvluvgg/files/com.Tivadar.Best.HTTP.v3/LocalCache/Content
   ```
5. Compress `Content` into a `.zip` file.
6. Open a [Scene Submission issue](.github/ISSUE_TEMPLATE/scene_submission.md) (or submit to [GardenSandbox-Scenes](https://github.com/takoyune/GardenSandbox-Scenes)) with the episode name(s) and `.zip` link.

### Option B: PC + USB Cable (ADB)
If you have USB debugging enabled and ADB installed:
```powershell
adb pull /sdcard/Android/data/com.erolabs.kms.muvluvgg/files/com.Tivadar.Best.HTTP.v3/LocalCache/Content ./android_cache
```
Zip the pulled `android_cache` folder (or only the extracted `.bin` files) and attach/link it in a Scene Submission issue.

---

## 2. Reporting Android Bugs

Before opening an issue, quickly check [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).

When filing a [Bug Report](.github/ISSUE_TEMPLATE/bug_report.md), please include:
- **APK version** (e.g. `1.0.81-private`, `versionCode 95`)
- **Phone model & Android / OS skin** (e.g. `Xiaomi 13T, Android 14 / HyperOS 1.0`, `Pixel 8, Android 15`)
- **Install method** (direct APK install vs `adb install -r`)
- **Exact screen/tab** (Boot, Home, Episodes, Group, Gacha, Shop, Exchange, Maze, Arena, Modules)
- **Steps to reproduce** and a **screenshot** (crop/blur anything personal)
- *(Optional, if using ADB)* Relevant crash snippet from `adb logcat -d -s Unity AndroidRuntime`

---

## 3. Contributing Code

The embedded Java server (`tools/server_java/`) is open-source:
1. Follow the **Embedded Server Source** instructions in [README.md](README.md).
2. Run `TestMsgPack`, `TestSaveStore`, and `TestLocalServer` (and `javac -Xlint:all`) before opening a PR.
3. Never commit `tools/build_private_apk.py`, `.apk`, `.jks`, `.dex`, `.bin`, `.bundle`, `04-artifacts/`, or `private_save.json`.
