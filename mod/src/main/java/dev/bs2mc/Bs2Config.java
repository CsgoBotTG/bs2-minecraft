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
}
