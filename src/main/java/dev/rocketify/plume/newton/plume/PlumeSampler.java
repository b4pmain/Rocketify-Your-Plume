package dev.rocketify.plume.newton.plume;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.api.RocketifyPlumeApi;
import dev.rocketify.plume.newton.NewtonConfig;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Server-tick cone sampler. Fills a thruster's {@link PlumeCache} with hits on other sublevels.
 * Static scratch state: server thread only.
 */
public final class PlumeSampler {
    private static final double RAY_START_EPSILON = 0.05;
    private static final double CLIP_END_PADDING = 0.5;

    private static final ArrayList<ServerSubLevel> CANDIDATES = new ArrayList<>();
    private static final BoundingBox3d CONE_BOX = new BoundingBox3d();
    private static final double[] BASIS = new double[6];
    private static final double[] CONE = new double[2];
    private static double[] bounds = new double[6 * 8];

    private PlumeSampler() {}

    public static void sample(AbstractThrusterBlockEntity be, PlumeCache<ServerSubLevel> cache) {
        Level beLevel = be.getLevel();
        if (beLevel == null || beLevel.isClientSide() || !NewtonConfig.isActive()) return;

        if (!be.isActive() || be.getCurrentThrust() <= 0.0f) {
            cache.clear();
            return;
        }
        if (!be.isController() || NewtonConfig.PLUME_FORCE_MULTIPLIER.get() <= 0.0) {
            cache.clear();
            return;
        }
        final int rays = Math.min(NewtonConfig.SAMPLE_RAYS.get(), NewtonConfig.MAX_RAYS_PER_TICK.get());
        if (rays <= 0) {
            cache.clear();
            return;
        }
        SubLevel own = Sable.HELPER.getContaining(be);
        if (own == null) {
            cache.clear();
            return;
        }
        if (!cache.deferred && !SampleScheduler.isDue(beLevel.getGameTime(),
                SampleScheduler.phaseHash(be.getBlockPos().asLong()), NewtonConfig.SAMPLE_INTERVAL_TICKS.get())) {
            return;
        }

        AbstractThrusterBlockEntity.WorldExhaustRay ray = be.getWorldExhaustRay();
        if (ray == null) {
            cache.clear();
            return;
        }

        final boolean scale = NewtonConfig.SCALE_CONE_WITH_PLUME.get();
        final boolean overrideActive = scale && RocketifyPlumeApi.isOverrideActive();
        final double plumeLen = overrideActive ? RocketifyPlumeApi.plumeLength(be) : 0.0;
        final double plumeRad = plumeLen > 0 ? RocketifyPlumeApi.plumeMaxRadius(be) : 0.0;
        double[] cone = CONE;
        ConeParams.resolve(NewtonConfig.PLUME_LENGTH.get(), NewtonConfig.PLUME_HALF_ANGLE_DEG.get(),
                scale, overrideActive, plumeLen, plumeRad, cone);
        final double length = cone[0];
        final double halfAngle = cone[1];

        Level level = ray.level();
        Vec3 nozzle = ray.nozzlePos();
        Vec3 dir = ray.direction();
        final double ox = nozzle.x, oy = nozzle.y, oz = nozzle.z;
        final double ax = dir.x, ay = dir.y, az = dir.z;

        double ex = ox + ax * length, ey = oy + ay * length, ez = oz + az * length;
        double r = length * Math.tan(Math.toRadians(halfAngle));
        CONE_BOX.set(Math.min(ox, ex) - r, Math.min(oy, ey) - r, Math.min(oz, ez) - r,
                Math.max(ox, ex) + r, Math.max(oy, ey) + r, Math.max(oz, ez) + r);

        ArrayList<ServerSubLevel> candidates = CANDIDATES;
        candidates.clear();
        for (SubLevel s : Sable.HELPER.getAllIntersecting(level, CONE_BOX)) {
            if (s == own || s.isRemoved() || !(s instanceof ServerSubLevel ss)) continue;
            candidates.add(ss);
        }
        final int nc = candidates.size();
        if (nc == 0) {
            cache.clear();
            cache.deferred = false;
            return;
        }

        final int effRays = halfAngle <= 0.0 ? 1 : rays;
        if (!SampleScheduler.tryConsume(effRays)) {
            if (cache.deferred) cache.clear();
            cache.deferred = true;
            candidates.clear();
            return;
        }

        cache.clear();
        cache.deferred = false;
        final double k = NewtonConfig.FALLOFF_EXPONENT.get();
        ConePattern pattern = ConePattern.get(effRays, halfAngle);
        final int n = pattern.size();
        final double invN = 1.0 / n;

        double[] b = bounds;
        if (b.length < nc * 6) {
            b = new double[nc * 6];
            bounds = b;
        }
        for (int c = 0; c < nc; c++) {
            BoundingBox3dc bb = candidates.get(c).boundingBox();
            int o = c * 6;
            b[o] = bb.minX(); b[o + 1] = bb.minY(); b[o + 2] = bb.minZ();
            b[o + 3] = bb.maxX(); b[o + 4] = bb.maxY(); b[o + 5] = bb.maxZ();
        }

        double[] basis = BASIS;
        NewtonPlumeMath.basis(ax, ay, az, basis);
        final double ux = basis[0], uy = basis[1], uz = basis[2];
        final double vx = basis[3], vy = basis[4], vz = basis[5];

        for (int i = 0; i < n; i++) {
            double px = pattern.offX(i), py = pattern.offY(i);
            double dx = ax + px * ux + py * vx;
            double dy = ay + px * uy + py * vy;
            double dz = az + px * uz + py * vz;
            double inv = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx *= inv; dy *= inv; dz *= inv;

            double tFar = -1.0;
            for (int c = 0; c < nc; c++) {
                int o = c * 6;
                double entry = NewtonPlumeMath.raySlab(ox, oy, oz, dx, dy, dz,
                        b[o], b[o + 1], b[o + 2], b[o + 3], b[o + 4], b[o + 5], length);
                if (entry >= 0.0 && NewtonPlumeMath.lastExit > tFar) tFar = NewtonPlumeMath.lastExit;
            }
            if (tFar < 0.0) continue;

            double tEnd = Math.min(length, tFar + CLIP_END_PADDING);
            Vec3 start = new Vec3(ox + dx * RAY_START_EPSILON, oy + dy * RAY_START_EPSILON, oz + dz * RAY_START_EPSILON);
            Vec3 end = new Vec3(ox + dx * tEnd, oy + dy * tEnd, oz + dz * tEnd);
            BlockHitResult hit = level.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.BLOCK) continue;

            SubLevel hitSub = Sable.HELPER.getContaining(level, hit.getBlockPos());
            if (hitSub == null) continue;
            ServerSubLevel target = null;
            for (int c = 0; c < nc; c++) {
                ServerSubLevel cand = candidates.get(c);
                if (cand == hitSub) { target = cand; break; }
            }
            if (target == null) continue;

            Vec3 loc = hit.getLocation();
            Vec3 worldHit = Sable.HELPER.projectOutOfSubLevel(level, loc);
            double w = NewtonPlumeMath.falloff(worldHit.distanceTo(nozzle), length, k) * invN;
            if (w > 0.0) cache.add(target, loc.x, loc.y, loc.z, w);
        }
        candidates.clear();
    }
}
