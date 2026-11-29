package dev.rocketify.plume.api;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.ThrusterPower;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import dev.rocketify.plume.style.ThrusterStyles;

/**
 * Small server-safe API for other mods (reached via MethodHandles, never at compile time).
 * Must not reference any client class or ClientConfig.
 */
public final class RocketifyPlumeApi {
    private RocketifyPlumeApi() {
    }

    /** True when Rocketify's plumes replace the stock ones (the master config switch). */
    public static boolean isOverrideActive() {
        return ServerConfig.OVERRIDE_CPS_PLUMES.get();
    }

    /** Current plume length in blocks for the thruster. */
    public static double plumeLength(AbstractThrusterBlockEntity be) {
        return length(ThrusterPower.visual(be), ThrusterStyles.effectiveStyle(be), be.width,
                ServerConfig.MIN_PLUME_LENGTH.get(), ServerConfig.MAX_PLUME_LENGTH.get(),
                ServerConfig.CLUSTER_LENGTH_GAIN.get());
    }

    /** Largest plume radius in blocks for the thruster. */
    public static double plumeMaxRadius(AbstractThrusterBlockEntity be) {
        return maxRadius(ThrusterStyles.effectiveStyle(be), be.width);
    }

    static double length(float power, PlumeStyle style, int width, double min, double max, double gain) {
        StyleParams p = StyleTable.of(style);
        return PlumeMath.lengthFor(power, min, max) * p.lengthMul()
                * PlumeMath.clusterLengthFactor(PlumeMath.engineEquivalent(width), gain);
    }

    static double maxRadius(PlumeStyle style, int width) {
        StyleParams p = StyleTable.of(style);
        return 0.4 * p.widthMul() * width * StyleTable.peakRadiusFactor(p);
    }
}
