package local.rpgpatrol;

public final class RouteProgress {
    private int index;
    private int direction = 1;

    public int index() { return index; }

    public void reset() {
        index = 0;
        direction = 1;
    }

    public int advance(int size, PatrolMode mode) {
        if (size <= 0) throw new IllegalArgumentException("路线必须至少有一个点位");
        if (mode == PatrolMode.PING_PONG && size > 1) {
            if (direction > 0 && index == size - 1) direction = -1;
            else if (direction < 0 && index == 0) direction = 1;
            index += direction;
        } else {
            index = (index + 1) % size;
        }
        return index;
    }
}
