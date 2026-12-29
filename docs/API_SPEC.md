# Muv-Luv Girls Garden X — Android APK (`1.0.77`) Deep-Scan API & Private Server Specification

> **Primary Lead:** MCP REA (`inspect_apk_signature`, `open_binary`, `inspect_artifact`, `extract_artifact`, `inspect_il2cpp_metadata`, `inspect_native_exports`, `export_evidence_bundle`)  
> **Target:** `1204_2_1_MuvLuvGirlsGardenX.apk` (SHA-256: `e7e2d9184b68c63540d743bcd9ad8ee73152a16783f24f2bf739962a38b002dc`, `248,278,817` bytes)  
> **Comparison Baseline:** `Windows PrivateServer` Windows Client (`1.0.75`, `muv_luv_girlsgardenx_cl.exe`) & `garden-sandbox/PrivateServer`

---

## 1. APK Overview & Internal Structure

| Property | Value (Observed) |
|---|---|
| **Package Name** | `com.erolabs.kms.muvluvgg` (`AndroidManifest.xml`) |
| **Version Name** | `1.0.77` (`AndroidManifest.xml` & `ApplicationConfiguration`) |
| **Deep Link Scheme** | `erolabs635379c8` (`com.erolabs.sdk.deeplink.DeepLinkActivity`) |
| **Main Activity** | `com.kms.muvluv.UnityPlayerActivityOverride` |
| **APK Signing** | v2 only (1 signer, cert SHA-256 `6dd7e019c53f5650e4f984dbeb9c6e754518778737c37370a6aa3000d952f93a`); no v1, v3, v3.1, or source stamp |
| **Unity Engine** | `6000.0.59f2` (IL2CPP metadata v31, `global-metadata.dat`: `26,323,340` bytes) |
| **Native ABI** | `arm64-v8a` only (`libil2cpp.so` 175.6 MB, `libunity.so`, `libmain.so`, `lib_burst_generated.so`, `libc++_shared.so`, `libswappywrapper.so`, `libsigner.so`) |
| **DEX Files** | `classes.dex` (`8,834,836` bytes), `classes2.dex` (`4,740,076` bytes) |
| **IL2CPP Counts** | `148` assemblies, `32,160` types, `197,363` methods, `135,464` fields, `26,757` string literals |
| **Platform / Rating Config** | `assets/bc.neko` (`\x92\x05\x05` = MessagePack `[5, 5]` → EROLabs), `assets/rc.neko` (`\x91\xc3` = MessagePack `[true]` → Adult/X) |
| **Addressables** | `2.7.4` (`assets/aa/settings.json`, `catalog.bin`, `catalog.hash`, `assets/aa/Android/*.bundle`) |

### Key Native & Managed Components
- **`lib/arm64-v8a/libil2cpp.so` + `assets/bin/Data/Managed/Metadata/global-metadata.dat`**: Contains all game logic (`GameUi.dll`, `Api.dll`, `Battle.dll`, `Minigames.dll`, `AssetManagement.dll`, `Configuration.dll`, `Platform.dll`), `com.Tivadar.Best.HTTP.dll`, `MessagePack.dll`, `Newtonsoft.Json.dll`, and `Erolabs.Sdk*.dll` (`v2.2.4`).
- **`lib/arm64-v8a/libsigner.so`**: Exports only `Java_com_adjust_sdk_sig_NativeLibHelper_nOnResume` and `Java_com_adjust_sdk_sig_NativeLibHelper_nSign` (Adjust SDK attribution signing, **not** game API signing).
- **`assets/bin/Data/69fad2f20fce52c4487dbff3168d449a`**: Serialized `Assets.Configuration.ApplicationConfiguration` asset containing titles, `1.0.77`, all 5 `EnvConfiguration` URLs, `ClientKey`, platform app IDs, and 8 RS256 config JWTs.

---

## 2. Transport, Headers & Serialization Protocol

