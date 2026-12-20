package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.util.List;

/** Only verified sound + jump common events can run alongside a pursuit. */
public enum RegionJump {
    FOREST(8, 195, 2), SEWER(9, 211, 4);

    private final int region, distance;
    final int common;

    RegionJump(int region, int common, int distance) {
        this.region = region;
        this.common = common;
        this.distance = distance;
    }

    static RegionJump forMap(int map) {
        return switch (map) {
            case 44, 161 -> FOREST;
            case 56 -> SEWER;
            default -> null;
        };
    }

    public static RegionJump at(MapLayout m, int x, int y) {
        var jump = forMap(m.mapId());
        return jump != null && jump.takeoff(m, x, y) ? jump : null;
    }

    boolean takeoff(MapLayout m, int x, int y) {
        if (forMap(m.mapId()) != this || m.top(x, y) == MapLayout.NO_TOP
                || m.top(x, y + distance) == MapLayout.NO_TOP || StoryData.region(m.mapId(), x, y) != region)
            return false;
        int[] call = StoryData.regionCalls(m.mapId()).get(region);
        return call != null && call[0] == common && call[1] == 0;
    }

    RObject route() {
        var ce = StoryData.common(common);
        return ce == null || ce.trigger() != 0 ? null : route(ce.list());
    }

    RObject route(List<StoryData.Cmd> list) {
        if (list.size() != 6 || list.stream().anyMatch(c -> c.indent() != 0)
                || list.get(0).code() != 250 || list.get(0).params().size() != 1
                || !(list.get(0).params().getFirst() instanceof RObject se) || !se.s("name").equals("Bow2")
                || se.i("volume") != 80 || se.i("pitch") != 100 || list.get(5).code() != 0) return null;
        var move = list.get(1);
        if (move.code() != 205 || move.i(0) != -1 || move.params().size() != 2
                || !(move.params().get(1) instanceof RObject r) || !r.b("wait") || r.b("repeat") || r.b("skippable"))
            return null;
        var steps = r.list("list");
        int[] codes = {37, 14, 38, 0};
        if (steps.size() != codes.length) return null;
        for (int i = 0; i < codes.length; i++) {
            var params = i == 1 ? List.of(0, distance) : List.of();
            if (!(steps.get(i) instanceof RObject cmd) || cmd.i("code") != codes[i]
                    || !cmd.list("parameters").equals(params)) return null;
            if (i == 3) break;
            var line = list.get(2 + i);
            if (line.code() != 505 || line.params().size() != 1 || !(line.params().getFirst() instanceof RObject copy)
                    || copy.i("code") != codes[i] || !copy.list("parameters").equals(params)) return null;
        }
        return r;
    }
}
