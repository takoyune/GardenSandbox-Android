package com.takoyune;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Thread-safe in-memory + disk-persisted profile & UnlockAll master-data hydration
 * ported from GardenSandbox (PC) SaveStore.cs & UnlockAllBuilder.cs.
 */
public final class SaveStore {

    public static final long USER_ID = 999999L;
    public static final String USER_CODE = "LOCALPRIV01";
    public static final String USER_NAME = "Commander";
    public static final String USER_COMMENT = "Local Private Server";
    public static final int DEFAULT_PLAYER_RANK = 50;
    public static final int VIP_RANK = 10;
    public static final long WORLD_MASTER_ID = 2L;
    public static final long MONEY = 99_999_999L;
    public static final long FREE_GEM = 999_999L;

    public int playerRank = DEFAULT_PLAYER_RANK;

    public static final class CharEntry {
        public final long id;
        public final long masterId;
        public final long baseId;
        public final int rarity;
        public final int charType;

        public CharEntry(long id, long masterId, long baseId, int rarity) {
            this(id, masterId, baseId, rarity, 1);
        }

        public CharEntry(long id, long masterId, long baseId, int rarity, int charType) {
            this.id = id;
            this.masterId = masterId;
            this.baseId = baseId;
            this.rarity = rarity;
            this.charType = charType;
        }
    }

    public static final class ModuleEntry {
        public final long id;
        public final long charId;
        public final long moduleMasterId;
        public int tier;
        public int level;

        public ModuleEntry(long id, long charId, long moduleMasterId, int tier, int level) {
            this.id = id;
            this.charId = charId;
            this.moduleMasterId = moduleMasterId;
            this.tier = tier;
            this.level = level;
        }
    }

    public static final class ModuleGearMaster {
        public final long id;
        public final String title;
        public final int effectType;

        public ModuleGearMaster(long id, String title, int effectType) {
            this.id = id;
            this.title = title;
            this.effectType = effectType;
        }
    }

    public static final class ModuleGearEffect {
        public final long effectId;
        public final long gearMasterId;
        public final float effectValue;
        public final int rank;

        public ModuleGearEffect(long effectId, long gearMasterId, float effectValue, int rank) {
            this.effectId = effectId;
            this.gearMasterId = gearMasterId;
            this.effectValue = effectValue;
            this.rank = rank;
        }
    }

    public static final class ModuleGearEntry {
        public final long id;
        public final long moduleId;
        public final int order;
        public boolean isLocked;
        public long effectMasterId;
        public long itemMasterId;

        public ModuleGearEntry(long id, long moduleId, int order, boolean isLocked, long effectMasterId, long itemMasterId) {
            this.id = id;
            this.moduleId = moduleId;
            this.order = order;
            this.isLocked = isLocked;
            this.effectMasterId = effectMasterId;
            this.itemMasterId = itemMasterId;
        }
    }

    private static final class PendingGearRoll {
        final int order;
        final long effectMasterId;
        final long itemMasterId;
        final boolean isLocked;

        PendingGearRoll(int order, long effectMasterId, long itemMasterId, boolean isLocked) {
            this.order = order;
            this.effectMasterId = effectMasterId;
            this.itemMasterId = itemMasterId;
            this.isLocked = isLocked;
        }
    }

    /** Mutable per-character progression (mirrors PC CharacterRecord defaults). */
    public static final class CharProgress {
        public int level = 100;
        public int rarity;
        public int affectionLevel = 20;
        public int affectionLevelPoint = 999999;
        public int operatingSystemLevel = 10;
        public int combatPower = 50000;

        CharProgress(int rarity) {
            this.rarity = rarity;
        }
    }

    public static final class SkillEntry {
        public final long id;
        public final long charMasterId;

        public SkillEntry(long id, long charMasterId) {
            this.id = id;
            this.charMasterId = charMasterId;
        }
    }

    public static final class RelicEntry {
        public final long id;
        public final String name;
        public final String description;
        public final String assetId;
        public final int rarity;

