package dev.bs2mc.client;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.diagnostics.PerformanceLog;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.client.event.sound.SoundEvent.SoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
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
    private static AudioPayload requestedMusic, requestedAmbient;
    private static volatile boolean engineReloaded;
    private static final Set<Track> effects = new HashSet<>();
    private static final Set<String> missing = new HashSet<>();
    private static final Set<String> played = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private GameAudio() {}

    /** Hooked up from Bs2McClient: the pack, the payloads, the tick that keeps Minecraft's music quiet. */
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((SoundEngineLoadEvent e) -> engineReloaded = true);
        AudioPayload.receiver = p -> Minecraft.getInstance().execute(() -> play(p));
        NeoForge.EVENT_BUS.addListener((PlaySoundSourceEvent e) -> started(e));
        NeoForge.EVENT_BUS.addListener((PlayStreamingSourceEvent e) -> started(e));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> stopAll());
        // in Wonderland: no Minecraft music at all (the game's own plays there)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.SelectMusicEvent e) -> {
            var mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND) e.setMusic(null);
        });
    }

    /** The pack finder (client resources). */
    public static void load(Consumer<Pack> out) {
        GameFiles files = Bs2Game.files();
        if (files == null) return;
        PackLocationInfo info = new PackLocationInfo("bs2mc_game_audio", Component.translatable("pack.bs2mc.audio"), PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return new AudioPack(location, files);
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return new AudioPack(location, files);
            }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) out.accept(pack);
    }

    // ---- playing ---------------------------------------------------------------------------------------------------

    // Called on the sound thread, after decoding and channel.play(). A successful file lookup is not playback.
    private static void started(SoundSourceEvent event) {
        if (!(event.getSound() instanceof Track t)) return;
        String file = "Audio/" + folder(t.kind) + "/" + t.name;
        if (event.getChannel().playing() && played.add(file))
            LOGGER.info("BS2 audio: playing {} on {} (volume {}, pitch {})", file, t.getSource(), t.getVolume(), t.getPitch());
    }

    private static void play(AudioPayload p) {
        SoundManager sm = Minecraft.getInstance().getSoundManager();
        String kind = p.kind();
        float volume = Math.clamp(p.volume() / 100.0F, 0.0F, 1.0F), pitch = Math.clamp(p.pitch() / 100.0F, 0.5F, 2.0F);
        switch (kind) {
            case "ward_exit" -> effects.removeIf(track -> {
                if (!track.name.startsWith("幻聴")) return false;
                track.fadeOut(0);
                return true;
            });
            case "bgm", "bgs" -> {
                AudioPayload request = p.name().isEmpty() ? null : p;
                if (kind.equals("bgm")) requestedMusic = request;
                else requestedAmbient = request;
                Track now = kind.equals("bgm") ? bgm : bgs;
                if (p.name().isEmpty()) {                               // stop, or fade out over p.fade() seconds
                    if (now != null) now.fadeOut(p.fade() * 20);
                    return;
                }
                if (now != null && !now.isStopped() && now.name.equals(p.name()) && sm.isActive(now)) {
                    now.resume(volume, pitch);
                    return;
                }
                if (now != null) now.fadeOut(0);
                if (!exists(kind, p.name())) return;
                Track t = new Track(kind, p.name(), kind.equals("bgm") ? SoundSource.MUSIC : SoundSource.AMBIENT, volume, pitch, true);
                if (kind.equals("bgm")) bgm = t; else bgs = t;
                sm.play(t);
            }
            default -> {                                                 // me, se: once
                if (p.name().isEmpty()) {
                    if (kind.equals("se")) stopEffects();
                    return;
                }
                if (!exists(kind, p.name())) return;
                Track track = new Track(kind, p.name(), kind.equals("me") ? SoundSource.MUSIC : SoundSource.NEUTRAL, volume, pitch, false);
                sm.play(track);
                if (kind.equals("se")) effects.add(track);
            }
        }
    }

    private static boolean musicGainReset;

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        // F3+T and device changes discard even map tracks requested only once. Never replay
        // a stopped/fading loop, an ME or a one-shot effect.
        if (engineReloaded) {
            engineReloaded = false;
            musicGainReset = false;
            if (mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND) {
                if (requestedMusic != null) play(requestedMusic);
                if (requestedAmbient != null) play(requestedAmbient);
            }
        }
        effects.removeIf(track -> !mc.getSoundManager().isActive(track));
        if (bgm != null && !bgm.isStopped()) {
            mc.getMusicManager().stopPlaying();                      // (the game's music, not Minecraft's)
            // Minecraft's music fades the whole music category in from silence (MusicManager.fadePlaying): stopped
            // halfway, it left that category nearly mute - and the game's music with it
            if (!musicGainReset) { mc.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, 1.0F); musicGainReset = true; }
        } else musicGainReset = false;
    }

    /** Stop only our SE instances. Minecraft and other mods share the NEUTRAL category. */
    private static void stopEffects() {
        for (Track effect : effects) effect.fadeOut(0);
        effects.clear();
    }

    private static void stopAll() {
        stopEffects();
        if (bgm != null) bgm.fadeOut(0);
        if (bgs != null) bgs.fadeOut(0);
        bgm = bgs = null;
        requestedMusic = requestedAmbient = null;
    }

    private static boolean exists(String kind, String name) {
        GameFiles files = Bs2Game.files();
        String ogg = files == null ? null : files.find("Audio/" + folder(kind), name, ".ogg");
        String wav = ogg == null ? wavOf(kind, name) : null;
        if (ogg != null || wav != null) return true;
        if (missing.add(kind + "/" + name)) {
            String other = files == null ? null : files.find("Audio/" + folder(kind), name, ".mp3", ".m4a", ".mid", ".midi");
            PerformanceLog.resourceIssue(other == null ? "missing_audio" : "unsupported_audio", folder(kind), name);
            if (other != null) LOGGER.warn("BS2 audio: {} is not played (only .ogg and .wav are)", other);
            else LOGGER.warn("BS2 audio: no Audio/{}/{} in the game or the RTP (.ogg or .wav; {})", folder(kind), name, files);
        }
        return false;
    }

    /** The game's file of a sound that is a .wav (Minecraft plays .ogg only: a .wav is read here), or null. */
    static String wavOf(String kind, String name) {
        GameFiles files = Bs2Game.files();
        if (files == null || files.find("Audio/" + folder(kind), name, ".ogg") != null) return null;
        return files.find("Audio/" + folder(kind), name, ".wav");
    }

    /** A .wav of the game as the sound engine's stream: PCM read by Java Sound (8 or 16 bits, mono or stereo). */
    static final class WavStream implements net.minecraft.client.sounds.AudioStream {
        private final javax.sound.sampled.AudioInputStream in;

        WavStream(InputStream raw) throws java.io.IOException {
            try {
                javax.sound.sampled.AudioInputStream src = javax.sound.sampled.AudioSystem.getAudioInputStream(new java.io.BufferedInputStream(raw));
                javax.sound.sampled.AudioFormat f = src.getFormat();
                // OpenAL takes 8-bit unsigned or 16-bit signed little-endian: anything else is turned into 16-bit
                boolean ok = (f.getSampleSizeInBits() == 16 && f.getEncoding() == javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED && !f.isBigEndian())
                        || (f.getSampleSizeInBits() == 8 && f.getEncoding() == javax.sound.sampled.AudioFormat.Encoding.PCM_UNSIGNED);
                in = ok ? src : javax.sound.sampled.AudioSystem.getAudioInputStream(new javax.sound.sampled.AudioFormat(
                        f.getSampleRate(), 16, Math.min(2, f.getChannels()), true, false), src);
            } catch (javax.sound.sampled.UnsupportedAudioFileException e) {
                throw new java.io.IOException("not a .wav Java Sound reads: " + e.getMessage());
            }
        }

        @Override
        public javax.sound.sampled.AudioFormat getFormat() {
            return in.getFormat();
        }

        @Override
        public java.nio.ByteBuffer read(int expectedSize) throws java.io.IOException {
            int frame = Math.max(1, in.getFormat().getFrameSize());
            byte[] b = new byte[Math.max(frame, expectedSize / frame * frame)];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            java.nio.ByteBuffer out = org.lwjgl.BufferUtils.createByteBuffer(n);
            out.put(b, 0, n).flip();
            return out;
        }

        @Override
        public void close() throws java.io.IOException {
            in.close();
        }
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
        final String kind, name;
        private final boolean stream;
        private boolean stopped;
        private int fadeTicks, fadeLeft;
        private float full;

        /** The game's .wav file of it (read here, not by the engine), or null for an .ogg. */
        private final String wav;

        Track(String kind, String name, SoundSource source, float volume, float pitch, boolean loop) {
            super(id(kind, name), source, RandomSource.create());
            this.kind = kind;
            this.name = name;
            this.wav = wavOf(kind, name);
            this.volume = this.full = volume;
            this.pitch = pitch;
            this.looping = loop;
            this.relative = true;                         // (not in the world: at the listener)
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.stream = loop || kind.equals("me") || wav != null;     // (a .wav: always through getStream)
        }

        @Override
        public java.util.concurrent.CompletableFuture<net.minecraft.client.sounds.AudioStream> getStream(
                net.minecraft.client.sounds.SoundBufferLibrary buffers, Sound sound, boolean looping) {
            if (wav == null) return TickableSoundInstance.super.getStream(buffers, sound, looping);
            GameFiles files = Bs2Game.files();
            return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    byte[] b = files.read(wav);
                    if (b == null) throw new java.io.FileNotFoundException(wav);
                    return looping ? new net.minecraft.client.sounds.LoopingAudioStream(WavStream::new, new ByteArrayInputStream(b))
                            : new WavStream(new ByteArrayInputStream(b));
                } catch (java.io.IOException e) {
                    throw new java.util.concurrent.CompletionException(e);
                }
            }, net.minecraft.util.Util.nonCriticalIoPool());
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager soundManager) {
            this.sound = new Sound(identifier, r -> 1.0F, r -> 1.0F, 1, Sound.Type.FILE, stream, false, 16);
            WeighedSoundEvents events = new WeighedSoundEvents(identifier, null);
            events.addSound(this.sound);
            return events;
        }

        void resume(float volume, float pitch) {
            fadeLeft = 0;
            this.volume = this.full = volume;
            this.pitch = pitch;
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

        // The category can start muted and be unmuted later without another play command.
        @Override
        public boolean canStartSilent() { return looping; }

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
        private final GameFiles files;
        private Map<Identifier, String> index;

        AudioPack(PackLocationInfo location, GameFiles files) {
            super(location);
            this.files = files;
        }

        // SoundManager builds its own ResourceProvider exclusively from listResources("sounds").
        // Index lazily so merely reading pack.mcmeta need not scan the game.
        private synchronized Map<Identifier, String> sounds() {
            if (index != null) return index;
            Map<Identifier, String> found = new HashMap<>();
            for (String path : files.audioOggPaths()) {
                String[] parts = path.split("/", 3);
                if (parts.length != 3 || parts[2].length() <= 4) continue;
                String kind = parts[1];
                if (!kind.equals("bgm") && !kind.equals("bgs") && !kind.equals("me") && !kind.equals("se")) continue;
                String name = parts[2].substring(0, parts[2].length() - 4);
                found.put(Sound.SOUND_LISTER.idToFile(id(kind, name)), path);
            }
            index = Map.copyOf(found);
            return index;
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
            String file = sounds().get(location);
            return file == null ? null : source(file);
        }

        private IoSupplier<InputStream> source(String file) {
            return () -> {
                byte[] b = files.read(file);
                if (b == null) throw new java.io.FileNotFoundException(file);
                return new ByteArrayInputStream(b);
            };
        }

        @Override
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
            if (type != PackType.CLIENT_RESOURCES || !namespace.equals(NS)) return;
            String prefix = directory.isEmpty() || directory.endsWith("/") ? directory : directory + "/";
            if (!"sounds/".startsWith(prefix) && !prefix.startsWith("sounds/")) return;
            sounds().forEach((key, file) -> {
                if (key.getPath().startsWith(prefix)) output.accept(key, source(file));
            });
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.CLIENT_RESOURCES ? Set.of(NS) : Set.of();
        }

        @Override
        public void close() {}
    }
}