### 2.1 HTTP Transport & Headers (`IzanamiNetworkUtilizationManager`)
All REST API calls are routed through `Assets.Api.Client.ApiClient` → `IzanamiNetworkUtilizationManager.SendRequest` using `Best.HTTP`:
- **`Accept`**: `application/vnd.msgpack` (or `application/json` on `GET /api/Environment/EnvConfiguration`)
- **`Content-Type`**: `application/vnd.msgpack` (on `POST`/`PUT` requests with payload)
- **`X-Request-Id`**: UUID v4 (`Guid.NewGuid().ToString()`)
- **`Authorization`**: `Bearer <UserToken>` (omitted on unauthenticated calls like `EnvConfiguration` and `erolabs/auth`)
- **`X-Platform`**: `erolabs` (from `GetPlatformName()`, `bc.neko` platform `5`)
- **`X-Device`**: `"android"` (inferred from `RuntimePlatform.Android`; Windows client uses `"client"`)
- **`X-Rating`**: `adult` (from `GetRatingName()`, `rc.neko` = `[true]`)
- **`X-Client-Key`**: `ODUzfhA/RX/9Kg4LpcbP/Q==` (observed in `ApplicationConfiguration` at offset `0x37c`; Windows `1.0.75` used `8IfMKXWYcL2fzZrDAZRy/A==`)
- **`x-client-version`**: `1.0.77`
- **`X-Language`**: Client language code
- **`x-masterdata-version`**: Current cached master data version (when set)
- **`x-assets-version`**: Application/asset version header (present in `global-metadata.dat` string literals)
- **Request Signing / HMAC**: **None.** No client-side HMAC or body signature is computed for game APIs.
- **Realtime (`Best.SignalR` / `Best.WebSockets`)**: Used only for chat pub/sub (`RealtimeHub`), not required for core gameplay.

### 2.2 MessagePack Wire Format (`MessagePackStartup` & `ApiResponse<T>`)
- **Compression**: `MessagePackCompression.Lz4BlockArray` (`ExtType 98`, 64 KiB LZ4 blocks; `Lz4Block` `ExtType 99` also supported).
- **DTO Layout**: Positional 0-indexed MessagePack arrays matching `[Key(N)]` / `*Formatter::Serialize` order (e.g. `ErolabsAuthenticatePayload` = `[AccessToken, DeviceId]`).
- **Response Envelope (`ApiResponse<T>`)**: Sequential 5-object MessagePack root stream (`Errors`, `Result`, `Present`, `Deleted`, `Notifications`) — identical to `Windows PrivateServer` (`API_SEQUENCES_MASTER.md` §1.2 & `ApiEnvelope.cs`).

---

## 3. Authentication & Boot Flow

1. **Environment Discovery (`GetEnvironment`)**:
   - Unauthenticated `GET` (`Accept: application/json`) to `EnvConfiguration`:
     - Default: `https://api-game.muvluv-girls-garden.com/api/Environment/EnvConfiguration`
     - East Asia: `https://api-game-eastasia.muvluv-girls-garden.com/api/Environment/EnvConfiguration`
     - East US 2: `https://api-game-eastus2.muvluv-girls-garden.com/api/Environment/EnvConfiguration`
     - EROLabs Asia: `https://www.liminalprotocol.com/api/Environment/EnvConfiguration`
     - EROLabs US: `https://api-game-eastus2.muvluv-girls-garden.com/api/Environment/EnvConfiguration`
   - Returns `IzanamiEnvironmentConfiguration` JSON (`backendUrl`, `assetsUrl`, `staticContentUrl`, `masterDataUrl`, `maintenanceUrl`, `paymentHandlerUrl`, `contactFormUrl`, `appId`, `isAdult`, `isDebugMode`, `isMaintenance`, `isSandbox`, `isSubscription`).
2. **EROLabs SDK Login (`Erolabs.Sdk v2.2.4`)**:
   - `ErolabsSDKManager.OpenLoginAsync` opens WebView / Custom Tabs (`ErolabsAndroidWebViewBridge`) with deep-link callback `erolabs635379c8://...`, yielding `AccessToken` and `DeviceId`.
3. **Backend Auth Exchange**:
   - `POST /api/Account/erolabs/auth` with `[AccessToken, DeviceId]` → returns `ErolabsAuthResult` containing `Token: AccountToken` (`[Type, Value, IsMaintenance]`).
