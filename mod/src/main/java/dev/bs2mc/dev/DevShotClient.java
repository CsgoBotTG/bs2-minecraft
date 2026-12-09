package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Client half of {@link DevShot}: once in the world, hides the HUD, takes a screenshot from the front, steps to the
 * side and takes another (the pictures must turn to the camera), then closes the game.
 * Screenshots land in run/screenshots/.
 */
public final class DevShotClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int ticks;
    private static int waited;

    private DevShotClient() {}

    public static void register() {
        if (DevShot.ON) NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        // count only once the loading screen is gone (software rendering in the cloud loads slowly); give up after 2 min
        if (mc.screen != null && ++waited < 2400) return;
        ticks++;
        if (ticks == 1) mc.options.hideGui = true;
        if (DevShot.MAP > 0 && ticks == 100) {           // the map from above its south edge, looking north and down
            mc.player.setYRot(180.0F);
            mc.player.setXRot(40.0F);
        }
        if (ticks == 140) shot(mc, "front");
        if (DevShot.MAP > 0 && ticks == 150) {           // down on the floor, near the middle
            mc.player.setPos(mc.player.getX() * 0.6, 103.0, mc.player.getZ() * 0.45);
            mc.player.setXRot(15.0F);
        } else if (ticks == 150) {                       // to the right of the row, looking along it (west)
            mc.player.setPos(10.5, 100.0, 5.0);
            mc.player.setYRot(65.0F);
            mc.player.setXRot(8.0F);
            mc.options.hideGui = false;                  // the side shot shows the HUD (the states in the corner)
        }
        if (ticks == 200) shot(mc, "side");
        if (ticks == 230) {
            LOGGER.info("devShot: done, closing");
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bs2mc_" + name + ".png", mc.getMainRenderTarget(), 1,
                msg -> LOGGER.info("devShot: {} -> {}", name, msg.getString()));
    }
}
