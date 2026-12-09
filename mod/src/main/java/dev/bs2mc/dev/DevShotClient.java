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
    private static int idle;
    private static boolean skipped;
    private static int ticks;
    private static int waited;

    private DevShotClient() {}

    public static void register() {
        if (DevShot.ON) NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        // "back up the world first?" (the test world copy was saved by another run): join without a backup
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen screen && !skipped)
            for (var w : screen.children())
                if (w instanceof net.minecraft.client.gui.components.Button b
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    skipped = true;                      // once: the screen stays a moment while the world opens
                    b.onPress(null);
                    break;
                }
        if (mc.level == null || mc.player == null) {
            if (mc.screen != null && ++idle % 200 == 0) LOGGER.info("devShot: no world yet, screen {}", mc.screen.getClass().getName());
            return;
        }
        // count only once the loading screen is gone (software rendering in the cloud loads slowly); give up after 2 min
        if (mc.screen != null && waited % 200 == 0) LOGGER.info("devShot: waiting on screen {}", mc.screen.getClass().getName());
        if (mc.screen != null && ++waited < 2400) return;
        ticks++;
        if (ticks == 1) mc.options.hideGui = true;
        dev.bs2mc.map.MapLayout m = DevShot.MAP > 0 ? dev.bs2mc.client.ClientMaps.find(DevShot.MAP) : null;
        if (m != null && ticks == 100) {                 // the map from above its south edge, looking north and down
            mc.player.getAbilities().flying = true;
            mc.player.setPos(m.ox() + m.width(), m.oy() + 40, m.oz() + m.height() * 2 + 20);
            mc.player.setYRot(180.0F);
            mc.player.setXRot(40.0F);
        }
        if (ticks == 140) shot(mc, "front");
        if (DevShot.MAP > 0 && ticks == 150) {
            // map 44: onto its exit at the south end (cell 12, 24) - the server takes the party to map 161; else the middle
            mc.player.getAbilities().flying = false;
            if (m != null && DevShot.MAP == 44) mc.player.setPos(m.ox() + 25.0, m.top(12, 24) + 1.0, m.oz() + 49.0);
            else if (m != null) mc.player.setPos(m.ox() + m.width() * 1.2, m.oy() + 3.0, m.oz() + m.height() * 0.9);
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
