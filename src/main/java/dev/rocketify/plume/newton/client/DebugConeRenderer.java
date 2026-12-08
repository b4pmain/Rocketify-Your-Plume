package dev.rocketify.plume.newton.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.api.RocketifyPlumeApi;
import dev.rocketify.plume.newton.NewtonConfig;
import dev.rocketify.plume.newton.plume.ConeParams;
import dev.rocketify.plume.newton.plume.NewtonPlumeMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Debug visualizer for the integrated NewtonThree plume push cone. */
public final class DebugConeRenderer {
    private static final int RING_SEGMENTS = 16;

    private static final double[] CONE = new double[2];
    private static final double[] BASIS = new double[6];

    private DebugConeRenderer() {}

    public static void onThrusterTick(AbstractThrusterBlockEntity be) {
        if (!NewtonConfig.DEBUG_CONE.get() || NewtonConfig.isStandalonePresent()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientThrusterTracker.add(be, mc.gameRenderer.getMainCamera().getPosition());
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!NewtonConfig.DEBUG_CONE.get() || NewtonConfig.isStandalonePresent()) {
            if (ClientThrusterTracker.size() > 0) ClientThrusterTracker.clear();
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        ClientThrusterTracker.prune(cam);
        final int count = ClientThrusterTracker.size();
        if (count == 0) return;

        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lines());
        PoseStack.Pose pose = event.getPoseStack().last();

        final boolean scale = NewtonConfig.SCALE_CONE_WITH_PLUME.get();
        final double cfgLen = NewtonConfig.PLUME_LENGTH.get();
        final double cfgAngle = NewtonConfig.PLUME_HALF_ANGLE_DEG.get();
        final boolean overrideActive = scale && RocketifyPlumeApi.isOverrideActive();

        for (int i = 0; i < count; i++) {
            AbstractThrusterBlockEntity be = ClientThrusterTracker.get(i);
            if (be == null || be.isRemoved()) continue;
            if (!be.isActive() || be.getCurrentThrust() <= 0.0f || !be.isController()) continue;
            AbstractThrusterBlockEntity.WorldExhaustRay ray = be.getWorldExhaustRay();
            if (ray == null) continue;

            double bl = overrideActive ? RocketifyPlumeApi.plumeLength(be) : 0.0;
            double br = bl > 0 ? RocketifyPlumeApi.plumeMaxRadius(be) : 0.0;
            ConeParams.resolve(cfgLen, cfgAngle, scale, overrideActive, bl, br, CONE);
            drawCone(vc, pose, ray.nozzlePos(), ray.direction(), CONE[0], CONE[1], cam);
        }
        buffers.endBatch(RenderType.lines());
    }

    private static void drawCone(VertexConsumer vc, PoseStack.Pose pose, Vec3 nozzle, Vec3 dir,
                                 double length, double halfAngleDeg, Vec3 cam) {
        final double ox = nozzle.x - cam.x, oy = nozzle.y - cam.y, oz = nozzle.z - cam.z;
        final double ax = dir.x, ay = dir.y, az = dir.z;
        final double ex = ox + ax * length, ey = oy + ay * length, ez = oz + az * length;
        final double r = length * Math.tan(Math.toRadians(halfAngleDeg));

        line(vc, pose, ox, oy, oz, ex, ey, ez, 255, 255, 80);

        double[] b = BASIS;
        NewtonPlumeMath.basis(ax, ay, az, b);
        final double ux = b[0] * r, uy = b[1] * r, uz = b[2] * r;
        final double vx = b[3] * r, vy = b[4] * r, vz = b[5] * r;

        line(vc, pose, ox, oy, oz, ex + ux, ey + uy, ez + uz, 80, 220, 255);
        line(vc, pose, ox, oy, oz, ex - ux, ey - uy, ez - uz, 80, 220, 255);
        line(vc, pose, ox, oy, oz, ex + vx, ey + vy, ez + vz, 80, 220, 255);
        line(vc, pose, ox, oy, oz, ex - vx, ey - vy, ez - vz, 80, 220, 255);

        double px = ex + ux, py = ey + uy, pz = ez + uz;
        for (int s = 1; s <= RING_SEGMENTS; s++) {
            double t = (2.0 * Math.PI * s) / RING_SEGMENTS;
            double c = Math.cos(t), sn = Math.sin(t);
            double qx = ex + ux * c + vx * sn, qy = ey + uy * c + vy * sn, qz = ez + uz * c + vz * sn;
            line(vc, pose, px, py, pz, qx, qy, qz, 255, 140, 40);
            px = qx; py = qy; pz = qz;
        }
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose,
                             double x1, double y1, double z1, double x2, double y2, double z2,
                             int red, int green, int blue) {
        float dx = (float) (x2 - x1), dy = (float) (y2 - y1), dz = (float) (z2 - z1);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) return;
        dx /= len; dy /= len; dz /= len;
        Matrix4f m = pose.pose();
        vc.addVertex(m, (float) x1, (float) y1, (float) z1).setColor(red, green, blue, 255).setNormal(pose, dx, dy, dz);
        vc.addVertex(m, (float) x2, (float) y2, (float) z2).setColor(red, green, blue, 255).setNormal(pose, dx, dy, dz);
    }
}
