package dev.rocketify.plume.newton.plume;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;

/** Implemented by a mixin on the thruster block entity for integrated NewtonThree plume impingement. */
public interface PlumeCacheHolder {
    PlumeCache<ServerSubLevel> rocketify$newtonCache();
}
