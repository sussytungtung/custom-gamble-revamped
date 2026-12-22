package dev.customgamble.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Reads and writes config/customgamble.json. A broken file is moved aside instead of crashing the game. */
public final class SettingsStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SettingsStore() {}

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("customgamble.json"); }

    public static Settings load() {
        Path f = file();
        Settings s = null;
        try {
            if (Files.exists(f)) s = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Settings.class);
        } catch (Exception e) {
            try { Files.move(f, f.resolveSibling("customgamble.broken.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException ignored) { }
        }
        if (s == null) s = new Settings();
        s.fix();
        return s;
    }

    public static void save(Settings s) {
        try {
            Files.writeString(file(), GSON.toJson(s), StandardCharsets.UTF_8);
        } catch (IOException ignored) { }
    }
}
