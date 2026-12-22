package dev.customgamble.client;

import dev.customgamble.core.Auction;
import dev.customgamble.core.Blackjack;
import dev.customgamble.core.Money;
import dev.customgamble.core.PayParser;
import dev.customgamble.core.Raffle;
import dev.customgamble.core.TwitchChat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/**
 * Everything the mod does, with no Minecraft classes in it. The screen and the HUD only read from here and call
 * the action methods. Call every method from the client thread.
 */
public final class Hub {
    public record Pay(String time, String player, boolean received, long amount) {}
    public record ChatLine(String user, String message, String tag) {}

    /** Moments that make a sound. The Minecraft side (Sfx) decides which game sounds they map to. */
    public enum Cue { RAFFLE_WIN, AUCTION_SOLD }

    public final Settings settings;
    public final Raffle raffle;
    public final Auction auction;
    public final Blackjack blackjack;
    private final LongSupplier clock;
    private final RandomGenerator rng;
    private final Executor mainThread;
    private final TwitchChat twitch;
    private PayParser parser;

    private volatile String twitchStatus = "Not connected";
    private volatile boolean connected;
    private final List<Pay> pays = new ArrayList<>();
    private final List<ChatLine> chat = new ArrayList<>();
    private String toast = "";
    private long toastUntil;
    private Runnable saver = () -> {};
    public int tab;
    private Consumer<Cue> soundSink = c -> {};
    private boolean wasSpinning;
    private Auction.Phase lastAuctionPhase = Auction.Phase.IDLE;

    // wheel
    private boolean reelActive;
    private long reelStart;
    private long reelMs;
    private int reelSteps;
    private String reelWinner;
    private List<String> reelPool = List.of();

    public Hub(Settings s, LongSupplier clock, Executor mainThread, RandomGenerator rng) {
        this.settings = s;
        this.clock = clock;
        this.mainThread = mainThread;
        this.rng = rng;
        this.raffle = new Raffle(clock);
        this.auction = new Auction(clock);
        this.blackjack = new Blackjack(clock, rng);
        this.parser = new PayParser(s.payIn, s.payOut);
        raffle.setWord(s.raffleWord);
        raffle.setDuration(s.raffleSeconds);
        blackjack.onLog(this::bjLog);
        blackjack.onRoundEnd(r -> say("Blackjack: " + Blackjack.describe(r.outcome())));
        this.twitch = new TwitchChat(new TwitchChat.Listener() {
            @Override public void onMessage(String user, String message) {
                mainThread.execute(() -> onTwitch(user, message));
            }
            @Override public void onStatus(String status) { twitchStatus = status; }
        });
    }

    public void setSaver(Runnable r) { this.saver = r; }
    public void onCue(Consumer<Cue> sink) { this.soundSink = sink; }
    private void cue(Cue c) { if (settings.soundOn) soundSink.accept(c); }
    /** For the test buttons in Settings: plays even when sound effects are switched off. */
    public void testCue(Cue c) { soundSink.accept(c); }
    public void save() { saver.run(); }
    public void rebuildParser() { parser = new PayParser(settings.payIn, settings.payOut); }

    // ---- twitch connection
    public String connect() {
        String ch = settings.channel.trim().replaceFirst("^#", "");
        if (!TwitchChat.validChannel(ch)) return "Use 3 to 25 letters, numbers or _.";
        settings.channel = ch.toLowerCase(Locale.ROOT);
        twitch.start(settings.channel);
        connected = true;
        save();
        return null;
    }
    public void disconnect() { twitch.stop(); connected = false; twitchStatus = "Not connected"; }
    public boolean isConnected() { return connected; }
    public String twitchStatus() { return twitchStatus; }

    // ---- toasts
    public void say(String msg) { toast = msg; toastUntil = clock.getAsLong() + 4000; }
    public String toast() { return clock.getAsLong() < toastUntil ? toast : ""; }
    private void bjLog(String m) { /* the screen reads blackjack state directly; keep a short log */ bjLog.add(0, m); if (bjLog.size() > 8) bjLog.remove(bjLog.size() - 1); }
    private final List<String> bjLog = new ArrayList<>();
    public List<String> blackjackLog() { return bjLog; }

