package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArchiveAudioTest {
    @Test void archiveAndLooseMusicShareTheSameCaseInsensitiveIndex(@TempDir Path game) throws IOException {
        var music = new byte[] {3, 5, 7};
        Files.write(game.resolve("Game.rgss3a"), Rgss3aTest.archive(Map.of(
                "Data/System.rvdata2", new byte[] {4, 8, '0'},
                "Audio\\BGM\\Ночь 霧.OGG", music)));
        Files.createDirectories(game.resolve("Audio/BGM"));
        Files.write(game.resolve("Audio/BGM/НОЧЬ 霧.ogg"), new byte[] {2});
        var files = GameFiles.open(game, null);
        assertEquals(Set.of("audio/bgm/ночь 霧.ogg"), files.audioOggPaths());
        assertArrayEquals(music, files.read(files.audioOggPaths().iterator().next()));
    }
}
