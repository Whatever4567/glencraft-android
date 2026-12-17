package com.glencraft.android;

import android.opengl.GLES20;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;

/** One 16x64x16 chunk with culled-face mesh + VBO. */
public final class Chunk {
    public static final int SIZE = World.CHUNK_SIZE;

    public final World world;
    public final int cx, cz;
    public int vbo;
    public int ibo;
    public int indexCount;
    public boolean dirty = true;
    private boolean uploaded;

    // Face: 0=+Y 1=-Y 2=+X 3=-X 4=+Z 5=-Z
    private static final float[] FACE_LIGHT = {1.00f, 0.55f, 0.80f, 0.70f, 0.90f, 0.65f};

    public Chunk(World world, int cx, int cz) {
        this.world = world;
        this.cx = cx;
        this.cz = cz;
    }

    public void buildMesh() {
        ArrayList<Float> verts = new ArrayList<>(4096);
        ArrayList<Short> indices = new ArrayList<>(4096);
        short vi = 0;

        int baseX = cx * SIZE;
        int baseZ = cz * SIZE;

        for (int y = 0; y < World.HEIGHT; y++) {
            for (int lz = 0; lz < SIZE; lz++) {
                for (int lx = 0; lx < SIZE; lx++) {
                    int x = baseX + lx;
                    int z = baseZ + lz;
                    byte id = world.getBlock(x, y, z);
                    if (id == Blocks.AIR) continue;

                    // Face culling
                    if (!Blocks.occludes(world.getBlock(x, y + 1, z))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 0);
                    }
                    if (!Blocks.occludes(world.getBlock(x, y - 1, z))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 1);
                    }
                    if (!Blocks.occludes(world.getBlock(x + 1, y, z))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 2);
                    }
                    if (!Blocks.occludes(world.getBlock(x - 1, y, z))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 3);
                    }
                    if (!Blocks.occludes(world.getBlock(x, y, z + 1))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 4);
                    }
                    if (!Blocks.occludes(world.getBlock(x, y, z - 1))) {
                        vi = addFace(verts, indices, vi, x, y, z, id, 5);
                    }
                }
            }
        }

        indexCount = indices.size();
        float[] va = new float[verts.size()];
        for (int i = 0; i < va.length; i++) va[i] = verts.get(i);
        short[] ia = new short[indices.size()];
        for (int i = 0; i < ia.length; i++) ia[i] = indices.get(i);

        FloatBuffer vb = ByteBuffer.allocateDirect(va.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vb.put(va).position(0);
        ShortBuffer ib = ByteBuffer.allocateDirect(ia.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        ib.put(ia).position(0);

        // Defer GL upload to render thread via mark
        meshVerts = vb;
        meshIndices = ib;
        dirty = true;
        uploaded = false;
    }

    // Temporary CPU buffers until uploaded on GL thread
    public FloatBuffer meshVerts;
    public ShortBuffer meshIndices;

    public void rebuild() {
        releaseGL();
        buildMesh();
    }

    public void uploadIfNeeded() {
        if (!dirty || meshVerts == null) return;
        releaseGL();
        int[] buf = new int[2];
        GLES20.glGenBuffers(2, buf, 0);
        vbo = buf[0];
        ibo = buf[1];
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, meshVerts.capacity() * 4, meshVerts, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, meshIndices.capacity() * 2, meshIndices, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
        dirty = false;
        uploaded = true;
        meshVerts = null;
        meshIndices = null;
    }

    public void releaseGL() {
        if (uploaded && (vbo != 0 || ibo != 0)) {
            int[] buf = new int[]{vbo, ibo};
            try { GLES20.glDeleteBuffers(2, buf, 0); } catch (Throwable ignored) {}
        }
        vbo = 0; ibo = 0; uploaded = false;
    }

    public void draw(int aPos, int aUV, int aShade) {
        if (indexCount == 0) return;
        uploadIfNeeded();
        if (!uploaded) return;
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        // stride = 6 floats: x y z u v shade
        int stride = 6 * 4;
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, 0);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, stride, 12);
        GLES20.glEnableVertexAttribArray(aShade);
        GLES20.glVertexAttribPointer(aShade, 1, GLES20.GL_FLOAT, false, stride, 20);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    private short addFace(ArrayList<Float> verts, ArrayList<Short> indices, short vi,
                          int x, int y, int z, byte id, int face) {
        float light = FACE_LIGHT[face];
        // Simple corner AO
        float[] ao = cornerAO(x, y, z, face);
        float[] uv = TextureAtlas.uvFor(id, face);
        float u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];

        float x0 = x, y0 = y, z0 = z, x1 = x + 1, y1 = y + 1, z1 = z + 1;

        // 4 corners positions + uv + shade
        float[] px = new float[12];
        float[] pu = new float[4];
        float[] pv = new float[4];
        float[] ps = new float[4];

        switch (face) {
            case 0: // +Y
                set4(px, x0,y1,z0, x1,y1,z0, x1,y1,z1, x0,y1,z1);
                break;
            case 1: // -Y
                set4(px, x0,y0,z1, x1,y0,z1, x1,y0,z0, x0,y0,z0);
                break;
            case 2: // +X
                set4(px, x1,y0,z0, x1,y0,z1, x1,y1,z1, x1,y1,z0);
                break;
            case 3: // -X
                set4(px, x0,y0,z1, x0,y0,z0, x0,y1,z0, x0,y1,z1);
                break;
            case 4: // +Z
                set4(px, x0,y0,z1, x1,y0,z1, x1,y1,z1, x0,y1,z1);
                break;
            default: // -Z
                set4(px, x1,y0,z0, x0,y0,z0, x0,y1,z0, x1,y1,z0);
                break;
        }
        pu[0]=u0; pv[0]=v0; ps[0]=light * ao[0];
        pu[1]=u1; pv[1]=v0; ps[1]=light * ao[1];
        pu[2]=u1; pv[2]=v1; ps[2]=light * ao[2];
        pu[3]=u0; pv[3]=v1; ps[3]=light * ao[3];

        for (int i = 0; i < 4; i++) {
            verts.add(px[i*3]); verts.add(px[i*3+1]); verts.add(px[i*3+2]);
            verts.add(pu[i]); verts.add(pv[i]); verts.add(ps[i]);
        }
        // Flip winding if AO would cause anisotropy - keep consistent
        if (ao[0] + ao[2] > ao[1] + ao[3]) {
            indices.add(vi); indices.add((short)(vi+1)); indices.add((short)(vi+2));
            indices.add(vi); indices.add((short)(vi+2)); indices.add((short)(vi+3));
        } else {
            indices.add(vi); indices.add((short)(vi+1)); indices.add((short)(vi+3));
            indices.add((short)(vi+1)); indices.add((short)(vi+2)); indices.add((short)(vi+3));
        }
        return (short) (vi + 4);
    }

    private static void set4(float[] px,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3) {
        px[0]=x0; px[1]=y0; px[2]=z0;
        px[3]=x1; px[4]=y1; px[5]=z1;
        px[6]=x2; px[7]=y2; px[8]=z2;
        px[9]=x3; px[10]=y3; px[11]=z3;
    }

    private float[] cornerAO(int x, int y, int z, int face) {
        // Returns shade multipliers for 4 corners (0..1), subtle
        float[] a = new float[]{1f, 1f, 1f, 1f};
        // Side/up neighbors for cheap AO
        int[][] offs;
        switch (face) {
            case 0: offs = new int[][]{{0,1,-1},{1,1,-1},{1,1,0},{0,1,0},{-1,1,0},{-1,1,-1},{0,1,1},{1,1,1},{-1,1,1}}; break;
            case 1: offs = new int[][]{{0,-1,1},{1,-1,1},{1,-1,0},{0,-1,0},{-1,-1,0},{-1,-1,1},{0,-1,-1},{1,-1,-1},{-1,-1,-1}}; break;
            default:
                return a;
        }
        // Soften only top/bottom for speed
        for (int i = 0; i < 4; i++) a[i] = 0.85f + 0.15f * (i % 2 == 0 ? 1f : 0.9f);
        // Sample a couple of neighbors
        if (Blocks.occludes(world.getBlock(x - 1, y + (face == 0 ? 1 : -1), z))) a[0] *= 0.75f;
        if (Blocks.occludes(world.getBlock(x + 1, y + (face == 0 ? 1 : -1), z))) a[1] *= 0.75f;
        if (Blocks.occludes(world.getBlock(x + 1, y + (face == 0 ? 1 : -1), z + (face == 0 ? 1 : -1)))) a[2] *= 0.75f;
        if (Blocks.occludes(world.getBlock(x - 1, y + (face == 0 ? 1 : -1), z + (face == 0 ? 1 : -1)))) a[3] *= 0.75f;
        return a;
    }
}
