import com.takoyune.MsgPack;
import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public class TestSaveStore {
    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("gs-savestore-test").toFile();
        File saveFile = new File(dir, "private_save.json");
        SaveStore store = new SaveStore(new FileInputStream(args[0]), saveFile);
        List<Object[]> objs = store.getUserDataObjects();
        byte[] encoded = MsgPack.encodeEnvelope(objs);
        System.out.println("SaveStore OK! chars=" + store.characters.size()
            + ", episodes=" + store.episodeIds.size()
            + ", userDataObjects=" + objs.size()
            + ", encodedBytes=" + encoded.length);

        // Backup export: snapshot is validated, current, and reloadable.
        long charId = store.characters.get(0).id;
        store.levelUpCharacter(charId, 123);
        byte[] snapshot = store.exportSaveSnapshot();
        check(snapshot != null && snapshot.length > 0, "backup snapshot exported");
        check(SaveStore.isValidSaveSnapshot(snapshot), "backup snapshot passes validation");
        File backupFile = new File(dir, "GardenSandbox_save_backup_test.json");
        Files.write(backupFile.toPath(), snapshot);
        SaveStore restored = new SaveStore(new FileInputStream(args[0]), backupFile);
        check(restored.getCharacterLevel(charId) == 123,
            "backup snapshot reloads with exported progress");

        // Export must not disturb live progress.
        check(store.getCharacterLevel(charId) == 123, "export leaves live progress untouched");

        // Fail-closed validation: foreign/truncated/empty data is rejected.
        check(!SaveStore.isValidSaveSnapshot(null), "null snapshot rejected");
        check(!SaveStore.isValidSaveSnapshot(new byte[0]), "empty snapshot rejected");
        check(!SaveStore.isValidSaveSnapshot(
            "not a save".getBytes(StandardCharsets.UTF_8)), "garbage snapshot rejected");
        check(!SaveStore.isValidSaveSnapshot(
            "{\"readEpisodes\":[]}".getBytes(StandardCharsets.UTF_8)),
            "snapshot missing sceneBranches rejected");
        byte[] truncated = new byte[snapshot.length / 2];
        System.arraycopy(snapshot, 0, truncated, 0, truncated.length);
        check(!SaveStore.isValidSaveSnapshot(truncated), "truncated snapshot rejected");

        System.out.println("ALL SAVESTORE TESTS PASSED!");
    }
}
