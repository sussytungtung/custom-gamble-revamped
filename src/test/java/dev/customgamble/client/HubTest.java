package dev.customgamble.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.customgamble.core.Auction;
import dev.customgamble.core.Blackjack;
import dev.customgamble.core.Raffle;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class HubTest {
    private static Hub hub(AtomicLong now) {
        Settings s = new Settings();
        s.fix();
        return new Hub(s, now::get, Runnable::run, new Random(7));
    }

    @Test void raffleThroughHubAndReel() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        h.raffle.setDuration(10);
        h.raffle.start();
        h.onTwitch("viewer_a", "!blur");
        h.onTwitch("viewer_b", "!blur");
        assertEquals(2, h.raffle.entryCount());
        assertEquals("entered", h.chat().get(0).tag());
        now.addAndGet(11_000);
        h.tick();
        assertTrue(h.reelSpinning());
        assertNull(h.reelWinner());
        int last = -1;
        now.addAndGet(h.settings.spinSeconds * 1000L + 10);
        assertFalse(h.reelSpinning());
        assertNotNull(h.reelWinner());
        assertEquals(h.reelWinner(), h.reelPool().get(h.reelIndex()));
    }

    @Test void payAndBlackjackFromGameChat() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        var cfg = Blackjack.buildConfig("Pixel_Pete_TV", "Pete_MC", "500K", "!hit", "!stand", 30, true, true);
        assertTrue(h.blackjack.open(cfg));
        h.onGameMessage("Pete_MC paid you $500K.");
        assertEquals(500_000L, h.received());
        assertTrue(h.blackjack.phase() == Blackjack.Phase.PLAYER || h.blackjack.phase() == Blackjack.Phase.DONE);
        if (h.blackjack.phase() == Blackjack.Phase.PLAYER) {
            h.onTwitch("some_viewer", "!stand");
            assertEquals(Blackjack.Phase.PLAYER, h.blackjack.phase());
            assertEquals("not the player", h.chat().get(h.chat().size() - 1).tag());
            h.onTwitch("pixel_pete_tv", "!stand");
            assertEquals(Blackjack.Phase.DEALER, h.blackjack.phase());
        }
        h.onGameMessage("You paid Pete_MC $1M");
        assertEquals(1_000_000L, h.sent());
        assertEquals(1, h.topPayers(5).size());
    }

    @Test void auctionBidsFromChat() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        h.auction.configure("Diamond", 100_000, 30);
        h.auction.start();
        h.onTwitch("a_one", "!bid 50K");
        assertNull(h.auction.leader());
        h.onTwitch("a_one", "!bid 100K");
        h.onTwitch("b_two", "!BID 200k");
        assertEquals("b_two", h.auction.leader().name());
        assertEquals(Auction.Phase.RUNNING, h.auction.phase());
        assertEquals(Raffle.Phase.IDLE, h.raffle.phase());
    }

    @Test void settingsFixAndHud() {
        Settings s = new Settings();
        s.hud.remove("net");
        s.theme = 99;
        s.fix();
        assertTrue(s.hud.containsKey("net"));
        assertEquals(Themes.ALL.length - 1, s.theme);
        Hub h = hub(new AtomicLong(0));
        assertEquals(2, h.hudLines("raffle").size());
        assertEquals("Session $0", h.hudLines("net").get(0));
        assertEquals("Blackjack", h.hudLines("blackjack").get(0));
        assertEquals(9, Themes.seasonIndexForMonth(12));
    }

    @Test void fireworksWhenWheelStops() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        java.util.List<Hub.Cue> cues = new java.util.ArrayList<>();
        h.onCue(cues::add);
        h.raffle.setDuration(10);
        h.raffle.start();
        h.onTwitch("a", "!blur");
        h.onTwitch("b", "!blur");
        now.addAndGet(11_000);
        h.tick();
        assertTrue(cues.isEmpty(), "no sound while it is still spinning");
        now.addAndGet(h.settings.spinSeconds * 1000L / 2);
        h.tick();
        assertTrue(cues.isEmpty());
        now.addAndGet(h.settings.spinSeconds * 1000L);
        h.tick();
        assertEquals(java.util.List.of(Hub.Cue.RAFFLE_WIN), cues);
        h.tick();
        assertEquals(1, cues.size(), "only once per spin");
        h.spinAgain();
        h.tick();
        now.addAndGet(h.settings.spinSeconds * 1000L + 10);
        h.tick();
        assertEquals(2, cues.size(), "again after another winner is picked");
    }

    @Test void noFireworksForEmptyRaffleAndRespectsSwitch() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        java.util.List<Hub.Cue> cues = new java.util.ArrayList<>();
        h.onCue(cues::add);
        h.raffle.setDuration(10);
        h.raffle.start();
        now.addAndGet(11_000);
        h.tick();
        now.addAndGet(20_000);
        h.tick();
        assertTrue(cues.isEmpty(), "no entries, no winner, no sound");

        h.resetRaffle();
        h.settings.soundOn = false;
        h.raffle.start();
        h.onTwitch("a", "!blur");
        now.addAndGet(11_000);
        h.tick();
        now.addAndGet(20_000);
        h.tick();
        assertTrue(cues.isEmpty(), "sounds switched off");
        h.testCue(Hub.Cue.AUCTION_SOLD);
        assertEquals(java.util.List.of(Hub.Cue.AUCTION_SOLD), cues, "test buttons still play");
    }

    @Test void dragonWhenAuctionSells() {
        AtomicLong now = new AtomicLong(0);
        Hub h = hub(now);
        java.util.List<Hub.Cue> cues = new java.util.ArrayList<>();
        h.onCue(cues::add);
        h.auction.configure("Gilded Blackstone", 250_000L, 5);
        h.auction.start();
        h.tick();
        h.auction.bid("viewer_a", 300_000L);
        now.addAndGet(2_000);
        h.tick();
        assertTrue(cues.isEmpty(), "still running");
        now.addAndGet(4_000);
        h.tick();
        assertEquals(java.util.List.of(Hub.Cue.AUCTION_SOLD), cues);
        h.tick();
        assertEquals(1, cues.size());

        // End now with a bid also counts; an auction nobody bid on stays quiet.
        h.auction.reset();
        h.auction.start();
        h.tick();
        h.auction.endNow();
        h.tick();
        assertEquals(1, cues.size(), "no bids, no dragon");
        h.auction.reset();
        h.auction.start();
        h.tick();
        h.auction.bid("viewer_b", 300_000L);
        h.auction.endNow();
        h.tick();
        assertEquals(2, cues.size());
    }
}
