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

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Bs2ClientConfig() {}
}
