package local.rpgpatrol;

public final class PatrolClock {
    private long emptySince = -1;
    private long travelSince;
    public void beginTravel(long now) { travelSince = now; emptySince = -1; }
    public boolean travelExpired(long now) { return now - travelSince >= 30000; }
    public boolean clearForDuration(long now, boolean occupied, int seconds) {
        if (occupied) { emptySince = -1; return false; }
        if (emptySince < 0) emptySince = now;
        return now - emptySince >= seconds * 1000L;
    }
    public long remainingSeconds(long now, int seconds) {
        return emptySince < 0 ? seconds : Math.max(0, (seconds * 1000L - (now-emptySince) + 999)/1000);
    }
}
