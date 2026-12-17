import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

/** Standalone zip-slip + pack.json test (mirrors UpdatePack rules, no Android). */
public class UpdatePackTest {
    public static void main(String[] args) throws Exception {
        Path root = Paths.get("/tmp/glencraft-android/tools/_java_upd");
        delete(root.toFile());
        Files.createDirectories(root);
        Path zip = root.resolve("t.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            zos.putNextEntry(new ZipEntry("pack.json"));
            zos.write("{\"version\":\"java-pack-1\",\"moveSpeed\":7.5,\"skyTop\":[0.1,0.2,0.3]}".getBytes("UTF-8"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("textures/stone.png"));
            zos.write(new byte[]{(byte)0x89,0x50,0x4E,0x47});
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("../evil.txt"));
            zos.write("bad".getBytes("UTF-8"));
            zos.closeEntry();
        }
        Path dest = root.resolve("out");
        Files.createDirectories(dest);
        unzipSafe(zip.toFile(), dest.toFile());
        if (!Files.isRegularFile(dest.resolve("pack.json"))) throw new RuntimeException("missing pack.json");
        if (Files.exists(root.resolve("evil.txt"))) throw new RuntimeException("zip-slip leaked");
        String json = new String(Files.readAllBytes(dest.resolve("pack.json")), "UTF-8");
        if (!json.contains("java-pack-1")) throw new RuntimeException("bad json");
        float ms = readFloat(json, "moveSpeed", -1);
        if (Math.abs(ms - 7.5f) > 0.01f) throw new RuntimeException("moveSpeed="+ms);
        System.out.println("JAVA_UPDATE_PACK_TEST_OK version=java-pack-1 moveSpeed="+ms);
    }
    static void unzipSafe(File zipFile, File destDir) throws Exception {
        byte[] buf = new byte[8192];
        String destPath = destDir.getCanonicalPath();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipFile)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (name == null) continue;
                name = name.replace('\\', '/');
                while (name.startsWith("/")) name = name.substring(1);
                if (name.contains("..")) { zis.closeEntry(); continue; }
                File out = new File(destDir, name);
                String outPath = out.getCanonicalPath();
                if (!outPath.startsWith(destPath + File.separator) && !outPath.equals(destPath)) {
                    zis.closeEntry(); continue;
                }
                if (entry.isDirectory()) out.mkdirs();
                else {
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new FileOutputStream(out)) {
                        int n; while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                    }
                }
                zis.closeEntry();
            }
        }
    }
    static float readFloat(String json, String key, float def) {
        try {
            String k = "\"" + key + "\"";
            int i = json.indexOf(k);
            if (i < 0) return def;
            int c = json.indexOf(':', i + k.length());
            int end = c + 1;
            while (end < json.length() && " \t\n\r".indexOf(json.charAt(end)) >= 0) end++;
            int start = end;
            while (end < json.length() && "0123456789.+-eE".indexOf(json.charAt(end)) >= 0) end++;
            return Float.parseFloat(json.substring(start, end).trim());
        } catch (Throwable t) { return def; }
    }
    static void delete(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) delete(k);
        }
        f.delete();
    }
}
