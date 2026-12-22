package dev.customgamble.client;

import dev.customgamble.core.Auction;
import dev.customgamble.core.Blackjack;
import dev.customgamble.core.Card;
import dev.customgamble.core.Hands;
import dev.customgamble.core.Money;
import dev.customgamble.core.Raffle;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.components.EditBox;

/** The tab contents. They only use the helper methods on GambleScreen. */
final class Tabs {
    private Tabs() {}

    static GambleScreen.Tab[] all(GambleScreen s) {
        return new GambleScreen.Tab[] {
            new Overview(), new Giveaways(), new BlackjackTab(), new HudTab(), new Tools(), new ThemesTab(), new SettingsTab()
        };
    }

    // ------------------------------------------------------------------ overview
    static final class Overview implements GambleScreen.Tab {
        public String title() { return "Overview"; }
        public void build(GambleScreen s) {
            s.button(s.leftX(), s.cy() + s.ch() - 20, 100, "New session", () -> s.hub.newSession());
        }
        public void draw(GambleScreen s) {
            Hub h = s.hub;
            long net = h.net();
            int x = s.leftX(), y = s.cy();
            s.label("Session net", x, y);
            s.text((net > 0 ? "+" : "") + Money.format(net), x, y + 11, net >= 0 ? GambleScreen.GOOD : GambleScreen.BAD);
            s.label("Received", x + 110, y);
            s.text(Money.format(h.received()), x + 110, y + 11, GambleScreen.INK);
            s.label("Sent", x + 200, y);
            s.text(Money.format(h.sent()), x + 200, y + 11, GambleScreen.INK);
            s.label("Recent payments", x, y + 30);
            List<Hub.Pay> pays = h.pays();
            if (pays.isEmpty()) s.text("None yet. /pay messages in game chat show up here.", x, y + 42, s.dim());
            for (int i = 0; i < Math.min(7, pays.size()); i++) {
                Hub.Pay p = pays.get(i);
                int ry = y + 42 + i * 11;
                s.text(p.time(), x, ry, s.dim());
                s.head(p.player(), x + 50, ry, 1);
                s.text(s.fit(p.player(), 76), x + 62, ry, GambleScreen.INK);
                s.text((p.received() ? "+" : "-") + Money.format(p.amount()), x + 150, ry, p.received() ? GambleScreen.GOOD : GambleScreen.BAD);
            }
            int rx = s.rightX() + 40;
            s.label("Top payers", rx, y + 30);
            List<Hub.Top> top = h.topPayers(5);
            if (top.isEmpty()) s.text("Nobody yet.", rx, y + 42, s.dim());
            for (int i = 0; i < top.size(); i++) {
                s.head(top.get(i).name(), rx, y + 42 + i * 11, 1);
                s.text("#" + (i + 1) + " " + s.fit(top.get(i).name(), 80), rx + 12, y + 42 + i * 11, GambleScreen.INK);
                s.text(Money.format(top.get(i).total()), rx + 120, y + 42 + i * 11, GambleScreen.GOOD);
            }
        }
    }