4. **World & Session Login**:
   - `GET /api/worlds` → list of `WorldGroup` / `World`.
   - `POST /api/worlds/{worldMasterId}/login` → returns session `AccountToken`.
   - `POST /api/account/login` → finalizes account login.
5. **Master Data & User State Hydration**:
   - `GET /api/data/master` → returns `MasterDataManifest` (`[path, hash, version, ...]`) pointing to `masterDataUrl`.
   - `GET /api/data/user` → returns `List<IDataObject>` (`[tag, payload]` rows) to hydrate client `MemoryDB`.

---

## 4. Complete API Endpoint Catalog (`349` Routes + Trace URL)

All `349` `/api/...` paths extracted from `global-metadata.dat` (`apk_api_paths.txt`), matching `345` `ApiClient` methods:

### 4.1 Environment & Auth / Account (29 routes)
- `GET /api/Environment/EnvConfiguration`
- `POST /api/Account/erolabs/auth`, `/api/Account/erolabs/upgrade`
- `POST /api/Account/Dmm/auth`, `/api/Account/Dmm/authClient`, `/api/Account/dmmClient/auth`, `/api/Account/dmmUpgradeGuestAccount`
- `POST /api/Account/Johren/auth`, `/api/Account/steamworks/auth`
- `POST /api/Account/registerGuestAccount`, `/api/Account/upgradeGuestAccount`, `/api/Account/signIn`
- `POST /api/Account/confirmDataLinkageGuest`, `/api/Account/confirmDataLinkageWebGL`, `/api/Account/executeDataLinkageGuest`, `/api/Account/executeDataLinkageWebGL`, `/api/Account/registerDataLinkageAccount?`
- `GET /api/Account/getAccessToken`, `/api/Account/getHelloToken`
- `POST /api/account/login`, `/api/account/ageSegment?`, `/api/account/birthday?`, `/api/account/delete`, `/api/account/delete/request?`, `/api/account/confirmationCode`
- `GET/POST /api/account/user/profile`, `/api/account/users/{userCode}`, `/api/account/user/character-thumbnail?`, `/api/account/user/friendMemory?`, `/api/account/user/memory-thumbnail?`, `/api/account/user/player-thumbnail?`, `/api/account/user/trophy?`, `/api/account/user/trophies/{mTrophyId}/viewed`
- EROLABS v2 SDK endpoints: `/api/v2/account/game/bind`, `/api/v2/checkLoginUrl`, `/api/v2/game/{0}/purchase/state`, `/api/v2/token/access`, `/api/v2/token/convert-v1-to-v2`, `/api/v2/user`, `/api/v2/user/games/status/`

### 4.2 Core Data, Worlds, Home, Inbox, Login Bonus & Tutorial (20 routes)
- `GET /api/worlds`, `POST /api/worlds/{worldMasterId}/login`
- `GET /api/data/master`, `GET /api/data/user`
- `POST /api/loginBonuses/tryReceive`, `/api/loginBonuses/{mLoginBonusId}/receiveCountUp`, `/api/loginBonuses/{mLoginBonusId}/{day}/receive`
- `GET/POST /api/home/background/configuration`, `/api/home/background/unlock`, `/api/home/random/configuration`, `/api/home/soundtrack/configuration`
- `POST /api/inboxes/check`, `/api/inboxes/cross-receive`, `/api/inboxes/receive`, `/api/inboxes/{uInboxId}/receive`
- `GET/POST /api/announcements/articles`, `/api/announcements/articleTabs/{tabCategory}/read`, `/api/announcements/gameGuides`, `/api/announcements/images`
- `POST /api/tutorial/help/view`, `/api/tutorial/progress?`, `/api/unlockFunction/{mUnlockFunctionId}/openViewed`, `/api/unlockFunction/{mUnlockFunctionId}/tutorialViewed`
- `POST /api/Spoilers/{spoilerAlertMasterId}/accept`, `/api/tracking/trackEvent`, `/api/survey/open`, `/api/serial-code/use?`

