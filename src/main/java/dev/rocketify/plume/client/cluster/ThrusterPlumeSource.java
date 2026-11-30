package dev.rocketify.plume.client.cluster;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.ThrusterPower;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ThrusterStyles;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * A CPS thruster controller as a {@link PlumeSource}. Nozzle, direction, power and style are read once per tick
 * in {@link #sample()}, because the CPS accessors allocate a vector per call.
 */
public final class ThrusterPlumeSource implements PlumeSource {
    private final AbstractThrusterBlockEntity be;
    private double nx;
    private double ny;
    private double nz;
    private double dx;
    private double dy = -1;
    private double dz;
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
        SubLevelAccess subLevel = Sable.HELPER.getContaining(be);
        return subLevel != null ? subLevel : be.getLevel();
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
