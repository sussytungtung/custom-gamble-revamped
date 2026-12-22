package dev.customgamble.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.customgamble.core.Blackjack.ChatResult;
import dev.customgamble.core.Blackjack.Outcome;
import dev.customgamble.core.Blackjack.Phase;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CoreTest {
    private static List<Card> hand(String... ranks) {
        return java.util.Arrays.stream(ranks).map(r -> {
            for (Card.Rank k : Card.Rank.values()) if (k.label.equals(r)) return new Card(k, Card.Suit.SPADES);
            throw new IllegalArgumentException(r);
        }).toList();
    }

    @Test void money() {
        assertEquals(500_000L, Money.parse("500K"));
        assertEquals(1_500_000L, Money.parse("$1.5m"));
        assertEquals(2_000_000_000L, Money.parse("2B"));
        assertNull(Money.parse("lots"));
        assertEquals("$1.25M", Money.format(1_250_000));
        assertEquals("1.25M", Money.command(1_250_000));
        assertEquals("-$500K", Money.format(-500_000));
        assertEquals("10:00", Money.clock(600));
    }

    @Test void handValues() {
        assertEquals(21, Hands.value(hand("A", "K")).total());
        assertEquals(21, Hands.value(hand("A", "A", "9")).total());
        assertTrue(Hands.value(hand("A", "6")).soft());
        assertFalse(Hands.value(hand("A", "6", "10")).soft());
        assertEquals(25, Hands.value(hand("K", "Q", "5")).total());
        assertTrue(Hands.isBlackjack(hand("A", "10")));
        assertFalse(Hands.isBlackjack(hand("5", "6", "10")));
    }

    @Test void dealerRules() {
        assertTrue(Hands.dealerShouldHit(hand("A", "6"), true));
        assertFalse(Hands.dealerShouldHit(hand("A", "6"), false));
        assertTrue(Hands.dealerShouldHit(hand("10", "6"), true));
        assertFalse(Hands.dealerShouldHit(hand("10", "7"), true));
    }

    @Test void outcomesAndPayouts() {
        assertEquals(Outcome.BUST, Blackjack.outcome(hand("10", "10", "5"), hand("10", "7")));
        assertEquals(Outcome.PUSH, Blackjack.outcome(hand("A", "K"), hand("A", "Q")));
        assertEquals(Outcome.BLACKJACK, Blackjack.outcome(hand("A", "K"), hand("10", "9")));
        assertEquals(Outcome.LOSE, Blackjack.outcome(hand("7", "7", "7"), hand("A", "K")));
        assertEquals(Outcome.WIN, Blackjack.outcome(hand("10", "9"), hand("10", "6", "9")));
        assertEquals(Outcome.PUSH, Blackjack.outcome(hand("10", "8"), hand("10", "8")));
        assertEquals(Outcome.LOSE, Blackjack.outcome(hand("10", "7"), hand("10", "8")));
        assertEquals(2500L, Blackjack.payout(1000, Outcome.BLACKJACK));
        assertEquals(2000L, Blackjack.payout(1000, Outcome.WIN));
        assertEquals(1000L, Blackjack.payout(1000, Outcome.PUSH));
        assertEquals(0L, Blackjack.payout(1000, Outcome.BUST));
    }

    @Test void validation() {
        assertNull(Blackjack.validate("pixel_pete", "", "500K", "!hit", "!stand"));
        assertNotNull(Blackjack.validate("a", "", "500K", "!hit", "!stand"));
        assertNotNull(Blackjack.validate("pixel_pete", "x", "500K", "!hit", "!stand"));
        assertNotNull(Blackjack.validate("pixel_pete", "", "lots", "!hit", "!stand"));
        assertNotNull(Blackjack.validate("pixel_pete", "", "500K", "!hit", "!HIT"));
    }

    /** Plays a whole round through chat: only the Twitch name in the player slot can act. */
    @Test void roundThroughChat() {
        for (int seed = 0; seed < 200; seed++) {
            AtomicLong now = new AtomicLong(1000);
            Blackjack bj = new Blackjack(now::get, new Random(seed));
            var cfg = Blackjack.buildConfig("Pixel_Pete_TV", "Pete_MC", "500K", "!hit", "!stand", 30, true, true);
            assertTrue(bj.open(cfg));
            assertEquals(Phase.BET, bj.phase());
            assertEquals(ChatResult.IGNORED, bj.onChat("Pixel_Pete_TV", "!hit"));
            assertFalse(bj.paymentReceived("Somebody", 500_000));
            assertFalse(bj.paymentReceived("Pete_MC", 100_000));
            assertTrue(bj.paymentReceived("pete_mc", 500_000));
            if (bj.phase() == Phase.PLAYER) {
                assertEquals(ChatResult.NOT_THE_PLAYER, bj.onChat("some_viewer", "!hit"));
                assertEquals(2, bj.playerCards().size());
                assertEquals(ChatResult.STAND, bj.onChat("@pixel_pete_tv", "!STAND now"));
                assertEquals(Phase.DEALER, bj.phase());
                for (int i = 0; i < 20 && bj.phase() == Phase.DEALER; i++) { now.addAndGet(1000); bj.tick(); }
            }
            assertEquals(Phase.DONE, bj.phase());
            assertFalse(bj.holeHidden());
            assertEquals(1, bj.history().size());
            var r = bj.history().get(0);
            assertEquals(Blackjack.payout(500_000, r.outcome()), r.payout());
            assertEquals(500_000 - r.payout(), bj.dealerNet());
        }
    }

    @Test void turnTimerAutoStands() {
        AtomicLong now = new AtomicLong(0);
        Blackjack bj = new Blackjack(now::get, new Random(3));
        bj.open(Blackjack.buildConfig("viewer_one", "", "1M", "!hit", "!stand", 10, false, true));
        if (bj.phase() == Phase.PLAYER) {
            now.addAndGet(10_500);
            bj.tick();
            assertEquals(Phase.DEALER, bj.phase());
        }
        assertFalse(bj.paidRound());
    }

    @Test void raffle() {
        AtomicLong now = new AtomicLong(0);
        Raffle r = new Raffle(now::get);
        r.setWord("!blur");
        r.setDuration(60);
        assertEquals(Raffle.Tag.CLOSED, r.onChat("a_user", "!blur"));
        r.start();
        assertEquals(Raffle.Tag.ENTERED, r.onChat("Pixel_Pete", "!BLUR"));
        assertEquals(Raffle.Tag.ALREADY_IN, r.onChat("pixel_pete", "!blur"));
        assertEquals(Raffle.Tag.NONE, r.onChat("x_user", "hello"));
        assertEquals(1, r.entryCount());
        assertEquals(60, r.remaining());
        now.addAndGet(61_000);
        assertTrue(r.tick());
        assertFalse(r.tick());
        assertEquals("Pixel_Pete", r.draw(new Random(1)));
        assertEquals(Raffle.Phase.DONE, r.phase());
    }

    @Test void raffleTimer() {
        AtomicLong now = new AtomicLong(0);
        Raffle r = new Raffle(now::get);
        r.setDuration(600);
        r.adjustMinutes(1);
        assertEquals(660, r.remaining());
        r.start();
        now.addAndGet(100_000);
        assertEquals(560, r.remaining());
        r.pauseOrResume();
        now.addAndGet(50_000);
        assertEquals(560, r.remaining());
        r.pauseOrResume();
        now.addAndGet(60_000);
        assertEquals(500, r.remaining());
    }

    @Test void raffleNoEntries() {
        AtomicLong now = new AtomicLong(0);
        Raffle r = new Raffle(now::get);
        r.setDuration(10);
        r.start();
        now.addAndGet(11_000);
        assertTrue(r.tick());
        assertNull(r.draw(new Random(1)));
    }

    @Test void auction() {
        AtomicLong now = new AtomicLong(0);
        Auction a = new Auction(now::get);
        a.configure("Gilded Blackstone", 250_000, 60);
        assertFalse(a.bid("x_one", 300_000).accepted());
        a.start();
        assertFalse(a.bid("x_one", 100_000).accepted());
        assertTrue(a.bid("x_one", 250_000).newLeader());
        assertEquals(262_500L, a.minimumBid());
        assertFalse(a.bid("y_two", 260_000).accepted());
        assertFalse(a.bid("x_one", 262_500).newLeader());
        assertTrue(a.bid("y_two", 280_000).newLeader());
        assertEquals("y_two", a.leader().name());
        now.addAndGet(61_000);
        assertTrue(a.tick());
        assertEquals(Auction.Phase.ENDED, a.phase());
        assertFalse(a.bid("z_three", 999_999_999).accepted());
    }

    @Test void payParser() {
        PayParser p = new PayParser(PayParser.DEFAULT_IN, PayParser.DEFAULT_OUT);
        var in = p.parse("Pete_MC paid you $500K.");
        assertTrue(in.toYou());
        assertEquals("Pete_MC", in.player());
        assertEquals(500_000L, in.amount());
        var out = p.parse("You paid Pete_MC $1.25M");
        assertFalse(out.toYou());
        assertEquals(1_250_000L, out.amount());
        assertNull(p.parse("<Pete_MC> hello"));
        assertNotNull(new PayParser("(", "(").parse("You paid Bob_ $5"));
    }

    @Test void twitchLines() {
        var p = TwitchChat.parse("@badge-info=;display-name=Pixel_Pete;color=#FF0000 :pixel_pete!pixel_pete@pixel_pete.tmi.twitch.tv PRIVMSG #streamer :!hit please");
        assertEquals("Pixel_Pete", p.user());
        assertEquals("!hit please", p.message());
        var q = TwitchChat.parse(":bob!bob@bob.tmi.twitch.tv PRIVMSG #streamer :!blur");
        assertEquals("bob", q.user());
        var act = TwitchChat.parse(":bob!bob@bob.tmi.twitch.tv PRIVMSG #streamer :\u0001ACTION waves\u0001");
        assertEquals("waves", act.message());
        assertNull(TwitchChat.parse("PING :tmi.twitch.tv"));
        assertNull(TwitchChat.parse(":tmi.twitch.tv 001 justinfan1 :Welcome, GLHF!"));
        assertTrue(TwitchChat.validChannel("yourchannel"));
        assertFalse(TwitchChat.validChannel("a b"));
    }

    @Test void pixelHeads() {
        int[] a = PixelHead.pixels("Pixel_Pete"), b = PixelHead.pixels("pixel_pete"), c = PixelHead.pixels("Other_Name_9");
        assertEquals(64, a.length);
        assertTrue(java.util.Arrays.equals(a, b));
        assertFalse(java.util.Arrays.equals(a, c));
        for (int px : a) assertEquals(0xFF000000, px & 0xFF000000);
    }
}
