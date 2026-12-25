package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.GameFiles;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameAudioTest {
    @TempDir Path game;

    @Test void reenteringTheSameAmbientLoopCancelsItsOldFade() {
        var track = new GameAudio.Track("bgs", "ward", net.minecraft.sounds.SoundSource.AMBIENT, 1, 1, true);
        assertTrue(track.canStartSilent());
        track.fadeOut(40);
        for (int i = 0; i < 10; i++) track.tick();
        assertFalse(track.isStopped());
        track.resume(0.8F, 0.9F);
        for (int i = 0; i < 40; i++) track.tick();
        assertFalse(track.isStopped());
        assertTrue(track.isLooping());
        track.fadeOut(1);
        track.tick();
        assertTrue(track.isStopped());
        assertFalse(track.isLooping());
    }

    private Path file(String name, int sample) throws IOException {
        Path path = game.resolve(name);
        Files.createDirectories(path.getParent());
        return Files.write(path, new byte[] {(byte) sample});
    }

    private GameAudio.AudioPack pack() throws IOException {
        file("Data/System.rvdata2", 0);
        return pack(GameFiles.open(game, null));
    }

    private static GameAudio.AudioPack pack(GameFiles files) {
        var info = new PackLocationInfo("bs2mc_audio_test", Component.literal("test"), PackSource.BUILT_IN, Optional.empty());
        return new GameAudio.AudioPack(info, files);
    }

    private static Identifier sound(String kind, String name) {
        return Sound.SOUND_LISTER.idToFile(GameAudio.id(kind, name));
    }

    @Test void soundManagerCanDiscoverTheSameFilesThatDirectLookupCanOpen() throws IOException {
        file("Audio/BGM/Тема チェシャ猫.OGG", 4);
        file("RTP/Audio/SE/Fog1.ogg", 1);
        file("RTP/Audio/SE/Sand.ogg", 2);
        Path sand = file("Audio/SE/SAND.ogg", 3);
        file("Audio/SE/Click.wav", 9);
        file("Audio/unknown/test.ogg", 9);
        var pack = pack();
        var bgm = sound("bgm", "тема チェシャ猫");
        var fog = sound("se", "Fog1");
        var grains = sound("se", "Sand");
        Map<Identifier, IoSupplier<InputStream>> listed = new HashMap<>();
        pack.listResources(PackType.CLIENT_RESOURCES, GameAudio.NS, "sounds", (id, src) -> assertNull(listed.put(id, src)));
        assertEquals(Set.of(bgm, fog, grains), listed.keySet());
        // Listing must not read or retain audio bytes. Game files override the RTP.
        Files.write(sand, new byte[] {5});
        try (var a = listed.get(bgm).get(); var b = listed.get(fog).get(); var c = listed.get(grains).get();
             var direct = pack.getResource(PackType.CLIENT_RESOURCES, grains).get()) {
            assertEquals(4, a.read());
            assertEquals(1, b.read());
            assertEquals(5, c.read());
            assertEquals(5, direct.read());
        }
    }

    @Test void minecraftDecodesTheTwoCheshireEffectsAndALoopingAmbientStream() throws Exception {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        Assumptions.assumeTrue(Files.isDirectory(dir.resolve("RTP/Audio")));
        var pack = pack(GameFiles.open(dir, null));
        Map<Identifier, Resource> resources = new HashMap<>();
        pack.listResources(PackType.CLIENT_RESOURCES, GameAudio.NS, "sounds",
                (id, src) -> resources.put(id, new Resource(pack, src)));
        var buffers = new SoundBufferLibrary(ResourceProvider.fromMap(resources));
        for (String name : new String[] {"Fog1", "Sand"}) {
            var decoded = buffers.getCompleteBuffer(sound("se", name)).get(15, TimeUnit.SECONDS);
            assertTrue(decoded.isValid() && decoded.size() > 0, name);
        }
        try (var stream = buffers.getStream(sound("bgs", "Wind"), true).get(15, TimeUnit.SECONDS)) {
            assertTrue(stream.read(4096).hasRemaining());
        }
    }

    @Test void categoryAndNamespaceAreRespected() throws IOException {
        file("Audio/ME/Call.ogg", 1);
        file("Audio/BGS/Call.ogg", 2);
        var pack = pack();
        Map<Identifier, IoSupplier<InputStream>> listed = new HashMap<>();
        pack.listResources(PackType.SERVER_DATA, GameAudio.NS, "sounds", listed::put);
        pack.listResources(PackType.CLIENT_RESOURCES, "minecraft", "sounds", listed::put);
        pack.listResources(PackType.CLIENT_RESOURCES, GameAudio.NS, "sounds/b", listed::put);
        assertTrue(listed.isEmpty());
        pack.listResources(PackType.CLIENT_RESOURCES, GameAudio.NS, "sounds/bgs", listed::put);
        assertEquals(Set.of(sound("bgs", "Call")), listed.keySet());
        pack.listResources(PackType.CLIENT_RESOURCES, GameAudio.NS, "sounds/me/", listed::put);
        assertEquals(Set.of(sound("bgs", "Call"), sound("me", "Call")), listed.keySet());
    }
}
