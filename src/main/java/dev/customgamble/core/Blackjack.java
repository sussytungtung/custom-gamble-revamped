package dev.customgamble.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * The streamer deals. One player, identified by their Twitch name, plays by typing the hit or stand word in chat.
 * Not thread safe: call it from one thread (the client thread).
 */
public final class Blackjack {
    public enum Phase { IDLE, BET, PLAYER, DEALER, DONE }
    public enum Outcome { BLACKJACK, WIN, PUSH, LOSE, BUST }
    public enum ChatResult { IGNORED, HIT, STAND, NOT_THE_PLAYER }

    public record Config(String twitchName, String minecraftName, long bet, String hitWord, String standWord,
                         int turnSeconds, boolean waitForPay, boolean dealerHitsSoft17) {}

    public record Round(String twitchName, String minecraftName, Outcome outcome, long bet, long payout,
                        boolean paid, int playerTotal, int dealerTotal) {
        public long dealerNet() { return paid ? bet - payout : 0; }
    }

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{3,25}$");
    private static final Pattern IGN = Pattern.compile("^[A-Za-z0-9_]{3,16}$");

    private final LongSupplier clock;
    private final RandomGenerator rng;
    private Consumer<String> log = s -> {};
    private Consumer<Round> roundListener = r -> {};

    private Phase phase = Phase.IDLE;
    private Config cfg;
    private List<Card> deck = new ArrayList<>();
    private final List<Card> player = new ArrayList<>();
    private final List<Card> dealer = new ArrayList<>();
    private boolean holeHidden = true;
    private boolean paid;
    private long turnEndsAt;
    private long dealerNextAt;
    private Outcome outcome;
    private long payout;
    private long net;
    private final List<Round> history = new ArrayList<>();

    public Blackjack(LongSupplier clock, RandomGenerator rng) {
        this.clock = clock;
        this.rng = rng;
    }

    public void onLog(Consumer<String> l) { this.log = l; }
    public void onRoundEnd(Consumer<Round> l) { this.roundListener = l; }

    /** Returns an error message for the player to read, or null when the settings are fine. */
    public static String validate(String twitch, String ign, String betText, String hit, String stand) {
        String tw = twitch == null ? "" : twitch.trim().replaceFirst("^@", "");
        if (!NAME.matcher(tw).matches()) return "Type their Twitch name: 3 to 25 letters, numbers or _.";
        if (ign != null && !ign.isBlank() && !IGN.matcher(ign.trim()).matches())
            return "Minecraft names are 3 to 16 letters, numbers or _.";
        Long bet = Money.parse(betText);
        if (bet == null || bet <= 0) return "Enter a bet like 500K.";
        String h = hit == null ? "" : hit.trim(), s = stand == null ? "" : stand.trim();
        if (h.isEmpty() || s.isEmpty() || h.matches(".*\\s.*") || s.matches(".*\\s.*"))
            return "The hit and stand words are one word each, like !hit.";
        if (h.equalsIgnoreCase(s)) return "Hit and stand need different words.";
        return null;
    }

    public static Config buildConfig(String twitch, String ign, String betText, String hit, String stand,
                                     int turnSeconds, boolean waitForPay, boolean soft17) {
        String tw = twitch.trim().replaceFirst("^@", "");
        String mc = (ign == null || ign.isBlank()) ? tw : ign.trim();
        return new Config(tw, mc, Money.parse(betText), hit.trim(), stand.trim(),
                Math.max(5, Math.min(120, turnSeconds)), waitForPay, soft17);
    }

    /** Opens the table or starts the next round. Only works when idle or between rounds. */
    public boolean open(Config c) {
        if (phase != Phase.IDLE && phase != Phase.DONE) return false;
        this.cfg = c;
        clearHands();
        if (c.waitForPay()) {
            phase = Phase.BET;
            log.accept("Table open. Waiting for " + c.minecraftName() + " to /pay " + Money.format(c.bet()) + ".");
        } else {
            deal(false);
        }
        return true;
    }

    public void cancel() {
        if (phase == Phase.BET) { phase = Phase.IDLE; log.accept("Table closed."); }
    }

    public void reset() {
        phase = Phase.IDLE;
        clearHands();
        log.accept("Table reset.");
    }

    /** Call when a /pay to you shows up in game chat. */
    public boolean paymentReceived(String payer, long amount) {
        if (phase != Phase.BET || payer == null) return false;
        if (!payer.equalsIgnoreCase(cfg.minecraftName()) || amount < cfg.bet()) return false;
        log.accept(payer + " paid " + Money.format(amount) + ".");
        deal(true);
        return true;
    }

    /** Chat from Twitch. Only the player's Twitch name can act, and only on their turn. */
    public ChatResult onChat(String user, String message) {
        if (phase != Phase.PLAYER) return ChatResult.IGNORED;
        String first = message == null ? "" : message.trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        boolean hit = first.equals(cfg.hitWord().toLowerCase(Locale.ROOT));
        boolean stand = first.equals(cfg.standWord().toLowerCase(Locale.ROOT));
        if (!hit && !stand) return ChatResult.IGNORED;
        if (user == null || !user.replaceFirst("^@", "").equalsIgnoreCase(cfg.twitchName())) return ChatResult.NOT_THE_PLAYER;
        if (hit) { hit(cfg.twitchName()); return ChatResult.HIT; }
        stand(cfg.twitchName());
        return ChatResult.STAND;
    }

