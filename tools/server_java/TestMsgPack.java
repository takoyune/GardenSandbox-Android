import com.takoyune.MsgPack;
import java.io.FileInputStream;
import java.util.List;

public class TestMsgPack {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        byte[] raw = MsgPack.readAllBytes(new FileInputStream(args[0]));
        byte[] ungz = MsgPack.gunzipIfNeeded(raw);
        Object decoded = MsgPack.decode(ungz);
        List<Object> pkg = (List<Object>) decoded;
        List<Object> rows = (List<Object>) pkg.get(0);
        System.out.println("Decoded MasterDataPackage! version=" + pkg.get(1) + ", rows=" + rows.size());

        // Test envelope encode with DateTimeOffsetUtc
        byte[] env = MsgPack.encodeEnvelope(new Object[] {
            new Object[] { 75L, new Object[] { 1L, 1L, 1, 1, MsgPack.DateTimeOffsetUtc.now(), 0 } }
        });
        System.out.println("Encoded envelope bytes=" + env.length);
    }
}
