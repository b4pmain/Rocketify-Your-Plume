package dev.rocketify.plume.client.collision;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.ClipContext;
import org.jetbrains.annotations.Nullable;

/**
 * Reaches Sable's per-clip "do not project" flag, which makes {@code level.clip} the plain vanilla clip instead of
 * Sable's override (that one also casts every sublevel and returns their hits in plot coordinates). The flag lives
 * on {@code ClipContextExtension}, Sable's private mixin interface, so it is looked up reflectively once: if a
 * Sable update renames or removes it, or its mixin did not apply to {@link ClipContext}, collision loses
 * sublevel targets instead of crashing the client.
 */
final class SableClipFlags {
    static final String INTERFACE = "dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension";
    static final String METHOD = "sable$setDoNotProject";

    private SableClipFlags() {
    }

    /** Whether the flag can be set; when false, sublevels cannot be cast against. */
    static boolean available() {
        return Holder.SETTER != null;
    }

    /**
     * Asks for the plain clip; returns false (and turns the flag off for the session) if the call fails.
     * Call only when {@link #available()}.
     */
    static boolean setDoNotProject(ClipContext context) {
        MethodHandle setter = Holder.SETTER;
        if (setter == null) {
            return false;
        }
        try {
            setter.invokeExact(context, true);
            return true;
        } catch (Throwable t) {
            Holder.disable("calling " + METHOD + " failed: " + t);
            return false;
        }
    }

    /**
     * A {@code (target, boolean) -> void} handle for {@code methodName} on the interface named
     * {@code interfaceName}, or null when the interface is missing, lacks that method, or {@code target} does not
     * implement it (the mixin did not apply).
     */
    @Nullable
    static MethodHandle probe(String interfaceName, String methodName, Class<?> target) {
        try {
            Class<?> extension = Class.forName(interfaceName, false, target.getClassLoader());
            if (!extension.isInterface() || !extension.isAssignableFrom(target)) {
                return null;
            }
            MethodHandle handle = MethodHandles.publicLookup().findVirtual(extension, methodName,
                    MethodType.methodType(void.class, boolean.class));
            return handle.asType(MethodType.methodType(void.class, target, boolean.class));
        } catch (ReflectiveOperationException | LinkageError | SecurityException e) {
            return null;
        }
    }

    /** Probes on first use, so tests of {@link #probe} never touch Sable or logging. */
    private static final class Holder {
        static volatile MethodHandle SETTER = probe(INTERFACE, METHOD, ClipContext.class);

        static {
            if (SETTER == null) {
                log("Sable's clip flag " + INTERFACE + "#" + METHOD + " is unavailable");
            }
        }

        static void disable(String reason) {
            if (SETTER != null) {
                SETTER = null;
                log(reason);
            }
        }

        private static void log(String reason) {
            LogUtils.getLogger().warn("Rocketify Plume: {}; plume collision ignores other sublevels.", reason);
        }
    }
}
