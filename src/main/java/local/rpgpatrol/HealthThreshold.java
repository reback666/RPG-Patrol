package local.rpgpatrol;

final class HealthThreshold {
    private HealthThreshold() {}

    static double parsePercent(String text) {
        try {
            return validatePercent(Double.parseDouble(text.trim()));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("脱战血量请输入 0 到 100 的百分比");
        }
    }

    static double validatePercent(double percent) {
        if (!Double.isFinite(percent) || percent < 0 || percent > 100) {
            throw new IllegalArgumentException("脱战血量百分比必须在 0 到 100 之间");
        }
        return percent;
    }

    static double fromHearts(double hearts, double maxHealth) {
        if (!Double.isFinite(hearts)) return 50;
        return Math.max(0, Math.min(100, hearts * 2 / maxHealth * 100));
    }

    static boolean isBelow(double health, double maxHealth, double percent) {
        return Double.isFinite(health) && Double.isFinite(maxHealth) && maxHealth > 0
                && health < maxHealth * (percent / 100);
    }
}
