package com.glencraft.android;

import android.content.Context;
import android.net.Uri;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Crash-proof update pack loader.
 * Unpacks a .zip into filesDir/updates/active/ with zip-slip guards.
 * Supports pack.json overrides + textures/*.png.
 */
public final class UpdatePack {
    public static final String ACTIVE_DIR = "updates/active";

    public static final class PackConfig {
        public String version = "";
        public float[] skyTop = null;
        public float[] skyBottom = null;
        public float[] fogColor = null;
        public float moveSpeed = -1f;
        public float jumpPower = -1f;
        public float gravity = -1f;
        public float cloudHeight = -1f;
        public int tintGrass = 0;
        public int tintStone = 0;
        public int tintBrick = 0;
        public int tintCrystal = 0;
        public File textureDir;
        public File rootDir;
    }

    public static File activeRoot(Context ctx) {
        return new File(ctx.getFilesDir(), ACTIVE_DIR);
    }

    public static boolean hasActivePack(Context ctx) {
        File root = activeRoot(ctx);
        return root.isDirectory() && (new File(root, "pack.json").isFile()
                || new File(root, "textures").isDirectory());
    }

    public static void resetToDefault(Context ctx) {
        try {
            deleteRecursive(activeRoot(ctx));
        } catch (Throwable ignored) {}
    }

    public static String installFromUri(Context ctx, Uri uri) throws Exception {
        File staging = new File(ctx.getFilesDir(), "updates/staging");
        deleteRecursive(staging);
        staging.mkdirs();
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("Could not open update file");
        try {
            unzipSafe(in, staging);
        } finally {
            try { in.close(); } catch (Throwable ignored) {}
        }
        File active = activeRoot(ctx);
        deleteRecursive(active);
        if (!staging.renameTo(active)) {
            // Fallback copy
            copyRecursive(staging, active);
            deleteRecursive(staging);
        }
        PackConfig cfg = loadConfig(ctx);
        return (cfg != null && cfg.version != null && cfg.version.length() > 0)
                ? cfg.version : "custom";
    }

    public static PackConfig loadConfig(Context ctx) {
        try {
            File root = activeRoot(ctx);
            if (!root.isDirectory()) return null;
            PackConfig cfg = new PackConfig();
            cfg.rootDir = root;
            cfg.textureDir = new File(root, "textures");
            File pack = new File(root, "pack.json");
            if (pack.isFile()) parsePackJson(pack, cfg);
            return cfg;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Test-friendly: unpack a zip File into dest with zip-slip guard. */
    public static void unzipSafeFile(File zipFile, File destDir) throws Exception {
        destDir.mkdirs();
        try (InputStream in = new BufferedInputStream(new FileInputStream(zipFile))) {
            unzipSafe(in, destDir);
        }
    }

    public static PackConfig parsePackJsonFile(File pack) throws Exception {
        PackConfig cfg = new PackConfig();
        parsePackJson(pack, cfg);
        return cfg;
    }

    private static void unzipSafe(InputStream in, File destDir) throws Exception {
        byte[] buf = new byte[8192];
        String destPath = destDir.getCanonicalPath();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (name == null) continue;
                // Normalize separators
                name = name.replace('\\', '/');
                while (name.startsWith("/")) name = name.substring(1);
                if (name.contains("..")) {
                    zis.closeEntry();
                    continue; // zip-slip guard
                }
                File out = new File(destDir, name);
                String outPath = out.getCanonicalPath();
                if (!outPath.startsWith(destPath + File.separator) && !outPath.equals(destPath)) {
                    zis.closeEntry();
                    continue;
                }
                if (entry.isDirectory()) {
                    out.mkdirs();
                } else {
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(out))) {
                        int n;
                        while ((n = zis.read(buf)) > 0) bos.write(buf, 0, n);
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private static void parsePackJson(File pack, PackConfig cfg) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(pack), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        String json = sb.toString();
        cfg.version = readString(json, "version", cfg.version);
        cfg.skyTop = readColor(json, "skyTop", cfg.skyTop);
        cfg.skyBottom = readColor(json, "skyBottom", cfg.skyBottom);
        cfg.fogColor = readColor(json, "fogColor", cfg.fogColor);
        cfg.moveSpeed = readFloat(json, "moveSpeed", cfg.moveSpeed);
        cfg.jumpPower = readFloat(json, "jumpPower", cfg.jumpPower);
        cfg.gravity = readFloat(json, "gravity", cfg.gravity);
        cfg.cloudHeight = readFloat(json, "cloudHeight", cfg.cloudHeight);
        cfg.tintGrass = readHexColor(json, "tintGrass", cfg.tintGrass);
        cfg.tintStone = readHexColor(json, "tintStone", cfg.tintStone);
        cfg.tintBrick = readHexColor(json, "tintBrick", cfg.tintBrick);
        cfg.tintCrystal = readHexColor(json, "tintCrystal", cfg.tintCrystal);
    }

    // Tiny JSON helpers (no baggage - no org.json dependency required beyond Android)
    private static String readString(String json, String key, String def) {
        try {
            String k = "\"" + key + "\"";
            int i = json.indexOf(k);
            if (i < 0) return def;
            int c = json.indexOf(':', i + k.length());
            if (c < 0) return def;
            int q1 = json.indexOf('"', c + 1);
            if (q1 < 0) return def;
            int q2 = json.indexOf('"', q1 + 1);
            if (q2 < 0) return def;
            return json.substring(q1 + 1, q2);
        } catch (Throwable t) { return def; }
    }

    private static float readFloat(String json, String key, float def) {
        try {
            String k = "\"" + key + "\"";
            int i = json.indexOf(k);
            if (i < 0) return def;
            int c = json.indexOf(':', i + k.length());
            if (c < 0) return def;
            int end = c + 1;
            while (end < json.length() && " \t\n\r".indexOf(json.charAt(end)) >= 0) end++;
            int start = end;
            while (end < json.length() && "0123456789.+-eE".indexOf(json.charAt(end)) >= 0) end++;
            if (end > start) return Float.parseFloat(json.substring(start, end).trim());
        } catch (Throwable ignored) {}
        return def;
    }

    private static float[] readColor(String json, String key, float[] def) {
        try {
            String k = "\"" + key + "\"";
            int i = json.indexOf(k);
            if (i < 0) return def;
            int a = json.indexOf('[', i);
            int b = json.indexOf(']', a);
            if (a < 0 || b < 0) return def;
            String[] parts = json.substring(a + 1, b).split(",");
            if (parts.length < 3) return def;
            return new float[]{
                Float.parseFloat(parts[0].trim()),
                Float.parseFloat(parts[1].trim()),
                Float.parseFloat(parts[2].trim())
            };
        } catch (Throwable t) { return def; }
    }

    private static int readHexColor(String json, String key, int def) {
        String s = readString(json, key, null);
        if (s == null) return def;
        try {
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() == 6) return (int) Long.parseLong(s, 16) | 0xFF000000;
            if (s.length() == 8) return (int) Long.parseLong(s, 16);
        } catch (Throwable ignored) {}
        return def;
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static void copyRecursive(File src, File dst) throws Exception {
        if (src.isDirectory()) {
            dst.mkdirs();
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copyRecursive(k, new File(dst, k.getName()));
        } else {
            File parent = dst.getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream in = new FileInputStream(src);
                 FileOutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        }
    }
}
