package com.glencraft.android;

/** Block type IDs for the Highland voxel world. */
public final class Blocks {
    public static final byte AIR = 0;
    public static final byte GRASS = 1;
    public static final byte DIRT = 2;
    public static final byte STONE = 3;
    public static final byte BRICK = 4;
    public static final byte WOOD = 5;
    public static final byte LEAVES = 6;
    public static final byte WATER = 7;
    public static final byte SAND = 8;
    public static final byte SNOW = 9;
    public static final byte CRYSTAL = 10;

    public static final int COUNT = 11;

    private Blocks() {}

    public static boolean isSolid(byte id) {
        return id != AIR && id != WATER && id != LEAVES;
    }

    public static boolean isOpaque(byte id) {
        return id != AIR && id != WATER && id != LEAVES;
    }

    public static boolean occludes(byte id) {
        return id != AIR && id != WATER && id != LEAVES;
    }

    public static String nameOf(byte id) {
        switch (id) {
            case GRASS: return "Grass";
            case DIRT: return "Dirt";
            case STONE: return "Stone";
            case BRICK: return "Brick";
            case WOOD: return "Wood";
            case LEAVES: return "Leaves";
            case WATER: return "Water";
            case SAND: return "Sand";
            case SNOW: return "Snow";
            case CRYSTAL: return "Crystal";
            default: return "Air";
        }
    }
}
