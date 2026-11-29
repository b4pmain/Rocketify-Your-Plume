package dev.rocketify.plume.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.client.cluster.PlumeCluster;
import dev.rocketify.plume.client.cluster.PlumeRegistry;
import dev.rocketify.plume.client.cluster.PlumeSource;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import dev.rocketify.plume.compat.IrisCompat;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Draws one Rocketify plume per thruster cluster, from the cluster's leader. Called from the CPS plume renderer,
 * so the pose is already at the leader block's corner, including Sable sublevel transforms.
 *
 * <p>Render thread only: the mesh builder, shape, sink and maths scratch objects are static and reused.
 */
public final class RocketifyPlumeRenderer {
    /** Game time is wrapped to one hour before the float conversion, so sub-tick precision holds in old worlds. */
    private static final long TIME_WRAP_TICKS = 20L * 60 * 60;

    private static final PlumeMeshBuilder BUILDER = new PlumeMeshBuilder();
    private static final PlumeShape SHAPE = new PlumeShape();
    private static final Sink SINK = new Sink();
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final Vector3d CENTROID = new Vector3d();
    private static final Vector3d WORLD_CENTROID = new Vector3d();

    private RocketifyPlumeRenderer() {
    }

    public static void render(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer) {
        Level level = be.getLevel();
        if (level == null || IrisCompat.isShadowPass() || !PlumeActivity.isActive(be)) {
            return;
        }
        // Only a cluster's leader draws; a thruster tracked this tick gets its cluster on the next client tick.
        PlumeSource source = PlumeTracking.sourceFor(be);
        if (source == null) {
            return;
        }
        PlumeCluster cluster = PlumeRegistry.instance().clusterFor(source);
        if (cluster == null || cluster.leader != source) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        CENTROID.set(cluster.cx, cluster.cy, cluster.cz);
        Sable.HELPER.projectOutOfSubLevel(level, CENTROID, WORLD_CENTROID);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distanceSqr = WORLD_CENTROID.distanceSquared(camera.x, camera.y, camera.z);
        double maxDistance = ClientConfig.MAX_RENDER_DISTANCE.get();
        if (distanceSqr > maxDistance * maxDistance) {
            return;
        }

        StyleParams style = StyleTable.of(cluster.style);
        double length = PlumeMath.lengthFor(cluster.power,
                        ServerConfig.MIN_PLUME_LENGTH.get(), ServerConfig.MAX_PLUME_LENGTH.get())
                * style.lengthMul()
                * PlumeMath.clusterLengthFactor(cluster.engineEquivalent, ServerConfig.CLUSTER_LENGTH_GAIN.get());
        if (!(length > 0)) {
            return;
        }

        PlumeShape shape = SHAPE.reset();
        shape.style = style;
        shape.length = (float) length;
        shape.baseRadius = (float) (cluster.baseRadius * style.widthMul());
        shape.cut = shape.length;
        shape.hit = false;
        shape.seed = pos.hashCode();
        shape.brightness = ClientConfig.BRIGHTNESS.get().floatValue();
        shape.maxDiamonds = ClientConfig.MAX_DIAMONDS.get();

        Lod lod = Lod.forDistance(Math.sqrt(distanceSqr), ClientConfig.LOD_NEAR.get(), ClientConfig.LOD_FAR.get());
        float time = ((level.getGameTime() % TIME_WRAP_TICKS) + partialTicks) / 20f;

        VertexConsumer consumer = buffer.getBuffer(
                PlumeRenderTypes.get(ClientConfig.RENDER_MODE.get(), style.cloudTexture()));

        ms.pushPose();
        try {
            // The pose origin is the leader block's corner; the centroid is in the same frame-local space.
            ms.translate(cluster.cx - pos.getX(), cluster.cy - pos.getY(), cluster.cz - pos.getZ());
            ms.mulPose(ROTATION.rotationTo(0f, -1f, 0f, (float) cluster.ax, (float) cluster.ay, (float) cluster.az));
            SINK.begin(consumer, ms.last());
            BUILDER.build(shape, lod, time, SINK);
        } finally {
            SINK.end();
            ms.popPose();
        }
    }

    /**
     * Writes mesh vertices to a {@link VertexConsumer}: position, colour, UV, overlay, light and normal.
     * {@code BufferBuilder} skips elements the render type's format lacks. Positions and the normal are
     * transformed into scratch vectors here because the vanilla pose overloads allocate a vector per call.
     */
    private static final class Sink implements PlumeVertexSink {
        private final Vector3f position = new Vector3f();
        private final Vector3f normal = new Vector3f();
        private VertexConsumer consumer;
        private Matrix4f matrix;

        void begin(VertexConsumer consumer, PoseStack.Pose pose) {
            this.consumer = consumer;
            this.matrix = pose.pose();
            pose.transformNormal(0f, 1f, 0f, normal);
        }

        void end() {
            consumer = null;
            matrix = null;
        }

        @Override
        public void vertex(float x, float y, float z, int argb, float u, float v) {
            matrix.transformPosition(x, y, z, position);
            consumer.addVertex(position.x, position.y, position.z)
                    .setColor(argb)
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(normal.x, normal.y, normal.z);
        }
    }
}
