package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.data.RObject;
import java.util.List;

/** Restore the page that actually ran, even when it has hidden itself or already transferred the party. */
record PrologueCheckpoint(int map, int event, int page, List<BattleCheckpoint.Cursor> frames,
                          int adultDepth, int adultIndent) {
    PrologueCheckpoint(int map, int event, int page, List<BattleCheckpoint.Cursor> frames) {
        this(map, event, page, frames, -1, -1);
    }

    static PrologueCheckpoint capture(Interpreter in, int page) {
        return new PrologueCheckpoint(in.mapId, in.eventId, page, in.cursors(), in.adultDepth(), in.adultIndent());
    }

    static final int ABYSS_MAP = 99, ABYSS_EVENT = 2;
    static final int ABYSS_BLACKOUT = 4, ABYSS_FADE_IN = 48;
    static final Codec<PrologueCheckpoint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("map").forGetter(PrologueCheckpoint::map),
            Codec.INT.fieldOf("event").forGetter(PrologueCheckpoint::event),
            Codec.INT.fieldOf("page").forGetter(PrologueCheckpoint::page),
            BattleCheckpoint.Cursor.CODEC.listOf().fieldOf("frames").forGetter(PrologueCheckpoint::frames),
            Codec.INT.optionalFieldOf("adult_depth", -1).forGetter(PrologueCheckpoint::adultDepth),
            Codec.INT.optionalFieldOf("adult_indent", -1).forGetter(PrologueCheckpoint::adultIndent)
    ).apply(i, PrologueCheckpoint::new));

    // On pages with a battle, setBattle takes over at 301.
    static boolean supports(int map, int event, int page) {
        // For a common event the page field identifies its root. I95 calls CE288.
        if (event == 0) return page == 288 ? map > 0 : map >= 378 && map <= 386 && (page == 354 || page == 357);
        // Each memory sets self A, waits through two fades and only then increments V10.
        if (page == 0 && memory(map, event)) return true;
        return switch (map) {
            case 1 -> event == 6 && (page == 4 || page == 5); // I68 or I47 and self C before S515
            case 2 -> event == 58 && page == 1; // V9 hides the mirror before S178 and the S7 cleanup
            case 7 -> event == 1 && (page == 0 || page == 2)
                    || event >= 3 && event <= 11 && page == 0;
            case 17 -> event == 4 && page == 0; // S395 clears before the transfer back to 9
            case 101 -> event == 11 && (page == 0 || page == 1); // CE201 resets the book before the transfer
            case 110 -> event == 8 && page == 0;
            case ABYSS_MAP -> abyss(map, event) && page == 0;
            // The guards move back after taking I74 but before opening the gate (S237/238).
            case 35 -> (event == 40 || event == 42) && page == 0;
            // CE198 at the forest boundary and S429 when boarding follow their respective transfers.
            case 45 -> (event == 7 || event == 8 || event == 13) && page == 0;
            case 53 -> event == 11 && page == 4; // V97 hides the page before the waited route and S7 cleanup
            case 61 -> event == 6 && page == 0;  // S41 hides the lever before V11 increases
            case 62 -> event == 84 && page == 1; // Bill's pass precedes self switch A
            // The Duchess's ticket precedes V11 and A. S221 hides three autoruns before S194 and S196.
            // In both approaches pepper and meat are consumed before the fade unlocks S218.
            case 80 -> event == 14 && page == 3
                    || (event == 17 || event == 20 || event == 22) && (page == 0 || page == 1 || page == 5);
            // CE212 and the ending title precede 201. The cleanup after it runs on map 101.
            case 121 -> event == 1 && page == 0;
            case 137 -> event == 13 && page == 0; // the Gryphon takes I78 before the second choice and 201
            case 140 -> event == 21 && (page == 0 || page == 2); // I56 before S560, R58 before self B
            // The bookcase cutaway hides its own autorun with S392 before returning to the Library.
            case 155 -> event == 66 && page == 0;
            case 161 -> (event == 101 || event == 111) && page == 0; // CE199 restores names back in Hanover
            case 175 -> event == 6 && page >= 0 && page <= 2;
            case 181 -> event >= 13 && event <= 43 && page == 0; // self A before V46 and I80 on each of 31 turn-ins
            case 183 -> event == 10 && page == 0; // W355 and souls before returning to 147
            case 191, 192, 291, 292 -> event == 2 && page == 0;
            case 199 -> event == 2 && page == 0; // V45 changes the page repeatedly before the return to 112
            // I95 precedes CE276, and e30 spends I47 before setting S546.
            case 202 -> event == 10 && (page == 0 || page == 1) || event == 30 && page == 0;
            case 252 -> event == 16 && page == 0; // I92 before self A
            case 261 -> event == 15 && page == 0; // cell scene and nested CE254 before S613
            case 271 -> (event == 7 || event == 11 || event == 19) && page == 0;
            case 304 -> event == 3 && page == 1; // S866 selects the shorter repeat trip before S7 and S18 are restored
            case 320 -> event == 119 && (page == 0 || page == 1); // V883 before S896, then R219 before V883
            case 327 -> event == 2 && page == 0; // self A and I190 before returning to 310
            case 348 -> event == 12 && page == 2; // I104 before self C
            case 352 -> event == 5 && page == 0; // V889 hides the autorun before S7 cleanup
            // Signal scenes turn on self A before restoring S18 and clearing S7.
            case 354, 377 -> event == 4 && page == 0;
            case 355 -> event == 5 && page == 0;
            case 376 -> (event == 4 || event == 6) && page == 0;
            case 359 -> event == 2 && page == 1; // I47 before the guard steps aside and sets S908/S906
            case 361 -> event == 3 && page == 1; // I232 before CE40 and S906
            case 373 -> event == 2 && page == 0; // V897 hides the event one wait before map 374
            case 375 -> event == 5 && page == 0; // I107 before self A
            case 378 -> event == 1 && page >= 2 && page <= 4; // S994 follows the return to 356
            case 389 -> event == 34 && page == 0; // S785 follows the jump onto the isolated tile
            case 391 -> event == 2 && page == 0;
            default -> chaosPage(map, event, page);
        } || interaction(map, event, page);
    }

    private static boolean interaction(int map, int event, int page) {
        if (page < 0) return false;
        var source = StoryData.event(map, event);
        if (source == null || page >= source.pages().size()) return false;
        var active = source.pages().get(page);
        if (page <= 1 && hidesBeforeReward(source, page, active.list())) return true;
        return active.trigger() == 0 && map != 7 && map != 110 && map != ABYSS_MAP
                && page != continuationPage(map, event) && !Bonfires.is(source) && dialogue(active.list(), true);
    }

    // Only ordinary action-button conversations. Validate the whole page, including
    // unchosen branches, once at start/resume. A direct common must itself be a leaf.
    // Menus without text, scripted input, travel and transfers have other state.
    // Optional fights take ownership at 301, including CE11 in the loss branch.
    private static boolean dialogue(List<StoryData.Cmd> list, boolean root) {
        boolean text = false, choice = false;
        for (int k = 0; k < list.size(); k++) {
            var c = list.get(k);
            switch (c.code()) {
                case 101, 105 -> text = true;
                case 102 -> choice = true;
                case 301 -> {
                    if (!root || !choice || c.indent() == 0 || c.i(0) != 0 || !c.b(3)) return false;
                }
                case 132 -> {
                    if (!root || !choice || k + 1 >= list.size()) return false;
                    int next = list.get(k + 1).code();
                    if (next != 301 && next != 0) return false;
                }
                case 601, 602, 603, 604 -> {
                    if (!root || !choice) return false;
                }
                case 111 -> {
                    if (c.i(0) >= 11 || c.i(0) == 0 && c.i(1) == 20) return false;
                }
                case 117 -> {
                    if (!root) return false;
                    if (c.i(0) == PartyDeath.DEATH_EVENT && k > 0 && list.get(k - 1).code() == 603) continue;
                    var common = StoryData.common(c.i(0));
                    if (common == null || common.trigger() != 0 || !dialogue(common.list(), false)) return false;
                }
                case 122 -> {
                    if (c.i(3) >= 4) return false; // script operand
                }
                case 205 -> {
                    if (!npcGesture(c)) return false;
                }
                case 241 -> {
                    if (!root || !themedDialogue(list) || c != list.get(1)) return false;
                }
                case 0, 108, 112, 113, 115, 118, 119, 121, 123, 125, 126, 127, 128,
                        212, 213, 224, 225, 230, 249, 250, 251, 401, 402, 403, 404, 405, 408, 411, 412, 413, 505 -> {}
                default -> { return false; }
            }
        }
        return !root || text;
    }

    // Skip a purely visual wait on reload. A player route, displacement, switch
    // command or script would need its own position inside the route.
    private static boolean npcGesture(StoryData.Cmd c) {
        if (c.i(0) < 0 || c.params().size() < 2 || !(c.params().get(1) instanceof RObject route)
                || route.b("repeat") || !route.b("wait")) return false;
        for (var step : route.list("list")) {
            if (!(step instanceof RObject move)) return false;
            switch (move.i("code")) {
                case 0, 15, 16, 17, 18, 19, 25, 26, 35, 36 -> {} // wait, turn or fix direction
                case 37, 39, 42 -> { if (c.i(0) != 0) return false; } // fade this speaker away (CE40)
                default -> { return false; }
            }
        }
        return true;
    }

    // The Cheshire Cat starts a theme while S7 is set. No branch can bypass the cue.
    private static boolean themedDialogue(List<StoryData.Cmd> list) {
        return list.size() >= 4 && list.getFirst().code() == 121 && list.getFirst().params().equals(List.of(7, 7, 0))
                && list.get(1).code() == 241 && list.get(list.size() - 2).code() == 121
                && list.get(list.size() - 2).params().equals(List.of(7, 7, 1));
    }

    private static boolean hidesBeforeReward(StoryData.Event source, int page, List<StoryData.Cmd> list) {
        // Lighting sets self A before the message and unlocks travel afterwards.
        // The Library already unlocks it up front. Never capture the lit rest menu.
        if (page == 0 && list.size() == 8 && Bonfires.is(source))
            return list.getFirst().code() == 123 && list.getFirst().params().equals(List.of("A", 0))
                    && list.get(1).code() == 250 && list.get(2).code() == 224 && list.get(3).code() == 101
                    && list.get(4).code() == 401 && list.get(5).code() == 401 && list.get(6).code() == 121
                    && list.get(6).i(2) == 0 && list.getLast().code() == 0;
        // CE54 waits for a flash after self B (or a shared switch) hides the event.
        // Identify the V78 choice and the recovery commands to exclude other CE54 calls.
        if (list.isEmpty() || list.getFirst().code() != 111
                || !list.getFirst().params().equals(List.of(1, 78, 0, 1, 1))) return false;
        for (int k = 1; k + 2 < list.size(); k++) {
            var call = list.get(k);
            if (call.code() != 117 || call.i(0) != 54) continue;
            var hide = list.get(k - 1);
            return (hide.code() == 123 && hide.params().equals(List.of("B", 0))
                    || hide.code() == 121 && hide.i(0) == hide.i(1) && hide.i(2) == 0)
                    && list.get(k + 1).code() == 122 && list.get(k + 1).params().equals(List.of(38, 38, 1, 0, 5))
                    && list.get(k + 2).code() == 314 && list.get(k + 2).params().equals(List.of(0, 0));
        }
        return false;
    }

    private static boolean memory(int map, int event) {
        return switch (map) {
            case 26 -> event == 30;
            case 31 -> event == 83;
            case 134 -> event == 27;
            case 155 -> event == 77;
            case 156 -> event == 44;
            case 174 -> event == 6;
            default -> false;
        };
    }

    // Both the squirrel's V119 bonus and the boss door's S678 precede the wait in CE276.
    // The arenas end with CE295. Two maps call the death routine directly without a battle.
    private static boolean chaosPage(int map, int event, int page) {
        if (map < 203 || map > 406 || page < 0) return false;
        if (map == 208 && event == 42 && page == 0) return true; // I60 before S789
        var source = StoryData.event(map, event);
        if (source == null || page >= source.pages().size()) return false;
        var list = source.pages().get(page).list();
        if (page == 0 && bruno(source)) return true;
        if (list.size() < 2 || list.getLast().code() != 0) return false;
        var call = list.get(list.size() - 2);
        return call.code() == 117 && call.indent() == 0 && switch (call.i(0)) {
            case 56 -> page == 1 && list.size() == 6 && list.get(3).code() == 311; // traps can return gear via CE269
            case 269, 276, 295, 298 -> true;
            default -> false;
        };
    }

    // The waited 205 only fades Bruno away. The cursor stays past that route and the
    // V123 payment so a restart can finish I59 and S789 without paying souls again.
    private static boolean bruno(StoryData.Event source) {
        if (source.pages().size() != 2) return false;
        var first = source.pages().getFirst();
        var spent = source.pages().getLast().cond();
        if (!first.cond().switch1() || first.cond().switch1Id() != 672 || !spent.switch1() || spent.switch1Id() != 789)
            return false;
        var list = first.list();
        return list.size() == 17 && list.get(1).code() == 125 && list.get(1).params().equals(List.of(0, 1, 123))
                && list.get(2).code() == 205 && list.get(12).code() == 126 && list.get(12).params().equals(List.of(59, 0, 0, 1))
                && list.get(13).code() == 121 && list.get(13).params().equals(List.of(789, 789, 0));
    }

    // Some pages also offer unrelated interactions. Admit only the reward wait or the
    // CE80 ending below, and afterwards retain the original page even if its conditions change.
    private static int continuationPage(int map, int event) {
        return switch (map) {
            case 31 -> event == 93 ? 0 : -1;
            case 43 -> event == 11 ? 0 : -1;
            case 60 -> event == 3 ? 2 : -1;
            case 62 -> event == 84 ? 2 : event == 2 ? 0 : -1;
            case 101 -> event == 9 ? 2 : -1;
            case 125 -> event == 10 ? 2 : -1;
            case 146 -> event == 5 ? 3 : -1;
            case 181 -> event == 11 ? 2 : -1;
            case 323 -> event == 14 ? 3 : -1;
            default -> -1;
        };
    }

    static PrologueCheckpoint continuation(Interpreter in) {
        if (in == null || !in.running() || in.adult()) return null;
        int page = continuationPage(in.mapId, in.eventId);
        if (page < 0) return null;
        boolean waitsForText = in.mapId == 43 || in.mapId == 101 || in.mapId == 146;
        if (!waitsForText && in.troopDelay() == 0) return null;
        var source = StoryData.event(in.mapId, in.eventId);
        if (source == null || source.pages().size() <= page) return null;
        var list = source.pages().get(page).list();
        var frames = in.cursors();
        var parent = frames.getFirst();
        int at = parent.index() - 1;
        if (at < 0 || at >= list.size() || parent.layout() != BattleCheckpoint.Cursor.layout(list)) return null;
        if (in.mapId == 146) {
            // Humpty's number input is transient. Resume only at his receipt, once
            // V26 has been paid and he has left the party, before S22 and S232.
            while (at >= 0 && list.get(at).code() == 401) at--;
            if (at >= 0 && list.get(at).code() == 101) at--;
            if (frames.size() != 1 || at < 2 || list.get(at).code() != 129
                    || !list.get(at).params().equals(List.of(62, 1, 0))) return null;
            var payment = list.get(at - 2);
            return payment.code() == 125 && payment.params().equals(List.of(1, 1, 26))
                    ? new PrologueCheckpoint(in.mapId, in.eventId, page, frames) : null;
        }
        var last = list.get(at);
        // This branch has no battle checkpoint. S459 already hides the event
        // when CE12 interrupts it, before I88 and I292.
        if (in.mapId == 43) return frames.size() == 2 && last.code() == 117 && last.i(0) == 12
                ? new PrologueCheckpoint(in.mapId, in.eventId, page, frames) : null;
        if (in.mapId != 101) {
            // The quest only records completion after waiting at 230. Starting over
            // during the wait offers the same payout again, even a different choice.
            if (frames.size() != 1 || last.code() != 230 || at == 0) return null;
            var grant = list.get(at - 1);
            boolean paid = switch (grant.code()) {
                case 125 -> grant.i(0) == 0;
                case 126, 128 -> grant.i(1) == 0;
                default -> false;
            };
            return paid ? new PrologueCheckpoint(in.mapId, in.eventId, page, frames) : null;
        }
        // Nod's regular menus include a shop and numeric input. Start saving only inside
        // CE80's ending branch, past its S516 check, and keep the cursor through the transfer.
        if (frames.size() != 2 || last.code() != 117 || last.i(0) != 80) return null;
        var child = frames.getLast();
        var ce = StoryData.common(80);
        if (ce == null || child.index() >= ce.list().size()) return null;
        int depth = ce.list().get(child.index()).indent();
        for (int k = child.index() - 1; k >= 0; k--) {
            var c = ce.list().get(k);
            if (c.indent() >= depth) continue;
            depth = c.indent();
            if (c.code() == 111 && c.i(0) == 0 && c.i(1) == 516 && c.i(2) == 0
                    && child.branches().getOrDefault(depth, 0) == 1)
                return new PrologueCheckpoint(101, 9, 2, frames);
        }
        return null;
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
            case 155 -> bookcase() ? "bookcase" : "event";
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
        if (page < 0 || (!supports(map, event, page) && page != continuationPage(map, event))) return null;
        List<StoryData.Cmd> commands;
        if (event == 0) {
            // The menu turns off its own switch before calling CE355/358. A saved
            // stack still owns that interaction, including after a room transfer.
            var ce = StoryData.common(page);
            if (ce == null) return null;
            if (page == 288) {
                if (ce.trigger() != 0) return null;
            } else if (ce.trigger() != 1 || ce.switchId() != (page == 354 ? 958 : 960)) return null;
            commands = ce.list();
        } else {
            var source = StoryData.event(map, event);
            if (source == null || page >= source.pages().size()) return null;
            commands = source.pages().get(page).list();
        }
        var in = new Interpreter(host, map, event, commands);
        if (!in.restoreStack(frames) || !in.restoreScene(adultDepth, adultIndent)) return null;
        if (map == 261 && event == 15 && page == 0) EventMotion.resumeCellScene(host.state(), commands, frames.getFirst());
        if (themedDialogue(commands) && frames.getFirst().index() > 1 && host.state().sw(7)
                && !commands.get(1).params().isEmpty() && commands.get(1).params().getFirst() instanceof RObject theme)
            host.audio("bgm", theme, 0);
        // A live opening animation cannot survive a restart. Replay only the visual lead-in
        // until S392 commits, then respect the saved pre/post-transfer position.
        if (bookcase()) {
            if (!host.state().sw(391)) return null;
            if (!host.state().sw(392)) return new Interpreter(host, map, event, commands);
        }
        return in;
    }
}
