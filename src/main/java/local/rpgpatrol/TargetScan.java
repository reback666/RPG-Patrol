package local.rpgpatrol;

import java.util.ArrayList;
import java.util.List;

final class TargetScan {
    private final DetectionMode mode;
    private final double radiusSq;
    private boolean playersPresent;
    private boolean monstersPresent;
    private double nearestDistanceSq = Double.POSITIVE_INFINITY;
    private double[] nearestOffset;
    private final List<double[]> offsets = new ArrayList<>();

    TargetScan(DetectionMode mode, double radius) {
        this.mode = mode;
        radiusSq = radius * radius;
    }

    void add(boolean player, double dx, double dy, double dz) {
        double distanceSq = dx * dx + dy * dy + dz * dz;
        if (!mode.includes(player) || distanceSq > radiusSq) return;
        if (player) playersPresent = true;
        else monstersPresent = true;
        double[] offset = {dx, dz};
        offsets.add(offset);
        if (distanceSq < nearestDistanceSq) {
            nearestDistanceSq = distanceSq;
            nearestOffset = offset;
        }
    }

    boolean matches() { return mode.matches(playersPresent, monstersPresent); }

    double[] escapeDirection(double yawDegrees) {
        return matches() ? EscapeDirection.awayFrom(offsets, nearestOffset, yawDegrees) : null;
    }
}
