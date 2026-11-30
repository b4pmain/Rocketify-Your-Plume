package dev.rocketify.plume.api;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.ThrusterPower;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.config.SyncedServerValues;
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

    /**
     * Current plume length in blocks for the thruster, as a lone engine (no clustering). Client-side levels read
     * the mirrored server values, everything else the server config.
     */
    public static double plumeLength(AbstractThrusterBlockEntity be) {
        float power = ThrusterPower.visual(be);
        PlumeStyle style = ThrusterStyles.effectiveStyle(be);
        if (be.getLevel() != null && be.getLevel().isClientSide()) {
            return length(power, style, be.width, SyncedServerValues.minPlumeLength(),
                    SyncedServerValues.singleEngineMaxLength(), SyncedServerValues.multiblockMaxLength());
        }
        return length(power, style, be.width, ServerConfig.MIN_PLUME_LENGTH.get(),
                ServerConfig.SINGLE_ENGINE_MAX_LENGTH.get(), ServerConfig.MULTIBLOCK_MAX_LENGTH.get());
    }

    /** Largest plume radius in blocks for the thruster. */
    public static double plumeMaxRadius(AbstractThrusterBlockEntity be) {
        return maxRadius(ThrusterStyles.effectiveStyle(be), be.width);
    }

    static double length(float power, PlumeStyle style, int width, double min, double singleMax, double multiMax) {
        return PlumeMath.plumeLength(power, min, PlumeMath.engineBaseMax(width, singleMax, multiMax),
                StyleTable.of(style).lengthMul());
    }

    static double maxRadius(PlumeStyle style, int width) {
        StyleParams p = StyleTable.of(style);
        return 0.4 * p.widthMul() * width * StyleTable.peakRadiusFactor(p);
    }
}
