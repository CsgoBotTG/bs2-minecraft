package dev.bs2mc.story;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;

/** A dialogue trigger can be on the threshold, or either of two conversing NPCs. */
final class SpeakerView {
    private SpeakerView() {}

    static int actor(int map, int event, String face) {
        if (map == 21 && event == 6 && face.equals("doro")) return 3;
        if (map == 22 && (event == 3 || event == 4 || event == 6)) {
            if (face.equals("トゥダム")) return 3;
            if (face.equals("トゥディ")) return 4;
        }
        return event;
    }

    static boolean matches(String sheet, String face) {
        if (face.isBlank()) return false;
        return switch (face) {
            case "doro" -> sheet.equals("$ドロシー");
            case "トゥディ" -> sheet.equals("トゥイードルディー");
            case "トゥダム" -> sheet.equals("トゥイードルダム");
            default -> sheet.equals(face) || sheet.equals("$" + face);
        };
    }

    static void turn(ServerPlayer reader, Interpreter scene, String face) {
        if (scene == null || scene.eventId <= 0 || face.isBlank() || scene.fighting()) return;
        var npc = MapEvents.live(scene.mapId, actor(scene.mapId, scene.eventId, face));
        if (npc == null || npc.opacity() == 0 || !matches(npc.sheet(), face)
                || npc.isRemoved() || npc.level() != reader.level()
                || reader.distanceToSqr(npc) > 24 * 24 || !reader.hasLineOfSight(npc)) return;
        reader.lookAt(EntityAnchorArgument.Anchor.EYES, npc.position().add(0, 1.17 * npc.scale(), 0));
    }
}
