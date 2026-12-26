package local.rpgpatrol;

public enum PatrolMode {
    LOOP("路线：循环"),
    PING_PONG("路线：往返");

    public final String label;

    PatrolMode(String label) { this.label = label; }

    public PatrolMode next() { return this == LOOP ? PING_PONG : LOOP; }
}