### 4.3 Battle, Party, Characters, Modules & Actuators (42 routes)
- **Battle**: `/api/battle/start`, `/api/battle/start-circle-assist` *(new in 1.0.77)*, `/api/battle/start-circle-host` *(new in 1.0.77)*, `/api/battle/start-composite-tactic`, `/api/battle/start-debug`, `/api/battle/start-debug-json`, `/api/battle/start-total-war`
- **Party**: `/api/party/beforeBattle`, `/api/party/beforeBattle/compositeTactic`, `/api/party/rental`, `/api/party/save-parties`, `/api/party/{partyId}`, `/api/party/{partyId}/characters`, `/api/party/{partyId}/memories`, `/api/party/{partyId}/name?`
- **Characters & LevelLink**: `/api/character/costume`, `/api/character/levelups`, `/api/character/{uCharacterId}/levelup?`, `/api/character/{uCharacterId}/levelReset`, `/api/character/rarity/activate/{uCharacterId}`, `/api/character/skills/{uCharacterId}/{mCharacterSkillId}/levelup`, `/api/character/{uCharacterId}/operatingSystem/levelUp`, `/api/characters/change-view`, `/api/characters/{uCharacterId}/present`, `/api/character/levelLink/open/{position}`, `/api/character/levelLink/unlock`, `/api/character/levelLinks/lock`, `/api/character/levelLinks/{position}/coolTime/release`, `/api/character/levelLinks/{position}/remove`, `/api/character/levelLinks/{position}/set/{uCharacterId}`
- **Modules & Actuators**: `/api/actuators/{mActuatorId}/levelUp`, `/api/modules/gears/customAndLockSetting`, `/api/modules/{moduleId}/gears/custom?`, `/api/modules/{moduleId}/level-up?`, `/api/modules/{moduleId}/tier-up`, `/api/modules/{uModuleId}/gears/accept`

### 4.4 Episodes, Scenes, SNS, Spot & Events (19 routes)
- **Episodes/Scenes**: `/api/episodes/read`, `/api/episodes/{mEpisodeId}/read`, `/api/episodes/{mEpisodeId}/switchFavorite`, `/api/episodes/activate-chapter?`, `/api/episode/scenes/{mSceneId}/dataSource`, `/api/episode/scenes/{mSceneId}/branchSelection/{mSceneBranchSelectionId}`
- **SNS**: `/api/sns/companyPosts/{mSnsCompanyPostId}/getReward`, `/api/sns/posts/branches/{mSnsPostBranchId}/branchSelection/{mSnsPostBranchSelectionId}`, `/api/sns/posts/reads`, `/api/sns/posts/{mSnsPostId}/read`, `/api/sns/talks/{mTalkId}/finish`, `/api/sns/timeLines/reads`, `/api/sns/timeLines/{mSnsTimelineId}/reads`
- **Spot & Events**: `/api/spot/area-first-view`, `/api/spot/meeting/character`, `/api/spot/{mSpotCharacterId}/skip`, `/api/event/{mEventGroupId}/setFirstViewed`, `/api/locations/{mLocationId}/viewChangeStage`, `/api/mainQuest/chapterProgress?`, `/api/mainQuest/friendLocations?`, `/api/quest/{mQuestId}/clearParties`

### 4.5 Gacha, Shop, Exchange, Missions, Flashes & VIP (18 routes)
- **Gacha**: `/api/gachas/{mGachaDetailsId}/roll`, `/api/gachas/{mGachaId}/wishList`, `/api/gachas/{mGachaId}/wishListPickup`
- **Shop & Exchange**: `/api/shop/{shopProductMasterId}/purchase`, `/api/shop/{shopProductMasterId}/viewed`, `/api/exchange/exchangeThing?`, `/api/exchange/manualReset?`, `/api/items/consume`
- **Missions & Flashes**: `/api/missions/receive-all-current-rewards`, `/api/missions/receive-gradual-rewards?`, `/api/missions/receive-pass-rewards?`, `/api/missions/{mMissionId}/receive-current-rewards`, `/api/flashes`, `/api/flashes/{flashMasterId}/give`, `/api/flashes/{flashMasterId}/steps/{step}/give`
- **VIP**: `/api/vipRank/levelUp`, `/api/vipRank/purchase`, `/api/vipRank/receive`

