package dev.customgamble.client;

import dev.customgamble.core.PayParser;
import java.util.LinkedHashMap;
import java.util.Map;

/** Everything saved to config/customgamble.json. Plain fields so Gson can read and write it. */
public final class Settings {
    public static final class HudItem {
        public boolean on;
        public int anchor; // 0 top left, 1 top centre, 2 top right
        public HudItem() {}
        public HudItem(boolean on, int anchor) { this.on = on; this.anchor = anchor; }
    }

    public String channel = "";
    public boolean autoConnect = false;

    public String raffleWord = "!blur";
    public int raffleSeconds = 600;
    public int spinSeconds = 7;

    public String bjTwitch = "";
    public String bjIgn = "";
    public String bjBet = "500K";
    public String bjHit = "!hit";
    public String bjStand = "!stand";
    public int bjTurnSeconds = 30;
    public boolean bjWait = true;
    public boolean bjSoft17 = true;

    public String aucItem = "Gilded Blackstone";
    public String aucStart = "250K";
    public int aucSeconds = 60;
    public boolean aucMainHand = false;
    public String bidWord = "!bid";

    public String payIn = PayParser.DEFAULT_IN;
    public String payOut = PayParser.DEFAULT_OUT;

    public boolean soundOn = true;
    public int soundVolume = 100; // percent, 0 to 100

    public int theme = 0;
    public Map<String, HudItem> hud = defaultHud();

    public static Map<String, HudItem> defaultHud() {
        Map<String, HudItem> m = new LinkedHashMap<>();
        m.put("raffle", new HudItem(true, 1));
        m.put("net", new HudItem(true, 0));
        m.put("timer", new HudItem(false, 1));
        m.put("entries", new HudItem(false, 2));
        m.put("winner", new HudItem(false, 2));
        m.put("blackjack", new HudItem(false, 0));
        m.put("auction", new HudItem(false, 2));
        return m;
    }

    /** Fills anything missing after loading an older or hand-edited file. */
    public void fix() {
        if (hud == null) hud = defaultHud();
        defaultHud().forEach(hud::putIfAbsent);
        if (channel == null) channel = "";
        if (raffleWord == null) raffleWord = "!blur";
        if (payIn == null || payIn.isBlank()) payIn = PayParser.DEFAULT_IN;
        if (payOut == null || payOut.isBlank()) payOut = PayParser.DEFAULT_OUT;
        raffleSeconds = Math.max(10, raffleSeconds);
        spinSeconds = Math.max(3, Math.min(15, spinSeconds));
        soundVolume = Math.max(0, Math.min(100, soundVolume));
        theme = Math.max(0, Math.min(Themes.ALL.length - 1, theme));
    }
}
