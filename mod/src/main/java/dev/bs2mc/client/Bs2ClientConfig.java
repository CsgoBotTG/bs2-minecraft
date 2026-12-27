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
            .comment("Map tiles in the block atlas: full (16 px a block), half (8 px a block), or auto.",
                    "Auto switches to half above 40 million source pixels across all installed .vox maps.",
                    "Atlas size also depends on other textures and packing. Restart or reload resources with F3+T.")
            .define("tileDetail", "auto");

    static final ModConfigSpec.BooleanValue NIGHT_SKY = BUILDER
            .comment("Moonlight and drifting clouds above streets and outdoor regions.").define("nightSky", true);
    static final ModConfigSpec.BooleanValue LANTERNS = BUILDER
            .comment("Lantern pools, soft shadows and warm halos.").define("lanternLighting", true);
    static final ModConfigSpec.BooleanValue ROOMS = BUILDER
            .comment("Ceilings and lighting in selected interiors.").define("roomCeilings", true);
    static final ModConfigSpec.BooleanValue AIR = BUILDER
            .comment("Ambient particles only, independent of story and combat effects.").define("ambientParticles", true);
    static final ModConfigSpec.BooleanValue MAP_PANORAMAS = BUILDER
            .comment("Use original panoramas from the local game and RTP.").define("mapPanoramas", true);
    static final ModConfigSpec.BooleanValue REGION_LIGHT = BUILDER
            .comment("Bake outdoor light, scenery shadows and shading at wall junctions.").define("regionLight", true);
    static final ModConfigSpec.BooleanValue REGIONS = BUILDER
            .comment("Show distant scenery and haze in outdoor regions.").define("regionScenery", true);
    static final ModConfigSpec.BooleanValue DISTANT_ROOFS = BUILDER
            .comment("Draw distant rooftop silhouettes outside Lutwidge streets.").define("distantRoofs", true);
    static final ModConfigSpec.BooleanValue TORCH_GLOW = BUILDER
            .comment("Warm glow on the Library wall behind the progress torches.").define("torchGlow", true);
    static final ModConfigSpec.BooleanValue COTTAGE_WOODS = BUILDER
            .comment("Draw the forest beyond the witch’s house and its ruins.").define("cottageWoods", true);
    static final ModConfigSpec.BooleanValue WARD_LIGHT = BUILDER
            .comment("Bake light and shade from the hospital ceiling fixtures.").define("wardLight", true);
    static final ModConfigSpec.BooleanValue PARK_MIST = BUILDER
            .comment("Add depth haze in the park. Story effects remain active.").define("parkMist", true);

    static final ModConfigSpec.IntValue MENU_SCALE = BUILDER.defineInRange("menuScale", 100, 70, 140);

    record HudSetting(ModConfigSpec.IntValue x, ModConfigSpec.IntValue y, ModConfigSpec.IntValue scale) {}

    static final java.util.List<HudSetting> HUD = java.util.stream.Stream.of("health", "hotbar", "status", "ring", "art", "warning")
            .map(key -> new HudSetting(BUILDER.defineInRange("hud." + key + ".x", 0, -1000, 1000),
                    BUILDER.defineInRange("hud." + key + ".y", 0, -1000, 1000),
                    BUILDER.defineInRange("hud." + key + ".scale", 100, 70, 140))).toList();

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Bs2ClientConfig() {}
}