### 4.6 Maze, MG-Battle, MiniGames, Mining, Volunteers & Grand Prix (43 routes)
- **Maze**: `/api/maze/combatPowers`, `/api/maze/{mazeId}`, `/api/maze/{mazeId}/clears`, `/api/maze/{mazeId}/command`, `/api/maze/{mazeId}/editAfflictions`, `/api/maze/{mazeId}/query`, `/api/maze/{mazeId}/start`, `/api/pre-festival-maze-rankings/{mazeId}`, `/api/unexplored-maze-rankings/{mazeId}`
- **MG-Battle**: `/api/mg-battle-ranking?`, `/api/mg-battle/change-event-entry?`, `/api/mg-battle/change-opponent?`, `/api/mg-battle/decide-opponents`, `/api/mg-battle/receive-rank-up-rewards`, `/api/mg-battle/receive-season-rewards`, `/api/mg-battle/start?`
- **MiniGames**: `/api/miniGame/{mMiniGameId}/eatRun/start`, `/api/miniGame/{mMiniGameId}/eatRun/end`, `/api/miniGame/{mMiniGameId}/eatRun/ranking/inCircle`, `/api/miniGame/{mMiniGameId}/stepClimb/start`, `/api/miniGame/{mMiniGameId}/stepClimb/end`, `/api/miniGame/{mMiniGameId}/ranking/inCircle`
- **Mining & Volunteers**: `/api/mining/receive`, `/api/mining/set-sd-character?`, `/api/mining/skip`, `/api/mining/view-sd-character?`, `/api/volunteers/endAll`, `/api/volunteers/select`, `/api/volunteers/{uVolunteerId}/begin?`, `/api/volunteers/{uVolunteerId}/end`
- **Grand Prix**: `/api/grand-prix/bet`, `/api/grand-prix/confirm-result`, `/api/grand-prix/entry`, `/api/grand-prix/get-battle-info?`, `/api/grand-prix/get-battle-result?`, `/api/grand-prix/get-bet-target-details`, `/api/grand-prix/get-group-info?`, `/api/grand-prix/get-participant-info`, `/api/grand-prix/get-participant-profile?`, `/api/grand-prix/outright-bet`

### 4.7 Circle, Circle Battle, Friends, Rankings, Tactic, Total War & Zartum War (58 routes)
- **Circle**: `/api/circle/approve?`, `/api/circle/available-thumbnails`, `/api/circle/bulk-approve`, `/api/circle/bulk-reject`, `/api/circle/cancel-invite`, `/api/circle/cancel-join-request`, `/api/circle/create`, `/api/circle/current-status`, `/api/circle/disband`, `/api/circle/edit-information`, `/api/circle/expulsion`, `/api/circle/help-points-receive`, `/api/circle/invitations`, `/api/circle/invite`, `/api/circle/invited-members`, `/api/circle/join-request?`, `/api/circle/leave`, `/api/circle/members`, `/api/circle/my-circle`, `/api/circle/receive-reward`, `/api/circle/recommendations`, `/api/circle/recommendations-from-tags?`, `/api/circle/reject?`, `/api/circle/requests`, `/api/circle/search?`, `/api/circle/set-support-characters`, `/api/circle/transfer-leader?`, `/api/circle-rankings`
- **Circle Battle**: `/api/circle-battle-rankings`, `/api/circle-battle/get`, `/api/circle-battle/get/reward`, `/api/circle-battle/setGroup`, `/api/circle-battle/{mCircleBattleId}/assistList` *(new)*, `/api/circle-battle/{mCircleBattleId}/buyStrategyBuff/{mStrategyBuffId}/{level}` *(new)*, `/api/circle-battle/{mCircleBattleId}/editAfflictions` *(new)*, `/api/circle-battle/{mCircleBattleId}/ranking/getReward`, `/api/circle-battle/{mCircleBattleId}/ranking/inCircle`, `/api/circle-battle/{mCircleBattleId}/reward-status` *(new)*, `/api/circle-battle/{mCircleBattleId}/setRecommendation/{uCircleBattleMemberId}` *(new)*, `/api/circle-battle/{mQuestId}/check`, `/api/circle-battle/{mQuestId}/check/assist/{uCircleBattleMemberId}` *(new)*
- **Friends**: `/api/friends`, `/api/friends/acceptRequest`, `/api/friends/cancelRequest`, `/api/friends/receivedRequests`, `/api/friends/rejectRequest`, `/api/friends/remove`, `/api/friends/search?`, `/api/friends/sendRequest?`, `/api/friends/sentRequests`
- **Rankings / Composite Tactic / Tactic / Total War / Zartum War**: `/api/rankings`, `/api/rankings/receive`, `/api/rankings/{rankingMasterId}/receive`, `/api/composite-tactic-rankings`, `/api/compositeTactic/{mCompositeTacticId}/ranking/getData?`, `/api/compositeTactic/{mCompositeTacticId}/ranking/getData/isExistYesterday`, `/api/compositeTactic/{mCompositeTacticId}/ranking/getReward`, `/api/tactic-rankings`, `/api/tactic/update`, `/api/tactic/{mTacticId}/ranking/getData?`, `/api/tactic/{mTacticId}/ranking/getReward`, `/api/tactic/{mTacticId}/{groupId}/setDraw?`, `/api/total-war/get`, `/api/total-war/get/reward`, `/api/total-war/set/{eventId}/{sequence}`, `/api/zartum-war-rankings/{mLocationId}/{mWorldId}`, `/api/zartum-war-top-rankings/{mLocationId}`, `/api/zartum-war/get`, `/api/zartum-war/get/reward`, `/api/zartum-war/set/{eventId}`, `/api/zartum-war/set/{eventId}/{sequence}`, `/api/zartum-war/{mZartumWarPhaseId}/ranking/getReward`