        public RelicEntry(long id, String name, String description, String assetId, int rarity) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.assetId = assetId;
            this.rarity = rarity;
        }
    }

    public static final class ExchangeMaster {
        public final long id;
        public final long exchangeMasterId;
        public final int rewardType;
        public final long rewardId;
        public final int rewardQty;

        public ExchangeMaster(long id, long exchangeMasterId, int rewardType, long rewardId, int rewardQty) {
            this.id = id;
            this.exchangeMasterId = exchangeMasterId;
            this.rewardType = rewardType;
            this.rewardId = rewardId;
            this.rewardQty = rewardQty;
        }
    }

    public static final class ExchangeResult {
        public final int rewardType;
        public final long rewardId;
        public final int rewardQty;
        public final Object[] presentTag81;

        public ExchangeResult(int rewardType, long rewardId, int rewardQty, Object[] presentTag81) {
            this.rewardType = rewardType;
            this.rewardId = rewardId;
            this.rewardQty = rewardQty;
            this.presentTag81 = presentTag81;
        }
    }

    private final File saveFile;
    public final String masterVersion;
    public final List<CharEntry> characters = new ArrayList<>();
    public final List<Long> characterBaseIds = new ArrayList<>();
    public final Set<Long> episodeIds = new LinkedHashSet<>();
    public final Set<Long> readEpisodeIds = new HashSet<>();
    public final Map<Long, Integer> locationMaxSeq = new TreeMap<>();
    public final List<Long> unlockFunctionIds = new ArrayList<>();
    public final List<Long> memoryIds = new ArrayList<>();
    public final Map<Long, Boolean> memoryAvailableById = new HashMap<>(); // true=[Available], false=[Missing]
    public final Map<Long, List<Long>> scenesByEpisode = new HashMap<>();
    private final List<Object> masterRows;
    public final List<Long> homeBackgroundIds = new ArrayList<>();
    public final List<Long> homeSoundtrackIds = new ArrayList<>();
    public final List<Long> eventGroupIds = new ArrayList<>();
    public final List<Long> chapterActivateIds = new ArrayList<>();
    public final List<Long> mazeIds = new ArrayList<>();
    public final List<SkillEntry> skills = new ArrayList<>();
    public final List<long[]> items = new ArrayList<>(); // [itemId, maxStock]
    public final List<Long> spotAreaIds = new ArrayList<>();
    public final List<Long> spotCharIds = new ArrayList<>();
    public final List<Long> tacticIds = new ArrayList<>();
    public final List<Integer> tacticCycleGroups = new ArrayList<>();
    public final List<Long> trophyIds = new ArrayList<>();
    public final List<Long> actuatorIds = new ArrayList<>();
    public final List<Long> volunteerIds = new ArrayList<>();
    public final List<long[]> miningBonusIds = new ArrayList<>(); // [id, floatBits]
    public final List<long[]> exchangeThings = new ArrayList<>(); // [etId, exId]
    public final Map<Long, ExchangeMaster> exchangeMasterById = new HashMap<>();
    public final List<long[]> missions = new ArrayList<>(); // [id, cat, stageId]
    public final List<Long> missionPointIds = new ArrayList<>();
    public final List<Long> loginBonusIds = new ArrayList<>();
    public final List<Long> gachaIds = new ArrayList<>();
    public final List<Long> gachaDetailIds = new ArrayList<>();
    public final Map<Long, Integer> gachaRollCounts = new HashMap<>();
    public final List<long[]> mazeBonusIds = new ArrayList<>(); // [id, hasBp, bpBits]
    public final List<Long> mazeMissionIds = new ArrayList<>();
    public final List<long[]> shopProducts = new ArrayList<>(); // [id, cat]
    public final List<Long> flashIds = new ArrayList<>();
    public final List<Long> typeEquipIds = new ArrayList<>();
    public final List<Long> gradualMissionGroupIds = new ArrayList<>();
    public final List<Long> sdCharIds = new ArrayList<>();
    // Smart Device: TALK/Calls (tag 96) & Tweety SNS (tags 92, 93)
    public final Set<Long> validCharMasterIds = new HashSet<>();
    private final List<long[]> rawTalks = new ArrayList<>(); // [talkId, reqCharId]
    private final List<long[]> rawSnsTimelines = new ArrayList<>(); // [tlId, reqCharId]
    private final Map<Long, Integer> snsMaxSeqByTimeline = new HashMap<>();
    public final List<Long> talkIds = new ArrayList<>();
    public final Set<Long> finishedTalkIds = new HashSet<>();
    public final Map<Long, Integer> snsTimelineMaxSeq = new TreeMap<>();
    public final Map<Long, Long> snsBranchSelections = new TreeMap<>(); // branchId -> selId
    public final List<RelicEntry> mazeRelics = new ArrayList<>();
    public final Map<Long, String> mazeBgAssets = new HashMap<>();
    public final List<Long> moduleMasterIds = new ArrayList<>();
    public final Map<Integer, List<Long>> modulesByType = new HashMap<>();
    public final List<ModuleEntry> modules = new ArrayList<>();
    public final Map<Long, ModuleEntry> moduleById = new HashMap<>();
    public final Map<Long, ModuleGearMaster> moduleGearMasters = new HashMap<>();
    public final List<ModuleGearEffect> moduleGearEffects = new ArrayList<>();
    public final Map<Long, ModuleGearEffect> moduleGearEffectById = new HashMap<>();
    public final List<ModuleGearEntry> moduleGears = new ArrayList<>();
    private final Map<Long, List<PendingGearRoll>> pendingGearRolls = new HashMap<>();
    private final Map<Long, int[]> savedModuleProgress = new HashMap<>(); // moduleId -> [tier, level]
    private int moduleMaxTier = 10;
    private final Map<Integer, Integer> moduleLevelCapByTier = new HashMap<>();
    private final java.util.Random gearRng = new java.util.Random();
    public final Map<Long, Long> sceneBranchSelections = new TreeMap<>(); // branchMasterId -> selectionId
    // false (default / old saves) = unlock-all: every episode counts as read.
    // true = player reset episode progress; only episodes they read are marked.
    public boolean manualEpisodeProgress = false;
    private MasterBattleCatalog battleCatalog = MasterBattleCatalog.fromRows(Collections.emptyList());
    public final Map<Long, Map<Integer, Long>> partyCharacters = new HashMap<>(); // partyId -> (pos -> charId)
    private final Map<Long, Integer> savedLocationSeqs = new TreeMap<>(); // locId -> MaxSequence override
    public final Map<Integer, HomeBgSlot> homeBgSlots = new TreeMap<>();
    public boolean homeBgIsRandom = false;
    public int homeBgLastSlot = 1;
    public long homeSoundtrackId = 2L;
    public boolean homeSoundtrackIsRandom = false;
    public long[] homeSoundtrackRandomIds = new long[0];

    public static final class HomeBgSlot {
        public final int slot;
        public final int type;
        public final long bgId;
        public final Long c1;
        public final String j1;
        public final Long c2;
        public final String j2;
        public final Long mem;
        public final Long scen;
        public final boolean isAdult;
        public final Long illust;

        public HomeBgSlot(int slot, int type, long bgId, Long c1, String j1, Long c2, String j2,
                          Long mem, Long scen, boolean isAdult, Long illust) {
            this.slot = slot;
            this.type = type;
            this.bgId = bgId;
            this.c1 = c1;
            this.j1 = j1;
            this.c2 = c2;
            this.j2 = j2;
            this.mem = mem;
            this.scen = scen;
            this.isAdult = isAdult;
            this.illust = illust;
        }

        public Object[] toTag3Row() {
            return new Object[] { 3, new Object[] {
                10010L + slot, slot, type, bgId, c1, j1, c2, j2, mem, scen, isAdult, illust
            }};
        }
    }
    public final Map<Long, long[]> gachaWishes = new HashMap<>();
    public final Map<Long, Integer> exchangeCounts = new HashMap<>();
    public final Map<Long, Integer> shopBoughtCounts = new HashMap<>();
    public final Set<Long> viewedShopProducts = new HashSet<>();
    // Character progression state (persisted; absent in old saves = defaults)
    public final Map<Long, CharProgress> charProgressById = new HashMap<>();
    public final Map<Long, Integer> skillLevelByMasterId = new HashMap<>();
    public final Map<Long, Integer> actuatorLevelByMasterId = new HashMap<>();
    public int levelLinkMaxSlot = 10;
    public int levelLinkMaxLevel = 200;
    public int levelLinkUpperLevel = 206;
    public boolean levelLinkLocked = false;
    public final Map<Integer, Long> levelLinkSlots = new TreeMap<>(); // position -> characterMasterId
    private boolean levelLinkSlotsLoaded = false;
    public long money = MONEY;
    public int gachaRollCount = 0;

    @SuppressWarnings("unchecked")
    public SaveStore(InputStream masterDataStream, File saveFile) throws IOException {
        this.saveFile = saveFile;
        byte[] raw = MsgPack.readAllBytes(masterDataStream);
        byte[] ungz = MsgPack.gunzipIfNeeded(raw);
        List<Object> pkg = (List<Object>) MsgPack.decode(ungz);
        List<Object> rows = (List<Object>) pkg.get(0);
        this.masterRows = rows;
        this.masterVersion = String.valueOf(pkg.get(1));

        parseMasterRows(rows);
        filterSnsByValidCharacters();
        this.battleCatalog = MasterBattleCatalog.fromRows(rows);
        loadPersistedState();
        populateModules();
        if (!levelLinkSlotsLoaded) {
            int llCount = Math.min(5, characters.size());
            for (int i = 0; i < llCount; i++) {
                levelLinkSlots.put(i + 1, characters.get(i).masterId);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void parseMasterRows(List<Object> rows) {
        Set<Long> seenChars = new HashSet<>();
        Set<Long> seenBases = new HashSet<>();
        Set<Long> seenUnlockFn = new HashSet<>();
        Set<Long> seenMem = new HashSet<>();
        Set<Long> seenBg = new HashSet<>();
        Set<Long> seenBgm = new HashSet<>();
        Set<Long> seenEv = new HashSet<>();
        Set<Long> seenChap = new HashSet<>();
        Set<Long> seenMaze = new HashSet<>();

        for (Object entry : rows) {
            if (!(entry instanceof List<?>)) continue;
            List<?> pair = (List<?>) entry;
            if (pair.size() < 2 || !(pair.get(0) instanceof Number) || !(pair.get(1) instanceof List<?>)) continue;
            int tag = ((Number) pair.get(0)).intValue();
            List<?> row = (List<?>) pair.get(1);
            if (row.isEmpty()) continue;

            switch (tag) {
                case 2: { // PlayerRankMaster
                    int r = (int) asLong(row, 1, 0L);
                    if (r > playerRank) playerRank = r;
                    break;
                }
                case 41: // CharacterBaseMaster
                    long cbId = asLong(row, 0, 0L);
                    if (cbId > 0 && seenBases.add(cbId)) characterBaseIds.add(cbId);
                    break;
                case 53: { // CharacterMaster
                    long cId = asLong(row, 0, 0L);
                    if (cId > 0 && seenChars.add(cId)) {
                        long baseId = asLong(row, 1, 0L);
                        int rarity = (int) asLong(row, 5, 5L);
                        if (rarity <= 0) rarity = 5;
                        int charType = (int) asLong(row, 6, 1L);
                        if (charType <= 0) charType = 1;
                        characters.add(new CharEntry(cId, cId, baseId, rarity, charType));
                        validCharMasterIds.add(cId);
                    }
                    break;
                }
                case 13: { // SceneMaster: [0:Id, 1:EpisodeMasterId, ...]
                    long scId = asLong(row, 0, 0L);
                    long epId = asLong(row, 1, 0L);
                    if (scId > 0 && epId > 0) {
                        scenesByEpisode.computeIfAbsent(epId, k -> new ArrayList<>()).add(scId);
                    }
                    break;
                }
                case 8: { // EpisodeMaster
                    long epId = asLong(row, 0, 0L);
                    if (epId > 0) {
                        episodeIds.add(epId);
                        readEpisodeIds.add(epId);
                    }
                    break;
                }
                case 104: { // CharacterEpisodeUnlockConditionMaster
                    long epId = asLong(row, 2, 0L);
                    if (epId > 0) {
                        episodeIds.add(epId);
                        readEpisodeIds.add(epId);
                    }
                    break;
                }
                case 72: { // LocationMaster
                    long locId = asLong(row, 0, 0L);
                    if (locId > 0 && !locationMaxSeq.containsKey(locId)) {
                        locationMaxSeq.put(locId, 1);
                    }
                    break;
                }
                case 73: { // LocationNodeMaster
                    long locId = asLong(row, 1, 0L);
                    int seq = (int) asLong(row, 3, 1L);
                    if (locId > 0) {
                        Integer prev = locationMaxSeq.get(locId);
                        if (prev == null || seq > prev) locationMaxSeq.put(locId, Math.max(1, seq));
                    }
                    break;
                }
                case 197: // UnlockFunctionMaster
                    long ufId = asLong(row, 0, 0L);
                    if (ufId > 0 && seenUnlockFn.add(ufId)) unlockFunctionIds.add(ufId);
                    break;
                case 37: // MemoryMaster
                    long mId = asLong(row, 0, 0L);
                    if (mId > 0 && seenMem.add(mId)) memoryIds.add(mId);
                    break;
                case 19: // HomeBackgroundMaster
                    long bgId = asLong(row, 0, 0L);
                    if (bgId > 0 && seenBg.add(bgId)) homeBackgroundIds.add(bgId);
                    break;
                case 21: // HomeSoundtrackMaster
                    long bgmId = asLong(row, 0, 0L);
                    if (bgmId > 0 && seenBgm.add(bgmId)) homeSoundtrackIds.add(bgmId);
                    break;
                case 210: // EventGroupMaster
                    long egId = asLong(row, 0, 0L);
                    if (egId > 0 && seenEv.add(egId)) eventGroupIds.add(egId);
                    break;
                case 296: // ChapterActivateMaster
                    long caId = asLong(row, 0, 0L);
                    if (caId > 0 && seenChap.add(caId)) chapterActivateIds.add(caId);
                    break;
                case 193: // MazeMaster
                    long mzId = asLong(row, 0, 0L);
                    if (mzId > 0 && seenMaze.add(mzId)) mazeIds.add(mzId);
                    break;
                case 56: { // CharacterSkillMaster
                    long skId = asLong(row, 0, 0L);
                    long chId = asLong(row, 1, 0L);
                    if (skId > 0 && chId > 0) skills.add(new SkillEntry(skId, chId));
                    break;
                }
                case 17: { // ItemMaster
                    long itemId = asLong(row, 0, 0L);
                    long maxStock = Math.max(999_999_999_999L, asLong(row, 5, 999_999_999_999L));
                    if (itemId > 0) items.add(new long[] { itemId, maxStock });
                    break;
                }
                case 199: { // SpotAreaMaster
                    long saId = asLong(row, 0, 0L);
                    if (saId > 0) spotAreaIds.add(saId);
                    break;
                }
                case 201: { // SpotCharacterMaster
                    long scId = asLong(row, 0, 0L);
                    if (scId > 0) spotCharIds.add(scId);
                    break;
                }
                case 164: { // TacticMaster
                    long tId = asLong(row, 0, 0L);
                    if (tId > 0) tacticIds.add(tId);
                    break;
                }
                case 170: { // TacticCycleQuestGroupMaster
                    int grp = (int) asLong(row, 3, 0L);
                    if (grp > 0 && !tacticCycleGroups.contains(grp)) tacticCycleGroups.add(grp);
                    break;
                }
                case 27: { long v = asLong(row, 0, 0L); if (v > 0) trophyIds.add(v); break; }
                case 28: { long v = asLong(row, 0, 0L); if (v > 0) actuatorIds.add(v); break; }
                case 34: { long v = asLong(row, 0, 0L); if (v > 0 && volunteerIds.size() < 5) volunteerIds.add(v); break; }
                case 46: {
                    long v = asLong(row, 0, 0L);
                    float bv = row.size() > 3 && row.get(3) instanceof Number ? ((Number) row.get(3)).floatValue() : 0.1f;
                    if (v > 0) miningBonusIds.add(new long[] { v, Float.floatToRawIntBits(bv) });
                    break;
                }
                case 82: { // ExchangeThingMaster
                    long etId = asLong(row, 0, 0L);
                    long exId = asLong(row, 1, 1000L);
                    int rType = (int) asLong(row, 13, 1L);
                    long rId = asLong(row, 14, 10001L);
                    int rQty = (int) asLong(row, 15, 1L);
                    if (etId > 0) {
                        exchangeThings.add(new long[] { etId, exId });
                        exchangeMasterById.put(etId, new ExchangeMaster(etId, exId, rType, rId, rQty));
                    }
                    break;
                }
                case 98: {
                    long msId = asLong(row, 0, 0L);
                    int cat = (int) asLong(row, 7, 1L);
                    if (msId > 0) missions.add(new long[] { msId, cat, msId * 10L + 1L });
                    break;
                }
                case 100: { long v = asLong(row, 0, 0L); if (v > 0) missionPointIds.add(v); break; }
                case 110: { long v = asLong(row, 0, 0L); if (v > 0) loginBonusIds.add(v); break; }
                case 121: { long v = asLong(row, 0, 0L); if (v > 0) gachaIds.add(v); break; }
                case 122: {
                    long dId = asLong(row, 0, 0L);
                    int rc = Math.max(1, Math.min(10, (int) asLong(row, 4, 10L)));
                    if (dId > 0) {
                        gachaDetailIds.add(dId);
                        gachaRollCounts.put(dId, rc);
                    }
                    break;
                }
                case 138: {
                    long v = asLong(row, 0, 0L);
                    float bp = row.size() > 8 && row.get(8) instanceof Number ? ((Number) row.get(8)).floatValue() : 1.0f;
                    if (v > 0) mazeBonusIds.add(new long[] { v, Float.floatToRawIntBits(bp) });
                    break;
                }
                case 139: { long v = asLong(row, 0, 0L); if (v > 0) typeEquipIds.add(v); break; }
                case 156: {
                    long pId = asLong(row, 0, 0L);
                    int cat = (int) asLong(row, 1, 0L);
                    if (pId > 0) shopProducts.add(new long[] { pId, cat });
                    break;
                }
                case 173: { // MazeRelicMaster
                    long rId = asLong(row, 0, 0L);
                    if (rId > 0) {
                        String nm = asStr(row, 1, "Relic " + rId);
                        String ds = asStr(row, 2, "Boosts party stats.");
                        String as = asStr(row, 3, "10001");
                        int rar = (int) asLong(row, 4, 3L);
                        mazeRelics.add(new RelicEntry(rId, nm, ds, as, rar));
                    }
                    break;
                }
                case 179: { long v = asLong(row, 0, 0L); if (v > 0 && flashIds.isEmpty()) flashIds.add(v); break; }
                case 186: { long v = asLong(row, 0, 0L); if (v > 0) mazeMissionIds.add(v); break; }
                case 218: {
                    long v = asLong(row, 0, 0L);
                    int modType = (int) asLong(row, 1, 1L);
                    if (v > 0) {
                        if (moduleMasterIds.size() < 9) moduleMasterIds.add(v);
                        modulesByType.computeIfAbsent(modType, k -> new ArrayList<>()).add(v);
                    }
                    break;
                }
                case 219: { // ModuleTierMaster: [id, moduleMasterId, tier, stats...]
                    int tier = (int) asLong(row, 2, 0L);
                    if (tier > moduleMaxTier) moduleMaxTier = tier;
                    break;
                }
                case 221: { // ModuleLevelUpCostMaster: [id, tier, level, costs...]
                    int tier = (int) asLong(row, 1, 0L);
                    int level = (int) asLong(row, 2, 0L);
                    if (tier > 0 && level > 0) {
                        moduleLevelCapByTier.merge(tier, level, Math::max);
                    }
                    break;
                }
                case 222: { // ModuleGearMaster
                    long gmId = asLong(row, 0, 0L);
                    if (gmId > 0) {
                        String title = asStr(row, 1, "Gear");
                        int effType = (int) asLong(row, 2, 1L);
                        moduleGearMasters.put(gmId, new ModuleGearMaster(gmId, title, effType));
                    }
                    break;
                }
                case 223: { // ModuleGearEffectMaster
                    long effId = asLong(row, 0, 0L);
                    long gmId = asLong(row, 1, 0L);
                    if (effId > 0 && gmId > 0) {
                        float val = row.size() > 2 && row.get(2) instanceof Number
                            ? ((Number) row.get(2)).floatValue() : 0.0f;
                        int rank = (int) asLong(row, 3, 1L);
                        ModuleGearEffect eff = new ModuleGearEffect(effId, gmId, val, rank);
                        moduleGearEffects.add(eff);
                        moduleGearEffectById.put(effId, eff);
                    }
                    break;
                }
                case 89: { // SnsPostBranchSelectionMaster: [selId, branchId]
                    long selId = asLong(row, 0, 0L);
                    long brId = asLong(row, 1, 0L);
                    if (selId > 0 && brId > 0 && !snsBranchSelections.containsKey(brId)) {
                        snsBranchSelections.put(brId, selId);
                    }
                    break;
                }
                case 90: { // SnsPostMaster: [postId, tlId, ..., seq@6]
                    long tlId = asLong(row, 1, 0L);
                    int seq = row.size() > 6 ? (int) asLong(row, 6, 1L) : 1;
                    if (seq < 1) seq = 1;
                    if (tlId > 0) snsMaxSeqByTimeline.merge(tlId, seq, Math::max);
                    break;
                }
                case 91: { // SnsTimelineMaster: [tlId, ..., reqCharId@4]
                    long tlId = asLong(row, 0, 0L);
                    long reqCharId = row.size() > 4 ? asLong(row, 4, 0L) : 0L;
                    if (tlId > 0) rawSnsTimelines.add(new long[] { tlId, reqCharId });
                    break;
                }
                case 94: { // TalkMaster: [talkId, ..., reqCharId@5]
                    long talkId = asLong(row, 0, 0L);
                    long reqCharId = row.size() > 5 ? asLong(row, 5, 0L) : 0L;
                    if (talkId > 0) rawTalks.add(new long[] { talkId, reqCharId });
                    break;
                }
                case 237: { long v = asLong(row, 0, 0L); if (v > 0) gradualMissionGroupIds.add(v); break; }
                case 294: { long v = asLong(row, 0, 0L); if (v > 0) sdCharIds.add(v); break; }
                default:
                    break;
            }
        }
    }

    private synchronized void loadPersistedState() {
        if (saveFile == null || !saveFile.exists()) return;
        try (FileInputStream fis = new FileInputStream(saveFile)) {
            byte[] data = MsgPack.readAllBytes(fis);
            String text = new String(data, StandardCharsets.UTF_8).trim();
            if (!text.contains("\"sceneBranches\"")) {
                // Legacy format: array of episode IDs
                for (String token : text.replaceAll("[^0-9,]", "").split(",")) {
                    if (!token.isEmpty()) readEpisodeIds.add(Long.parseLong(token));
                }
                return;
            }
            manualEpisodeProgress = text.contains("\"manualEpisodeProgress\":true");
            if (manualEpisodeProgress) {
                // Master parsing marked everything read (unlock-all); in manual
                // mode only the persisted read set counts.
                readEpisodeIds.clear();
            }
            parseLongListSection(text, "readEpisodes", readEpisodeIds);
            parseLongMapSection(text, "sceneBranches", sceneBranchSelections);
            parseIntMapSection(text, "exchangeCounts", exchangeCounts);
            parseIntMapSection(text, "shopBoughtCounts", shopBoughtCounts);
            parseLongListSection(text, "viewedShopProducts", viewedShopProducts);
            parseWishMapSection(text, "gachaWishes", gachaWishes);
            parseCharProgressSection(text);
            parseIntMapSection(text, "skillLevels", skillLevelByMasterId);
            parseIntMapSection(text, "actuatorLevels", actuatorLevelByMasterId);
            parseLevelLinkSection(text);
            parseModuleProgressSection(text);
            parseModuleGearsSection(text);
            parseLongMapSection(text, "locations", new HashMap<Long, Long>() {
                @Override public Long put(Long k, Long v) {
                    if (k != null && v != null) {
                        int seq = Math.max(0, v.intValue());
                        savedLocationSeqs.put(k, seq);
                        locationMaxSeq.put(k, seq);
                    }
                    return null;
                }
            });
            parsePartyCharactersSection(text);
            parseHomeConfigSection(text);
            parseLongListSection(text, "finishedTalks", finishedTalkIds);
            parseLongMapSection(text, "snsBranches", snsBranchSelections);
        } catch (Exception ignored) {
        }
    }

    private static String extractBracketContent(String json, String key, char open, char close) {
        String marker = "\"" + key + "\":" + open;
        int start = json.indexOf(marker);
        if (start < 0) return null;
        int pos = start + marker.length();
        int depth = 1;
        for (int i = pos; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == open) depth++;
            else if (c == close) {
                depth--;
                if (depth == 0) return json.substring(pos, i);
            }
        }
        return null;
    }

    private static void parseLongListSection(String json, String key, Set<Long> target) {
        String body = extractBracketContent(json, key, '[', ']');
        if (body == null || body.isEmpty()) return;
        for (String tok : body.split(",")) {
            tok = tok.trim();
            if (!tok.isEmpty()) target.add(Long.parseLong(tok));
        }
    }

    private static void parseLongMapSection(String json, String key, Map<Long, Long> target) {
        String body = extractBracketContent(json, key, '{', '}');
        if (body == null || body.isEmpty()) return;
        for (String pair : body.split(",")) {
            String[] kv = pair.replace("\"", "").split(":");
            if (kv.length == 2) target.put(Long.parseLong(kv[0].trim()), Long.parseLong(kv[1].trim()));
        }
    }

    private static void parseIntMapSection(String json, String key, Map<Long, Integer> target) {
        String body = extractBracketContent(json, key, '{', '}');
        if (body == null || body.isEmpty()) return;
        for (String pair : body.split(",")) {
            String[] kv = pair.replace("\"", "").split(":");
            if (kv.length == 2) target.put(Long.parseLong(kv[0].trim()), Integer.parseInt(kv[1].trim()));
        }
    }

    private static void parseWishMapSection(String json, String key, Map<Long, long[]> target) {
        String body = extractBracketContent(json, key, '{', '}');
        if (body == null || body.isEmpty()) return;
        int pos = 0;
        while (pos < body.length()) {
            int q1 = body.indexOf('"', pos);
            if (q1 < 0) break;
            int q2 = body.indexOf('"', q1 + 1);
            int lb = body.indexOf('[', q2);
            int rb = body.indexOf(']', lb);
            if (q2 < 0 || lb < 0 || rb < 0) break;
            long gid = Long.parseLong(body.substring(q1 + 1, q2));
            String[] parts = body.substring(lb + 1, rb).split(",");
            long[] arr = new long[18];
            for (int i = 0; i < Math.min(18, parts.length); i++) {
                String t = parts[i].trim();
                if (!t.isEmpty()) arr[i] = Long.parseLong(t);
            }
            target.put(gid, arr);
            pos = rb + 1;
        }
    }

    private void parseCharProgressSection(String json) {
        String body = extractBracketContent(json, "charProgress", '{', '}');
        if (body == null || body.isEmpty()) return;
        int pos = 0;
        while (pos < body.length()) {
            int q1 = body.indexOf('"', pos);
            if (q1 < 0) break;
            int q2 = body.indexOf('"', q1 + 1);
            int lb = body.indexOf('[', q2);
            int rb = body.indexOf(']', lb);
            if (q2 < 0 || lb < 0 || rb < 0) break;
            long charId = Long.parseLong(body.substring(q1 + 1, q2));
            String[] parts = body.substring(lb + 1, rb).split(",");
            CharEntry ch = findCharacter(charId);
            CharProgress p = new CharProgress(ch != null ? ch.rarity : 5);
            if (parts.length > 0 && !parts[0].trim().isEmpty()) p.level = Integer.parseInt(parts[0].trim());
            if (parts.length > 1 && !parts[1].trim().isEmpty()) p.rarity = Integer.parseInt(parts[1].trim());
            if (parts.length > 2 && !parts[2].trim().isEmpty()) p.affectionLevel = Integer.parseInt(parts[2].trim());
            if (parts.length > 3 && !parts[3].trim().isEmpty()) p.affectionLevelPoint = Integer.parseInt(parts[3].trim());
            if (parts.length > 4 && !parts[4].trim().isEmpty()) p.operatingSystemLevel = Integer.parseInt(parts[4].trim());
            if (parts.length > 5 && !parts[5].trim().isEmpty()) p.combatPower = Integer.parseInt(parts[5].trim());
            charProgressById.put(charId, p);
            pos = rb + 1;
        }
    }

    private void parseLevelLinkSection(String json) {
        String state = extractBracketContent(json, "levelLink", '[', ']');
        if (state != null && !state.isEmpty()) {
            String[] parts = state.split(",");
            if (parts.length > 0 && !parts[0].trim().isEmpty()) levelLinkMaxSlot = Integer.parseInt(parts[0].trim());
            if (parts.length > 1 && !parts[1].trim().isEmpty()) levelLinkMaxLevel = Integer.parseInt(parts[1].trim());
            if (parts.length > 2 && !parts[2].trim().isEmpty()) levelLinkUpperLevel = Integer.parseInt(parts[2].trim());
            if (parts.length > 3 && !parts[3].trim().isEmpty()) levelLinkLocked = Integer.parseInt(parts[3].trim()) != 0;
        }
        String slots = extractBracketContent(json, "levelLinkSlots", '{', '}');
        if (slots != null) {
            levelLinkSlotsLoaded = true;
            if (!slots.isEmpty()) {
                for (String pair : slots.split(",")) {
                    String[] kv = pair.replace("\"", "").split(":");
                    if (kv.length == 2) {
                        levelLinkSlots.put(Integer.parseInt(kv[0].trim()), Long.parseLong(kv[1].trim()));
                    }
                }
            }
        }
    }

    public synchronized void markEpisodeRead(long episodeId) {
        markEpisodeRead(episodeId, 0L);
    }

    public synchronized void markEpisodeRead(long episodeId, long locationId) {
        if (episodeId > 0) {
            episodeIds.add(episodeId);
            readEpisodeIds.add(episodeId);
        }
        if (locationId > 0) {
            locationMaxSeq.putIfAbsent(locationId, 1);
        }
        persistState();
    }

    /**
     * Opt-in reset of episode progress only: clears read flags (tag 7) and
     * scene branch selections, then switches to manual episode progress so
     * episodes are not auto-marked read again on restart. Locations (tag 75)
     * stay unlocked and character/LevelLink/module/shop progress is untouched.
     * Idempotent.
     */
    public synchronized void resetEpisodeProgress() {
        manualEpisodeProgress = true;
        readEpisodeIds.clear();
        sceneBranchSelections.clear();
        persistState();
    }

    /** Resets Main Quest Normal (10001) and Hard (10002) MaxSequence to 0. */
    public synchronized void resetMainQuestProgress() {
        setMainQuestSequences(0, 0);
    }

    /** Resets both episode read flags/branches and Main Quest Normal/Hard progress to 0. */
    public synchronized void resetAllQuestsAndEpisodes() {
        manualEpisodeProgress = true;
        readEpisodeIds.clear();
        sceneBranchSelections.clear();
        savedLocationSeqs.put(10001L, 0);
        savedLocationSeqs.put(10002L, 0);
        locationMaxSeq.put(10001L, 0);
        locationMaxSeq.put(10002L, 0);
        persistState();
    }

    /** Re-enables Unlock-All: marks every episode read and clears all Main Quest/Location stages. */
    public synchronized void clearAllQuestsAndEpisodes() {
        manualEpisodeProgress = false;
        readEpisodeIds.addAll(episodeIds);
        for (Map.Entry<Long, Integer> e : battleCatalog.getMaxSequences().entrySet()) {
            long locId = e.getKey();
            int maxSeq = Math.max(1, e.getValue());
            locationMaxSeq.put(locId, maxSeq);
            savedLocationSeqs.remove(locId);
        }
        persistState();
    }

    public synchronized void setMainQuestSequences(Integer normalSeq, Integer hardSeq) {
        if (normalSeq != null) {
            int clamped = Math.max(0, normalSeq);
            savedLocationSeqs.put(10001L, clamped);
            locationMaxSeq.put(10001L, clamped);
        }
        if (hardSeq != null) {
            int clamped = Math.max(0, hardSeq);
            savedLocationSeqs.put(10002L, clamped);
            locationMaxSeq.put(10002L, clamped);
        }
        persistState();
    }

    public synchronized int[] getMainQuestProgress() {
        int normalSeq = locationMaxSeq.containsKey(10001L) ? locationMaxSeq.get(10001L) : 0;
        int hardSeq = locationMaxSeq.containsKey(10002L) ? locationMaxSeq.get(10002L) : 0;
        int normalMax = Math.max(battleCatalog.getMaxSequence(10001L), normalSeq);
        int hardMax = Math.max(battleCatalog.getMaxSequence(10002L), hardSeq);
        return new int[] { normalSeq, normalMax, hardSeq, hardMax };
    }

    public MasterBattleCatalog.BattleStageSpec getBattleStage(long questId) {
        return battleCatalog.getStage(questId);
    }

    public MasterBattleCatalog.CharStatRow getCharacterBattleStats(long charMasterId) {
        return battleCatalog.getCharacterStats(charMasterId);
    }

    public String getCharacterBaseName(long baseId, String fallback) {
        return battleCatalog.getBaseCharName(baseId, fallback);
    }

    public synchronized Object[] advanceLocationSequence(long locationId, int sequence) {
        if (locationId <= 0 || sequence <= 0) return null;
        int cur = locationMaxSeq.containsKey(locationId) ? locationMaxSeq.get(locationId) : 0;
        int nextSeq = Math.max(cur, sequence);
        locationMaxSeq.put(locationId, nextSeq);
        savedLocationSeqs.put(locationId, nextSeq);
        persistState();
        return new Object[] { 75, new Object[] { locationId, locationId, nextSeq, nextSeq, MsgPack.DateTimeOffsetUtc.now(), 0 } };
    }

    public synchronized Object[] advanceLocationForEpisode(long episodeId, long locationId) {
        MasterBattleCatalog.LocationNode node = battleCatalog.getLocationNodeForEpisode(episodeId, locationId);
        if (node == null) return null;
        return advanceLocationSequence(node.locationMasterId, node.sequence);
    }

    public synchronized void setPartyCharacterSlot(long partyId, int pos, long charId) {
        if (partyId <= 0 || pos <= 0) return;
        Map<Integer, Long> slots = partyCharacters.computeIfAbsent(partyId, k -> new TreeMap<>());
        if (charId <= 0) slots.remove(pos);
        else slots.put(pos, charId);
    }

    public synchronized void persistPartyChanges() {
        persistState();
    }

    public synchronized Object[] setHomeBackgroundSlot(HomeBgSlot slot) {
        if (slot == null || slot.slot < 1) return null;
        homeBgSlots.put(slot.slot, slot);
        return slot.toTag3Row();
    }

    public synchronized Object[] setHomeRandomConfig(boolean isRandom, int lastSlot) {
        homeBgIsRandom = isRandom;
        homeBgLastSlot = Math.max(1, lastSlot);
        persistState();
        return new Object[] { 190, new Object[] { USER_ID, homeBgIsRandom, homeBgLastSlot } };
    }

    public synchronized Object[] setHomeSoundtrackConfig(long bgmId, long[] randomIds, boolean isRandom) {
        homeSoundtrackId = bgmId > 0 ? bgmId : 2L;
        homeSoundtrackRandomIds = randomIds != null ? randomIds : new long[0];
        homeSoundtrackIsRandom = isRandom;
        persistState();
        return new Object[] { 4, new Object[] { USER_ID, homeSoundtrackId, homeSoundtrackIsRandom } };
    }

    public synchronized long[] getHomeSoundtrackRandomIds() {
        return homeSoundtrackRandomIds != null ? homeSoundtrackRandomIds : new long[0];
    }

    private void parseHomeConfigSection(String json) {
        String st = extractBracketContent(json, "homeSoundtrack", '[', ']');
        if (st != null && !st.isEmpty()) {
            try {
                int c1 = st.indexOf(',');
                int c2 = c1 >= 0 ? st.indexOf(',', c1 + 1) : -1;
                if (c1 > 0 && c2 > c1) {
                    homeSoundtrackId = Long.parseLong(st.substring(0, c1).trim());
                    homeSoundtrackIsRandom = Integer.parseInt(st.substring(c1 + 1, c2).trim()) != 0;
                    int lb = st.indexOf('[', c2);
                    int rb = st.indexOf(']', lb);
                    if (lb >= 0 && rb > lb) {
                        String inner = st.substring(lb + 1, rb).trim();
                        if (!inner.isEmpty()) {
                            String[] parts = inner.split(",");
                            long[] ids = new long[parts.length];
                            for (int i = 0; i < parts.length; i++) ids[i] = Long.parseLong(parts[i].trim());
                            homeSoundtrackRandomIds = ids;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        String hc = extractBracketContent(json, "homeBgCfg", '[', ']');
        if (hc != null && !hc.isEmpty()) {
            String[] parts = hc.split(",");
            if (parts.length >= 2) {
                homeBgIsRandom = Integer.parseInt(parts[0].trim()) != 0;
                homeBgLastSlot = Math.max(1, Integer.parseInt(parts[1].trim()));
            }
        }
        String hs = extractBracketContent(json, "homeBgSlots", '[', ']');
        if (hs != null && !hs.isEmpty()) {
            int pos = 0;
            while (pos < hs.length()) {
                int lb = hs.indexOf('[', pos);
                if (lb < 0) break;
                int rb = hs.indexOf(']', lb);
                if (rb < 0) break;
                String[] p = hs.substring(lb + 1, rb).split(",");
                if (p.length >= 9) {
                    int s = Integer.parseInt(p[0].trim());
                    int t = Integer.parseInt(p[1].trim());
                    long bg = Long.parseLong(p[2].trim());
                    long c1v = Long.parseLong(p[3].trim());
                    long c2v = Long.parseLong(p[4].trim());
                    long mv = Long.parseLong(p[5].trim());
                    long sv = Long.parseLong(p[6].trim());
                    boolean ad = Integer.parseInt(p[7].trim()) != 0;
                    long iv = Long.parseLong(p[8].trim());
                    homeBgSlots.put(s, new HomeBgSlot(
                        s, t, bg,
                        c1v > 0 ? c1v : null, null,
                        c2v > 0 ? c2v : null, null,
                        mv > 0 ? mv : null,
                        sv > 0 ? sv : null,
                        ad,
                        iv > 0 ? iv : null
                    ));
                }
                pos = rb + 1;
            }
        }
    }

    private void parsePartyCharactersSection(String json) {
        String body = extractBracketContent(json, "partyChars", '{', '}');
        if (body == null || body.isEmpty()) return;
        int pos = 0;
        while (pos < body.length()) {
            int q1 = body.indexOf('"', pos);
            if (q1 < 0) break;
            int q2 = body.indexOf('"', q1 + 1);
            int lb = body.indexOf('[', q2);
            int rb = body.indexOf(']', lb);
            if (q2 < 0 || lb < 0 || rb < 0) break;
            long partyId = Long.parseLong(body.substring(q1 + 1, q2));
            Map<Integer, Long> slots = new TreeMap<>();
            String[] parts = body.substring(lb + 1, rb).split(",");
            for (int i = 0; i < parts.length; i++) {
                String tok = parts[i].trim();
                if (!tok.isEmpty()) {
                    long cid = Long.parseLong(tok);
                    if (cid > 0) slots.put(i + 1, cid);
                }
            }
            if (!slots.isEmpty()) partyCharacters.put(partyId, slots);
            pos = rb + 1;
        }
    }

    public synchronized List<CharEntry> getPartyCharacters(long partyId) {
        Map<Integer, Long> slots = partyCharacters.get(partyId);
        List<CharEntry> result = new ArrayList<>();
        if (slots != null && !slots.isEmpty()) {
            for (Long cid : slots.values()) {
                for (CharEntry c : characters) {
                    if (c.id == cid) { result.add(c); break; }
                }
            }
        }
        if (result.isEmpty()) {
            int n = Math.min(5, characters.size());
            for (int i = 0; i < n; i++) result.add(characters.get(i));
        }
        return result;
    }

    private synchronized void persistState() {
        if (saveFile == null) return;
        File parent = saveFile.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(parent, saveFile.getName() + "." + UUID.randomUUID() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            StringBuilder sb = new StringBuilder(1024);
            sb.append("{\"readEpisodes\":[");
            appendLongs(sb, readEpisodeIds);
            sb.append("],\"sceneBranches\":{");
            appendLongMap(sb, sceneBranchSelections);
            sb.append("},\"exchangeCounts\":{");
            appendIntMap(sb, exchangeCounts);
            sb.append("},\"shopBoughtCounts\":{");
            appendIntMap(sb, shopBoughtCounts);
            sb.append("},\"viewedShopProducts\":[");
            appendLongs(sb, viewedShopProducts);
            sb.append("],\"gachaWishes\":{");
            boolean firstW = true;
            for (Map.Entry<Long, long[]> e : gachaWishes.entrySet()) {
                if (!firstW) sb.append(',');
                sb.append('"').append(e.getKey()).append("\":[");
                long[] w = e.getValue();
                for (int i = 0; i < w.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(w[i]);
                }
                sb.append(']');
                firstW = false;
            }
            sb.append("},\"charProgress\":{");
            boolean firstP = true;
            for (Map.Entry<Long, CharProgress> e : new TreeMap<>(charProgressById).entrySet()) {
                if (!firstP) sb.append(',');
                CharProgress p = e.getValue();
                sb.append('"').append(e.getKey()).append("\":[")
                    .append(p.level).append(',').append(p.rarity).append(',')
                    .append(p.affectionLevel).append(',').append(p.affectionLevelPoint).append(',')
                    .append(p.operatingSystemLevel).append(',').append(p.combatPower).append(']');
                firstP = false;
            }
            sb.append("},\"skillLevels\":{");
            appendIntMap(sb, skillLevelByMasterId);
            sb.append("},\"actuatorLevels\":{");
            appendIntMap(sb, actuatorLevelByMasterId);
            sb.append("},\"levelLink\":[")
                .append(levelLinkMaxSlot).append(',').append(levelLinkMaxLevel).append(',')
                .append(levelLinkUpperLevel).append(',').append(levelLinkLocked ? 1 : 0)
                .append("],\"levelLinkSlots\":{");
            boolean firstS = true;
            for (Map.Entry<Integer, Long> e : levelLinkSlots.entrySet()) {
                if (!firstS) sb.append(',');
                sb.append('"').append(e.getKey()).append("\":").append(e.getValue());
                firstS = false;
            }
            sb.append("},\"moduleProgress\":{");
            boolean firstM = true;
            for (ModuleEntry m : modules) {
                if (m.tier == 1 && m.level == 1) continue;
                if (!firstM) sb.append(',');
                sb.append('"').append(m.id).append("\":[").append(m.tier).append(',').append(m.level).append(']');
                firstM = false;
            }
            sb.append("},\"moduleGears\":[");
            boolean firstG = true;
            for (ModuleGearEntry g : moduleGears) {
                if (!firstG) sb.append(',');
                sb.append('[').append(g.id).append(',').append(g.moduleId).append(',')
                    .append(g.order).append(',').append(g.isLocked ? 1 : 0).append(',')
                    .append(g.effectMasterId).append(',').append(g.itemMasterId).append(']');
                firstG = false;
            }
            sb.append("],\"locations\":{");
            boolean firstL = true;
            for (Map.Entry<Long, Integer> e : savedLocationSeqs.entrySet()) {
                if (!firstL) sb.append(',');
                sb.append('"').append(e.getKey()).append("\":").append(e.getValue());
                firstL = false;
            }
            sb.append("},\"partyChars\":{");
            boolean firstPc = true;
            for (Map.Entry<Long, Map<Integer, Long>> e : new TreeMap<>(partyCharacters).entrySet()) {
                if (!firstPc) sb.append(',');
                sb.append('"').append(e.getKey()).append("\":[");
                Map<Integer, Long> slots = e.getValue();
                for (int slotPos = 1; slotPos <= 6; slotPos++) {
                    if (slotPos > 1) sb.append(',');
                    Long cid = slots.get(slotPos);
                    sb.append(cid != null ? cid : 0L);
                }
                sb.append(']');
                firstPc = false;
            }
            sb.append("},\"homeSoundtrack\":[").append(homeSoundtrackId).append(',')
                .append(homeSoundtrackIsRandom ? 1 : 0).append(",[");
            for (int i = 0; i < homeSoundtrackRandomIds.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(homeSoundtrackRandomIds[i]);
            }
            sb.append("]],\"homeBgCfg\":[").append(homeBgIsRandom ? 1 : 0).append(',').append(homeBgLastSlot)
                .append("],\"homeBgSlots\":[");
            boolean firstHs = true;
            for (HomeBgSlot hs : homeBgSlots.values()) {
                if (!firstHs) sb.append(',');
                sb.append('[').append(hs.slot).append(',').append(hs.type).append(',').append(hs.bgId).append(',')
                    .append(hs.c1 != null ? hs.c1 : 0L).append(',')
                    .append(hs.c2 != null ? hs.c2 : 0L).append(',')
                    .append(hs.mem != null ? hs.mem : 0L).append(',')
                    .append(hs.scen != null ? hs.scen : 0L).append(',')
                    .append(hs.isAdult ? 1 : 0).append(',')
                    .append(hs.illust != null ? hs.illust : 0L).append(']');
                firstHs = false;
            }
            sb.append("],\"finishedTalks\":[");
            appendLongs(sb, finishedTalkIds);
            sb.append("],\"snsBranches\":{");
            appendLongMap(sb, snsBranchSelections);
            sb.append("},\"manualEpisodeProgress\":").append(manualEpisodeProgress).append("}");
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            fos.flush();
        } catch (IOException ignored) {
            tmp.delete();
            return;
        }
        try {
            java.nio.file.Files.move(
                tmp.toPath(),
                saveFile.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE
            );
        } catch (IOException e) {
            try {
                java.nio.file.Files.move(
                    tmp.toPath(),
                    saveFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                );
            } catch (IOException ignored) {
                tmp.delete();
            }
        }
    }

    /**
     * Fail-closed shape check for a private_save.json snapshot: a JSON object
     * carrying the sections persistState() always writes. Anything else
     * (missing, empty, truncated, foreign file) is rejected.
     */
    public static boolean isValidSaveSnapshot(byte[] bytes) {
        if (bytes == null || bytes.length < 2) return false;
        String text = new String(bytes, StandardCharsets.UTF_8).trim();
        return text.startsWith("{") && text.endsWith("}")
            && text.contains("\"readEpisodes\":")
            && text.contains("\"sceneBranches\":");
    }

    /**
     * Returns a validated snapshot of the current save for backup export, or
     * null when there is no save file or the snapshot fails validation.
     * Persists first so the snapshot includes the latest in-memory progress;
     * persistState() replaces the file atomically, so the read below always
     * sees one complete generation. Never modifies progress.
     */
    public synchronized byte[] exportSaveSnapshot() {
        if (saveFile == null) return null;
        persistState();
        try (FileInputStream fis = new FileInputStream(saveFile)) {
            byte[] bytes = MsgPack.readAllBytes(fis);
            return isValidSaveSnapshot(bytes) ? bytes : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void appendLongs(StringBuilder sb, Set<Long> set) {
        boolean first = true;
        for (Long id : set) {
            if (!first) sb.append(',');
            sb.append(id);
            first = false;
        }
    }

    private static void appendLongMap(StringBuilder sb, Map<Long, Long> map) {
        boolean first = true;
        for (Map.Entry<Long, Long> e : map.entrySet()) {
            if (!first) sb.append(',');
            sb.append('"').append(e.getKey()).append("\":").append(e.getValue());
            first = false;
        }
    }

    private static void appendIntMap(StringBuilder sb, Map<Long, Integer> map) {
        boolean first = true;
        for (Map.Entry<Long, Integer> e : map.entrySet()) {
            if (!first) sb.append(',');
            sb.append('"').append(e.getKey()).append("\":").append(e.getValue());
            first = false;
        }
    }

    public synchronized long getFirstCharMasterIdOrDefault() {
        return characters.isEmpty() ? 100201L : characters.get(0).masterId;
    }

    public synchronized List<Object[]> getUserDataObjects() {
        List<Object[]> objects = new ArrayList<>(characters.size() + episodeIds.size() + 256);
        MsgPack.DateTimeOffsetUtc now = MsgPack.DateTimeOffsetUtc.now();
        long firstCharId = getFirstCharMasterIdOrDefault();

        // User (tag 0): 13 fields
        addTagged(objects, 0,
            USER_ID, USER_NAME, USER_COMMENT, playerRank, 0, VIP_RANK,
            null, null, USER_CODE, true, 0L, false, WORLD_MASTER_ID);

        // Currency (tag 26)
        addTagged(objects, 26, USER_ID, money, FREE_GEM);

        // Characters (tag 40) & default costume map
        Map<Long, Long> defaultCostumeByBase = new HashMap<>();
        for (CharEntry ch : characters) {
            CharProgress p = progressOf(ch);
            addTagged(objects, 40,
                ch.id, ch.masterId, p.rarity, p.level, p.affectionLevel,
                (long) p.affectionLevelPoint, p.operatingSystemLevel, (long) p.combatPower,
                null, null);
            if (ch.baseId > 0 && !defaultCostumeByBase.containsKey(ch.baseId)) {
                defaultCostumeByBase.put(ch.baseId, ch.masterId);
            }
        }

        // CharacterBase (tag 119)
        for (Long baseId : characterBaseIds) {
            Long costume = defaultCostumeByBase.get(baseId);
            addTagged(objects, 119, baseId, baseId, costume, null);
        }

        // Episodes (tag 7)
        for (Long epId : episodeIds) {
            addTagged(objects, 7, epId, epId, readEpisodeIds.contains(epId));
        }

        // CharacterSkill (tag 55)
        long skIdx = 100001L;
        for (SkillEntry sk : skills) {
            addTagged(objects, 55, skIdx++, sk.charMasterId, sk.id,
                skillLevelByMasterId.getOrDefault(sk.id, 5));
        }

        // Location (tag 75)
        for (Map.Entry<Long, Integer> loc : locationMaxSeq.entrySet()) {
            addTagged(objects, 75, loc.getKey(), loc.getKey(), loc.getValue(), loc.getValue(), now, 0);
        }

        // Memory (tag 38) — stamp ReceivedAt so [Available] sorts before [Missing]
        MsgPack.DateTimeOffsetUtc availAt = new MsgPack.DateTimeOffsetUtc(now.epochSeconds - 86400L, 0);
        MsgPack.DateTimeOffsetUtc missingAt = new MsgPack.DateTimeOffsetUtc(now.epochSeconds - 1000L * 86400L, 0);
        for (Long memId : memoryIds) {
            Boolean avail = memoryAvailableById.get(memId);
            MsgPack.DateTimeOffsetUtc stamp = (avail == null || avail) ? availAt : missingAt;
            addTagged(objects, 38, memId, memId, stamp);
        }

        // Parties (tag 68), PartyCharacters (tag 69), PartyMemories (tag 70) — all 26 slots
        List<int[]> partySlots = new ArrayList<>();
        partySlots.add(new int[] { 1, 1 });
        for (int o = 2; o <= 11; o++) partySlots.add(new int[] { 2, o });
        for (int pt : new int[] { 3, 4, 5, 6, 7, 8, 9, 10, 12, 13, 14, 15, 16, 17, 18 }) {
            partySlots.add(new int[] { pt, 1 });
        }
        long partyIdBase = 100001L;
        long partyCharSeq = 200001L;
        long partyMemSeq = 300001L;
        int defaultCharCount = Math.min(5, characters.size());
        int defaultMemCount = Math.min(2, memoryIds.size());
        for (int i = 0; i < partySlots.size(); i++) {
            long pid = partyIdBase + i;
            int[] slot = partySlots.get(i);
            addTagged(objects, 68, pid, slot[0], slot[1], "");
            Map<Integer, Long> savedSlots = partyCharacters.get(pid);
            for (int pos = 1; pos <= 6; pos++) {
                Long cid;
                if (savedSlots != null && !savedSlots.isEmpty()) {
                    cid = savedSlots.get(pos);
                } else {
                    cid = pos <= defaultCharCount ? characters.get(pos - 1).id : null;
                }
                addTagged(objects, 69, partyCharSeq++, pid, pos, null, cid, null);
                Long mid = pos <= defaultMemCount ? memoryIds.get(pos - 1) : null;
                addTagged(objects, 70, partyMemSeq++, pid, pos, mid);
            }
        }

        // UserThumbnail (tag 1)
        addTagged(objects, 1, USER_ID, 8L, null, 10001L, null);

        // HomeBackground (tag 20)
        List<Long> bgList = homeBackgroundIds.isEmpty() ? Collections.singletonList(1L) : homeBackgroundIds;
        for (Long bgId : bgList) addTagged(objects, 20, 10000L + bgId, bgId);

        // HomeSoundtrack (tag 22)
        List<Long> bgmList = homeSoundtrackIds.isEmpty() ? Collections.singletonList(2L) : homeSoundtrackIds;
        for (Long bgmId : bgmList) addTagged(objects, 22, 10000L + bgmId, bgmId);

        // UnlockFunction (tag 232) & UnlockFunctionTutorial (tag 269)
        for (Long ufId : unlockFunctionIds) {
            addTagged(objects, 232, ufId, ufId, 2);
            addTagged(objects, 269, 10000L + ufId, ufId);
        }
        if (unlockFunctionIds.isEmpty()) {
            addTagged(objects, 269, 10001L, 1L);
            addTagged(objects, 269, 10003L, 3L);
        }

        // EventGroup (tag 280) & ChapterActivate (tag 297)
        for (Long egId : eventGroupIds) addTagged(objects, 280, egId, egId, true);
        for (Long caId : chapterActivateIds) addTagged(objects, 297, caId, caId);

        // HomeBackgroundConfigurationSlot (tag 3, 10 slots)
        for (int s = 1; s <= 10; s++) {
            HomeBgSlot hs = homeBgSlots.get(s);
            if (hs != null) {
                addTagged(objects, 3, 10010L + hs.slot, hs.slot, hs.type, hs.bgId,
                    hs.c1, hs.j1, hs.c2, hs.j2, hs.mem, hs.scen, hs.isAdult, hs.illust);
            } else {
                addTagged(objects, 3, 10010L + s, s, 1, 1L, firstCharId, null, null, null, null, null, s <= 5, null);
            }
        }

        // HomeSoundtrackConfiguration (tag 4), ThumbnailFrame (tag 24), HomeBackgroundConfiguration (tag 190), Simulation (tag 85)
        addTagged(objects, 4, USER_ID, homeSoundtrackId, homeSoundtrackIsRandom);
        addTagged(objects, 24, 13505L, 8);
        addTagged(objects, 190, USER_ID, homeBgIsRandom, homeBgLastSlot);
        addTagged(objects, 85, USER_ID, 1);

        // LevelLink (tag 60), LevelLinkSlot (tag 62), LevelLinkSyncLevel (tag 140)
        addTagged(objects, 60, USER_ID, levelLinkMaxSlot, levelLinkMaxLevel, levelLinkUpperLevel, levelLinkLocked);
        for (Map.Entry<Integer, Long> slot : levelLinkSlots.entrySet()) {
            int position = slot.getKey();
            long charMasterId = slot.getValue();
            addTagged(objects, 62, 200000L + position, USER_ID, charMasterId, null, position);
            addTagged(objects, 140, 210000L + position, charMasterId, getCharacterLevel(charMasterId));
        }
        if (levelLinkSlots.isEmpty()) {
            // Keep LevelLinkSyncLevel (tag 140) non-empty so Unity's GetLevelLinkData() doesn't throw.
            int syncCount = Math.min(5, characters.size());
            for (int i = 0; i < syncCount; i++) {
                CharEntry top = characters.get(i);
                addTagged(objects, 140, 210001L + i, top.masterId, getCharacterLevel(top.masterId));
            }
        }

        // SerialCodeStatus (tag 267), Account (tag 272), Tutorial (tag 146), VipRank (tag 181)
        addTagged(objects, 267, USER_ID, null);
        addTagged(objects, 272, USER_ID, 5, 1, true, null, false);
        addTagged(objects, 146, USER_ID, new int[] { -1, -1, -1, -1, -1, -1, -1, -1 });
        addTagged(objects, 181, USER_ID, VIP_RANK, 0, now, null);

        // MiningMinute (tag 45), Mining (tag 230)
        addTagged(objects, 45, USER_ID, 29, now);
        addTagged(objects, 230, USER_ID, 1L, 29, 2, 1, 8L);

        // Items (tag 18)
        if (items.isEmpty()) {
            for (long defId : new long[] { 10001L, 10002L, 10003L }) {
                addTagged(objects, 18, defId, defId, 999_999_999_999L, 999_999_999_999L);
            }
        } else {
            for (long[] it : items) {
                addTagged(objects, 18, it[0], it[0], it[1], it[1]);
            }
        }

        // Mazes (tag 192)
        for (Long mzId : mazeIds) {
            addTagged(objects, 192, mzId, mzId, null, true, 0);
        }

        // Tactic (tag 167), TacticCycleQuest (tag 176), TacticDayResult (tag 168)
        long tId = tacticIds.isEmpty() ? 15L : tacticIds.get(tacticIds.size() - 1);
        addTagged(objects, 167, USER_ID, tId, 1, 1);
        List<Integer> tcGroups = tacticCycleGroups.isEmpty()
            ? java.util.Arrays.asList(1, 2, 4)
            : tacticCycleGroups;
        long tcSeq = 900001L;
        for (int grp : tcGroups) {
            addTagged(objects, 176, tcSeq++, tId, grp, grp == 1 ? 1 : 0);
        }
        addTagged(objects, 168, USER_ID, now, 1);

        // SpotAreaOpen (tag 202), SpotMeeting (tag 203), SpotDaily (tag 204), SpotCharacter (tag 206)
        for (Long saId : spotAreaIds) addTagged(objects, 202, saId, saId, true);
        int smCount = Math.min(3, characters.size());
        long[] smIds = new long[smCount];
        for (int i = 0; i < smCount; i++) smIds[i] = characters.get(i).masterId;
        addTagged(objects, 203, USER_ID, smIds);
        int sdCount = Math.min(5, spotCharIds.size());
        long[] sdIds = new long[sdCount];
        for (int i = 0; i < sdCount; i++) sdIds[i] = spotCharIds.get(i);
        addTagged(objects, 204, USER_ID, 0, sdIds);
        for (Long scId : spotCharIds) addTagged(objects, 206, scId, scId, now);

        // ---- Tier 2 Additional Unlocked Tags ----
        // SceneBranch (tag 11)
        long sbSeq = 17_000_000L;
        for (Map.Entry<Long, Long> e : sceneBranchSelections.entrySet()) {
            addTagged(objects, 11, sbSeq++, e.getKey(), e.getValue());
        }
        // Trophy (tag 23)
        List<Long> trList = trophyIds.isEmpty() ? Collections.singletonList(10011L) : trophyIds;
        for (Long id : trList) addTagged(objects, 23, 1900000L + id, id, false);
        // Actuator (tag 33)
        if (actuatorIds.isEmpty()) {
            for (long id = 1; id <= 9; id++) {
                addTagged(objects, 33, 40000L + id, id, actuatorLevelByMasterId.getOrDefault(id, 1));
            }
        } else {
            for (Long id : actuatorIds) {
                addTagged(objects, 33, 40000L + id, id, actuatorLevelByMasterId.getOrDefault(id, 1));
            }
        }
        // Volunteer (tag 36)
        long vSeq = 2700001L;
        if (volunteerIds.isEmpty()) {
            for (long id = 1001; id <= 1005; id++) addTagged(objects, 36, vSeq++, id, 0, null, null, null, null);
        } else {
            for (Long id : volunteerIds) addTagged(objects, 36, vSeq++, id, 0, null, null, null, null);
        }
        // MiningBonus (tag 47)
        if (miningBonusIds.isEmpty()) {
            addTagged(objects, 47, 50001L, 1L, 1, 0.0f, 0.1f);
        } else {
            for (long[] mb : miningBonusIds) addTagged(objects, 47, 50000L + mb[0], mb[0], 1, 0.0f, Float.intBitsToFloat((int) mb[1]));
        }
        // ExchangeThing (tag 81)
        if (exchangeThings.isEmpty()) {
            addTagged(objects, 81, 310001L, 1000L, 10001L, exchangeCounts.getOrDefault(10001L, 0));
        } else {
            for (long[] et : exchangeThings) addTagged(objects, 81, 300000L + et[0], et[1], et[0], exchangeCounts.getOrDefault(et[0], 0));
        }
        // Mission (tag 101) & MissionPoint (tag 102)
        if (missions.isEmpty()) {
            addTagged(objects, 101, 600001L, 100001L, 1000011L, 0, 0, 0, false, false, 1);
        } else {
            for (long[] m : missions) addTagged(objects, 101, 500000L + m[0], m[0], m[2], 0, 0, 0, false, false, (int) m[1]);
        }
        if (missionPointIds.isEmpty()) {
            addTagged(objects, 102, 600001L, 1L, 0);
            addTagged(objects, 102, 600002L, 2L, 0);
        } else {
            for (Long id : missionPointIds) addTagged(objects, 102, 600000L + id, id, 0);
        }
        // LoginBonus (tag 117) & LoginBonusCollection (tag 118)
        List<Long> lbList = loginBonusIds.isEmpty() ? java.util.Arrays.asList(1015L, 3002L) : loginBonusIds;
        for (Long id : lbList) {
            addTagged(objects, 117, 800000L + id, id, 1, 1, new int[0], false, null);
            addTagged(objects, 118, 810000L + id, id, 0, 0);
        }
        // GachaStep (tag 124), GachaWish (tag 125), Gacha (tag 207)
        List<Long> gList = gachaIds.isEmpty() ? java.util.Arrays.asList(1L, 2L, 5L, 60001L) : gachaIds;
        for (Long id : gList) {
            addTagged(objects, 124, id, id, 0);
            long[] w = gachaWishes.get(id);
            if (w == null) {
                w = new long[18];
                for (int i = 0; i < 18 && i < characters.size(); i++) w[i] = characters.get(i).masterId;
            }
            Object[] wishRow = new Object[21];
            wishRow[0] = 400000L + id;
            wishRow[1] = id;
            wishRow[2] = true;
            for (int i = 0; i < 18; i++) wishRow[3 + i] = w[i] > 0 ? w[i] : null;
            objects.add(new Object[] { 125, wishRow });
        }
        long firstDetail = gachaDetailIds.isEmpty() ? 13L : gachaDetailIds.get(0);
        addTagged(objects, 207, 1L, firstDetail, now);
        // MazeBonus (tag 133) & MazeMission (tag 151)
        if (mazeBonusIds.isEmpty()) {
            addTagged(objects, 133, 100001L, 1L, 1, 0.0f, null, 1.0f);
        } else {
            for (long[] mb : mazeBonusIds) addTagged(objects, 133, 100000L + mb[0], mb[0], 1, 0.0f, null, Float.intBitsToFloat((int) mb[1]));
        }
        if (mazeMissionIds.isEmpty()) {
            addTagged(objects, 151, 190001L, 10001L, 100);
        } else {
            for (Long id : mazeMissionIds) addTagged(objects, 151, 180000L + id, id, 100);
        }
        // ShopProduct (tag 162), ViewedShopProduct (tag 182), RegistrationLimitedShopProduct (tag 283)
        MsgPack.DateTimeOffsetUtc epoch = MsgPack.DateTimeOffsetUtc.unixEpoch();
        MsgPack.DateTimeOffsetUtc yesterday = new MsgPack.DateTimeOffsetUtc(now.epochSeconds - 86400L, 0);
        MsgPack.DateTimeOffsetUtc nextMonth = new MsgPack.DateTimeOffsetUtc(now.epochSeconds + 30L * 86400L, 0);
        if (shopProducts.isEmpty()) {
            for (long[] def : new long[][] { {13,4},{20,5},{25,6},{43,2},{63,12} }) {
                addTagged(objects, 162, 100000L + def[0], def[0], epoch, shopBoughtCounts.getOrDefault(def[0], 0));
                if (def[1] == 12) addTagged(objects, 283, 200000L + def[0], def[0], yesterday, nextMonth);
            }
        } else {
            for (long[] sp : shopProducts) {
                addTagged(objects, 162, 100000L + sp[0], sp[0], epoch, shopBoughtCounts.getOrDefault(sp[0], 0));
                if (sp[1] == 12) addTagged(objects, 283, 200000L + sp[0], sp[0], yesterday, nextMonth);
            }
        }
        for (Long vid : viewedShopProducts) addTagged(objects, 182, 10000L + vid, vid);
        // Flash (tag 180)
        long flId = flashIds.isEmpty() ? 1003L : flashIds.get(0);
        addTagged(objects, 180, 68000L + flId, flId, new MsgPack.DateTimeOffsetUtc(now.epochSeconds + 86400L, 0));
        // TypeEquipment (tag 196)
        List<Long> teList = typeEquipIds.isEmpty() ? Collections.singletonList(11L) : typeEquipIds;
        for (Long id : teList) addTagged(objects, 196, 120000L + id, id, 1, 0.0f, 0, 0, 0);
        // GradualMissionGroup (tag 239)
        List<Long> gmList = gradualMissionGroupIds.isEmpty() ? Collections.singletonList(1L) : gradualMissionGroupIds;
        for (Long id : gmList) addTagged(objects, 239, 700000L + id, id, yesterday, null, false);
        // SdCharacter (tag 295)
        List<Long> sdList = sdCharIds.isEmpty() ? java.util.Arrays.asList(1L, 2L) : sdCharIds;
        for (Long id : sdList) addTagged(objects, 295, 790000L + id, id, false);
        // Module (tag 225) & ModuleGear (tag 226)
        for (ModuleEntry m : modules) {
            addTagged(objects, 225, m.id, m.charId, m.moduleMasterId, m.tier, m.level);
        }
        for (ModuleGearEntry g : moduleGears) {
            addTagged(objects, 226, g.id, g.moduleId, g.order, g.isLocked, g.effectMasterId, g.itemMasterId);
        }

        // Smart Device: Talk (tag 96), SnsTimeline (tag 93), SnsPostBranchSelection (tag 92)
        for (Long tkId : talkIds) {
            addTagged(objects, 96, tkId, tkId, finishedTalkIds.contains(tkId));
        }
        for (Map.Entry<Long, Integer> tl : snsTimelineMaxSeq.entrySet()) {
            addTagged(objects, 93, tl.getKey(), tl.getKey(), tl.getValue(), true);
        }
        for (Map.Entry<Long, Long> sb : snsBranchSelections.entrySet()) {
            addTagged(objects, 92, sb.getKey(), sb.getKey(), sb.getValue());
        }

        return objects;
    }

    private void filterSnsByValidCharacters() {
        Set<Long> seenTalk = new LinkedHashSet<>();
        for (long[] t : rawTalks) {
            if (!validCharMasterIds.isEmpty() && t[1] > 0 && !validCharMasterIds.contains(t[1])) continue;
            if (seenTalk.add(t[0])) talkIds.add(t[0]);
        }
        for (long[] tl : rawSnsTimelines) {
            if (!validCharMasterIds.isEmpty() && tl[1] > 0 && !validCharMasterIds.contains(tl[1])) continue;
            int seq = snsMaxSeqByTimeline.getOrDefault(tl[0], 1);
            snsTimelineMaxSeq.put(tl[0], Math.max(1, seq));
        }
    }

    public synchronized Object[] markTalkFinished(long talkMasterId) {
        finishedTalkIds.add(talkMasterId);
        persistState();
        return new Object[] { 96, new Object[] { talkMasterId, talkMasterId, true } };
    }

    public synchronized Object[] markSnsTimelineRead(long timelineMasterId) {
        int seq = snsTimelineMaxSeq.getOrDefault(timelineMasterId, 1);
        snsTimelineMaxSeq.put(timelineMasterId, seq);
        persistState();
        return new Object[] { 93, new Object[] { timelineMasterId, timelineMasterId, seq, true } };
    }

    public synchronized Object[] setSnsBranchSelection(long branchId, long selectionId) {
        snsBranchSelections.put(branchId, selectionId);
        persistState();
        return new Object[] { 92, new Object[] { branchId, branchId, selectionId } };
    }

    // ---- Tier 2 Mutation Helpers ----
    public synchronized void addMoney(long delta) { money += delta; }
    public synchronized int getGachaRollCount(long detailId) { return gachaRollCounts.getOrDefault(detailId, 10); }
    public synchronized void recordGachaRoll(long detailId) { gachaRollCount++; }

    public synchronized Object[] setSceneBranch(long sceneId, long branchMasterId, long selectionId) {
        sceneBranchSelections.put(branchMasterId, selectionId);
        persistState();
        return new Object[] { 11, new Object[] { 17_000_000L + branchMasterId, branchMasterId, selectionId } };
    }

    public synchronized void resetSceneBranches(Long branchMasterId) {
        if (branchMasterId == null) sceneBranchSelections.clear();
        else sceneBranchSelections.remove(branchMasterId);
        persistState();
    }

    public synchronized Object[] setGachaWish(long gachaId, long[] wishes) {
        gachaWishes.put(gachaId, wishes);
        persistState();
        Object[] row = new Object[21];
        row[0] = 400000L + gachaId;
        row[1] = gachaId;
        row[2] = true;
        for (int i = 0; i < 18; i++) row[3 + i] = (i < wishes.length && wishes[i] > 0) ? wishes[i] : null;
        return new Object[] { 125, row };
    }

    public synchronized ExchangeResult exchangeThing(long thingId, int qty) {
        ExchangeMaster m = exchangeMasterById.get(thingId);
        int rType = m != null ? m.rewardType : 1;
        long rId = m != null ? m.rewardId : 10001L;
        int rQty = m != null ? m.rewardQty : 1;
        long exId = m != null ? m.exchangeMasterId : 1000L;
        int newQty = exchangeCounts.getOrDefault(thingId, 0) + qty;
        exchangeCounts.put(thingId, newQty);
        persistState();
        Object[] tag81 = new Object[] { 81, new Object[] { 300000L + thingId, exId, thingId, newQty } };
        return new ExchangeResult(rType, rId, rQty, tag81);
    }

    public synchronized void purchaseShopProduct(long prodId) {
        shopBoughtCounts.put(prodId, shopBoughtCounts.getOrDefault(prodId, 0) + 1);
        persistState();
    }

    public synchronized void markShopProductViewed(long prodId) {
        viewedShopProducts.add(prodId);
        persistState();
    }

    public synchronized void consumeItem(long itemId, int qty) {
        consumeItemLocked(itemId, qty);
    }

    private void populateModules() {
        long nextModId = 200001L;
        for (CharEntry ch : characters) {
            List<Long> typeMods = modulesByType.get(ch.charType);
            if (typeMods == null || typeMods.isEmpty()) {
                if (ch.charType == 2) typeMods = java.util.Arrays.asList(21L, 22L, 23L);
                else if (ch.charType == 3) typeMods = java.util.Arrays.asList(31L, 32L, 33L);
                else typeMods = java.util.Arrays.asList(11L, 12L, 13L);
            }
            for (Long modMasterId : typeMods) {
                long id = nextModId++;
                int[] saved = savedModuleProgress.get(id);
                int tier = saved != null ? clampModuleTier(saved[0]) : 1;
                int level = saved != null ? clampModuleLevel(tier, saved[1]) : 1;
                ModuleEntry m = new ModuleEntry(id, ch.id, modMasterId, tier, level);
                modules.add(m);
                moduleById.put(id, m);
            }
        }
    }

    private void parseModuleProgressSection(String json) {
        String body = extractBracketContent(json, "moduleProgress", '{', '}');
        if (body == null || body.isEmpty()) return;
        int pos = 0;
        while (pos < body.length()) {
            int q1 = body.indexOf('"', pos);
            if (q1 < 0) break;
            int q2 = body.indexOf('"', q1 + 1);
            int lb = body.indexOf('[', q2);
            int rb = body.indexOf(']', lb);
            if (q2 < 0 || lb < 0 || rb < 0) break;
            long modId = Long.parseLong(body.substring(q1 + 1, q2));
            String[] parts = body.substring(lb + 1, rb).split(",");
            int tier = parts.length > 0 && !parts[0].trim().isEmpty() ? Integer.parseInt(parts[0].trim()) : 1;
            int level = parts.length > 1 && !parts[1].trim().isEmpty() ? Integer.parseInt(parts[1].trim()) : 1;
            savedModuleProgress.put(modId, new int[] { tier, level });
            pos = rb + 1;
        }
    }

    private void parseModuleGearsSection(String json) {
        String body = extractBracketContent(json, "moduleGears", '[', ']');
        if (body == null || body.isEmpty()) return;
        int pos = 0;
        while (pos < body.length()) {
            int lb = body.indexOf('[', pos);
            if (lb < 0) break;
            int rb = body.indexOf(']', lb);
            if (rb < 0) break;
            String[] parts = body.substring(lb + 1, rb).split(",");
            if (parts.length >= 6) {
                moduleGears.add(new ModuleGearEntry(
                    Long.parseLong(parts[0].trim()),
                    Long.parseLong(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()),
                    Integer.parseInt(parts[3].trim()) != 0,
                    Long.parseLong(parts[4].trim()),
                    Long.parseLong(parts[5].trim())
                ));
            }
            pos = rb + 1;
        }
    }

    private int clampModuleTier(int tier) {
        return Math.max(1, Math.min(tier, moduleMaxTier));
    }

    private int moduleLevelCap(int tier) {
        Integer cap = moduleLevelCapByTier.get(clampModuleTier(tier));
        return cap != null ? cap : (5 * clampModuleTier(tier) + 5);
    }

    private int clampModuleLevel(int tier, int level) {
        return Math.max(1, Math.min(level, moduleLevelCap(tier)));
    }

    public synchronized Object[] levelUpModule(long moduleId, Integer toLevel) {
        ModuleEntry m = moduleById.get(moduleId);
        if (m == null) return null;
        int target = toLevel != null
            ? Math.max(m.level, clampModuleLevel(m.tier, toLevel))
            : clampModuleLevel(m.tier, m.level + 1);
        m.level = target;
        persistState();
        return new Object[] { 225, new Object[] { m.id, m.charId, m.moduleMasterId, m.tier, m.level } };
    }

    public synchronized Object[] tierUpModule(long moduleId) {
        ModuleEntry m = moduleById.get(moduleId);
        if (m == null) return null;
        m.tier = clampModuleTier(m.tier + 1);
        persistState();
        return new Object[] { 225, new Object[] { m.id, m.charId, m.moduleMasterId, m.tier, m.level } };
    }

    public synchronized List<Object[]> rollModuleGears(long moduleId, long itemMasterId) {
        return rollModuleGears(moduleId, itemMasterId, null);
    }

    public synchronized List<Object[]> rollModuleGears(long moduleId, long itemMasterId, Set<Long> lockIds) {
        if (!moduleById.containsKey(moduleId)) return Collections.emptyList();
        Map<Integer, ModuleGearEntry> existingByOrder = new HashMap<>();
        for (ModuleGearEntry g : moduleGears) {
            if (g.moduleId == moduleId) {
                if (lockIds != null) {
                    g.isLocked = lockIds.contains(g.id) || lockIds.contains((long) g.order);
                }
                existingByOrder.put(g.order, g);
            }
        }
        List<PendingGearRoll> pending = new ArrayList<>(3);
        List<Object[]> res = new ArrayList<>(3);
        for (int order = 1; order <= 3; order++) {
            ModuleGearEntry existing = existingByOrder.get(order);
            if (existing != null && existing.isLocked) {
                Object[] desc = describeGearEffect(existing.effectMasterId, order);
                pending.add(new PendingGearRoll(order, existing.effectMasterId, existing.itemMasterId, true));
                res.add(desc);
                continue;
            }
            long effId = moduleGearEffects.isEmpty()
                ? order
                : moduleGearEffects.get(gearRng.nextInt(moduleGearEffects.size())).effectId;
            pending.add(new PendingGearRoll(order, effId, itemMasterId, false));
            res.add(describeGearEffect(effId, order));
        }
        pendingGearRolls.put(moduleId, pending);
        return res;
    }

    private Object[] describeGearEffect(long effectMasterId, int order) {
        ModuleGearEffect eff = moduleGearEffectById.get(effectMasterId);
        if (eff != null) {
            ModuleGearMaster master = moduleGearMasters.get(eff.gearMasterId);
            String title = master != null ? master.title : ("Gear " + eff.gearMasterId);
            int effType = master != null ? master.effectType : 1;
            return new Object[] { order, title, effType, eff.effectValue, eff.rank };
        }
        if (order == 1) return new Object[] { 1, "ATK Boost", 1, 120.0f, 3 };
        if (order == 2) return new Object[] { 2, "CRIT Rate", 2, 4.5f, 3 };
        return new Object[] { 3, "HP Boost", 3, 450.0f, 2 };
    }

    public synchronized List<Object[]> acceptModuleGears(long moduleId) {
        if (!moduleById.containsKey(moduleId)) {
            pendingGearRolls.remove(moduleId);
            return Collections.emptyList();
        }
        List<PendingGearRoll> pending = pendingGearRolls.remove(moduleId);
        if (pending == null || pending.isEmpty()) return Collections.emptyList();
        long nextId = 300001L;
        for (ModuleGearEntry g : moduleGears) {
            if (g.id >= nextId) nextId = g.id + 1L;
        }
        List<Object[]> out = new ArrayList<>(pending.size());
        for (PendingGearRoll roll : pending) {
            ModuleGearEntry found = null;
            for (ModuleGearEntry g : moduleGears) {
                if (g.moduleId == moduleId && g.order == roll.order) { found = g; break; }
            }
            if (found != null) {
                found.isLocked = roll.isLocked;
                found.effectMasterId = roll.effectMasterId;
                found.itemMasterId = roll.itemMasterId;
            } else {
                found = new ModuleGearEntry(nextId++, moduleId, roll.order, roll.isLocked, roll.effectMasterId, roll.itemMasterId);
                moduleGears.add(found);
            }
            out.add(new Object[] { 226, new Object[] {
                found.id, found.moduleId, found.order, found.isLocked, found.effectMasterId, found.itemMasterId
            }});
        }
        persistState();
        return out;
    }

    // ---- Character progression (level / rarity / skill / OS / present / LevelLink) ----
    // Semantics mirror the PC GardenSandbox ProgressionEndpoints reference:
    // defaults Lv100, affection 20, OS 10, combat power 50000; rarity cap 14.

    public synchronized CharEntry findCharacter(long charId) {
        for (CharEntry ch : characters) {
            if (ch.id == charId || ch.masterId == charId) return ch;
        }
        return null;
    }

    private CharProgress progressOf(CharEntry ch) {
        return charProgressById.computeIfAbsent(ch.id, id -> new CharProgress(ch.rarity));
    }

    public synchronized int getCharacterLevel(long charId) {
        CharEntry ch = findCharacter(charId);
        return ch == null ? 100 : progressOf(ch).level;
    }

    public synchronized int getCharacterCombatPower(long charId) {
        CharEntry ch = findCharacter(charId);
        return ch == null ? 50000 : progressOf(ch).combatPower;
    }

    public synchronized Object[] buildCharacterTag40(long charId) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return null;
        CharProgress p = progressOf(ch);
        return new Object[] { 40, new Object[] {
            ch.id, ch.masterId, p.rarity, p.level, p.affectionLevel,
            (long) p.affectionLevelPoint, p.operatingSystemLevel, (long) p.combatPower,
            null, null } };
    }

    private void applyCharacterLevel(CharEntry ch, int targetLevel) {
        CharProgress p = progressOf(ch);
        int clamped = Math.max(1, Math.min(500, targetLevel));
        int delta = Math.max(0, clamped - p.level);
        p.level = clamped;
        p.combatPower += delta * 150;
    }

    /** Returns the updated tag-40 row, or null for an unknown character. */
    public synchronized Object[] levelUpCharacter(long charId, int targetLevel) {
        List<Object[]> present = levelUpCharacterWithSync(charId, targetLevel);
        return present.isEmpty() ? null : present.get(0);
    }

    /** Returns tag-40 plus any tag-140 LevelLinkSyncLevel rows for this character. */
    public synchronized List<Object[]> levelUpCharacterWithSync(long charId, int targetLevel) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return Collections.emptyList();
        applyCharacterLevel(ch, targetLevel);
        persistState();
        List<Object[]> present = new ArrayList<>();
        present.add(buildCharacterTag40(ch.id));
        appendLevelLinkSyncRowsForChar(ch.masterId, present);
        return present;
    }

    /** Batch level up; each pair is [charId, targetLevel]. One persist for the batch. */
    public synchronized List<Object[]> levelUpCharacters(List<long[]> pairs) {
        List<Object[]> present = new ArrayList<>();
        boolean changed = false;
        for (long[] pair : pairs) {
            if (pair.length < 2) continue;
            CharEntry ch = findCharacter(pair[0]);
            if (ch == null) continue;
            applyCharacterLevel(ch, (int) pair[1]);
            present.add(buildCharacterTag40(ch.id));
            appendLevelLinkSyncRowsForChar(ch.masterId, present);
            changed = true;
        }
        if (changed) persistState();
        return present;
    }

    public synchronized Object[] activateCharacterRarity(long charId) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return null;
        CharProgress p = progressOf(ch);
        if (p.rarity < 14) {
            p.rarity += 1;
            p.combatPower += 500;
            persistState();
        }
        return buildCharacterTag40(ch.id);
    }

    public synchronized Object[] levelUpOperatingSystem(long charId) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return null;
        CharProgress p = progressOf(ch);
        p.operatingSystemLevel += 1;
        p.combatPower += 120;
        persistState();
        return buildCharacterTag40(ch.id);
    }

    public synchronized Object[] resetCharacterLevel(long charId) {
        DeltaResult res = resetCharacterLevelWithSync(charId);
        return res.present.isEmpty() ? null : res.present.get(0);
    }

    /** Resets level to 1 and removes the student from any LevelLink slot. */
    public synchronized DeltaResult resetCharacterLevelWithSync(long charId) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return new DeltaResult(Collections.emptyList(), Collections.emptyList());
        progressOf(ch).level = 1;
        List<Object[]> deleted = removeCharacterFromLevelLinkLocked(ch.masterId, -1);
        persistState();
        return new DeltaResult(Collections.singletonList(buildCharacterTag40(ch.id)), deleted);
    }

    /** Gifts are [itemMasterId, qty] pairs; affection mirrors the PC reference. */
    public synchronized Object[] presentToCharacter(long charId, List<long[]> gifts) {
        CharEntry ch = findCharacter(charId);
        if (ch == null) return null;
        int totalQty = 0;
        for (long[] gift : gifts) {
            if (gift.length < 1) continue;
            int qty = gift.length > 1 ? (int) gift[1] : 1;
            totalQty += Math.max(1, qty);
            consumeItemLocked(gift[0], qty);
        }
        CharProgress p = progressOf(ch);
        p.affectionLevel = Math.min(30, p.affectionLevel + Math.max(1, totalQty));
        p.affectionLevelPoint += Math.max(1, totalQty) * 100;
        persistState();
        return buildCharacterTag40(ch.id);
    }

    private void consumeItemLocked(long itemId, int qty) {
        if (qty <= 0) return;
        for (long[] it : items) {
            if (it[0] == itemId) {
                it[1] = Math.max(0L, it[1] - qty);
                return;
            }
        }
    }

    /** Returns the updated tag-55 row, or null when the skill is unknown. */
    public synchronized Object[] levelUpCharacterSkill(long charId, long skillMasterId) {
        CharEntry ch = findCharacter(charId);
        int skillIndex = -1;
        SkillEntry found = null;
        for (int i = 0; i < skills.size(); i++) {
            if (skills.get(i).id == skillMasterId) {
                skillIndex = i;
                found = skills.get(i);
                break;
            }
        }
        if (found == null && ch == null) return null;
        int next = skillLevelByMasterId.getOrDefault(skillMasterId, 5) + 1;
        skillLevelByMasterId.put(skillMasterId, next);
        persistState();
        long rowId = skillIndex >= 0 ? 100001L + skillIndex : 100001L + skills.size();
        long ownerMasterId = found != null ? found.charMasterId : ch.masterId;
        return new Object[] { 55, new Object[] { rowId, ownerMasterId, skillMasterId, next } };
    }

    /** Returns the updated tag-33 row. */
    public synchronized Object[] levelUpActuator(long actuatorMasterId) {
        int next = actuatorLevelByMasterId.getOrDefault(actuatorMasterId, 1) + 1;
        actuatorLevelByMasterId.put(actuatorMasterId, next);
        persistState();
        return new Object[] { 33, new Object[] { 40000L + actuatorMasterId, actuatorMasterId, next } };
    }

    public static final class DeltaResult {
        public final List<Object[]> present;
        public final List<Object[]> deleted;
        public DeltaResult(List<Object[]> present, List<Object[]> deleted) {
            this.present = present;
            this.deleted = deleted;
        }
    }

    private void appendLevelLinkSyncRowsForChar(long charMasterId, List<Object[]> out) {
        for (Map.Entry<Integer, Long> e : levelLinkSlots.entrySet()) {
            if (e.getValue() == charMasterId) {
                out.add(levelLinkSyncRow(e.getKey(), charMasterId));
            }
        }
    }

    private List<Object[]> removeCharacterFromLevelLinkLocked(long charMasterId, int keepPosition) {
        List<Object[]> deleted = new ArrayList<>();
        List<Integer> toRemove = new ArrayList<>();
        for (Map.Entry<Integer, Long> e : levelLinkSlots.entrySet()) {
            if (e.getValue() == charMasterId && e.getKey() != keepPosition) {
                toRemove.add(e.getKey());
            }
        }
        for (int oldPos : toRemove) {
            levelLinkSlots.remove(oldPos);
            deleted.add(new Object[] { "LevelLinkSlot", 200000L + oldPos });
        }
        return deleted;
    }

    private Object[] levelLinkStateRow() {
        return new Object[] { 60, new Object[] {
            USER_ID, levelLinkMaxSlot, levelLinkMaxLevel, levelLinkUpperLevel, levelLinkLocked } };
    }

    private Object[] levelLinkSlotRow(int position, long charMasterId) {
        return new Object[] { 62, new Object[] { 200000L + position, USER_ID, charMasterId, null, position } };
    }

    private Object[] levelLinkSyncRow(int position, long charMasterId) {
        return new Object[] { 140, new Object[] {
            210000L + position, charMasterId, getCharacterLevel(charMasterId) } };
    }

    public synchronized List<Object[]> openLevelLinkSlot(int position) {
        if (position < 1) return Collections.emptyList();
        levelLinkMaxSlot = Math.max(levelLinkMaxSlot, position);
        persistState();
        return Collections.singletonList(levelLinkStateRow());
    }

    public synchronized List<Object[]> unlockLevelLink() {
        levelLinkMaxLevel += 5;
        levelLinkUpperLevel += 5;
        levelLinkLocked = false;
        persistState();
        return Collections.singletonList(levelLinkStateRow());
    }

    public synchronized List<Object[]> lockLevelLink() {
        levelLinkLocked = true;
        persistState();
        return Collections.singletonList(levelLinkStateRow());
    }

    /** Empty list when the position or character is invalid (fail-closed). */
    public synchronized List<Object[]> setLevelLinkSlot(int position, long charId) {
        return setLevelLinkSlotWithDelta(position, charId).present;
    }

    /** Moves a student across slots and returns deleted deltas for any vacated slot. */
    public synchronized DeltaResult setLevelLinkSlotWithDelta(int position, long charId) {
        CharEntry ch = findCharacter(charId);
        if (position < 1 || ch == null) {
            return new DeltaResult(Collections.emptyList(), Collections.emptyList());
        }
        // A student occupies one slot; moving it emits deleted deltas for old positions.
        List<Object[]> deleted = removeCharacterFromLevelLinkLocked(ch.masterId, position);
        levelLinkSlots.put(position, ch.masterId);
        persistState();
        List<Object[]> present = new ArrayList<>(2);
        present.add(levelLinkSlotRow(position, ch.masterId));
        present.add(levelLinkSyncRow(position, ch.masterId));
        return new DeltaResult(present, deleted);
    }

    /** Returns the removed tag-62 row for the deleted delta, or null. */
    public synchronized Object[] removeLevelLinkSlot(int position) {
        Long removed = levelLinkSlots.remove(position);
        if (removed == null) return null;
        persistState();
        return levelLinkSlotRow(position, removed);
    }

    public synchronized List<Object[]> releaseLevelLinkCoolTime(int position) {
        Long charMasterId = levelLinkSlots.get(position);
        if (charMasterId == null) return Collections.emptyList();
        // Cool time is not tracked locally; the slot row already carries null.
        return Collections.singletonList(levelLinkSlotRow(position, charMasterId));
    }

    public synchronized List<RelicEntry> pickMazeRelics(int count) {
        List<RelicEntry> out = new ArrayList<>(count);
        if (mazeRelics.isEmpty()) {
            out.add(new RelicEntry(1L, "Tactical Core", "Increases ATK.", "10001", 3));
            out.add(new RelicEntry(2L, "Shield Matrix", "Increases DEF.", "10002", 3));
            out.add(new RelicEntry(3L, "Vital Cell", "Increases HP.", "10003", 2));
        } else {
            for (int i = 0; i < Math.min(count, mazeRelics.size()); i++) out.add(mazeRelics.get(i));
        }
        return out;
    }

    public synchronized String getMazeBgAsset(long mazeId) {
        return mazeBgAssets.getOrDefault(mazeId, "60020");
    }

    /**
     * Annotates EpisodeMaster (Tag 8, 400000..599999) titles with "[Available] " / "[Missing] ",
     * offsets Order (row[4]) so [Available] sorts first, records memory availability for Tag 38,
     * and returns Lz4BlockArray-encoded MessagePack [rows, masterVersion] matching Unity's format.
     */
    @SuppressWarnings("unchecked")
    public synchronized byte[] buildAnnotatedMasterData(Set<Long> bundledSceneIds) throws IOException {
        memoryAvailableById.clear();
        for (Object entry : masterRows) {
            if (!(entry instanceof List<?>)) continue;
            List<Object> pair = (List<Object>) entry;
            if (pair.size() < 2 || !(pair.get(0) instanceof Number) || !(pair.get(1) instanceof List<?>)) continue;
            if (((Number) pair.get(0)).intValue() != 8) continue; // EpisodeMaster
            List<Object> row = (List<Object>) pair.get(1);
            if (row.size() < 4) continue;
            long epId = asLong(row, 0, 0L);
            if (epId < 400_000L || epId >= 600_000L) continue;
            List<Long> epScenes = scenesByEpisode.get(epId);
            if (epScenes == null || epScenes.isEmpty()) continue;

            boolean allAvailable = true;
            for (Long scId : epScenes) {
                if (!bundledSceneIds.contains(scId)) {
                    allAvailable = false;
                    break;
                }
            }
            String prefix = allAvailable ? "[Available] " : "[Missing] ";
            String title = row.get(3) != null ? String.valueOf(row.get(3)) : "";
            int targetIdx = !title.trim().isEmpty() ? 3 : 2;
            String cur = row.get(targetIdx) != null ? String.valueOf(row.get(targetIdx)) : "";
            if (!cur.startsWith("[Available] ") && !cur.startsWith("[Missing] ")
                && !cur.startsWith("[Local] ") && !cur.startsWith("[GitHub] ")) {
                row.set(targetIdx, prefix + cur);
            }
            if (row.size() > 4 && row.get(4) instanceof Number) {
                long origOrder = ((Number) row.get(4)).longValue();
                if (origOrder >= 0L && origOrder < 100_000L) {
                    row.set(4, (allAvailable ? 0L : 100_000L) + origOrder);
                }
            }
            int memIdx = epId < 500_000L ? 10 : 7;
            long memId = asLong(row, memIdx, 0L);
            if (memId > 0) {
                Boolean prev = memoryAvailableById.get(memId);
                if (prev == null || (allAvailable && !prev)) {
                    memoryAvailableById.put(memId, allAvailable);
                }
            }
        }
        return MsgPack.encodeLz4BlockArray(new Object[] { masterRows, masterVersion });
    }

    private static String asStr(List<?> row, int idx, String fallback) {
        if (idx >= row.size() || row.get(idx) == null) return fallback;
        return String.valueOf(row.get(idx));
    }

    private static void addTagged(List<Object[]> objects, int tag, Object... fields) {
        objects.add(new Object[] { tag, fields });
    }

    private static long asLong(List<?> row, int idx, long fallback) {
        if (idx >= row.size()) return fallback;
        Object v = row.get(idx);
        return v instanceof Number ? ((Number) v).longValue() : fallback;
    }
}