    // ------------------------------------------------------------------ giveaways
    static final class Giveaways implements GambleScreen.Tab {
        private EditBox mm, ss;
        public String title() { return "Giveaways"; }
        private void applyTimer(GambleScreen s) {
            int sec = GambleScreen.num(mm.getValue(), 0) * 60 + GambleScreen.num(ss.getValue(), 0);
            s.hub.raffle.setDuration(Math.max(10, sec));
            s.hub.settings.raffleSeconds = s.hub.raffle.durationSec();
        }
        private void setMinutes(GambleScreen s, int m) {
            if (s.hub.raffle.phase() != Raffle.Phase.IDLE) return;
            mm.setValue(String.valueOf(m));
            ss.setValue("0");
            applyTimer(s);
        }
        public void build(GambleScreen s) {
            Hub h = s.hub;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            s.edit(x, y + 10, w - 84, h.settings.channel, 25, v -> h.settings.channel = v);
            s.button(x + w - 80, y + 9, 80, () -> h.isConnected() ? "Disconnect" : "Connect", () -> true, () -> {
                if (h.isConnected()) h.disconnect();
                else { String err = h.connect(); if (err != null) h.say(err); }
            });
            s.edit(x, y + 48, w, h.raffle.word(), 32, v -> { h.raffle.setWord(v); h.settings.raffleWord = h.raffle.word(); });
            int total = h.raffle.durationSec();
            mm = s.edit(x, y + 86, 44, String.valueOf(total / 60), 4, v -> applyTimer(s));
            ss = s.edit(x + 70, y + 86, 36, String.valueOf(total % 60), 2, v -> applyTimer(s));
            int cx = x + 116;
            s.button(cx, y + 85, 26, "1m", () -> setMinutes(s, 1));
            s.button(cx + 28, y + 85, 26, "5m", () -> setMinutes(s, 5));
            s.button(cx + 56, y + 85, 30, "10m", () -> setMinutes(s, 10));
            s.button(cx + 88, y + 85, 30, "30m", () -> setMinutes(s, 30));
            s.button(x, y + 112, 96, () -> switch (h.raffle.phase()) {
                case IDLE -> "Start raffle"; case RUNNING -> "Pause"; case PAUSED -> "Resume"; case SPINNING -> "Spinning..."; case DONE -> "New raffle"; },
                () -> h.raffle.phase() != Raffle.Phase.SPINNING && (h.isConnected() || h.raffle.phase() == Raffle.Phase.RUNNING || h.raffle.phase() == Raffle.Phase.PAUSED) && !h.raffle.word().isEmpty(),
                () -> {
                    switch (h.raffle.phase()) {
                        case IDLE -> h.raffle.start();
                        case DONE -> { h.resetRaffle(); h.raffle.start(); }
                        default -> h.raffle.pauseOrResume();
                    }
                });
            s.button(x + 100, y + 112, 52, "Reset", () -> h.resetRaffle());
            s.button(x + 156, y + 112, 36, "-1m", () -> h.raffle.adjustMinutes(-1));
            s.button(x + 196, y + 112, 36, "+1m", () -> h.raffle.adjustMinutes(1));
            s.button(x, y + 136, 120, () -> "Pick another", () -> h.raffle.phase() == Raffle.Phase.DONE && h.raffle.winner() != null && h.raffle.entryCount() > 1 && !h.reelSpinning(), () -> h.spinAgain());
        }
        public void draw(GambleScreen s) {
            Hub h = s.hub;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            s.label("Twitch channel", x, y);
            s.label("Entry word (shown in the box on screen)", x, y + 38);
            s.label("Wheel starts after   min        sec", x, y + 76);
            s.text("min", x + 48, y + 90, s.dim());
            s.text("sec", x + 108 - 12, y + 90, s.dim());
            if (h.raffle.phase() == Raffle.Phase.IDLE || h.raffle.phase() == Raffle.Phase.RUNNING || h.raffle.phase() == Raffle.Phase.PAUSED)
                s.text(Money.clock(h.raffle.remaining()), x + 150, y + 140, h.raffle.phase() == Raffle.Phase.RUNNING ? s.accent() : GambleScreen.INK);
            if (!h.isConnected()) s.text("Connect Twitch first.", x, y + 162, s.accent());

            int rx = s.rightX();
            s.label("Entered: " + h.raffle.entryCount(), rx, y);
            List<String> names = h.raffle.entryNames();
            for (int i = 0; i < Math.min(4, names.size()); i++) {
                String nm = names.get(names.size() - 1 - i);
                s.head(nm, rx, y + 11 + i * 10, 1);
                s.text(s.fit(nm, w - 20), rx + 12, y + 11 + i * 10, GambleScreen.INK);
            }
            if (names.isEmpty()) s.text("Nobody yet.", rx, y + 11, s.dim());

            int wy = y + 56;
            s.outline(rx, wy, w, 62, s.edge());
            if (h.reelShowing() && !h.reelPool().isEmpty()) {
                List<String> pool = h.reelPool();
                int idx = h.reelIndex(), n = pool.size();
                for (int d = -2; d <= 2; d++) {
                    String nm = pool.get(((idx + d) % n + n) % n);
                    int color = d == 0 ? (h.reelSpinning() ? s.accent() : GambleScreen.GOOD) : s.dim();
                    s.head(nm, rx + 12, wy + 5 + (d + 2) * 11, 1);
                    s.text(s.fit(nm, w - 36), rx + 24, wy + 5 + (d + 2) * 11, color);
                }
                s.text(">", rx + 3, wy + 5 + 22, s.accent());
            } else if (h.raffle.phase() == Raffle.Phase.DONE && h.raffle.winner() == null) {
                s.text("No entries. Nobody typed " + h.raffle.word() + ".", rx + 4, wy + 26, s.dim());
            } else {
                s.text("The wheel shows here.", rx + 4, wy + 26, s.dim());
            }
            if (h.reelWinner() != null) s.text("Winner: " + s.fit(h.reelWinner(), w - 60), rx, wy + 66, GambleScreen.GOOD);

            int cy2 = wy + 80;
            s.label("Chat", rx, cy2);
            List<Hub.ChatLine> chat = h.chat();
            for (int i = 0; i < Math.min(4, chat.size()); i++) {
                Hub.ChatLine c = chat.get(chat.size() - 1 - i);
                String line = c.user() + ": " + c.message() + (c.tag().isEmpty() ? "" : "  [" + c.tag() + "]");
                s.text(s.fit(line, w - 4), rx, cy2 + 11 + i * 10, c.tag().equals("entered") ? s.accent() : (c.tag().isEmpty() ? GambleScreen.INK : s.dim()));
            }
        }
    }

