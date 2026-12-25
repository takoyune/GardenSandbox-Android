import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Module cap + gear validation tests (issue #4): absolute/idempotent
 * level-up clamped to the master-data cap per tier (tag 221: tier 1
 * Lv10 .. tier 10 Lv55), tier-up clamped to max tier 10 (tag 219),
 * gear roll/accept fail-closed for unknown module ids, old-save safety.
 * Usage: java TestModuleCap <master_data.bin>
 */
public class TestModuleCap {

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    private static SaveStore openStore(String masterPath, File saveFile) throws Exception {
        try (FileInputStream fis = new FileInputStream(masterPath)) {
            return new SaveStore(fis, saveFile);
        }
    }

    private static int levelOf(Object[] tagged) {
        return ((Number) ((Object[]) tagged[1])[4]).intValue();
    }

    private static int tierOf(Object[] tagged) {
        return ((Number) ((Object[]) tagged[1])[3]).intValue();
    }

    public static void main(String[] args) throws Exception {
        String masterPath = args[0];
        File dir = Files.createTempDirectory("gs-module-cap-test").toFile();
        File saveFile = new File(dir, "private_save.json");

        SaveStore store = openStore(masterPath, saveFile);
        check(!store.modules.isEmpty(), "modules hydrated");
        long modId = store.modules.get(0).id;

        // Absolute + idempotent: same toLevel twice must not level twice.
        check(levelOf(store.levelUpModule(modId, 5)) == 5, "level up to 5");
        check(levelOf(store.levelUpModule(modId, 5)) == 5, "retry toLevel=5 is a no-op");

        // Clamp to tier 1 cap (tag 221: Lv10).
        check(levelOf(store.levelUpModule(modId, 99999)) == 10, "level clamped to tier 1 cap 10");
        check(levelOf(store.levelUpModule(modId, null)) == 10, "step level-up stops at cap");

        // Tier-up raises the level cap (tier 2 -> Lv15) and clamps at tier 10.
        check(tierOf(store.tierUpModule(modId)) == 2, "tier up to 2");
        check(levelOf(store.levelUpModule(modId, 99999)) == 15, "level clamped to tier 2 cap 15");
        int tier = 2;
        for (int i = 0; i < 20; i++) tier = tierOf(store.tierUpModule(modId));
        check(tier == 10, "tier clamped to max tier 10");
        check(levelOf(store.levelUpModule(modId, 99999)) == 55, "level clamped to tier 10 cap 55");

        // Unknown module: level/tier rejected, gear roll/accept fail-closed.
        check(store.levelUpModule(424242L, 5) == null, "level-up unknown module rejected");
        check(store.tierUpModule(424242L) == null, "tier-up unknown module rejected");
        int gearsBefore = store.moduleGears.size();
        check(store.rollModuleGears(424242L, 70001L).isEmpty(), "gear roll unknown module rejected");
        check(store.acceptModuleGears(424242L).isEmpty(), "gear accept unknown module rejected");
        check(store.moduleGears.size() == gearsBefore, "no orphan gear persisted");

        // Valid gear roll + accept still works and persists.
        List<Object[]> rolled = store.rollModuleGears(modId, 70001L);
        check(rolled.size() == 3, "gear roll valid module returns 3");
        List<Object[]> accepted = store.acceptModuleGears(modId);
        check(accepted.size() == 3, "gear accept valid module returns 3");

        // Reload: capped progress + gears survive, old sections intact.
        SaveStore reloaded = openStore(masterPath, saveFile);
        SaveStore.ModuleEntry m = reloaded.moduleById.get(modId);
        check(m != null && m.tier == 10 && m.level == 55, "capped tier/level persist after reload");
        check(reloaded.moduleGears.size() == gearsBefore + 3, "gears persist after reload");
        check(!reloaded.characters.isEmpty(), "characters intact after reload");

        // Old save without module sections: defaults tier 1 level 1.
        File oldSave = new File(dir, "old_save.json");
        Files.write(oldSave.toPath(),
            "{\"readEpisodes\":[1,2,3]}".getBytes(StandardCharsets.UTF_8));
        SaveStore oldStore = openStore(masterPath, oldSave);
        SaveStore.ModuleEntry om = oldStore.modules.get(0);
        check(om.tier == 1 && om.level == 1, "old save defaults module tier 1 level 1");

        // Overshoot save from before this fix is clamped on load, not kept.
        File overSave = new File(dir, "over_save.json");
        Files.write(overSave.toPath(),
            ("{\"sceneBranches\":{},\"moduleProgress\":{\"" + modId + "\":[99,99999]}}")
                .getBytes(StandardCharsets.UTF_8));
        SaveStore overStore = openStore(masterPath, overSave);
        SaveStore.ModuleEntry vm = overStore.moduleById.get(modId);
        check(vm != null && vm.tier == 10 && vm.level == 55, "overshoot save clamped on load");

        System.out.println("ALL PASSED");
    }
}
