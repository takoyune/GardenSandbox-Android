package com.takoyune;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Indexes Mtag 53 (CharacterMaster), 71 (QuestMaster), 73 (LocationNodeMaster),
 * 77 (EnemyMaster), and 79 (EnemyPartyMaster) from master_data.bin so local battles
 * use real enemies, stats, and Main Quest Location.MaxSequence progression.
 * Ported from GardenSandbox (PC) MasterBattleCatalog.cs.
 */
public final class MasterBattleCatalog {

    public static final class BattleUnitSpec {
        public final long masterId;
        public final long dataId;
        public final String name;
        public final String baseName;
        public final String assetId;
        public final String modelAssetId;
        public final int team;
        public final int position;
        public final int level;
        public final int rarity;
        public final int attribute;
        public final int roleType;
        public final int combatPower;
        public final long maxHp;
        public final long atk;
        public final long def;
        public final long spd;
        public final float critRate;
        public final String configurationJson;
        public final int type;

        public BattleUnitSpec(
            long masterId, long dataId, String name, String baseName,
            String assetId, String modelAssetId, int team, int position,
            int level, int rarity, int attribute, int roleType, int combatPower,
            long maxHp, long atk, long def, long spd, float critRate,
            String configurationJson, int type) {
            this.masterId = masterId;
            this.dataId = dataId;
            this.name = name;
            this.baseName = baseName;
            this.assetId = assetId;
            this.modelAssetId = modelAssetId;
            this.team = team;
            this.position = position;
            this.level = level;
            this.rarity = rarity;
            this.attribute = attribute;
            this.roleType = roleType;
            this.combatPower = combatPower;
            this.maxHp = maxHp;
            this.atk = atk;
            this.def = def;
            this.spd = spd;
            this.critRate = critRate;
            this.configurationJson = configurationJson;
            this.type = type;
        }
    }

    public static final class BattleStageSpec {
        public final long questId;
        public final String name;
        public final long enemyPartyId;
        public final int recommendedPower;
        public final List<BattleUnitSpec> enemies;
        public final long locationMasterId;
        public final int sequence;
        public final String bgmAssetId;
        public final long chapterMasterId;

        public BattleStageSpec(
            long questId, String name, long enemyPartyId, int recommendedPower,
            List<BattleUnitSpec> enemies, long locationMasterId, int sequence,
            String bgmAssetId, long chapterMasterId) {
            this.questId = questId;
            this.name = name;
            this.enemyPartyId = enemyPartyId;
            this.recommendedPower = recommendedPower;
            this.enemies = enemies;
            this.locationMasterId = locationMasterId;
            this.sequence = sequence;
            this.bgmAssetId = bgmAssetId;
            this.chapterMasterId = chapterMasterId;
        }
    }

    public static final class CharStatRow {
        public final long characterMasterId;
        public final String cardTitle;
        public final int attribute;
        public final int rarity;
        public final String assetId;
        public final long minHp, maxHp;
        public final long minAtk, maxAtk;
        public final long minDef, maxDef;
        public final long minSpd, maxSpd;
        public final float critRate;

        CharStatRow(
            long characterMasterId, String cardTitle, int attribute, int rarity,
            String assetId, long minHp, long maxHp, long minAtk, long maxAtk,
            long minDef, long maxDef, long minSpd, long maxSpd, float critRate) {
            this.characterMasterId = characterMasterId;
            this.cardTitle = cardTitle;
            this.attribute = attribute;
            this.rarity = rarity;
            this.assetId = assetId;
            this.minHp = minHp;
            this.maxHp = maxHp;
            this.minAtk = minAtk;
            this.maxAtk = maxAtk;
            this.minDef = minDef;
            this.maxDef = maxDef;
            this.minSpd = minSpd;
            this.maxSpd = maxSpd;
            this.critRate = critRate;
        }
    }

    public static final class LocationNode {
        public final long locationMasterId;
        public final int sequence;
        public final String bgmAssetId;
        public final long chapterMasterId;

