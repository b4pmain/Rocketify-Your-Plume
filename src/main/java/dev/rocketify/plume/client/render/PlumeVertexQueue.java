package dev.rocketify.plume.client.render;

/**
 * Collects full plume vertices for one frame, already transformed into camera-relative space by the matrix last
 * given to {@link #setPose}, so they can be flushed after Iris's deferred sky pass ({@code AFTER_PARTICLES}).
 * Pure storage, no Minecraft imports.
 *
 * <p>Backing arrays grow as needed and are kept across frames; {@link #beginFrame} only resets the count, so a
 * steady frame does not allocate. Not thread-safe.
 */
public final class PlumeVertexQueue implements PlumeVertexSink {
    private static final int INITIAL_VERTICES = 8192;

    /** Column-major 4x4 affine matrix, the layout of JOML's {@code Matrix4f.get(float[])}. */
    private final float[] m = {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0,
            0, 0, 0, 1};
    private float nx = 0, ny = 1, nz = 0;

    private float[] positions = new float[3 * INITIAL_VERTICES];
    private int[] colors = new int[INITIAL_VERTICES];
    private float[] uvs = new float[2 * INITIAL_VERTICES];
    private float[] normals = new float[3 * INITIAL_VERTICES];
    private int vertexCount;

    /** Drops the previous frame's vertices; keeps the backing arrays. */
    public void beginFrame() {
        vertexCount = 0;
    }

    /** Copies {@code matrix} (column-major, 16 floats) and the plume's camera-relative normal for later vertices. */
    public void setPose(float[] matrix, float nx, float ny, float nz) {
        System.arraycopy(matrix, 0, m, 0, 16);
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
    }

    public int vertexCount() {
        return vertexCount;
    }

    /** x, y, z per vertex. Only the first {@code 3 * vertexCount()} floats are this frame's. */
    public float[] positions() {
        return positions;
    }

    /** ARGB colour per vertex. Only the first {@code vertexCount()} ints are this frame's. */
    public int[] colors() {
        return colors;
    }

    /** u, v per vertex. Only the first {@code 2 * vertexCount()} floats are this frame's. */
    public float[] uvs() {
        return uvs;
    }

    /** nx, ny, nz per vertex. Only the first {@code 3 * vertexCount()} floats are this frame's. */
    public float[] normals() {
        return normals;
    }

    @Override
    public void vertex(float x, float y, float z, int argb, float u, float v) {
        int count = vertexCount;
        if (count >= colors.length) {
            grow();
        }
        int p3 = 3 * count;
        int uv2 = 2 * count;
        positions[p3] = m[0] * x + m[4] * y + m[8] * z + m[12];
        positions[p3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        positions[p3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
        colors[count] = argb;
        uvs[uv2] = u;
        uvs[uv2 + 1] = v;
        normals[p3] = nx;
        normals[p3 + 1] = ny;
        normals[p3 + 2] = nz;
        vertexCount = count + 1;
    }

    private void grow() {
        int next = colors.length * 2;
        float[] nextPos = new float[3 * next];
        int[] nextCol = new int[next];
        float[] nextUv = new float[2 * next];
        float[] nextNorm = new float[3 * next];
        System.arraycopy(positions, 0, nextPos, 0, 3 * vertexCount);
        System.arraycopy(colors, 0, nextCol, 0, vertexCount);
        System.arraycopy(uvs, 0, nextUv, 0, 2 * vertexCount);
        System.arraycopy(normals, 0, nextNorm, 0, 3 * vertexCount);
        positions = nextPos;
        colors = nextCol;
        uvs = nextUv;
        normals = nextNorm;
    }
}
