package com.takoyune;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Battle, Maze (Phases 1/2/3/4), and MG Battle (Arena) HTTP handlers
 * ported from GardenSandbox (PC) BattleMazeAndArenaEndpoints.cs.
 */
final class GameplayHandlers {

    private static final class MazeSession {
        long mazeId;
        long levelMasterId;
        int phase = 1;
        int currentStep = 0;
        int totalSteps = 5;
        int oreAmount = 150;
        boolean active = false;
        boolean justFinished = false;
        final List<SaveStore.RelicEntry> pendingRelics = new ArrayList<>();
        final List<SaveStore.RelicEntry> ownedRelics = new ArrayList<>();
    }

    private final SaveStore store;
    private final Map<Long, MazeSession> mazeSessions = new HashMap<>();

    GameplayHandlers(SaveStore store) {
        this.store = store;
    }

    boolean tryHandle(String method, String lower, String query, byte[] reqBody, OutputStream out) throws IOException {
        // ---- Battle start variants ----
        if ("POST".equals(method) && "/api/battle/start".equals(lower)) {
            long partyId = 0L;
            long questId = 0L;
            try {
                Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                if (dec instanceof List<?>) {
                    List<?> arr = (List<?>) dec;
                    if (arr.size() > 0 && arr.get(0) instanceof Number) partyId = ((Number) arr.get(0)).longValue();
                    if (arr.size() > 1 && arr.get(1) instanceof Number) questId = ((Number) arr.get(1)).longValue();
                }
            } catch (Exception ignored) {
            }
            BattleOutcome outcome = executeOfflineBattle(false, partyId, questId);
            LocalServer.sendMsgPackOk(out, outcome.result, outcome.present, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && (
            "/api/battle/start-composite-tactic".equals(lower)
            || "/api/battle/start-total-war".equals(lower)
            || "/api/battle/start-debug".equals(lower)
            || "/api/battle/start-debug-json".equals(lower))) {
            LocalServer.sendMsgPackOk(out, executeOfflineBattle(false, 0L, 0L).result);
            return true;
        }

        if ("POST".equals(method) && lower.startsWith("/api/locations/") && lower.endsWith("/viewchangestage")) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }

        // ---- Maze ----
        if ("POST".equals(method) && "/api/maze/combatpowers".equals(lower)) {
            List<Object[]> list = new ArrayList<>();
            synchronized (store) {
                for (SaveStore.CharEntry ch : store.characters) {
                    list.add(new Object[] { ch.id, 50000 });
                }
            }
            LocalServer.sendMsgPackOk(out, list);
            return true;
        }

        if ("GET".equals(method) && lower.startsWith("/api/maze/") && lower.endsWith("/clears")) {
            LocalServer.sendMsgPackOk(out, new Object[] { new Object[] { 1, true, 100.0f } });
            return true;
        }

        if ("POST".equals(method) && lower.startsWith("/api/maze/")) {
            long mazeId = LocalServer.parseFirstLongInPath(lower);
            if (mazeId > 0) {
                if (lower.equals("/api/maze/" + mazeId)) {
                    MazeSession ms = getOrCreateMaze(mazeId);
                    LocalServer.sendMsgPackOk(out, buildMazeState(ms));
                    return true;
                }
                if (lower.equals("/api/maze/" + mazeId + "/start")) {
                    int levelNum = 1;
                    try {
                        Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
                        if (dec instanceof List<?>) {
                            List<?> arr = (List<?>) dec;
                            if (arr.size() >= 2 && arr.get(1) instanceof Number) {
                                levelNum = Math.max(1, ((Number) arr.get(1)).intValue());
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    MazeSession ms = getOrCreateMaze(mazeId);
                    ms.levelMasterId = mazeId * 10000L + levelNum;
                    ms.currentStep = 1;
                    ms.totalSteps = 5;
                    ms.oreAmount = 150;
                    ms.phase = 2;
                    ms.active = true;
                    ms.justFinished = false;
                    ms.pendingRelics.clear();
                    ms.ownedRelics.clear();
                    LocalServer.sendMsgPackOk(out, buildMazeState(ms));
                    return true;
                }
                if (lower.equals("/api/maze/" + mazeId + "/command")) {
                    handleMazeCommand(mazeId, reqBody);
                    LocalServer.sendMsgPackOk(out, buildMazeState(getOrCreateMaze(mazeId)));
                    return true;
                }
                if (lower.equals("/api/maze/" + mazeId + "/query")) {
                    Object[] q = new Object[] { new Object[] { 0, new Object[] { 1, 1, 3, 25.0f } } };
                    LocalServer.sendMsgPackOk(out, q);
                    return true;
                }
                if (lower.equals("/api/maze/" + mazeId + "/editafflictions")) {
                    LocalServer.sendMsgPackOk(out, new Object[] { true });
                    return true;
                }
            }
        }

        // ---- MG Battle (Arena) ----
        if ("GET".equals(method) && "/api/mg-battle-ranking".equals(lower)) {
            LocalServer.sendMsgPackOk(out, TabAndEconomyHandlers.buildMyInformation(store));
            return true;
        }
        if ("POST".equals(method) && ("/api/mg-battle/decide-opponents".equals(lower)
            || "/api/mg-battle/change-opponent".equals(lower))) {
            LocalServer.sendMsgPackOk(out, buildMgBattleOpponents());
            return true;
        }
        if ("POST".equals(method) && "/api/mg-battle/start".equals(lower)) {
            LocalServer.sendMsgPackOk(out, executeOfflineBattle(true, 0L, 0L).result);
            return true;
        }
        if ("POST".equals(method) && ("/api/mg-battle/receive-rank-up-rewards".equals(lower)
            || "/api/mg-battle/receive-season-rewards".equals(lower))) {
            LocalServer.sendMsgPackOk(out, new Object[0]);
            return true;
        }
        if ("POST".equals(method) && "/api/mg-battle/change-event-entry".equals(lower)) {
            LocalServer.sendMsgPackOk(out, new Object[] { true });
            return true;
        }

        return false;
    }

    private synchronized MazeSession getOrCreateMaze(long mazeId) {
        MazeSession ms = mazeSessions.get(mazeId);
        if (ms == null) {
            ms = new MazeSession();
            ms.mazeId = mazeId;
            ms.levelMasterId = mazeId * 10000L + 1L;
            mazeSessions.put(mazeId, ms);
        }
        return ms;
    }

    private synchronized void handleMazeCommand(long mazeId, byte[] reqBody) {
        MazeSession ms = getOrCreateMaze(mazeId);
        int cmdTag = 1;
        int optId = 1;
        try {
            Object dec = MsgPack.decode(MsgPack.gunzipIfNeeded(reqBody));
            if (dec instanceof List<?> && !((List<?>) dec).isEmpty()) {
                Object first = ((List<?>) dec).get(0);
                if (first instanceof List<?> && !((List<?>) first).isEmpty()) {
                    List<?> cmd = (List<?>) first;
                    if (cmd.get(0) instanceof Number) cmdTag = ((Number) cmd.get(0)).intValue();
                    if (cmdTag == 0 && cmd.size() >= 2 && cmd.get(1) instanceof List<?>) {
                        List<?> payload = (List<?>) cmd.get(1);
                        if (!payload.isEmpty() && payload.get(0) instanceof Number) {
                            optId = ((Number) payload.get(0)).intValue();
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (cmdTag == 4 || cmdTag == 6) {
            ms.active = false;
            ms.phase = 1;
            ms.justFinished = (cmdTag == 4);
            ms.pendingRelics.clear();
            return;
        }
        if (cmdTag == 0) {
            if (ms.phase == 2 && optId == 1) {
                ms.phase = 3;
                return;
            }
            if (ms.phase == 4 && !ms.pendingRelics.isEmpty()) {
                int idx = Math.max(0, Math.min(ms.pendingRelics.size() - 1, optId - 1));
                ms.ownedRelics.add(ms.pendingRelics.get(idx));
                ms.pendingRelics.clear();
                advanceMazeStep(ms);
                return;
            }
            advanceMazeStep(ms);
            return;
        }
        if (cmdTag == 1) {
            if (ms.phase == 3) {
                ms.pendingRelics.clear();
                ms.pendingRelics.addAll(store.pickMazeRelics(3));
                ms.phase = 4;
                return;
            }
            advanceMazeStep(ms);
            return;
        }
        ms.pendingRelics.clear();
        advanceMazeStep(ms);
    }

    private void advanceMazeStep(MazeSession ms) {
        ms.currentStep++;
        if (ms.currentStep > ms.totalSteps) {
            ms.active = false;
            ms.phase = 1;
            ms.justFinished = true;
            ms.currentStep = ms.totalSteps;
        } else {
            ms.phase = 2;
        }
    }

    private static final class BattleOutcome {
        final Object[] result;
        final Object[] present;

        BattleOutcome(Object[] result, Object[] present) {
            this.result = result;
            this.present = present;
        }
    }

    private static final String[] STORY_FIELD_ROTATION = new String[] {
        "Maze", "TrainingGround", "CityDowntown", "Harbor", "Mountain",
        "CityDowntown_Cloudysky", "LOC_UnderGround", "MassDriver_Inside",
        "MassDriver_Top", "Harbor_Night", "Mountain_Night", "Iwafune",
        "Serenosia_General", "Mountain_Snow"
    };

    private BattleOutcome executeOfflineBattle(boolean includeMgResult, long partyId, long questId) {
        List<MasterBattleCatalog.BattleUnitSpec> allies = buildAllySpecs(partyId);
        MasterBattleCatalog.BattleStageSpec stage = questId > 0 ? store.getBattleStage(questId) : null;
        List<MasterBattleCatalog.BattleUnitSpec> enemies = stage != null ? stage.enemies : defaultFallbackEnemies();
        int seed = questId > 0 ? (int) (questId ^ (partyId << 16)) : 1337;
        String bgm = stage != null ? stage.bgmAssetId : "15";
        String fieldConfigJson = resolveBattlefieldConfigJson(stage, includeMgResult);

        BattleSimulator.BattleSimulationResult sim = BattleSimulator.simulate(
            allies, enemies, seed, 30, bgm, fieldConfigJson
        );
        ServerLog.info("BATTLE", "partyId=" + partyId + " questId=" + questId
            + " loc=" + (stage != null ? stage.locationMasterId : 0L)
            + " seq=" + (stage != null ? stage.sequence : 0)
            + " allies=" + allies.size() + " enemies=" + enemies.size()
            + " turns=" + sim.turnsPlayed + " win=" + sim.isWin);

        Object[] rewards = new Object[0];
        Object[] present = new Object[0];
        if (sim.isWin) {
            Object[] locEntry = null;
            synchronized (store) {
                store.addMoney(2500L);
                if (stage != null && stage.locationMasterId > 0 && stage.sequence > 0) {
                    locEntry = store.advanceLocationSequence(stage.locationMasterId, stage.sequence);
                }
            }
            if (locEntry != null) {
                present = new Object[] { locEntry };
            }
            rewards = new Object[] {
                LocalServer.receivedThing(5, 0L, 2500),
                LocalServer.receivedThing(7, 0L, 100)
            };
        }

        Object[] battleResult = new Object[] { sim.isWin, rewards };
        Object mgResult = includeMgResult ? new Object[] { 1000, 1000, 500, 1500, 4000 } : null;
        Object[] result = new Object[] { sim.events, battleResult, null, true, null, mgResult, null };
        return new BattleOutcome(result, present);
    }

    private List<MasterBattleCatalog.BattleUnitSpec> buildAllySpecs(long partyId) {
        List<SaveStore.CharEntry> partyChars;
        synchronized (store) {
            partyChars = store.getPartyCharacters(partyId);
        }
        List<MasterBattleCatalog.BattleUnitSpec> specs = new ArrayList<>(partyChars.size());
        for (int i = 0; i < partyChars.size(); i++) {
            SaveStore.CharEntry c = partyChars.get(i);
            MasterBattleCatalog.CharStatRow row = store.getCharacterBattleStats(c.masterId);
            int level = Math.max(1, store.getCharacterLevel(c.id));
            double ratio = Math.max(0.0, Math.min(1.0, (level - 1) / 199.0));
            long hp = row == null ? Math.max(5000L, level * 60L) : Math.round(row.minHp + (row.maxHp - row.minHp) * ratio);
            long atk = row == null ? Math.max(1000L, level * 30L) : Math.round(row.minAtk + (row.maxAtk - row.minAtk) * ratio);
            long def = row == null ? Math.max(500L, level * 15L) : Math.round(row.minDef + (row.maxDef - row.minDef) * ratio);
            long spd = row == null ? 500L : Math.round(row.minSpd + (row.maxSpd - row.minSpd) * ratio);
            String assetId = row != null ? row.assetId : String.valueOf(c.masterId);
            String cardTitle = row != null ? row.cardTitle : String.valueOf(c.masterId);
            String baseName = store.getCharacterBaseName(c.baseId, cardTitle);
            int attr = row != null ? row.attribute : 1;
            float crit = row != null ? row.critRate : 0.15f;
            specs.add(new MasterBattleCatalog.BattleUnitSpec(
                c.masterId, c.id, cardTitle, baseName, assetId, assetId,
                1, i + 1, level, c.rarity, attr, 1, Math.max(1000, store.getCharacterCombatPower(c.id)),
                Math.max(100L, hp), Math.max(10L, atk), Math.max(0L, def), Math.max(1L, spd),
                crit, null, 1
            ));
        }
        return specs;
    }

    private static String resolveBattlefieldConfigJson(MasterBattleCatalog.BattleStageSpec stage, boolean includeMgResult) {
        if (includeMgResult) {
            return "{\"FieldAssetId\":\"Coliseum\",\"FieldVisualEffectsAssetIds\":[\"BattleDust\"]}";
        }
        if (stage == null) {
            return "{\"FieldAssetId\":\"Simulation_General\",\"FieldVisualEffectsAssetIds\":[\"BattleDust\"]}";
        }
        String field;
        long loc = stage.locationMasterId;
        if (loc == 11001L) field = "Simulation_General";
        else if (loc == 11002L) field = "Simulation_Aggressive";
        else if (loc == 11003L) field = "Simulation_Cute";
        else if (loc == 11004L) field = "Simulation_Smart";
        else if (loc == 11005L) field = "Simulation";
        else if (loc == 10001L || loc == 10002L) {
            field = stage.chapterMasterId == 100001L
                ? "Maze"
                : STORY_FIELD_ROTATION[(int) (Math.abs(stage.chapterMasterId) % STORY_FIELD_ROTATION.length)];
        } else {
            field = "Simulation_General";
        }
        String vfx = field.startsWith("Maze") ? "[\"BattleSmoke\",\"BattleDust\"]" : "[\"BattleDust\"]";
        return "{\"FieldAssetId\":\"" + field + "\",\"FieldVisualEffectsAssetIds\":" + vfx + "}";
    }

    private static List<MasterBattleCatalog.BattleUnitSpec> defaultFallbackEnemies() {
        List<MasterBattleCatalog.BattleUnitSpec> list = new ArrayList<>(1);
        list.add(new MasterBattleCatalog.BattleUnitSpec(
            112130152L, 112130152L, "Zakkera", "Zakkera", "e112103", "e112103",
            2, 1, 1, 1, 3, 2, 2548, 400L, 300L, 250L, 228L, 0.12f,
            "{\"MecanimScale\":1.28}", 2
        ));
        return list;
    }

    private Object[] buildMazeState(MazeSession ms) {
        Object[] phaseData;
        if (ms.phase == 2) {
            int rt = (ms.currentStep >= ms.totalSteps) ? 3 : 1;
            String asset = (rt == 3) ? "boss" : "battle";
            String label = (rt == 3) ? "Boss Battle" : "Battle";
            Object[] opt1 = new Object[] { 1, rt, asset, label, new Object[0], null, new Object[0], new Object[0] };
            Object[] opt2 = new Object[] { 2, 7, "rest", "Rest", new Object[0], null, new Object[0], new Object[0] };
            Object[] stepEntry = new Object[] { rt, asset, label, true };
            Object[] steps = new Object[] { new Object[] { new Object[] { stepEntry } } };
            phaseData = new Object[] { 2, new Object[] { new Object[] { opt1, opt2 }, steps } };
        } else if (ms.phase == 3) {
            phaseData = new Object[] { 3, new Object[] { buildOfflineBattleEvents(), true, null, null } };
        } else if (ms.phase == 4) {
            List<Object[]> choices = new ArrayList<>();
            for (int i = 0; i < ms.pendingRelics.size(); i++) {
                SaveStore.RelicEntry r = ms.pendingRelics.get(i);
                choices.add(new Object[] { i + 1, r.name, r.assetId, r.description, r.rarity, 1 });
            }
            phaseData = new Object[] { 4, new Object[] { choices } };
        } else {
            phaseData = new Object[] { 1, new Object[] { false, new Object[0], new Object[0], new Object[0], ms.justFinished } };
        }

        String bgAsset = ms.mazeId == 1L ? "60020" : store.getMazeBgAsset(ms.mazeId);
        Object[] zeroMod = new Object[] { 0L, 0L, 0L, 0L, 0.0f };

        List<Object[]> mazeChars = new ArrayList<>();
        synchronized (store) {
            int n = Math.min(5, store.characters.size());
            for (int i = 0; i < n; i++) {
                SaveStore.CharEntry c = store.characters.get(i);
                mazeChars.add(new Object[] {
                    c.id, c.id, c.masterId, i + 1, 100, 100, 100,
                    false, false, c.rarity, new int[0], 10, new Object[0]
                });
            }
        }

        List<Object[]> owned = new ArrayList<>();
        for (int i = 0; i < ms.ownedRelics.size(); i++) {
            SaveStore.RelicEntry r = ms.ownedRelics.get(i);
            owned.add(new Object[] { (long) (i + 1), r.id, r.name, r.description, r.assetId, r.rarity, 1, 0 });
        }

        return new Object[] {
            ms.levelMasterId,
            ms.phase,
            phaseData,
            ms.oreAmount,
            bgAsset,
            "10016",
            zeroMod,
            zeroMod,
            mazeChars,
            new Object[0],
            owned,
            new int[] { ms.currentStep, ms.totalSteps },
            new Object[0],
            new Object[0]
        };
    }

    private List<Object[]> buildOfflineBattleEvents() {
        List<Object[]> pawns = new ArrayList<>();
        List<Object[]> spawns = new ArrayList<>();
        List<Object[]> views = new ArrayList<>();
        synchronized (store) {
            int n = Math.max(1, Math.min(5, store.characters.size()));
            for (int i = 0; i < n; i++) {
                SaveStore.CharEntry c = i < store.characters.size()
                    ? store.characters.get(i) : new SaveStore.CharEntry(100201L, 100201L, 1002L, 5);
                int pid = i + 1;
                int lv = 100;
                int hp = Math.max(5000, lv * 60);
                int atk = Math.max(1000, lv * 30);
                int def = Math.max(500, lv * 15);
                int spd = 500;
                float crit = 0.15f;
                pawns.add(new Object[] {
                    new int[] { pid }, new Object[] { 1, c.masterId }, "", String.valueOf(c.masterId),
                    1, String.valueOf(c.masterId), null, new Object[] { 1, c.id },
                    lv, 0, null, c.rarity, 5, 50000,
                    new Object[] { hp, atk, def, spd, crit }, 1, "", null, null
                });
                spawns.add(new Object[] { new int[] { pid }, 1, null, 1 });
                views.add(makePawnView(pid, 1, hp, hp, atk, def, spd, crit, i + 1));
            }
        }
        // Enemy pawn 6
        int ePid = 6, eHp = 3000, eAtk = 470, eDef = 95, eSpd = 341;
        float eCrit = 0.12f;
        pawns.add(new Object[] {
            new int[] { ePid }, new Object[] { 2, 102104L }, "", "102104",
            4, "e102104", null, new Object[] { 2, 102104L },
            50, 0, "{\"MecanimScale\":2.06}", 3, 1, 3391,
            new Object[] { eHp, eAtk, eDef, eSpd, eCrit }, 1, "BETA", null, null
        });
        spawns.add(new Object[] { new int[] { ePid }, 1, null, 1 });
        Object[] enemyView = makePawnView(ePid, 2, eHp, eHp, eAtk, eDef, eSpd, eCrit, 1);
        Object[] enemyDeadView = makePawnView(ePid, 2, 0, eHp, eAtk, eDef, eSpd, eCrit, 1);
        views.add(enemyView);

        Object[] skillDef = new Object[] { new long[] { 1001L }, "Attack", 1, 1, null };
        Object[] masterView = new Object[] {
            pawns, new Object[] { skillDef }, new String[0], new Object[0],
            "{}", new Object[0], "10016", 1, spawns
        };

        List<Object[]> events = new ArrayList<>();
        events.add(new Object[] { 0, new Object[] { 0, masterView } });
        for (Object[] pv : views) {
            events.add(new Object[] { 1, new Object[] { 2, pv, null, "" } });
        }
        events.add(new Object[] { 6, new Object[] { 4, 1, 1, false, 1 } });
        events.add(new Object[] { 6, new Object[] { 4, 1, 1, false, 2 } });
        events.add(new Object[] { 7, new Object[] { 10, 1, 10 } });
        events.add(new Object[] { 5, new Object[] { 15, views.get(0), new long[] { 1001L }, new long[] { 6L } } });
        events.add(new Object[] { 2, new Object[] { 25, enemyDeadView, eHp, 0, null, views.get(0), 1, null, null } });
        events.add(new Object[] { 3, new Object[] { 25, enemyDeadView } });
        events.add(new Object[] { 8, new Object[] { 50, 1 } });
        return events;
    }

    private static Object[] makePawnView(int pawnId, int team, int hp, int maxHp, int atk, int def, int spd, float crit, int pos) {
        Object[] stats = new Object[] { hp, maxHp, 0, 0, 0, 0, 0.0f, 0, atk, def, spd, crit, 0, 0, 0 };
        return new Object[] {
            new int[] { pawnId }, team, stats, new int[] { team, 1, pos },
            0, 0, null, null, null, null, null
        };
    }

    private Object[] buildMgBattleOpponents() {
        List<Object[]> parties = new ArrayList<>(3);
        synchronized (store) {
            long lead = store.getFirstCharMasterIdOrDefault();
            long trophy = store.trophyIds.isEmpty() ? 10011L : store.trophyIds.get(0);
            int n = Math.min(5, store.characters.size());
            for (int i = 0; i < 3; i++) {
                Object[] opp = new Object[] {
                    900100L + i, 1L, lead, trophy, 0,
                    1200 + i * 150, "SimOpponent" + (i + 1), 1, 50
                };
                List<Object[]> oppChars = new ArrayList<>(n);
                for (int s = 0; s < n; s++) {
                    SaveStore.CharEntry c = store.characters.get(s);
                    oppChars.add(new Object[] { c.masterId, s + 1, 100, c.rarity, 50000 });
                }
                parties.add(new Object[] { opp, oppChars });
            }
        }
        return new Object[] { parties };
    }
}
