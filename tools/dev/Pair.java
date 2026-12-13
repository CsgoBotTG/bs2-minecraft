package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.client.ClientMaps;
import dev.bs2mc.client.StoryScreen;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Transient DevShot scenario. Marker files synchronize independent client and server ticks. */
final class Pair {
    private static final Path root = Path.of(System.getProperty("pair.dir"));
    private static final boolean host = Boolean.getBoolean("pair.host");
    private static final boolean loss = Boolean.getBoolean("pair.loss");
    private static final int port = Integer.getInteger("pair.port");
    private static int phase, age, serverPhase, reading;
    private static long first, second;
    private static UUID guestId;

    static void register() {
        if (host) NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> server(e.getServer()));
    }

    private static boolean seen(String key) { return Files.exists(root.resolve(key)); }
    private static void signal(String key) {
        LogUtils.getLogger().info("PAIR {}", key);
        try { Files.createFile(root.resolve(key)); }
        catch (IOException ex) { throw new IllegalStateException(key, ex); }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("PAIR failed " + message);
    }

    private static void server(MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        check(players.size() <= 2, "unexpected players");
        ServerPlayer h = null, g = null;
        for (var p : players) {
            if ("Bs2Host".equals(p.getScoreboardName())) h = p;
            else if ("Bs2Guest".equals(p.getScoreboardName())) g = p;
            else check(false, "unknown player");
        }
        if (h == null) return;
        try {
            switch (serverPhase) {
                case 0 -> {
                    if (!seen("hostWorld")) return;
                    check(server.isSingleplayer() && server.usesAuthentication(), "integrated server");
                    server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), port);
                    signal("listening");
                }
                case 1 -> {
                    if (g == null || !seen("guestWorld")) return;
                    guestId = g.getUUID();
                    check(!h.getUUID().equals(guestId), "UUID collision");
                    LogUtils.getLogger().info("PAIR host={} guest={}", h.getUUID(), guestId);
                    // 51/e10 p0 #22, command 102. Guest examines one tile east (32,59).
                    MapWorld.transfer(server, 51, 31, 59, 6);
                    LogUtils.getLogger().info("PAIR player distance on 51: {} blocks", h.distanceTo(g));
                    signal("both");
                }
                case 2 -> {
                    var state = StoryState.get(server);
                    if (g != null || !seen("handoff") || StoryRunner.busy()) return;
                    check(state.count('i', 36) == 1 && state.self(51, 10, "A"), "51/e10 reward");
                    signal("reward");
                    MapWorld.transfer(server, 52, 18, 39, 8);
                    signal("moved");
                }
                case 3 -> {
                    if (g == null || !seen("guest52") || !seen("host52")) return;
                    check(g.getUUID().equals(guestId), "guest identity after rejoin");
                    var map = MapWorld.ensure(server.getLevel(MapWorld.WONDERLAND), 52);
                    for (var p : players) {
                        check(p.level().dimension() == MapWorld.WONDERLAND && map.covers(p.getBlockX(), p.getBlockZ()), "map 52");
                        LogUtils.getLogger().info("PAIR {} server map52 cell {},{}", p.getScoreboardName(),
                                map.cellX(p.getBlockX()), map.cellY(p.getBlockZ()));
                    }
                    LogUtils.getLogger().info("PAIR player distance after rejoin: {} blocks", h.distanceTo(g));
                    if (loss) {
                        h.setGameMode(GameType.ADVENTURE);
                        g.setGameMode(GameType.ADVENTURE);
                        Hero.addGold(h, 41 - Hero.of(h).gold());
                        Hero.addGold(g, 73 - Hero.of(g).gold());
                    }
                    signal("verified");
                }
                case 4 -> {
                    if (!loss || g != null || !seen("left52")) return;
                    MapWorld.transfer(server, 51, 18, 52, 8);
                    var enemy = StoryData.event(51, 13);
                    check(StoryRunner.engage(h, 51, enemy, StoryState.get(server).page(51, enemy)), "start encounter");
                }
                case 5 -> {
                    if (!StoryRunner.battling(51, 13)) return;
                    check(g == null && PartyDeath.died(h) && PartyDeath.ghost(h), "solo death");
                    check(Hero.of(h).gold() == 0, "stain payment");
                }
                case 6 -> {
                    if (g == null || !seen("readDeath")) return;
                    check(g.getUUID().equals(guestId) && Hero.of(g).gold() == 73, "guest wallet on login");
                    // Use spectator mode to relinquish the prompt without stopping the integrated server.
                    h.setGameMode(GameType.SPECTATOR);
                }
                case 7 -> {
                    if (g == null || !seen("answerDeath")) return;
                    h.setGameMode(GameType.ADVENTURE);
                }
                case 8 -> {
                    if (g == null || !seen("library") || StoryRunner.busy()) return;
                    var state = StoryState.get(server);
                    check(state.sw(28) && state.var(39) == 1 && state.var(31) == 101, "one death and Library visit");
                    var map = MapWorld.ensure(server.getLevel(MapWorld.WONDERLAND), 101);
                    for (var p : players) {
                        check(map.covers(p.getBlockX(), p.getBlockZ()), "Library transfer");
                    }
                    LogUtils.getLogger().info("PAIR after loss: host={} guest={}", Hero.of(h).gold(), Hero.of(g).gold());
                    check(Hero.of(h).gold() == 0 && Hero.of(g).gold() == 73, "another player's death spent guest souls");
                    signal("lossVerified");
                }
                default -> { return; }
            }
            serverPhase++;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private static void connect(Minecraft mc) {
        check(mc.isOfflineDeveloperMode() && mc.allowsMultiplayer(), "guest development profile");
        String address = "127.0.0.1:" + port;
        ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(address),
                new ServerData("BS2 local", address, ServerData.Type.LAN), true, null);
    }

    private static void answer(StoryPayload message) {
        var reply = new StoryInputPayload(false, 0, "", message.prompt());
        check(message.canAnswer() && message.accepts(reply), "reply");
        ClientPacketDistributor.sendToServer(reply);
    }

    private static void disconnect(Minecraft mc) {
        mc.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);
        mc.disconnectWithProgressScreen();
        mc.setScreen(new TitleScreen());
    }

    static void tick(Minecraft mc) {
        if (seen("abort")) { mc.stop(); return; }
        age++;
        if (age % 200 == 0) LogUtils.getLogger().info("PAIR waiting phase {} screen {} message {}", phase,
                mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), StoryPayload.received);
        if (!host && (phase == 0 || phase == 6 || phase == 10)) {
            String ready = phase == 0 ? "local" : phase == 6 ? "host52" : "death";
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || !seen(ready)) return;
            connect(mc);
            phase++; age = 0;
            return;
        }
        if (mc.player == null || mc.level == null || (mc.screen != null && !(mc.screen instanceof StoryScreen))) return;
        var map = ClientMaps.at(mc.player.getBlockX(), mc.player.getBlockZ());
        int id = map == null ? 0 : map.mapId();
        var msg = StoryPayload.latest;
        boolean story = mc.screen instanceof StoryScreen && msg != null && !msg.close();
        if (host) switch (phase) {
            case 0 -> {
                check(mc.isOfflineDeveloperMode() && mc.allowsMultiplayer(), "host development profile");
                signal("hostWorld");
            }
            case 1 -> {
                if (id != 51 || !story) return;
                check(!msg.canAnswer() && msg.choices().size() == 2, "host reading 51/e10");
                if (++reading < 20) return;
                first = msg.prompt();
                DevShotClient.shot(mc, "reader");
                signal("reader-" + first);
            }
            case 2 -> {
                if (!story || !msg.canAnswer()) return;
                second = msg.prompt();
                check(first != second && msg.choices().size() == 2, "handoff");
                LogUtils.getLogger().info("PAIR prompt {} -> {}", first, second);
                signal("handoff");
                // An in-flight reply to the old question must have no effect.
                ClientPacketDistributor.sendToServer(new StoryInputPayload(false, 1, "", first));
            }
            case 3 -> {
                if (age < 30) return;
                check(story && msg.prompt() == second, "fresh question");
                DevShotClient.shot(mc, "handoff");
                answer(msg);
            }
            case 4 -> {
                if (!story || msg.prompt() == second) return;
                check(msg.choices().isEmpty(), "reward text");
                answer(msg);
            }
            case 5 -> {
                if (id != 52 || mc.level.dimension() != MapWorld.WONDERLAND || !seen("moved")) return;
                signal("host52");
            }
            case 6 -> {
                if (!seen("verified")) return;
                DevShotClient.shot(mc, "host52");
            }
            case 7 -> {
                if (loss) {
                    if (id != 51 || !story || !msg.canAnswer() || !msg.choices().isEmpty()) return;
                    DevShotClient.shot(mc, "death");
                    signal("death");
                }
            }
            case 8 -> {
                if (!seen("guestDone") || age < 40) return;
                signal("hostDone");
                mc.stop();
            }
            default -> { return; }
        } else switch (phase) {
            case 1 -> signal("guestWorld");
            case 2 -> {
                if (id != 51 || !seen("both")) return;
                // Face event 10 after arrival (two blocks per cell).
                var target = new net.minecraft.world.phys.Vec3(map.ox() + 2 * 32 + 1, mc.player.getY() + 1,
                        map.oz() + 2 * 59 + 1);
                var delta = target.subtract(mc.player.getEyePosition());
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                mc.player.setXRot((float) Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
                signal("guest51");
            }
            case 3 -> {
                if (age < 15) return;
                check(id == 51, "guest location");
                LogUtils.getLogger().info("PAIR examine from {} facing {} {}", mc.player.position(),
                        mc.player.getYRot(), mc.player.getXRot());
                ClientPacketDistributor.sendToServer(StoryInputPayload.examine());
            }
            case 4 -> {
                if (!story) return;
                check(msg.canAnswer() && msg.choices().size() == 2, "guest owner");
                if (!seen("reader-" + msg.prompt()) || ++reading < 10) return;
                DevShotClient.shot(mc, "owner");
                signal("owner-" + msg.prompt());
            }
            case 5 -> {
                if (age < 20) return;
                disconnect(mc);
                signal("left");
            }
            case 7 -> {
                if (id != 52 || mc.level.dimension() != MapWorld.WONDERLAND) return;
                signal("guest52");
            }
            case 8 -> {
                if (!seen("verified") || age < 25) return;
                DevShotClient.shot(mc, "guest52");
            }
            case 9 -> {
                if (age < 20) return;
                if (loss) {
                    disconnect(mc);
                    signal("left52");
                } else {
                    signal("guestDone");
                    mc.stop();
                    return;
                }
            }
            case 11 -> {
                if (id != 51 || !story || age < 20) return;
                check(!msg.canAnswer() && msg.choices().isEmpty(), "guest reads death message");
                first = msg.prompt();
                DevShotClient.shot(mc, "readDeath");
                signal("readDeath");
            }
            case 12 -> {
                if (!story || !msg.canAnswer() || age < 20) return;
                check(msg.prompt() != first && msg.choices().isEmpty(), "guest receives death message");
                DevShotClient.shot(mc, "answerDeath");
                signal("answerDeath");
            }
            case 13 -> {
                if (age < 20) return;
                check(story && msg.canAnswer(), "death prompt lost before answer");
                answer(msg);
            }
            case 14 -> {
                if (id != 101 || story || age < 100) return;
                DevShotClient.shot(mc, "library");
                signal("library");
            }
            case 15 -> {
                if (age < 20 || !seen("lossVerified")) return;
                signal("guestDone");
                mc.stop();
            }
            default -> { return; }
        }
        phase++;
        age = 0;
    }
}
