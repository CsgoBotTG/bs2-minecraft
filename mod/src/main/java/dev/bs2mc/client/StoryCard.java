package dev.bs2mc.client;

import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.StoryData;

import java.util.List;

/** Unvoiced full-screen messages. The ending waits for input like the original 121/e1. */
enum StoryCard {
    NONE(0), VICTORY(52), VERSE(120), COUPLET(80), TITLE(60), ENDING(0);

    final int ticks;

    StoryCard(int ticks) {
        this.ticks = ticks;
    }

    static boolean plain(StoryPayload msg) {
        return !msg.close() && msg.choices().isEmpty() && msg.cancelType() == 0;
    }

    static boolean advance(StoryPayload msg, int elapsed, int timeout, boolean ctrl) {
        return msg.canAnswer() && plain(msg) && (ctrl || timeout > 0 && elapsed >= timeout);
    }

    // VX Ace types a character per frame at 60 Hz. Preserve the waits even though the window shows all text at once.
    int timeout(StoryPayload msg) {
        if (!plain(msg)) return 0;
        if (this != NONE) return ticks;
        String text = msg.text();
        if (!text.contains("\\^")) return 0;
        boolean automatic = false, fast = false;
        int frames = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 == text.length()) {
                if (!fast && c != '\n') frames++;
                continue;
            }
            switch (text.charAt(++i)) {
                case '^' -> automatic = true;
                case '!' -> { return 0; } // an explicit input pause still needs confirmation
                case '.' -> frames += 15;
                case '|' -> frames += 60;
                case '>' -> fast = true;
                case '<' -> fast = false;
                case '\\' -> { if (!fast) frames++; }
                case 'C', 'c', 'I', 'i' -> {
                    if (!fast && Character.toUpperCase(text.charAt(i)) == 'I') frames++;
                    if (text.startsWith("[", i + 1)) {
                        int end = text.indexOf(']', i + 2);
                        if (end >= 0) i = end;
                    }
                }
            }
        }
        return automatic ? Math.max(1, (frames + 2) / 3) : 0;
    }

    static StoryCard of(StoryPayload msg, int mapId) {
        if (mapId == 121 && msg.position() == 2 && plain(msg) && !msg.adult()
                && msg.face().isEmpty() && !msg.text().isBlank()) {
            var event = StoryData.event(121, 1);
            if (event != null && !event.pages().isEmpty()) {
                var list = event.pages().getFirst().list();
                boolean afterRoll = false;
                for (int i = 0; i < list.size(); i++) {
                    var cmd = list.get(i);
                    if (cmd.code() == 117 && cmd.i(0) == 212) afterRoll = true;
                    if (afterRoll && matches(msg.text(), list, i, 101)) return ENDING;
                }
            }
        }
        return of(msg);
    }

    static StoryCard of(StoryPayload msg) {
        if (!plain(msg) || msg.adult() || msg.position() != 1 || !msg.face().isEmpty() || msg.text().isBlank()) return NONE;
        var event = StoryData.event(99, 2);
        if (event != null && !event.pages().isEmpty()) {
            var commands = event.pages().getFirst().list();
            if (matches(msg.text(), commands, 9, 101)) return VERSE;
            if (matches(msg.text(), commands, 14, 101)) return COUPLET;
            if (matches(msg.text(), commands, 17, 101)) return TITLE;
        }
        for (int id : new int[]{12, 51, 52}) {
            var ce = StoryData.common(id);
            if (ce != null && matches(msg.text(), ce.list(), 2, 101)) return VICTORY;
        }
        return NONE;
    }

    // StoryPayload has no source ID. Match every original line, including escapes, as Interpreter.message joins them.
    static boolean matches(String text, List<StoryData.Cmd> commands, int at, int code) {
        if (at >= commands.size() || commands.get(at).code() != code) return false;
        StringBuilder original = new StringBuilder();
        for (int i = at + 1; i < commands.size() && commands.get(i).code() == code + 300; i++) {
            if (!original.isEmpty()) original.append('\n');
            original.append(commands.get(i).s(0));
        }
        return text.contentEquals(original);
    }
}
