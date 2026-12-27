package dev.bs2mc.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.PlayerRoute;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The party's last arrival, independent of its bonfire. A living player's own position wins on the same map. */
public final class PartyPosition extends SavedData {
    private record Point(int map, int x, int y, float yaw) {
        static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("map").forGetter(Point::map),
                Codec.INT.fieldOf("x").forGetter(Point::x),
                Codec.INT.fieldOf("y").forGetter(Point::y),
                Codec.FLOAT.fieldOf("yaw").forGetter(Point::yaw)
        ).apply(i, Point::new));

        boolean valid(MapLayout layout) {
            return layout.mapId() == map && (layout.top(x, y) != MapLayout.NO_TOP || MapWorld.creditsCell(layout, x, y));
        }
    }

    private static final Codec<PartyPosition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Point.CODEC.optionalFieldOf("arrival").forGetter(p -> Optional.ofNullable(p.arrival))
    ).apply(i, p -> new PartyPosition(p.orElse(null))));
    public static final SavedDataType<PartyPosition> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "party_position"), () -> new PartyPosition(null), CODEC);

    private Point arrival;

    private PartyPosition(Point point) {
        arrival = point;
    }

    public static PartyPosition get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void remember(MapLayout m, int x, int y, float yaw) {
        Point point = new Point(m.mapId(), x, y, yaw);
        // The opening's empty map 185 immediately transfers again. Never send a returning player into its void.
        set(point.valid(m) ? point : entrance(m));
    }

    private static Point entrance(MapLayout m) {
        try {
            int[] cell = MapBuilder.entrance(m.mapId());
            Point entry = new Point(m.mapId(), cell[0], cell[1], 0);
            return entry.valid(m) ? entry : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private void set(Point point) {
        if (!java.util.Objects.equals(arrival, point)) {
            arrival = point;
            setDirty();
        }
    }

    /** Direct bonfire transfers do not go through the event interpreter's Transfer Player. */
    public static void atRest(ServerLevel level, BlockPos pos, float yaw) {
        PartyPosition position = get(level.getServer());
        if (level.dimension() == MapWorld.WONDERLAND) {
            for (MapLayout m : MapPlacements.get(level).maps()) if (m.covers(pos.getX(), pos.getZ())) {
                position.remember(m, m.cellX(pos.getX()), m.cellY(pos.getZ()), yaw);
                return;
            }
        }
        position.set(null);
    }

    private static Point ally(ServerPlayer joining, ServerLevel level, List<MapLayout> maps, int map) {
        for (ServerPlayer other : level.players()) {
            if (other == joining || other.isSpectator() || !other.isAlive() || PartyDeath.downed(other)) continue;
            for (MapLayout m : maps) {
                if ((map != 0 && m.mapId() != map) || !m.covers(other.getBlockX(), other.getBlockZ())) continue;
                Point point = new Point(m.mapId(), m.cellX(other.getBlockX()), m.cellY(other.getBlockZ()), other.getYRot());
                if (point.valid(m)) return point;
            }
        }
        return null;
    }

    /** Called after vanilla placed the player, before the first touch, autorun or resumed battle. */
    public static boolean join(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        if (level == null) return false;
        var fight = StoryState.get(server).battle();
        return get(server).restore(player, level, MapPlacements.get(level).maps(), fight == null ? 0 : fight.arena());
    }

    /** Resolve the destination against the current layouts. Never move the rest of the party on login. */
    public boolean restore(ServerPlayer player, ServerLevel level, List<MapLayout> maps, int arena) {
        boolean reviving = PartyDeath.revivalDue(player);
        Point saved = arrival;
        int destination = arena != 0 ? arena : saved != null ? saved.map : 0;
        // Before party_position existed, an ally, a saved encounter or the resting place may be our only evidence.
        Point near = ally(player, level, maps, destination);
        if (destination == 0 && near != null) destination = near.map;
        var rest = PartyDeath.Rest.get(level.getServer());
        BlockPos camp = reviving && arena == 0 && rest.on(level) ? rest.pos() : null;
        if (destination == 0 && camp != null) {
            for (MapLayout map : maps) {
                if (map.covers(camp.getX(), camp.getZ())) {
                    destination = map.mapId();
                    break;
                }
            }
        }
        // Vanilla saves feet inside the shaft's invisible barriers. A live ride owns its
        // passengers, but after a server restart only the platform switches survive.
        if (!reviving && !player.isSpectator() && player.level() == level) {
            for (MapLayout m : maps) {
                if ((destination != 0 && destination != m.mapId()) || !m.covers(player.getBlockX(), player.getBlockZ())) continue;
                int x = m.cellX(player.getBlockX()), row = m.cellY(player.getBlockZ());
                // Older saves can have no arrival and the reader already falling through
                // the credits. A later transfer (notably 101) wins via destination above.
                if (MapWorld.creditsCell(m, x, row))
                    return move(player, level, m, new Point(m.mapId(), x, row, player.getYRot()), false);
                int landing = PlayerRoute.liftLanding(m.mapId(), x, row, StoryState.get(level.getServer()));
                if (landing < 0) {
                    // Even a legacy save without party_position can resume a walk on its own floor.
                    MapWorld.resumeWalking(player, m, x, row);
                    break;
                }
                if (landing == row) {
                    MapWorld.arrived(player, m, x, row);
                    return true;
                }
                if (MapWorld.moveOne(player, level, m, x, landing, player.getYRot(), true)) return true;
                break;
            }
        }
        if (destination == 0) return false;
        for (MapLayout m : maps) {
            if (m.mapId() != destination) continue;
            if (!reviving && player.level() == level && m.covers(player.getBlockX(), player.getBlockZ())) {
                if (saved != null && saved.valid(m) && m.cellX(player.getBlockX()) == saved.x
                        && m.cellY(player.getBlockZ()) == saved.y) MapWorld.arrived(player, m, saved.x, saved.y);
                return true;
            }
            // If the party is still on the same map, use the actual place where someone rested.
            // A subsequent map transfer or a saved encounter takes precedence over that camp.
            if (camp != null && m.covers(camp.getX(), camp.getZ()) && PartyDeath.returnAtRest(player, level)) return true;

            Point point = near != null ? near : saved;
            if (point == null || !point.valid(m)) point = entrance(m);
            if (move(player, level, m, point, reviving)) return true;
            if (reviving && saved != null && !saved.equals(point) && move(player, level, m, saved, true)) return true;
            if (reviving) {
                Point entry = entrance(m);
                if (entry != null && !entry.equals(point) && !entry.equals(saved) && move(player, level, m, entry, true)) return true;
            }
            break;
        }
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("command.bs2mc.no_map", destination));
        com.mojang.logging.LogUtils.getLogger().warn("BS2: could not return a player to party map {}", destination);
        return false;
    }

    private boolean move(ServerPlayer player, ServerLevel level, MapLayout map, Point point, boolean reviving) {
        if (point == null || !point.valid(map) || !MapWorld.moveOne(player, level, map, point.x, point.y, point.yaw, reviving)) return false;
        if (arrival == null || !arrival.valid(map)) set(point);
        return true;
    }
}
