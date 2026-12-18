import com.glencraft.full.LocalAssetServer;
import com.glencraft.full.UpdatePack;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class ServerTest {
    static int fails = 0, passes = 0;
    static void check(String name, boolean ok, String detail) {
        if (ok) { passes++; System.out.println("PASS " + name); } else { fails++; System.out.println("FAIL " + name + " :: " + detail); }
    }
    static class Resp { int code; Map<String,String> h = new HashMap<>(); byte[] body; String text() { return new String(body); } }
    static Resp get(int port, String path, String extra) throws Exception {
        Socket s = new Socket("127.0.0.1", port);
        s.setSoTimeout(10000);
        OutputStream o = s.getOutputStream();
        o.write(("GET " + path + " HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n" + (extra == null ? "" : extra) + "\r\n").getBytes());
        o.flush();
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n;
        while ((n = s.getInputStream().read(b)) > 0) all.write(b, 0, n);
        s.close();
        byte[] raw = all.toByteArray();
        int sep = -1;
        for (int i = 0; i + 3 < raw.length; i++) if (raw[i]=='\r'&&raw[i+1]=='\n'&&raw[i+2]=='\r'&&raw[i+3]=='\n') { sep = i; break; }
        Resp r = new Resp();
        String head = new String(raw, 0, sep);
        String[] lines = head.split("\r\n");
        r.code = Integer.parseInt(lines[0].split(" ")[1]);
        for (int i = 1; i < lines.length; i++) { int c = lines[i].indexOf(':'); r.h.put(lines[i].substring(0,c).trim().toLowerCase(), lines[i].substring(c+1).trim()); }
        r.body = Arrays.copyOfRange(raw, sep + 4, raw.length);
        return r;
    }
    static void zip(File f, String[][] entries) throws Exception {
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f));
        for (String[] e : entries) { z.putNextEntry(new ZipEntry(e[0])); z.write(e[1].getBytes()); z.closeEntry(); }
        z.close();
    }
    static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath())); }

    public static void main(String[] a) throws Exception {
        File tmp = Files.createTempDirectory("gcfull-test").toFile();
        File www = new File(tmp, "www"); new File(www, "music").mkdirs();
        Files.write(new File(www, "index.html").toPath(), "<html>BUILT-IN</html>".getBytes());
        Files.write(new File(www, "game.js").toPath(), "console.log(1)".getBytes());
        byte[] song = new byte[100000]; for (int i = 0; i < song.length; i++) song[i] = (byte)(i * 7);
        Files.write(new File(www, "music/song.mp3").toPath(), song);
        File secret = new File(tmp, "secret.txt"); Files.write(secret.toPath(), "SECRET".getBytes());
        final File root = www;
        LocalAssetServer srv = new LocalAssetServer(new LocalAssetServer.AssetSource() {
            public InputStream open(String p) throws IOException { File f = new File(root, p); if (!f.isFile()) throw new FileNotFoundException(p); return new FileInputStream(f); }
            public long length(String p) { File f = new File(root, p); return f.isFile() ? f.length() : -1; }
        }, new File(tmp, "updates/active"));
        int port = srv.start();
        check("binds ephemeral port", port > 0, "" + port);

        Resp r = get(port, "/", null);
        check("/ serves index.html", r.code == 200 && r.text().contains("BUILT-IN"), r.code + " " + r.text());
        check("html mime", "text/html; charset=utf-8".equals(r.h.get("content-type")), r.h.get("content-type"));
        check("no-store", String.valueOf(r.h.get("cache-control")).contains("no-store"), r.h.get("cache-control"));
        r = get(port, "/index.html?v=1.2.320", null);
        check("query string stripped", r.code == 200 && r.text().contains("BUILT-IN"), "" + r.code);
        r = get(port, "/game.js", null);
        check("js mime", "text/javascript; charset=utf-8".equals(r.h.get("content-type")), r.h.get("content-type"));
        r = get(port, "/music/song.mp3", "Range: bytes=1000-1999\r\n");
        boolean rangeOk = r.code == 206 && r.body.length == 1000 && "bytes 1000-1999/100000".equals(r.h.get("content-range"));
        for (int i = 0; rangeOk && i < 1000; i++) if (r.body[i] != song[1000 + i]) rangeOk = false;
        check("mp3 range 206 + content-range + bytes", rangeOk, r.code + " len=" + r.body.length + " " + r.h.get("content-range"));
        check("mp3 mime", "audio/mpeg".equals(r.h.get("content-type")), r.h.get("content-type"));
        r = get(port, "/music/song.mp3", "Range: bytes=-500\r\n");
        check("suffix range", r.code == 206 && r.body.length == 500 && r.body[499] == song[99999], r.code + " " + r.body.length);
        r = get(port, "/music/song.mp3", "Range: bytes=200000-\r\n");
        check("unsatisfiable range 416", r.code == 416, "" + r.code);
        r = get(port, "/music/song.mp3", null);
        check("full mp3 200", r.code == 200 && r.body.length == 100000, r.code + " " + r.body.length);
        r = get(port, "/nope.png", null);
        check("missing -> 404", r.code == 404, "" + r.code);
        r = get(port, "/../secret.txt", null);
        check(".. traversal blocked", r.code == 403 || r.code == 404, r.code + " " + r.text());
        r = get(port, "/%2e%2e/secret.txt", null);
        check("encoded .. traversal blocked", (r.code == 403 || r.code == 404) && !r.text().contains("SECRET"), r.code + " " + r.text());
        r = get(port, "/music/../../secret.txt", null);
        check("nested .. traversal blocked", (r.code == 403 || r.code == 404) && !r.text().contains("SECRET"), r.code + " " + r.text());

        // keep-alive: two requests on one connection
        Socket ks = new Socket("127.0.0.1", port);
        ks.setSoTimeout(5000);
        ks.getOutputStream().write("GET / HTTP/1.1\r\nHost: x\r\n\r\nGET /game.js HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n".getBytes());
        ByteArrayOutputStream ka = new ByteArrayOutputStream(); byte[] bb = new byte[4096]; int nn;
        while ((nn = ks.getInputStream().read(bb)) > 0) ka.write(bb, 0, nn);
        String kas = ka.toString();
        check("keep-alive serves 2 requests", kas.split("HTTP/1.1 200").length - 1 == 2, kas);
        ks.close();

        // ---- update packs ----
        File upd = new File(tmp, "updates");
        File z1 = new File(tmp, "root.zip");
        zip(z1, new String[][]{{"index.html", "<html>UPDATED-ROOT</html>"}, {"music/new.ogg", "OGGDATA"}});
        UpdatePack.Result res = UpdatePack.install(new FileInputStream(z1), upd);
        check("root zip installed", res.files == 2 && new File(upd, "active/index.html").isFile(), "" + res.files);
        r = get(port, "/", null);
        check("update overrides bundled index", r.code == 200 && r.text().contains("UPDATED-ROOT"), r.text());
        r = get(port, "/game.js", null);
        check("non-overridden file falls back to bundled", r.code == 200 && r.text().contains("console.log"), r.text());
        r = get(port, "/music/new.ogg", null);
        check("new file from update served (ogg mime)", r.code == 200 && "audio/ogg".equals(r.h.get("content-type")), r.code + " " + r.h.get("content-type"));

        File z2 = new File(tmp, "folder.zip");
        zip(z2, new String[][]{{"glencraft-update/", ""}, {"glencraft-update/index.html", "<html>UPDATED-FOLDER</html>"}, {"glencraft-update/assets/x.txt", "X"}});
        res = UpdatePack.install(new FileInputStream(z2), upd);
        r = get(port, "/", null);
        check("single top-level folder stripped", "glencraft-update".equals(res.strippedRoot) && r.text().contains("UPDATED-FOLDER") && new File(upd, "active/assets/x.txt").isFile(), res.strippedRoot + " " + r.text());

        File z3 = new File(tmp, "slip.zip");
        zip(z3, new String[][]{{"index.html", "<html>EVIL</html>"}, {"../../evil.txt", "EVIL"}});
        boolean threw = false;
        try { UpdatePack.install(new FileInputStream(z3), upd); } catch (IOException e) { threw = true; }
        check("zip-slip blocked", threw && !new File(tmp, "evil.txt").exists() && !new File(upd.getParentFile(), "evil.txt").exists(), "threw=" + threw);
        r = get(port, "/", null);
        check("failed update leaves previous update intact", r.text().contains("UPDATED-FOLDER"), r.text());
        File z4 = new File(tmp, "abs.zip");
        zip(z4, new String[][]{{"../escape.txt", "E"}});
        threw = false;
        try { UpdatePack.install(new FileInputStream(z4), upd); } catch (IOException e) { threw = true; }
        check("zip-slip ../ blocked", threw, "");
        File z5 = new File(tmp, "backslash.zip");
        zip(z5, new String[][]{{"..\\..\\bs.txt", "E"}});
        threw = false;
        try { UpdatePack.install(new FileInputStream(z5), upd); } catch (IOException e) { threw = true; }
        check("zip-slip backslash blocked", threw && !new File(tmp, "bs.txt").exists(), "");

        UpdatePack.reset(upd);
        r = get(port, "/", null);
        check("reset returns to built-in", r.text().contains("BUILT-IN") && !UpdatePack.hasActiveUpdate(upd), r.text());

        srv.stop();
        System.out.println("RESULT passes=" + passes + " fails=" + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
