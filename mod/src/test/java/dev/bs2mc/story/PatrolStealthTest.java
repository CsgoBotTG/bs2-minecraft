package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class PatrolStealthTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    public StoryState state() { return state; }
    public int currentMap() { return 5; }
    public void transfer(int m, int x, int y, int d) { fail(); }
    public void message(String f, int i, int pos, String t, List<String> c, int cancel) { fail(); }

    private void use() {
        var in = new Interpreter(this, 5, 0, StoryData.common(31).list());
        in.tick();
        assertFalse(in.running());
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var tag = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    @Test void pepperConcealsFromRespawningPatrolUntilStep150OrOriginalReset() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var patrol = new MapEvents.Patrol(StoryData.event(5, 8));
        var unique = new MapEvents.Patrol(StoryData.event(5, 86));
        assertFalse(patrol.concealed(5, state));
        use();
        assertTrue(Symbols.symbolId(state.page(5, patrol.event())) >= 0);
        assertTrue(patrol.concealed(5, state));
        assertFalse(unique.concealed(5, state));
        for (int i = 0; i < 149; i++) state.step();
        reload();
        assertTrue(patrol.concealed(5, state));
        state.step();
        assertFalse(patrol.concealed(5, state));
        use();
        var reset = StoryData.event(52, 23).pages().getFirst().list().stream()
                .filter(c -> c.code() == 355 && c.s(0).strip().equals("reset_stealth")).findFirst().orElseThrow();
        new Interpreter(this, 52, 23, List.of(reset)).tick();
        reload();
        assertFalse(patrol.concealed(5, state));
        assertTrue(state.sw(72));
        use();
        assertTrue(patrol.concealed(5, state));
        state.setSw(72, false);
        assertFalse(patrol.concealed(5, state));
    }
}
