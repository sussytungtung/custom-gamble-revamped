package dev.customgamble.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/** A chat raffle: viewers type the word while it is open, then a winner is drawn. */
public final class Raffle {
    public enum Phase { IDLE, RUNNING, PAUSED, SPINNING, DONE }
    public enum Tag { NONE, ENTERED, ALREADY_IN, CLOSED }

    private final LongSupplier clock;
    private String word = "!blur";
    private int durationSec = 600;
    private int remainingSec = 600;
    private long endsAt;
    private Phase phase = Phase.IDLE;
    private final Map<String, String> entries = new LinkedHashMap<>();
    private final List<String> winners = new ArrayList<>();
    private List<String> pool = List.of();
    private String winner;

    public Raffle(LongSupplier clock) { this.clock = clock; }

    public String word() { return word; }
    public void setWord(String w) { this.word = w == null ? "" : w.replaceAll("\\s+", ""); }
    public Phase phase() { return phase; }
    public int durationSec() { return durationSec; }
    public String winner() { return winner; }
    public List<String> winners() { return List.copyOf(winners); }
    public List<String> pool() { return pool; }
    public int entryCount() { return entries.size(); }
    public List<String> entryNames() { return List.copyOf(entries.values()); }

    public void setDuration(int sec) {
        if (phase != Phase.IDLE) return;
        durationSec = Math.max(10, Math.min(86400, sec));
        remainingSec = durationSec;
    }

    public int remaining() {
        if (phase == Phase.RUNNING) return Math.max(0, (int) Math.ceil((endsAt - clock.getAsLong()) / 1000.0));
        return remainingSec;
    }

    public boolean canStart() { return !word.isEmpty() && (phase == Phase.IDLE || phase == Phase.DONE); }

    public void start() {
        if (phase == Phase.DONE) reset();
        if (phase != Phase.IDLE || word.isEmpty()) return;
        phase = Phase.RUNNING;
        endsAt = clock.getAsLong() + remainingSec * 1000L;
    }

    public void pauseOrResume() {
        if (phase == Phase.RUNNING) { remainingSec = Math.max(1, remaining()); phase = Phase.PAUSED; }
        else if (phase == Phase.PAUSED) { endsAt = clock.getAsLong() + remainingSec * 1000L; phase = Phase.RUNNING; }
    }

    public void reset() {
        entries.clear();
        pool = List.of();
        winner = null;
        phase = Phase.IDLE;
        remainingSec = durationSec;
    }

    /** Add or remove whole minutes while idle, running or paused. */
    public void adjustMinutes(int delta) {
        if (phase == Phase.RUNNING) {
            int nr = Math.max(5, remaining() + delta * 60);
            endsAt = clock.getAsLong() + nr * 1000L;
            remainingSec = nr;
        } else if (phase == Phase.PAUSED || phase == Phase.IDLE) {
            remainingSec = Math.max(5, remainingSec + delta * 60);
            if (phase == Phase.IDLE) durationSec = remainingSec;
        }
    }

    public Tag onChat(String user, String message) {
        if (word.isEmpty() || message == null) return Tag.NONE;
        String first = message.trim().split("\\s+", 2)[0];
        if (!first.equalsIgnoreCase(word)) return Tag.NONE;
        if (phase != Phase.RUNNING) return Tag.CLOSED;
        String key = user.toLowerCase(Locale.ROOT);
        if (entries.containsKey(key)) return Tag.ALREADY_IN;
        entries.put(key, user);
        return Tag.ENTERED;
    }

    /** Returns true once, when the timer runs out and the wheel should start. */
    public boolean tick() {
        if (phase == Phase.RUNNING && remaining() <= 0) {
            phase = Phase.SPINNING;
            pool = List.copyOf(entries.values());
            winner = null;
            return true;
        }
        return false;
    }

    /** Picks the winner from the current pool. The pool is empty when nobody entered. */
    public String draw(RandomGenerator rng) {
        if (pool.isEmpty()) { phase = Phase.DONE; winner = null; return null; }
        winner = pool.get(rng.nextInt(pool.size()));
        winners.add(0, winner);
        phase = Phase.DONE;
        return winner;
    }

    /** Takes the last winner out and draws again from who is left. */
    public String drawAnother(RandomGenerator rng) {
        if (winner != null) entries.remove(winner.toLowerCase(Locale.ROOT));
        pool = List.copyOf(entries.values());
        phase = Phase.SPINNING;
        return draw(rng);
    }

    /** Skip ahead for testing. */
    public void skipToSeconds(int sec) {
        if (phase == Phase.RUNNING) { endsAt = clock.getAsLong() + sec * 1000L; remainingSec = sec; }
        else if (phase == Phase.PAUSED) remainingSec = sec;
    }
}
