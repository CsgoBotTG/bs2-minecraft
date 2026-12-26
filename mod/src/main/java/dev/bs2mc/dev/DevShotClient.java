package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.client.StoryScreen;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.net.StoryPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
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
        if (!DevShot.ON) return;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        if (Boolean.getBoolean("bs2mc.devShotSurvey")) {
            LOGGER.info("devShot: overhead survey enabled");
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ViewportEvent.RenderFog e) -> {
                var player = Minecraft.getInstance().player;
                if (player != null && player.isSpectator() && player.getXRot() == 90) {
                    var fog = e.getFogData();
                    fog.environmentalStart = 512;
                    fog.environmentalEnd = 600;
                }
            });
        }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> terrainFrame());
    }

    private static int terrainStart = -1, terrainFrames;

    // A client can process several ticks in one frame. Count actual draws after the move.
    private static void terrainFrame() {
        if (terrainStart < 0) return;
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.level == null || p == null || mc.screen != null || mc.getOverlay() != null
                || mc.levelRenderer.countRenderedSections() == 0
                || !mc.levelRenderer.isSectionCompiledAndVisible(p.blockPosition().below())
                || !mc.levelRenderer.hasRenderedAllSections() || !nearbyTerrain(mc, p)) {
            terrainFrames = 0;
            return;
        }
        terrainFrames++;
    }

    // A view change can expose a section that was outside the previous frustum.
    private static boolean nearbyTerrain(Minecraft mc, net.minecraft.client.player.LocalPlayer p) {
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw), dz = Math.cos(yaw);
        var map = dev.bs2mc.client.ClientMaps.at(p.getBlockX(), p.getBlockZ());
        if (map == null) return false;
        // ClientLevel.hasChunk always returns true. The rendering queue can be empty while
        // the next batch from the server is still in flight, notably in the cathedral nave.
        var chunks = mc.level.getChunkSource();
        int radius = Math.clamp(mc.options.getEffectiveRenderDistance()-2, 0, 4);
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        int minX = Math.max(cx-radius, map.ox() >> 4), minZ = Math.max(cz-radius, map.oz() >> 4);
        int maxX = Math.min(cx+radius, (map.ox()+map.width()*MapLayout.BLOCKS-1) >> 4);
        int maxZ = Math.min(cz+radius, (map.oz()+map.height()*MapLayout.BLOCKS-1) >> 4);
        for (int z=minZ; z<=maxZ; z++) for (int x=minX; x<=maxX; x++) {
            if ((z-cz)*(z-cz)+(x-cx)*(x-cx) <= radius*radius && !chunks.hasChunk(x,z)) return false;
        }
        for (int side = -1; side <= 1; side++) {
            var pos = net.minecraft.core.BlockPos.containing(p.getX() + 8 * dx + side * 4 * dz,
                    p.getY() - 0.1, p.getZ() + 8 * dz - side * 4 * dx);
            if (!map.covers(pos.getX(), pos.getZ())) continue;
            if (!chunks.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return false;
            if (!mc.level.isEmptyBlock(pos) && !mc.levelRenderer.isSectionCompiledAndVisible(pos)) return false;
        }
        return true;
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
        boolean blocking = mc.screen != null && !(mc.screen instanceof StoryScreen)
                && !(mc.screen instanceof dev.bs2mc.client.HudLayout)
                && !(mc.screen instanceof dev.bs2mc.client.HeroScreen)
                && !(mc.screen instanceof dev.bs2mc.client.MenuScreen)
                && !(mc.screen instanceof dev.bs2mc.client.TravelScreen);
        if (blocking && waited % 200 == 0) LOGGER.info("devShot: waiting on screen {}", mc.screen.getClass().getName());
        if (blocking && ++waited < 2400) return;
        ticks++;
        if (ticks == 1) mc.options.hideGui = DevShot.MAP >= 0;
        // -Dbs2mc.devShotCmd="bs2 switch 14 on;...": commands before the shots (flags a scene needs)
        if (ticks == 3) {                                // Use the same listing as SoundManager's cache.
            var se = mc.getResourceManager().listResources("sounds", p -> p.getNamespace().equals("bs2mc_audio"));
            for (String name : new String[] {"Move", "Fog1", "Sand"}) {
                var id = dev.bs2mc.client.GameAudio.idForCheck("se", name);
                boolean indexed = se.containsKey(net.minecraft.client.resources.sounds.Sound.SOUND_LISTER.idToFile(id));
                LOGGER.info("devShot: sound SE/{} {}", name, indexed ? "indexed" : "MISSING");
            }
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
                var msg = StoryPayload.latest;
                if (a[k].trim().equals("t")) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        dev.bs2mc.net.StoryInputPayload.examine());
                else if (msg != null && msg.canAnswer()) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new dev.bs2mc.net.StoryInputPayload(false, Integer.parseInt(a[k].trim()), "", msg.prompt()));
            }
        }
        if (ticks >= 170 && System.getProperty("bs2mc.devShotPlay") != null) play(mc);
        if (ticks == Integer.getInteger("bs2mc.devShotSideTick", 200)) shot(mc, "side");
        if (ticks == Math.max(230, Integer.getInteger("bs2mc.devShotSideTick", 200) + 30)) {
            if (actions != null && (action != actions.length || held != null || delay > 0))
                throw playFailure(mc, "incomplete play");
            LOGGER.info("devShot: done, closing");
            mc.stop();
        }
    }

    // Scripted client actions use the normal input packets. Never answer a prompt twice.
    private static int action, delay;
    private static int walkPromptDeadline, waypointDeadline, cellDeadline;
    private static DevShotDuel duel;
    private static long answered;
    private static dev.bs2mc.net.MenuPayload picked;
    private static String[] actions;
    private static java.util.concurrent.CompletableFuture<Void> packReload;
    private static long reloadStarted;
    private static net.minecraft.client.KeyMapping held;

    private static void play(Minecraft mc) {
        if (packReload != null) {
            if (!packReload.isDone()) return;
            packReload.join();
            LOGGER.info("devShot: resource packs reloaded in {} ms", (System.nanoTime() - reloadStarted) / 1_000_000L);
            packReload = null;
        }
        if (actions == null) actions = System.getProperty("bs2mc.devShotPlay").split(";");
        // Release forward as soon as the prompt arrives, even if the movement budget has ticks left.
        if (walkPromptDeadline != 0 && promptReady(mc)) delay = 0;
        if (delay > 0 && --delay > 0) return;
        if (held != null) {
            held.setDown(false);
            held = null;
        }
        if (action >= actions.length) return;
        String[] args = actions[action].trim().split(" +", 2);
        var player = mc.player;
        var map = dev.bs2mc.client.ClientMaps.at(player.getBlockX(), player.getBlockZ());
        switch (args[0]) {
            case "wait" -> delay = Integer.parseInt(args[1]);
            case "terrain" -> {
                if (terrainStart < 0) terrainStart = ticks;
                if (ticks - terrainStart >= 400) throw playFailure(mc, "terrain still loading");
                if (terrainFrames < 3 || ticks - terrainStart < 8) return;
                LOGGER.info("devShot: terrain ready after {} ticks, {} visible sections", ticks - terrainStart,
                        mc.levelRenderer.countRenderedSections());
                terrainStart = -1;
                terrainFrames = 0;
            }
            case "reloadpack" -> {
                reloadStarted = System.nanoTime();
                packReload = mc.reloadResourcePacks();
            }
            case "camera" -> {
                var view = switch (args[1]) {
                    case "first" -> net.minecraft.client.CameraType.FIRST_PERSON;
                    case "back" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                    default -> throw playFailure(mc, "unknown camera");
                };
                mc.options.setCameraType(view);
                mc.gameRenderer.checkEntityPostEffect(view.isFirstPerson() ? mc.getCameraEntity() : null);
                mc.levelRenderer.needsUpdate();
            }
            case "hud" -> mc.options.hideGui = switch (args[1]) {
                case "off" -> true;
                case "on" -> false;
                default -> throw playFailure(mc, "unknown HUD action");
            };
            case "ring" -> {
                switch (args[1]) {
                    case "on" -> dev.bs2mc.client.QuickSkillHud.CAST.setDown(true);
                    case "off" -> dev.bs2mc.client.QuickSkillHud.CAST.setDown(false);
                    case "next" -> dev.bs2mc.client.QuickSkillHud.scroll(-1);
                    case "prev" -> dev.bs2mc.client.QuickSkillHud.scroll(1);
                    default -> throw playFailure(mc, "unknown ring action " + args[1]);
                }
            }
            case "sneak" -> mc.options.keyShift.setDown(true);
            case "stand" -> mc.options.keyShift.setDown(false);
            case "strike" -> {
                if (mc.screen != null || !(mc.crosshairPickEntity instanceof dev.bs2mc.entity.MapEventEntity sprite)
                        || !sprite.isPickable()) return;
                LOGGER.info("devShot: strike sprite id={} dir={} distance={}", sprite.getId(), sprite.dir(), player.distanceTo(sprite));
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case "evade" -> {
                if (mc.screen != null) return;
                net.minecraft.client.KeyMapping.click(dev.bs2mc.client.EvadeKey.KEY.getKey());
            }
            case "walk", "dash", "back", "left", "right", "guard" -> {
                if (mc.screen != null) return;
                held = switch (args[0]) {
                    case "guard" -> mc.options.keyUse;
                    case "walk", "dash" -> mc.options.keyUp;
                    case "back" -> mc.options.keyDown;
                    case "left" -> mc.options.keyLeft;
                    default -> mc.options.keyRight;
                };
                if (held == mc.options.keyUse) net.minecraft.client.KeyMapping.click(held.getKey());
                held.setDown(true);
                // EvadeKey runs before this hook. Next tick it sees both forward and the click.
                if (args[0].equals("dash")) net.minecraft.client.KeyMapping.click(dev.bs2mc.client.EvadeKey.KEY.getKey());
                delay = Integer.parseInt(args[1]);
            }
            case "walkprompt" -> {
                if (!promptReady(mc)) {
                    if (walkPromptDeadline == 0) {
                        if (mc.screen != null) throw playFailure(mc, "cannot start walking");
                        delay = Integer.parseInt(args[1]);
                        if (delay <= 0) throw playFailure(mc, "expected a positive walking duration");
                        held = mc.options.keyUp;
                        held.setDown(true);
                        // The server may finish processing movement after the client releases the key.
                        walkPromptDeadline = ticks + delay + 100;
                    } else if (ticks >= walkPromptDeadline) {
                        throw playFailure(mc, "no prompt after walking");
                    }
                    return;
                }
                walkPromptDeadline = 0;
            }
            case "look" -> {
                String[] angles = args[1].split(" +");
                player.setYRot(Float.parseFloat(angles[0]));
                player.setXRot(Float.parseFloat(angles[1]));
            }
            case "map" -> {
                if (map == null || map.mapId() != Integer.parseInt(args[1])) return;
            }
            case "walkto" -> {
                // Ordinary movement packets. Stop short enough for inertia to settle near the cell centre.
                if (waypointDeadline == 0) waypointDeadline = ticks + 450;
                if (ticks >= waypointDeadline) throw playFailure(mc, "waypoint blocked");
                if (map == null || mc.screen != null) return;
                String[] target = args[1].split(" +");
                int id = Integer.parseInt(target[0]), x = Integer.parseInt(target[1]), y = Integer.parseInt(target[2]);
                if (mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND || map.mapId() != id || !map.inside(x, y))
                    throw playFailure(mc, "waypoint outside current map");
                int size = dev.bs2mc.map.MapLayout.BLOCKS;
                double dx = map.ox() + (x + 0.5) * size - player.getX();
                double dz = map.oz() + (y + 0.5) * size - player.getZ();
                if (id == 6) dx = Math.IEEEremainder(dx, map.width() * size);
                if (Math.hypot(dx, dz) > 0.42) {
                    player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
                    player.setXRot(4F);
                    held = mc.options.keyUp;
                    held.setDown(true);
                    return;
                }
                waypointDeadline = 0;
            }
            case "cell" -> {
                String[] target = args[1].split(" +");
                if (target.length != 3) throw playFailure(mc, "expected cell MAP X Y");
                if (cellDeadline == 0) cellDeadline = ticks + 600;
                if (ticks > cellDeadline) throw playFailure(mc, "did not reach cell " + args[1]);
                int id = Integer.parseInt(target[0]), x = Integer.parseInt(target[1]), y = Integer.parseInt(target[2]);
                if (mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND || map == null || map.mapId() != id
                        || map.cellX(player.getBlockX()) != x || map.cellY(player.getBlockZ()) != y) return;
                cellDeadline = 0;
            }
            case "portrait" -> {
                int id = Integer.parseInt(args[1]);
                var actor = mc.level.getEntities(player, player.getBoundingBox().inflate(24),
                        e -> e instanceof dev.bs2mc.entity.Bs2Enemy b && b.isAlive() && b.enemyId() == id
                                || e instanceof dev.bs2mc.entity.MapEventEntity f && f.patrolArt() == id && !f.sheet().isEmpty())
                        .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                if (actor == null) return;
                double x = actor.getX() - player.getX(), z = actor.getZ() - player.getZ();
                double h = actor instanceof dev.bs2mc.entity.Bs2Enemy b ? b.pictureHeight() :
                        dev.bs2mc.entity.SpriteScale.battleHeight(id, actor.getBbHeight());
                player.setYRot((float) Math.toDegrees(Math.atan2(-x, z)));
                player.setXRot((float) Math.toDegrees(Math.atan2(player.getEyeY() - actor.getY() - h * .52, Math.hypot(x,z))));
                LOGGER.info("devShot: portrait enemy={} field={} distance={} height={}", id,
                        actor instanceof dev.bs2mc.entity.MapEventEntity, Math.hypot(x,z), h);
            }
            case "windup" -> {
                int id = Integer.parseInt(args[1]);
                var attacker = mc.level.getEntitiesOfClass(dev.bs2mc.entity.Bs2Enemy.class,
                        player.getBoundingBox().inflate(12)).stream()
                        .filter(e -> e.isAlive() && e.enemyId() == id
                                && e.phase() == dev.bs2mc.entity.Bs2Enemy.Phase.WINDUP)
                        .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                if (attacker == null) return;
                player.setYRot((float) Math.toDegrees(Math.atan2(player.getX() - attacker.getX(),
                        attacker.getZ() - player.getZ())));
                player.setXRot(6);
            }
            case "enemy", "enemies" -> {
                var missing = new java.util.HashSet<Integer>();
                for (String token : args[1].split(",", -1)) {
                    int id = Integer.parseInt(token);
                    if (id <= 0 || !missing.add(id)) throw playFailure(mc, "expected distinct positive enemy ids");
                }
                // Sample all ids on one tick. Sequential waits could pass after the first enemy died.
                for (var enemy : mc.level.getEntitiesOfClass(dev.bs2mc.entity.Bs2Enemy.class, player.getBoundingBox().inflate(12)))
                    if (enemy.isAlive()) missing.remove(enemy.enemyId());
                if (!missing.isEmpty()) return;
            }
            case "duel" -> {
                if (duel == null) duel = new DevShotDuel(Integer.parseInt(args[1]));
                if (!duel.tick(mc)) {
                    String frame = duel.sample();
                    if (frame != null) shot(mc, frame);
                    return;
                }
                duel = null;
            }
            case "count" -> {
                int item = Integer.parseInt(args[1]);
                if (item <= 0) throw new IllegalArgumentException("Expected a positive item id");
                player.connection.sendCommand("bs2 item " + item + " 0");
            }
            case "cmd" -> player.connection.sendCommand(args[1]);
            case "hero", "skills" -> {
                if (mc.screen != null) return;
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new dev.bs2mc.net.MenuPickPayload(args[0], -2));
            }
            case "drag" -> {
                if (mc.screen == null) return;
                String[] xy = args[1].split(" +");
                if (xy.length != 4) throw playFailure(mc, "expected drag X Y TO_X TO_Y in GUI units");
                int x = Integer.parseInt(xy[0]), y = Integer.parseInt(xy[1]);
                int tx = Integer.parseInt(xy[2]), ty = Integer.parseInt(xy[3]);
                var button = new net.minecraft.client.input.MouseButtonInfo(0, 0);
                var from = new net.minecraft.client.input.MouseButtonEvent(x, y, button);
                var to = new net.minecraft.client.input.MouseButtonEvent(tx, ty, button);
                var screen = mc.screen;
                if (!screen.mouseClicked(from, false)) throw playFailure(mc, "drag missed the control");
                screen.mouseDragged(to, tx - x, ty - y);
                if (!screen.mouseReleased(to)) throw playFailure(mc, "drag release was ignored");
            }
            case "bar" -> {
                var bar = dev.bs2mc.net.MenuPayload.hotbar;
                if (bar.size() != 9) return;
                String actual = bar.stream().map(entry -> Integer.toString(entry.binding()))
                        .collect(java.util.stream.Collectors.joining(","));
                if (!actual.equals(args[1])) throw playFailure(mc, "unexpected hotbar " + actual);
            }
            case "key" -> {
                if (mc.screen == null && args[1].equals("backspace")) {
                    if (!dev.bs2mc.client.ScreenFx.cancelTelescope()) return;
                    break;
                }
                if (mc.screen == null && args[1].equals("escape")) {
                    mc.pauseGame(false);
                    break;
                }
                if (mc.screen == null && (args[1].equals("f8") || args[1].equals("x") || args[1].equals("g") || args[1].matches("[1-9]"))) {
                    net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + args[1]));
                    break;
                }
                // Send the physical key, not a row number, so rebinding bugs are visible.
                if (mc.screen == null) return;
                if (mc.screen instanceof dev.bs2mc.client.MenuScreen menu && menu.displayed() == picked) return;
                var key = com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + args[1]);
                if (!mc.screen.keyPressed(new net.minecraft.client.input.KeyEvent(key.getValue(), 0, 0)))
                    throw playFailure(mc, "unhandled menu key " + args[1]);
            }
            case "travel" -> {
                if (!(mc.screen instanceof dev.bs2mc.client.TravelScreen screen)) return;
                int key = switch (args[1]) {
                    case "up" -> org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
                    case "down" -> org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
                    case "go" -> org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
                    case "cancel" -> org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
                    default -> throw new IllegalArgumentException("Unknown travel key " + args[1]);
                };
                if (!screen.keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, 0)))
                    throw new IllegalStateException("Travel screen did not handle " + args[1]);
                if (mc.screen == screen && (args[1].equals("go") || args[1].equals("cancel")))
                    throw new IllegalStateException("Travel screen stayed open after " + args[1]);
            }
            case "menu", "pick", "close" -> {
                if (!(mc.screen instanceof dev.bs2mc.client.MenuScreen screen)) return;
                var menu = screen.displayed();
                if (menu == picked) return;
                if (args[0].equals("menu")) {
                    if (!menu.window().equals(args[1])) throw new IllegalStateException("Unexpected menu " + menu.window());
                } else {
                    int index = args[0].equals("close") ? -1 : entryIndex(menu, args[1]);
                    if (!args[0].equals("close") && (index < 0 || index >= menu.entries().size()
                            || !menu.entries().get(index).enabled()))
                        throw new IllegalArgumentException("Unavailable menu entry at action " + action);
                    net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                            new dev.bs2mc.net.MenuPickPayload(menu.kind(), index));
                    picked = menu;
                    if (index == -1) screen.onClose();
                }
            }
            case "confirm" -> {
                if (!(mc.screen instanceof StoryScreen
                        || mc.screen instanceof dev.bs2mc.client.TravelScreen
                        || mc.screen instanceof dev.bs2mc.client.MenuScreen)) return;
                if (mc.screen instanceof StoryScreen) {
                    var msg = StoryPayload.latest;
                    if (msg == null || !msg.canAnswer() || msg.prompt() == answered) return;
                    answered = msg.prompt();
                }
                if (mc.screen instanceof dev.bs2mc.client.MenuScreen screen) {
                    if (screen.displayed() == picked) return;
                    picked = screen.displayed();
                }
                var key = dev.bs2mc.client.TalkKey.KEY.getKey();
                boolean handled = switch (key.getType()) {
                    case MOUSE -> mc.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(0, 0,
                            new net.minecraft.client.input.MouseButtonInfo(key.getValue(), 0)), false);
                    case KEYSYM -> mc.screen.keyPressed(new net.minecraft.client.input.KeyEvent(key.getValue(), 0, 0));
                    case SCANCODE -> mc.screen.keyPressed(new net.minecraft.client.input.KeyEvent(-1, key.getValue(), 0));
                };
                if (!handled) throw new IllegalStateException("Interaction key not handled: " + key);
            }
            case "talk" -> {
                if (mc.screen != null) return;
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        dev.bs2mc.net.StoryInputPayload.examine());
            }
            case "reply", "name" -> {
                var msg = StoryPayload.latest;
                if (msg == null || !msg.canAnswer() || msg.prompt() == answered) return;
                boolean name = args[0].equals("name");
                if (name != (msg.cancelType() == dev.bs2mc.story.Interpreter.NAME_INPUT))
                    throw new IllegalStateException("Unexpected prompt type at action " + action);
                var reply = new dev.bs2mc.net.StoryInputPayload(false, name ? 0 : Integer.parseInt(args[1]),
                        name ? args[1] : "", msg.prompt());
                if (!msg.accepts(reply)) throw new IllegalArgumentException("Invalid reply at action " + action);
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(reply);
                answered = msg.prompt();
            }
            case "prompt" -> {
                if (!promptReady(mc)) return;
            }
            case "shot" -> shot(mc, "step_" + action);
            case "stop" -> {
                if (action + 1 != actions.length) throw new IllegalArgumentException("devShot: stop must be last");
                if (ticks < Integer.getInteger("bs2mc.devShotSideTick", 200)) shot(mc, "side");
                LOGGER.info("devShot: done, closing");
                mc.stop();
            }
            default -> throw new IllegalArgumentException("Unknown devShot action " + args[0]);
        }
        LOGGER.info("devShot: action {}/{} {} at tick {} map {} cell {},{}", ++action, actions.length, args[0],
                ticks, map == null ? 0 : map.mapId(), map == null ? 0 : map.cellX(player.getBlockX()),
                map == null ? 0 : map.cellY(player.getBlockZ()));
    }

    private static boolean promptReady(Minecraft mc) {
        StoryPayload msg = StoryPayload.latest;
        return mc.screen instanceof StoryScreen && msg != null && msg.canAnswer() && msg.prompt() != answered;
    }

    private static IllegalStateException playFailure(Minecraft mc, String reason) {
        String step = action < actions.length ? actions[action].trim() : "after final action";
        String screen = mc.screen == null ? "none" : mc.screen.getClass().getSimpleName();
        return new IllegalStateException("devShot: " + reason + " at action " + (action + 1) + "/" + actions.length
                + " (" + step + "), tick " + ticks + ", screen " + screen + ", player " + mc.player.blockPosition());
    }

    private static double[] arrival;

    private static void shot(Minecraft mc, String name) {
        var cam = mc.getCameraEntity();
        LOGGER.info("devShot: {} from {} (player {} {} {}, map {})", name, cam == null ? "-" : cam.position(), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                DevShot.MAP > 0 ? dev.bs2mc.client.ClientMaps.find(DevShot.MAP) : null);
        LOGGER.info("devShot: {} yaw={} pitch={} hint={} ground={}", name, mc.player.getYRot(), mc.player.getXRot(),
                dev.bs2mc.net.StoryHintPayload.shown, mc.player.onGround());
        Screenshot.grab(mc.gameDirectory, "bs2mc_" + name + ".png", mc.getMainRenderTarget(), 1,
                msg -> LOGGER.info("devShot: {} -> {}", name, msg.getString()));
    }
    /** Resolve through the visible list so extra battle loot cannot shift the scripted selection. */
    private static int entryIndex(dev.bs2mc.net.MenuPayload menu, String pick) {
        String[] selector = pick.split(" +", 2);
        if (selector.length == 1) return Integer.parseInt(pick);
        if (!menu.window().equals("hero")) throw new IllegalStateException("Expected hero menu");
        int id = Integer.parseInt(selector[1]);
        String name = switch (selector[0]) {
            case "item" -> dev.bs2mc.rpg.Hero.dbItem('i', id).s("name");
            case "spirit" -> dev.bs2mc.rpg.Hero.spiritName(id);
            default -> throw new IllegalArgumentException("Unknown menu selector " + pick);
        };
        int found = -1;
        for (int i = 0; i < menu.entries().size(); i++) {
            var entry = menu.entries().get(i);
            if (name.isBlank() || !entry.name().equals(name) || entry.header()) continue;
            if (found >= 0) throw new IllegalStateException("Ambiguous menu selector " + pick);
            found = i;
        }
        if (found < 0) throw new IllegalStateException("Missing " + pick);
        return found;
    }

}
