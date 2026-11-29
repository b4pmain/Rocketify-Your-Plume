package dev.rocketify.plume.config;

import org.jetbrains.annotations.Nullable;

/**
 * Client-side view of the four server values the client needs (override switch, plume length range, cluster
 * length gain). NeoForge syncs SERVER configs only at login, so the server also pushes these values in a payload
 * whenever its config reloads; the latest payload is mirrored here for the rest of the session.
 *
 * <p>Every client-side read of these values goes through this class: it returns the mirrored value when one has
 * been received this session, otherwise the loaded {@link ServerConfig} value, otherwise the config default (and
 * "override off") when the server config is not loaded, e.g. on the title screen. Server-side code keeps reading
 * {@link ServerConfig} directly.
 *
 * <p>Common code: no client imports, so the payload handler may call it on either side.
 */
public final class SyncedServerValues {
    private record Snapshot(boolean override, double minLength, double maxLength, double clusterLengthGain) {
    }

    @Nullable
    private static volatile Snapshot mirror;
    @Nullable
    private static volatile Runnable changeListener;

    private SyncedServerValues() {
    }

    /** Stores values received from the server; notifies the change listener when they differ from the last. */
    public static void set(boolean override, double minLength, double maxLength, double clusterLengthGain) {
        Snapshot next = new Snapshot(override, minLength, maxLength, clusterLengthGain);
        Snapshot previous = mirror;
        mirror = next;
        Runnable listener = changeListener;
        if (listener != null && !next.equals(previous)) {
            listener.run();
        }
    }

    /** Drops the mirror (client logout). */
    public static void clear() {
        mirror = null;
    }

    public static boolean hasMirror() {
        return mirror != null;
    }

    /** Called (on the receiving thread) after a received payload changed the mirrored values. */
    public static void setChangeListener(@Nullable Runnable listener) {
        changeListener = listener;
    }

    /** True when Rocketify plumes replace CPS visuals. False while no value is available. */
    public static boolean overrideActive() {
        Snapshot m = mirror;
        if (m != null) {
            return m.override();
        }
        return ServerConfig.SPEC.isLoaded() && ServerConfig.OVERRIDE_CPS_PLUMES.get();
    }

    public static double minPlumeLength() {
        Snapshot m = mirror;
        if (m != null) {
            return m.minLength();
        }
        return ServerConfig.SPEC.isLoaded() ? ServerConfig.MIN_PLUME_LENGTH.get() : ServerConfig.MIN_PLUME_LENGTH.getDefault();
    }

    public static double maxPlumeLength() {
        Snapshot m = mirror;
        if (m != null) {
            return m.maxLength();
        }
        return ServerConfig.SPEC.isLoaded() ? ServerConfig.MAX_PLUME_LENGTH.get() : ServerConfig.MAX_PLUME_LENGTH.getDefault();
    }

    public static double clusterLengthGain() {
        Snapshot m = mirror;
        if (m != null) {
            return m.clusterLengthGain();
        }
        return ServerConfig.SPEC.isLoaded() ? ServerConfig.CLUSTER_LENGTH_GAIN.get() : ServerConfig.CLUSTER_LENGTH_GAIN.getDefault();
    }
}
