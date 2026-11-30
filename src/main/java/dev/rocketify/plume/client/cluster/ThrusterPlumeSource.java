package dev.rocketify.plume.client.cluster;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.ThrusterPower;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ThrusterStyles;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * A CPS thruster controller as a {@link PlumeSource}. Nozzle, direction, power, style, frame and the world-space
 * values are read once per tick in {@link #sample()}, because the CPS accessors allocate a vector per call. On a
 * Sable sublevel the world values come from one transform by the sublevel's {@code logicalPose()}; off a sublevel
 * they equal the local values. Client thread only (the transform scratch vector is shared).
 */
public final class ThrusterPlumeSource implements PlumeSource {
    private static final Vector3d SCRATCH = new Vector3d();

    private final AbstractThrusterBlockEntity be;
    private Object frame;
    private double nx;
    private double ny;
    private double nz;
    private double dx;
    private double dy = -1;
    private double dz;
    private double wx;
    private double wy;
    private double wz;
    private double wdx;
    private double wdy = -1;
    private double wdz;
    private float power;
    private PlumeStyle style = PlumeStyle.PLASMA;

    public ThrusterPlumeSource(AbstractThrusterBlockEntity be) {
        this.be = be;
        sample();
    }

    public AbstractThrusterBlockEntity blockEntity() {
        return be;
    }

    @Override
    public void sample() {
        Vec3 nozzle = be.getParticleDebugNozzlePositionLocal();
        nx = nozzle.x;
        ny = nozzle.y;
        nz = nozzle.z;
        Vec3 exhaust = be.getParticleDebugExhaustDirectionLocal();
        double length = exhaust.length();
        if (length > 1e-9) {
            dx = exhaust.x / length;
            dy = exhaust.y / length;
            dz = exhaust.z / length;
        }
        power = ThrusterPower.visual(be);
        style = ThrusterStyles.effectiveStyle(be);
        sampleWorld();
    }

    /** Fills the frame and the world-space values with one pose transform (none off a sublevel). */
    private void sampleWorld() {
        SubLevelAccess subLevel = Sable.HELPER.getContaining(be);
        if (subLevel == null) {
            frame = be.getLevel();
            wx = nx;
            wy = ny;
            wz = nz;
            wdx = dx;
            wdy = dy;
            wdz = dz;
            return;
        }
        frame = subLevel;
        Pose3dc pose = subLevel.logicalPose();
        pose.transformPosition(SCRATCH.set(nx, ny, nz));
        wx = SCRATCH.x;
        wy = SCRATCH.y;
        wz = SCRATCH.z;
        pose.transformNormal(SCRATCH.set(dx, dy, dz));
        // transformNormal applies the pose scale, so renormalize.
        double length = SCRATCH.length();
        if (length > 1e-9) {
            wdx = SCRATCH.x / length;
            wdy = SCRATCH.y / length;
            wdz = SCRATCH.z / length;
        }
    }

    @Override
    public boolean alive() {
        return !be.isRemoved() && be.getLevel() == Minecraft.getInstance().level;
    }

    @Override
    public boolean active() {
        return PlumeTracking.shouldTrack(SyncedServerValues.overrideActive(), PlumeActivity.isActive(be),
                ThrusterStyles.effectiveStyle(be));
    }

    @Override
    public Object frame() {
        return frame;
    }

    @Override
    public long sortKey() {
        return be.getBlockPos().asLong();
    }

    @Override
    public double nx() {
        return nx;
    }

    @Override
    public double ny() {
        return ny;
    }

    @Override
    public double nz() {
        return nz;
    }

    @Override
    public double dx() {
        return dx;
    }

    @Override
    public double dy() {
        return dy;
    }

    @Override
    public double dz() {
        return dz;
    }

    @Override
    public double wx() {
        return wx;
    }

    @Override
    public double wy() {
        return wy;
    }

    @Override
    public double wz() {
        return wz;
    }

    @Override
    public double wdx() {
        return wdx;
    }

    @Override
    public double wdy() {
        return wdy;
    }

    @Override
    public double wdz() {
        return wdz;
    }

    @Override
    public int width() {
        return be.width;
    }

    @Override
    public float power() {
        return power;
    }

    @Override
    public PlumeStyle style() {
        return style;
    }
}