    // ---- incoming chat
    public void onTwitch(String user, String message) {
        String tag = "";
        Raffle.Tag rt = raffle.onChat(user, message);
        if (rt == Raffle.Tag.ENTERED) tag = "entered";
        else if (rt == Raffle.Tag.ALREADY_IN) tag = "already in";
        else if (rt == Raffle.Tag.CLOSED) tag = "raffle closed";
        Blackjack.ChatResult bj = blackjack.onChat(user, message);
        if (bj == Blackjack.ChatResult.HIT) tag = "hit";
        else if (bj == Blackjack.ChatResult.STAND) tag = "stand";
        else if (bj == Blackjack.ChatResult.NOT_THE_PLAYER) tag = "not the player";
        if (auction.phase() == Auction.Phase.RUNNING) {
            String[] parts = message.trim().split("\\s+");
            if (parts.length >= 2 && parts[0].equalsIgnoreCase(settings.bidWord)) {
                Long amt = Money.parse(parts[1]);
                if (amt != null) {
                    Auction.BidResult r = auction.bid(user, amt);
                    tag = r.accepted() ? "bid" : "low bid";
                    if (r.accepted()) say(r.message());
                }
            }
        }
        chat.add(new ChatLine(user, message, tag));
        if (chat.size() > 40) chat.remove(0);
    }

    /** A line from the game chat. Payments to and from you are logged, and a bet can start a blackjack round. */
    public void onGameMessage(String text) {
        PayParser.Payment p = parser.parse(text);
        if (p == null) return;
        recordPay(p.player(), p.toYou(), p.amount());
        if (p.toYou()) blackjack.paymentReceived(p.player(), p.amount());
    }

    private void recordPay(String player, boolean received, long amount) {
        String t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"));
        pays.add(0, new Pay(t, player, received, amount));
        if (pays.size() > 200) pays.remove(pays.size() - 1);
    }

    /** Fallback when the pay message was not recognised: you confirm it by hand. */
    public void markBlackjackPaid() {
        Blackjack.Config c = blackjack.config();
        if (blackjack.phase() == Blackjack.Phase.BET && c != null) {
            recordPay(c.minecraftName(), true, c.bet());
            blackjack.paymentReceived(c.minecraftName(), c.bet());
        }
    }

    // ---- per tick
    public void tick() {
        if (raffle.tick()) beginReel();
        auction.tick();
        blackjack.tick();

        // Fireworks the moment the wheel stops on a winner (also after "pick another winner").
        boolean spinning = reelSpinning();
        if (wasSpinning && !spinning && reelWinner != null) cue(Cue.RAFFLE_WIN);
        wasSpinning = spinning;

        // Dragon death when a running auction ends with at least one bid (timer or "End now").
        Auction.Phase p = auction.phase();
        if (lastAuctionPhase == Auction.Phase.RUNNING && p == Auction.Phase.ENDED && auction.leader() != null) cue(Cue.AUCTION_SOLD);
        lastAuctionPhase = p;
    }

    // ---- raffle wheel (a name reel that slows down and stops on the winner)
    private void beginReel() {
        reelPool = raffle.pool();
        reelWinner = raffle.draw(rng);
        if (reelWinner == null) { reelActive = false; return; }
        startReel();
    }
    public void spinAgain() {
        if (raffle.phase() != Raffle.Phase.DONE || raffle.winner() == null) return;
        reelWinner = raffle.drawAnother(rng);
        reelPool = raffle.pool();
        if (reelWinner != null) startReel();
    }
    private void startReel() {
        int n = reelPool.size();
        int w = Math.max(0, reelPool.indexOf(reelWinner));
        reelSteps = (6 + rng.nextInt(3)) * n + w;
        reelStart = clock.getAsLong();
        reelMs = settings.spinSeconds * 1000L;
        reelActive = true;
    }
    public boolean reelSpinning() { return reelActive && clock.getAsLong() - reelStart < reelMs; }
    public boolean reelShowing() { return reelActive; }
    public List<String> reelPool() { return reelPool; }
    public int reelIndex() {
        int n = reelPool.size();
        if (n == 0) return 0;
        double t = Math.min(1.0, (clock.getAsLong() - reelStart) / (double) reelMs);
        double e = 1 - Math.pow(1 - t, 3);
        return (int) Math.floor(e * reelSteps) % n;
    }
    public String reelWinner() { return reelSpinning() ? null : (reelActive ? reelWinner : null); }
    public void resetRaffle() { raffle.reset(); reelActive = false; wasSpinning = false; }