    // ------------------------------------------------------------------ blackjack
    static final class BlackjackTab implements GambleScreen.Tab {
        private static final String[][] SUIT = {
            {"...#...", "..###..", ".#####.", "#######", "#######", "...#...", "..###.."},
            {".##.##.", "#######", "#######", "#######", ".#####.", "..###..", "...#..."},
            {"...#...", "..###..", ".#####.", "#######", ".#####.", "..###..", "...#..."},
            {"..###..", ".#####.", "..###..", "##.#.##", "#######", "...#...", "..###.."}
        };
        public String title() { return "Blackjack"; }
        public void build(GambleScreen s) {
            Hub h = s.hub;
            Settings st = h.settings;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            boolean open = h.blackjack.phase() == Blackjack.Phase.IDLE || h.blackjack.phase() == Blackjack.Phase.DONE;
            EditBox tw = s.edit(x, y + 10, w, st.bjTwitch, 25, v -> st.bjTwitch = v);
            EditBox ign = s.edit(x, y + 38, w, st.bjIgn, 16, v -> st.bjIgn = v);
            EditBox bet = s.edit(x, y + 66, w / 2 - 2, st.bjBet, 14, v -> st.bjBet = v);
            EditBox turn = s.edit(x + w / 2 + 2, y + 66, w / 2 - 2, String.valueOf(st.bjTurnSeconds), 3, v -> st.bjTurnSeconds = GambleScreen.num(v, 30));
            EditBox hit = s.edit(x, y + 94, w / 2 - 2, st.bjHit, 20, v -> st.bjHit = v);
            EditBox stand = s.edit(x + w / 2 + 2, y + 94, w / 2 - 2, st.bjStand, 20, v -> st.bjStand = v);
            for (EditBox e : new EditBox[] {tw, ign, bet, turn, hit, stand}) e.active = open;
            s.button(x, y + 114, w, () -> "Wait for their /pay: " + (st.bjWait ? "On" : "Off"), () -> open, () -> st.bjWait = !st.bjWait);
            s.button(x, y + 136, w, () -> "Dealer hits soft 17: " + (st.bjSoft17 ? "On" : "Off"), () -> open, () -> st.bjSoft17 = !st.bjSoft17);
            s.button(x, y + 158, w - 56, () -> switch (h.blackjack.phase()) {
                case IDLE -> st.bjWait ? "Open table" : "Deal now"; case BET -> "Cancel"; case PLAYER -> "Player is deciding"; case DEALER -> "Dealer is playing"; case DONE -> "Next round"; },
                () -> h.blackjack.phase() != Blackjack.Phase.PLAYER && h.blackjack.phase() != Blackjack.Phase.DEALER,
                () -> {
                    if (h.blackjack.phase() == Blackjack.Phase.BET) { h.blackjack.cancel(); return; }
                    if (!h.isConnected()) { h.say("Connect Twitch first (Giveaways tab)."); return; }
                    String err = Blackjack.validate(st.bjTwitch, st.bjIgn, st.bjBet, st.bjHit, st.bjStand);
                    if (err != null) { h.say(err); return; }
                    h.blackjack.open(Blackjack.buildConfig(st.bjTwitch, st.bjIgn, st.bjBet, st.bjHit, st.bjStand, st.bjTurnSeconds, st.bjWait, st.bjSoft17));
                });
            s.button(x + w - 52, y + 158, 52, "Reset", () -> h.blackjack.reset());

            int rx = s.rightX();
            int by = y + s.ch() - 22;
            s.button(rx, by, 62, () -> "Hit for them", () -> h.blackjack.phase() == Blackjack.Phase.PLAYER, () -> h.blackjack.hit("Dealer made them"));
            s.button(rx + 64, by, 70, () -> "Stand for them", () -> h.blackjack.phase() == Blackjack.Phase.PLAYER, () -> h.blackjack.stand("Dealer made them stand"));
            s.button(rx + 136, by, 80, () -> "Got the /pay", () -> h.blackjack.phase() == Blackjack.Phase.BET, () -> h.markBlackjackPaid());
        }

