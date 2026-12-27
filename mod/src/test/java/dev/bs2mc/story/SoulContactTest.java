package dev.bs2mc.story;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SoulContactTest {
    @Test void aDashCanRecoverSoulsBetweenFlameBursts() {
        var world = Identifier.fromNamespaceAndPath("bs2mc", "wonderland");
        var stain = new PartyDeath.Stains.Stain(world, 20, 64, 30, 41, false);
        var feet = new Vec3(22, 64, 30);
        var through = List.of(new Vec3(19, 64, 30), new Vec3(21, 64, 30));
        assertTrue(stain.reached(feet, through));
        assertFalse(stain.reached(feet, List.of()));
        assertFalse(stain.reached(feet, List.of(new Vec3(20, 66, 30))));
        assertFalse(new PartyDeath.Stains.Stain(world, 20, 64, 30, 41, true).reached(feet, through));
        // Ten ticks of sprinting can miss a stain between both endpoint samples.
        int contacts = 0;
        for (int tick = 0; tick <= 10; tick++) {
            var at = new Vec3(18 + 0.4 * tick, 64, 30);
            if (stain.reached(at, List.of())) {
                assertNotEquals(0, tick % 10);
                contacts++;
            }
        }
        assertEquals(9, contacts);
    }
}
