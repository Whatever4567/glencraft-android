package com.glencraft.full;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safely unpacks a .zip update pack into updates/active.
 * - zip-slip protected (rejects .., absolute paths, drive letters, backslash tricks)
 * - if every file sits inside one single top-level folder, that folder is stripped
 * - unpacks to a staging folder first, then swaps it in, so a broken zip never leaves a half update
 * Pure Java so it can be unit-tested on a desktop JVM.
 */
public final class UpdatePack {
    public static final class Result {
        public int files;
        public long bytes;
        public String strippedRoot;
    }

    private UpdatePack() {}

    static String normalize(String name) throws IOException {
        String n = name.replace('\\', '/');
        if (n.startsWith("/") || n.matches("^[A-Za-z]:.*")) throw new IOException("Unsafe path in zip: " + name);
        List<String> segs = new ArrayList<String>();
        for (String s : n.split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) throw new IOException("Unsafe path in zip: " + name);
            segs.add(s);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : segs) { if (sb.length() > 0) sb.append('/'); sb.append(s); }
        return sb.toString();
    }

    public static Result install(InputStream zip, File updatesRoot) throws IOException {
        File staging = new File(updatesRoot, "staging");
        File active = new File(updatesRoot, "active");
        deleteTree(staging);
        if (!staging.mkdirs()) throw new IOException("Cannot create staging folder");
        List<String> names = new ArrayList<String>();
        long total = 0;
        ZipInputStream zin = new ZipInputStream(new BufferedInputStream(zip));
        try {
            ZipEntry e;
            byte[] buf = new byte[64 * 1024];
            String stageCanon = staging.getCanonicalPath();
            while ((e = zin.getNextEntry()) != null) {
                String rel = normalize(e.getName());
                if (rel.isEmpty()) continue;
                if (rel.startsWith("__MACOSX/") || rel.equals("__MACOSX")) continue;
                File out = new File(staging, rel);
                if (!out.getCanonicalPath().startsWith(stageCanon + File.separator)) throw new IOException("Unsafe path in zip: " + e.getName());
                if (e.isDirectory()) { out.mkdirs(); continue; }
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                OutputStream fo = new BufferedOutputStream(new FileOutputStream(out));
                try {
                    int n;
                    while ((n = zin.read(buf)) > 0) { fo.write(buf, 0, n); total += n; }
                } finally { fo.close(); }
                names.add(rel);
            }
        } catch (IOException ex) {
            deleteTree(staging);
            throw ex;
        } finally {
            zin.close();
        }
        if (names.isEmpty()) { deleteTree(staging); throw new IOException("The zip has no files inside"); }

        Result res = new Result();
        // Strip a single shared top-level folder (e.g. glencraft-update/index.html).
        Set<String> tops = new HashSet<String>();
        boolean allNested = true;
        for (String n : names) {
            int i = n.indexOf('/');
            if (i < 0) { allNested = false; break; }
            tops.add(n.substring(0, i));
        }
        if (allNested && tops.size() == 1) {
            String top = tops.iterator().next();
            File inner = new File(staging, top);
            File lifted = new File(updatesRoot, "lifted");
            deleteTree(lifted);
            if (!inner.renameTo(lifted)) throw new IOException("Cannot unwrap update folder");
            deleteTree(staging);
            if (!lifted.renameTo(staging)) throw new IOException("Cannot unwrap update folder");
            res.strippedRoot = top;
        }
        // Swap staging into active.
        File old = new File(updatesRoot, "old");
        deleteTree(old);
        if (active.exists() && !active.renameTo(old)) { deleteTree(staging); throw new IOException("Cannot replace old update"); }
        if (!staging.renameTo(active)) {
            if (old.exists()) old.renameTo(active);
            throw new IOException("Cannot activate update");
        }
        deleteTree(old);
        res.files = names.size();
        res.bytes = total;
        return res;
    }

    public static void reset(File updatesRoot) {
        deleteTree(new File(updatesRoot, "active"));
        deleteTree(new File(updatesRoot, "staging"));
        deleteTree(new File(updatesRoot, "old"));
        deleteTree(new File(updatesRoot, "lifted"));
    }

    public static boolean hasActiveUpdate(File updatesRoot) {
        File a = new File(updatesRoot, "active");
        String[] l = a.list();
        return l != null && l.length > 0;
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
