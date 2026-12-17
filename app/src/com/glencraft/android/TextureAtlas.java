package com.glencraft.android;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

/**
 * Crisp 64x64 procedural Highland block atlas (GL_NEAREST).
 * Supports UpdatePack PNG overrides composited into the atlas.
 */
public final class TextureAtlas {
    public static final int TILE = 64;
    public static final int COLS = 4;
    public static final int ROWS = 4;
    public static final int ATLAS_W = TILE * COLS;
    public static final int ATLAS_H = TILE * ROWS;

    // Atlas slots: top/side variants packed
    // 0 grass_top, 1 grass_side, 2 dirt, 3 stone
    // 4 brick, 5 wood, 6 leaves, 7 water
    // 8 sand, 9 snow, 10 crystal, 11 wood_top
    public static final int SLOT_GRASS_TOP = 0;
    public static final int SLOT_GRASS_SIDE = 1;
    public static final int SLOT_DIRT = 2;
    public static final int SLOT_STONE = 3;
    public static final int SLOT_BRICK = 4;
    public static final int SLOT_WOOD = 5;
    public static final int SLOT_LEAVES = 6;
    public static final int SLOT_WATER = 7;
    public static final int SLOT_SAND = 8;
    public static final int SLOT_SNOW = 9;
    public static final int SLOT_CRYSTAL = 10;
    public static final int SLOT_WOOD_TOP = 11;

    private int texId;
    private final int[] pixels = new int[ATLAS_W * ATLAS_H];
    private UpdatePack.PackConfig pack;

    public TextureAtlas() {
        generateDefaults();
    }

    public void applyPack(UpdatePack.PackConfig cfg) {
        this.pack = cfg;
        generateDefaults();
        if (cfg != null) {
            overlayPng(cfg.textureDir, "grass_top.png", SLOT_GRASS_TOP);
            overlayPng(cfg.textureDir, "grass_side.png", SLOT_GRASS_SIDE);
            overlayPng(cfg.textureDir, "dirt.png", SLOT_DIRT);
            overlayPng(cfg.textureDir, "stone.png", SLOT_STONE);
            overlayPng(cfg.textureDir, "brick.png", SLOT_BRICK);
            overlayPng(cfg.textureDir, "wood.png", SLOT_WOOD);
            overlayPng(cfg.textureDir, "leaves.png", SLOT_LEAVES);
            overlayPng(cfg.textureDir, "water.png", SLOT_WATER);
            overlayPng(cfg.textureDir, "sand.png", SLOT_SAND);
            overlayPng(cfg.textureDir, "snow.png", SLOT_SNOW);
            overlayPng(cfg.textureDir, "crystal.png", SLOT_CRYSTAL);
            if (cfg.tintGrass != 0) tintSlot(SLOT_GRASS_TOP, cfg.tintGrass);
            if (cfg.tintStone != 0) tintSlot(SLOT_STONE, cfg.tintStone);
            if (cfg.tintBrick != 0) tintSlot(SLOT_BRICK, cfg.tintBrick);
            if (cfg.tintCrystal != 0) tintSlot(SLOT_CRYSTAL, cfg.tintCrystal);
        }
    }

