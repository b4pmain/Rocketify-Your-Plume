package dev.rocketify.plume.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.ThrusterPower;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.compat.IrisCompat;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import dev.rocketify.plume.style.ThrusterStyles;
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
 * Draws one Rocketify plume per active thruster controller. Called from the CPS plume renderer, so the
 * pose is already at the block corner, including Sable sublevel transforms and vector-thruster gimbal.
 *
 * <p>Render thread only: the mesh builder, shape, sink and maths scratch objects are static and reused.
 */
public final class RocketifyPlumeRenderer {
    private static final float BASE_RADIUS = 0.4f;
    /** Game time is wrapped to one hour before the float conversion, so sub-tick precision holds in old worlds. */
    private static final long TIME_WRAP_TICKS = 20L * 60 * 60;

    private static final PlumeMeshBuilder BUILDER = new PlumeMeshBuilder();
    private static final PlumeShape SHAPE = new PlumeShape();
    private static final Sink SINK = new Sink();
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final Vector3d BLOCK_CENTRE = new Vector3d();
    private static final Vector3d WORLD_CENTRE = new Vector3d();

    private RocketifyPlumeRenderer() {
    }

    public static void render(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer) {
        Level level = be.getLevel();
        if (level == null || IrisCompat.isShadowPass() || !PlumeActivity.isActive(be)) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        BLOCK_CENTRE.set(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        Sable.HELPER.projectOutOfSubLevel(level, BLOCK_CENTRE, WORLD_CENTRE);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distanceSqr = WORLD_CENTRE.distanceSquared(camera.x, camera.y, camera.z);
        double maxDistance = ClientConfig.MAX_RENDER_DISTANCE.get();
        if (distanceSqr > maxDistance * maxDistance) {
            return;
        }

        StyleParams style = StyleTable.of(ThrusterStyles.effectiveStyle(be));
        int width = Math.max(1, be.width);
        double length = PlumeMath.lengthFor(ThrusterPower.visual(be),
                        ServerConfig.MIN_PLUME_LENGTH.get(), ServerConfig.MAX_PLUME_LENGTH.get())
                * style.lengthMul()
                * PlumeMath.clusterLengthFactor(PlumeMath.engineEquivalent(width), ServerConfig.CLUSTER_LENGTH_GAIN.get());
        if (!(length > 0)) {
            return;
        }

        PlumeShape shape = SHAPE.reset();
        shape.style = style;
        shape.length = (float) length;
        shape.baseRadius = BASE_RADIUS * style.widthMul() * width;
        shape.cut = shape.length;
        shape.hit = false;
        shape.seed = pos.hashCode();
        shape.brightness = ClientConfig.BRIGHTNESS.get().floatValue();
        shape.maxDiamonds = ClientConfig.MAX_DIAMONDS.get();

        Lod lod = Lod.forDistance(Math.sqrt(distanceSqr), ClientConfig.LOD_NEAR.get(), ClientConfig.LOD_FAR.get());
        float time = ((level.getGameTime() % TIME_WRAP_TICKS) + partialTicks) / 20f;

        Vec3 nozzle = be.getParticleDebugNozzlePositionLocal();
        Vec3 exhaust = be.getParticleDebugExhaustDirectionLocal();
        VertexConsumer consumer = buffer.getBuffer(
                PlumeRenderTypes.get(ClientConfig.RENDER_MODE.get(), style.cloudTexture()));

        ms.pushPose();
        try {
            ms.translate(nozzle.x - pos.getX(), nozzle.y - pos.getY(), nozzle.z - pos.getZ());
            ms.mulPose(ROTATION.rotationTo(0f, -1f, 0f, (float) exhaust.x, (float) exhaust.y, (float) exhaust.z));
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
