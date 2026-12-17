package com.glencraft.android;

/** Tiny seeded value/fractal noise for Highland hills. */
public final class Noise {
    private final int seed;

    public Noise(int seed) {
        this.seed = seed;
    }

    public float hashish(int x, int z) {
        return hash(x, z);
    }

    private float hash(int x, int z) {
        int n = x * 374761393 + z * 668265263 + seed * 1274126177;
        n = (n ^ (n >> 13)) * 1274126177;
        n = n ^ (n >> 16);
        return (n & 0x7fffffff) / (float) 0x7fffffff;
    }

    private float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    public float value2(float x, float z) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        float fx = smooth(x - x0);
        float fz = smooth(z - z0);
        float a = hash(x0, z0);
        float b = hash(x0 + 1, z0);
        float c = hash(x0, z0 + 1);
        float d = hash(x0 + 1, z0 + 1);
        float ab = a + (b - a) * fx;
        float cd = c + (d - c) * fx;
        return ab + (cd - ab) * fz;
    }

    public float fbm(float x, float z, int octaves) {
        float amp = 1f;
        float freq = 1f;
        float sum = 0f;
        float norm = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += value2(x * freq, z * freq) * amp;
            norm += amp;
            amp *= 0.5f;
            freq *= 2f;
        }
        return sum / norm;
    }
}
