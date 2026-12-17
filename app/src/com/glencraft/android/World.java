package com.glencraft.android;

/**
 * Chunked Highland voxel world: rolling hills, loch basin, pines, stone cottage.
 * Size: WORLD_CHUNKS x WORLD_CHUNKS of CHUNK_SIZE^2 x HEIGHT.
 */
public final class World {
    public static final int CHUNK_SIZE = 16;
    public static final int HEIGHT = 64;
    public static final int WORLD_CHUNKS = 8; // 128x128 surface
    public static final int SIZE = WORLD_CHUNKS * CHUNK_SIZE;

    public final byte[] blocks; // SIZE * HEIGHT * SIZE, index = (y * SIZE + z) * SIZE + x
    public final Chunk[] chunks;
    public final int spawnX;
    public final int spawnY;
    public final int spawnZ;
    public final int lochCx;
    public final int lochCz;
    public final int waterLevel;

    public World(int seed) {
        blocks = new byte[SIZE * HEIGHT * SIZE];
        chunks = new Chunk[WORLD_CHUNKS * WORLD_CHUNKS];
        Noise noise = new Noise(seed);

        // Loch centre slightly south-east of map centre
        lochCx = SIZE / 2 + 8;
        lochCz = SIZE / 2 + 12;
        waterLevel = 28;

        // Terrain pass
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                float nx = x * 0.035f;
                float nz = z * 0.035f;
                float hNoise = noise.fbm(nx, nz, 4);
                float base = 26f + hNoise * 14f;

                // Loch basin depression (elliptical Highland loch)
                float dx = (x - lochCx) / 18f;
                float dz = (z - lochCz) / 14f;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);
                float basin = Math.max(0f, 1f - dist);
                basin = basin * basin;
                base -= basin * 16f;

                // Gentle highland ridge (kept out of deep loch floor)
                float ridge = noise.fbm(nx * 0.4f + 20f, nz * 0.4f + 20f, 2);
                if (dist > 0.85f) base += ridge * 3f;

                int h = Math.max(4, Math.min(HEIGHT - 6, Math.round(base)));
                // Guarantee loch bed sits under the waterline
                if (dist < 1.0f) {
                    int bed = waterLevel - 2 - Math.round((1f - dist) * 4f);
                    if (h > bed) h = Math.max(4, bed);
                }

                for (int y = 0; y <= h; y++) {
                    byte id;
                    if (y == h) {
                        if (h <= waterLevel + 1 && dist < 1.25f) id = Blocks.SAND;
                        else if (h >= 40) id = Blocks.SNOW;
                        else id = Blocks.GRASS;
                    } else if (y >= h - 3) {
                        id = Blocks.DIRT;
                    } else {
                        id = Blocks.STONE;
                    }
                    setBlock(x, y, z, id);
                }

