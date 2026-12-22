package dev.customgamble.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** One item, highest bid wins. Each new bid has to beat the top bid by 5 percent. */
public final class Auction {
    public enum Phase { IDLE, RUNNING, ENDED }
    public record Bid(String name, long amount) {}
    public record BidResult(boolean accepted, boolean newLeader, String message) {}

    private final LongSupplier clock;
    private Phase phase = Phase.IDLE;
    private String item = "Gilded Blackstone";
    private long startBid = 250_000;
    private int durationSec = 60;
    private long endsAt;
    private final List<Bid> bids = new ArrayList<>();

    public Auction(LongSupplier clock) { this.clock = clock; }

    public static long nextMinimum(long high, long start) {
        return high > 0 ? high + Math.max(1, Math.round(high * 0.05)) : start;
    }

    public Phase phase() { return phase; }
    public String item() { return item; }
    public long startBid() { return startBid; }
    public int durationSec() { return durationSec; }
    public List<Bid> bids() { return List.copyOf(bids); }
    public Bid leader() { return bids.isEmpty() ? null : bids.get(bids.size() - 1); }
    public long minimumBid() { return nextMinimum(leader() == null ? 0 : leader().amount(), startBid); }

    public int remaining() {
        return phase == Phase.RUNNING ? Math.max(0, (int) Math.ceil((endsAt - clock.getAsLong()) / 1000.0)) : (phase == Phase.IDLE ? durationSec : 0);
    }

    public void configure(String item, long startBid, int durationSec) {
        if (phase != Phase.IDLE) return;
        this.item = (item == null || item.isBlank()) ? "Mystery item" : item.trim();
        this.startBid = Math.max(1, startBid);
        this.durationSec = Math.max(5, Math.min(3600, durationSec));
    }

    public void start() {
        if (phase == Phase.ENDED) { phase = Phase.IDLE; bids.clear(); return; }
        if (phase != Phase.IDLE) return;
        bids.clear();
        phase = Phase.RUNNING;
        endsAt = clock.getAsLong() + durationSec * 1000L;
    }

    public void endNow() { if (phase == Phase.RUNNING) phase = Phase.ENDED; }

    public void reset() { phase = Phase.IDLE; bids.clear(); }

    /** Returns true once when the clock runs out. */
    public boolean tick() {
        if (phase == Phase.RUNNING && remaining() <= 0) { phase = Phase.ENDED; return true; }
        return false;
    }

    public BidResult bid(String name, long amount) {
        if (phase != Phase.RUNNING) return new BidResult(false, false, "No auction is running.");
        long min = minimumBid();
        if (amount < min) return new BidResult(false, false, "Bid at least " + Money.format(min) + ".");
        Bid top = leader();
        boolean changed = top == null || !top.name().equalsIgnoreCase(name);
        bids.add(new Bid(name, amount));
        return new BidResult(true, changed, name + " leads with " + Money.format(amount) + ".");
    }
}
