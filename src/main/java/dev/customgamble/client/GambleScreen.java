package dev.customgamble.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The mod window. All the Minecraft GUI calls live in this file (and GambleHud), so if Mojang renames something
 * in a new version this is the place to fix. The tabs in Tabs.java only call the helpers below.
 */
public final class GambleScreen extends Screen {
    public interface Tab {
        String title();
        void build(GambleScreen s);
        void draw(GambleScreen s);
    }

    public static final int INK = 0xFFEBE9E2, GOOD = 0xFF4CC38A, BAD = 0xFFEF6B5C;

    public final Hub hub;
    private final Tab[] tabs = Tabs.all(this);
    private final List<Dyn> dyn = new ArrayList<>();
    private GuiGraphicsExtractor g;
    private int wx, wy, ww, wh;

    private record Dyn(Button button, Supplier<String> label, BooleanSupplier enabled) {}

    public GambleScreen(Hub hub) {
        super(Component.literal("Custom Gamble"));
        this.hub = hub;
    }

    // ---- layout
    public int cx() { return wx + 8; }
    public int cy() { return wy + 34; }
    public int cw() { return ww - 16; }
    public int ch() { return wh - 58; }
    public int colW() { return (cw() - 8) / 2; }
    public int leftX() { return cx(); }
    public int rightX() { return cx() + colW() + 8; }
    public int accent() { return Themes.ALL[hub.settings.theme].accent(); }
    public int edge() { return Themes.ALL[hub.settings.theme].edge(); }
    public int dim() { return Themes.ALL[hub.settings.theme].dim(); }

    // ---- widgets
    public Button button(int x, int y, int w, Supplier<String> label, BooleanSupplier enabled, Runnable onPress) {
        Button b = Button.builder(Component.literal(label.get()), btn -> onPress.run()).bounds(x, y, w, 20).build();
        addRenderableWidget(b);
        dyn.add(new Dyn(b, label, enabled));
        return b;
    }

    public Button button(int x, int y, int w, String label, Runnable onPress) {
        return button(x, y, w, () -> label, () -> true, onPress);
    }

    public EditBox edit(int x, int y, int w, String value, int maxLength, Consumer<String> onChange) {
        EditBox e = new EditBox(this.font, x, y, w, 18, Component.empty());
        e.setMaxLength(maxLength);
        e.setValue(value == null ? "" : value);
        e.setResponder(onChange);
        addRenderableWidget(e);
        return e;
    }

    // ---- drawing (only valid inside Tab.draw)
    public void text(String s, int x, int y, int color) { g.text(this.font, Component.literal(s), x, y, color, true); }
    public int textWidth(String s) { return this.font.width(s); }
    public void rect(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }
    public void outline(int x, int y, int w, int h, int color) {
        rect(x, y, w, 1, color); rect(x, y + h - 1, w, 1, color); rect(x, y, 1, h, color); rect(x + w - 1, y, 1, h, color);
    }
    public String fit(String s, int maxW) {
        if (this.font.width(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && this.font.width(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
    public void label(String s, int x, int y) { text(s, x, y, dim()); }

    /** A small face for a name. Each of the 64 pixels is drawn as a square of the given size. */
    public void head(String name, int x, int y, int px) {
        int[] p = dev.customgamble.core.PixelHead.pixels(name);
        for (int j = 0; j < 8; j++) for (int i = 0; i < 8; i++) rect(x + i * px, y + j * px, px, px, p[j * 8 + i]);
        outline(x - 1, y - 1, 8 * px + 2, 8 * px + 2, 0xFF000000);
    }

    // ---- misc helpers for tabs
    public void copy(String s) { Minecraft.getInstance().keyboardHandler.setClipboard(s); hub.say("Copied " + s); }

    /** Name of the item in your main hand, or null when it is empty. */
    public String mainHandName() {
        var p = Minecraft.getInstance().player;
        if (p == null || p.getMainHandItem().isEmpty()) return null;
        return p.getMainHandItem().getHoverName().getString();
    }

    /** Rebuilds the widgets after a setting changed. */
    public void rebuild() { rebuildWidgets(); }

    public static int num(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return fallback; }
    }

    // ---- screen
    @Override
    protected void init() {
        dyn.clear();
        ww = Math.min(this.width - 12, 440);
        wh = Math.min(this.height - 12, 250);
        wx = (this.width - ww) / 2;
        wy = (this.height - wh) / 2;
        int tabW = (ww - 16) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            String title = fit(tabs[i].title(), tabW - 10);
            Button b = Button.builder(Component.literal(title), btn -> { hub.tab = idx; rebuildWidgets(); })
                    .bounds(wx + 8 + i * tabW, wy + 8, tabW - 2, 20).build();
            b.active = i != hub.tab;
            addRenderableWidget(b);
        }
        tabs[hub.tab].build(this);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        this.g = graphics;
        for (Dyn d : dyn) {
            d.button().setMessage(Component.literal(d.label().get()));
            d.button().active = d.enabled().getAsBoolean();
        }
        rect(wx, wy, ww, wh, 0xE6101319);
        super.extractRenderState(graphics);
        outline(wx - 1, wy - 1, ww + 2, wh + 2, edge());
        tabs[hub.tab].draw(this);
        String status = "Twitch: " + hub.twitchStatus();
        text(fit(status, ww / 2), wx + 8, wy + wh - 12, hub.isConnected() ? 0xFFB794FF : dim());
        String toast = hub.toast();
        if (!toast.isEmpty()) text(fit(toast, ww / 2 - 8), wx + ww - 8 - Math.min(textWidth(toast), ww / 2 - 8), wy + wh - 12, accent());
        this.g = null;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        hub.save();
        super.removed();
    }
}