    public void hit(String who) {
        if (phase != Phase.PLAYER) return;
        Card c = draw();
        player.add(c);
        int v = Hands.value(player).total();
        log.accept(who + " hit and drew " + c.label() + " (" + v + ")" + (v > 21 ? ", bust" : "") + ".");
        if (v > 21) finish();
        else if (v == 21) stand("Player has 21");
        else turnEndsAt = clock.getAsLong() + cfg.turnSeconds() * 1000L;
    }

    public void stand(String who) {
        if (phase != Phase.PLAYER) return;
        phase = Phase.DEALER;
        holeHidden = false;
        dealerNextAt = clock.getAsLong() + 700;
        log.accept(who + (who.endsWith("21") ? "" : " stands") + " on " + Hands.value(player).total() + ".");
    }

    /** Call about four times a second. Runs the turn timer and the dealer's draws. */
    public void tick() {
        long now = clock.getAsLong();
        if (phase == Phase.PLAYER && now >= turnEndsAt) {
            stand("Time is up, " + cfg.twitchName());
        } else if (phase == Phase.DEALER && now >= dealerNextAt) {
            if (Hands.dealerShouldHit(dealer, cfg.dealerHitsSoft17())) {
                Card c = draw();
                dealer.add(c);
                log.accept("Dealer draws " + c.label() + " (" + Hands.value(dealer).total() + ").");
                dealerNextAt = now + 800;
            } else {
                finish();
            }
        }
    }

    private void deal(boolean wasPaid) {
        paid = wasPaid;
        deck = Hands.freshDeck(rng);
        holeHidden = true;
        outcome = null;
        payout = 0;
        player.clear();
        dealer.clear();
        player.add(draw());
        dealer.add(draw());
        player.add(draw());
        dealer.add(draw());
        log.accept("Dealt. " + cfg.twitchName() + " has " + Hands.value(player).total() + ", dealer shows " + dealer.get(0).label() + ".");
        if (Hands.isBlackjack(player) || Hands.isBlackjack(dealer)) { finish(); return; }
        phase = Phase.PLAYER;
        turnEndsAt = clock.getAsLong() + cfg.turnSeconds() * 1000L;
    }

    private Card draw() {
        if (deck.isEmpty()) deck = Hands.freshDeck(rng);
        return deck.remove(deck.size() - 1);
    }

    private void finish() {
        holeHidden = false;
        outcome = outcome(player, dealer);
        payout = payout(cfg.bet(), outcome);
        if (paid) net += cfg.bet() - payout;
        Round r = new Round(cfg.twitchName(), cfg.minecraftName(), outcome, cfg.bet(), payout, paid,
                Hands.value(player).total(), Hands.value(dealer).total());
        history.add(0, r);
        if (history.size() > 10) history.remove(history.size() - 1);
        phase = Phase.DONE;
        log.accept(describe(outcome));
        roundListener.accept(r);
    }

    private void clearHands() {
        player.clear();
        dealer.clear();
        holeHidden = true;
        outcome = null;
        payout = 0;
    }

    public static Outcome outcome(List<Card> p, List<Card> d) {
        boolean pb = Hands.isBlackjack(p), db = Hands.isBlackjack(d);
        int pv = Hands.value(p).total(), dv = Hands.value(d).total();
        if (pv > 21) return Outcome.BUST;
        if (pb && db) return Outcome.PUSH;
        if (pb) return Outcome.BLACKJACK;
        if (db) return Outcome.LOSE;
        if (dv > 21 || pv > dv) return Outcome.WIN;
        if (pv == dv) return Outcome.PUSH;
        return Outcome.LOSE;
    }

    public static long payout(long bet, Outcome o) {
        return switch (o) {
            case BLACKJACK -> Math.round(bet * 2.5);
            case WIN -> bet * 2;
            case PUSH -> bet;
            default -> 0;
        };
    }

    public static String describe(Outcome o) {
        return switch (o) {
            case BLACKJACK -> "Blackjack! Pays 3 to 2.";
            case WIN -> "Player wins.";
            case PUSH -> "Push. The bet goes back.";
            case LOSE -> "Dealer wins.";
            case BUST -> "Player busts.";
        };
    }

    public Phase phase() { return phase; }
    public Config config() { return cfg; }
    public List<Card> playerCards() { return List.copyOf(player); }
    public List<Card> dealerCards() { return List.copyOf(dealer); }
    public boolean holeHidden() { return holeHidden; }
    public boolean paidRound() { return paid; }
    public Outcome lastOutcome() { return outcome; }
    public long lastPayout() { return payout; }
    public long dealerNet() { return net; }
    public List<Round> history() { return List.copyOf(history); }
    public int turnSecondsLeft() { return phase == Phase.PLAYER ? (int) Math.max(0, Math.ceil((turnEndsAt - clock.getAsLong()) / 1000.0)) : 0; }
    public double turnFraction() { return cfg == null || phase != Phase.PLAYER ? 0 : Math.max(0, Math.min(1, (turnEndsAt - clock.getAsLong()) / (cfg.turnSeconds() * 1000.0))); }

    public int dealerShown() {
        if (dealer.isEmpty()) return 0;
        return holeHidden ? Hands.value(dealer.subList(0, 1)).total() : Hands.value(dealer).total();
    }
}
