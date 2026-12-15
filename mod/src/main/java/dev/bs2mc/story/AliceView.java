package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;

/** The first line over the meadow itself, after the full-screen illustration has faded. */
final class AliceView {
    private AliceView() {}

    static boolean reveal(Interpreter scene, int page) {
        if (scene == null || scene.mapId != 110 || scene.eventId != 8 || page < 1 || page > 3
                || !scene.awaiting()) return false;
        // cursors() points back to Show Text even though the interpreter has consumed its lines.
        var frames = scene.cursors();
        if (frames.size() != 1) return false;
        int line = frames.getFirst().index();
        var commands = StoryData.event(110, 8).pages().get(page).list();
        if (line < 1 || line >= commands.size() || commands.get(line).code() != 101) return false;
        var erase = commands.get(line - 1);
        return erase.code() == 235 && erase.i(0) == 2;
    }

    static void turn(ServerPlayer reader, MapLayout map) {
        if (map == null || map.mapId() != 110) return;
        var alice = MapEvents.live(110, 6);
        if (alice == null || alice.opacity() == 0 || alice.sheet().isEmpty()) return;
        // Aim just below her eyes so the text box at the bottom leaves her face clear.
        reader.lookAt(EntityAnchorArgument.Anchor.EYES, alice.position().add(0, 1.17 * alice.scale(), 0));
    }
}
