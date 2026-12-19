package dev.bs2mc.client;

import dev.bs2mc.net.ScreenPayload;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScreenEffectsTest {
    @Test void disconnectClearsEachEffectBeforeTheNextWorld() {
        var clear = new ScreenPayload("clear", List.of(), "", false);
        for (String op : List.of("fog", "noise", "brain")) {
            ScreenFx.apply(new ScreenPayload(op, List.of(1), "", false));
            assertTrue(ScreenFx.hasScreenEffects(), op);
            ScreenFx.apply(clear);
            assertFalse(ScreenFx.hasScreenEffects(), op);
        }
    }
}
