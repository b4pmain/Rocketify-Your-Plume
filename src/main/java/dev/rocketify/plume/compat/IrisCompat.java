package dev.rocketify.plume.compat;

import net.neoforged.fml.ModList;

/** Optional Iris integration. Safe to call when Iris is absent. */
public final class IrisCompat {
    private static final boolean LOADED = ModList.get().isLoaded("iris");

    private IrisCompat() {
    }

    /** True while Iris renders its shadow pass; false when Iris is not installed. */
    public static boolean isShadowPass() {
        return LOADED && Inner.shadow();
    }

    /** True while an Iris shaderpack is active; false when Iris is not installed or shaders are off. */
    public static boolean shaderPackInUse() {
        return LOADED && Inner.shaderPackInUse();
    }

    /** The only class that references Iris; loaded only after the {@link #LOADED} check passes. */
    private static final class Inner {
        private Inner() {
        }

        static boolean shadow() {
            return net.irisshaders.iris.api.v0.IrisApi.getInstance().isRenderingShadowPass();
        }

        static boolean shaderPackInUse() {
            return net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse();
        }
    }
}