        LocationNode(long locationMasterId, int sequence, String bgmAssetId, long chapterMasterId) {
            this.locationMasterId = locationMasterId;
            this.sequence = sequence;
            this.bgmAssetId = bgmAssetId;
            this.chapterMasterId = chapterMasterId;
        }
    }

    private static final class EnemyRow {
        final long enemyMasterId;
        final String name;
        final int rarity;
        final int attribute;
        final long baseHp, hpGrowth;
        final long baseAtk, atkGrowth;
        final long baseDef, defGrowth;
        final long baseSpd, spdGrowth;
        final float critRate;
        final String assetId;
        final String modelAssetId;
        final int combatPower;
        final int roleType;
        final String configurationJson;

        EnemyRow(
            long enemyMasterId, String name, int rarity, int attribute,
            long baseHp, long hpGrowth, long baseAtk, long atkGrowth,
            long baseDef, long defGrowth, long baseSpd, long spdGrowth,
            float critRate, String assetId, String modelAssetId,
            int combatPower, int roleType, String configurationJson) {
            this.enemyMasterId = enemyMasterId;
            this.name = name;
            this.rarity = rarity;
            this.attribute = attribute;
            this.baseHp = baseHp;
            this.hpGrowth = hpGrowth;
            this.baseAtk = baseAtk;
            this.atkGrowth = atkGrowth;
            this.baseDef = baseDef;
            this.defGrowth = defGrowth;
            this.baseSpd = baseSpd;
            this.spdGrowth = spdGrowth;
            this.critRate = critRate;
            this.assetId = assetId;
            this.modelAssetId = modelAssetId;
            this.combatPower = combatPower;
            this.roleType = roleType;
            this.configurationJson = configurationJson;
        }
    }

    private static final class QuestRow {
        final long questId;
        final String name;
        final long enemyPartyId;

        QuestRow(long questId, String name, long enemyPartyId) {
            this.questId = questId;
            this.name = name;
            this.enemyPartyId = enemyPartyId;
        }
    }

    private static final class EnemyPartyRow {
        final int power;
        final List<long[]> slots; // [enemyId, level]

        EnemyPartyRow(int power, List<long[]> slots) {
            this.power = power;
            this.slots = slots;
        }
    }

    private final Map<Long, CharStatRow> chars = new HashMap<>();
    private final Map<Long, String> baseCharNames = new HashMap<>();
    private final Map<Long, QuestRow> quests = new HashMap<>();
    private final Map<Long, LocationNode> nodeByQuestId = new HashMap<>();
    private final Map<Long, LocationNode> nodeByEpisodeId = new HashMap<>();
    private final Map<Long, Integer> maxSeqByLocationId = new HashMap<>();
    private final Map<Long, EnemyRow> enemies = new HashMap<>();
    private final Map<Long, EnemyPartyRow> enemyParties = new HashMap<>();

    public int getQuestCount() { return quests.size(); }
    public int getEnemyCount() { return enemies.size(); }

    public static MasterBattleCatalog fromRows(List<Object> rows) {
        MasterBattleCatalog catalog = new MasterBattleCatalog();
        if (rows == null) return catalog;
        for (Object entry : rows) {
            if (!(entry instanceof List<?>)) continue;
            List<?> pair = (List<?>) entry;
            if (pair.size() < 2 || !(pair.get(0) instanceof Number) || !(pair.get(1) instanceof List<?>)) continue;
            int tag = ((Number) pair.get(0)).intValue();
            List<?> row = (List<?>) pair.get(1);
            if (row.isEmpty()) continue;

            switch (tag) {
                case 41:
                    catalog.indexBaseCharRow(row);
                    break;
                case 53:
                    catalog.indexCharRow(row);
                    break;
                case 71:
                    catalog.indexQuestRow(row);
                    break;
                case 73:
                    catalog.indexLocationNodeRow(row);
                    break;
                case 77:
                    catalog.indexEnemyRow(row);
                    break;
                case 79:
                    catalog.indexEnemyPartyRow(row);
                    break;
                default:
                    break;
            }
        }
        return catalog;
    }

