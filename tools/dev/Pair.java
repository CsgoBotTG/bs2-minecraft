package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.client.ClientMaps;
import dev.bs2mc.client.MenuScreen;
import dev.bs2mc.client.StoryScreen;
import dev.bs2mc.combat.PlaytestMode;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.AnimEntity;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.MenuPickPayload;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.story.EventMotion;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Transient DevShot scenario. Marker files synchronize independent client and server ticks. */
final class Pair {
    private static final Path root = Path.of(System.getProperty("pair.dir"));
    private static final boolean host = Boolean.getBoolean("pair.host");
    private static final boolean flyover = Boolean.getBoolean("pair.flyover");
    private static final boolean loss = Boolean.getBoolean("pair.loss");
    private static final boolean victory = Boolean.getBoolean("pair.victory");
    private static final boolean patrols = Boolean.getBoolean("pair.patrols");
    private static final boolean hands = Boolean.getBoolean("pair.hands");
    private static final boolean poison = Boolean.getBoolean("pair.poison");
    private static final boolean lift = Boolean.getBoolean("pair.lift");
    private static final boolean park = Boolean.getBoolean("pair.park");
    private static Vec3 hostStart;
    private static int parkSteps, parkFogFrames;
    private static final boolean heal = Boolean.getBoolean("pair.heal");
    private static int hostMp, guestMp, initialMp, healedTicks;
    private static final boolean escapeBoth = Boolean.getBoolean("pair.escapeBoth");
    private static final boolean escape = Boolean.getBoolean("pair.escape");
    private static int spawnedOne, spawnedFive, hostExp, guestExp, guestMovedAt;
    private static final int port = Integer.getInteger("pair.port");
    private static int phase, age, serverPhase, reading;
    private static long first, second;
    private static UUID guestId;
    private static Bs2Enemy beast;
    private static Vec3 restingPoint;
    private static float healthBeforeBag;
    private static int firstBagClick = -1, bagReading;

