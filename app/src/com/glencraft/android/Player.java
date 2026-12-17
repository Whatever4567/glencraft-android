package com.glencraft.android;

/** First-person player: walk, fly, jump, raycast break/place. */
public final class Player {
    public float x, y, z;
    public float yaw;   // degrees
    public float pitch; // degrees
    public float vx, vy, vz;
    public boolean flying;
    public boolean onGround;
    public int hotbarSlot;
    public final byte[] hotbar = new byte[]{
        Blocks.GRASS, Blocks.DIRT, Blocks.STONE, Blocks.BRICK,
        Blocks.WOOD, Blocks.LEAVES, Blocks.CRYSTAL, Blocks.SAND
    };

    public float moveSpeed = 4.6f;
    public float jumpPower = 7.2f;
    public float gravity = 22f;

    public int selX = -1, selY = -1, selZ = -1;
    public int placeX = -1, placeY = -1, placeZ = -1;
    public boolean hasSelection;

    public static final float EYE = 1.62f;
    public static final float RADIUS = 0.30f;
    public static final float HEIGHT = 1.7f;
    public static final float REACH = 6f;

    public Player(World world) {
        x = world.spawnX + 0.5f;
        y = world.spawnY + 0.5f;
        z = world.spawnZ + 0.5f;
        yaw = 45f;
        pitch = -12f;
    }

    public void applyPack(UpdatePack.PackConfig cfg) {
        if (cfg == null) return;
        if (cfg.moveSpeed > 0) moveSpeed = cfg.moveSpeed;
        if (cfg.jumpPower > 0) jumpPower = cfg.jumpPower;
        if (cfg.gravity > 0) gravity = cfg.gravity;
    }

    public void look(float dx, float dy) {
        yaw += dx * 0.14f;
        pitch -= dy * 0.12f;
        if (pitch > 89f) pitch = 89f;
        if (pitch < -89f) pitch = -89f;
    }

    public void update(World world, float dt, float forward, float strafe, boolean jump) {
        float cy = (float) Math.cos(Math.toRadians(yaw));
        float sy = (float) Math.sin(Math.toRadians(yaw));
        float fx = sy;
        float fz = -cy;
        float rx = cy;
        float rz = sy;

        float mx = (fx * forward + rx * strafe);
        float mz = (fz * forward + rz * strafe);
        float len = (float) Math.sqrt(mx * mx + mz * mz);
        if (len > 1e-4f) { mx /= len; mz /= len; }

        float speed = flying ? moveSpeed * 1.8f : moveSpeed;
        if (flying) {
            vx = mx * speed;
            vz = mz * speed;
            if (jump) vy = speed;
            else if (pitch < -40f && forward > 0.5f) vy = speed * 0.5f;
            else vy *= 0.85f;
            // hold jump in fly = up; separate descend via looking down + back handled lightly
        } else {
            vx = mx * speed;
            vz = mz * speed;
            vy -= gravity * dt;
            if (jump && onGround) {
                vy = jumpPower;
                onGround = false;
            }
        }

        moveAxis(world, vx * dt, 0, 0);
        moveAxis(world, 0, vy * dt, 0);
        moveAxis(world, 0, 0, vz * dt);

        raycast(world);
    }

    private void moveAxis(World world, float dx, float dy, float dz) {
        float nx = x + dx, ny = y + dy, nz = z + dz;
        if (!collides(world, nx, y, z)) x = nx; else vx = 0;
        if (!collides(world, x, ny, z)) {
            y = ny;
            if (dy < 0) onGround = false;
        } else {
            if (dy < 0) { onGround = true; vy = 0; }
            else if (dy > 0) vy = 0;
        }
        if (!collides(world, x, y, nz)) z = nz; else vz = 0;
        if (y < 1) { y = 1; vy = 0; }
        if (y > World.HEIGHT - 2) { y = World.HEIGHT - 2; vy = 0; }
    }

    private boolean collides(World world, float px, float py, float pz) {
        int minX = (int) Math.floor(px - RADIUS);
        int maxX = (int) Math.floor(px + RADIUS);
        int minY = (int) Math.floor(py);
        int maxY = (int) Math.floor(py + HEIGHT);
        int minZ = (int) Math.floor(pz - RADIUS);
        int maxZ = (int) Math.floor(pz + RADIUS);
        for (int yi = minY; yi <= maxY; yi++) {
            for (int zi = minZ; zi <= maxZ; zi++) {
                for (int xi = minX; xi <= maxX; xi++) {
                    if (Blocks.isSolid(world.getBlock(xi, yi, zi))) return true;
                }
            }
        }
        return false;
    }

    public void raycast(World world) {
        hasSelection = false;
        selX = selY = selZ = -1;
        placeX = placeY = placeZ = -1;
        float eyeY = y + EYE;
        float cp = (float) Math.cos(Math.toRadians(pitch));
        float sp = (float) Math.sin(Math.toRadians(pitch));
        float cy = (float) Math.cos(Math.toRadians(yaw));
        float sy = (float) Math.sin(Math.toRadians(yaw));
        float dx = sy * cp;
        float dy = -sp;
        float dz = -cy * cp;
        float px = x, py = eyeY, pz = z;
        int prevX = (int) Math.floor(px), prevY = (int) Math.floor(py), prevZ = (int) Math.floor(pz);
        float step = 0.05f;
        int steps = (int) (REACH / step);
        for (int i = 0; i < steps; i++) {
            px += dx * step; py += dy * step; pz += dz * step;
            int bx = (int) Math.floor(px);
            int by = (int) Math.floor(py);
            int bz = (int) Math.floor(pz);
            byte id = world.getBlock(bx, by, bz);
            if (id != Blocks.AIR && id != Blocks.WATER) {
                selX = bx; selY = by; selZ = bz;
                placeX = prevX; placeY = prevY; placeZ = prevZ;
                hasSelection = true;
                return;
            }
            prevX = bx; prevY = by; prevZ = bz;
        }
    }

    public boolean breakBlock(World world) {
        if (!hasSelection) return false;
        world.setBlockAndRebuild(selX, selY, selZ, Blocks.AIR);
        raycast(world);
        return true;
    }

    public boolean placeBlock(World world) {
        if (!hasSelection) return false;
        if (placeX < 0) return false;
        // Never place inside player body
        int minX = (int) Math.floor(x - RADIUS);
        int maxX = (int) Math.floor(x + RADIUS);
        int minY = (int) Math.floor(y);
        int maxY = (int) Math.floor(y + HEIGHT);
        int minZ = (int) Math.floor(z - RADIUS);
        int maxZ = (int) Math.floor(z + RADIUS);
        if (placeX >= minX && placeX <= maxX && placeY >= minY && placeY <= maxY && placeZ >= minZ && placeZ <= maxZ) {
            return false;
        }
        if (world.getBlock(placeX, placeY, placeZ) != Blocks.AIR) return false;
        world.setBlockAndRebuild(placeX, placeY, placeZ, hotbar[hotbarSlot]);
        raycast(world);
        return true;
    }

    public void hotbarNext(int dir) {
        hotbarSlot = (hotbarSlot + dir + hotbar.length) % hotbar.length;
    }
}
