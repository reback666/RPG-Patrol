package local.rpgpatrol;

import java.util.List;

final class EscapeDirection {
    private EscapeDirection() {}

    static double[] awayFrom(List<double[]> targetOffsets, double[] nearestOffset, double yawDegrees) {
        if (targetOffsets.isEmpty()) return null;
        double x = 0;
        double z = 0;
        for (double[] offset : targetOffsets) {
            double dx = offset[0];
            double dz = offset[1];
            double distance = dx * dx + dz * dz;
            if (distance > 1.0E-8) {
                double length = Math.sqrt(distance);
                x -= dx / length;
                z -= dz / length;
            }
        }
        if (x * x + z * z < 1.0E-8) {
            double nearestLength = Math.sqrt(nearestOffset[0] * nearestOffset[0]
                    + nearestOffset[1] * nearestOffset[1]);
            if (nearestLength > 1.0E-8) {
                x = -nearestOffset[0] / nearestLength;
                z = -nearestOffset[1] / nearestLength;
            } else {
                double yaw = Math.toRadians(yawDegrees);
                x = Math.sin(yaw);
                z = -Math.cos(yaw);
            }
        }
        double length = Math.sqrt(x * x + z * z);
        return new double[] {x / length, z / length};
    }
}
