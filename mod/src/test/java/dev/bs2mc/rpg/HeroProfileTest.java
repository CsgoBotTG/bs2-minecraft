package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.story.StoryState;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class HeroProfileTest {
    @Test void portraitUsesThePlayersActorWithItsStoryOverrides() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data", "Actors.rvdata2")));
        var d = new Hero.Data();
        d.actor = 2;
        d.level = 1;
        var state = new StoryState();
        state.setFlag("face1", "Other|0");
        var ps = Hero.params(d, d.equips);
        var original = Hero.profile(d, ps, state);
        assertEquals("DS_Actor20", original.face());
        assertEquals(3, original.faceIndex());
        state.setName(2, "Гримм");
        state.setFlag("face2", "Actor|7");
        state.setVar(StoryState.SEN, 42);
        var profile = Hero.profile(d, ps, state);
        assertEquals("Гримм", profile.name());
        assertEquals("Actor", profile.face());
        assertEquals(7, profile.faceIndex());
        assertEquals(42, profile.sen());
        assertArrayEquals(new int[]{ps[4], ps[5], ps[6], ps[7]},
                new int[]{profile.mat(), profile.mdf(), profile.agi(), profile.luk()});
        state.setFlag("face2", "Bad|8");
        assertEquals(original.face(), Hero.profile(d, ps, state).face());
        state.setFlag("face2", "|0");
        assertEquals("", Hero.profile(d, ps, state).face());
    }

    @Test void profileCodecPreservesValuesAndUnicode() {
        var profile = new HeroProfilePayload("Гримм", "Нежить", "Алиса", "顔", 6, -1, 123, 32, 57, 8);
        var buf = Unpooled.buffer();
        try {
            HeroProfilePayload.CODEC.encode(buf, profile);
            assertEquals(profile, HeroProfilePayload.CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
