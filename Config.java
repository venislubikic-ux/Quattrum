package com.quattrum;

import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public boolean particleLimit = true;
    public int particlesPerTick = 250;
    public int particleDistance = 48;
    public boolean itemPiles = true;
    public int itemsPerBlock = 8;
    public boolean distantMobs = true;
    public int mobDetailDistance = 24;
    public boolean smartMode = true;
    public int targetFps = 45;
    public boolean afkMode = true;
    public int afkMinutes = 3;
    public int afkFps = 15;
    public int unfocusedFps = 10;

    public static Config INSTANCE = new Config();

    public static void load() {
        var gson = new GsonBuilder().setPrettyPrinting().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("quattrum.json");
        try {
            if (Files.exists(file)) {
                Config read = gson.fromJson(Files.readString(file), Config.class);
                if (read != null) INSTANCE = read;
            }
            Files.writeString(file, gson.toJson(INSTANCE));
        } catch (Exception e) {
            System.err.println("[Quattrum] config error: " + e);
        }
    }
}
