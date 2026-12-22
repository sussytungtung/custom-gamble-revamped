package dev.customgamble.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Draws the HUD items you turned on. Items that share a corner stack downwards. */
public final class GambleHud {
    private GambleHud() {}

    public static void render(GuiGraphicsExtractor g, Hub hub) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        Themes.Theme th = Themes.ALL[hub.settings.theme];
        int[] y = {4, 4, 4};
        for (Map.Entry<String, Settings.HudItem> e : hub.settings.hud.entrySet()) {
            Settings.HudItem item = e.getValue();
            if (!item.on) continue;
            List<String> lines = hub.hudLines(e.getKey());
            if (lines.isEmpty()) continue;
            int w = 0;
            for (String l : lines) w = Math.max(w, font.width(l));
            w += 10;
            int h = lines.size() * 10 + 6;
            int a = Math.max(0, Math.min(2, item.anchor));
            int x = a == 0 ? 4 : (a == 1 ? (screenW - w) / 2 : screenW - w - 4);
            int top = y[a];
            g.fill(x, top, x + w, top + h, 0xCC0A0B0E);
            int border = e.getKey().equals("raffle") ? th.accent() : th.edge();
            g.fill(x, top, x + w, top + 1, border);
            g.fill(x, top + h - 1, x + w, top + h, border);
            g.fill(x, top, x + 1, top + h, border);
            g.fill(x + w - 1, top, x + w, top + h, border);
            for (int i = 0; i < lines.size(); i++) {
                int color = (i == 0 && e.getKey().equals("raffle")) ? th.accent() : 0xFFEBE9E2;
                if (e.getKey().equals("net")) color = hub.net() >= 0 ? 0xFF4CC38A : 0xFFEF6B5C;
                g.text(font, Component.literal(lines.get(i)), x + 5, top + 4 + i * 10, color, true);
            }
            y[a] += h + 3;
        }
    }
}
