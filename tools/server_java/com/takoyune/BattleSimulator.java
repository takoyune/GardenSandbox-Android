package com.takoyune;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Pure, deterministic turn-based combat engine emitting MLGG IBattleEngineEvent arrays
 * matching the live 1.0.81 wire format. Ported from GardenSandbox (PC) BattleSimulator.cs.
 */
public final class BattleSimulator {

    public static final int OUTCOME_VICTORY = 1;
    public static final int OUTCOME_DEFEAT = 2;
    private static final long BASIC_SKILL_ID = 1001L;

    public static final class BattleSimulationResult {
        public final Object[] events;
        public final boolean isWin;
        public final int turnsPlayed;
        public final long remainingAllyHp;
        public final long remainingEnemyHp;

        BattleSimulationResult(Object[] events, boolean isWin, int turnsPlayed, long remainingAllyHp, long remainingEnemyHp) {
            this.events = events;
            this.isWin = isWin;
            this.turnsPlayed = turnsPlayed;
            this.remainingAllyHp = remainingAllyHp;
            this.remainingEnemyHp = remainingEnemyHp;
        }
    }

    private static final class SimUnit {
        final long pawnId;
        final MasterBattleCatalog.BattleUnitSpec spec;
        long hp;

        SimUnit(long pawnId, MasterBattleCatalog.BattleUnitSpec spec) {
            this.pawnId = pawnId;
            this.spec = spec;
            this.hp = Math.max(1L, spec.maxHp);
        }

        boolean alive() { return hp > 0L; }
    }

    private BattleSimulator() {}

    public static BattleSimulationResult simulate(
        List<MasterBattleCatalog.BattleUnitSpec> allies,
        List<MasterBattleCatalog.BattleUnitSpec> enemies,
        int seed,
        int maxTurns,
        String bgmAssetId,
        String fieldConfigJson) {
        Random rng = new Random(seed);
        List<SimUnit> units = new ArrayList<>(allies.size() + enemies.size());
        List<Object> pawns = new ArrayList<>(allies.size() + enemies.size());
        List<Object> pawnSpawns = new ArrayList<>(allies.size() + enemies.size());

        long nextPawnId = 1L;
        for (MasterBattleCatalog.BattleUnitSpec spec : allies) {
            SimUnit u = new SimUnit(nextPawnId++, spec);
            units.add(u);
            pawns.add(buildPawnMasterView(u));
            pawnSpawns.add(buildPawnSpawnMasterView(u.pawnId, u.spec.team, 1));
        }
        for (MasterBattleCatalog.BattleUnitSpec spec : enemies) {
            SimUnit u = new SimUnit(nextPawnId++, spec);
            units.add(u);
            pawns.add(buildPawnMasterView(u));
            pawnSpawns.add(buildPawnSpawnMasterView(u.pawnId, u.spec.team, 1));
        }

        Object[] masterDataView = new Object[] {
            pawns.toArray(),
            new Object[] { new Object[] { new Object[] { BASIC_SKILL_ID }, "Attack", 1, 1, null } },
            new String[0],
            new Object[] {
                new Object[] { new Object[] { BASIC_SKILL_ID }, null, "Attack", null, false, null, null, null, null }
            },
            fieldConfigJson != null ? fieldConfigJson : "{\"FieldAssetId\":\"Simulation_General\",\"FieldVisualEffectsAssetIds\":[\"BattleDust\"]}",
            new Object[0],
            (bgmAssetId != null && !bgmAssetId.isEmpty()) ? bgmAssetId : "15",
            1,
            pawnSpawns.toArray()
        };

        List<Object> events = new ArrayList<>();
        events.add(new Object[] { 0, new Object[] { 1, masterDataView } }); // MasterDataUpdatedEvent

        for (SimUnit u : units) {
            events.add(new Object[] { 1, new Object[] { 2, buildPawnView(u), null, "" } }); // PawnSpawnedEvent
        }

        // Tag 15 emitted by live 1.0.81 server between PawnSpawned and WaveStarted
        events.add(new Object[] { 15, new Object[] { 3 } });

        boolean hasBoss = false;
        for (MasterBattleCatalog.BattleUnitSpec e : enemies) {
            if (e.rarity >= 4) { hasBoss = true; break; }
        }
        events.add(new Object[] { 6, new Object[] { 4, 1, 1, hasBoss, 1 } }); // WaveStartedEvent team 1
        events.add(new Object[] { 6, new Object[] { 4, 1, 1, hasBoss, 2 } }); // WaveStartedEvent team 2

        int tick = 10;
        int turnsPlayed = 0;

        for (int turn = 1; turn <= maxTurns; turn++) {
            if (!hasAlive(units, 1) || !hasAlive(units, 2)) break;
            turnsPlayed = turn;
            events.add(new Object[] { 7, new Object[] { tick, turn, maxTurns } }); // TurnStartedEvent
            tick += 5;

            List<SimUnit> order = new ArrayList<>();
            for (SimUnit u : units) {
                if (u.alive()) order.add(u);
            }
            Collections.sort(order, new Comparator<SimUnit>() {
                @Override
                public int compare(SimUnit a, SimUnit b) {
                    int spdCmp = Long.compare(b.spec.spd, a.spec.spd);
                    return spdCmp != 0 ? spdCmp : Long.compare(a.pawnId, b.pawnId);
                }
            });

            List<Long> acted = new ArrayList<>(order.size());

            for (int i = 0; i < order.size(); i++) {
                SimUnit actor = order.get(i);
                if (!actor.alive()) continue;

                int enemyTeam = actor.spec.team == 1 ? 2 : 1;
                List<SimUnit> targets = new ArrayList<>();
                for (SimUnit u : units) {
                    if (u.alive() && u.spec.team == enemyTeam) targets.add(u);
                }
                if (targets.isEmpty()) break;

                SimUnit target = targets.get(rng.nextInt(targets.size()));
                Object[] currentPawnIdObj = new Object[] { actor.pawnId };
                List<Object> toActList = new ArrayList<>();
                for (int j = i; j < order.size(); j++) {
                    if (order.get(j).alive()) toActList.add(new Object[] { order.get(j).pawnId });
                }
                List<Object> actedList = new ArrayList<>(acted.size());
                for (Long id : acted) actedList.add(new Object[] { id });

                events.add(new Object[] { 4, new Object[] { tick, currentPawnIdObj, toActList.toArray(), actedList.toArray() } });
                Object[] actorView = buildPawnView(actor);
                Object[] skillIdObj = new Object[] { BASIC_SKILL_ID };

                events.add(new Object[] { 13, new Object[] { tick + 1, actorView, skillIdObj } });
                events.add(new Object[] { 5, new Object[] { tick + 3, actorView, skillIdObj, new Object[] { target.pawnId } } });

                float clampedCrit = Math.max(0f, Math.min(1f, actor.spec.critRate));
                boolean isCrit = rng.nextDouble() < clampedCrit;
                long dmg = computeDamage(actor.spec.atk, target.spec.def, isCrit, rng);
                target.hp = Math.max(0L, target.hp - dmg);
                int flags = isCrit ? 1 : 0;

                Object[] targetAfterView = buildPawnView(target);
                events.add(new Object[] {
                    2,
                    new Object[] { tick + 8, targetAfterView, dmg, flags, null, actorView, 1, 0L, null }
                });

                if (!target.alive()) {
                    events.add(new Object[] { 3, new Object[] { tick + 9, targetAfterView } });
                }

                acted.add(actor.pawnId);
                tick += 15;
            }
        }

        long allyHp = 0L;
        long enemyHp = 0L;
        for (SimUnit u : units) {
            if (u.spec.team == 1) allyHp += u.hp;
            else if (u.spec.team == 2) enemyHp += u.hp;
        }
        boolean isWin = enemyHp == 0L || (allyHp > 0L && allyHp >= enemyHp);
        int outcome = isWin ? OUTCOME_VICTORY : OUTCOME_DEFEAT;

        events.add(new Object[] { 8, new Object[] { tick + 10, outcome } });
        return new BattleSimulationResult(events.toArray(), isWin, turnsPlayed, allyHp, enemyHp);
    }

