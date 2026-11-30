package dev.rocketify.plume.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlumeDepthQueueTest {
    private static float[] identity() {
        return new float[] {
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1};
    }

    /** Column-major translation, as JOML's {@code Matrix4f.get(float[])} lays it out. */
    private static float[] translate(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    @Test
    void transformsPositions() {
        PlumeDepthQueue queue = new PlumeDepthQueue();
        queue.beginFrame();
        queue.setMatrix(identity());
        queue.vertex(1, 2, 3, 0xFFFFFFFF, 0.1f, 0.2f);
        queue.setMatrix(translate(10, -20, 30));
        queue.vertex(1, 2, 3, 0x80FF0000, 0.3f, 0.4f);

        assertEquals(2, queue.vertexCount());
        float[] p = queue.positions();
        assertEquals(1, p[0], 1e-6);
        assertEquals(2, p[1], 1e-6);
        assertEquals(3, p[2], 1e-6);
        assertEquals(11, p[3], 1e-6);
        assertEquals(-18, p[4], 1e-6);
        assertEquals(33, p[5], 1e-6);
    }

    @Test
    void appliesRotationColumnMajor() {
        // 90 degrees about +Z: x -> y, y -> -x. Column-major, so column 0 is (0, 1, 0).
        float[] m = {
                0, 1, 0, 0,
                -1, 0, 0, 0,
                0, 0, 1, 0,
                5, 0, 0, 1};
        PlumeDepthQueue queue = new PlumeDepthQueue();
        queue.beginFrame();
        queue.setMatrix(m);
        queue.vertex(1, 0, 0, 0, 0, 0);
        queue.vertex(0, 1, 0, 0, 0, 0);
        float[] p = queue.positions();
        assertEquals(5, p[0], 1e-6);
        assertEquals(1, p[1], 1e-6);
        assertEquals(0, p[2], 1e-6);
        assertEquals(4, p[3], 1e-6);
        assertEquals(0, p[4], 1e-6);
        assertEquals(0, p[5], 1e-6);
    }

    @Test
    void setMatrixCopiesTheArray() {
        PlumeDepthQueue queue = new PlumeDepthQueue();
        float[] m = translate(1, 0, 0);
        queue.setMatrix(m);
        m[12] = 100; // the caller reuses its scratch array
        queue.vertex(0, 0, 0, 0, 0, 0);
        assertEquals(1, queue.positions()[0], 1e-6);
    }

    @Test
    void queueClearedEveryFrame() {
        PlumeDepthQueue queue = new PlumeDepthQueue();
        int many = 50_000; // past any initial capacity, so the first frame grows the array
        queue.beginFrame();
        queue.setMatrix(identity());
        for (int i = 0; i < many; i++) {
            queue.vertex(i, i, i, 0, 0, 0);
        }
        assertEquals(many, queue.vertexCount());
        float[] firstFrame = queue.positions();

        queue.beginFrame();
        assertEquals(0, queue.vertexCount());
        for (int i = 0; i < many; i++) {
            queue.vertex(-i, -i, -i, 0, 0, 0);
        }
        assertEquals(many, queue.vertexCount());
        assertSame(firstFrame, queue.positions(), "second frame reuses the grown array");
        assertEquals(-(many - 1), queue.positions()[3 * (many - 1)], 1e-6);
    }
}
