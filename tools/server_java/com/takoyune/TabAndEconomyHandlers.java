package com.takoyune;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Economy, Gacha, Exchange, Progression, Rankings, Event War, Grand Prix,
 * Profile, Friends, Announcements, and Realtime SignalR negotiate handlers
 * ported from GardenSandbox (PC) EconomyAndActivityEndpoints.cs, ProgressionEndpoints.cs,
 * UiTabEndpoints.cs, TabDtoFactory.cs, EventTabDtoFactory.cs, and RealtimeEndpoints.cs.
 */
final class TabAndEconomyHandlers {

    private final SaveStore store;

    TabAndEconomyHandlers(SaveStore store) {
        this.store = store;
    }

    boolean tryHandle(String method, String lower, String query, byte[] reqBody, OutputStream out) throws IOException {
        Map<String, String> qp = parseQuery(query);

        // ---- SignalR negotiate (Tier 3) ----
        if ("POST".equals(method) && "/realtime/negotiate".equals(lower)) {
            String cid = java.util.UUID.randomUUID().toString().replace("-", "");
            String json = "{\"negotiateVersion\":1,\"connectionId\":\"" + cid
                + "\",\"connectionToken\":\"" + cid
                + "\",\"availableTransports\":[{\"transport\":\"WebSockets\",\"transferFormats\":[\"Text\",\"Binary\"]}]}";
            LocalServer.sendResponse(out, 200, "application/json; charset=utf-8", null,
                json.getBytes(StandardCharsets.UTF_8), false);
            return true;
        }

        // ---- Episode branch selection ----
        if ("POST".equals(method) && lower.startsWith("/api/episode/scenes/") && lower.contains("/branchselection/")) {
            long[] ids = parseTwoLongs(lower);
            long sceneId = ids[0];
            long selId = ids[1];
            long branchMasterId = selId >= 10L ? selId / 10L : selId;
            Object[] row = store.setSceneBranch(sceneId, branchMasterId, selId);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { row }, new Object[0]);
            return true;
        }