    private static boolean hasAlive(List<SimUnit> units, int team) {
        for (SimUnit u : units) {
            if (u.alive() && u.spec.team == team) return true;
        }
        return false;
    }

    private static long computeDamage(long atk, long def, boolean isCrit, Random rng) {
        double baseDmg = Math.max(1.0, atk - def * 0.45);
        double variance = 0.90 + rng.nextDouble() * 0.20;
        double critMult = isCrit ? 1.50 : 1.00;
        return Math.max(1L, Math.round(baseDmg * variance * critMult));
    }

    // PawnMasterView (arrayLen = 19)
    private static Object[] buildPawnMasterView(SimUnit u) {
        return new Object[] {
            new Object[] { u.pawnId },
            new Object[] { u.spec.team, u.spec.masterId },
            u.spec.name,
            u.spec.assetId,
            u.spec.attribute,
            u.spec.modelAssetId,
            u.spec.team == 1 ? u.spec.assetId : null,
            new Object[] { u.spec.team, u.spec.dataId },
            u.spec.level,
            0,
            u.spec.configurationJson,
            u.spec.type,
            u.spec.rarity,
            u.spec.combatPower,
            new Object[] { u.spec.maxHp, u.spec.atk, u.spec.def, u.spec.spd, u.spec.critRate },
            u.spec.roleType,
            u.spec.baseName,
            null,
            null
        };
    }

    // PawnSpawnMasterView (live 1.0.81 wire len = 4)
    private static Object[] buildPawnSpawnMasterView(long pawnId, int team, int waveNumber) {
        return new Object[] { new Object[] { pawnId }, team, null, waveNumber };
    }

    // PawnView (live 1.0.81 wire len = 11, 2x3 formation grid)
    private static Object[] buildPawnView(SimUnit u) {
        int pos = Math.max(1, u.spec.position);
        int row = pos <= 3 ? 1 : 2;
        int col = pos <= 3 ? pos : pos - 3;
        return new Object[] {
            new Object[] { u.pawnId },
            u.spec.team,
            new Object[] { u.hp, u.spec.maxHp, 1, 1, 1, 1, 0.0f, 0, u.spec.atk, u.spec.def, u.spec.spd, u.spec.critRate, 0, 0, 0 },
            new Object[] { u.spec.team, row, col },
            0,
            0,
            null,
            null,
            null,
            null,
            null
        };
    }
}
