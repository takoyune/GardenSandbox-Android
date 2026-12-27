import com.takoyune.BattleSimulator;
import com.takoyune.MasterBattleCatalog;
import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/**
 * Verifies Main Quest battle simulation, MasterBattleCatalog indexing,
 * Location.MaxSequence progression, Reset All (episodes + Main Quest),
 * Clear All (Unlock-All restore), and persistence across reload.
 * Usage: java TestBattleSimulator <master_data.bin>
 */
public class TestBattleSimulator {

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    private static SaveStore openStore(String masterPath, File saveFile) throws Exception {
        try (FileInputStream fis = new FileInputStream(masterPath)) {
            return new SaveStore(fis, saveFile);
        }
    }

    public static void main(String[] args) throws Exception {
        String masterPath = args[0];
        File dir = Files.createTempDirectory("gs-battle-sim-test").toFile();
        File saveFile = new File(dir, "private_save.json");

        SaveStore store = openStore(masterPath, saveFile);
        int[] initial = store.getMainQuestProgress();
        check(initial[1] > 0, "Normal Main Quest max sequence indexed from master_data.bin (" + initial[1] + ")");
        check(initial[0] == initial[1], "Default Unlock-All has Normal Main Quest cleared");

        // Test Reset All (Main Quest + Episodes)
        store.resetAllQuestsAndEpisodes();
        int[] afterReset = store.getMainQuestProgress();
        check(afterReset[0] == 0 && afterReset[2] == 0, "resetAllQuestsAndEpisodes sets Normal & Hard to 0");
        check(store.manualEpisodeProgress, "resetAllQuestsAndEpisodes enables manualEpisodeProgress");
        check(store.readEpisodeIds.isEmpty(), "resetAllQuestsAndEpisodes clears readEpisodeIds");

        // Reload persistence check
        SaveStore reloaded = openStore(masterPath, saveFile);
        int[] afterReload = reloaded.getMainQuestProgress();
        check(afterReload[0] == 0 && afterReload[2] == 0, "Main Quest reset persists across reload");
        check(reloaded.manualEpisodeProgress && reloaded.readEpisodeIds.isEmpty(),
            "manualEpisodeProgress & unread set persist across reload");

        // Simulate a deterministic battle win
        MasterBattleCatalog.BattleUnitSpec ally = new MasterBattleCatalog.BattleUnitSpec(
            100201L, 100201L, "Test Ally", "Ally", "100201", "100201",
            1, 1, 100, 5, 1, 1, 50000, 10000L, 5000L, 1000L, 500L, 0.25f, null, 1
        );
        MasterBattleCatalog.BattleUnitSpec enemy = new MasterBattleCatalog.BattleUnitSpec(
            112130152L, 112130152L, "Zakkera", "Zakkera", "e112103", "e112103",
            2, 1, 1, 1, 3, 2, 2548, 400L, 100L, 50L, 200L, 0.1f, "{\"MecanimScale\":1.28}", 2
        );
        BattleSimulator.BattleSimulationResult sim = BattleSimulator.simulate(
            Collections.singletonList(ally),
            Collections.singletonList(enemy),
            1337, 30, "15",
            "{\"FieldAssetId\":\"Maze\",\"FieldVisualEffectsAssetIds\":[\"BattleSmoke\",\"BattleDust\"]}"
        );
        check(sim.isWin, "Strong ally wins deterministic battle");
        check(sim.events.length >= 8, "Battle emits full IBattleEngineEvent[] wire log (" + sim.events.length + " events)");
        Object[] lastEvent = (Object[]) sim.events[sim.events.length - 1];
        check(((Number) lastEvent[0]).intValue() == 8, "Last event is BattleEndedEvent (tag 8)");

        // Advance Main Quest location sequence directly
        Object[] locTag75 = reloaded.advanceLocationSequence(10001L, 3);
        check(locTag75 != null && ((Number) locTag75[0]).intValue() == 75, "advanceLocationSequence emits Tag 75");
        check(reloaded.getMainQuestProgress()[0] == 3, "Normal Main Quest advanced to sequence 3");

        // Reload again to confirm advance persisted
        SaveStore reloaded2 = openStore(masterPath, saveFile);
        check(reloaded2.getMainQuestProgress()[0] == 3, "Advanced Main Quest sequence persists across reload");

        // Test Clear All Quests & Episodes (Unlock-All restore)
        reloaded2.clearAllQuestsAndEpisodes();
        int[] afterClear = reloaded2.getMainQuestProgress();
        check(afterClear[0] == afterClear[1] && afterClear[2] == afterClear[3],
            "clearAllQuestsAndEpisodes restores Normal & Hard to max");
        check(!reloaded2.manualEpisodeProgress, "clearAllQuestsAndEpisodes disables manualEpisodeProgress");
        check(reloaded2.readEpisodeIds.size() == reloaded2.episodeIds.size(),
            "clearAllQuestsAndEpisodes marks all episodes read");

        // Test party slot persistence helper across reload
        long pickedCharId = reloaded2.characters.get(10).id;
        reloaded2.setPartyCharacterSlot(100001L, 1, pickedCharId);
        reloaded2.persistPartyChanges();
        SaveStore reloaded3 = openStore(masterPath, saveFile);
        List<SaveStore.CharEntry> party = reloaded3.getPartyCharacters(100001L);
        check(!party.isEmpty() && party.get(0).id == pickedCharId, "Party slot persists chosen character across reload");
        boolean foundTag69 = false;
        for (Object[] o : reloaded3.getUserDataObjects()) {
            if (((Number) o[0]).intValue() == 69) {
                Object[] r = (Object[]) o[1];
                if (((Number) r[1]).longValue() == 100001L && ((Number) r[2]).intValue() == 1) {
                    foundTag69 = ((Number) r[4]).longValue() == pickedCharId;
                    break;
                }
            }
        }
        check(foundTag69, "Tag 69 reflects saved custom party character");

        System.out.println("ALL BATTLE & MAIN QUEST TESTS PASSED!");
    }
}
