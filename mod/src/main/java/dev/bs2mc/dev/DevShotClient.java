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
        boolean blocking = mc.screen != null && !(mc.screen instanceof dev.bs2mc.client.StoryScreen);   // (a message: part of the shot)
        if (blocking && waited % 200 == 0) LOGGER.info("devShot: waiting on screen {}", mc.screen.getClass().getName());
        if (blocking && ++waited < 2400) return;
        ticks++;
        if (ticks == 1) mc.options.hideGui = DevShot.MAP >= 0;
        // -Dbs2mc.devShotCmd="bs2 switch 14 on;...": commands before the shots (flags a scene needs)
        if (ticks == 3) {                                // the game's sounds: the pack hands them over (no sound device here)
            var id = dev.bs2mc.client.GameAudio.idForCheck("se", "Move");
            LOGGER.info("devShot: sound {} {}", id, mc.getResourceManager().getResource(net.minecraft.client.resources.sounds.Sound.SOUND_LISTER.idToFile(id)).isPresent() ? "found" : "MISSING");
        }
        if (ticks == Integer.getInteger("bs2mc.devShotCmdTick", 2) && System.getProperty("bs2mc.devShotCmd") != null)
            for (String c : System.getProperty("bs2mc.devShotCmd").split(";")) if (!c.isBlank()) mc.player.connection.sendCommand(c.trim());
        dev.bs2mc.map.MapLayout m = DevShot.MAP > 0 ? dev.bs2mc.client.ClientMaps.find(DevShot.MAP) : null;
        if (m != null && ticks == 99) arrival = new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot()};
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
            else if (m != null && System.getProperty("bs2mc.devShotAt") != null) {   // feet at x,y,z blocks from the map's corner
                String spec = System.getProperty("bs2mc.devShotAt");
                if (spec.startsWith("cell:")) {             // cell:X,Y - walk onto the map's cell (touch events fire)
                    String[] c = spec.substring(5).split(",");
                    int cx = Integer.parseInt(c[0]), cy = Integer.parseInt(c[1]);
                    mc.player.setPos(m.ox() + cx * 2 + 1.0, m.top(cx, cy) + 1.0, m.oz() + cy * 2 + 1.0);
                } else {
                    String[] at = spec.split(",");
                    mc.player.getAbilities().flying = true;
                    double x = m.ox() + Double.parseDouble(at[0]), y = m.oy() + Double.parseDouble(at[1]), z = m.oz() + Double.parseDouble(at[2]);
                    mc.player.setPos(x, y, z);
                    // (the server takes a jump this far for "moved too quickly" and puts the player back: its own tp)
                    mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %s %s", x, y, z,
                            System.getProperty("bs2mc.devShotYaw", "180"), System.getProperty("bs2mc.devShotPitch", "15")));
                }
                mc.player.setYRot(Float.parseFloat(System.getProperty("bs2mc.devShotYaw", "180")));
            } else if (m != null && arrival != null) {         // where the party arrived, looking ahead (yaw -Dbs2mc.devShotYaw)
                mc.player.setPos(arrival[0], arrival[1], arrival[2]);
                mc.player.setYRot(Float.parseFloat(System.getProperty("bs2mc.devShotYaw", String.valueOf(arrival[3]))));
            }
            mc.player.setXRot(Float.parseFloat(System.getProperty("bs2mc.devShotPitch", "15")));
            LOGGER.info("devShot: tick 150 at {} {} {}", mc.player.getX(), mc.player.getY(), mc.player.getZ());
            if (Boolean.getBoolean("bs2mc.devShotHud")) mc.options.hideGui = false;   // -PshotHud=1: the HUD in the side shot
        } else if (DevShot.MAP == 0 && ticks == 150) {                       // to the right of the row, looking along it (west)
            mc.player.setPos(10.5, 100.0, 5.0);
            mc.player.setYRot(65.0F);
            mc.player.setXRot(8.0F);
            mc.options.hideGui = false;                  // the side shot shows the HUD (the states in the corner)
        }
        if (ticks == 170 && Boolean.getBoolean("bs2mc.devShotTalk")) {     // the examine key, the message window in the shot
            mc.options.hideGui = false;
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(dev.bs2mc.net.StoryInputPayload.examine());
        }
        // -Dbs2mc.devShotAnswers=0,1: then the answers to the messages, one every 4 ticks
        String answers = System.getProperty("bs2mc.devShotAnswers", "");
        if (ticks > 170 && (ticks - 170) % 4 == 0 && !answers.isEmpty()) {
            String[] a = answers.split(",");
            int k = (ticks - 170) / 4 - 1;
            // ("t": the examine key again; else an answer)
            if (k < a.length) {
                var msg = dev.bs2mc.net.StoryPayload.latest;
                if (a[k].trim().equals("t")) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        dev.bs2mc.net.StoryInputPayload.examine());
                else if (msg != null && msg.canAnswer()) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new dev.bs2mc.net.StoryInputPayload(false, Integer.parseInt(a[k].trim()), "", msg.prompt()));
            }
        }
        if (ticks == Integer.getInteger("bs2mc.devShotSideTick", 200)) shot(mc, "side");
        if (ticks == Math.max(230, Integer.getInteger("bs2mc.devShotSideTick", 200) + 30)) {
            LOGGER.info("devShot: done, closing");
            mc.stop();
        }
    }

    private static double[] arrival;

    private static void shot(Minecraft mc, String name) {
        var cam = mc.getCameraEntity();
        LOGGER.info("devShot: {} from {} (player {} {} {}, map {})", name, cam == null ? "-" : cam.position(), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                DevShot.MAP > 0 ? dev.bs2mc.client.ClientMaps.find(DevShot.MAP) : null);
        Screenshot.grab(mc.gameDirectory, "bs2mc_" + name + ".png", mc.getMainRenderTarget(), 1,
                msg -> LOGGER.info("devShot: {} -> {}", name, msg.getString()));
    }
}
