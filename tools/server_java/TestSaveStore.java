import com.takoyune.MsgPack;
import com.takoyune.SaveStore;
import java.io.File;
import java.io.FileInputStream;
import java.util.List;

public class TestSaveStore {
    public static void main(String[] args) throws Exception {
        SaveStore store = new SaveStore(new FileInputStream(args[0]), new File("04-artifacts/test_java/test_save.json"));
        List<Object[]> objs = store.getUserDataObjects();
        byte[] encoded = MsgPack.encodeEnvelope(objs);
        System.out.println("SaveStore OK! chars=" + store.characters.size()
            + ", episodes=" + store.episodeIds.size()
            + ", userDataObjects=" + objs.size()
            + ", encodedBytes=" + encoded.length);
    }
}
