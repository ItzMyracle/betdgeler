package dev.betledger;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    public boolean tracking = false;
    public boolean hud = false;
    public boolean hudPercent = false;
    public boolean streakAlert = false;
    public int streakN = 5;
    public boolean confirmPay = false;
    public long confirmAbove = 1_000_000L;
    public double rakePct = 5.0;
    public int accent = 0x3DDCC4;
    public float opacity = 0.85f;

    private static Config inst = new Config();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("betledger.json"); }

    public static Config get() { return inst; }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Config c = GSON.fromJson(Files.readString(p), Config.class);
                if (c != null) inst = c;
            }
        } catch (Exception e) { System.err.println("[BetLedger] config load failed: " + e); }
    }

    public static void save() {
        try { Files.writeString(path(), GSON.toJson(inst)); }
        catch (Exception e) { System.err.println("[BetLedger] config save failed: " + e); }
    }
}
