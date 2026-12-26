package local.rpgpatrol;

public enum DetectionMode {
    NONE("不检测"),
    MONSTERS("仅怪物"),
    PLAYERS("仅玩家"),
    PLAYERS_OR_MONSTERS("玩家或怪物"),
    PLAYERS_AND_MONSTERS("玩家和怪物");

    public final String label;

    DetectionMode(String label) { this.label = label; }

    public boolean includes(boolean player) {
        return this != NONE && (player ? this != MONSTERS : this != PLAYERS);
    }

    public boolean matches(boolean playersPresent, boolean monstersPresent) {
        switch (this) {
            case MONSTERS: return monstersPresent;
            case PLAYERS: return playersPresent;
            case PLAYERS_OR_MONSTERS: return playersPresent || monstersPresent;
            case PLAYERS_AND_MONSTERS: return playersPresent && monstersPresent;
            default: return false;
        }
    }

    static DetectionMode fromLegacy(String value) {
        return "ALL".equals(value) ? PLAYERS_OR_MONSTERS : MONSTERS;
    }

    public DetectionMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
