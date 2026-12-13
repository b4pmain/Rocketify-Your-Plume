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
 * Server-tick exhaust sampler. Fills a thruster's {@link PlumeCache} with both direct exhaust-cone hits (axial
 * push) and, when the exhaust hits a surface, radial collision-disk/cylinder hits (outward push along the impact
 * plane with slight upward billow lift). Broadphase AABB gating ensures lone rockets cost zero raycasts.
 * Static scratch state: server thread only.
 */
public final class PlumeSampler {
    private static final double RAY_START_EPSILON = 0.05;
    private static final double CLIP_END_PADDING = 0.5;
    private static final double SPLASH_BILLOW_LIFT = 0.20;

    private static final ArrayList<ServerSubLevel> ALL_CANDIDATES = new ArrayList<>();
    private static final ArrayList<ServerSubLevel> CONE_CANDIDATES = new ArrayList<>();
    private static final ArrayList<ServerSubLevel> DISK_CANDIDATES = new ArrayList<>();
    private static final BoundingBox3d CONE_BOX = new BoundingBox3d();
    private static final BoundingBox3d QUERY_BOX = new BoundingBox3d();
    private static final double[] BASIS = new double[6];
    private static final double[] DISK_BASIS = new double[6];
    private static final double[] PUSH_DIR = new double[3];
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

        final boolean splashEnabled = NewtonConfig.SPLASH_PUSH_ENABLED.get()
                && NewtonConfig.SPLASH_FORCE_MULTIPLIER.get() > 0.0;
        final double splashSpread = NewtonConfig.SPLASH_SPREAD.get();
        final double splashMaxR = NewtonConfig.SPLASH_MAX_RADIUS.get();

        Level level = ray.level();
        Vec3 nozzle = ray.nozzlePos();
        Vec3 dir = ray.direction();
        final double ox = nozzle.x, oy = nozzle.y, oz = nozzle.z;
        final double ax = dir.x, ay = dir.y, az = dir.z;

        double ex = ox + ax * length, ey = oy + ay * length, ez = oz + az * length;
        double r = length * Math.tan(Math.toRadians(halfAngle));
        double cMinX = Math.min(ox, ex) - r, cMinY = Math.min(oy, ey) - r, cMinZ = Math.min(oz, ez) - r;
        double cMaxX = Math.max(ox, ex) + r, cMaxY = Math.max(oy, ey) + r, cMaxZ = Math.max(oz, ez) + r;
        CONE_BOX.set(cMinX, cMinY, cMinZ, cMaxX, cMaxY, cMaxZ);

        double pad = splashEnabled ? splashMaxR : 0.0;
        QUERY_BOX.set(cMinX - pad, cMinY - pad, cMinZ - pad, cMaxX + pad, cMaxY + pad, cMaxZ + pad);

        ArrayList<ServerSubLevel> allCandidates = ALL_CANDIDATES;
        ArrayList<ServerSubLevel> coneCandidates = CONE_CANDIDATES;
        allCandidates.clear();
        coneCandidates.clear();
        for (SubLevel s : Sable.HELPER.getAllIntersecting(level, QUERY_BOX)) {
            if (s == own || s.isRemoved() || !(s instanceof ServerSubLevel ss)) continue;
            allCandidates.add(ss);
            BoundingBox3dc bb = ss.boundingBox();
            if (boxesOverlap(bb, cMinX, cMinY, cMinZ, cMaxX, cMaxY, cMaxZ)) {
                coneCandidates.add(ss);
            }
        }
        if (allCandidates.isEmpty()) {
            cache.clear();
            cache.deferred = false;
            return;
        }

        final int nc = coneCandidates.size();
        final int effRays = nc > 0 ? (halfAngle <= 0.0 ? 1 : rays) : 1; // 1 center ray if only splash candidates exist
        if (!SampleScheduler.tryConsume(effRays)) {
            if (cache.deferred) cache.clear();
            cache.deferred = true;
            allCandidates.clear();
            coneCandidates.clear();
            return;
        }

        cache.clear();
        cache.deferred = false;
        final double k = NewtonConfig.FALLOFF_EXPONENT.get();

        // Track center-ray surface impact (terrain or sublevel) to spawn the radial collision disk.
        boolean surfaceHit = false;
        double hitDist = length;
        Vec3 hitWorldPos = null;
        Vec3 hitWorldNormal = null;

