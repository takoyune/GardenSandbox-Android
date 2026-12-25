# Security Policy

## Scope & Guarantees

- The embedded local server binds **strictly to loopback (`127.0.0.1:5055`)** — it is not exposed to your LAN or the internet.
- Requests with non-local `Host` or `Origin` headers are rejected with `403 Forbidden`.
- All upstream Addressables `.bundle` downloads are validated (`UnityFS` header + `Content-Length`) before being cached locally.
- Path traversal attempts in the local CDN handler are rejected (`400 Bad Request`).
- The private APK (`com.takoyune.muvluvgg.priv`) never authenticates against official EROLabs game servers and keeps all data isolated from the official app.

## Excluded Private Assets

The APK patcher script, signing keys (`.jks`, `.keystore`), compiled game binaries (`.apk`, `.bin`, `.bundle`), and local caches/saves are intentionally excluded from this public repository. Embedded Java server source under `tools/server_java/` is public.

## Reporting a Vulnerability

If you spot a security or privacy issue in the documentation, release checksums, or app behavior, please open a **Bug Report** issue (without attaching any account tokens, save files, or personal data).
