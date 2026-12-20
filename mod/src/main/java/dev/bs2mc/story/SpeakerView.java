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

    // 153/e20 is a floor trigger. The opening speaker has no portrait. Jack jumps in as
    // e19 on the first visit and stands at e37 on the rematch, with either SEN portrait.
    record Speaker(int event, String sheet, int index, double height) {}

    static Speaker jackSpeaker(StoryState story, String face) {
        if (story.sw(90)) return null;
        if (face.isBlank() && !story.sw(385) && !story.sw(386)) return new Speaker(35, "Damage2", 1, 0.48);
        if (!face.equals("ホームズ") && !face.equals("ホームズ狂")) return null;
        return new Speaker(story.sw(386) ? 37 : 19, "$ホームズ (2)", 0, 1.17);
    }

    static void turn(ServerPlayer reader, Interpreter scene, String face) {
        if (scene == null || scene.eventId <= 0 || scene.fighting()) return;
        Speaker speaker = null;
        if (scene.mapId == 153 && scene.eventId == 20) {
            speaker = jackSpeaker(StoryState.get(reader.level().getServer()), face);
            if (speaker == null) return;
        } else if (face.isBlank()) return;
        int id = speaker == null ? actor(scene.mapId, scene.eventId, face) : speaker.event();
        var npc = MapEvents.live(scene.mapId, id);
        if (npc == null || npc.opacity() == 0 || npc.isRemoved() || npc.level() != reader.level()) return;
        if (speaker != null) {
            if (!npc.sheet().equals(speaker.sheet()) || npc.index() != speaker.index()) return;
        } else if (!matches(npc.sheet(), face)) return;
        if (reader.distanceToSqr(npc) > 24 * 24 || !reader.hasLineOfSight(npc)) return;
        double height = speaker == null ? 1.17 : speaker.height();
        reader.lookAt(EntityAnchorArgument.Anchor.EYES, npc.position().add(0, height * npc.scale(), 0));
    }
}
