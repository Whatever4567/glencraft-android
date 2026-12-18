package com.glencraft.full;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tiny loopback HTTP server that serves the bundled Glencraft files.
 * Order: filesDir/updates/active/<path> first (imported update packs win), then the bundled assets.
 * Pure Java (no Android classes) so it can be unit-tested on a desktop JVM.
 */
public final class LocalAssetServer {
    /** Opens a bundled file by path relative to the web root, or returns null if missing. */
    public interface AssetSource {
        InputStream open(String path) throws IOException;
        /** Length in bytes, or -1 if unknown. */
        long length(String path);
    }

    private final AssetSource bundled;
    private final File updatesDir;
    private ServerSocket socket;
    private ExecutorService pool;
    private volatile boolean running;
    private int port = -1;

    public LocalAssetServer(AssetSource bundled, File updatesDir) {
        this.bundled = bundled;
        this.updatesDir = updatesDir;
    }

    static final class AcceptTask implements Runnable {
        private final LocalAssetServer s;
        AcceptTask(LocalAssetServer s) { this.s = s; }
        public void run() { s.acceptLoop(); }
    }

    static final class ClientTask implements Runnable {
        private final LocalAssetServer s;
        private final java.net.Socket c;
        ClientTask(LocalAssetServer s, java.net.Socket c) { this.s = s; this.c = c; }
        public void run() { s.handle(c); }
    }

    public synchronized int start() throws IOException {
        if (running) return port;
        socket = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        port = socket.getLocalPort();
        pool = Executors.newFixedThreadPool(6);
        running = true;
        Thread t = new Thread(new AcceptTask(this), "glencraft-http-accept");
        t.setDaemon(true);
        t.start();
        return port;
    }

    public int getPort() { return port; }

    public String baseUrl() { return "http://127.0.0.1:" + port + "/"; }