    public CharStatRow getCharacterStats(long characterMasterId) {
        return chars.get(characterMasterId);
    }

    public String getBaseCharName(long baseId, String fallback) {
        String name = baseCharNames.get(baseId);
        return (name != null && !name.isEmpty()) ? name : fallback;
    }

    public int getMaxSequence(long locationId) {
        Integer seq = maxSeqByLocationId.get(locationId);
        return seq != null ? seq : 0;
    }

    public Map<Long, Integer> getMaxSequences() {
        return maxSeqByLocationId;
    }

    public LocationNode getLocationNodeForEpisode(long episodeId, long locationId) {
        LocationNode node = nodeByEpisodeId.get(episodeId);
        if (node == null) return null;
        if (locationId > 0 && node.locationMasterId != locationId) return null;
        return node;
    }

    public BattleStageSpec getStage(long questId) {
        QuestRow quest = quests.get(questId);
        if (quest == null) return null;
        EnemyPartyRow party = enemyParties.get(quest.enemyPartyId);
        if (party == null) return null;

        List<BattleUnitSpec> specs = new ArrayList<>(party.slots.size());
        for (int i = 0; i < party.slots.size(); i++) {
            long[] slot = party.slots.get(i);
            EnemyRow e = enemies.get(slot[0]);
            if (e == null) continue;
            int lv = Math.max(1, (int) slot[1]);
            long hp = Math.max(100L, e.baseHp + e.hpGrowth * (lv - 1));
            long atk = Math.max(10L, e.baseAtk + e.atkGrowth * (lv - 1));
            long def = Math.max(0L, e.baseDef + e.defGrowth * (lv - 1));
            long spd = Math.max(1L, e.baseSpd + e.spdGrowth * (lv - 1));
            float crit = e.critRate > 0f ? e.critRate : 0.12f;
            specs.add(new BattleUnitSpec(
                e.enemyMasterId, e.enemyMasterId, e.name, e.name,
                e.assetId, e.modelAssetId, 2, i + 1, lv, e.rarity, e.attribute,
                e.roleType, Math.max(1, e.combatPower), hp, atk, def, spd, crit,
                e.configurationJson, 2
            ));
        }

        if (specs.isEmpty()) return null;
        LocationNode node = nodeByQuestId.get(quest.questId);
        String bgm = (node != null && node.bgmAssetId != null && !node.bgmAssetId.isEmpty())
            ? node.bgmAssetId : "15";
        return new BattleStageSpec(
            quest.questId, quest.name, quest.enemyPartyId, party.power, specs,
            node != null ? node.locationMasterId : 0L,
            node != null ? node.sequence : 0,
            bgm,
            node != null ? node.chapterMasterId : 0L
        );
    }

    private void indexBaseCharRow(List<?> row) {
        if (row.size() < 2) return;
        long id = asLong(row, 0, 0L);
        if (id <= 0) return;
        String name = asStr(row, 1, null);
        if (name != null && !name.isEmpty()) baseCharNames.put(id, name);
    }

    private void indexCharRow(List<?> row) {
        if (row.size() < 27) return;
        long id = asLong(row, 0, 0L);
        if (id <= 0) return;
        chars.put(id, new CharStatRow(
            id,
            asStr(row, 3, String.valueOf(id)),
            (int) asLong(row, 5, 1L),
            (int) asLong(row, 6, 2L),
            asStr(row, 8, String.valueOf(id)),
            asLong(row, 18, 1000L),
            asLong(row, 19, 10000L),
            asLong(row, 20, 500L),
            asLong(row, 21, 5000L),
            asLong(row, 22, 200L),
            asLong(row, 23, 2000L),
            asLong(row, 24, 300L),
            asLong(row, 25, 600L),
            asFloat(row, 26, 0.15f)
        ));
    }