### 4.8 Store / Payments & Debug (120+ routes)
- **Payments/Subscriptions**: `/api/erolabs/canStart`, `/api/erolabs/finalizePayments`, `/api/erolabs/makePayment`, `/api/googleplay/*`, `/api/appstore/*`, `/api/nutaku/*`, `/api/steamworks/*`, `/api/payment/dmm-*`, `/api/payment/johren-*`, `/api/subscription/*`
- **Debug**: `/api/Debugs/*`, `/api/debug/*` (60+ routes for dev/QA), plus trace URL `https://a.hyenadata.net/api/trace/request`.

---

## 5. SSL Pinning, Encryption & APK Patching Points

1. **SSL/TLS Pinning**:
   - **None in Unity/IL2CPP.** Zero custom `UnityEngine.Networking.CertificateHandler` subclasses or pinning checks exist in `Api.dll`, `GameUi.dll`, `Configuration.dll`, `Platform.dll`, `AssetManagement.dll`, or `Erolabs.Sdk*.dll`.
   - `okhttp3.CertificatePinner` in `classes2.dex` is standard bundled OkHttp3 library code.
   - Standard Android HTTPS trust rules apply; if pointing the patched APK to a local HTTP (`http://10.0.2.2:5055` or LAN `http://192.168.x.x:5055`) private server, ensure `android:usesCleartextTraffic="true"` or a `network_security_config.xml` is present in `AndroidManifest.xml`.
