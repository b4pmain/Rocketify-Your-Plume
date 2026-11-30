package dev.rocketify.plume.client.cluster;

/**
 * Groups plume sources into clusters by nozzle distance and exhaust direction, in whatever space the caller gives
 * (the registry passes world space). Pure maths, no Minecraft imports, no allocation.
 */
public final class ClusterBuilder {
    /** Slack added to the merge radius so exactly adjacent nozzles join despite rounding. */
    private static final double EPSILON = 0.05;

    private ClusterBuilder() {
    }

    /**
     * Joins sources {@code i} and {@code j} when their nozzles are within the larger of the two merge radii
     * (plus {@value #EPSILON}) and their directions are within {@code maxAngleDeg}; joins are transitive.
     *
     * @param n            number of sources
     * @param pos          nozzle positions, {@code 3n} values
     * @param dir          unit exhaust directions, {@code 3n} values
     * @param mergeRadius  per-source merge radius, {@code n} values
     * @param maxAngleDeg  maximum angle between directions
     * @param outClusterId receives each source's cluster id in {@code [0, count)}; ids are numbered in order of
     *                     each cluster's lowest source index
     * @return the number of clusters
     */
    public static int build(int n, double[] pos, double[] dir, double[] mergeRadius, double maxAngleDeg,
                            int[] outClusterId) {
        int[] parent = outClusterId;
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }

        double minDot = Math.cos(Math.toRadians(maxAngleDeg));
        for (int i = 0; i < n; i++) {
            int i3 = 3 * i;
            for (int j = i + 1; j < n; j++) {
                int j3 = 3 * j;
                double dot = dir[i3] * dir[j3] + dir[i3 + 1] * dir[j3 + 1] + dir[i3 + 2] * dir[j3 + 2];
                if (dot < minDot) {
                    continue;
                }
                double ex = pos[i3] - pos[j3];
                double ey = pos[i3 + 1] - pos[j3 + 1];
                double ez = pos[i3 + 2] - pos[j3 + 2];
                double reach = Math.max(mergeRadius[i], mergeRadius[j]) + EPSILON;
                if (ex * ex + ey * ey + ez * ez <= reach * reach) {
                    union(parent, i, j);
                }
            }
        }

        // Every root is the smallest index of its set, so after full compression each member points at a
        // root with a lower or equal index. Roots are numbered on the way up; ids are stored bitwise-negated
        // so they cannot be mistaken for root indices, then decoded.
        for (int i = 0; i < n; i++) {
            parent[i] = find(parent, i);
        }
        int count = 0;
        for (int i = 0; i < n; i++) {
            int root = parent[i];
            parent[i] = root == i ? ~count++ : parent[root];
        }
        for (int i = 0; i < n; i++) {
            parent[i] = ~parent[i];
        }
        return count;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    /** Links the higher root under the lower one, keeping each root the smallest index of its set. */
    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a);
        int rb = find(parent, b);
        if (ra < rb) {
            parent[rb] = ra;
        } else if (rb < ra) {
            parent[ra] = rb;
        }
    }
}