    static void register() {
        if (park) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Pair::parkFog);
        if (host && patrols) NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (e.getLevel().isClientSide() || e.getLevel().dimension() != MapWorld.WONDERLAND
                    || !(e.getEntity() instanceof Bs2Enemy enemy)) return;
            if (enemy.enemyId() == 1) spawnedOne++;
            if (enemy.enemyId() == 5) spawnedFive++;
        });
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
            if (hands && serverPhase >= 1) {
                handsServer(server, h, g);
                return;
            }
            if (poison && serverPhase >= 1) {
                poisonServer(server, h, g);
                return;
            }
            if (lift && serverPhase >= 1) {
                liftServer(server, h, g);
                return;
            }
            if (park && serverPhase >= 1) {
                parkServer(server, h, g);
                return;
            }
            if (heal && serverPhase >= 1) {
                if (serverPhase == 1 && g != null && seen("guestWorld")) {
                    h.setGameMode(GameType.ADVENTURE);
                    g.setGameMode(GameType.ADVENTURE);
                    MapWorld.transfer(server, 51, 31, 59, 6);
                    Hero.learn(g, 15, true);
                    Hero.addParam(g, 4, 10);
                    Hero.addMp(g, 100);
                    hostMp = Hero.mp(h);
                    guestMp = Hero.mp(g);
                    check(guestMp >= 12, "spell cost");
                    h.setHealth(2);
                    g.setHealth(2);
                    signal("wounds");
                    serverPhase++;
                } else if (serverPhase == 2 && seen("hostHealed") && seen("guestHealed")) {
                    check(h.getHealth() > 2 && g.getHealth() > 2, "both healed");
                    check(Hero.mp(h) == hostMp && Hero.mp(g) == guestMp - 12, "one guest charge");
                    signal("healVerified");
                    serverPhase++;
                }
                return;
            }
            if (flyover && serverPhase >= 1) {
                var state = StoryState.get(server);
                if (serverPhase == 1 && g != null && seen("guestWorld")) {
                    h.setGameMode(GameType.ADVENTURE);
                    g.setGameMode(GameType.ADVENTURE);
                    state.setSw(14, false);
                    state.setSw(457, true);
                    state.setSw(458, false);
                    MapWorld.transfer(server, 52, 18, 7, 8);
                    serverPhase++;
                } else if (serverPhase == 2 && seen("hostExit") && seen("guestExit")) {
                    var door = StoryData.event(52, 18);
                    check(StoryRunner.engage(h, 52, door, state.page(52, door)), "north door");
                    serverPhase++;
                } else if (serverPhase == 3 && seen("hostFree") && seen("guestFree") && state.sw(458)) {
                    signal("flightVerified");
                    serverPhase++;
                }
                return;
            }
            if ((patrols || escape) && serverPhase >= 1) {
                if (encounterTick(server, h, g)) serverPhase++;
                return;
            }
            if (victory && serverPhase >= 4) {
                if (victoryTick(server, h, g)) serverPhase++;
                return;
            }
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
                    if (loss || victory) {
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

    // Two stationary targets. The roll on E13 is random; E42 must always resist.
    private static final int POISON_BINDING = 35 * 4 + 3;
    private static Bs2Enemy susceptible, immune;
    private static void handsServer(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        if (g == null || !seen("guestWorld")) return;
        if (serverPhase == 1) {
            h.setGameMode(GameType.ADVENTURE);
            g.setGameMode(GameType.ADVENTURE);
            StoryState.get(server).setSw(90, true);
            MapWorld.transfer(server,153,14,10,8);
            var map = MapWorld.ensure(h.level(),153);
            h.teleportTo(map.ox()+29, map.top(14,10)+1, map.oz()+21);
            g.teleportTo(map.ox()+29, map.top(14,8)+1, map.oz()+17);
            Hero.equip(h,0,222);
            Hero.equip(h,1,42);
            Hero.equip(g,0,101);
            Hero.equip(g,1,39);
            dev.bs2mc.rpg.Shortcuts.handle(g,2,0,4);
            signal("dressed");
            serverPhase++;
        } else if (serverPhase == 2 && seen("hostEquipped") && seen("guestEquipped")) {
            Hero.equip(h,0,101);
            Hero.equip(h,1,0);
            signal("switchSlot");
            serverPhase++;
        } else if (serverPhase == 3 && seen("hostFlask") && seen("guestFlask")) {
            check(g.getInventory().getSelectedSlot()==2 && g.getMainHandItem().isEmpty(),"flask is visual only");
            check(h.getOffhandItem().isEmpty() && g.getOffhandItem().isEmpty(),"no real shield stacks");
            signal("handsVerified");
            serverPhase++;
        }
    }

    private static void handsClient(Minecraft mc) {
        String role = host ? "host" : "guest";
        if (!seen("dressed")) return;
        if (seen(role+"Flask")) {
            finishEncounter(mc,role,"handsVerified");
            return;
        }
        boolean flask = seen("switchSlot");
        if (!flask && seen(role+"Equipped")) return;
        mc.player.setYRot(host ? 180 : 0);
        mc.player.setXRot(10);
        mc.player.getInventory().setSelectedSlot(!host && flask ? 2 : 0);
        var other = mc.level.players().stream().filter(p -> p!=mc.player).findFirst().orElse(null);
        if (other==null) return;
        var local = dev.bs2mc.rpg.HeldGear.visible(mc.player);
        var remote = dev.bs2mc.rpg.HeldGear.visible(other);
        var bar = dev.bs2mc.net.MenuPayload.hotbar;
        if (local==null || remote==null || bar.size()!=9) return;
        var owner = host ? local : remote;
        var guest = host ? remote : local;
        if (owner.weapon()!=(flask ? 398 : 285) || owner.offhand()!=(flask ? 0 : 505)
                || guest.weapon()!=398 || guest.offhand()!=556) return;
        if (dev.bs2mc.net.MenuPayload.weaponIcon!=local.weapon()
                || dev.bs2mc.net.MenuPayload.offhandIcon!=local.offhand()) return;
        if (flask && (guest.consumable()<=0 || !host && guest.consumable()!=bar.get(2).icon())) return;
        if (mc.player.getMainHandItem().isEmpty()!=(!host && flask)
                || other.getMainHandItem().isEmpty()!=(host && flask)) return;
        if (++reading<60) return;
        reading = 0;
        LogUtils.getLogger().info("PAIR {} local {} remote {}",role,local,remote);
        DevShotClient.shot(mc,flask ? "flask" : "equipped");
        signal(role+(flask ? "Flask" : "Equipped"));
    }

    private static void poisonServer(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        if (serverPhase == 1) {
            if (g == null || !seen("guestWorld")) return;
            h.setGameMode(GameType.ADVENTURE);
            g.setGameMode(GameType.ADVENTURE);
            StoryState.get(server).setSw(90, true);
            MapWorld.transfer(server, 153, 14, 10, 8);
            var map = MapWorld.ensure(h.level(), 153);
            var base = new Vec3(map.ox()+29, map.top(14, 10)+1, map.oz()+21);
            h.teleportTo(base.x-1, base.y, base.z);
            g.teleportTo(base.x+1, base.y, base.z);
            for (int id : new int[]{13, 42}) {
                var e = dev.bs2mc.Bs2Mc.ENEMY.get().create(h.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                check(e != null && e.setEnemy(id, true), "enemy definition " + id);
                e.setNoAi(true);
                e.snapTo(base.x + (id == 13 ? -2 : 2), base.y, base.z-6, 0, 0);
                check(h.level().addFreshEntity(e), "spawn " + id);
                if (id == 13) susceptible = e;
                else immune = e;
            }
            Hero.learn(g, 35, true);
            Hero.addMp(g, 100);
            hostMp = Hero.mp(h);
            guestMp = Hero.mp(g);
            check(guestMp >= 4, "poison cost");
            signal("targets");
            serverPhase++;
        } else if (serverPhase == 2 && seen("hostPoison") && seen("guestPoison")) {
            check(!immune.statesNow().contains(2), "poison through immunity");
            check(Hero.mp(h) == hostMp && Hero.mp(g) == guestMp - 4, "one group cost for guest");
            LogUtils.getLogger().info("PAIR E13={} E42={} guest MP {} -> {}", susceptible.statesNow(),
                    immune.statesNow(), guestMp, Hero.mp(g));
            signal("poisonVerified");
            serverPhase++;
        }
    }

    private static void poisonClient(Minecraft mc) {
        String role = host ? "host" : "guest";
        if (seen(role + "Poison")) {
            var result = dev.bs2mc.net.HeroPayload.shown;
            if (result != null && result.mp() == initialMp - (host ? 0 : 4))
                finishEncounter(mc, role, "poisonVerified");
            return;
        }
        var hud = dev.bs2mc.net.HeroPayload.shown;
        var bar = dev.bs2mc.net.MenuPayload.hotbar;
        if (!seen("targets") || hud == null || bar.size() != 9) return;
        int slot = mc.player.getInventory().getSelectedSlot();
        int binding = bar.get(slot).binding();
        var area = mc.player.getBoundingBox().inflate(12);
        if (!seen(role + "Ready")) {
            mc.player.setYRot(180);
            mc.player.setXRot(6);
            if (mc.level.getEntitiesOfClass(Bs2Enemy.class, area).size() != 2 || ++reading < 35) return;
            initialMp = hud.mp();
            if (!host) ClientPacketDistributor.sendToServer(new dev.bs2mc.net.UseItemPayload(slot, binding, POISON_BINDING));
            signal(role + "Ready");
        } else if (!host && binding == POISON_BINDING && seen("hostReady") && !seen("cast")) {
            ClientPacketDistributor.sendToServer(new dev.bs2mc.net.UseItemPayload(slot, binding, -1));
            signal("cast");
        } else if (seen("cast")) {
            var effects = mc.level.getEntitiesOfClass(AnimEntity.class, area, e -> e.animation() == 299);
            if (effects.size() < 2 || effects.getFirst().tickCount < 5) return;
            check(effects.size() == 2 && effects.get(0).targetId() != effects.get(1).targetId(), "two distinct effects");
            for (var fx : effects) {
                var target = mc.level.getEntity(fx.targetId());
                check(target instanceof Bs2Enemy && fx.position().distanceTo(target.position().add(0, fx.offset(target), 0)) < .1,
                        "animation anchor");
            }
            DevShotClient.shot(mc, "poison");
            signal(role + "Poison");
            age = 0;
        }
    }

    private static int lastRow;
    private static void liftServer(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        var state = StoryState.get(server);
        if (serverPhase == 1) {
            if (g == null || !seen("guestWorld")) return;
            h.setGameMode(GameType.ADVENTURE);
            g.setGameMode(GameType.ADVENTURE);
            state.setSw(9, true);
            state.setSw(10, false);
            state.setSw(14, false);
            MapWorld.transfer(server, 23, 31, 9, 6);
            serverPhase++;
            return;
        }
        if (serverPhase != 2 || !seen("guestWalk")) return;
        check(g != null, "guest left the lift");
        var map = MapWorld.ensure(h.level(), 23);
        int row = map.cellY(h.getBlockZ());
        if (row < 10 && lastRow == 0) return;
        check(row >= lastRow && row <= 77, "lift reversed or overshot " + row);
        check(map.cellX(h.getBlockX()) == 33 && map.cellX(g.getBlockX()) == 33
                && row == map.cellY(g.getBlockZ()), "separate platforms " + row);
        check(Math.abs(h.getY() - g.getY()) < .1 && h.distanceTo(g) > .6 && h.distanceTo(g) < 1.5,
                "passenger distance " + h.distanceTo(g));
        if (row != lastRow) {
            check(row == (lastRow == 0 ? 10 : lastRow + 1), "missed row " + row);
            lastRow = row;
            if (row == 40) signal("sharedRide");
        }
        if (row != 77 || !seen("hostLanding") || !seen("guestLanding")) return;
        check(!state.sw(9) && state.sw(10) && h.isAlive() && g.isAlive(), "bottom landing");
        signal("liftVerified");
        serverPhase++;
    }

    private static void liftClient(Minecraft mc, MapLayout map) {
        if (map == null || map.mapId() != 23) return;
        String role = host ? "host" : "guest";
        int x = map.cellX(mc.player.getBlockX()), row = map.cellY(mc.player.getBlockZ());
        if (!seen(role + "Board")) {
            if (x != 31 || row != 9 || ++reading < 30) return;
            signal(role + "Board");
            reading = age = 0;
        } else if (!host && !seen("guestWalk") && seen("hostBoard")) {
            mc.player.setYRot(-90);
            mc.options.keyUp.setDown(true);
            signal("guestWalk");
        } else if (row > 9) {
            if (!host) mc.options.keyUp.setDown(false);
            if (row >= 20 && row <= 65 && !seen(role + "Ride")) {
                DevShotClient.shot(mc, "ride");
                signal(role + "Ride");
            }
            if (row != 77 || x != 33 || ++reading < 30) return;
            if (!seen(role + "Landing")) {
                check(seen(role + "Ride"), "missed ride");
                DevShotClient.shot(mc, "landing");
                signal(role + "Landing");
                age = 0;
            }
            finishEncounter(mc, role, "liftVerified");
        }
    }

    private static void parkServer(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        if (serverPhase == 4 || g == null && serverPhase == 1) return;
        check(g != null && !h.getUUID().equals(g.getUUID()), "two park players");
        var state = StoryState.get(server);
        if (serverPhase == 1) {
            if (!seen("guestWorld")) return;
            h.setGameMode(GameType.ADVENTURE);
            g.setGameMode(GameType.ADVENTURE);
            MapWorld.transfer(server, 6, 2, 48, 6);
            var map = MapWorld.ensure(h.level(), 6);
            hostStart = new Vec3(map.ox() + 5 * MapLayout.BLOCKS + 1, map.top(5, 48) + 1, g.getZ());
            check(MapWorld.hasStandingRoom(h, h.level(), hostStart), "park host placement");
            h.teleportTo(hostStart.x, hostStart.y, hostStart.z);
            MapWorld.arrived(h, map, 5, 48);
            parkSteps = state.steps();
            serverPhase++;
            return;
        }
        check(h.level().dimension() == MapWorld.WONDERLAND && g.level() == h.level(), "same world");
        check(!PlaytestMode.active(h) && !PlaytestMode.active(g), "god mode");
        check(h.position().distanceToSqr(hostStart) < 0.001, "host displaced");
        check(state.var(11) == 0 && !state.sw(182) && !state.sw(67), "park story changed");
        var map = MapWorld.ensure(h.level(), 6);
        int x = map.cellX(g.getBlockX());
        check(map.cellY(g.getBlockZ()) == 48, "guest left row 48");
        if (serverPhase == 2 && x == 74) {
            check(seen("walking"), "guest crossed before walking");
            signal("eastBank");
            serverPhase++;
        } else if (serverPhase == 3 && seen("hostAfter") && seen("guestAfter")) {
            check(x == 73 || x == 74, "guest left east bank");
            int steps = state.steps() - parkSteps;
            LogUtils.getLogger().info("PAIR map6 host 5,48 guest {},48 steps={} V11={} S182={} S67={}",
                    x, steps, state.var(11), state.sw(182), state.sw(67));
            check(steps == 75 + 2 - x, "party step count");
            signal("parkVerified");
            serverPhase++;
        }
    }

    // Sample the renderer after WorldAtmosphere, including when the guest disables the effect.
    private static void parkFog(ViewportEvent.RenderFog event) {
        if (!(event.getEnvironment() instanceof net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment)) return;
        var pos = event.getCamera().blockPosition();
        var map = ClientMaps.at(pos.getX(), pos.getZ());
        if (map == null || map.mapId() != 6) return;
        var color = event.getFogData().color;
        boolean mist = color.x == 0.135F && color.y == 0.175F && color.z == 0.178F;
        check(mist == host, "local park mist " + color);
        parkFogFrames++;
    }

    private static void parkClient(Minecraft mc, MapLayout map) {
        String role = host ? "host" : "guest";
        if (map == null || map.mapId() != 6) return;
        int x = map.cellX(mc.player.getBlockX()), y = map.cellY(mc.player.getBlockZ());
        boolean before = !seen(role + "West");
        if (before) {
            if (x != (host ? 5 : 2) || y != 48) return;
        } else if (!seen("walking")) {
            if (!host && seen("hostWest")) {
                mc.player.setYRot(90);
                mc.options.keyUp.setDown(true);
                signal("walking");
            }
            return;
        } else if (!host && x < 70) {
            return;
        } else {
            if (!host) mc.options.keyUp.setDown(false);
            if (!seen("eastBank")) return;
            check(y == 48 && (host ? x == 5 : x == 73 || x == 74), "park client position");
            if (seen(role + "After")) {
                finishEncounter(mc, role, "parkVerified");
                return;
            }
        }
        if (reading++ == 0) parkFogFrames = 0;
        if (reading < 50 || parkFogFrames < 5 || mc.levelRenderer.countRenderedSections() < 2) return;
        LogUtils.getLogger().info("PAIR {} map6 {},{} mist={} frames={}", role, x, y, host, parkFogFrames);
        DevShotClient.shot(mc, before ? "west" : "after");
        signal(role + (before ? "West" : "After"));
        reading = age = 0;
    }

    // Direct positioning only. Real patrols must notice different players and start their own events.
    private static void placeGuest(ServerPlayer guest, int x, int y) throws IOException {
        var map = MapWorld.ensure(guest.level(), 51);
        var at = new Vec3(map.ox() + x * 2 + 1, map.top(x, y) + 1, map.oz() + y * 2 + 1);
        check(MapWorld.hasStandingRoom(guest, guest.level(), at), "guest placement " + y);
        guest.teleportTo(at.x, at.y, at.z);
    }

    private static boolean encounterTick(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        if (serverPhase == 1 && (g == null || !seen("guestWorld"))) return false;
        if (serverPhase > 4) return false;
        check(g != null && !h.getUUID().equals(g.getUUID()), "two connected players");
        var state = StoryState.get(server);
        if (escape && serverPhase > 1) return escapeTick(server, h, g, state);
        switch (serverPhase) {
            case 1 -> {
                check(!StoryRunner.busy() && !state.sw(28) && state.var(39) == 0, "fresh patrol world");
                h.setGameMode(GameType.ADVENTURE);
                g.setGameMode(GameType.ADVENTURE);
                Hero.addGold(h, 41 - Hero.of(h).gold());
                Hero.addGold(g, 73 - Hero.of(g).gold());
                if (escape) {
                    hostExp = Hero.of(h).exp();
                    guestExp = Hero.of(g).exp();
                    if (escapeBoth) {
                        MapWorld.transfer(server, 51, 18, 33, 8);
                        placeGuest(g, 38, 30);
                    } else {
                        MapWorld.transfer(server, 51, 38, 34, 8);
                        placeGuest(g, 38, 30);
                    }
                } else {
                    MapWorld.transfer(server, 51, 18, 33, 8);
                    placeGuest(g, 18, 38);
                }
            }
            case 2 -> {
                if (!StoryRunner.battling(51, 14)) return false;
                check(state.battleFor(51, 14).troop() == 1 && state.additionalBattles().isEmpty()
                        && StoryRunner.where().endsWith(h.getUUID().toString()), "host triggered 51/e14");
                signal("firstPatrol");
                placeGuest(g, 18, 28);
            }
            case 3 -> {
                if (!seen("hostPatrols") || !seen("guestPatrols")) return false;
                check(StoryRunner.battling(51, 14) && StoryRunner.battling(51, 16)
                        && state.battleFor(51, 14).troop() == 1 && state.battleFor(51, 16).troop() == 4
                        && state.additionalBattles().size() == 1 && StoryRunner.where().endsWith(g.getUUID().toString()),
                        "guest triggered 51/e16 while host patrol active");
                check(!PartyDeath.downed(g) && !PartyDeath.downed(h) && !PartyDeath.ghost(g) && !PartyDeath.ghost(h),
                        "both alive before simulated defeat");
                for (var player : new ServerPlayer[] {h, g}) {
                    for (int hit = 0; hit < 20 && !PartyDeath.ghost(player); hit++)
                        check(PartyDeath.died(player), "simulated lethal hit");
                    check(PartyDeath.ghost(player) && Hero.of(player).gold() == 0, "personal stain");
                }
                signal("patrolWipe");
            }
            case 4 -> {
                if (!seen("hostLibrary") || !seen("guestLibrary") || StoryRunner.busy()) return false;
                check(state.battle() == null && state.additionalBattles().isEmpty(), "no surviving battles");
                check(state.sw(28) && state.var(39) == 1 && state.var(31) == 101, "one CE11");
                var map = MapWorld.ensure(server.getLevel(MapWorld.WONDERLAND), 101);
                for (var p : server.getPlayerList().getPlayers())
                    check(!p.isSpectator() && !PartyDeath.ghost(p) && p.level().dimension() == MapWorld.WONDERLAND
                            && map.covers(p.getBlockX(), p.getBlockZ()), "revived in Library");
                check(spawnedOne == 1 && spawnedFive == 1, "server spawns E1=" + spawnedOne + " E5=" + spawnedFive);
                signal("patrolVerified");
            }
        }
        return true;
    }

    private static boolean escapeTick(MinecraftServer server, ServerPlayer h, ServerPlayer g, StoryState state) throws IOException {
        switch (serverPhase) {
            case 2 -> {
                if (escapeBoth && !seen("firstPatrol")) {
                    if (!StoryRunner.battling(51, 14)) return false;
                    check(StoryRunner.where().endsWith(h.getUUID().toString()), "host owns e14");
                    // The patrol is already walking while the host waits for e14.
                    int[] cell = EventMotion.cell(51, 15);
                    if (cell == null) return false;
                    LogUtils.getLogger().info("PAIR e15 contact at {},{}", cell[0], cell[1]);
                    placeGuest(g, cell[0], cell[1]);
                    guestMovedAt = server.getTickCount();
                    signal("firstPatrol");
                    return false;
                }
                if (escapeBoth) check(server.getTickCount() - guestMovedAt < 160,
                        "e15 did not engage, guest at " + g.blockPosition()
                                + ", e15 " + java.util.Arrays.toString(EventMotion.cell(51, 15)) + ", story " + StoryRunner.where());
                if (!StoryRunner.battling(51, 15) || state.battleFor(51, 15) == null) return false;
                check(state.battleFor(51, 15).troop() == 3 && !state.self(51, 15, "B"), "51/e15 started");
                if (escapeBoth) {
                    check(StoryRunner.battling(51, 14) && state.battleFor(51, 14).troop() == 1
                            && state.additionalBattles().size() == 1
                            && StoryRunner.where().endsWith(g.getUUID().toString()), "two live patrols before door");
                    placeGuest(g, 38, 30);
                    signal("twoPatrols");
                }
                signal("troop3");
            }
            case 3 -> {
                if (!seen("guestExamine") || !StoryRunner.where().startsWith("map 51 event 20 ")) return false;
                check(StoryRunner.where().endsWith(g.getUUID().toString()) && state.self(51, 15, "B")
                        && !state.self(51, 15, "D"), "guest owns e20 after escape branch");
                if (escapeBoth) check(state.self(51, 14, "B") && !state.self(51, 14, "D")
                        && state.additionalBattles().isEmpty(), "other patrol escaped before transfer");
                signal("guestDoor");
            }
            case 4 -> {
                if (!seen("host54") || !seen("guest54") || StoryRunner.busy()) return false;
                var map = MapWorld.ensure(server.getLevel(MapWorld.WONDERLAND), 54);
                for (var p : server.getPlayerList().getPlayers()) {
                    check(p.level().dimension() == MapWorld.WONDERLAND && !p.isSpectator() && !PartyDeath.downed(p)
                            && map.cellX(p.getBlockX()) == 10 && map.cellY(p.getBlockZ()) == 19, "server arrival 54");
                }
                check(state.battle() == null && state.additionalBattles().isEmpty() && !state.self(51, 15, "D"),
                        "no surviving fight or victory");
                check(Hero.of(h).gold() == 41 && Hero.of(g).gold() == 73
                        && Hero.of(h).exp() == hostExp && Hero.of(g).exp() == guestExp, "no escape rewards");
                signal("escapeVerified");
            }
        }
        return true;
    }

    private static void escapeClient(Minecraft mc, int id) {
        String role = host ? "host" : "guest";
        if (!seen(role + "Combat")) {
            int expected = escapeBoth && host ? 1 : 3;
            if (id != 51 || !seen("troop3") || mc.level.getEntitiesOfClass(Bs2Enemy.class,
                    mc.player.getBoundingBox().inflate(24), e -> e.isAlive() && e.enemyId() == expected).isEmpty()) return;
            if (!host) {
                var map = ClientMaps.find(51);
                if (map.cellX(mc.player.getBlockX()) != 38 || map.cellY(mc.player.getBlockZ()) != 30) return;
                mc.player.setYRot(180);
                mc.player.setXRot(40);
            }
            if (++reading < 6) return;
            DevShotClient.shot(mc, "combat");
            signal(role + "Combat");
        } else if (!host && !seen("guestExamine")) {
            if (!seen("hostCombat") || mc.screen != null) return;
            check(id == 51, "guest still on 51");
            signal("guestExamine");
            ClientPacketDistributor.sendToServer(StoryInputPayload.examine());
        } else if (!seen(role + "54")) {
            if (id != 54 || !seen("guestDoor")) return;
            var map = ClientMaps.find(54);
            if (map.cellX(mc.player.getBlockX()) != 10 || map.cellY(mc.player.getBlockZ()) != 19) return;
            DevShotClient.shot(mc, "escape");
            signal(role + "54");
            age = 0;
        } else finishEncounter(mc, role, "escapeVerified");
    }

    private static void patrolClient(Minecraft mc, int id, boolean story, StoryPayload msg) {
        String role = host ? "host" : "guest";
        if (!seen(role + "Patrols")) {
            if (id != 51 || !seen("firstPatrol")) return;
            int one = 0, five = 0;
            for (var e : mc.level.getEntitiesOfClass(Bs2Enemy.class, mc.player.getBoundingBox().inflate(32))) {
                if (!e.isAlive()) continue;
                if (e.enemyId() == 1) one++;
                if (e.enemyId() == 5) five++;
            }
            check(one <= 1 && five <= 1, "duplicate patrol on client");
            if (one != 1 || five != 1 || ++reading < 4) return;
            DevShotClient.shot(mc, "patrols");
            signal(role + "Patrols");
        } else if (!seen(role + "Defeat")) {
            if (!seen("patrolWipe") || !story) return;
            check(id == 51 && msg.choices().isEmpty() && msg.text().equals(StoryData.common(11).list().get(27).s(0)),
                    "CE11 death message");
            if (msg.canAnswer() && !seen("readerCE11-" + msg.prompt())) return;
            DevShotClient.shot(mc, "defeat");
            if (msg.canAnswer()) answer(msg);
            else signal("readerCE11-" + msg.prompt());
            signal(role + "Defeat");
        } else if (!seen(role + "Library")) {
            if (id != 101 || story || mc.player.isSpectator()) return;
            DevShotClient.shot(mc, "library");
            signal(role + "Library");
            age = 0;
        } else finishEncounter(mc, role, "patrolVerified");
    }

    private static void finishEncounter(Minecraft mc, String role, String verified) {
        if (age >= 25 && seen(verified) && (!host || seen("guestDone")) && !seen(role + "Done")) {
            signal(role + "Done");
            mc.stop();
        }
    }

    /** Keep the troop interpreter, transformation, death callback, loot and exit event in the loop. */
    private static boolean victoryTick(MinecraftServer server, ServerPlayer h, ServerPlayer g) throws IOException {
        var state = StoryState.get(server);
        switch (serverPhase) {
            case 4 -> {
                if (g == null || !seen("hostReady") || !seen("guestReady") || StoryRunner.busy()) return false;
                check(!state.sw(56) && state.var(11) == 0 && state.count('i', 273) == 0, "fresh first boss");
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(h), "bs2 god on");
                check(PlaytestMode.active(h) && !PlaytestMode.active(g), "god mode belongs only to the host");
                MapWorld.transfer(server, 52, 18, 27, 8);
                var event = StoryData.event(52, 23);
                check(StoryRunner.engage(h, 52, event, state.page(52, event)), "start 52/e23");
            }
            case 5 -> {
                var battle = state.battle();
                if (g == null || battle == null) return false;
                check(battle.map() == 52 && battle.event() == 23 && battle.troop() == 174, "T174");
                if (beast == null) {
                    var found = h.level().getEntitiesOfClass(Bs2Enemy.class, h.getBoundingBox().inflate(32),
                            e -> e.isAlive() && e.enemyId() == 185 && e.immortal());
                    if (found.isEmpty()) return false;
                    check(found.size() == 1, "one immortal E185");
                    beast = found.getFirst();
                }
                if (!seen("combatBagVerified") && !checkCombatBag(server, h, state)) return false;
                // A lethal hit, then additional hits on the downed player until the normal ghost transition.
                if (!PartyDeath.ghost(g)) {
                    check(PartyDeath.died(g), "guest death");
                    return false;
                }
                check(g.isSpectator() && !PartyDeath.downed(g) && Hero.of(g).gold() == 0, "guest stain");
                signal("ghost52");
                beast.hurtServer(h.level(), h.damageSources().playerAttack(h), 1.0F);
                check(beast.isAlive() && beast.hpPercent() <= 1, "god strike preserves the immortal form");
            }
            case 6 -> {
                check(beast.isAlive(), "E185 must transform before death");
                if (beast.enemyId() != 184 || beast.immortal()) return false;
                beast.hurtServer(h.level(), h.damageSources().playerAttack(h), 1.0F);
                if (beast.isAlive()) return false;
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(h), "bs2 god off");
                check(!PlaytestMode.active(h), "god mode off");
                beast = null;
                signal("boss184");
            }
            case 7 -> {
                if (g != null || !seen("leftVictory")) return false;
                check(state.sw(56) && state.var(11) == 0 && state.count('i', 273) == 1, "loot before CE12 answer");
                signal("returnVictory");
            }
            case 8 -> {
                if (g == null || !seen("ghostRejoined")) return false;
                check(g.getUUID().equals(guestId) && PartyDeath.ghost(g) && g.isSpectator(), "ghost after login");
                check(StoryRunner.busy() && state.var(11) == 0 && state.count('i', 273) == 1, "unchanged victory");
                signal("allowVictoryAnswer");
            }
            case 9 -> {
                if (g == null || StoryRunner.busy() || !seen("ghostClosed")) return false;
                LogUtils.getLogger().info("PAIR after T174: host={} guest={} I273={} V11={}",
                        Hero.of(h).gold(), Hero.of(g).gold(), state.count('i', 273), state.var(11));
                check(state.sw(56) && !state.sw(7) && state.var(11) == 1, "52/e23 victory branch");
                check(state.count('i', 273) == 1 && Hero.of(h).gold() == 5041, "one E184 reward");
                MapWorld.transfer(server, 52, 18, 7, 8);
                var door = StoryData.event(52, 18);
                check(StoryRunner.engage(h, 52, door, state.page(52, door)), "north door");
            }
            case 10 -> {
                if (g == null || !seen("host2") || !seen("guest2")) return false;
                var map = MapWorld.ensure(server.getLevel(MapWorld.WONDERLAND), 2);
                for (var p : server.getPlayerList().getPlayers())
                    check(p.level().dimension() == MapWorld.WONDERLAND && map.covers(p.getBlockX(), p.getBlockZ()), "map 2");
                check(PartyDeath.ghost(g) && g.isSpectator(), "ghost after transfer");
                check(state.var(11) == 1 && state.count('i', 273) == 1, "no duplicate progression or loot");
                g.teleportTo(g.getX(), h.getY() + 8, g.getZ());
                signal("victoryVerified");
            }
            case 11 -> {
                if (g != null || !seen("leftAir")) return false;
                var map = MapWorld.ensure(h.level(), 2);
                var origin = h.blockPosition();
                check(MapWorld.hasStandingRoom(h, h.level(), Vec3.atBottomCenterOf(origin)), "standing room at test camp");
                PartyDeath.rested(h); // Isolate rest semantics without opening another travel menu.
                restingPoint = Vec3.atBottomCenterOf(origin);
                for (int[] offset : new int[][] {{0, 3}, {0, -3}, {3, 0}, {-3, 0}, {2, 2}, {-2, -2}}) {
                    var step = origin.offset(offset[0], 0, offset[1]);
                    Vec3 at = Vec3.atBottomCenterOf(step);
                    if (map.covers(step.getX(), step.getZ()) && MapWorld.hasStandingRoom(h, h.level(), at)) {
                        h.teleportTo(at.x, at.y, at.z);
                        break;
                    }
                }
                check(h.position().distanceToSqr(restingPoint) > 4, "host left the test camp");
                signal("afterRest");
            }
            case 12 -> {
                if (g == null) return false;
                check(!PartyDeath.ghost(g) && !g.isSpectator(), "offline rest did not revive guest");
                check(g.level() == h.level() && g.position().distanceToSqr(restingPoint) < 0.01,
                        "returned to a point other than the recorded camp");
                check(g.distanceToSqr(h) > 4, "revived beside the host after they left the camp");
                check(state.var(11) == 1 && state.count('i', 273) == 1, "duplicate rewards on revival");
                signal("revived");
            }
            default -> { return false; }
        }
        return true;
    }

    private static boolean checkCombatBag(MinecraftServer server, ServerPlayer h, StoryState state) {
        if (!seen("combatBag")) {
            state.add('i', 3, 2);
            state.add('i', 30, 1);
            h.setHealth(h.getMaxHealth() * 0.5F);
            healthBeforeBag = h.getHealth();
            var bleed = Bs2Game.state(61);
            check(bleed != null, "blood loss data");
            PlayerStates.add(h.level(), h, bleed, h.getRandom());
            signal("combatBag");
            return false;
        }
        if (!seen("combatBagClicked")) return false;
        if (firstBagClick < 0) firstBagClick = server.getTickCount();
        // The marker is written by the client before the two packets are necessarily handled.
        int elapsed = server.getTickCount() - firstBagClick;
        if (elapsed < 10 || (state.count('i', 3) == 2 && elapsed < 100)) return false;
        float expected = Math.min(h.getMaxHealth(), healthBeforeBag + (float) (0.3 * Hero.pharmacology(h) * h.getMaxHealth()));
        LogUtils.getLogger().info("PAIR blood vial: expected HP {}, actual {}, blood loss {}, vials {}",
                expected, h.getHealth(), PlayerStates.has(h, 61), state.count('i', 3));
        check(Math.abs(h.getHealth() - expected) < 0.01 && !PlayerStates.has(h, 61), "blood vial healed and removed blood loss");
        check(state.count('i', 3) == 1 && state.count('i', 30) == 1, "combat bag consumed exactly one vial despite duplicate input");
        signal("combatBagVerified");
        return true;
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

    private static boolean ghostTick(Minecraft mc, int id, StoryPayload msg, boolean story) {
        switch (phase) {
            case 9 -> {
                if (!seen("hostVictory") || ++reading < 30) return false;
                check(id == 52 && mc.player.isSpectator() && story && !msg.canAnswer()
                        && seen("victory-" + msg.prompt()), "ghost missing CE12 or allowed to answer");
                if (reading == 30) DevShotClient.shot(mc, "ghostVictory");
                if (reading < 50) return false;
                first = msg.prompt();
                disconnect(mc);
                signal("leftVictory");
                reading = 0;
            }
            // Phase 10 reconnects only once the server has observed the disconnect.
            case 11 -> {
                if (++reading < 40) return false;
                // TalkKey resets the packet count on disconnect.
                check(StoryPayload.received > 0 && id == 52 && mc.player.isSpectator()
                        && story && !msg.canAnswer() && msg.prompt() == first, "missing or changed CE12 after rejoin");
                DevShotClient.shot(mc, "ghostRejoined");
                // Try the correct prompt from the wrong player. The server must reject it.
                ClientPacketDistributor.sendToServer(new StoryInputPayload(false, 0, "", first));
            }
            case 12 -> {
                if (age < 40) return false;
                check(story && !msg.canAnswer() && msg.prompt() == first, "ghost advanced CE12");
                signal("ghostRejoined");
            }
            case 13 -> {
                if (story || msg == null || !msg.close()) return false;
                signal("ghostClosed");
                reading = 0;
            }
            case 14 -> {
                if (id != 2 || ++reading < 25) return false;
                check(mc.player.isSpectator(), "client ghost after transfer");
                DevShotClient.shot(mc, "ghost2");
                signal("guest2");
            }
            case 15 -> {
                if (age < 25 || !seen("victoryVerified")) return false;
                disconnect(mc);
                signal("leftAir");
            }
            case 17 -> {
                if (age < 40 || !seen("revived") || id != 2) return false;
                check(!mc.player.isSpectator(), "client still a ghost after rest");
                DevShotClient.shot(mc, "revived");
                signal("guestDone");
                mc.stop();
            }
            default -> { return false; }
        }
        return true;
    }

    private static void watchBird(Minecraft mc, int map) {
        String role = host ? "host" : "guest";
        if (!seen(role + "Exit")) {
            if (map == 52 && ++reading >= 35) {
                signal(role + "Exit");
                reading = 0;
            }
            return;
        }
        if (map != 2) return;
        if (age % 20 == 0) LogUtils.getLogger().info("PAIR {} at {} tracking={}", role,
                mc.player.blockPosition(), dev.bs2mc.client.ScreenFx.tracking());
        boolean tracking = dev.bs2mc.client.ScreenFx.tracking();
        if (!seen(role + "Track")) {
            if (tracking && ++reading >= 8) {
                check(mc.levelRenderer.countRenderedSections() >= 2, "street geometry missing");
                DevShotClient.shot(mc, "track");
                signal(role + "Track");
                reading = 0;
            }
        } else if (!seen("guestTurn")) {
            check(tracking, "camera released before guest turn");
            if (!host && seen("hostTrack") && ++reading >= 5) {
                mc.player.setYRot(mc.player.getYRot() + 20);
                signal("guestTurn");
                reading = 0;
            }
        } else if (!host && !seen("guestFree")) {
            if (++reading < 5) return;
            check(!tracking, "guest did not release camera");
            DevShotClient.shot(mc, "turn");
            signal("guestFree");
        } else if (host && !seen("hostContinues")) {
            if (!seen("guestFree")) return;
            check(tracking, "host lost bird when guest turned");
            DevShotClient.shot(mc, "turn");
            signal("hostContinues");
        } else if (host && !seen("hostFree")) {
            if (tracking) return;
            signal("hostFree");
        } else if (seen("flightVerified")) {
            check(!tracking, "camera grabbed again");
            if (!seen(role + "View")) {
                DevShotClient.shot(mc, "free");
                signal(role + "View");
                age = 0;
            }
            finishEncounter(mc, role, "flightVerified");
        }
    }

    static void tick(Minecraft mc) {
        if (seen("abort")) { mc.stop(); return; }
        age++;
        if (age % 200 == 0) LogUtils.getLogger().info("PAIR waiting phase {} screen {} message {}", phase,
                mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), StoryPayload.received);
        if (!host && (phase == 0 || phase == 6 || phase == 10 || (victory && phase == 16))) {
            String ready = phase == 0 ? "local" : phase == 6 ? "host52"
                    : phase == 16 ? "afterRest" : victory ? "returnVictory" : "death";
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || !seen(ready)) return;
            connect(mc);
            phase++; age = 0;
            return;
        }
        if (mc.player == null || mc.level == null) return;
        if (host && victory && seen("combatBag") && !seen("combatBagClicked")) {
            if (mc.screen instanceof MenuScreen screen) {
                var menu = screen.displayed();
                check(menu.window().equals("combat_items") && menu.entries().size() == 1
                        && menu.entries().getFirst().icon() == 649 && menu.entries().getFirst().enabled(), "combat recovery rows");
                if (++bagReading < 10) return;
                DevShotClient.shot(mc, "combatBag");
                var pick = new MenuPickPayload(menu.kind(), 0);
                ClientPacketDistributor.sendToServer(pick);
                ClientPacketDistributor.sendToServer(pick);
                signal("combatBagClicked");
            } else if (mc.screen == null && !seen("combatBagOpened")) {
                ClientPacketDistributor.sendToServer(new MenuPickPayload("hero", -2));
                signal("combatBagOpened");
            }
            return;
        }
        if (mc.screen != null && !(mc.screen instanceof StoryScreen)) return;
        var map = ClientMaps.at(mc.player.getBlockX(), mc.player.getBlockZ());
        int id = map == null ? 0 : map.mapId();
        var msg = StoryPayload.latest;
        boolean story = mc.screen instanceof StoryScreen && msg != null && !msg.close();
        if (hands && phase >= (host ? 1 : 2)) {
            if (id == 153) handsClient(mc);
            return;
        }
        if (poison && phase >= (host ? 1 : 2)) {
            if (id == 153) poisonClient(mc);
            return;
        }
        if (lift && phase >= (host ? 1 : 2)) {
            liftClient(mc, map);
            return;
        }
        if (park && phase >= (host ? 1 : 2)) {
            parkClient(mc, map);
            return;
        }
        if (heal && phase >= (host ? 1 : 2)) {
            String role = host ? "host" : "guest";
            var hud = dev.bs2mc.net.HeroPayload.shown;
            var bar = dev.bs2mc.net.MenuPayload.hotbar;
            if (id != 51 || hud == null || bar.size() != 9 || !seen("wounds")) return;
            int slot = mc.player.getInventory().getSelectedSlot();
            int current = bar.get(slot).binding();
            if (!seen(role + "Wounded")) {
                if (mc.player.getHealth() != 2 || (!host && hud.mp() < 12)) return;
                initialMp = hud.mp();
                signal(role + "Wounded");
                if (!host) ClientPacketDistributor.sendToServer(new dev.bs2mc.net.UseItemPayload(slot, current, 63));
            } else if (!host && !seen("cast") && current == 63 && seen("hostWounded")) {
                ClientPacketDistributor.sendToServer(new dev.bs2mc.net.UseItemPayload(slot, current, -1));
                signal("cast");
            } else if (!seen(role + "Healed")) {
                if (!seen("cast") || mc.player.getHealth() <= 2 || hud.mp() != initialMp - (host ? 0 : 12)) return;
                if (++healedTicks < 10) return; // Give the HUD time to render the new values.
                LogUtils.getLogger().info("PAIR {} HP 2 -> {}, MP {} -> {}", role, mc.player.getHealth(), initialMp, hud.mp());
                DevShotClient.shot(mc, "healed");
                signal(role + "Healed");
                age = 0;
            } else finishEncounter(mc, role, "healVerified");
            return;
        }
        if (flyover && phase >= (host ? 1 : 2)) {
            watchBird(mc, id);
            return;
        }
        if ((patrols || escape) && phase >= (host ? 1 : 2)) {
            if (escape) escapeClient(mc, id);
            else patrolClient(mc, id, story, msg);
            return;
        }
        if (victory && !host && phase >= 9) {
            if (ghostTick(mc, id, msg, story)) { phase++; age = 0; }
            return;
        }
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
                if (victory) { reading = 0; signal("hostReady"); }
            }
            case 7 -> {
                if (victory) {
                    if (!seen("boss184") || !story || ++reading < 20) return;
                    check(id == 52 && msg.canAnswer() && msg.choices().isEmpty()
                            && msg.text().equals(StoryData.common(12).list().get(4).s(0)), "host CE12");
                    if (reading == 20) {
                        first = msg.prompt();
                        DevShotClient.shot(mc, "victory");
                        signal("victory-" + first);
                        signal("hostVictory");
                    }
                    if (!seen("allowVictoryAnswer")) return;
                    check(msg.prompt() == first, "host prompt changed");
                    answer(msg);
                } else if (loss) {
                    if (id != 51 || !story || !msg.canAnswer() || !msg.choices().isEmpty()) return;
                    DevShotClient.shot(mc, "death");
                    signal("death");
                }
            }
            case 8 -> {
                if (victory && id == 2 && !seen("host2")) signal("host2");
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
                if (victory) { reading = 0; signal("guestReady"); }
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
