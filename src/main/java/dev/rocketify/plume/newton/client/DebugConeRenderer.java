package dev.rocketify.plume.newton.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.api.RocketifyPlumeApi;
import dev.rocketify.plume.compat.IrisCompat;
import dev.rocketify.plume.newton.NewtonConfig;
import dev.rocketify.plume.newton.plume.ConeParams;
import dev.rocketify.plume.newton.plume.NewtonPlumeMath;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;

/**
 * Debug gizmo visualizer (styled after Sable Camera Anchor's gizmos) for the integrated NewtonThree exhaust push cone
 * and radial collision disk/cylinder. Draws in {@code AFTER_PARTICLES} with the stage's model-view and projection
 * matrices so it stays visible under both vanilla and Iris shaderpacks.
 */
public final class DebugConeRenderer {
    private static final int RING_SEGMENTS = 16;
    private static final int CONE_EDGES = 8;
    private static final int DISK_SPOKES = 8;
    private static final double NOZZLE_BOX_HALF = 0.14;
    private static final double RAY_START_EPSILON = 0.05;

    private static final double[] CONE = new double[2];
    private static final double[] BASIS = new double[6];
    private static final double[] DISK_BASIS = new double[6];

    private DebugConeRenderer() {}

    public static void onThrusterTick(AbstractThrusterBlockEntity be) {
        if (!NewtonConfig.DEBUG_CONE.get() || NewtonConfig.isStandalonePresent()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientThrusterTracker.add(be, mc.gameRenderer.getMainCamera().getPosition());
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (IrisCompat.isShadowPass()) return;
        if (!NewtonConfig.DEBUG_CONE.get() || NewtonConfig.isStandalonePresent()) {
            if (ClientThrusterTracker.size() > 0) ClientThrusterTracker.clear();
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        ClientThrusterTracker.prune(cam);
        final int count = ClientThrusterTracker.size();
        if (count == 0) return;

        final boolean scale = NewtonConfig.SCALE_CONE_WITH_PLUME.get();
        final double cfgLen = NewtonConfig.PLUME_LENGTH.get();
        final double cfgAngle = NewtonConfig.PLUME_HALF_ANGLE_DEG.get();
        final boolean overrideActive = scale && RocketifyPlumeApi.isOverrideActive();
        final boolean splashEnabled = NewtonConfig.SPLASH_PUSH_ENABLED.get()
                && NewtonConfig.SPLASH_FORCE_MULTIPLIER.get() > 0.0;
        final double splashSpread = NewtonConfig.SPLASH_SPREAD.get();
        final double splashMaxR = NewtonConfig.SPLASH_MAX_RADIUS.get();

        RenderType type = RenderType.lines();
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, type.format());
        boolean drewAny = false;

        for (int i = 0; i < count; i++) {
            AbstractThrusterBlockEntity be = ClientThrusterTracker.get(i);
            if (be == null || be.isRemoved()) continue;
            if (!be.isActive() || be.getCurrentThrust() <= 0.0f || !be.isController()) continue;
            AbstractThrusterBlockEntity.WorldExhaustRay ray = be.getWorldExhaustRay();
            if (ray == null) continue;

            double bl = overrideActive ? RocketifyPlumeApi.plumeLength(be) : 0.0;
            double br = bl > 0 ? RocketifyPlumeApi.plumeMaxRadius(be) : 0.0;
            ConeParams.resolve(cfgLen, cfgAngle, scale, overrideActive, bl, br, CONE);
            double length = CONE[0];
            double halfAngle = CONE[1];

            Vec3 nozzle = ray.nozzlePos();
            Vec3 dir = ray.direction();

            // Check center-ray surface hit so the gizmo truncates the cone at impact and draws the collision cylinder.
            double drawLen = length;
            Vec3 hitWorldPos = null;
            Vec3 hitWorldNormal = null;
            if (splashEnabled) {
                Level level = ray.level();
                SubLevel own = Sable.HELPER.getContaining(be);
                Vec3 start = nozzle.add(dir.scale(RAY_START_EPSILON));
                Vec3 end = nozzle.add(dir.scale(length));
                BlockHitResult hit = level.clip(new ClipContext(start, end,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    SubLevel hitSub = Sable.HELPER.getContaining(level, hit.getBlockPos());
                    if (hitSub != own) {
                        Vec3 loc = hit.getLocation();
                        Vec3 worldHit = Sable.HELPER.projectOutOfSubLevel(level, loc);
                        double dist = worldHit.distanceTo(nozzle);
                        if (dist < length) {
                            drawLen = dist;
                            hitWorldPos = worldHit;
                            Vec3 localN = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                            Vec3 n = Sable.HELPER.projectOutOfSubLevel(level, loc.add(localN)).subtract(worldHit);
                            double nLen = n.length();
                            hitWorldNormal = nLen > 1e-6 ? n.scale(1.0 / nLen) : new Vec3(0, 1, 0);
                        }
                    }
                }
            }

            drawNozzleBox(builder, nozzle, cam);
            drawCone(builder, nozzle, dir, drawLen, halfAngle, cam);
            if (hitWorldPos != null && hitWorldNormal != null) {
                double rHit = Math.max(0.5, drawLen * Math.tan(Math.toRadians(halfAngle)));
                double splashR = NewtonPlumeMath.splashRadius(rHit, length - drawLen, splashSpread, splashMaxR);
                double diskH = NewtonPlumeMath.splashDiskHeight(rHit);
                if (splashR > 0.25) {
                    drawCollisionDisk(builder, hitWorldPos, hitWorldNormal, rHit, splashR, diskH, cam);
                }
            }
            drewAny = true;
        }

        if (!drewAny) {
            MeshData empty = builder.build();
            if (empty != null) empty.close();
            return;
        }

        MeshData mesh = builder.build();
        if (mesh == null) return;

        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), RenderSystem.getVertexSorting());
        try {
            type.draw(mesh);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** Cyan anchor cube at the thruster nozzle, matching Sable Camera Anchor's gizmo style. */
    private static void drawNozzleBox(VertexConsumer vc, Vec3 nozzle, Vec3 cam) {
        double x = nozzle.x - cam.x, y = nozzle.y - cam.y, z = nozzle.z - cam.z;
        double h = NOZZLE_BOX_HALF;
        double x0 = x - h, x1 = x + h, y0 = y - h, y1 = y + h, z0 = z - h, z1 = z + h;
        int r = 50, g = 220, b = 255;
        line(vc, x0, y0, z0, x1, y0, z0, r, g, b);
        line(vc, x1, y0, z0, x1, y0, z1, r, g, b);
        line(vc, x1, y0, z1, x0, y0, z1, r, g, b);
        line(vc, x0, y0, z1, x0, y0, z0, r, g, b);
        line(vc, x0, y1, z0, x1, y1, z0, r, g, b);
        line(vc, x1, y1, z0, x1, y1, z1, r, g, b);
        line(vc, x1, y1, z1, x0, y1, z1, r, g, b);
        line(vc, x0, y1, z1, x0, y1, z0, r, g, b);
        line(vc, x0, y0, z0, x0, y1, z0, r, g, b);
        line(vc, x1, y0, z0, x1, y1, z0, r, g, b);
        line(vc, x1, y0, z1, x1, y1, z1, r, g, b);
        line(vc, x0, y0, z1, x0, y1, z1, r, g, b);
    }

    private static void drawCone(VertexConsumer vc, Vec3 nozzle, Vec3 dir,
                                 double length, double halfAngleDeg, Vec3 cam) {
        final double ox = nozzle.x - cam.x, oy = nozzle.y - cam.y, oz = nozzle.z - cam.z;
        final double ax = dir.x, ay = dir.y, az = dir.z;
        final double ex = ox + ax * length, ey = oy + ay * length, ez = oz + az * length;
        final double r = length * Math.tan(Math.toRadians(halfAngleDeg));

        // Centerline axis (bright yellow)
        line(vc, ox, oy, oz, ex, ey, ez, 255, 255, 80);

        double[] b = BASIS;
        NewtonPlumeMath.basis(ax, ay, az, b);
        final double ux = b[0] * r, uy = b[1] * r, uz = b[2] * r;
        final double vx = b[3] * r, vy = b[4] * r, vz = b[5] * r;

        // 8 cone generatrix edges (cyan-blue)
        for (int e = 0; e < CONE_EDGES; e++) {
            double t = (2.0 * Math.PI * e) / CONE_EDGES;
            double c = Math.cos(t), sn = Math.sin(t);
            line(vc, ox, oy, oz, ex + ux * c + vx * sn, ey + uy * c + vy * sn, ez + uz * c + vz * sn, 80, 220, 255);
        }

        // End-cap ring (amber-orange)
        drawRing(vc, ex, ey, ez, ux, uy, uz, vx, vy, vz, 255, 165, 45);
    }

    /** Draws the radial collision donut/cylinder hitbox: inner & outer top/bottom rings, vertical ribs, and radial spokes. */
    private static void drawCollisionDisk(VertexConsumer vc, Vec3 hitPos, Vec3 normal,
                                          double innerR, double outerR, double height, Vec3 cam) {
        final double nx = normal.x, ny = normal.y, nz = normal.z;
        double[] b = DISK_BASIS;
        NewtonPlumeMath.basis(nx, ny, nz, b);
        final double ux = b[0], uy = b[1], uz = b[2];
        final double vx = b[3], vy = b[4], vz = b[5];

        // Bottom (0.05 off surface) and top (cylinder height) centers in camera-relative space.
        double bx = hitPos.x - cam.x + nx * 0.05;
        double by = hitPos.y - cam.y + ny * 0.05;
        double bz = hitPos.z - cam.z + nz * 0.05;
        double tx = hitPos.x - cam.x + nx * height;
        double ty = hitPos.y - cam.y + ny * height;
        double tz = hitPos.z - cam.z + nz * height;

        // Outer cylinder rim rings (vibrant magenta-coral)
        drawRing(vc, bx, by, bz, ux * outerR, uy * outerR, uz * outerR, vx * outerR, vy * outerR, vz * outerR, 255, 80, 180);
        drawRing(vc, tx, ty, tz, ux * outerR, uy * outerR, uz * outerR, vx * outerR, vy * outerR, vz * outerR, 255, 80, 180);

        // Inner donut throat rings (warm orange)
        drawRing(vc, bx, by, bz, ux * innerR, uy * innerR, uz * innerR, vx * innerR, vy * innerR, vz * innerR, 255, 140, 60);
        drawRing(vc, tx, ty, tz, ux * innerR, uy * innerR, uz * innerR, vx * innerR, vy * innerR, vz * innerR, 255, 140, 60);

        // Vertical outer ribs + radial force-direction spokes across the donut cylinder
        for (int s = 0; s < DISK_SPOKES; s++) {
            double a = (2.0 * Math.PI * s) / DISK_SPOKES;
            double c = Math.cos(a), sn = Math.sin(a);
            double rx = ux * c + vx * sn;
            double ry = uy * c + vy * sn;
            double rz = uz * c + vz * sn;

            // Outer vertical rib
            line(vc, bx + rx * outerR, by + ry * outerR, bz + rz * outerR,
                    tx + rx * outerR, ty + ry * outerR, tz + rz * outerR, 255, 80, 180);
            // Mid-height radial push vector spoke (inner -> outer)
            double lift = ((s & 1) == 0 ? 0.25 : 0.65) * height;
            double mx = hitPos.x - cam.x + nx * lift;
            double my = hitPos.y - cam.y + ny * lift;
            double mz = hitPos.z - cam.z + nz * lift;
            line(vc, mx + rx * innerR, my + ry * innerR, mz + rz * innerR,
                    mx + rx * outerR, my + ry * outerR, mz + rz * outerR, 255, 220, 90);
        }
    }

    private static void drawRing(VertexConsumer vc, double cx, double cy, double cz,
                                 double ux, double uy, double uz, double vx, double vy, double vz,
                                 int red, int green, int blue) {
        double px = cx + ux, py = cy + uy, pz = cz + uz;
        for (int s = 1; s <= RING_SEGMENTS; s++) {
            double t = (2.0 * Math.PI * s) / RING_SEGMENTS;
            double c = Math.cos(t), sn = Math.sin(t);
            double qx = cx + ux * c + vx * sn;
            double qy = cy + uy * c + vy * sn;
            double qz = cz + uz * c + vz * sn;
            line(vc, px, py, pz, qx, qy, qz, red, green, blue);
            px = qx; py = qy; pz = qz;
        }
    }

    private static void line(VertexConsumer vc,
                             double x1, double y1, double z1, double x2, double y2, double z2,
                             int red, int green, int blue) {
        float dx = (float) (x2 - x1), dy = (float) (y2 - y1), dz = (float) (z2 - z1);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) return;
        dx /= len; dy /= len; dz /= len;
        vc.addVertex((float) x1, (float) y1, (float) z1).setColor(red, green, blue, 255).setNormal(dx, dy, dz);
        vc.addVertex((float) x2, (float) y2, (float) z2).setColor(red, green, blue, 255).setNormal(dx, dy, dz);
    }
}