    // ---- numbers for the screens
    public List<Pay> pays() { return pays; }
    public List<ChatLine> chat() { return chat; }
    public void newSession() { pays.clear(); }
    public long received() { long s = 0; for (Pay p : pays) if (p.received()) s += p.amount(); return s; }
    public long sent() { long s = 0; for (Pay p : pays) if (!p.received()) s += p.amount(); return s; }
    public long net() { return received() - sent(); }

    public record Top(String name, long total) {}
    public List<Top> topPayers(int limit) {
        Map<String, Top> m = new LinkedHashMap<>();
        for (Pay p : pays) {
            if (!p.received()) continue;
            m.merge(p.player().toLowerCase(Locale.ROOT), new Top(p.player(), p.amount()), (a, b) -> new Top(a.name(), a.total() + b.total()));
        }
        List<Top> l = new ArrayList<>(m.values());
        l.sort((a, b) -> Long.compare(b.total(), a.total()));
        return l.size() > limit ? l.subList(0, limit) : l;
    }

    // ---- HUD text, one list of lines per HUD item
    public List<String> hudLines(String id) {
        switch (id) {
            case "raffle": {
                String sub = switch (raffle.phase()) {
                    case IDLE -> "Raffle ready - " + Money.clock(raffle.remaining());
                    case RUNNING -> "Wheel in " + Money.clock(raffle.remaining()) + " - " + raffle.entryCount() + " entered";
                    case PAUSED -> "Paused - " + Money.clock(raffle.remaining()) + " left";
                    case SPINNING -> "Spinning now";
                    case DONE -> raffle.winner() != null ? "Winner: " + raffle.winner() : "No entries";
                };
                return List.of("Type " + (raffle.word().isEmpty() ? "(set a word)" : raffle.word()) + " to enter", sub);
            }
            case "net": {
                long n = net();
                return List.of("Session " + (n > 0 ? "+" : "") + Money.format(n));
            }
            case "timer": return List.of((raffle.phase() == Raffle.Phase.IDLE ? "Wheel timer " : "Wheel in ") + Money.clock(raffle.remaining()));
            case "entries": return List.of(raffle.entryCount() + " entered");
            case "winner": return List.of("Last winner: " + (raffle.winners().isEmpty() ? "none yet" : raffle.winners().get(0)));
            case "auction": {
                if (auction.phase() == Auction.Phase.IDLE) return List.of("Auction: " + auction.item(), "Not started");
                Auction.Bid top = auction.leader();
                String l2 = top == null ? "No bids. Opens at " + Money.format(auction.startBid()) : top.name() + " " + Money.format(top.amount());
                return List.of("Auction: " + auction.item() + (auction.phase() == Auction.Phase.RUNNING ? " " + Money.clock(auction.remaining()) : " (sold)"), l2);
            }
            case "blackjack": return blackjackHud();
            default: return List.of();
        }
    }

    private List<String> blackjackHud() {
        Blackjack.Config c = blackjack.config();
        String tw = c == null ? "player" : c.twitchName();
        int dv = blackjack.dealerShown();
        int pv = blackjack.playerCards().isEmpty() ? 0 : dev.customgamble.core.Hands.value(blackjack.playerCards()).total();
        return switch (blackjack.phase()) {
            case IDLE -> List.of("Blackjack", "Table closed");
            case BET -> List.of("Blackjack: " + tw, "Waiting for " + Money.format(c.bet()) + " /pay");
            case PLAYER -> List.of("Dealer " + dv + "  " + tw + " " + pv, "Type " + c.hitWord() + " or " + c.standWord() + " (" + blackjack.turnSecondsLeft() + "s)");
            case DEALER -> List.of("Dealer playing", "Dealer " + dv + "  " + tw + " " + pv);
            case DONE -> List.of(Blackjack.describe(blackjack.lastOutcome()), "Dealer " + dv + "  " + tw + " " + pv);
        };
    }
}
