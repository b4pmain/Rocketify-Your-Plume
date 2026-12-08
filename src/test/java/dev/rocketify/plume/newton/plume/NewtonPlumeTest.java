package dev.rocketify.plume.newton.plume;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NewtonPlumeTest {
    @Test
    void coneParamsResolvesConfigOrPlumeScale() {
        double[] cfg = ConeParams.resolve(16.0, 10.0, false, true, 30.0, 4.0);
        assertEquals(16.0, cfg[0], 1e-9);
        assertEquals(10.0, cfg[1], 1e-9);

        double[] scaled = ConeParams.resolve(16.0, 10.0, true, true, 20.0, 20.0);
        assertEquals(20.0, scaled[0], 1e-9);
        assertEquals(45.0, scaled[1], 1e-9);
    }

    @Test
    void conePatternHasCenterRayAndWithinHalfAngle() {
        ConePattern p = ConePattern.get(9, 10.0);
        assertEquals(9, p.size());
        assertEquals(0.0, p.offX(0), 1e-9);
        assertEquals(0.0, p.offY(0), 1e-9);
        double maxTan = Math.tan(Math.toRadians(10.0)) + 1e-9;
        for (int i = 0; i < p.size(); i++) {
            assertTrue(Math.hypot(p.offX(i), p.offY(i)) <= maxTan);
        }
    }

    @Test
    void plumeMathFalloffAndRaySlab() {
        assertEquals(1.0, NewtonPlumeMath.falloff(0.0, 16.0, 2.0), 1e-9);
        assertEquals(0.25, NewtonPlumeMath.falloff(8.0, 16.0, 2.0), 1e-9);
        assertEquals(0.0, NewtonPlumeMath.falloff(20.0, 16.0, 2.0), 1e-9);

        double hit = NewtonPlumeMath.raySlab(0, 0, 0, 1, 0, 0, 2, -1, -1, 4, 1, 1, 10);
        assertEquals(2.0, hit, 1e-9);
        assertEquals(4.0, NewtonPlumeMath.lastExit, 1e-9);
        assertEquals(-1.0, NewtonPlumeMath.raySlab(0, 0, 0, 0, 1, 0, 2, -1, -1, 4, 1, 1, 10), 1e-9);
    }

    @Test
    void cacheAndSchedulerBudget() {
        PlumeCache<String> cache = new PlumeCache<>();
        cache.add("a", 1, 2, 3, 0.5);
        cache.add("b", 4, 5, 6, 0.25);
        assertEquals(2, cache.count());
        int[] visited = {0};
        cache.forEachLive("a"::equals, (t, x, y, z, w) -> visited[0]++);
        assertEquals(1, visited[0]);
        cache.clear();
        assertEquals(0, cache.count());

        SampleScheduler.resetTickBudget(10);
        assertTrue(SampleScheduler.tryConsume(6));
        assertFalse(SampleScheduler.tryConsume(6));
        assertEquals(4, SampleScheduler.remaining());
    }
}
