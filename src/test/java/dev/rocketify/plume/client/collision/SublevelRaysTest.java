package dev.rocketify.plume.client.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ryanhcode.sable.companion.math.Pose3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class SublevelRaysTest {
    private static final double EPS = 1e-9;

    private static Pose3d pose(double x, double y, double z, Quaterniond orientation) {
        return new Pose3d(new Vector3d(x, y, z), orientation, new Vector3d(0.5, 0.5, 0.5), new Vector3d(1, 1, 1));
    }

    @Test
    void roundTrip() {
        Pose3d pose = pose(10, 5, -3, new Quaterniond().rotateY(Math.toRadians(30)));
        double len = Math.sqrt(0.2 * 0.2 + 0.6 * 0.6 + 0.3 * 0.3);
        double[] world = {4.25, -7.5, 12.0, 0.2 / len, -0.6 / len, 0.3 / len};
        double[] local = new double[6];
        double[] back = new double[6];

        SublevelRays.toLocal(pose, world[0], world[1], world[2], world[3], world[4], world[5], local);
        // The local frame really differs from world space, so the round trip is not trivially the identity.
        assertTrue(Math.abs(local[0] - world[0]) > 1);
        SublevelRays.toWorld(pose, local[0], local[1], local[2], local[3], local[4], local[5], back);

        for (int i = 0; i < 6; i++) {
            assertEquals(world[i], back[i], EPS, "component " + i);
        }
    }

    @Test
    void localRayEndMatchesTransformedEndPoint() {
        // A scaled pose: origin + direction * length in plot space must land on the plot-space image of the
        // world end point, so a clip in plot space covers the same segment.
        Pose3d pose = new Pose3d(new Vector3d(10, 5, -3), new Quaterniond().rotateY(Math.toRadians(30)),
                new Vector3d(0.5, 0.5, 0.5), new Vector3d(2, 2, 2));
        double ox = 1;
        double oy = 2;
        double oz = 3;
        double length = 7.5;
        double[] local = new double[6];
        SublevelRays.toLocal(pose, ox, oy, oz, 0, 0, 1, local);

        Vector3d end = pose.transformPositionInverse(new Vector3d(ox, oy, oz + length));
        assertEquals(end.x, local[0] + local[3] * length, EPS);
        assertEquals(end.y, local[1] + local[4] * length, EPS);
        assertEquals(end.z, local[2] + local[5] * length, EPS);
    }

    @Test
    void normalRotates() {
        Pose3d pose = pose(3, -2, 8, new Quaterniond().rotateZ(Math.toRadians(90)));
        double[] out = new double[6];
        SublevelRays.toWorld(pose, 0, 0, 0, 0, 1, 0, out);
        assertEquals(-1, out[3], EPS);
        assertEquals(0, out[4], EPS);
        assertEquals(0, out[5], EPS);
    }

    @Test
    void worldNormalIsUnitUnderScale() {
        Pose3d pose = new Pose3d(new Vector3d(), new Quaterniond(), new Vector3d(), new Vector3d(3, 3, 3));
        double[] out = new double[6];
        SublevelRays.toWorld(pose, 0, 0, 0, 0, 0, 1, out);
        assertEquals(0, out[3], EPS);
        assertEquals(0, out[4], EPS);
        assertEquals(1, out[5], EPS);
    }

    @Test
    void rayBoxContainsSegment() {
        double len = Math.sqrt(1 + 4 + 0.25);
        double dx = 1 / len;
        double dy = -2 / len;
        double dz = 0.5 / len;
        double ox = 4;
        double oy = 70;
        double oz = -12;
        double length = 30;
        double radius = 2.5;
        double[] box = new double[6];
        SublevelRays.rayBox(ox, oy, oz, dx, dy, dz, length, radius, box);

        double[][] ends = {{ox, oy, oz}, {ox + dx * length, oy + dy * length, oz + dz * length}};
        for (double[] e : ends) {
            for (int a = 0; a < 3; a++) {
                assertTrue(box[a] <= e[a] - radius + EPS, "min " + a);
                assertTrue(box[a + 3] >= e[a] + radius - EPS, "max " + a);
            }
        }
        // Tight: no larger than the endpoints inflated by the radius.
        for (int a = 0; a < 3; a++) {
            assertEquals(Math.min(ends[0][a], ends[1][a]) - radius, box[a], EPS);
            assertEquals(Math.max(ends[0][a], ends[1][a]) + radius, box[a + 3], EPS);
        }
    }

    @Test
    void removedTargetIgnored() {
        assertFalse(SublevelRays.accept(true, false));
        assertFalse(SublevelRays.accept(false, true));
        assertFalse(SublevelRays.accept(true, true));
        assertTrue(SublevelRays.accept(false, false));
    }

    @Test
    void candidateCapFitsOneTickBudget() {
        // Each candidate adds a full set of rays on top of the world rays; the total must fit in one tick's
        // budget, or the cast could never be granted.
        assertEquals(50, SublevelRays.maxCandidates(256, 5));
        assertEquals(0, SublevelRays.maxCandidates(5, 5));
        assertEquals(0, SublevelRays.maxCandidates(9, 5));
        assertEquals(1, SublevelRays.maxCandidates(10, 5));
        assertEquals(0, SublevelRays.maxCandidates(3, 5));
    }

    @Test
    void affordableCandidatesTakeHalfTheRemainder() {
        assertEquals(25, SublevelRays.affordableCandidates(251, 5, 60));
        assertEquals(3, SublevelRays.affordableCandidates(30, 5, 10));
        assertEquals(0, SublevelRays.affordableCandidates(4, 5, 3));
        assertEquals(0, SublevelRays.affordableCandidates(0, 5, 0));
        // Never more than were found.
        assertEquals(2, SublevelRays.affordableCandidates(251, 5, 2));
    }

    @Test
    void keepPreviousTruthTable() {
        // castHit, hit nearer than the previous cut (4 vs 6) or farther (9 vs 6), partial, skipped.
        for (int bits = 0; bits < 16; bits++) {
            boolean castHit = (bits & 1) != 0;
            boolean farther = (bits & 2) != 0;
            boolean partial = (bits & 4) != 0;
            boolean skipped = (bits & 8) != 0;
            double distance = castHit ? (farther ? 9 : 4) : Double.POSITIVE_INFINITY;
            boolean expected = partial && skipped && (!castHit || farther);
            assertEquals(expected, SublevelRays.keepPrevious(castHit, distance, 6, partial, skipped),
                    "castHit=" + castHit + " farther=" + farther + " partial=" + partial + " skipped=" + skipped);
        }
    }

    @Test
    void keepPreviousWhenStarvedCastMissesOrOnlyHitsFartherTerrain() {
        // Miss after skipping the ship: keep.
        assertTrue(SublevelRays.keepPrevious(false, Double.POSITIVE_INFINITY, 6, true, true));
        // World hit behind the skipped ship (the ground it is parked on): keep.
        assertTrue(SublevelRays.keepPrevious(true, 8.5, 6, true, true));
        // World hit nearer than the ship's cut: something came between, apply.
        assertFalse(SublevelRays.keepPrevious(true, 3, 6, true, true));
        // Equal distance is not farther: apply.
        assertFalse(SublevelRays.keepPrevious(true, 6, 6, true, true));
        // Ship not skipped: always apply, even a farther hit or a miss.
        assertFalse(SublevelRays.keepPrevious(true, 8.5, 6, true, false));
        assertFalse(SublevelRays.keepPrevious(false, Double.POSITIVE_INFINITY, 6, false, false));
    }

    @Test
    void sortByKeyOrdersInPlaceAndIsStable() {
        java.util.ArrayList<String> items = new java.util.ArrayList<>(java.util.List.of("a", "b", "c", "d", "e"));
        double[] keys = {3, Double.NEGATIVE_INFINITY, 1, -2, 1};
        SublevelRays.sortByKey(items, keys, 5);
        assertEquals(java.util.List.of("b", "d", "c", "e", "a"), items);
        assertEquals(Double.NEGATIVE_INFINITY, keys[0]);
        assertEquals(-2, keys[1]);
        assertEquals(3, keys[4]);
    }

    @Test
    void sortByKeyLeavesTailAlone() {
        java.util.ArrayList<String> items = new java.util.ArrayList<>(java.util.List.of("a", "b", "z"));
        double[] keys = {2, 1, 0};
        SublevelRays.sortByKey(items, keys, 2);
        assertEquals(java.util.List.of("b", "a", "z"), items);
    }
}
