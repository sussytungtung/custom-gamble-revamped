package dev.customgamble.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.security.SecureRandom;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class CustomGambleClient implements ClientModInitializer {
    public static final String ID = "customgamble";
    private static Hub hub;

    @Override
    public void onInitializeClient() {
        Settings settings = SettingsStore.load();
        Minecraft mc = Minecraft.getInstance();
        hub = new Hub(settings, System::currentTimeMillis, mc::execute, new SecureRandom());
        hub.setSaver(() -> SettingsStore.save(settings));
        Sfx sfx = new Sfx(settings);
        hub.onCue(sfx::play);

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        KeyMapping openKey = new KeyMapping("key." + ID + ".open", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, category);
        KeyMappingHelper.registerKeyMapping(openKey);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            hub.tick();
            sfx.tick();
            while (openKey.consumeClick()) client.gui.setScreen(new GambleScreen(hub));
        });

        // Game chat: /pay messages to and from you.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) hub.onGameMessage(message.getString());
        });

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(ID, "hud"),
                (graphics, deltaTracker) -> GambleHud.render(graphics, hub));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (settings.autoConnect && !hub.isConnected() && !settings.channel.isBlank()) hub.connect();
        });
    }
}
