package com.glencraft.android;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0 renderer: sky dome, cube clouds, voxel world, selection wireframe. */
public final class GameRenderer implements GLSurfaceView.Renderer {
    private final GameState state;
    private ShaderProgram shaders;
    private int atlasTex;
    private FloatBuffer skyBuf;
    private FloatBuffer cloudBuf;
    private FloatBuffer lineBuf;
    private int cloudCount;
    private long lastNs;
    private int frames;
    private long fpsTs;
    private final float[] mvp = new float[16];
    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] tmp = new float[16];
    private boolean glReady;
    private float aspect = 16f / 9f;
    private int width, height;

    public GameRenderer(GameState state) {
        this.state = state;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        try {
            GLES20.glClearColor(state.skyBottom[0], state.skyBottom[1], state.skyBottom[2], 1f);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glEnable(GLES20.GL_CULL_FACE);
            GLES20.glCullFace(GLES20.GL_BACK);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            shaders = new ShaderProgram();
            if (state.atlas == null) state.atlas = new TextureAtlas();
            if (state.pack != null) state.atlas.applyPack(state.pack);
            atlasTex = state.atlas.upload();
            buildSky();
            buildClouds();
            lineBuf = ByteBuffer.allocateDirect(72 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            lastNs = System.nanoTime();
            fpsTs = lastNs;
            glReady = true;
        } catch (Throwable t) {
            glReady = false;
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        aspect = width / (float) height;
        GLES20.glViewport(0, 0, width, height);
        MathUtil.perspective(proj, 70f, aspect, 0.08f, 220f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (!glReady || state.world == null || state.player == null) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            return;
        }
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
        lastNs = now;
        state.time += dt;
        frames++;
        if (now - fpsTs >= 1_000_000_000L) {
            state.fps = frames;
            frames = 0;
            fpsTs = now;
        }

        tickInput(dt);

        Player p = state.player;
        float eyeY = p.y + Player.EYE;
        float cp = (float) Math.cos(Math.toRadians(p.pitch));
        float sp = (float) Math.sin(Math.toRadians(p.pitch));
        float cy = (float) Math.cos(Math.toRadians(p.yaw));
        float sy = (float) Math.sin(Math.toRadians(p.yaw));
        float lx = p.x + sy * cp;
        float ly = eyeY - sp;
        float lz = p.z - cy * cp;
        MathUtil.lookAt(view, p.x, eyeY, p.z, lx, ly, lz, 0, 1, 0);
        MathUtil.multiply(mvp, proj, view);

        float[] sky = state.skyBottom;
        GLES20.glClearColor(sky[0], sky[1], sky[2], 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        drawSky(p.x, eyeY, p.z);
        drawClouds();
        drawWorld(p.x, eyeY, p.z);
        if (p.hasSelection) drawSelection(p.selX, p.selY, p.selZ);
    }

    private void tickInput(float dt) {
        Player p = state.player;
        World w = state.world;
        // Consume look deltas
        float ldx = state.lookDX;
        float ldy = state.lookDY;
        state.lookDX = 0;
        state.lookDY = 0;
        if (ldx != 0 || ldy != 0) p.look(ldx, ldy);

        float forward = state.stickY;
        float strafe = state.stickX;
        boolean jump = state.jumpPressed;
        p.update(w, dt, forward, strafe, jump);

        if (state.requestFlyToggle) {
            state.requestFlyToggle = false;
            p.flying = !p.flying;
            p.vy = 0;
            if (state.audio != null) state.audio.playJump();
        }
        if (state.requestMuteToggle) {
            state.requestMuteToggle = false;
            if (state.audio != null) state.audio.toggleMute();
        }
        if (state.requestBreak) {
            state.requestBreak = false;
            if (p.breakBlock(w) && state.audio != null) state.audio.playBreak();
        }
        if (state.requestPlace) {
            state.requestPlace = false;
            if (p.placeBlock(w) && state.audio != null) state.audio.playPlace();
        }
    }

    private void drawWorld(float camX, float camY, float camZ) {
        GLES20.glUseProgram(shaders.program);
        GLES20.glUniformMatrix4fv(shaders.uMVP, 1, false, mvp, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTex);
        GLES20.glUniform1i(shaders.uTex, 0);
        GLES20.glUniform3f(shaders.uFogColor, state.fogColor[0], state.fogColor[1], state.fogColor[2]);
        GLES20.glUniform1f(shaders.uFogDensity, state.fogDensity);
        GLES20.glUniform3f(shaders.uCamPos, camX, camY, camZ);
        GLES20.glUniform1f(shaders.uTime, state.time);
        GLES20.glUniform3f(shaders.uSunDir, state.sunDir[0], state.sunDir[1], state.sunDir[2]);
        GLES20.glUniform3f(shaders.uSkyTop, state.skyTop[0], state.skyTop[1], state.skyTop[2]);
        GLES20.glUniform3f(shaders.uSkyBot, state.skyBottom[0], state.skyBottom[1], state.skyBottom[2]);
        GLES20.glUniform3f(shaders.uLightWarm, state.lightWarm[0], state.lightWarm[1], state.lightWarm[2]);
        GLES20.glUniform3f(shaders.uLightCool, state.lightCool[0], state.lightCool[1], state.lightCool[2]);

        GLES20.glDisable(GLES20.GL_BLEND);
        for (Chunk c : state.world.chunks) {
            if (c != null) c.draw(shaders.aPos, shaders.aUV, shaders.aShade);
        }
        // Water pass with blending
        GLES20.glEnable(GLES20.GL_BLEND);
        // (water already in meshes with alpha; single pass is fine with blend on for all -
        //  re-enable blend only: draw once with blend for simplicity on mobile)
    }

    private void drawSky(float cx, float cy, float cz) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(shaders.skyProgram);
        // View without translation for sky
        float[] skyView = view.clone();
        skyView[12] = 0; skyView[13] = 0; skyView[14] = 0;
        MathUtil.multiply(tmp, proj, skyView);
        GLES20.glUniformMatrix4fv(shaders.uMVPSky, 1, false, tmp, 0);
        GLES20.glUniform3f(shaders.uSkyTopS, state.skyTop[0], state.skyTop[1], state.skyTop[2]);
        GLES20.glUniform3f(shaders.uSkyBotS, state.skyBottom[0], state.skyBottom[1], state.skyBottom[2]);
        GLES20.glUniform3f(shaders.uSunDirS, state.sunDir[0], state.sunDir[1], state.sunDir[2]);
        skyBuf.position(0);
        GLES20.glEnableVertexAttribArray(shaders.aPosSky);
        GLES20.glVertexAttribPointer(shaders.aPosSky, 3, GLES20.GL_FLOAT, false, 0, skyBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    private void drawClouds() {
        if (cloudBuf == null || cloudCount == 0) return;
        GLES20.glUseProgram(shaders.colorProgram);
        GLES20.glUniformMatrix4fv(shaders.uMVPColor, 1, false, mvp, 0);
        GLES20.glEnableVertexAttribArray(shaders.aPosColor);
        // Draw each cloud cube as two tones: bright top, cool bottom - interleaved 12 tris * 2 colours groups
        cloudBuf.position(0);
        // Simple: all white-ish with slight blue
        GLES20.glUniform4f(shaders.uColor, 0.95f, 0.97f, 1f, 0.92f);
        GLES20.glVertexAttribPointer(shaders.aPosColor, 3, GLES20.GL_FLOAT, false, 0, cloudBuf);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cloudCount);
    }

    private void drawSelection(int bx, int by, int bz) {
        float x0 = bx - 0.005f, y0 = by - 0.005f, z0 = bz - 0.005f;
        float x1 = bx + 1.005f, y1 = by + 1.005f, z1 = bz + 1.005f;
        float[] L = {
            x0,y0,z0, x1,y0,z0,  x1,y0,z0, x1,y0,z1,  x1,y0,z1, x0,y0,z1,  x0,y0,z1, x0,y0,z0,
            x0,y1,z0, x1,y1,z0,  x1,y1,z0, x1,y1,z1,  x1,y1,z1, x0,y1,z1,  x0,y1,z1, x0,y1,z0,
            x0,y0,z0, x0,y1,z0,  x1,y0,z0, x1,y1,z0,  x1,y0,z1, x1,y1,z1,  x0,y0,z1, x0,y1,z1
        };
        lineBuf.clear();
        lineBuf.put(L).position(0);
        GLES20.glUseProgram(shaders.colorProgram);
        GLES20.glUniformMatrix4fv(shaders.uMVPColor, 1, false, mvp, 0);
        GLES20.glUniform4f(shaders.uColor, 0f, 0f, 0f, 0.95f);
        GLES20.glEnableVertexAttribArray(shaders.aPosColor);
        GLES20.glVertexAttribPointer(shaders.aPosColor, 3, GLES20.GL_FLOAT, false, 0, lineBuf);
        GLES20.glLineWidth(2f);
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 24);
    }

    private void buildSky() {
        // Unit cube around origin (36 verts)
        float s = 1f;
        float[] v = cubeVerts(-s, -s, -s, s, s, s);
        skyBuf = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        skyBuf.put(v).position(0);
    }

    private void buildClouds() {
        // Floating 3D cube clouds over Highlands
        java.util.ArrayList<Float> list = new java.util.ArrayList<>();
        Noise n = new Noise(99);
        float y = state.cloudHeight;
        for (int i = 0; i < 18; i++) {
            float cx = 20 + n.hashish(i, 1) * (World.SIZE - 40);
            float cz = 20 + n.hashish(i, 2) * (World.SIZE - 40);
            float cy = y + n.hashish(i, 3) * 4f;
            float w = 3f + n.hashish(i, 4) * 6f;
            float h = 1.2f + n.hashish(i, 5) * 1.5f;
            float d = 3f + n.hashish(i, 6) * 5f;
            // Top-bright / bottom-cool: emit two stacked boxes slightly offset shade via separate draws -
            // single box is fine; shader-less colour is white
            addCube(list, cx, cy, cz, w, h, d);
            // Extra puff
            addCube(list, cx + w * 0.4f, cy + 0.4f, cz + d * 0.2f, w * 0.6f, h * 0.7f, d * 0.6f);
        }
        float[] arr = new float[list.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = list.get(i);
        cloudCount = arr.length / 3;
        cloudBuf = ByteBuffer.allocateDirect(arr.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        cloudBuf.put(arr).position(0);
    }

    private static void addCube(java.util.ArrayList<Float> list, float cx, float cy, float cz, float w, float h, float d) {
        float x0 = cx - w * 0.5f, y0 = cy, z0 = cz - d * 0.5f;
        float x1 = cx + w * 0.5f, y1 = cy + h, z1 = cz + d * 0.5f;
        float[] v = cubeVerts(x0, y0, z0, x1, y1, z1);
        for (float f : v) list.add(f);
    }

    private static float[] cubeVerts(float x0, float y0, float z0, float x1, float y1, float z1) {
        return new float[]{
            // +Y
            x0,y1,z0, x1,y1,z0, x1,y1,z1,  x0,y1,z0, x1,y1,z1, x0,y1,z1,
            // -Y
            x0,y0,z1, x1,y0,z1, x1,y0,z0,  x0,y0,z1, x1,y0,z0, x0,y0,z0,
            // +X
            x1,y0,z0, x1,y0,z1, x1,y1,z1,  x1,y0,z0, x1,y1,z1, x1,y1,z0,
            // -X
            x0,y0,z1, x0,y0,z0, x0,y1,z0,  x0,y0,z1, x0,y1,z0, x0,y1,z1,
            // +Z
            x0,y0,z1, x1,y0,z1, x1,y1,z1,  x0,y0,z1, x1,y1,z1, x0,y1,z1,
            // -Z
            x1,y0,z0, x0,y0,z0, x0,y1,z0,  x1,y0,z0, x0,y1,z0, x1,y1,z0
        };
    }

    public void reloadAtlas() {
        try {
            if (state.atlas != null) {
                if (state.pack != null) state.atlas.applyPack(state.pack);
                else state.atlas.generateDefaults();
                atlasTex = state.atlas.upload();
            }
            buildClouds();
        } catch (Throwable ignored) {}
    }
}
