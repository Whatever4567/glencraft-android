package com.glencraft.android;

/** Shared mutable game state between GL thread, HUD, and Activity. */
public final class GameState {
    public World world;
    public Player player;
    public TextureAtlas atlas;
    public AudioEngine audio;
    public UpdatePack.PackConfig pack;

    public float stickX, stickY; // -1..1 movement
    public float lookDX, lookDY; // per-frame look deltas from touch
    public boolean jumpPressed;
    public boolean breakPressed;
    public boolean placePressed;
    public boolean flyTogglePressed;
    public boolean soundTogglePressed;
    public boolean updatePressed;

    public volatile boolean requestBreak;
    public volatile boolean requestPlace;
    public volatile boolean requestFlyToggle;
    public volatile boolean requestMuteToggle;

    public int fps;
    public String packVersion = "";
    public float cloudHeight = 52f;

    // Atmosphere (overridable by pack)
    public float[] skyTop = new float[]{0.35f, 0.62f, 0.95f};
    public float[] skyBottom = new float[]{0.72f, 0.85f, 0.95f};
    public float[] fogColor = new float[]{0.70f, 0.80f, 0.90f};
    public float[] sunDir = new float[]{0.45f, 0.75f, 0.35f};
    public float[] lightWarm = new float[]{1.15f, 1.05f, 0.88f};
    public float[] lightCool = new float[]{0.55f, 0.62f, 0.78f};
    public float fogDensity = 0.018f;
    public float time;

    public void applyPack(UpdatePack.PackConfig cfg) {
        pack = cfg;
        if (cfg == null) {
            packVersion = "";
            return;
        }
        if (cfg.version != null) packVersion = cfg.version;
        if (cfg.skyTop != null) skyTop = cfg.skyTop;
        if (cfg.skyBottom != null) skyBottom = cfg.skyBottom;
        if (cfg.fogColor != null) fogColor = cfg.fogColor;
        if (cfg.cloudHeight > 0) cloudHeight = cfg.cloudHeight;
        if (player != null) player.applyPack(cfg);
        if (atlas != null) atlas.applyPack(cfg);
    }
}
