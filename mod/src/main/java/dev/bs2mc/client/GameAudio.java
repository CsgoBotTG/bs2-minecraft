package dev.bs2mc.client;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.net.AudioPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The game's music and sounds, played from the player's own copy of the game (Audio/BGM, BGS, ME, SE - the RTP's too):
 * a resource pack that hands Minecraft's sound engine the game's .ogg files where they lie (nothing copied, the
 * archive Game.rgss3a works too), and the player that the server's {@link AudioPayload}s drive - as RPG Maker plays
 * them: one music and one background sound at a time, each looping, the same one asked again going on undisturbed.
 * While the game's music plays, Minecraft's own is kept quiet.
 */
public final class GameAudio {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    /** The namespace of the pack's sounds: {@code bs2mc_audio:<kind>/<the file's name, hex of its UTF-8>}. */
    static final String NS = "bs2mc_audio";
    private static final int FORMAT = 84;

    private static Track bgm, bgs;
    private static final Set<String> missing = new HashSet<>();

    private GameAudio() {}

    /** Hooked up from Bs2McClient: the pack, the payloads, the tick that keeps Minecraft's music quiet. */
    public static void register() {
        AudioPayload.receiver = p -> Minecraft.getInstance().execute(() -> play(p));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> stopAll());
    }

    /** The pack finder (client resources). */
    public static void load(Consumer<Pack> out) {
        if (Bs2Game.files() == null) return;
        PackLocationInfo info = new PackLocationInfo("bs2mc_game_audio", Component.literal("BLACK SOULS II music and sounds"), PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return new AudioPack(location);
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return new AudioPack(location);
            }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) out.accept(pack);
    }

    // ---- playing ---------------------------------------------------------------------------------------------------

    private static void play(AudioPayload p) {
        SoundManager sm = Minecraft.getInstance().getSoundManager();
        String kind = p.kind();
        float volume = Math.clamp(p.volume() / 100.0F, 0.0F, 1.0F), pitch = Math.clamp(p.pitch() / 100.0F, 0.5F, 2.0F);
        switch (kind) {
            case "bgm", "bgs" -> {
                Track now = kind.equals("bgm") ? bgm : bgs;
                if (p.name().isEmpty()) {                               // stop, or fade out over p.fade() seconds
                    if (now != null) now.fadeOut(p.fade() * 20);
                    return;
                }
                if (now != null && !now.isStopped() && now.name.equals(p.name()) && sm.isActive(now)) {
                    now.setVolume(volume);                               // the same music: it goes on
                    return;
                }
                if (now != null) now.fadeOut(0);
                if (!exists(kind, p.name())) return;
                Track t = new Track(kind, p.name(), kind.equals("bgm") ? SoundSource.MUSIC : SoundSource.AMBIENT, volume, pitch, true);
                if (kind.equals("bgm")) bgm = t; else bgs = t;
                sm.play(t);
            }
            default -> {                                                 // me, se: once
                if (p.name().isEmpty() || !exists(kind, p.name())) return;
                sm.play(new Track(kind, p.name(), kind.equals("me") ? SoundSource.MUSIC : SoundSource.NEUTRAL, volume, pitch, false));
            }
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (bgm != null && !bgm.isStopped()) mc.getMusicManager().stopPlaying();   // (the game's music, not Minecraft's)
    }

    private static void stopAll() {
        if (bgm != null) bgm.fadeOut(0);
        if (bgs != null) bgs.fadeOut(0);
        bgm = bgs = null;
    }

    private static boolean exists(String kind, String name) {
        GameFiles files = Bs2Game.files();
        if (files != null && files.find("Audio/" + folder(kind), name, ".ogg") != null) return true;
        if (missing.add(kind + "/" + name)) LOGGER.warn("BS2 audio: no Audio/{}/{}.ogg in the game (other formats are not played)", folder(kind), name);
        return false;
    }

    private static String folder(String kind) {
        return kind.toUpperCase(Locale.ROOT);
    }

    /** (development: DevShot checks the pack serves a sound) */
    public static Identifier idForCheck(String kind, String name) {
        return id(kind, name);
    }

    static Identifier id(String kind, String name) {
        return Identifier.fromNamespaceAndPath(NS, kind + "/" + HexFormat.of().formatHex(name.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
    }

    /** One playing sound of the game's: its own Sound (no sounds.json needed), looping or not, fading out when asked. */
    static final class Track extends AbstractSoundInstance implements TickableSoundInstance {
        final String name;
        private final boolean stream;
        private boolean stopped;
        private int fadeTicks, fadeLeft;
        private float full;

        Track(String kind, String name, SoundSource source, float volume, float pitch, boolean loop) {
            super(id(kind, name), source, RandomSource.create());
            this.name = name;
            this.volume = this.full = volume;
            this.pitch = pitch;
            this.looping = loop;
            this.relative = true;                         // (not in the world: at the listener)
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.stream = loop || kind.equals("me");
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager soundManager) {
            this.sound = new Sound(identifier, r -> 1.0F, r -> 1.0F, 1, Sound.Type.FILE, stream, false, 16);
            WeighedSoundEvents events = new WeighedSoundEvents(identifier, null);
            events.addSound(this.sound);
            return events;
        }

        void setVolume(float v) {
            if (fadeLeft == 0) this.volume = this.full = v;
        }

        void fadeOut(int ticks) {
            if (ticks <= 0) {
                stopped = true;
                looping = false;
                Minecraft.getInstance().getSoundManager().stop(this);
                return;
            }
            fadeTicks = fadeLeft = ticks;
        }

        @Override
        public boolean isStopped() {
            return stopped;
        }

        @Override
        public void tick() {
            if (fadeLeft <= 0) return;
            fadeLeft--;
            volume = full * fadeLeft / (float) fadeTicks;
            if (fadeLeft == 0) {
                stopped = true;
                looping = false;
            }
        }
    }

    /** The pack: {@code assets/bs2mc_audio/sounds/<kind>/<hex name>.ogg} read from the game when asked for. */
    static final class AudioPack extends AbstractPackResources {
        AudioPack(PackLocationInfo location) {
            super(location);
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            if (path.length == 1 && path[0].equals(PACK_META)) {
                byte[] meta = ("{\"pack\":{\"description\":\"BLACK SOULS II music and sounds from your copy of the game\","
                        + "\"min_format\":[" + FORMAT + ",0],\"max_format\":[" + FORMAT + ",0]}}").getBytes(StandardCharsets.UTF_8);
                return () -> new ByteArrayInputStream(meta);
            }
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
            if (type != PackType.CLIENT_RESOURCES || !location.getNamespace().equals(NS)) return null;
            String p = location.getPath();                                  // sounds/<kind>/<hex>.ogg
            if (!p.startsWith("sounds/") || !p.endsWith(".ogg")) return null;
            String[] parts = p.substring(7, p.length() - 4).split("/");
            if (parts.length != 2) return null;
            String name;
            try {
                name = new String(HexFormat.of().parseHex(parts[1]), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                return null;
            }
            GameFiles files = Bs2Game.files();
            String file = files == null ? null : files.find("Audio/" + folder(parts[0]), name, ".ogg");
            if (file == null) return null;
            return () -> {
                byte[] b = files.read(file);
                if (b == null) throw new java.io.FileNotFoundException(file);
                return new ByteArrayInputStream(b);
            };
        }

        @Override
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {}

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.CLIENT_RESOURCES ? Set.of(NS) : Set.of();
        }

        @Override
        public void close() {}
    }
}