        if (nc > 0) {
            ConePattern pattern = ConePattern.get(effRays, halfAngle);
            final int n = pattern.size();
            final double invN = 1.0 / n;
            double[] b = fillBounds(coneCandidates);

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
                // Always clip ray 0 when splash push is on so terrain hits also generate the radial collision disk.
                boolean isCenter = i == 0 && splashEnabled;
                if (tFar < 0.0 && !isCenter) continue;

                double tEnd = isCenter ? length : Math.min(length, tFar + CLIP_END_PADDING);
                Vec3 start = new Vec3(ox + dx * RAY_START_EPSILON, oy + dy * RAY_START_EPSILON, oz + dz * RAY_START_EPSILON);
                Vec3 end = new Vec3(ox + dx * tEnd, oy + dy * tEnd, oz + dz * tEnd);
                BlockHitResult hit = level.clip(new ClipContext(start, end,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() != HitResult.Type.BLOCK) continue;

                Vec3 loc = hit.getLocation();
                Vec3 worldHit = Sable.HELPER.projectOutOfSubLevel(level, loc);
                double dist = worldHit.distanceTo(nozzle);

                SubLevel hitSub = Sable.HELPER.getContaining(level, hit.getBlockPos());
                if (isCenter && hitSub != own && dist < length) {
                    surfaceHit = true;
                    hitDist = dist;
                    hitWorldPos = worldHit;
                    hitWorldNormal = worldNormal(level, loc, worldHit, hit);
                }

                if (hitSub == null) continue;
                ServerSubLevel target = findCandidate(coneCandidates, hitSub);
                if (target == null) continue;

                double w = NewtonPlumeMath.falloff(dist, length, k) * invN;
                if (w > 0.0) cache.add(target, loc.x, loc.y, loc.z, ax, ay, az, w);
            }
        } else if (splashEnabled) {
            // No ship inside the cone, only nearby in the splash reach box: cast 1 center ray to check for surface impact.
            Vec3 start = new Vec3(ox + ax * RAY_START_EPSILON, oy + ay * RAY_START_EPSILON, oz + az * RAY_START_EPSILON);
            Vec3 end = new Vec3(ox + ax * length, oy + ay * length, oz + az * length);
            BlockHitResult hit = level.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK) {
                SubLevel hitSub = Sable.HELPER.getContaining(level, hit.getBlockPos());
                if (hitSub != own) {
                    Vec3 loc = hit.getLocation();
                    Vec3 worldHit = Sable.HELPER.projectOutOfSubLevel(level, loc);
                    double dist = worldHit.distanceTo(nozzle);
                    if (dist < length) {
                        surfaceHit = true;
                        hitDist = dist;
                        hitWorldPos = worldHit;
                        hitWorldNormal = worldNormal(level, loc, worldHit, hit);
                    }
                }
            }
        }

        // Radial collision-disk / cylinder force transfer when the exhaust hits a surface.
        if (splashEnabled && surfaceHit && hitWorldPos != null && hitWorldNormal != null) {
            sampleSplashDisk(level, own, allCandidates, cache,
                    hitWorldPos, hitWorldNormal, hitDist, length, halfAngle,
                    splashSpread, splashMaxR, k);
        }

        allCandidates.clear();
        coneCandidates.clear();
        DISK_CANDIDATES.clear();
    }

    private static void sampleSplashDisk(Level level, SubLevel own, ArrayList<ServerSubLevel> allCandidates,
                                         PlumeCache<ServerSubLevel> cache, Vec3 hitPos, Vec3 hitNormal,
                                         double hitDist, double length, double halfAngleDeg,
                                         double splashSpread, double splashMaxR, double k) {
        double rHit = Math.max(0.5, hitDist * Math.tan(Math.toRadians(halfAngleDeg)));
        double remaining = length - hitDist;
        double splashR = NewtonPlumeMath.splashRadius(rHit, remaining, splashSpread, splashMaxR);
        if (!(splashR > 0.25)) return;
        double diskH = NewtonPlumeMath.splashDiskHeight(rHit);

        double span = splashR + diskH;
        double dMinX = hitPos.x - span, dMinY = hitPos.y - span, dMinZ = hitPos.z - span;
        double dMaxX = hitPos.x + span, dMaxY = hitPos.y + span, dMaxZ = hitPos.z + span;

        ArrayList<ServerSubLevel> diskCandidates = DISK_CANDIDATES;
        diskCandidates.clear();
        for (int i = 0; i < allCandidates.size(); i++) {
            ServerSubLevel ss = allCandidates.get(i);
            if (boxesOverlap(ss.boundingBox(), dMinX, dMinY, dMinZ, dMaxX, dMaxY, dMaxZ)) {
                diskCandidates.add(ss);
            }
        }
        final int nd = diskCandidates.size();
        if (nd == 0) return;

        final int diskRays = Math.min(NewtonConfig.SPLASH_RAYS.get(), NewtonConfig.MAX_RAYS_PER_TICK.get());
        if (diskRays <= 0 || !SampleScheduler.tryConsume(diskRays)) return;

        final double splashForceMul = NewtonConfig.SPLASH_FORCE_MULTIPLIER.get();
        final double invN = splashForceMul / diskRays;
        double[] b = fillBounds(diskCandidates);

        final double nx = hitNormal.x, ny = hitNormal.y, nz = hitNormal.z;
        double[] basis = DISK_BASIS;
        NewtonPlumeMath.basis(nx, ny, nz, basis);
        final double ux = basis[0], uy = basis[1], uz = basis[2];
        final double vx = basis[3], vy = basis[4], vz = basis[5];

        for (int i = 0; i < diskRays; i++) {
            double angle = (2.0 * Math.PI * i) / diskRays;
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            double rdx = ux * c + vx * s;
            double rdy = uy * c + vy * s;
            double rdz = uz * c + vz * s;

            // Alternate ray height across the cylinder thickness (25% and 65%) to cover the disk volume cheaply.
            double lift = ((i & 1) == 0 ? 0.25 : 0.65) * diskH;
            double rox = hitPos.x + nx * lift;
            double roy = hitPos.y + ny * lift;
            double roz = hitPos.z + nz * lift;

            double tFar = -1.0;
            for (int j = 0; j < nd; j++) {
                int o = j * 6;
                double entry = NewtonPlumeMath.raySlab(rox, roy, roz, rdx, rdy, rdz,
                        b[o], b[o + 1], b[o + 2], b[o + 3], b[o + 4], b[o + 5], splashR);
                if (entry >= 0.0 && NewtonPlumeMath.lastExit > tFar) tFar = NewtonPlumeMath.lastExit;
            }
            if (tFar < 0.0) continue;

            double tEnd = Math.min(splashR, tFar + CLIP_END_PADDING);
            Vec3 start = new Vec3(rox + rdx * RAY_START_EPSILON, roy + rdy * RAY_START_EPSILON, roz + rdz * RAY_START_EPSILON);
            Vec3 end = new Vec3(rox + rdx * tEnd, roy + rdy * tEnd, roz + rdz * tEnd);
            BlockHitResult hit = level.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.BLOCK) continue;

            SubLevel hitSub = Sable.HELPER.getContaining(level, hit.getBlockPos());
            if (hitSub == null || hitSub == own) continue;
            ServerSubLevel target = findCandidate(diskCandidates, hitSub);
            if (target == null) continue;

            Vec3 loc = hit.getLocation();
            Vec3 worldHit = Sable.HELPER.projectOutOfSubLevel(level, loc);
            double radialDist = Math.sqrt(
                    (worldHit.x - rox) * (worldHit.x - rox)
                            + (worldHit.y - roy) * (worldHit.y - roy)
                            + (worldHit.z - roz) * (worldHit.z - roz));
            double w = NewtonPlumeMath.splashFalloff(hitDist, radialDist, length, splashR, k) * invN;
            if (w > 0.0) {
                NewtonPlumeMath.splashRadialDirection(ux, uy, uz, vx, vy, vz, nx, ny, nz,
                        angle, SPLASH_BILLOW_LIFT, PUSH_DIR);
                cache.add(target, loc.x, loc.y, loc.z, PUSH_DIR[0], PUSH_DIR[1], PUSH_DIR[2], w);
            }
        }
    }

    /** World-space surface normal of a block hit, projected cleanly out of any rotated Sable sublevel. */
    private static Vec3 worldNormal(Level level, Vec3 localHit, Vec3 worldHit, BlockHitResult hit) {
        Vec3 localN = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 worldTip = Sable.HELPER.projectOutOfSubLevel(level, localHit.add(localN));
        Vec3 n = worldTip.subtract(worldHit);
        double len = n.length();
        return len > 1e-6 ? n.scale(1.0 / len) : new Vec3(0, 1, 0);
    }

    private static double[] fillBounds(ArrayList<ServerSubLevel> list) {
        int n = list.size();
        double[] b = bounds;
        if (b.length < n * 6) {
            b = new double[n * 6];
            bounds = b;
        }
        for (int c = 0; c < n; c++) {
            BoundingBox3dc bb = list.get(c).boundingBox();
            int o = c * 6;
            b[o] = bb.minX(); b[o + 1] = bb.minY(); b[o + 2] = bb.minZ();
            b[o + 3] = bb.maxX(); b[o + 4] = bb.maxY(); b[o + 5] = bb.maxZ();
        }
        return b;
    }

    private static boolean boxesOverlap(BoundingBox3dc bb,
                                        double minX, double minY, double minZ,
                                        double maxX, double maxY, double maxZ) {
        return bb.maxX() >= minX && bb.minX() <= maxX
                && bb.maxY() >= minY && bb.minY() <= maxY
                && bb.maxZ() >= minZ && bb.minZ() <= maxZ;
    }

    private static ServerSubLevel findCandidate(ArrayList<ServerSubLevel> list, SubLevel hitSub) {
        for (int c = 0; c < list.size(); c++) {
            ServerSubLevel cand = list.get(c);
            if (cand == hitSub) return cand;
        }
        return null;
    }
}
