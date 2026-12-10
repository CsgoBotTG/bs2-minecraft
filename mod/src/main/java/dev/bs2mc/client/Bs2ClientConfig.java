package dev.bs2mc.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * This player's own settings (config/bs2mc-client.toml): what one sees is one's own choice, whatever the others of
 * the party chose (CLAUDE.md 9.5).
 */
public final class Bs2ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HIDE_ADULT = BUILDER
            .comment("Do not show the adult scenes (as the game's option Hシーン表示しない): their pictures are not drawn and",
                    "their lines read \"...\". The story goes on the same for everyone; only what this player sees changes.")
            .define("hideAdultScenes", false);

    public static final ModConfigSpec.ConfigValue<String> TILE_DETAIL = BUILDER
            .comment("How sharp the maps' tiles are in the block atlas: full (16 px a block, as the game), half (8 px a block: a",
                    "quarter of the video memory and a much faster start), auto (full unless the voxelized maps' pictures pass 40 Mpx -",
                    "the whole game is ~63 Mpx: then half). Takes effect at the next start (or F3+T).")
            .define("tileDetail", "auto");

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Bs2ClientConfig() {}
}
