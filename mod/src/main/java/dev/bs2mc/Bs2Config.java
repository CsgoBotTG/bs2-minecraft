package dev.bs2mc;

import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The mod's settings file {@code config/bs2mc-common.toml} (created on first start; edit it with any text editor).
 * "Common" means every installation has its own copy: the client's and the server's are not synced.
 */
public final class Bs2Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> GAME_DIR = BUILDER
            .comment("Folder of your own BLACK SOULS II copy (the one with Game.exe and Data or Game.rgss3a).",
                    "Empty: the system property bs2mc.gameDir, the environment variable BS2_GAME_DIR,",
                    "or the folder 'blacksouls2' inside the Minecraft folder.",
                    "Windows example: gameDir = \"D:/Games/BLACK SOULS II\"")
            .define("gameDir", "");

    public static final ModConfigSpec.ConfigValue<String> RTP_DIR = BUILDER
            .comment("Optional: RPG Maker VX Ace RTP folder (with Graphics/Tilesets). Empty: <game folder>/RTP if it exists.")
            .define("rtpDir", "");

    public static final ModConfigSpec.ConfigValue<String> MAPS_DIR = BUILDER
            .comment("Folder with the map files (MapNNN.json) made by the extractor tools/export-map.mjs.",
                    "Empty: out/maps next to the game folder (when the game is the repository's gamedata),",
                    "else <game folder>/bs2mc-maps, else bs2mc/maps in the Minecraft folder.")
            .define("mapsDir", "");

    public static final ModConfigSpec.ConfigValue<String> DEATH_PENALTY = BUILDER
            .comment("Death in Wonderland: souls (the souls stay where you fell, as in the game), none (nothing lost),",
                    "hardcore (souls lost and no raising by an ally).")
            .define("deathPenalty", "souls");

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Bs2Config() {}

    public static Path gameDir() {
        String dir = SPEC.isLoaded() ? GAME_DIR.get() : "";
        if (dir.isBlank()) dir = System.getProperty("bs2mc.gameDir", "");
        if (dir.isBlank()) dir = System.getenv().getOrDefault("BS2_GAME_DIR", "");
        return dir.isBlank() ? FMLPaths.GAMEDIR.get().resolve("blacksouls2") : Path.of(dir.trim().replace("\"", ""));
    }

    public static Path rtpDir() {
        String dir = SPEC.isLoaded() ? RTP_DIR.get() : "";
        if (dir.isBlank()) dir = System.getenv().getOrDefault("BS2_RTP_DIR", "");
        return dir.isBlank() ? null : Path.of(dir.trim().replace("\"", ""));
    }

    /** souls | none | hardcore. */
    public static String deathPenalty() {
        String v = SPEC.isLoaded() ? DEATH_PENALTY.get().trim().toLowerCase(java.util.Locale.ROOT) : "souls";
        return v.equals("none") || v.equals("hardcore") ? v : "souls";
    }

    /** The map files' folder as set in the config, or null. */
    public static Path mapsDir() {
        String dir = SPEC.isLoaded() ? MAPS_DIR.get() : "";
        return dir.isBlank() ? null : Path.of(dir.trim().replace("\"", ""));
    }
}