    private void overlayPng(File dir, String name, int slot) {
        if (dir == null) return;
        try {
            File f = new File(dir, name);
            if (!f.isFile()) return;
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bmp == null) return;
            Bitmap scaled = Bitmap.createScaledBitmap(bmp, TILE, TILE, false);
            int[] row = new int[TILE * TILE];
            scaled.getPixels(row, 0, TILE, 0, 0, TILE, TILE);
            blitSlot(slot, row);
            if (scaled != bmp) scaled.recycle();
            bmp.recycle();
        } catch (Throwable ignored) {}
    }

    private void tintSlot(int slot, int argb) {
        int ox = (slot % COLS) * TILE;
        int oy = (slot / COLS) * TILE;
        float tr = ((argb >> 16) & 255) / 255f;
        float tg = ((argb >> 8) & 255) / 255f;
        float tb = (argb & 255) / 255f;
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                int i = (oy + y) * ATLAS_W + (ox + x);
                int c = pixels[i];
                int a = (c >>> 24) & 255;
                int r = (int) (((c >> 16) & 255) * tr);
                int g = (int) (((c >> 8) & 255) * tg);
                int b = (int) ((c & 255) * tb);
                pixels[i] = (a << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
            }
        }
    }

    public void generateDefaults() {
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xFF000000;
        // Rich multi-octave Scottish grass top
        genGrassTop(SLOT_GRASS_TOP);
        genGrassSide(SLOT_GRASS_SIDE);
        genDirt(SLOT_DIRT);
        genStone(SLOT_STONE);
        genBrick(SLOT_BRICK);
        genWood(SLOT_WOOD);
        genLeaves(SLOT_LEAVES);
        genWater(SLOT_WATER);
        genSand(SLOT_SAND);
        genSnow(SLOT_SNOW);
        genCrystal(SLOT_CRYSTAL);
        genWoodTop(SLOT_WOOD_TOP);
    }

    public int upload() {
        if (texId != 0) {
            int[] del = new int[]{texId};
            try { GLES20.glDeleteTextures(1, del, 0); } catch (Throwable ignored) {}
        }
        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        texId = ids[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        IntBuffer buf = ByteBuffer.allocateDirect(pixels.length * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        // Android Bitmap is ARGB; GLES expects RGBA in GLUtils - upload via Bitmap for correctness
        Bitmap bmp = Bitmap.createBitmap(ATLAS_W, ATLAS_H, Bitmap.Config.ARGB_8888);
        bmp.setPixels(pixels, 0, ATLAS_W, 0, 0, ATLAS_W, ATLAS_H);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        bmp.recycle();
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        return texId;
    }

    public int getTexId() { return texId; }

    /** Export raw ARGB pixels for software preview renderer. */
    public int[] copyPixels() {
        return pixels.clone();
    }

    public static float[] uvFor(byte blockId, int face) {
        int slot = slotFor(blockId, face);
        int col = slot % COLS;
        int row = slot / COLS;
        float u0 = col / (float) COLS;
        float v0 = row / (float) ROWS;
        float u1 = (col + 1) / (float) COLS;
        float v1 = (row + 1) / (float) ROWS;
        // Inset half texel to avoid bleeding
        float px = 0.5f / ATLAS_W;
        float py = 0.5f / ATLAS_H;
        return new float[]{u0 + px, v0 + py, u1 - px, v1 - py};
    }

    public static int slotFor(byte id, int face) {
        switch (id) {
            case Blocks.GRASS:
                return (face == 0) ? SLOT_GRASS_TOP : (face == 1 ? SLOT_DIRT : SLOT_GRASS_SIDE);
            case Blocks.DIRT: return SLOT_DIRT;
            case Blocks.STONE: return SLOT_STONE;
            case Blocks.BRICK: return SLOT_BRICK;
            case Blocks.WOOD: return (face == 0 || face == 1) ? SLOT_WOOD_TOP : SLOT_WOOD;
            case Blocks.LEAVES: return SLOT_LEAVES;
            case Blocks.WATER: return SLOT_WATER;
            case Blocks.SAND: return SLOT_SAND;
            case Blocks.SNOW: return SLOT_SNOW;
            case Blocks.CRYSTAL: return SLOT_CRYSTAL;
            default: return SLOT_STONE;
        }
    }

    private void blitSlot(int slot, int[] tile) {
        int ox = (slot % COLS) * TILE;
        int oy = (slot / COLS) * TILE;
        for (int y = 0; y < TILE; y++) {
            System.arraycopy(tile, y * TILE, pixels, (oy + y) * ATLAS_W + ox, TILE);
        }
    }

    private void put(int slot, int lx, int ly, int argb) {
        int ox = (slot % COLS) * TILE + lx;
        int oy = (slot / COLS) * TILE + ly;
        pixels[oy * ATLAS_W + ox] = argb;
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
    private static int rgb(int r, int g, int b) { return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b); }
    private static float n2(int x, int y, int s) {
        int n = x * 374761393 + y * 668265263 + s * 982451653;
        n = (n ^ (n >> 13)) * 1274126177;
        return ((n ^ (n >> 16)) & 0x7fffffff) / (float) 0x7fffffff;
    }
    private static float fbm(float x, float y, int s, int oct) {
        float a = 1, f = 1, sum = 0, norm = 0;
        for (int i = 0; i < oct; i++) {
            int ix = (int) Math.floor(x * f);
            int iy = (int) Math.floor(y * f);
            float fx = x * f - ix, fy = y * f - iy;
            fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
            float v00 = n2(ix, iy, s + i * 17);
            float v10 = n2(ix + 1, iy, s + i * 17);
            float v01 = n2(ix, iy + 1, s + i * 17);
            float v11 = n2(ix + 1, iy + 1, s + i * 17);
            float v = v00 + (v10 - v00) * fx + (v01 - v00) * fy + (v11 - v10 - v01 + v00) * fx * fy;
            sum += v * a; norm += a; a *= 0.5f; f *= 2f;
        }
        return sum / norm;
    }

    private void genGrassTop(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float blade = fbm(x * 0.35f, y * 0.35f, 11, 5);
            float clover = fbm(x * 0.9f + 9, y * 0.9f, 44, 3);
            int r = (int) (28 + blade * 40 + clover * 10);
            int g = (int) (95 + blade * 90 + clover * 25);
            int b = (int) (28 + blade * 30);
            // Fine blade streaks
            if (((x + y * 3) % 7) == 0) g = clamp(g + 18);
            if (clover > 0.72f) { r = clamp(r + 20); g = clamp(g + 10); b = clamp(b + 30); }
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genGrassSide(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float fringe = (y < 14) ? (1f - y / 14f) : 0f;
            float dirtN = fbm(x * 0.2f, y * 0.2f, 7, 4);
            int r, g, b;
            if (fringe > 0.05f) {
                float blade = fbm(x * 0.4f, y * 0.5f, 19, 4);
                r = (int) (30 + blade * 35);
                g = (int) (90 + blade * 80 + fringe * 40);
                b = (int) (25 + blade * 20);
            } else {
                r = (int) (78 + dirtN * 40);
                g = (int) (52 + dirtN * 28);
                b = (int) (28 + dirtN * 18);
            }
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genDirt(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float n = fbm(x * 0.25f, y * 0.25f, 3, 5);
            float peb = fbm(x * 0.8f, y * 0.8f, 21, 2);
            int r = (int) (72 + n * 50 + (peb > 0.7f ? 20 : 0));
            int g = (int) (48 + n * 30);
            int b = (int) (26 + n * 18);
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genStone(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float n = fbm(x * 0.18f, y * 0.18f, 55, 5);
            float crack = fbm(x * 0.55f + 3, y * 0.55f, 66, 3);
            float speck = n2(x, y, 99);
            int base = (int) (105 + n * 55);
            if (crack > 0.78f) base -= 35;
            if (speck > 0.92f) base += 25;
            // Mortar-ish darker veins
            if (Math.abs(Math.sin(x * 0.4 + y * 0.15)) > 0.97) base -= 20;
            put(slot, x, y, rgb(base, base - 2, base - 6));
        }
    }

    private void genBrick(int slot) {
        int bw = 16, bh = 8;
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            int row = y / bh;
            int ox = (row % 2 == 0) ? 0 : bw / 2;
            int bx = (x + ox) % bw;
            int by = y % bh;
            boolean mortar = bx == 0 || by == 0 || bx == bw - 1 || by == bh - 1;
            float var = fbm((x + ox) * 0.2f, y * 0.2f, 31, 3);
            if (mortar) {
                int m = (int) (150 + var * 20);
                put(slot, x, y, rgb(m, m - 5, m - 10));
            } else {
                int r = (int) (145 + var * 45);
                int g = (int) (55 + var * 25);
                int b = (int) (42 + var * 18);
                // Recessed edge shade
                if (bx == 1 || by == 1) { r -= 25; g -= 15; b -= 10; }
                if (bx == bw - 2 || by == bh - 2) { r += 15; g += 8; }
                put(slot, x, y, rgb(r, g, b));
            }
        }
    }

    private void genWood(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float grain = (float) Math.sin(x * 0.55 + fbm(x * 0.1f, y * 0.3f, 8, 3) * 4);
            float bark = fbm(x * 0.3f, y * 0.15f, 12, 4);
            int r = (int) (68 + bark * 40 + grain * 12);
            int g = (int) (42 + bark * 28 + grain * 8);
            int b = (int) (22 + bark * 16);
            // Vertical ribbing
            if ((x % 5) == 0) { r -= 18; g -= 12; b -= 8; }
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genWoodTop(int slot) {
        float cx = TILE * 0.5f, cy = TILE * 0.5f;
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float d = (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
            float ring = (float) Math.sin(d * 0.55) * 0.5f + 0.5f;
            float n = fbm(x * 0.2f, y * 0.2f, 40, 3);
            int r = (int) (110 + ring * 40 + n * 20);
            int g = (int) (78 + ring * 30 + n * 12);
            int b = (int) (40 + ring * 15);
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genLeaves(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float n = fbm(x * 0.4f, y * 0.4f, 77, 4);
            float needle = fbm(x * 1.2f, y * 1.2f, 88, 2);
            int r = (int) (18 + n * 30);
            int g = (int) (70 + n * 70 + needle * 20);
            int b = (int) (22 + n * 25);
            if (needle > 0.65f) g = clamp(g + 25);
            // Sparse holes for leafiness (still opaque for mesh)
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genWater(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float wave = (float) Math.sin(x * 0.35 + y * 0.2) * 0.5f + 0.5f;
            float n = fbm(x * 0.25f, y * 0.25f, 50, 4);
            int r = (int) (20 + wave * 25 + n * 15);
            int g = (int) (70 + wave * 50 + n * 25);
            int b = (int) (140 + wave * 70 + n * 40);
            put(slot, x, y, 0xCC000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b));
        }
    }

    private void genSand(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float n = fbm(x * 0.3f, y * 0.3f, 15, 4);
            float wet = fbm(x * 0.1f + 2, y * 0.1f, 16, 2);
            int r = (int) (190 + n * 40 - wet * 30);
            int g = (int) (170 + n * 30 - wet * 20);
            int b = (int) (120 + n * 25 - wet * 10);
            put(slot, x, y, rgb(r, g, b));
        }
    }

    private void genSnow(int slot) {
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float n = fbm(x * 0.4f, y * 0.4f, 60, 3);
            int v = (int) (230 + n * 25);
            put(slot, x, y, rgb(v, v, clamp(v + 5)));
        }
    }

    private void genCrystal(int slot) {
        float cx = TILE * 0.5f, cy = TILE * 0.5f;
        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
            float dx = (x - cx) / cx, dy = (y - cy) / cy;
            float ang = (float) Math.atan2(dy, dx);
            float facet = (float) Math.abs(Math.sin(ang * 3.0)) ;
            float rad = (float) Math.sqrt(dx * dx + dy * dy);
            float glow = Math.max(0f, 1f - rad);
            int r = (int) (120 + facet * 80 + glow * 60);
            int g = (int) (40 + facet * 40 + glow * 30);
            int b = (int) (180 + facet * 60 + glow * 50);
            // Cyan edge highlight
            if (rad > 0.75f && rad < 0.95f) { r = clamp(r + 40); g = clamp(g + 100); b = 255; }
            put(slot, x, y, rgb(r, g, b));
        }
    }
}
