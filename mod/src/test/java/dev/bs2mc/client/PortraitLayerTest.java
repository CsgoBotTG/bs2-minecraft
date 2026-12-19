package dev.bs2mc.client;

import dev.bs2mc.net.ScreenPayload;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PortraitLayerTest {
    @Test void inspectionFitsTheWholeBitmapIncludingWideAndTallLocalVersions() {
        assertEquals(1F, ScreenFx.inspectionScale(640, 480));
        assertEquals(.5F, ScreenFx.inspectionScale(1280, 480));
        assertEquals(.25F, ScreenFx.inspectionScale(640, 1920));
        assertEquals(2F, ScreenFx.inspectionScale(320, 240));
    }

    @Test void closingAnUpdatedPortraitRemovesTheInspectionLayerAndRestoresTheTelescopeControls() {
        var close = new ScreenPayload("telescope_end", List.of(), "", false);
        try {
            for (int slot = 1; slot <= 3; slot++) {
                var args = List.of(slot, 0, 0, 0, 100, 100, 255, 0, 0, 42);
                ScreenFx.apply(new ScreenPayload("portrait", args, "test" + slot, false));
                assertTrue(ScreenFx.viewingPortrait());
                assertTrue(ScreenFx.obscuresLocation());
            }
            ScreenFx.apply(close);
            assertFalse(ScreenFx.viewingPortrait());
            assertFalse(ScreenFx.obscuresLocation());
            var scope = List.of(1, 0, 0, 0, 100, 100, 255, 0, 0, 43);
            ScreenFx.apply(new ScreenPayload("telescope", scope, "test", false));
            assertTrue(ScreenFx.viewingTelescope());
            assertFalse(ScreenFx.viewingPortrait());
        } finally {
            ScreenFx.apply(close);
        }
        assertFalse(ScreenFx.viewingTelescope());
    }
}
