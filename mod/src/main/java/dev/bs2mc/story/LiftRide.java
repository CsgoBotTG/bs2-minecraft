package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import net.minecraft.world.phys.Vec3;

/** The riding cell belongs to the platform, not the last movement packet from a passenger. */
record LiftRide(int map, int x, int row) {
    static LiftRide board(int map, StoryData.Event event) {
        if (event == null) return null;
        boolean ride = switch (map) {
            case 10, 23, 55, 129 -> event.id() == 3 || event.id() == 4;
            case 330 -> event.id() == 3;
            default -> false;
        };
        return ride ? new LiftRide(map, event.x(), event.y()) : null;
    }

    /** 23/e4p1 exits after 48 steps. The parallel wait and the remaining 20 steps belong to e8. */
    static boolean interrupted(int map, StoryState state) {
        return map == 23 && state.sw(442) && !state.sw(444);
    }

    /** A cold start loses the forced route. Only 23/e8 can resume inside the shaft.
     * S9 selects the upper platform. On 330 the top is solid and the ride must restart below. */
    static int landing(int map, int x, int row, StoryState story) {
        int shaft = switch (map) {
            case 10, 55 -> 13;
            case 23, 330 -> 33;
            case 129 -> 49;
            default -> -1;
        };
        int upper = map == 23 || map == 330 ? 9 : 8;
        if (shaft < 0 || x != shaft || row < upper || row > 77) return -1;
        if (interrupted(map, story)) return row;
        if (map == 330) return 77;
        // The script enables the new landing a tick before disabling the old one.
        if (story.sw(9) && story.sw(10) && (row == upper || row == 77)) return row;
        return story.sw(9) ? upper : 77;
    }

    static LiftRide midpoint(StoryState state) {
        var platform = StoryData.event(23, 5);
        if (platform == null) return null;
        // Map events return to their initial cells on reload, even though S442 survives.
        EventMotion.place(23, platform, state.page(23, platform), 33, 58, 0);
        return new LiftRide(23, 33, 57);
    }

    LiftRide step(int dy) {
        return new LiftRide(map, x, row + dy);
    }

    Vec3 seat(MapLayout layout, int index, int count) {
        int top = layout.top(x, row);
        if (layout.mapId() != map || top == MapLayout.NO_TOP) return null;
        // The narrowest landing is one cell wide. Keep the riders clear of its walls.
        double side = count == 1 ? 0 : (index % 2 == 0 ? -0.45 : 0.45);
        // Each body still overlaps the higher half of a north-south stair.
        double depth = count <= 2 ? 0 : (index % 4 < 2 ? -0.42 : 0.28);
        return new Vec3(layout.ox() + (x + 0.5) * MapLayout.BLOCKS + side,
                top + 1.0, layout.oz() + (row + 0.5) * MapLayout.BLOCKS + depth);
    }
}
