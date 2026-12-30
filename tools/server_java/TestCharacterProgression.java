import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/**
 * Character progression persistence tests: level up, rarity (limit break),
 * skill/OS/present, actuator, LevelLink slots, and old-save compatibility.
 * Usage: java TestCharacterProgression <master_data.bin>
 */
public class TestCharacterProgression {

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    private static Object[] findRow(List<Object[]> objects, int tag, long id) {
        for (Object[] entry : objects) {
            if (((Number) entry[0]).intValue() != tag) continue;
            Object[] row = (Object[]) entry[1];
            if (((Number) row[0]).longValue() == id) return row;
        }
        return null;
    }

    private static SaveStore openStore(String masterPath, File saveFile) throws Exception {
        try (FileInputStream fis = new FileInputStream(masterPath)) {
            return new SaveStore(fis, saveFile);
        }
    }

    public static void main(String[] args) throws Exception {
        String masterPath = args[0];
        File dir = Files.createTempDirectory("gs-progression-test").toFile();
        File saveFile = new File(dir, "private_save.json");

        SaveStore store = openStore(masterPath, saveFile);
        check(!store.characters.isEmpty(), "characters hydrated");
        SaveStore.CharEntry ch = store.characters.get(0);
        SaveStore.CharEntry ch2 = store.characters.get(1);

        // Defaults match the previous hardcoded payload.
        Object[] row = findRow(store.getUserDataObjects(), 40, ch.id);
        check(row != null && ((Number) row[3]).intValue() == 100, "default level 100");
        check(((Number) row[4]).intValue() == 20, "default affection 20");
        check(((Number) row[6]).intValue() == 10, "default OS level 10");

        // Level up persists and is idempotent for the same target.
        store.levelUpCharacter(ch.id, 105);
        check(store.getCharacterLevel(ch.id) == 105, "level up to 105");
        int cpAfter = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[7]).intValue();
        store.levelUpCharacter(ch.id, 105);
        int cpRepeat = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[7]).intValue();
        check(cpAfter == cpRepeat, "repeat levelup to same target does not double combat power");

        // Batch level ups + cap clamp.
        store.levelUpCharacters(Arrays.asList(
            new long[] { ch.id, 110 },
            new long[] { ch2.id, 9999 }));
        check(store.getCharacterLevel(ch.id) == 110, "batch level up");
        check(store.getCharacterLevel(ch2.id) == 500, "level clamped to master cap 500");

        // Rarity (limit break), skill, OS, present, actuator.
        int rarityBefore = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[2]).intValue();
        store.activateCharacterRarity(ch.id);
        int rarityAfter = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[2]).intValue();
        check(rarityAfter == rarityBefore + 1, "rarity activate +1");

        long skillId = store.skills.get(0).id;
        Object[] skRow = (Object[]) store.levelUpCharacterSkill(ch.id, skillId)[1];
        check(((Number) skRow[3]).intValue() == 6, "skill level up 5 -> 6");

        store.levelUpOperatingSystem(ch.id);
        int osLevel = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[6]).intValue();
        check(osLevel == 11, "operating system level up 10 -> 11");

        store.presentToCharacter(ch.id, Arrays.asList(new long[] { 10001L, 2 }));
        int affection = ((Number) ((Object[]) store.buildCharacterTag40(ch.id)[1])[4]).intValue();
        check(affection == 22, "present raises affection");

        long actuatorId = store.actuatorIds.isEmpty() ? 1L : store.actuatorIds.get(0);
        Object[] actRow = (Object[]) store.levelUpActuator(actuatorId)[1];
        check(((Number) actRow[2]).intValue() == 2, "actuator level up 1 -> 2");

        // LevelLink: set / move / remove / lock / unlock / open.
        check(store.levelLinkSlots.size() == 5, "default 5 level link slots");
        store.setLevelLinkSlot(1, ch2.id);
        check(store.levelLinkSlots.get(1) == ch2.masterId, "level link set student");
        check(store.levelLinkSlots.values().stream().filter(v -> v == ch2.masterId).count() == 1,
            "student occupies one slot only");
        Object[] removed = store.removeLevelLinkSlot(1);
        check(removed != null && !store.levelLinkSlots.containsKey(1), "level link remove student");
        check(store.setLevelLinkSlot(0, ch.id).isEmpty(), "invalid position rejected");
        check(store.setLevelLinkSlot(2, 424242424L).isEmpty(), "unknown character rejected");
        store.lockLevelLink();
        check(store.levelLinkLocked, "level link lock");
        store.unlockLevelLink();
        check(!store.levelLinkLocked && store.levelLinkMaxLevel == 205, "level link unlock +5");
        store.openLevelLinkSlot(11);
        check(store.levelLinkMaxSlot == 11, "level link open slot 11");

        // Unknown character mutations are fail-closed.
        check(store.levelUpCharacter(424242424L, 200) == null, "unknown character levelup rejected");
        check(store.activateCharacterRarity(424242424L) == null, "unknown character rarity rejected");

        // Everything above survives a reload from disk.
        SaveStore reloaded = openStore(masterPath, saveFile);
        check(reloaded.getCharacterLevel(ch.id) == 110, "level persists across reload");
        check(reloaded.getCharacterLevel(ch2.id) == 500, "clamped level persists across reload");
        Object[] reloadedRow = findRow(reloaded.getUserDataObjects(), 40, ch.id);
        check(((Number) reloadedRow[2]).intValue() == rarityAfter, "rarity persists across reload");
        check(reloaded.skillLevelByMasterId.getOrDefault(skillId, 5) == 6, "skill persists across reload");
        check(reloaded.actuatorLevelByMasterId.getOrDefault(actuatorId, 1) == 2,
            "actuator persists across reload");
        check(reloaded.levelLinkMaxSlot == 11 && reloaded.levelLinkMaxLevel == 205,
            "level link state persists across reload");
        check(!reloaded.levelLinkSlots.containsKey(1), "removed slot stays removed across reload");

        // Level reset really resets, unlinks from LevelLink, and persists.
        reloaded.setLevelLinkSlot(3, ch.id);
        SaveStore.DeltaResult resetRes = reloaded.resetCharacterLevelWithSync(ch.id);
        check(!resetRes.deleted.isEmpty(), "level reset emits LevelLink deleted deltas when linked");
        check(!reloaded.levelLinkSlots.containsValue(ch.masterId), "level reset removes student from LevelLink");
        check(openStore(masterPath, saveFile).getCharacterLevel(ch.id) == 1,
            "level reset persists across reload");

        // Linked student level-up emits Tag 140 sync row; moving emits deleted deltas.
        SaveStore syncStore = openStore(masterPath, saveFile);
        syncStore.setLevelLinkSlot(2, ch2.id);
        List<Object[]> singleUp = syncStore.levelUpCharacterWithSync(ch2.id, 200);
        check(findRow(singleUp, 140, 210002L) != null
            && ((Number) findRow(singleUp, 140, 210002L)[2]).intValue() == 200,
            "levelUpCharacterWithSync emits updated Tag 140");
        List<Object[]> batchUp = syncStore.levelUpCharacters(Arrays.asList(new long[] { ch2.id, 205 }));
        check(findRow(batchUp, 140, 210002L) != null
            && ((Number) findRow(batchUp, 140, 210002L)[2]).intValue() == 205,
            "levelUpCharacters emits updated Tag 140");
        SaveStore.DeltaResult moveRes = syncStore.setLevelLinkSlotWithDelta(4, ch2.id);
        check(moveRes.deleted.size() == 1
            && "LevelLinkSlot".equals(moveRes.deleted.get(0)[0])
            && ((Number) moveRes.deleted.get(0)[1]).longValue() == 200002L,
            "setLevelLinkSlotWithDelta emits deleted LevelLinkSlot delta for moved slot");

        // Emptying all LevelLink slots stays empty across reload.
        for (int pos : new java.util.ArrayList<>(syncStore.levelLinkSlots.keySet())) {
            syncStore.removeLevelLinkSlot(pos);
        }
        SaveStore emptyReloaded = openStore(masterPath, saveFile);
        check(emptyReloaded.levelLinkSlots.isEmpty(), "empty levelLinkSlots stays empty across reload");

        // Old save without progression sections still loads with defaults,
        // and its existing sections survive the next persist.
        File oldSave = new File(dir, "old_private_save.json");
        Files.write(oldSave.toPath(),
            ("{\"readEpisodes\":[12345],\"sceneBranches\":{},\"exchangeCounts\":{},"
                + "\"shopBoughtCounts\":{},\"viewedShopProducts\":[],\"gachaWishes\":{}}")
                .getBytes(StandardCharsets.UTF_8));
        SaveStore oldStore = openStore(masterPath, oldSave);
        check(oldStore.getCharacterLevel(ch.id) == 100, "old save defaults to level 100");
        check(oldStore.levelLinkSlots.size() == 5, "old save defaults to 5 level link slots");
        check(oldStore.readEpisodeIds.contains(12345L), "old save episodes preserved");
        oldStore.levelUpCharacter(ch.id, 101);
        SaveStore oldReloaded = openStore(masterPath, oldSave);
        check(oldReloaded.getCharacterLevel(ch.id) == 101, "old save gains progression after persist");
        check(oldReloaded.readEpisodeIds.contains(12345L), "old save episodes survive progression persist");

        System.out.println("ALL CHARACTER PROGRESSION TESTS PASSED!");
    }
}
