package dev.rocketify.plume.client.render;

/**
 * Collects plume depth-hull vertices for one frame, as positions already transformed by the matrix last given to
 * {@link #setMatrix}. Colour and UV are dropped: the hull is drawn depth-only. Pure storage, no Minecraft imports.
 *
 * <p>The position array grows as needed and is kept across frames; {@link #beginFrame} only resets the count, so a
 * steady frame does not allocate. Not thread-safe.
 */
public final class PlumeDepthQueue implements PlumeVertexSink {
    /** Room for a few NEAR plumes (a NEAR sheath plus splash is about 2,200 vertices) before the first growth. */
    private static final int INITIAL_VERTICES = 8192;

    /** Column-major 4x4 affine matrix, the layout of JOML's {@code Matrix4f.get(float[])}. */
    private final float[] m = {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0,
            0, 0, 0, 1};
    private float[] positions = new float[3 * INITIAL_VERTICES];
    private int vertexCount;

    /** Drops the previous frame's vertices; keeps the array. */
    public void beginFrame() {
        vertexCount = 0;
    }

    /** Copies {@code matrix} (column-major, 16 floats); later vertices are transformed by it. */
    public void setMatrix(float[] matrix) {
        System.arraycopy(matrix, 0, m, 0, 16);
    }

    public int vertexCount() {
        return vertexCount;
    }

    /** The backing array: x, y, z per vertex. Only the first {@code 3 * vertexCount()} floats are this frame's. */
    public float[] positions() {
        return positions;
    }

    @Override
    public void vertex(float x, float y, float z, int argb, float u, float v) {
        int i = 3 * vertexCount;
        if (i + 3 > positions.length) {
            float[] grown = new float[positions.length * 2];
            System.arraycopy(positions, 0, grown, 0, i);
            positions = grown;
        }
        positions[i] = m[0] * x + m[4] * y + m[8] * z + m[12];
        positions[i + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        positions[i + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
        vertexCount++;
    }
}
