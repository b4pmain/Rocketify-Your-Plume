package dev.rocketify.plume.client.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class ClusterBuilderTest {
    private static final double MAX_ANGLE = 10;

    /** Builds with every direction (0,-1,0); {@code xz} holds x/z pairs, y is 0 for all. */
    private static int build(double[] xz, double[] radius, int[] out) {
        int n = radius.length;
        double[] pos = new double[3 * n];
        double[] dir = new double[3 * n];
        for (int i = 0; i < n; i++) {
            pos[3 * i] = xz[2 * i];
            pos[3 * i + 2] = xz[2 * i + 1];
            dir[3 * i + 1] = -1;
        }
        return ClusterBuilder.build(n, pos, dir, radius, MAX_ANGLE, out);
    }

    private static int build(double[] xz, double[] radius) {
        return build(xz, radius, new int[radius.length]);
    }

    @Test
    void twoByTwoIsOneCluster() {
        int[] out = new int[4];
        assertEquals(1, build(new double[] {0, 0, 1, 0, 0, 1, 1, 1}, new double[] {1, 1, 1, 1}, out));
        for (int id : out) {
            assertEquals(0, id);
        }
    }

    @Test
    void gapSplits() {
        int[] out = new int[2];
        assertEquals(2, build(new double[] {0, 0, 2, 0}, new double[] {1, 1}, out));
        assertNotEquals(out[0], out[1]);
    }

    @Test
    void singleJoinsTwoByTwoByTwo() {
        assertEquals(1, build(new double[] {0, 0, 1.5, 0}, new double[] {1, 2}));
    }

    @Test
    void adjacentTwoByTwoByTwo() {
        assertEquals(1, build(new double[] {0, 0, 2.0, 0}, new double[] {2, 2}));
    }

    @Test
    void twoByTwoByTwoWithGap() {
        assertEquals(2, build(new double[] {0, 0, 3.0, 0}, new double[] {2, 2}));
    }

    @Test
    void adjacentThreeByThreeByThree() {
        assertEquals(1, build(new double[] {0, 0, 3.0, 0}, new double[] {3, 3}));
    }

    @Test
    void angleSplits() {
        double a = Math.toRadians(20);
        double[] pos = {0, 0, 0, 1, 0, 0};
        double[] dir = {0, -1, 0, Math.sin(a), -Math.cos(a), 0};
        int[] out = new int[2];
        assertEquals(2, ClusterBuilder.build(2, pos, dir, new double[] {1, 1}, MAX_ANGLE, out));
    }

    @Test
    void angleBoundaryAtTenDegrees() {
        // The user's example: exhausts at 90 and 81 degrees (9 apart) merge; 11 apart do not.
        assertEquals(1, buildTilted(9));
        assertEquals(2, buildTilted(11));
    }

    private static int buildTilted(double deg) {
        double a = Math.toRadians(deg);
        double[] pos = {0, 0, 0, 0.5, 0, 0};
        double[] dir = {0, -1, 0, Math.sin(a), -Math.cos(a), 0};
        return ClusterBuilder.build(2, pos, dir, new double[] {1, 1}, MAX_ANGLE, new int[2]);
    }

    @Test
    void chainMergesPad() {
        // A 6x6 grid with three corners removed: 33 engines, each with a neighbour 1 m away,
        // while opposite corners are about 7 m apart, so only chaining joins them.
        double[] xz = new double[66];
        int n = 0;
        for (int x = 0; x < 6; x++) {
            for (int z = 0; z < 6; z++) {
                boolean removedCorner = (x == 0 && z == 0) || (x == 5 && z == 0) || (x == 0 && z == 5);
                if (!removedCorner) {
                    xz[2 * n] = x;
                    xz[2 * n + 1] = z;
                    n++;
                }
            }
        }
        assertEquals(33, n);
        double[] radius = new double[n];
        java.util.Arrays.fill(radius, 1);
        int[] out = new int[n];
        assertEquals(1, build(xz, radius, out));
        for (int id : out) {
            assertEquals(0, id);
        }
    }

    @Test
    void idsAreCompactAndStable() {
        // Two separate pairs: ids are 0 and 1, in order of the lowest member index.
        int[] out = new int[4];
        assertEquals(2, build(new double[] {0, 0, 10, 0, 1, 0, 11, 0}, new double[] {1, 1, 1, 1}, out));
        assertEquals(0, out[0]);
        assertEquals(1, out[1]);
        assertEquals(0, out[2]);
        assertEquals(1, out[3]);
    }

    @Test
    void emptyInputHasNoClusters() {
        assertEquals(0, ClusterBuilder.build(0, new double[0], new double[0], new double[0], MAX_ANGLE, new int[0]));
    }
}