        private void drawCard(GambleScreen s, Card c, boolean hidden, int x, int y) {
            s.rect(x, y, 22, 30, hidden ? 0xFF2B4B9A : 0xFFF4F1E8);
            s.outline(x, y, 22, 30, 0xFF000000);
            if (hidden) { s.rect(x + 3, y + 3, 16, 24, 0xFF1D3573); return; }
            int color = c.suit().red ? 0xFFC0392B : 0xFF1A1A1A;
            s.text(c.label(), x + 2, y + 2, color);
            String[] mask = SUIT[c.suit().ordinal()];
            for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++)
                if (mask[j].charAt(i) == '#') s.rect(x + 4 + i * 2, y + 13 + j * 2 - 2, 2, 2, color);
        }

        public void draw(GambleScreen s) {
            Hub h = s.hub;
            Blackjack b = h.blackjack;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            s.label("Player's Twitch name", x, y);
            s.label("Their Minecraft name (optional)", x, y + 28);
            s.label("Bet", x, y + 56);
            s.label("Turn seconds", x + w / 2 + 2, y + 56);
            s.label("Hit word", x, y + 84);
            s.label("Stand word", x + w / 2 + 2, y + 84);

            int rx = s.rightX();
            s.rect(rx, y, w, s.ch() - 26, 0xFF123521);
            s.outline(rx, y, w, s.ch() - 26, 0xFF2F6A4A);
            Blackjack.Config c = b.config();
            String tw = c != null ? c.twitchName() : (h.settings.bjTwitch.isBlank() ? "Player" : h.settings.bjTwitch);
            s.text("Dealer (you)  " + (b.dealerCards().isEmpty() ? "" : b.dealerShown()), rx + 6, y + 5, 0xFFA9C7B6);
            List<Card> dc = b.dealerCards();
            for (int i = 0; i < dc.size(); i++) drawCard(s, dc.get(i), i == 1 && b.holeHidden(), rx + 6 + i * 25, y + 16);
            List<Card> pc = b.playerCards();
            String pv = pc.isEmpty() ? "" : String.valueOf(Hands.value(pc).total()) + (Hands.value(pc).soft() && Hands.value(pc).total() < 21 ? " soft" : "");
            s.head(c != null ? c.minecraftName() : tw, rx + 6, y + 51, 1);
            s.text(s.fit(tw, w - 82) + " (player)  " + pv, rx + 18, y + 52, 0xFFA9C7B6);
            for (int i = 0; i < pc.size(); i++) drawCard(s, pc.get(i), false, rx + 6 + i * 25, y + 63);

            String status = switch (b.phase()) {
                case IDLE -> "Table closed.";
                case BET -> "Waiting for " + c.minecraftName() + " to /pay " + Money.format(c.bet());
                case PLAYER -> tw + ": type " + c.hitWord() + " or " + c.standWord() + " in chat (" + b.turnSecondsLeft() + "s)";
                case DEALER -> "Dealer is playing.";
                case DONE -> Blackjack.describe(b.lastOutcome()) + (b.paidRound() ? (b.lastPayout() > 0 ? " Pay " + Money.format(b.lastPayout()) : " No payout.") : " Practice round.");
            };
            s.text(s.fit(status, w - 12), rx + 6, y + 100, GambleScreen.INK);
            if (b.phase() == Blackjack.Phase.PLAYER) s.rect(rx + 6, y + 112, (int) ((w - 12) * b.turnFraction()), 4, s.accent());
            if (b.phase() == Blackjack.Phase.DONE && b.paidRound() && b.lastPayout() > 0) {
                String cmd = "/pay " + c.minecraftName() + " " + Money.command(b.lastPayout());
                s.text(s.fit(cmd, w - 12), rx + 6, y + 122, s.accent());
            }
            List<String> log = h.blackjackLog();
            for (int i = 0; i < Math.min(3, log.size()); i++) s.text(s.fit(log.get(i), w - 12), rx + 6, y + 136 + i * 10, i == 0 ? GambleScreen.INK : s.dim());
            if (!b.history().isEmpty()) s.text("Dealer net " + (b.dealerNet() > 0 ? "+" : "") + Money.format(b.dealerNet()), rx + 6, y + 170, b.dealerNet() >= 0 ? GambleScreen.GOOD : GambleScreen.BAD);
        }
    }

    // ------------------------------------------------------------------ HUD
    static final class HudTab implements GambleScreen.Tab {
        private static final Map<String, String> NAMES = Map.of(
            "raffle", "Raffle box", "net", "Session net bar", "timer", "Wheel timer", "entries", "Entries",
            "winner", "Last winner", "blackjack", "Blackjack table", "auction", "Auction");
        private static final String[] ANCHOR = {"Top left", "Top centre", "Top right"};
        public String title() { return "HUD"; }
        public void build(GambleScreen s) {
            int y = s.cy() + 12, i = 0;
            for (String id : s.hub.settings.hud.keySet()) {
                Settings.HudItem it = s.hub.settings.hud.get(id);
                int ry = y + i * 24;
                s.button(s.cx() + 150, ry, 60, () -> it.on ? "On" : "Off", () -> true, () -> it.on = !it.on);
                s.button(s.cx() + 214, ry, 90, () -> ANCHOR[it.anchor], () -> it.on, () -> it.anchor = (it.anchor + 1) % 3);
                i++;
            }
            s.button(s.cx(), s.cy() + s.ch() - 20, 110, "Reset layout", () -> { s.hub.settings.hud = Settings.defaultHud(); s.rebuild(); });
        }
        public void draw(GambleScreen s) {
            s.label("On screen. Items in the same corner stack downwards.", s.cx(), s.cy());
            int y = s.cy() + 12, i = 0;
            for (String id : s.hub.settings.hud.keySet()) {
                s.text(NAMES.getOrDefault(id, id), s.cx(), y + i * 24 + 6, GambleScreen.INK);
                i++;
            }
        }
    }

    // ------------------------------------------------------------------ tools: auction and top payers
    static final class Tools implements GambleScreen.Tab {
        private EditBox item;
        public String title() { return "Tools"; }
        private void configure(GambleScreen s) {
            Hub h = s.hub;
            Long start = Money.parse(h.settings.aucStart);
            String name = h.settings.aucMainHand ? s.mainHandName() : h.settings.aucItem;
            h.auction.configure(name, start == null ? 250_000 : start, h.settings.aucSeconds);
        }
        public void build(GambleScreen s) {
            Hub h = s.hub;
            Settings st = h.settings;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            boolean idle = h.auction.phase() == Auction.Phase.IDLE;
            s.button(x, y, w, () -> "Auction my main hand: " + (st.aucMainHand ? "On" : "Off"), () -> idle, () -> st.aucMainHand = !st.aucMainHand);
            item = s.edit(x, y + 36, w, st.aucItem, 40, v -> st.aucItem = v);
            item.active = idle;
            s.edit(x, y + 66, w / 2 - 2, st.aucStart, 14, v -> st.aucStart = v).active = idle;
            s.edit(x + w / 2 + 2, y + 66, w / 2 - 2, String.valueOf(st.aucSeconds), 4, v -> st.aucSeconds = Math.max(5, GambleScreen.num(v, 60))).active = idle;
            s.button(x, y + 92, 28, "5s", () -> { st.aucSeconds = 5; s.rebuild(); });
            s.button(x + 30, y + 92, 32, "30s", () -> { st.aucSeconds = 30; s.rebuild(); });
            s.button(x + 64, y + 92, 28, "1m", () -> { st.aucSeconds = 60; s.rebuild(); });
            s.button(x + 94, y + 92, 28, "5m", () -> { st.aucSeconds = 300; s.rebuild(); });
            s.button(x, y + 118, w - 56, () -> switch (h.auction.phase()) { case IDLE -> "Start auction"; case RUNNING -> "End now"; case ENDED -> "New auction"; }, () -> true, () -> {
                switch (h.auction.phase()) {
                    case IDLE -> {
                        if (st.aucMainHand && s.mainHandName() == null) { h.say("Your main hand is empty."); return; }
                        if (Money.parse(st.aucStart) == null) { h.say("Enter a starting bid like 250K."); return; }
                        configure(s);
                        h.auction.start();
                    }
                    case RUNNING -> h.auction.endNow();
                    case ENDED -> h.auction.start();
                }
            });
            s.button(x + w - 52, y + 118, 52, "Reset", () -> h.auction.reset());
        }
        public void draw(GambleScreen s) {
            Hub h = s.hub;
            Auction a = h.auction;
            int x = s.leftX(), w = s.colW(), y = s.cy();
            s.label(h.settings.aucMainHand ? "Item (from your main hand, shown only)" : "Item", x, y + 26);
            s.label("Starting bid", x, y + 56);
            s.label("Seconds", x + w / 2 + 2, y + 56);
            if (h.settings.aucMainHand) { String n = s.mainHandName(); s.text(n == null ? "Main hand is empty" : "Holding: " + s.fit(n, w - 60), x, y + 146, n == null ? GambleScreen.BAD : GambleScreen.GOOD); }

            int rx = s.rightX();
            s.label("Auction", rx, y);
            String state = switch (a.phase()) { case IDLE -> "Ready"; case RUNNING -> "Live " + Money.clock(a.remaining()); case ENDED -> "Ended"; };
            s.text(s.fit(a.item(), w - 4) + "  " + state, rx, y + 11, s.accent());
            Auction.Bid top = a.leader();
            s.text(top == null ? "No bids. Opens at " + Money.format(a.startBid()) : (a.phase() == Auction.Phase.ENDED ? "Sold to " : "Leading: ") + s.fit(top.name(), 90) + " " + Money.format(top.amount()), rx, y + 22, GambleScreen.INK);
            if (a.phase() == Auction.Phase.RUNNING) s.text("Next bid: " + Money.format(a.minimumBid()) + " or more", rx, y + 33, s.dim());
            s.text("Viewers bid with " + h.settings.bidWord + " 300K", rx, y + 44, s.dim());
            List<Auction.Bid> bids = a.bids();
            for (int i = 0; i < Math.min(5, bids.size()); i++) {
                Auction.Bid b = bids.get(bids.size() - 1 - i);
                s.head(b.name(), rx, y + 58 + i * 10, 1);
                s.text(s.fit(b.name(), 90) + "  " + Money.format(b.amount()), rx + 12, y + 58 + i * 10, i == 0 ? GambleScreen.INK : s.dim());
            }
            s.label("Top payers", rx, y + 116);
            List<Hub.Top> tp = h.topPayers(4);
            if (tp.isEmpty()) s.text("Nobody yet.", rx, y + 127, s.dim());
            for (int i = 0; i < tp.size(); i++) {
                s.head(tp.get(i).name(), rx, y + 127 + i * 10, 1);
                s.text("#" + (i + 1) + " " + s.fit(tp.get(i).name(), 90) + "  " + Money.format(tp.get(i).total()), rx + 12, y + 127 + i * 10, GambleScreen.INK);
            }
        }
    }

    // ------------------------------------------------------------------ themes
    static final class ThemesTab implements GambleScreen.Tab {
        public String title() { return "Themes"; }
        public void build(GambleScreen s) {
            Settings st = s.hub.settings;
            int w3 = s.cw() / 3 - 4;
            for (int i = 0; i < 6; i++) {
                final int idx = i;
                s.button(s.cx() + (i % 3) * (s.cw() / 3), s.cy() + 12 + (i / 3) * 24, w3, () -> Themes.ALL[idx].name(), () -> st.theme != idx, () -> { st.theme = idx; s.rebuild(); });
            }
            int w4 = s.cw() / 4 - 4;
            for (int i = 6; i < 10; i++) {
                final int idx = i;
                s.button(s.cx() + (i - 6) * (s.cw() / 4), s.cy() + 82, w4, () -> Themes.ALL[idx].name(), () -> st.theme != idx, () -> { st.theme = idx; s.rebuild(); });
            }
            s.button(s.cx(), s.cy() + 112, 150, "Use today's season", () -> { st.theme = Themes.seasonIndexForMonth(LocalDate.now().getMonthValue()); s.rebuild(); });
        }
        public void draw(GambleScreen s) {
            s.label("Colour themes", s.cx(), s.cy());
            s.label("Seasons", s.cx(), s.cy() + 70);
            s.text("Current: " + Themes.ALL[s.hub.settings.theme].name(), s.cx(), s.cy() + 140, s.accent());
        }
    }

    // ------------------------------------------------------------------ settings
    static final class SettingsTab implements GambleScreen.Tab {
        public String title() { return "Settings"; }
        public void build(GambleScreen s) {
            Hub h = s.hub;
            Settings st = h.settings;
            int x = s.cx(), w = s.cw(), y = s.cy();
            s.edit(x, y + 10, 140, st.channel, 25, v -> st.channel = v);
            s.button(x + 150, y + 9, 170, () -> "Connect on world join: " + (st.autoConnect ? "On" : "Off"), () -> true, () -> st.autoConnect = !st.autoConnect);
            s.edit(x, y + 44, 100, st.bidWord, 20, v -> st.bidWord = v.isBlank() ? "!bid" : v.trim());
            s.edit(x + 130, y + 44, 40, String.valueOf(st.spinSeconds), 2, v -> st.spinSeconds = Math.max(3, Math.min(15, GambleScreen.num(v, 7))));
            s.edit(x, y + 78, w, st.payIn, 120, v -> { st.payIn = v; h.rebuildParser(); });
            s.edit(x, y + 112, w, st.payOut, 120, v -> { st.payOut = v; h.rebuildParser(); });
            s.button(x, y + 136, 90, () -> "Sounds: " + (st.soundOn ? "On" : "Off"), () -> true, () -> st.soundOn = !st.soundOn);
            s.button(x + 96, y + 136, 104, () -> "Volume: " + st.soundVolume + "%", () -> true,
                    () -> st.soundVolume = st.soundVolume >= 100 ? 25 : st.soundVolume + 25);
            s.button(x + 206, y + 136, 96, "Test wheel", () -> h.testCue(Hub.Cue.RAFFLE_WIN));
            s.button(x + 308, y + 136, 104, "Test auction", () -> h.testCue(Hub.Cue.AUCTION_SOLD));
        }
        public void draw(GambleScreen s) {
            int x = s.cx(), y = s.cy();
            s.label("Twitch channel", x, y);
            s.label("Auction bid word", x, y + 34);
            s.label("Wheel seconds", x + 130, y + 34);
            s.label("Pattern for a payment you receive (player, then amount)", x, y + 68);
            s.label("Pattern for a payment you send", x, y + 102);
            s.text("Wheel stop: fireworks. Sold auction: Ender Dragon sound.", x, y + 164, s.dim());
            s.text("Open key: Options > Controls > Custom Gamble. Saves on close.", x, y + 176, s.dim());
        }
    }
}