                // Fill loch water
                if (dist < 1.0f) {
                    for (int y = h + 1; y <= waterLevel; y++) {
                        setBlock(x, y, z, Blocks.WATER);
                    }
                }
            }
        }

        // Pine clusters
        placePines(noise);

        // Starter Scottish stone cottage near spawn
        int cottageX = SIZE / 2 - 10;
        int cottageZ = SIZE / 2 - 6;
        int ground = surfaceY(cottageX, cottageZ);
        buildCottage(cottageX, ground, cottageZ);

        // Crystal outcrop near loch shore
        int cx = lochCx - 14;
        int cz = lochCz - 10;
        int cy = surfaceY(cx, cz) + 1;
        for (int i = 0; i < 5; i++) {
            setBlock(cx + (i % 2), cy + i / 2, cz, Blocks.CRYSTAL);
        }

        // Path of stone from cottage toward loch
        int pathStartX = cottageX + 3;
        int pathStartZ = cottageZ + 4;
        for (int i = 0; i < 18; i++) {
            int px = pathStartX + i;
            int pz = pathStartZ + (i / 3);
            int py = surfaceY(px, pz);
            if (py > 0) setBlock(px, py, pz, Blocks.STONE);
            if (inBounds(px, py, pz + 1)) {
                int py2 = surfaceY(px, pz + 1);
                if (py2 > 0) setBlock(px, py2, pz + 1, Blocks.STONE);
            }
        }

        spawnX = cottageX + 6;
        spawnZ = cottageZ + 8;
        spawnY = surfaceY(spawnX, spawnZ) + 2;

        // Build chunk meshes
        for (int cz2 = 0; cz2 < WORLD_CHUNKS; cz2++) {
            for (int cx2 = 0; cx2 < WORLD_CHUNKS; cx2++) {
                Chunk c = new Chunk(this, cx2, cz2);
                c.buildMesh();
                chunks[cz2 * WORLD_CHUNKS + cx2] = c;
            }
        }
    }

    private void placePines(Noise noise) {
        for (int z = 6; z < SIZE - 6; z += 5) {
            for (int x = 6; x < SIZE - 6; x += 5) {
                float n = noise.value2(x * 0.17f, z * 0.17f);
                if (n < 0.62f) continue;
                float dx = (x - lochCx) / 18f;
                float dz = (z - lochCz) / 14f;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);
                if (dist < 1.05f) continue;
                int y = surfaceY(x, z);
                if (y <= waterLevel + 1 || y >= 42) continue;
                if (getBlock(x, y, z) != Blocks.GRASS) continue;
                int trunkH = 4 + (int) (noise.hashish(x, z) * 3);
                for (int t = 1; t <= trunkH; t++) {
                    setBlock(x, y + t, z, Blocks.WOOD);
                }
                int top = y + trunkH;
                for (int ly = -1; ly <= 2; ly++) {
                    int r = (ly >= 1) ? 1 : 2;
                    for (int dz2 = -r; dz2 <= r; dz2++) {
                        for (int dx2 = -r; dx2 <= r; dx2++) {
                            if (Math.abs(dx2) == r && Math.abs(dz2) == r) continue;
                            setBlock(x + dx2, top + ly, z + dz2, Blocks.LEAVES);
                        }
                    }
                }
                setBlock(x, top + 3, z, Blocks.LEAVES);
            }
        }
    }

    private void buildCottage(int x, int ground, int z) {
        int w = 5, d = 4, h = 3;
        // Floor
        for (int dz = 0; dz < d; dz++) {
            for (int dx = 0; dx < w; dx++) {
                setBlock(x + dx, ground, z + dz, Blocks.STONE);
            }
        }
        // Walls
        for (int y = 1; y <= h; y++) {
            for (int dz = 0; dz < d; dz++) {
                for (int dx = 0; dx < w; dx++) {
                    boolean edge = dx == 0 || dx == w - 1 || dz == 0 || dz == d - 1;
                    if (!edge) continue;
                    // Door on +Z face
                    if (dz == d - 1 && dx == w / 2 && y <= 2) continue;
                    // Window
                    if (dz == 0 && dx == w / 2 && y == 2) continue;
                    setBlock(x + dx, ground + y, z + dz, Blocks.BRICK);
                }
            }
        }
        // Roof
        for (int dz = -1; dz <= d; dz++) {
            for (int dx = -1; dx <= w; dx++) {
                setBlock(x + dx, ground + h + 1, z + dz, Blocks.WOOD);
            }
        }
        // Chimney
        setBlock(x + w - 1, ground + h + 2, z, Blocks.BRICK);
        setBlock(x + w - 1, ground + h + 3, z, Blocks.BRICK);
    }

    public int surfaceY(int x, int z) {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) return 0;
        for (int y = HEIGHT - 1; y >= 0; y--) {
            byte b = getBlock(x, y, z);
            if (b != Blocks.AIR && b != Blocks.WATER && b != Blocks.LEAVES) return y;
        }
        return 0;
    }

    public boolean inBounds(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < SIZE && y < HEIGHT && z < SIZE;
    }

    public byte getBlock(int x, int y, int z) {
        if (!inBounds(x, y, z)) return Blocks.AIR;
        return blocks[(y * SIZE + z) * SIZE + x];
    }

    public void setBlock(int x, int y, int z, byte id) {
        if (!inBounds(x, y, z)) return;
        blocks[(y * SIZE + z) * SIZE + x] = id;
    }

    public void setBlockAndRebuild(int x, int y, int z, byte id) {
        setBlock(x, y, z, id);
        rebuildChunkAt(x, z);
        // Neighbor chunk borders
        if ((x % CHUNK_SIZE) == 0) rebuildChunkAt(x - 1, z);
        if ((x % CHUNK_SIZE) == CHUNK_SIZE - 1) rebuildChunkAt(x + 1, z);
        if ((z % CHUNK_SIZE) == 0) rebuildChunkAt(x, z - 1);
        if ((z % CHUNK_SIZE) == CHUNK_SIZE - 1) rebuildChunkAt(x, z + 1);
    }

    private void rebuildChunkAt(int x, int z) {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) return;
        int cx = x / CHUNK_SIZE;
        int cz = z / CHUNK_SIZE;
        Chunk c = chunks[cz * WORLD_CHUNKS + cx];
        if (c != null) c.rebuild();
    }

    public Chunk chunkAt(int cx, int cz) {
        if (cx < 0 || cz < 0 || cx >= WORLD_CHUNKS || cz >= WORLD_CHUNKS) return null;
        return chunks[cz * WORLD_CHUNKS + cx];
    }
}