    private void indexQuestRow(List<?> row) {
        if (row.size() < 3) return;
        long questId = asLong(row, 0, 0L);
        long partyId = asLong(row, 2, 0L);
        if (questId <= 0 || partyId <= 0) return;
        quests.put(questId, new QuestRow(questId, asStr(row, 1, String.valueOf(questId)), partyId));
    }

    private void indexLocationNodeRow(List<?> row) {
        if (row.size() < 10) return;
        long locationId = asLong(row, 1, 0L);
        int sequence = (int) asLong(row, 3, 0L);
        long chapterId = asLong(row, 8, 0L);
        long questId = asLong(row, 9, 0L);
        long episodeId = row.size() > 10 ? asLong(row, 10, 0L) : 0L;
        if (locationId <= 0 || sequence <= 0) return;
        String bgm = row.size() > 24 ? asStr(row, 24, "15") : "15";
        if (bgm == null || bgm.trim().isEmpty()) bgm = "15";
        LocationNode node = new LocationNode(locationId, sequence, bgm, chapterId);
        Integer prev = maxSeqByLocationId.get(locationId);
        if (prev == null || sequence > prev) {
            maxSeqByLocationId.put(locationId, sequence);
        }
        if (questId > 0) nodeByQuestId.put(questId, node);
        if (episodeId > 0) nodeByEpisodeId.put(episodeId, node);
    }

    private void indexEnemyRow(List<?> row) {
        if (row.size() < 28) return;
        long id = asLong(row, 0, 0L);
        if (id <= 0) return;
        enemies.put(id, new EnemyRow(
            id,
            asStr(row, 1, "Enemy " + id),
            (int) asLong(row, 2, 1L),
            (int) asLong(row, 3, 1L),
            asLong(row, 17, 500L),
            asLong(row, 18, 0L),
            asLong(row, 19, 200L),
            asLong(row, 20, 0L),
            asLong(row, 21, 100L),
            asLong(row, 22, 0L),
            asLong(row, 23, 200L),
            asLong(row, 24, 0L),
            asFloat(row, 25, 0.12f),
            asStr(row, 26, "e112103"),
            asStr(row, 27, "e112103"),
            row.size() > 28 ? (int) asLong(row, 28, 1000L) : 1000,
            row.size() > 29 ? (int) asLong(row, 29, 1L) : 1,
            row.size() > 31 ? asStr(row, 31, null) : null
        ));
    }

    private void indexEnemyPartyRow(List<?> row) {
        if (row.size() < 4) return;
        long partyId = asLong(row, 0, 0L);
        if (partyId <= 0) return;
        int power = (int) asLong(row, 1, 0L);
        List<long[]> slots = new ArrayList<>();
        for (int i = 2; i + 1 < row.size(); i += 2) {
            long eid = asLong(row, i, 0L);
            long lv = asLong(row, i + 1, 1L);
            if (eid > 0) slots.add(new long[] { eid, lv });
        }
        enemyParties.put(partyId, new EnemyPartyRow(power, slots));
    }

    private static long asLong(List<?> row, int idx, long fallback) {
        if (idx < 0 || idx >= row.size()) return fallback;
        Object v = row.get(idx);
        return v instanceof Number ? ((Number) v).longValue() : fallback;
    }

    private static float asFloat(List<?> row, int idx, float fallback) {
        if (idx < 0 || idx >= row.size()) return fallback;
        Object v = row.get(idx);
        return v instanceof Number ? ((Number) v).floatValue() : fallback;
    }

    private static String asStr(List<?> row, int idx, String fallback) {
        if (idx < 0 || idx >= row.size()) return fallback;
        Object v = row.get(idx);
        if (v == null) return fallback;
        if (v instanceof byte[]) return new String((byte[]) v, java.nio.charset.StandardCharsets.UTF_8);
        return String.valueOf(v);
    }
}
