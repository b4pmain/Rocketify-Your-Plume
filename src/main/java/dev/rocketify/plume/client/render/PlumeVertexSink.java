package dev.rocketify.plume.client.render;

/** Receives plume vertices. Quads are emitted as 4 consecutive vertices. No Minecraft imports. */
@FunctionalInterface
public interface PlumeVertexSink {
    void vertex(float x, float y, float z, int argb, float u, float v);
}
