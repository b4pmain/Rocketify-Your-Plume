package dev.rocketify.plume.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.cluster.PlumeCluster;
import dev.rocketify.plume.client.cluster.PlumeRegistries;
import dev.rocketify.plume.client.cluster.PlumeSource;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import dev.rocketify.plume.compat.IrisCompat;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ProfileKind;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Draws one Rocketify plume per thruster cluster, from the cluster's leader. Called from the CPS plume renderer,
 * so the pose is already at the leader block's corner, including Sable sublevel transforms.
 *
 * <p>Clusters are kept in world space and may span sublevels. Each frame the cluster's centroid and axis are
 * interpolated between the previous and current tick, then brought into the leader's frame-local space with the
 * leader sublevel's render pose for the frame ({@code ClientSubLevelAccess.renderPose(partialTicks)}), so the plume
 * stays attached to the leader's ship between ticks. A leader off any sublevel uses the world values as they are.
 *
 * <p>Under an Iris shaderpack, each plume's outer hull is also queued in camera-relative space and drawn depth-only
 * at {@link #flushDepthHulls}, so a deferred pack does not classify the pixels behind the plume as sky.
 *
 * <p>Render thread only: the mesh builder, shape, sink, depth queue and maths scratch objects are static and reused.
 */
public final class RocketifyPlumeRenderer {
    /** Game time is wrapped to one hour before the float conversion, so sub-tick precision holds in old worlds. */
    private static final long TIME_WRAP_TICKS = 20L * 60 * 60;
    /**
     * Time constant, in seconds, of the drawn cut's ease toward its collision target. Closes about 0.34 of the gap
     * per frame at 60 FPS, matching the old fixed 0.35 per frame, at any frame rate.
     */
    private static final double CUT_TAU = 0.04;
    /** Time constant, in seconds, of the per-frame ease of the drawn length and brightness. */
    private static final double DRAW_EASE_TAU = 0.08;
    /** Time constant, in seconds, of the cluster merge/split radius and centroid transition (~95% settled in 0.2 s). */
    private static final double MERGE_EASE_TAU = 0.065;
    /** Longest frame gap eased in one step; a longer pause (menu, world load) snaps instead of replaying. */
    private static final double MAX_FRAME_SECONDS = 1.0;
    /** A cut closer than this to the full length draws no splash. */
    private static final float HIT_MARGIN = 0.05f;

    private static final PlumeMeshBuilder BUILDER = new PlumeMeshBuilder();
    private static final PlumeShape SHAPE = new PlumeShape();
    private static final Sink SINK = new Sink();
    private static final PlumeVertexQueue DEFERRED_STREAKS = new PlumeVertexQueue();
    private static final PlumeVertexQueue DEFERRED_CLOUD = new PlumeVertexQueue();
    private static final PlumeDepthQueue DEPTH_QUEUE = new PlumeDepthQueue();
    private static final float[] QUEUE_MATRIX = new float[16];
    private static final Vector3f QUEUE_NORMAL = new Vector3f();
    private static final Quaternionf ROTATION = new Quaternionf();
    /** The cluster centroid and axis for this frame: world space, then the leader's frame-local space. */
    private static final Vector3d CENTROID = new Vector3d();
    private static final Vector3d AXIS = new Vector3d();
    private static final Vector3d LERP_TARGET = new Vector3d();
    /** The cluster's drawn bend for this frame: world space, then the leader's frame-local space. */
    private static final Vector3d BEND = new Vector3d();
    /** The drawn bend in plume-local space (after undoing the axis rotation). */
    private static final Vector3f BEND_LOCAL = new Vector3f();
    /** Time constant, in seconds, of the per-frame ease of the drawn bend. */
    private static final double BEND_EASE_TAU = 0.25;

    private RocketifyPlumeRenderer() {
    }

    public static void render(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer) {
        Level level = be.getLevel();
        if (level == null || IrisCompat.isShadowPass()) {
            return;
        }
        // Only a cluster's leader draws; a thruster tracked this tick gets its cluster on the next client tick.
        // Tracked, not PlumeActivity-active: a shut-down thruster stays tracked while its plume fades out.
        PlumeSource source = PlumeTracking.sourceFor(be);
        if (source == null) {
            return;
        }
        PlumeCluster cluster = PlumeRegistries.instance().clusterFor(source);
        if (cluster == null || cluster.leader != source) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        interpolate(cluster, partialTicks);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distanceSqr = CENTROID.distanceSquared(camera.x, camera.y, camera.z);
        double maxDistance = ClientConfig.MAX_RENDER_DISTANCE.get();
        if (distanceSqr > maxDistance * maxDistance) {
            return;
        }
        StyleParams style = StyleTable.of(cluster.style);
        float brightness = ClientConfig.BRIGHTNESS.get().floatValue();
        double worldY = CENTROID.y;
        double dt = frameSeconds(cluster);
        double length = easeDrawn(cluster, dt, lengthOf(cluster), brightness * cluster.fade);
        easeMerge(cluster, dt);
        if (!(length > 0)) {
            // Nothing is drawn: ease toward straight so the plume does not pop bent when it comes back.
            easeBend(cluster, dt, true);
            return;
        }

        PlumeShape shape = SHAPE.reset();
        shape.style = style;
        shape.length = (float) length;
        shape.baseRadius = (float) (cluster.drawnBaseRadius * style.widthMul());
        if (ClientConfig.PLUME_EXPANSION.get()) {
            shape.expansionFactor = (float) PlumeMath.expansionFactor(
                    worldY, ClientConfig.EXPANSION_MIN_Y.get(), ClientConfig.EXPANSION_MAX_Y.get());
        }
        applyCollision(cluster, shape, dt);
        // Same predicate the mesh uses (shape.hit), so the bend only straightens when a hit plume is actually drawn.
        easeBend(cluster, dt, shape.hit);
        BEND.set(cluster.bendX, cluster.bendY, cluster.bendZ);
        CENTROID.add(cluster.mergeOffX, cluster.mergeOffY, cluster.mergeOffZ);
        toLeaderFrame(be, partialTicks);
        PlumeFrame.axisRotation(AXIS.x, AXIS.y, AXIS.z, ROTATION);
        shape.seed = pos.hashCode();
        shape.brightness = cluster.drawnBrightness;
        shape.power = cluster.power;
        shape.maxDiamonds = ClientConfig.MAX_DIAMONDS.get();
        if (cluster.style != PlumeStyle.PLASMA && cluster.style != PlumeStyle.ION && cluster.style != PlumeStyle.NONE) {
            shape.clusterTurbulence = (float) PlumeMath.clusterTurbulenceFactor(
                    cluster.count, cluster.engineEquivalent);
        }
        applyBend(shape);

        // Coarsen-only by on-screen size: never finer than plain distance would give, with hysteresis against popping.
        // The size is the cluster's full-power length, not the eased drawn one, so throttle and ignition never
        // change the detail.
        Lod lod = Lod.forPlume(Math.sqrt(distanceSqr), fullPowerLengthOf(cluster), shape.baseRadius,
                ClientConfig.LOD_NEAR.get(), ClientConfig.LOD_FAR.get(), cluster.lastLod,
                PlumeRegistries.instance().clusterCount());
        cluster.lastLod = (byte) lod.ordinal();
        float time = ((level.getGameTime() % TIME_WRAP_TICKS) + partialTicks) / 20f;

        ClientConfig.RenderMode mode = ClientConfig.RENDER_MODE.get();
        shape.textured = mode != ClientConfig.RenderMode.LIGHTNING;
        boolean deferForShaders = IrisCompat.shaderPackInUse();

        ms.pushPose();
        try {
            // The pose origin is the leader block's corner; the centroid is now in the same frame-local space.
            ms.translate(CENTROID.x - pos.getX(), CENTROID.y - pos.getY(), CENTROID.z - pos.getZ());
            ms.mulPose(ROTATION);
            PoseStack.Pose pose = ms.last();
            // The depth hull is teed from the colour build, so there is no second mesh build for it. The pose is
            // camera-relative (it already holds any Sable sublevel transform), so the queued positions need only the
            // stage's camera rotation and projection at flush.
            PlumeVertexSink depthOut = null;
            if (depthPassActive()) {
                DEPTH_QUEUE.setMatrix(pose.pose().get(QUEUE_MATRIX));
                depthOut = DEPTH_QUEUE;
            }
            if (deferForShaders) {
                // Shaderpacks with separateEntityDraws=false (e.g. Solas) flush block entities before deferred1,
                // which then overwrites colortex0 with sky wherever depthtex0 == 1. Queue the plume and draw it at
                // AFTER_PARTICLES instead, after deferred1 has already rendered the sky.
                PlumeVertexQueue queue = style.cloudTexture() ? DEFERRED_CLOUD : DEFERRED_STREAKS;
                pose.transformNormal(0f, 1f, 0f, QUEUE_NORMAL);
                queue.setPose(pose.pose().get(QUEUE_MATRIX), QUEUE_NORMAL.x, QUEUE_NORMAL.y, QUEUE_NORMAL.z);
                BUILDER.build(shape, lod, time, queue, depthOut);
            } else {
                VertexConsumer consumer = buffer.getBuffer(PlumeRenderTypes.get(mode, style.cloudTexture()));
                SINK.begin(consumer, pose);
                BUILDER.build(shape, lod, time, SINK, depthOut);
            }
        } finally {
            SINK.end();
            ms.popPose();
        }
    }

    /**
     * Seconds since the cluster was last drawn, capped at {@link #MAX_FRAME_SECONDS}, and records this frame. The
     * first frame of a cluster has no previous time and gives 0, so it eases nothing.
     */
    private static double frameSeconds(PlumeCluster cluster) {
        long now = System.nanoTime();
        double dt = cluster.lastFrameNanos == 0 ? 0 : Math.min((now - cluster.lastFrameNanos) / 1e9, MAX_FRAME_SECONDS);
        cluster.lastFrameNanos = now;
        return dt;
    }

    /**
     * Eases the cluster's drawn length and brightness toward their targets over {@code dt} seconds (frame-rate
     * independent, tau {@link #DRAW_EASE_TAU}), and returns the drawn length. A new cluster (drawn length 0) grows
     * in over the frames after its first. A non-finite target counts as 0.
     */
    private static double easeDrawn(PlumeCluster cluster, double dt, double targetLength, float targetBrightness) {
        double length = targetLength > 0 && targetLength < Double.POSITIVE_INFINITY ? targetLength : 0;
        double brightness = targetBrightness > 0 && targetBrightness < Float.POSITIVE_INFINITY ? targetBrightness : 0;
        double tau = cluster.style == PlumeStyle.RCS ? DRAW_EASE_TAU / 3.0 : DRAW_EASE_TAU;
        cluster.drawnLength = (float) PlumeMath.ease(cluster.drawnLength, length, dt, tau);
        cluster.drawnBrightness = (float) PlumeMath.ease(cluster.drawnBrightness, brightness, dt, tau);
        return cluster.drawnLength;
    }

    /**
     * Eases the cluster's drawn base radius toward {@link PlumeCluster#baseRadius} and its merge centroid offset
     * toward 0 over ~0.2 s (tau {@link #MERGE_EASE_TAU}; 3x faster for RCS). A brand-new cluster starts at its
     * target base radius so ignition does not begin as a zero-width needle.
     */
    private static void easeMerge(PlumeCluster cluster, double dt) {
        double targetRadius = cluster.baseRadius > 0 && cluster.baseRadius < Float.POSITIVE_INFINITY ? cluster.baseRadius : 0;
        double tau = cluster.style == PlumeStyle.RCS ? MERGE_EASE_TAU / 3.0 : MERGE_EASE_TAU;
        if (!(cluster.drawnBaseRadius > 0)) {
            cluster.drawnBaseRadius = (float) targetRadius;
        } else {
            cluster.drawnBaseRadius = (float) PlumeMath.ease(cluster.drawnBaseRadius, targetRadius, dt, tau);
        }
        cluster.mergeOffX = (float) PlumeMath.ease(cluster.mergeOffX, 0, dt, tau);
        cluster.mergeOffY = (float) PlumeMath.ease(cluster.mergeOffY, 0, dt, tau);
        cluster.mergeOffZ = (float) PlumeMath.ease(cluster.mergeOffZ, 0, dt, tau);
    }

    /**
     * Writes the cluster's world centroid and unit axis for this frame into {@link #CENTROID} and {@link #AXIS},
     * interpolated from the previous tick's values, so they move in step with the interpolated sublevel poses.
     */
    private static void interpolate(PlumeCluster c, float partialTicks) {
        CENTROID.set(c.prevCx, c.prevCy, c.prevCz).lerp(LERP_TARGET.set(c.cx, c.cy, c.cz), partialTicks);
        AXIS.set(c.prevAx, c.prevAy, c.prevAz).lerp(LERP_TARGET.set(c.ax, c.ay, c.az), partialTicks);
        normalizeAxis();
    }

    /**
     * Converts {@link #CENTROID} and {@link #AXIS} from world space into the leader's frame-local space, using the
     * leader sublevel's render pose for this frame. Unchanged when the leader is not on a sublevel.
     */
    private static void toLeaderFrame(AbstractThrusterBlockEntity be, float partialTicks) {
        ClientSubLevelAccess subLevel = Sable.HELPER.getContainingClient(be);
        if (subLevel == null) {
            return;
        }
        Pose3dc pose = subLevel.renderPose(partialTicks);
        pose.transformPositionInverse(CENTROID);
        pose.transformNormalInverse(AXIS);
        normalizeAxis();
        // The bend is a direction times a strength: rotate it like the axis and keep its length.
        double bendLength = BEND.length();
        if (bendLength > 0) {
            pose.transformNormalInverse(BEND);
            double rotated = BEND.length();
            BEND.mul(rotated > 1e-9 ? bendLength / rotated : 0);
        }
    }

    /**
     * Eases the cluster's drawn world bend toward its target over {@code dt} seconds (tau {@link #BEND_EASE_TAU}).
     * A non-finite target counts as 0. While {@code straight} the target is 0 (the mesh draws a drawn-hit plume
     * straight, see {@link PlumeMath#isDrawnHit}), so the bend eases back in from straight once the hit clears.
     */
    private static void easeBend(PlumeCluster cluster, double dt, boolean straight) {
        boolean hit = straight;
        double tau = cluster.style == PlumeStyle.RCS ? BEND_EASE_TAU / 3.0 : BEND_EASE_TAU;
        cluster.bendX = (float) PlumeMath.ease(cluster.bendX, hit ? 0 : finiteOrZero(cluster.bendTx), dt, tau);
        cluster.bendY = (float) PlumeMath.ease(cluster.bendY, hit ? 0 : finiteOrZero(cluster.bendTy), dt, tau);
        cluster.bendZ = (float) PlumeMath.ease(cluster.bendZ, hit ? 0 : finiteOrZero(cluster.bendTz), dt, tau);
    }

    private static double finiteOrZero(double v) {
        return Double.isFinite(v) ? v : 0;
    }

    /**
     * Fills the shape's plume-local bend from {@link #BEND} (already in the leader's frame-local space): undoes the
     * axis rotation (the same {@link #ROTATION} the mesh is drawn with), so plume-local Y is the axis, and drops
     * that axial component. The mesh moves rings toward {@code (bendX, bendZ)}, which the rotation and pose carry
     * back to the world bend direction, i.e. away from the sideways travel. No bend when disabled or at 0 degrees.
     */
    private static void applyBend(PlumeShape shape) {
        double maxDeg = ClientConfig.BEND_MAX_ANGLE_DEG.get();
        if (!ClientConfig.PLUME_BEND.get() || !(maxDeg > 0)) {
            return;
        }
        ROTATION.transformInverse(BEND_LOCAL.set((float) BEND.x, (float) BEND.y, (float) BEND.z));
        float strength = (float) Math.sqrt(BEND_LOCAL.x * BEND_LOCAL.x + BEND_LOCAL.z * BEND_LOCAL.z);
        if (!(strength > 1e-4f)) {
            return;
        }
        if (strength > 1f) {
            BEND_LOCAL.x /= strength;
            BEND_LOCAL.z /= strength;
            strength = 1f;
        }
        shape.bendX = BEND_LOCAL.x;
        shape.bendZ = BEND_LOCAL.z;
        shape.bendAngleRad = (float) Math.toRadians(maxDeg * strength);
    }

    /** Normalizes {@link #AXIS}; a degenerate one (opposite axes lerped to zero) points straight down. */
    private static void normalizeAxis() {
        double length = AXIS.length();
        if (length > 1e-9) {
            AXIS.div(length);
        } else {
            AXIS.set(0, -1, 0);
        }
    }

    /** Depth hulls are queued only with a shaderpack active, and never from the shadow pass. */
    private static boolean depthPassActive() {
        return ClientConfig.DEPTH_PASS.get() && IrisCompat.shaderPackInUse() && !IrisCompat.isShadowPass();
    }

    /** Drops queued deferred plumes and depth hulls so an aborted frame cannot leak geometry into the next. */
    public static void beginFrame() {
        DEFERRED_STREAKS.beginFrame();
        DEFERRED_CLOUD.beginFrame();
        DEPTH_QUEUE.beginFrame();
    }

    /**
     * Draws this frame's shaderpack-deferred plumes with the stage's camera rotation ({@code modelView}) and
     * {@code projection}, then clears the queues. Runs at {@code AFTER_PARTICLES} (after Iris's deferred sky pass),
     * so additive plumes render cleanly on top of the sky in every {@link ClientConfig.RenderMode}.
     */
    public static void flushDeferredPlumes(Matrix4f modelView, Matrix4f projection) {
        if (DEFERRED_STREAKS.vertexCount() == 0 && DEFERRED_CLOUD.vertexCount() == 0) {
            return;
        }
        try {
            ClientConfig.RenderMode mode = ClientConfig.RENDER_MODE.get();
            Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            modelViewStack.set(modelView);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(projection, RenderSystem.getVertexSorting());
            try {
                flushVertexQueue(DEFERRED_STREAKS, PlumeRenderTypes.get(mode, false));
                flushVertexQueue(DEFERRED_CLOUD, PlumeRenderTypes.get(mode, true));
            } finally {
                RenderSystem.restoreProjectionMatrix();
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            DEFERRED_STREAKS.beginFrame();
            DEFERRED_CLOUD.beginFrame();
        }
    }

    private static void flushVertexQueue(PlumeVertexQueue queue, RenderType type) {
        int count = queue.vertexCount();
        if (count == 0) {
            return;
        }
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, type.format());
        float[] p = queue.positions();
        int[] c = queue.colors();
        float[] uv = queue.uvs();
        float[] n = queue.normals();
        for (int i = 0; i < count; i++) {
            int p3 = 3 * i;
            int uv2 = 2 * i;
            builder.addVertex(p[p3], p[p3 + 1], p[p3 + 2])
                    .setColor(c[i])
                    .setUv(uv[uv2], uv[uv2 + 1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(n[p3], n[p3 + 1], n[p3 + 2]);
        }
        MeshData mesh = builder.build();
        if (mesh != null) {
            type.draw(mesh);
        }
    }

    /**
     * Draws this frame's queued hulls depth-only with the stage's camera rotation ({@code modelView}) and
     * {@code projection}, then clears the queue. Draws nothing when nothing was queued (no shaderpack).
     */
    public static void flushDepthHulls(Matrix4f modelView, Matrix4f projection) {
        int count = DEPTH_QUEUE.vertexCount();
        if (count == 0) {
            return;
        }
        try {
            RenderType type = PlumeRenderTypes.depth(ClientConfig.RENDER_MODE.get());
            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, type.format());
            float[] p = DEPTH_QUEUE.positions();
            for (int i = 0; i < 3 * count; i += 3) {
                // Opaque white at the texture centre; BufferBuilder skips elements the format lacks.
                builder.addVertex(p[i], p[i + 1], p[i + 2])
                        .setColor(0xFFFFFFFF)
                        .setUv(0.5f, 0.5f)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(0f, 1f, 0f);
            }
            MeshData mesh = builder.build();
            if (mesh == null) {
                return;
            }
            Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            modelViewStack.set(modelView);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(projection, RenderSystem.getVertexSorting());
            // The DEPTH_WRITE shard only masks colour, and AFTER_WEATHER runs with depth writes off outside
            // Fabulous (shaderpacks always are), so turn them on for the hull and restore the stage's mask after.
            RenderSystem.depthMask(true);
            try {
                type.draw(mesh);
            } finally {
                RenderSystem.depthMask(Minecraft.useShaderTransparency());
                RenderSystem.restoreProjectionMatrix();
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            DEPTH_QUEUE.beginFrame();
        }
    }

    /** Full plume length of a cluster before any cut: power, style and cluster size. */
    public static double lengthOf(PlumeCluster cluster) {
        return lengthAt(cluster, cluster.power);
    }

    /** {@link #lengthOf} at power 1: the cluster's length at full throttle, whatever its power now. Sizes the LOD. */
    public static double fullPowerLengthOf(PlumeCluster cluster) {
        return lengthAt(cluster, 1);
    }

    private static double lengthAt(PlumeCluster cluster, double power) {
        int width = Math.max(1, cluster.maxMemberWidth);
        double base = PlumeMath.engineBaseMax(width, SyncedServerValues.singleEngineMaxLength(),
                SyncedServerValues.multiblockMaxLength());
        double max = PlumeMath.clusterMax(base, SyncedServerValues.clusterMaxLength(), cluster.engineEquivalent,
                PlumeMath.engineEquivalent(width), PlumeMath.N_FULL, cluster.maxMemberWidth <= 1 ? 3.0 : 1.0);
        return PlumeMath.plumeLength(power, SyncedServerValues.minPlumeLength(), max,
                StyleTable.of(cluster.style).lengthMul());
    }

    /**
     * Eases the cluster's drawn cut toward its collision target over {@code dt} seconds (tau {@link #CUT_TAU}; RCS
     * snaps to it) and fills the shape's cut, hit, normal and splash. The first result is applied as is, whatever
     * {@code dt}. Without a collision result the plume runs its full length.
     */
    private static void applyCollision(PlumeCluster cluster, PlumeShape shape, double dt) {
        float length = shape.length;
        shape.cut = length;
        shape.hit = false;
        if (!cluster.hasResult) {
            return;
        }
        // Without a hit, follow the current length rather than the length at the last cast.
        float target = cluster.hit ? cluster.cutTarget : length;
        if (!cluster.cutInitialized || cluster.style == PlumeStyle.RCS) {
            // RCS snaps, as 0.6.6 did (its per-frame factor min(1, 0.35 * 3) was 1).
            cluster.cutRendered = target;
            cluster.cutInitialized = true;
        } else {
            cluster.cutRendered = (float) PlumeMath.ease(cluster.cutRendered, target, dt, CUT_TAU);
        }
        // The drawn length can be shorter than the collision target while the plume grows in or fades.
        float cut = Math.min(cluster.cutRendered, length);
        shape.cut = cut;
        shape.hit = cluster.hasResult && PlumeMath.isDrawnHit(cluster.hit, cut, length, HIT_MARGIN);
        if (!shape.hit) {
            return;
        }
        shape.nx = cluster.hnx;
        shape.ny = cluster.hny;
        shape.nz = cluster.hnz;
        StyleParams style = shape.style;
        double t = cut / length;
        double profile = style.profile() == ProfileKind.DIAMOND_WAIST
                ? PlumeMath.diamondProfile(t)
                : PlumeMath.wideningProfile(t, style.endScale());
        double expTan = PlumeMath.expansionTan(shape.expansionFactor, style.baseExpansionDeg());
        double radiusAtCut = shape.baseRadius * profile
                + (expTan > 0 ? length * expTan * PlumeMath.expansionBell(t) : 0);
        shape.splashRadius = (float) PlumeMath.splashRadius(radiusAtCut, length - cut,
                ClientConfig.SPLASH_SPREAD.get(), ClientConfig.SPLASH_MAX_RADIUS.get());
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
