# Troubleshooting (Android)

## Installation Issues

### `INSTALL_FAILED_USER_RESTRICTED` (Xiaomi / MIUI / HyperOS)
- Unlock your phone screen while installing via ADB and tap **Install** on the USB prompt.
- Ensure **Developer Options → Install via USB** is enabled.

### Google Play Protect Warning
- Because this APK is self-signed (`com.takoyune.muvluvgg.priv`) and not distributed on Google Play, Play Protect may show an "Unknown app" prompt. Confirm you downloaded it from the official GitHub Release and verify its SHA-256 checksum first.

### Does installing this overwrite my official game?
- No. The private APK uses package ID **`com.takoyune.muvluvgg.priv`** (`MuvLuv GGX (Private)`), separate from the official **`com.erolabs.kms.muvluvgg`**.

---

## Startup & Runtime Issues

### "Disconnected" / Stuck on startup with Wi-Fi & mobile data OFF
- Even though the game API server (`127.0.0.1:5055`), `master_data.bin`, and `1,115` story `.bin` scripts run locally inside the APK, the bundled **EROLabs SDK** still checks its remote endpoint resolver on launch (`Core.Initialize()` fails with `Cannot resolve destination host` when Android has no active network).
- Keep Wi-Fi or mobile data **ON** while launching the app. Your game data and saves remain 100% local on `127.0.0.1:5055`.

### App closes or shows "Local Server Error"
- Tap **Retry** on the error dialog.
- Make sure another local app or VPN/proxy isn't blocking loopback port **`127.0.0.1:5055`**.
- Try clearing **only** `MuvLuv GGX (Private)` app cache (not data) or rebooting the phone.

### `mono-io-layer-error (111)` / Connection Error
- This happened in older builds that depended on an external PC server via `adb reverse`.
- Make sure you are on the **standalone** APK (`1.0.81-private` or `1.0.77-private`), and tap **Continue** on the **Notice — TakoYune** screen so the embedded server starts before Unity launches.

### Blank white screen / `[Missing]` Episode / Story
- `1,115` scenes are bundled locally.
- If a newer or rare episode isn't bundled yet, it is labeled **`[Missing]`** and shows a placeholder frame asking to help contribute the `.bin` file at `github.com/takoyune/GardenSandbox-Scenes`.

### Tapping the `+` (Paid Gems) button dims or freezes the Home button
- The `+` button calls the third-party EROLabs real-money payment/account-binding SDK (`CheckIsBound`), which fails on the local server and can leave the UI navigation stuck.
- You already start with **`999,999` Gems** and **`99,999,999` Gold** — if you tap `+` by accident, force-close and reopen the app.

### Slow first load or missing Spine sprite
- Full Addressables `.bundle` assets are fetched on first view (when online) and cached locally with `UnityFS` + `Content-Length` integrity checks.
- If a download was interrupted, the corrupted partial file is rejected and re-fetched automatically next time.

### Can't see `Android/data/com.erolabs.kms.muvluvgg/` in File Manager
- Android 11+ restricts access to `Android/data/`. Use **Shizuku + ZArchiver** or **ADB** — see [CONTRIBUTING.md](../CONTRIBUTING.md).
