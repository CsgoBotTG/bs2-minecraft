package dev.bs2mc.guide.world;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GuideSaveTest {
    private static GuideSave reload(GuideSave world) {
        var encoded = GuideSave.CODEC.encodeStart(JsonOps.INSTANCE, world).getOrThrow();
        return GuideSave.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
    }

    @Test void pupilsKeepTheirOwnCourtAfterReverseLogin() {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var guide = new GuideSave(true, List.of());
        assertEquals(0, guide.plot(first));
        assertEquals(1, guide.plot(second));
        assertTrue(guide.isDirty());
        var reopened = reload(guide);
        assertEquals(1, reopened.plot(second));
        assertEquals(0, reopened.plot(first));
        assertEquals(2, reopened.plot(UUID.randomUUID()));
    }

    @Test void campaignAndGuideAreIndependentInBothOrders() {
        for (boolean guideFirst : List.of(true, false)) {
            var a = new GuideSave(guideFirst, List.of());
            var b = new GuideSave(!guideFirst, List.of());
            var campaign = guideFirst ? b : a;
            var guide = guideFirst ? a : b;
            guide.plot(UUID.randomUUID());
            assertFalse(reload(campaign).training);
            assertTrue(reload(guide).training);
            assertThrows(IllegalStateException.class, () -> campaign.plot(UUID.randomUUID()));
        }
    }
}