2. **Primary Patching Points for Private-Server APK**:
   - **Option A (Cleanest — Asset + Manifest Patch)**:
     1. Replace the 5 `EnvConfiguration` URLs inside `assets/bin/Data/69fad2f20fce52c4487dbff3168d449a` (`ApplicationConfiguration`) with `http://<PRIVATE_SERVER_HOST>:5055/api/Environment/EnvConfiguration` (or HTTPS). Since `EnvConfiguration` supplies `backendUrl`, `assetsUrl`, `staticContentUrl`, and `masterDataUrl` dynamically at boot, redirecting `EnvConfiguration` redirects **all** game API and CDN traffic!
     2. Enable cleartext HTTP in `AndroidManifest.xml` (if using `http://`) and re-sign the APK with v2/v3 signing (`apksigner`).
   - **Option B (Runtime Hook — LSPosed / Frida / Native Hook)**:
     - Hook `Assets.Api.Client.ApiClient.GetEnvironment` / `SetEnvironment` or `Best.HTTP.HTTPRequest.Send` in `libil2cpp.so` (equivalent to `Windows PrivateServer`'s `PrivateServerRedirect/Plugin.cs`), if you also want to intercept `Erolabs.Sdk` or hardcoded URLs without modifying `assets/bin/Data/`.

---

## 6. Assets, CDN, Master Data & Text Encodings

- **Addressables (`assets/aa/settings.json`)**: `Unity.Addressables 2.7.4`, remote catalog hash at `rlp/catalog_2026.12.01.13.30.58.hash`. `AssetManagement.dll` uses `AddressablesAssetProvider` (`BundleAssets/`) and `DirectAssetProvider` (`DirectAssets/`) resolved against `assetsUrl` and `staticContentUrl` from `EnvConfiguration`.
- **Master Data (`MasterDataPackage`)**: `[MasterData, Version]` serialized with `MessagePack` `Lz4BlockArray` (optionally GZip-wrapped), fetched from `masterDataUrl` using the path returned by `GET /api/data/master`.
- **Text Encodings**: Network payloads, `MasterData`, `ApplicationConfiguration`, and `global-metadata.dat` use **UTF-8**. Japanese UI/story strings in `API` responses and scene JSONs are UTF-8.

---

## 7. Windows PrivateServer Windows Client Comparison (`1.0.75` vs `1.0.77`)

| Aspect | Windows PrivateServer (Windows `1.0.75`) | GardenSandbox-Android (Android APK `1.0.77`) |
|---|---|---|
| **Unity / IL2CPP** | `6000.0.59f2` / Metadata v31 | `6000.0.59f2` / Metadata v31 (**Identical**) |
| **Wire Format** | MessagePack `Lz4BlockArray` + 5-object `ApiResponse<T>` | MessagePack `Lz4BlockArray` + 5-object `ApiResponse<T>` (**Identical**) |
| **X-Client-Key** | `8IfMKXWYcL2fzZrDAZRy/A==` | `ODUzfhA/RX/9Kg4LpcbP/Q==` (**Updated**) |
| **x-client-version** | `1.0.75` | `1.0.77` (**Updated**) |
| **X-Platform / X-Rating** | `erolabs` / `adult` | `erolabs` / `adult` (**Identical**) |
| **Shared `/api/...` Routes** | 337 routes | 337 routes (**Identical**) |
| **New Routes in `1.0.77`** | — | **12 new Circle Battle routes** (`/api/battle/start-circle-assist`, `/api/battle/start-circle-host`, `/api/circle-battle/{mCircleBattleId}/assistList`, `buyStrategyBuff`, `editAfflictions`, `reward-status`, `setRecommendation`, `check/assist`, + 4 debug routes) |

---

## 8. Recommended Private Server Stack

**Recommendation: C# (.NET 8/9 ASP.NET Core) — Reuse `Windows PrivateServer`'s `garden-sandbox/PrivateServer` directly.**
- **Why**: `Windows PrivateServer` already implements the exact `ApiEnvelope.cs` (`Lz4BlockArray` + 5-object sequential `ApiResponse<T>` stream), `UnlockAllBuilder.cs` (13 master tables), `SaveStore.cs`, `AuthAndBootEndpoints.cs`, `EpisodeEndpoints.cs`, and `CdnProxyEndpoints.cs` (`yeuv.rwmoju.com` pass-through cache + `empty_scene` fallback).
- **Minimal Changes Needed for Android `1.0.77`**:
  1. Add/verify handlers for the 12 new Circle Battle endpoints (or let the existing `ANY /api/{**rest}` catch-all handle them initially).
  2. Ensure `EnvConfiguration` returns the LAN/emulator-reachable `baseUrl` (e.g., `http://10.0.2.2:5055` for Android Emulator or `http://<LAN_IP>:5055` for physical devices — note `PrivateServer` already derives `baseUrl` dynamically from the incoming HTTP `Host` header!).
  3. Serve Android Addressables (`Android/*.bundle`) via `CdnProxyEndpoints` (`GET /cdn/...`) just like Windows (`StandaloneWindows64/*.bundle`).

