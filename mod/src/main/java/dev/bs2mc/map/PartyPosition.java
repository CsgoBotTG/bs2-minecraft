package dev.bs2mc.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.PartyDeath;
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
            return layout.mapId() == map && layout.top(x, y) != MapLayout.NO_TOP;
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
    public static void join(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        if (level == null) return;
        var fight = StoryState.get(server).battle();
        get(server).restore(player, level, MapPlacements.get(level).maps(), fight == null ? 0 : fight.arena());
    }

    /** Resolve the destination against the current layouts. Never move the rest of the party on login. */
    public void restore(ServerPlayer player, ServerLevel level, List<MapLayout> maps, int arena) {
        Point saved = arrival;
        int destination = arena != 0 ? arena : saved != null ? saved.map : 0;
        // Before party_position existed, the other player or a saved encounter may be our only evidence.
        Point near = ally(player, level, maps, destination);
        if (destination == 0 && near != null) destination = near.map;
        if (destination == 0) return;
        for (MapLayout m : maps) {
            if (m.mapId() != destination) continue;
            // Even on the same map, a returning ghost may have logged out above a pit or inside a wall.
            boolean reviving = PartyDeath.revivalDue(player);
            if (!reviving && player.level() == level && m.covers(player.getBlockX(), player.getBlockZ())) {
                if (saved != null && saved.valid(m) && m.cellX(player.getBlockX()) == saved.x
                        && m.cellY(player.getBlockZ()) == saved.y) MapWorld.arrived(player, m, saved.x, saved.y);
                return;
            }
            Point point = near != null ? near : saved;
            if (reviving && near == null && level.dimension() == MapWorld.WONDERLAND && arena == 0) {
                var rest = PartyDeath.Rest.get(level.getServer());
                if (rest.on(level) && m.covers(rest.pos().getX(), rest.pos().getZ())) {
                    var fire = new Point(destination, m.cellX(rest.pos().getX()), m.cellY(rest.pos().getZ()), player.getYRot());
                    if (fire.valid(m)) point = fire;
                }
            }
            if (point == null || !point.valid(m)) point = entrance(m);
            if (point != null && MapWorld.moveOne(player, level, m, point.x, point.y, point.yaw)) {
                if (saved == null || !saved.valid(m)) set(point);
                return;
            }
            break;
        }
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("command.bs2mc.no_map", destination));
        com.mojang.logging.LogUtils.getLogger().warn("BS2: could not return a player to party map {}", destination);
    }
}