    public synchronized void stop() {
        running = false;
        closeQuietly(socket);
        if (pool != null) pool.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket c = socket.accept();
                pool.execute(new ClientTask(this, c));
            } catch (IOException e) {
                if (!running) return;
            } catch (RuntimeException e) {
                if (!running) return;
            }
        }
    }

    private void handle(Socket c) {
        try {
            c.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(c.getInputStream());
            OutputStream out = new BufferedOutputStream(c.getOutputStream(), 64 * 1024);
            // Keep-alive: serve requests until the client closes or asks to close.
            while (running) {
                String reqLine = readLine(in);
                if (reqLine == null || reqLine.isEmpty()) break;
                Map<String, String> headers = new HashMap<String, String>();
                String h;
                while ((h = readLine(in)) != null && !h.isEmpty()) {
                    int i = h.indexOf(':');
                    if (i > 0) headers.put(h.substring(0, i).trim().toLowerCase(Locale.US), h.substring(i + 1).trim());
                }
                String[] parts = reqLine.split(" ");
                boolean keep = !"close".equalsIgnoreCase(headers.get("connection"));
                if (parts.length < 2) { sendSimple(out, 400, "Bad Request"); break; }
                String method = parts[0].toUpperCase(Locale.US);
                if (!method.equals("GET") && !method.equals("HEAD")) {
                    sendSimple(out, 405, "Method Not Allowed");
                    break;
                }
                serve(method, parts[1], headers, out, keep);
                out.flush();
                if (!keep) break;
            }
        } catch (IOException ignored) {
        } finally {
            closeQuietly(c);
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(128);
        int ch;
        while ((ch = in.read()) != -1) {
            if (ch == '\n') break;
            if (ch != '\r') b.write(ch);
            if (b.size() > 16 * 1024) throw new IOException("header too long");
        }
        if (ch == -1 && b.size() == 0) return null;
        return new String(b.toByteArray(), "ISO-8859-1");
    }

    /** Turns a request target into a safe relative path, or null if it is unsafe. */
    public static String cleanPath(String target) {
        String p = target;
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        int f = p.indexOf('#');
        if (f >= 0) p = p.substring(0, f);
        if (p.startsWith("http://") || p.startsWith("https://")) {
            int s = p.indexOf('/', p.indexOf("//") + 2);
            p = s >= 0 ? p.substring(s) : "/";
        }
        try { p = URLDecoder.decode(p.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { return null; }
        if (p.indexOf('\0') >= 0 || p.indexOf('\\') >= 0) return null;
        if (!p.startsWith("/")) return null;
        StringBuilder sb = new StringBuilder();
        for (String seg : p.split("/")) {
            if (seg.isEmpty() || seg.equals(".")) continue;
            if (seg.equals("..")) return null;
            if (sb.length() > 0) sb.append('/');
            sb.append(seg);
        }
        String rel = sb.toString();
        if (rel.isEmpty() || p.endsWith("/")) rel = rel.isEmpty() ? "index.html" : rel + "/index.html";
        return rel;
    }

    private static final class Res {
        InputStream in; long len; boolean updated;
    }

    private Res openRes(String rel) throws IOException {
        if (updatesDir != null) {
            File u = new File(updatesDir, rel);
            String base = updatesDir.getCanonicalPath();
            if (u.isFile() && u.getCanonicalPath().startsWith(base + File.separator)) {
                Res r = new Res();
                r.in = new BufferedInputStream(new FileInputStream(u));
                r.len = u.length();
                r.updated = true;
                return r;
            }
        }
        InputStream a = null;
        try { a = bundled.open(rel); } catch (IOException e) { a = null; }
        if (a == null) return null;
        Res r = new Res();
        r.in = new BufferedInputStream(a);
        r.len = bundled.length(rel);
        return r;
    }

    private void serve(String method, String target, Map<String, String> headers, OutputStream out, boolean keep) throws IOException {
        String rel = cleanPath(target);
        if (rel == null) { sendSimple(out, 403, "Forbidden"); return; }
        Res r = openRes(rel);
        if (r == null && !rel.contains(".")) {
            // SPA-style fallback for extension-less paths
            r = openRes(rel + "/index.html");
        }
        if (r == null) { sendSimple(out, 404, "Not Found"); return; }
        try {
            long total = r.len;
            long start = 0, end = total - 1;
            boolean partial = false;
            String range = headers.get("range");
            if (range != null && total >= 0 && range.startsWith("bytes=")) {
                String spec = range.substring(6).trim();
                int dash = spec.indexOf('-');
                if (dash >= 0 && spec.indexOf(',') < 0) {
                    try {
                        String a = spec.substring(0, dash).trim(), b = spec.substring(dash + 1).trim();
                        if (a.isEmpty()) { // suffix: last N bytes
                            long n = Long.parseLong(b);
                            start = Math.max(0, total - n);
                            end = total - 1;
                        } else {
                            start = Long.parseLong(a);
                            end = b.isEmpty() ? total - 1 : Math.min(Long.parseLong(b), total - 1);
                        }
                        if (start > end || start >= total) {
                            String hd = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */" + total
                                    + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
                            out.write(hd.getBytes("ISO-8859-1"));
                            return;
                        }
                        partial = true;
                    } catch (NumberFormatException e) { partial = false; start = 0; end = total - 1; }
                }
            }
            String mime = mimeFor(rel);
            StringBuilder hd = new StringBuilder();
            hd.append(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            hd.append("Content-Type: ").append(mime).append("\r\n");
            hd.append("Cache-Control: no-store, no-cache, must-revalidate\r\n");
            hd.append("Accept-Ranges: bytes\r\n");
            if (partial) hd.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n");
            long bodyLen = total >= 0 ? (end - start + 1) : -1;
            if (bodyLen >= 0) hd.append("Content-Length: ").append(bodyLen).append("\r\n");
            else hd.append("Connection: close\r\n");
            if (bodyLen >= 0) hd.append(keep ? "Connection: keep-alive\r\n" : "Connection: close\r\n");
            hd.append("\r\n");
            out.write(hd.toString().getBytes("ISO-8859-1"));
            if (method.equals("HEAD")) return;
            long skip = start;
            while (skip > 0) {
                long s = r.in.skip(skip);
                if (s <= 0) { if (r.in.read() == -1) break; s = 1; }
                skip -= s;
            }
            byte[] buf = new byte[64 * 1024];
            long left = bodyLen >= 0 ? bodyLen : Long.MAX_VALUE;
            while (left > 0) {
                int n = r.in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) break;
                out.write(buf, 0, n);
                left -= n;
            }
        } finally {
            closeQuietly(r.in);
        }
    }

    private static void sendSimple(OutputStream out, int code, String msg) throws IOException {
        byte[] body = msg.getBytes("UTF-8");
        String hd = "HTTP/1.1 " + code + " " + msg + "\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(hd.getBytes("ISO-8859-1"));
        out.write(body);
        out.flush();
    }

    public static String mimeFor(String path) {
        String p = path.toLowerCase(Locale.US);
        int dot = p.lastIndexOf('.');
        String ext = dot >= 0 ? p.substring(dot + 1) : "";
        if (ext.equals("html") || ext.equals("htm")) return "text/html; charset=utf-8";
        if (ext.equals("js") || ext.equals("mjs")) return "text/javascript; charset=utf-8";
        if (ext.equals("css")) return "text/css; charset=utf-8";
        if (ext.equals("json")) return "application/json; charset=utf-8";
        if (ext.equals("webmanifest")) return "application/manifest+json";
        if (ext.equals("png")) return "image/png";
        if (ext.equals("jpg") || ext.equals("jpeg")) return "image/jpeg";
        if (ext.equals("webp")) return "image/webp";
        if (ext.equals("svg")) return "image/svg+xml";
        if (ext.equals("gif")) return "image/gif";
        if (ext.equals("ico")) return "image/x-icon";
        if (ext.equals("glb")) return "model/gltf-binary";
        if (ext.equals("gltf")) return "model/gltf+json";
        if (ext.equals("mp3")) return "audio/mpeg";
        if (ext.equals("ogg") || ext.equals("oga")) return "audio/ogg";
        if (ext.equals("wav")) return "audio/wav";
        if (ext.equals("m4a")) return "audio/mp4";
        if (ext.equals("mp4")) return "video/mp4";
        if (ext.equals("webm")) return "video/webm";
        if (ext.equals("wasm")) return "application/wasm";
        if (ext.equals("woff")) return "font/woff";
        if (ext.equals("woff2")) return "font/woff2";
        if (ext.equals("ttf")) return "font/ttf";
        if (ext.equals("txt")) return "text/plain; charset=utf-8";
        return "application/octet-stream";
    }

    static void closeQuietly(Closeable c) { if (c != null) try { c.close(); } catch (IOException ignored) {} }
    static void closeQuietly(Socket c) { if (c != null) try { c.close(); } catch (IOException ignored) {} }
    static void closeQuietly(ServerSocket c) { if (c != null) try { c.close(); } catch (IOException ignored) {} }
}
