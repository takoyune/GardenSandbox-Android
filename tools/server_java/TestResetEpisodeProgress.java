import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Reset episode progress tests: default unlock-all, opt-in reset clears only
 * read flags + scene branches, manual flag persists across reload, other
 * progress (character/LevelLink/module/shop) stays intact, old saves safe.
 * Usage: java TestResetEpisodeProgress <master_data.bin>
 */
public class TestResetEpisodeProgress {

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    private static SaveStore openStore(String masterPath, File saveFile) throws Exception {
        try (FileInputStream fis = new FileInputStream(masterPath)) {
            return new SaveStore(fis, saveFile);
        }
    }

    private static int countTag(List<Object[]> objects, int tag) {
        int n = 0;
        for (Object[] entry : objects) {
            if (((Number) entry[0]).intValue() == tag) n++;
        }
        return n;
    }

    private static int countReadEpisodes(List<Object[]> objects) {
        int n = 0;
        for (Object[] entry : objects) {
            if (((Number) entry[0]).intValue() != 7) continue;
            Object[] row = (Object[]) entry[1];
            if (Boolean.TRUE.equals(row[2])) n++;
        }
        return n;
    }

    public static void main(String[] args) throws Exception {
        String masterPath = args[0];
        File dir = Files.createTempDirectory("gs-reset-episode-test").toFile();
        File saveFile = new File(dir, "private_save.json");

        // Default: unlock-all, every episode read, locations unlocked.
        SaveStore store = openStore(masterPath, saveFile);
        check(!store.manualEpisodeProgress, "default is unlock-all (manual flag off)");
        check(!store.episodeIds.isEmpty(), "episodes hydrated");
        check(store.readEpisodeIds.size() == store.episodeIds.size(),
            "default all episodes read");
        int locationsBefore = countTag(store.getUserDataObjects(), 75);
        check(locationsBefore > 0, "locations hydrated tag 75");

        // Seed other progress + a scene branch, then reset.
        SaveStore.CharEntry ch = store.characters.get(0);
        store.levelUpCharacter(ch.id, 123);
        long branchKey = 424242L;
        store.sceneBranchSelections.put(branchKey, 7L);
        int levelLinkSlotsBefore = store.levelLinkSlots.size();

        store.resetEpisodeProgress();
        check(store.manualEpisodeProgress, "reset turns manual flag on");
        check(store.readEpisodeIds.isEmpty(), "reset clears read episodes");
        check(store.sceneBranchSelections.isEmpty(), "reset clears scene branches");
        check(countReadEpisodes(store.getUserDataObjects()) == 0,
            "tag 7 rows all unread after reset");
        check(countTag(store.getUserDataObjects(), 75) == locationsBefore,
            "tag 75 locations stay unlocked after reset");
        check(store.getCharacterLevel(ch.id) == 123,
            "character progress untouched by reset");
        check(store.levelLinkSlots.size() == levelLinkSlotsBefore,
            "LevelLink slots untouched by reset");

        // Idempotent: resetting again changes nothing.
        store.resetEpisodeProgress();
        check(store.readEpisodeIds.isEmpty() && store.manualEpisodeProgress,
            "reset is idempotent");

        // Reading one episode in manual mode records only that one.
        long epId = store.episodeIds.iterator().next();
        store.markEpisodeRead(epId);
        check(store.readEpisodeIds.size() == 1 && store.readEpisodeIds.contains(epId),
            "manual mode records only the episode read");

        // Reload: flag persists, unlock-all does not refill read episodes,
        // other progress survives.
        SaveStore reloaded = openStore(masterPath, saveFile);
        check(reloaded.manualEpisodeProgress, "manual flag persists across reload");
        check(reloaded.readEpisodeIds.size() == 1 && reloaded.readEpisodeIds.contains(epId),
            "read set not refilled on restart");
        check(reloaded.getCharacterLevel(ch.id) == 123,
            "character progress survives reload after reset");
        String saved = new String(Files.readAllBytes(saveFile.toPath()), StandardCharsets.UTF_8);
        check(saved.contains("\"manualEpisodeProgress\":true"),
            "flag written to private_save.json");

        // Old save without the flag: unlock-all exactly like before.
        File oldDir = Files.createTempDirectory("gs-reset-episode-old").toFile();
        File oldSave = new File(oldDir, "private_save.json");
        Files.write(oldSave.toPath(),
            "{\"readEpisodes\":[],\"sceneBranches\":{}}".getBytes(StandardCharsets.UTF_8));
        SaveStore old = openStore(masterPath, oldSave);
        check(!old.manualEpisodeProgress, "old save without flag stays unlock-all");
        check(old.readEpisodeIds.size() == old.episodeIds.size(),
            "old save all episodes read like before");

        System.out.println("ALL PASSED");
    }
}
