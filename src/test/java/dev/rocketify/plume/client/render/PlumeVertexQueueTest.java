package dev.rocketify.plume.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlumeVertexQueueTest {
    private static float[] identity() {
        return new float[] {
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1};
    }

    private static float[] translate(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    @Test
    void storesTransformedPositionsColorsUvsAndNormals() {
        PlumeVertexQueue queue = new PlumeVertexQueue();
        queue.beginFrame();
        queue.setPose(translate(10, -20, 30), 0f, 0f, 1f);
        queue.vertex(1, 2, 3, 0x80FF44AA, 0.25f, 0.75f);

        assertEquals(1, queue.vertexCount());
        assertEquals(11, queue.positions()[0], 1e-6);
        assertEquals(-18, queue.positions()[1], 1e-6);
        assertEquals(33, queue.positions()[2], 1e-6);
        assertEquals(0x80FF44AA, queue.colors()[0]);
        assertEquals(0.25f, queue.uvs()[0], 1e-6);
        assertEquals(0.75f, queue.uvs()[1], 1e-6);
        assertEquals(0f, queue.normals()[0], 1e-6);
        assertEquals(0f, queue.normals()[1], 1e-6);
        assertEquals(1f, queue.normals()[2], 1e-6);
    }

    @Test
    void setPoseCopiesMatrix() {
        PlumeVertexQueue queue = new PlumeVertexQueue();
        float[] m = translate(2, 3, 4);
        queue.setPose(m, 0, 1, 0);
        m[12] = 99;
        queue.vertex(0, 0, 0, 0xFFFFFFFF, 0, 0);
        assertEquals(2, queue.positions()[0], 1e-6);
    }

    @Test
    void growsAndReusesArraysAcrossFrames() {
        PlumeVertexQueue queue = new PlumeVertexQueue();
        int many = 20_000;
        queue.beginFrame();
        queue.setPose(identity(), 0, 1, 0);
        for (int i = 0; i < many; i++) {
            queue.vertex(i, -i, 0, i, 0.5f, 0.25f);
        }
        assertEquals(many, queue.vertexCount());
        float[] posRef = queue.positions();
        int[] colRef = queue.colors();
        float[] uvRef = queue.uvs();
        float[] normRef = queue.normals();

        queue.beginFrame();
        assertEquals(0, queue.vertexCount());
        for (int i = 0; i < many; i++) {
            queue.vertex(-i, i, 0, ~i, 0.1f, 0.9f);
        }
        assertEquals(many, queue.vertexCount());
        assertSame(posRef, queue.positions());
        assertSame(colRef, queue.colors());
        assertSame(uvRef, queue.uvs());
        assertSame(normRef, queue.normals());
        assertEquals(-(many - 1), queue.positions()[3 * (many - 1)], 1e-6);
        assertEquals(~(many - 1), queue.colors()[many - 1]);
    }
}
