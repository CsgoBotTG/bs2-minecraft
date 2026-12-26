package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/** Restore the page that actually ran, even when it has hidden itself or already transferred the party. */
record PrologueCheckpoint(int map, int event, int page, List<BattleCheckpoint.Cursor> frames) {
    static final int ABYSS_MAP = 99, ABYSS_EVENT = 2;
    static final int ABYSS_BLACKOUT = 4, ABYSS_FADE_IN = 48;
    static final Codec<PrologueCheckpoint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("map").forGetter(PrologueCheckpoint::map),
            Codec.INT.fieldOf("event").forGetter(PrologueCheckpoint::event),
            Codec.INT.fieldOf("page").forGetter(PrologueCheckpoint::page),
            BattleCheckpoint.Cursor.CODEC.listOf().fieldOf("frames").forGetter(PrologueCheckpoint::frames)
    ).apply(i, PrologueCheckpoint::new));

    // Only pages whose waits can be resumed without a live route, battle, or menu.
    static boolean supports(int map, int event, int page) {
        return switch (map) {
            case 7 -> event == 1 && (page == 0 || page == 2)
                    || event >= 3 && event <= 11 && page == 0;
            case 110 -> event == 8 && page == 0;
            case ABYSS_MAP -> abyss(map, event) && page == 0;
            // The guards move back after taking I74 but before opening the gate (S237/238).
            case 35 -> (event == 40 || event == 42) && page == 0;
            // CE198 at the forest boundary and S429 when boarding follow their respective transfers.
            case 45 -> (event == 7 || event == 8 || event == 13) && page == 0;
            case 61 -> event == 6 && page == 0;  // S41 hides the lever before V11 increases
            case 62 -> event == 84 && page == 1; // Bill's pass precedes self switch A
            case 80 -> event == 14 && page == 3; // the Duchess's ticket precedes V11 and A
            // CE212 and the ending title precede 201. The cleanup after it runs on map 101.
            case 121 -> event == 1 && page == 0;
            case 137 -> event == 13 && page == 0; // the Gryphon takes I78 before the second choice and 201
            // The bookcase cutaway hides its own autorun with S392 before returning to the Library.
            case 155 -> event == 66 && page == 0;
            case 161 -> (event == 101 || event == 111) && page == 0; // CE199 restores names back in Hanover
            default -> false;
        };
    }

    static boolean abyss(int map, int event) {
        return map == ABYSS_MAP && event == ABYSS_EVENT;
    }

    boolean bookcase() {
        return map == 155 && event == 66 && page == 0;
    }

    String description() {
        return switch (map) {
            case 7, 110, ABYSS_MAP -> "prologue";
            case 155 -> "bookcase";
            case 121 -> "credits";
            default -> "event";
        };
    }

    boolean inAbyssBlackout() {
        if (!abyss(map, event) || frames.isEmpty()) return false;
        int command = frames.getFirst().index();
        return command > ABYSS_BLACKOUT && command <= ABYSS_FADE_IN;
    }

    Interpreter resume(Interpreter.Host host) {
        if (!supports(map, event, page)) return null;
        var source = StoryData.event(map, event);
        if (source == null || page >= source.pages().size()) return null;
        var in = new Interpreter(host, map, event, source.pages().get(page).list());
        if (!in.restoreStack(frames)) return null;
        // A live opening animation cannot survive a restart. Replay only the visual lead-in
        // until S392 commits, then respect the saved pre/post-transfer position.
        if (bookcase()) {
            if (!host.state().sw(391)) return null;
            if (!host.state().sw(392)) return new Interpreter(host, map, event, source.pages().get(page).list());
        }
        return in;
    }
}