        // ---- Gacha ----
        if ("POST".equals(method) && lower.startsWith("/api/gachas/") && lower.endsWith("/roll")) {
            long detailId = LocalServer.parseFirstLongInPath(lower);
            int pullCount = store.getGachaRollCount(detailId);
            List<Object[]> pulls = new ArrayList<>(pullCount);
            synchronized (store) {
                int count = store.characters.size();
                int start = count > 0 ? (int) (Math.abs(detailId + store.gachaRollCount) % count) : 0;
                for (int i = 0; i < pullCount; i++) {
                    long cid = count > 0 ? store.characters.get((start + i * 7) % count).masterId : 100201L;
                    pulls.add(LocalServer.receivedThing(2, cid, 1));
                }
                store.recordGachaRoll(detailId);
            }
            LocalServer.sendMsgPackOk(out, new Object[] { pulls, new Object[0], new Object[0] });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/gachas/") && lower.endsWith("/wishlist")) {
            long gachaId = LocalServer.parseFirstLongInPath(lower);
            long[] wishes = new long[18];
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    for (int i = 0; i < Math.min(18, arr.size()); i++) {
                        wishes[i] = arr.get(i) instanceof Number ? ((Number) arr.get(i)).longValue() : 0L;
                    }
                }
            } catch (Exception ignored) {
            }
            Object[] row = store.setGachaWish(gachaId, wishes);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { row }, new Object[0]);
            return true;
        }
        if ("GET".equals(method) && lower.startsWith("/api/gachas/") && lower.endsWith("/wishlistpickup")) {
            long gachaId = LocalServer.parseFirstLongInPath(lower);
            long detailId = gachaId > 0 ? gachaId : 1L;
            List<Object[]> thingProbs = new ArrayList<>();
            synchronized (store) {
                int n = Math.min(5, store.characters.size());
                float prob = n > 0 ? (0.04f / n) : 0.04f;
                for (int i = 0; i < n; i++) {
                    thingProbs.add(new Object[] { 2, store.characters.get(i).masterId, 1L, prob, true });
                }
            }
            java.util.Map<Object, Object> rates = new LinkedHashMap<>();
            rates.put(3, 0.04f);
            Object[] box = new Object[] { detailId * 10L + 1L, rates, 1, thingProbs, new Object[0] };
            Object[] lineup = new Object[] { detailId, detailId, new Object[] { box } };
            LocalServer.sendMsgPackOk(out, new Object[] { lineup });
            return true;
        }

        // ---- Shop & Exchange & Items ----
        if ("POST".equals(method) && lower.startsWith("/api/shop/") && lower.endsWith("/purchase")) {
            long prodId = LocalServer.parseFirstLongInPath(lower);
            store.purchaseShopProduct(prodId);
            LocalServer.sendMsgPackOk(out, new Object[] { LocalServer.receivedThing(5, 0L, 1000) });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/shop/") && lower.endsWith("/viewed")) {
            long prodId = LocalServer.parseFirstLongInPath(lower);
            store.markShopProductViewed(prodId);
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && "/api/exchange/exchangething".equals(lower)) {
            long thingId = parseLong(qp.get("mexchangethingid"), 10001L);
            int qty = 1;
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?> && !((List<?>) dec).isEmpty() && ((List<?>) dec).get(0) instanceof Number) {
                    qty = Math.max(1, ((Number) ((List<?>) dec).get(0)).intValue());
                }
            } catch (Exception ignored) {
            }
            SaveStore.ExchangeResult ex = store.exchangeThing(thingId, qty);
            Object[] res = new Object[] { LocalServer.receivedThing(ex.rewardType, ex.rewardId, ex.rewardQty * qty) };
            LocalServer.sendMsgPackOk(out, res, new Object[] { ex.presentTag81 }, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/exchange/manualreset".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && "/api/items/consume".equals(lower)) {
            int qty = 1;
            long itemId = 0L;
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    if (!arr.isEmpty() && arr.get(0) instanceof Number) itemId = ((Number) arr.get(0)).longValue();
                    if (arr.size() >= 2 && arr.get(1) instanceof Number) qty = Math.max(1, ((Number) arr.get(1)).intValue());
                }
            } catch (Exception ignored) {
            }
            store.consumeItem(itemId, qty);
            LocalServer.sendMsgPackOk(out, new Object[] { LocalServer.receivedThing(5, 0L, qty * 1000) });
            return true;
        }

        // ---- Volunteers, Mining, Missions, LoginBonuses ----
        if ("POST".equals(method) && lower.startsWith("/api/volunteers/")) {
            if (lower.endsWith("/endall")) {
                LocalServer.sendMsgPackOk(out, new Object[] { LocalServer.receivedThing(5, 0L, 10000) });
                return true;
            }
            if (lower.endsWith("/end")) {
                LocalServer.sendMsgPackOk(out, new Object[] { LocalServer.receivedThing(5, 0L, 5000) });
                return true;
            }
            if (lower.endsWith("/begin") || lower.endsWith("/select")) {
                LocalServer.sendMsgPackOk(out, new Object[] { true });
                return true;
            }
        }
        if ("POST".equals(method) && lower.startsWith("/api/mining/")) {
            if (lower.endsWith("/receive") || lower.endsWith("/skip")) {
                store.addMoney(10000L);
            }
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/missions/")) {
            int amt = lower.contains("receive-all") || lower.contains("gradual") || lower.contains("pass") ? 100 : 50;
            LocalServer.sendMsgPackOk(out, new Object[] { LocalServer.receivedThing(6, 0L, amt) });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/loginbonuses/")) {
            if (lower.endsWith("/receivecountup")) {
                LocalServer.sendMsgPackOk(out, new Object[] { true });
                return true;
            }
            if (lower.endsWith("/receive")) {
                long lbId = LocalServer.parseFirstLongInPath(lower);
                Object[] entry = new Object[] { lbId, new Object[] { LocalServer.receivedThing(6, 0L, 100) }, null };
                LocalServer.sendMsgPackOk(out, new Object[] { entry });
                return true;
            }
            if (lower.endsWith("/tryreceive")) {
                LocalServer.sendMsgPackOk(out, new Object[0]);
                return true;
            }
        }

        // ---- Home Background / Soundtrack ----
        if ("POST".equals(method) && "/api/home/background/configuration".equals(lower)) {
            List<Object[]> present = new ArrayList<>();
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?> && !((List<?>) dec).isEmpty() && ((List<?>) dec).get(0) instanceof List<?>) {
                    List<?> slots = (List<?>) ((List<?>) dec).get(0);
                    for (Object o : slots) {
                        if (!(o instanceof List<?>)) continue;
                        List<?> sp = (List<?>) o;
                        if (sp.size() < 3) continue;
                        int slotNum = asInt(sp, 0, 1);
                        int type = asInt(sp, 1, 1);
                        long bgId = asLongObj(sp, 2, 1L);
                        Long c1 = sp.size() > 3 && sp.get(3) instanceof Number ? ((Number) sp.get(3)).longValue() : null;
                        String j1 = sp.size() > 4 && sp.get(4) != null ? String.valueOf(sp.get(4)) : null;
                        Long c2 = sp.size() > 5 && sp.get(5) instanceof Number ? ((Number) sp.get(5)).longValue() : null;
                        String j2 = sp.size() > 6 && sp.get(6) != null ? String.valueOf(sp.get(6)) : null;
                        Long mem = sp.size() > 7 && sp.get(7) instanceof Number ? ((Number) sp.get(7)).longValue() : null;
                        Long scen = sp.size() > 8 && sp.get(8) instanceof Number ? ((Number) sp.get(8)).longValue() : null;
                        boolean isAdult = sp.size() > 9 && sp.get(9) instanceof Boolean ? (Boolean) sp.get(9) : (slotNum <= 5);
                        Long illust = sp.size() > 10 && sp.get(10) instanceof Number ? ((Number) sp.get(10)).longValue() : null;
                        Object[] row = store.setHomeBackgroundSlot(
                            new SaveStore.HomeBgSlot(slotNum, type, bgId, c1, j1, c2, j2, mem, scen, isAdult, illust)
                        );
                        if (row != null) present.add(row);
                    }
                    if (!present.isEmpty()) store.persistPartyChanges();
                }
            } catch (Exception e) {
                ServerLog.error("HOME", "Failed to save background configuration", e);
            }
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/home/random/configuration".equals(lower)) {
            boolean isRandom = false;
            int lastSlot = 1;
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    isRandom = arr.size() > 0 && Boolean.TRUE.equals(arr.get(0));
                    lastSlot = arr.size() > 1 && arr.get(1) instanceof Number ? ((Number) arr.get(1)).intValue() : 1;
                }
            } catch (Exception ignored) {
            }
            Object[] tag190 = store.setHomeRandomConfig(isRandom, lastSlot);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { tag190 }, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/home/soundtrack/configuration".equals(lower)) {
            long bgmId = 2L;
            long[] randIds = new long[0];
            boolean isRandom = false;
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    if (arr.size() > 0 && arr.get(0) instanceof Number) bgmId = ((Number) arr.get(0)).longValue();
                    if (arr.size() > 1 && arr.get(1) instanceof List<?>) {
                        List<?> rList = (List<?>) arr.get(1);
                        randIds = new long[rList.size()];
                        for (int i = 0; i < rList.size(); i++) {
                            if (rList.get(i) instanceof Number) randIds[i] = ((Number) rList.get(i)).longValue();
                        }
                    }
                    if (arr.size() > 2 && arr.get(2) instanceof Boolean) isRandom = (Boolean) arr.get(2);
                }
            } catch (Exception e) {
                ServerLog.error("HOME", "Failed to save soundtrack configuration", e);
            }
            Object[] tag4 = store.setHomeSoundtrackConfig(bgmId, randIds, isRandom);
            ServerLog.info("HOME", "soundtrack bgmId=" + bgmId + " random=" + isRandom + " randCount=" + randIds.length);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { tag4 }, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/home/background/unlock".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }

        // ---- Progression: Modules, LevelReset, Party ----
        if ("POST".equals(method) && lower.startsWith("/api/modules/") && lower.endsWith("/level-up")) {
            long moduleId = LocalServer.parseFirstLongInPath(lower);
            String toLvStr = qp.get("tolevel");
            Integer toLevel = toLvStr != null && !toLvStr.isEmpty() ? (int) parseLong(toLvStr, 1L) : null;
            Object[] modRow = store.levelUpModule(moduleId, toLevel);
            Object[] present = modRow != null ? new Object[] { modRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/modules/") && lower.endsWith("/tier-up")) {
            long moduleId = LocalServer.parseFirstLongInPath(lower);
            Object[] modRow = store.tierUpModule(moduleId);
            Object[] present = modRow != null ? new Object[] { modRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/modules/gears/customandlocksetting".equals(lower)) {
            long moduleId = 0L;
            long itemMasterId = 1L;
            java.util.Set<Long> lockIds = new java.util.HashSet<>();
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    moduleId = asLongObj(arr, 0, 0L);
                    itemMasterId = asLongObj(arr, 1, 1L);
                    if (arr.size() > 2 && arr.get(2) instanceof List<?>) {
                        for (Object o : (List<?>) arr.get(2)) {
                            if (o instanceof Number) lockIds.add(((Number) o).longValue());
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            LocalServer.sendMsgPackOk(out, store.rollModuleGears(moduleId, itemMasterId, lockIds));
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/modules/") && lower.endsWith("/gears/custom")) {
            long moduleId = LocalServer.parseFirstLongInPath(lower);
            long itemMasterId = parseLong(qp.get("modulegearitemmasterid"), 1L);
            LocalServer.sendMsgPackOk(out, store.rollModuleGears(moduleId, itemMasterId));
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/modules/") && lower.endsWith("/gears/accept")) {
            long moduleId = LocalServer.parseFirstLongInPath(lower);
            List<Object[]> present = store.acceptModuleGears(moduleId);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        // ---- Character progression: level / rarity / skill / OS / present / LevelLink ----
        if ("POST".equals(method) && "/api/character/levelups".equals(lower)) {
            List<long[]> pairs = new ArrayList<>();
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    boolean singleRow = !arr.isEmpty()
                        && arr.stream().allMatch(o -> o instanceof Number);
                    if (singleRow) {
                        pairs.add(new long[] { asLongObj(arr, 0, 0L), asLongObj(arr, 2, 0L) });
                    } else {
                        for (Object item : arr) {
                            if (item instanceof List<?>) {
                                List<?> row = (List<?>) item;
                                pairs.add(new long[] { asLongObj(row, 0, 0L), asLongObj(row, 2, 0L) });
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            List<Object[]> present = store.levelUpCharacters(pairs);
            ServerLog.info("LEVELUP", "batch pairs=" + pairs.size() + " present=" + present.size());
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/skills/") && lower.endsWith("/levelup")) {
            long[] ids = parseTwoLongs(lower);
            Object[] skRow = store.levelUpCharacterSkill(ids[0], ids[1]);
            Object[] present = skRow != null ? new Object[] { skRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/") && lower.endsWith("/operatingsystem/levelup")) {
            long charId = LocalServer.parseFirstLongInPath(lower);
            Object[] chRow = store.levelUpOperatingSystem(charId);
            Object[] present = chRow != null ? new Object[] { chRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.matches("^/api/character/\\d+/levelup$")) {
            long charId = LocalServer.parseFirstLongInPath(lower);
            String toLvRaw = qp.get("tolevel");
            int target = (int) parseLong(toLvRaw,
                (long) store.getCharacterLevel(charId) + 1L);
            List<Object[]> present = store.levelUpCharacterWithSync(charId, target);
            ServerLog.info("LEVELUP", "single charId=" + charId + " qpToLevel=" + toLvRaw
                + " target=" + target + " newLv=" + store.getCharacterLevel(charId)
                + " present=" + present.size());
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/rarity/activate/")) {
            long charId = LocalServer.parseFirstLongInPath(lower);
            Object[] chRow = store.activateCharacterRarity(charId);
            Object[] present = chRow != null ? new Object[] { chRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/") && lower.endsWith("/levelreset")) {
            long charId = LocalServer.parseFirstLongInPath(lower);
            SaveStore.DeltaResult res = store.resetCharacterLevelWithSync(charId);
            if (!res.deleted.isEmpty()) {
                ServerLog.info("LEVELLINK", "levelReset charId=" + charId + " unlinkedDeleted=" + res.deleted.size());
            }
            LocalServer.sendMsgPackOk(out, new Object[0], res.present, res.deleted.toArray());
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/characters/") && lower.endsWith("/present")) {
            long charId = LocalServer.parseFirstLongInPath(lower);
            List<long[]> gifts = new ArrayList<>();
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?> && !((List<?>) dec).isEmpty()
                    && ((List<?>) dec).get(0) instanceof List<?>) {
                    for (Object gift : (List<?>) ((List<?>) dec).get(0)) {
                        if (gift instanceof List<?>) {
                            List<?> pair = (List<?>) gift;
                            gifts.add(new long[] { asLongObj(pair, 0, 0L), asLongObj(pair, 1, 1L) });
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            Object[] chRow = store.presentToCharacter(charId, gifts);
            Object[] present = chRow != null ? new Object[] { chRow } : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/actuators/") && lower.endsWith("/levelup")) {
            long actuatorId = LocalServer.parseFirstLongInPath(lower);
            Object[] actRow = store.levelUpActuator(actuatorId);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { actRow }, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/levellink/open/")) {
            int position = (int) LocalServer.parseFirstLongInPath(lower);
            LocalServer.sendMsgPackOk(out, new Object[] { true },
                store.openLevelLinkSlot(position), new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/character/levellink/unlock".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { true },
                store.unlockLevelLink(), new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/character/levellinks/lock".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { true },
                store.lockLevelLink(), new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/levellinks/") && lower.contains("/set/")) {
            long[] ids = parseTwoLongs(lower);
            SaveStore.DeltaResult res = store.setLevelLinkSlotWithDelta((int) ids[0], ids[1]);
            ServerLog.info("LEVELLINK", "set pos=" + ids[0] + " charId=" + ids[1]
                + " present=" + res.present.size() + " deleted=" + res.deleted.size());
            LocalServer.sendMsgPackOk(out, new Object[] { true },
                res.present, res.deleted.toArray());
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/levellinks/") && lower.endsWith("/remove")) {
            int position = (int) LocalServer.parseFirstLongInPath(lower);
            Object[] removed = store.removeLevelLinkSlot(position);
            ServerLog.info("LEVELLINK", "remove pos=" + position + " removed=" + (removed != null));
            Object[] deleted = removed != null
                ? new Object[] {
                    new Object[] { "LevelLinkSlot", 200000L + position }
                }
                : new Object[0];
            LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[0], deleted);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/character/levellinks/") && lower.endsWith("/cooltime/release")) {
            int position = (int) LocalServer.parseFirstLongInPath(lower);
            LocalServer.sendMsgPackOk(out, new Object[] { true },
                store.releaseLevelLinkCoolTime(position), new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/party/save-parties".equals(lower)) {
            List<Object[]> present = handleSaveParties(reqBody);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.matches("^/api/party/\\d+$")) {
            long partyId = LocalServer.parseFirstLongInPath(lower);
            List<Object[]> present = handlePartySlots(partyId, reqBody, true, true);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/party/") && lower.endsWith("/characters")) {
            long partyId = LocalServer.parseFirstLongInPath(lower);
            List<Object[]> present = handlePartySlots(partyId, reqBody, true, false);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/party/") && lower.endsWith("/memories")) {
            long partyId = LocalServer.parseFirstLongInPath(lower);
            List<Object[]> present = handlePartySlots(partyId, reqBody, false, true);
            LocalServer.sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return true;
        }

        // ---- Rankings & Tactic ----
        if ("GET".equals(method) && "/api/rankings".equals(lower)) {
            LocalServer.sendMsgPackOk(out, buildAllRankings());
            return true;
        }
        if ("GET".equals(method) && "/api/tactic-rankings".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(6, 1L, "Tactic Ranking", "", null) });
            return true;
        }
        if ("GET".equals(method) && "/api/composite-tactic-rankings".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(10, 1L, "Composite Tactic", "", null) });
            return true;
        }
        if ("GET".equals(method) && ("/api/circle-rankings".equals(lower) || "/api/circle-battle-rankings".equals(lower))) {
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(8, 1L, "Circle Ranking", "", null) });
            return true;
        }
        if ("GET".equals(method) && lower.startsWith("/api/pre-festival-maze-rankings/")) {
            long id = LocalServer.parseFirstLongInPath(lower);
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(11, id, "Maze Ranking", "", null) });
            return true;
        }
        if ("GET".equals(method) && lower.startsWith("/api/unexplored-maze-rankings/")) {
            long id = LocalServer.parseFirstLongInPath(lower);
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(7, id, "Unexplored Maze", "", null) });
            return true;
        }
        if ("GET".equals(method) && (lower.startsWith("/api/zartum-war-rankings/") || lower.startsWith("/api/zartum-war-top-rankings/"))) {
            long id = LocalServer.parseFirstLongInPath(lower);
            LocalServer.sendMsgPackOk(out, new Object[] { buildRanking(12, id, "Zartum War", "", null) });
            return true;
        }
        if ("POST".equals(method) && (lower.equals("/api/rankings/receive")
            || (lower.startsWith("/api/rankings/") && lower.endsWith("/receive")))) {
            LocalServer.sendMsgPackOk(out, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && ("/api/tactic/update".equals(lower)
            || (lower.startsWith("/api/tactic/") && lower.endsWith("/setdraw")))) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && (lower.startsWith("/api/tactic/") || lower.startsWith("/api/compositetactic/"))) {
            if (lower.endsWith("/isexistyesterday")) {
                LocalServer.sendMsgPackOk(out, new Object[] { false });
                return true;
            }
            if (lower.endsWith("/ranking/getdata") || lower.endsWith("/ranking/getreward")) {
                LocalServer.sendMsgPackOk(out, buildRawRanking());
                return true;
            }
        }

        // ---- Total War / Zartum War / Grand Prix ----
        if ("POST".equals(method) && "/api/total-war/get".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { 1L, null, null, false, new Object[0] });
            return true;
        }
        if ("POST".equals(method) && "/api/total-war/get/reward".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { new Object[0] });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/total-war/set/")) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && "/api/zartum-war/get".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { 2L, null, null, false, new Object[0], false });
            return true;
        }
        if ("POST".equals(method) && "/api/zartum-war/get/reward".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { new Object[0] });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/zartum-war/set/")) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/zartum-war/") && lower.endsWith("/ranking/getreward")) {
            LocalServer.sendMsgPackOk(out, buildRawRanking());
            return true;
        }
        if ("GET".equals(method) && "/api/grand-prix/get-participant-info".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { false });
            return true;
        }
        if ("GET".equals(method) && "/api/grand-prix/get-group-info".equals(lower)) {
            int grp = (int) parseLong(qp.get("tournamentgroup"), 1L);
            LocalServer.sendMsgPackOk(out, new Object[] { grp, new Object[0], new Object[0] });
            return true;
        }
        if ("GET".equals(method) && "/api/grand-prix/get-battle-info".equals(lower)) {
            Object[] pc = buildGrandPrixPartyChars();
            LocalServer.sendMsgPackOk(out, new Object[] { null, pc, pc, SaveStore.USER_CODE, SaveStore.USER_CODE });
            return true;
        }
        if ("GET".equals(method) && "/api/grand-prix/get-participant-profile".equals(lower)) {
            String code = qp.getOrDefault("usercode", SaveStore.USER_CODE);
            LocalServer.sendMsgPackOk(out, new Object[] { buildUserProfile(code), buildGrandPrixPartyChars(), 1, 1, false });
            return true;
        }
        if ("GET".equals(method) && "/api/grand-prix/get-bet-target-details".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[0]);
            return true;
        }

        // ---- Announcements, Flashes, Friends, Party BeforeBattle, Misc ----
        if ("GET".equals(method) && "/api/announcements/articles".equals(lower)) {
            MsgPack.DateTimeOffsetUtc now = MsgPack.DateTimeOffsetUtc.now();
            MsgPack.DateTimeOffsetUtc prev = new MsgPack.DateTimeOffsetUtc(now.epochSeconds - 86400L, 0);
            Object[] art = new Object[] { 1L, 1, 1, false, "", "Local Private Server", new Object[0], prev, now, 1 };
            LocalServer.sendMsgPackOk(out, new Object[] { art });
            return true;
        }
        if ("GET".equals(method) && "/api/announcements/gameguides".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { new Object[0], new Object[0] });
            return true;
        }
        if ("GET".equals(method) && "/api/flashes".equals(lower)) {
            MsgPack.DateTimeOffsetUtc close = new MsgPack.DateTimeOffsetUtc(
                MsgPack.DateTimeOffsetUtc.now().epochSeconds + 86400L, 0);
            long fId = store.flashIds.isEmpty() ? 1003L : store.flashIds.get(0);
            Object[] sale = new Object[] { "Private Server Offer", "", "", 0, "", 1L, new Object[0], "" };
            Object[] item = new Object[] { fId, 1, close, null, sale };
            LocalServer.sendMsgPackOk(out, new Object[] { item });
            return true;
        }
        if ("GET".equals(method) && "/api/friends".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { buildUserProfile("LOCALFRIEND01") });
            return true;
        }
        if ("GET".equals(method) && ("/api/friends/receivedrequests".equals(lower) || "/api/friends/sentrequests".equals(lower))) {
            LocalServer.sendMsgPackOk(out, new Object[0]);
            return true;
        }
        if ("GET".equals(method) && "/api/friends/search".equals(lower)) {
            String code = qp.getOrDefault("usercode", "LOCALFRIEND01");
            LocalServer.sendMsgPackOk(out, buildUserProfile(code));
            return true;
        }
        if ("GET".equals(method) && lower.startsWith("/api/account/users/")) {
            String code = lower.substring("/api/account/users/".length());
            LocalServer.sendMsgPackOk(out, buildUserProfile(code.toUpperCase(Locale.ROOT)));
            return true;
        }
        if ("GET".equals(method) && "/api/party/beforebattle".equals(lower)) {
            LocalServer.sendMsgPackOk(out, buildBeforeBattleParty(16));
            return true;
        }
        if ("GET".equals(method) && "/api/party/beforebattle/compositetactic".equals(lower)) {
            LocalServer.sendMsgPackOk(out, buildBeforeBattleParty(18));
            return true;
        }
        if ("GET".equals(method) && "/api/party/rental".equals(lower)) {
            long firstChar = store.getFirstCharMasterIdOrDefault();
            long mem = store.memoryIds.isEmpty() ? 10001L : store.memoryIds.get(0);
            Object[] item = new Object[] { SaveStore.USER_ID, 13505L, firstChar, mem, mem };
            LocalServer.sendMsgPackOk(out, new Object[] { item });
            return true;
        }
        if ("POST".equals(method) && "/api/serial-code/use".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { 0, new Object[0] });
            return true;
        }
        if ("POST".equals(method) && "/api/survey/open".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { false });
            return true;
        }

        // ---- Smart Device: TALK / Calls (tag 96) & Tweety SNS (tags 92, 93) ----
        if ("POST".equals(method) && lower.startsWith("/api/sns/talks/") && lower.endsWith("/finish")) {
            long talkId = LocalServer.parseFirstLongInPath(lower);
            if (talkId > 0) {
                Object[] row = store.markTalkFinished(talkId);
                LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { row }, new Object[0]);
            } else {
                LocalServer.sendMsgPackOk(out, new Object[] { true });
            }
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/sns/timelines/") && lower.endsWith("/reads")) {
            long tlId = LocalServer.parseFirstLongInPath(lower);
            if (tlId > 0) {
                Object[] row = store.markSnsTimelineRead(tlId);
                LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { row }, new Object[0]);
            } else {
                LocalServer.sendMsgPackOk(out, new Object[] { true });
            }
            return true;
        }
        if ("POST".equals(method) && ("/api/sns/timelines/reads".equals(lower)
            || "/api/sns/posts/reads".equals(lower)
            || (lower.startsWith("/api/sns/posts/") && lower.endsWith("/read"))
            || (lower.startsWith("/api/sns/companyposts/") && lower.endsWith("/getreward")))) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("POST".equals(method) && lower.startsWith("/api/sns/posts/branches/") && lower.contains("/branchselection/")) {
            long[] ids = parseTwoLongs(lower);
            if (ids[0] > 0 && ids[1] > 0) {
                Object[] row = store.setSnsBranchSelection(ids[0], ids[1]);
                LocalServer.sendMsgPackOk(out, new Object[] { true }, new Object[] { row }, new Object[0]);
            } else {
                LocalServer.sendMsgPackOk(out, new Object[] { true });
            }
            return true;
        }

        // ---- 1.0.82 Mini-Game: waterfallDodge ----
        if ("POST".equals(method) && lower.startsWith("/api/minigame/")
            && (lower.endsWith("/waterfalldodge/start") || lower.endsWith("/waterfalldodge/end"))) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }
        if ("GET".equals(method) && lower.startsWith("/api/minigame/") && lower.endsWith("/waterfalldodge/ranking/incircle")) {
            LocalServer.sendMsgPackOk(out, new Object[] { new Object[0] });
            return true;
        }

        return false;
    }

    static Object[] buildMyInformation(SaveStore store) {
        Object[] score = new Object[] { 500000L, null, null, null, 0L, null, null };
        return new Object[] { 1, 1.0f, score, null, new Object[] { null, null, null } };
    }

    private Object[] buildRawRanking() {
        return new Object[] { 1L, 1.0f, new Object[0], false, 0L, false };
    }

    private Object[] buildRanking(int cat, long id, String title, String sub, Integer attr) {
        return new Object[] {
            cat, id, title, sub, attr, false, null,
            buildMyInformation(store),
            new Object[0], new Object[0], new Object[0], new Object[0]
        };
    }

    private List<Object[]> buildAllRankings() {
        List<Object[]> r = new ArrayList<>(14);
        r.add(buildRanking(1, 11L, "Total Combat Power", "", null));
        r.add(buildRanking(2, 21L, "Main Story Progress", "", null));
        r.add(buildRanking(3, 31L, "Character Collection", "", null));
        for (int a = 1; a <= 6; a++) r.add(buildRanking(4, 40L + a, "Attribute " + a, "", a));
        int[] attrs = { 99, 1, 2, 3, 4 };
        for (int i = 0; i < attrs.length; i++) r.add(buildRanking(5, 51L + i, "Type " + attrs[i], "", attrs[i]));
        return r;
    }

    private Object[] buildUserProfile(String userCode) {
        long firstChar = store.getFirstCharMasterIdOrDefault();
        long trophy = store.trophyIds.isEmpty() ? 10011L : store.trophyIds.get(0);
        long mem = store.memoryIds.isEmpty() ? 10001L : store.memoryIds.get(0);
        List<Object[]> showOff = new ArrayList<>();
        synchronized (store) {
            int n = Math.min(5, store.characters.size());
            for (int i = 0; i < n; i++) {
                SaveStore.CharEntry c = store.characters.get(i);
                showOff.add(new Object[] { i + 1, c.masterId, c.rarity, store.getCharacterLevel(c.id) });
            }
        }
        return new Object[] {
            userCode, "World 01-02", SaveStore.USER_NAME, "Local Brigade", null,
            13505L, firstChar, null, SaveStore.USER_COMMENT, store.playerRank,
            0, SaveStore.VIP_RANK, mem, trophy, MsgPack.DateTimeOffsetUtc.now(),
            showOff, 500000L, "", false, 10001L,
            new Object[] { "", "", "", "", "", new Object[0] }
        };
    }

    private Object[] buildGrandPrixPartyChars() {
        List<Object[]> list = new ArrayList<>();
        synchronized (store) {
            int n = Math.min(5, store.characters.size());
            for (int i = 0; i < n; i++) {
                SaveStore.CharEntry c = store.characters.get(i);
                list.add(new Object[] { 0, null, c.masterId, store.getCharacterLevel(c.id), c.rarity });
            }
            if (list.isEmpty()) {
                list.add(new Object[] { 0, null, 100201L, 100, 3 });
            }
        }
        return list.toArray();
    }

    private Object[] buildBeforeBattleParty(int preferredType) {
        long partyId = 100001L;
        List<Object[]> chars = new ArrayList<>();
        List<Object[]> mems = new ArrayList<>();
        synchronized (store) {
            List<SaveStore.CharEntry> partyChars = store.getPartyCharacters(partyId);
            for (int i = 0; i < partyChars.size(); i++) {
                chars.add(new Object[] { partyId, 1L, partyChars.get(i).id, null, i + 1 });
            }
            int mn = Math.min(2, store.memoryIds.size());
            for (int i = 0; i < mn; i++) {
                mems.add(new Object[] { partyId, 1L, store.memoryIds.get(i), i + 1 });
            }
        }
        return new Object[] { chars, mems };
    }

    private List<Object[]> handleSaveParties(byte[] reqBody) {
        List<Object[]> present = new ArrayList<>();
        try {
            Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
            if (dec instanceof List<?> && !((List<?>) dec).isEmpty() && ((List<?>) dec).get(0) instanceof List<?>) {
                List<?> editParties = (List<?>) ((List<?>) dec).get(0);
                for (Object epObj : editParties) {
                    if (!(epObj instanceof List<?>)) continue;
                    List<?> ep = (List<?>) epObj;
                    if (ep.size() < 2 || !(ep.get(1) instanceof List<?>)) continue;
                    long partyId = asLongObj(ep, 0, 100001L);
                    collectSlotUpdates(partyId, (List<?>) ep.get(1), true, true, present);
                }
                store.persistPartyChanges();
            }
        } catch (Exception ignored) {
        }
        return present;
    }

    private List<Object[]> handlePartySlots(long partyId, byte[] reqBody, boolean includeChars, boolean includeMems) {
        List<Object[]> present = new ArrayList<>();
        try {
            Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
            if (dec instanceof List<?>) {
                List<?> slots = unwrapPartySlots((List<?>) dec);
                collectSlotUpdates(partyId, slots, includeChars, includeMems, present);
                if (includeChars && !slots.isEmpty()) store.persistPartyChanges();
                ServerLog.info("PARTY", "save partyId=" + partyId + " slots=" + slots.size() + " updated=" + present.size());
            }
        } catch (Exception ignored) {
        }
        return present;
    }

    private static List<?> unwrapPartySlots(List<?> body) {
        if (body.isEmpty()) return Collections.emptyList();
        Object firstObj = body.get(0);
        if (!(firstObj instanceof List<?>)) return body;
        List<?> first = (List<?>) firstObj;
        if (first.isEmpty()) return Collections.emptyList();
        return (first.get(0) instanceof List<?>) ? first : body;
    }

    private void collectSlotUpdates(long partyId, List<?> slots, boolean incChars, boolean incMems, List<Object[]> present) {
        long pcBase = (partyId >= 100001L && partyId < 100027L)
            ? 200001L + (partyId - 100001L) * 6L
            : 300001L + (partyId % 1000L) * 10L;
        long pmBase = (partyId >= 100001L && partyId < 100027L)
            ? 300001L + (partyId - 100001L) * 6L
            : 400001L + (partyId % 1000L) * 10L;
        for (Object sObj : slots) {
            if (!(sObj instanceof List<?>)) continue;
            List<?> s = (List<?>) sObj;
            if (s.size() < 3) continue;
            Object charId = s.get(0);
            Object memId = s.get(1);
            int pos = asInt(s, 2, 1);
            if (pos <= 0) continue;
            Object trialId = s.size() > 3 ? s.get(3) : null;
            if (incChars) {
                long cId = charId instanceof Number ? ((Number) charId).longValue() : 0L;
                store.setPartyCharacterSlot(partyId, pos, cId);
                present.add(new Object[] { 69, new Object[] { pcBase + (pos - 1), partyId, pos, null, charId, trialId } });
            }
            if (incMems) {
                present.add(new Object[] { 70, new Object[] { pmBase + (pos - 1), partyId, pos, memId } });
            }
        }
    }

    static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return map;
        String q = query.startsWith("?") ? query.substring(1) : query;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            try {
                if (eq > 0) {
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8").toLowerCase(Locale.ROOT);
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    map.put(k, v);
                }
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private static long[] parseTwoLongs(String path) {
        long a = 0L, b = 0L;
        int found = 0;
        for (String seg : path.split("/")) {
            if (seg.endsWith(".bin")) seg = seg.substring(0, seg.length() - 4);
            if (!seg.isEmpty() && seg.chars().allMatch(Character::isDigit)) {
                try {
                    long val = Long.parseLong(seg);
                    if (found == 0) { a = val; found = 1; }
                    else { b = val; break; }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return new long[] { a, b };
    }

    private static long parseLong(String s, long def) {
        if (s == null || s.isEmpty()) return def;
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return def; }
    }

    private static long asLongObj(List<?> list, int idx, long def) {
        if (idx >= list.size()) return def;
        Object o = list.get(idx);
        return o instanceof Number ? ((Number) o).longValue() : def;
    }

    private static int asInt(List<?> list, int idx, int def) {
        if (idx >= list.size()) return def;
        Object o = list.get(idx);
        return o instanceof Number ? ((Number) o).intValue() : def;
    }
}
