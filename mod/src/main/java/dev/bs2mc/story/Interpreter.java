package dev.bs2mc.story;

import dev.bs2mc.story.StoryData.Cmd;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs one event's list of commands - a port of the game engine's Game_Interpreter (RPG Maker VX Ace; the VR mod's
 * interpreter.js), first part: messages and choices, branches and loops, labels, switches, variables, self
 * switches, the party's items and gold, waits, transfers, common events, battles (the troop comes out as enemies in
 * the world; the event goes on by the result). Commands it does not know yet (movement, pictures, sounds, screen effects, scripts) are passed over.
 *
 * <p>Nesting works as in the game: a command's {@code indent} says how deep it is; a branch that does not run is
 * skipped by going on to the next command at its own depth ("command_skip").
 */
public final class Interpreter {
    /** The game's switch "Hシーン表示しない" (do not show the H scenes). */
    public static final int ADULT_OFF_SWITCH = 20;

    /** What the interpreter acts on: the story's flags, the players' screens, the world. */
    public interface Host {
        StoryState state();
        default void backstab(String text) {}
        /** True if delivered without blocking the troop page. */
        default boolean battleLine(String text) { return false; }

        /**
         * Shows a message (face sheet, its index, position 0 top 1 middle 2 bottom, the text with \V[n] and \N[n] put
         * in) and the choices after it (none: just a message), and calls {@link #answer} when the player has read it.
         */
        void message(String face, int faceIndex, int position, String text, List<String> choices, int cancelType);

        default void invasion(String text) {}

        /** The party to cell (x, y) of map {@code mapId}, facing {@code dir}. */
        void transfer(int mapId, int x, int y, int dir);

        /** Map occupied by the party after a transfer. Zero if unavailable. */
        default int currentMap() { return 0; }

        /** CE1 can run only if its initiator can still rest. */
        default boolean rest() { return true; }

        /** CE11's variable transfer. False uses the game's destination, including scripted losses. */
        default boolean returnToBonfire() { return false; }

        /** Personal playtest override for verified traps. CE77 still records the actual ring. */
        default boolean protectsFall() { return false; }

        /** CE11 normally spends the speaker's souls. A party wipe already handled every player's penalty. */
        default boolean chargeDeathGold() { return true; }

        default void note(String s) {}

        default void senChanged(int value, int delta) {}

        /**
         * Starts a battle against troop {@code troopId} (a boss's when {@code boss}), or null when it cannot be fought
         * here (the event then stops).
         */
        default Battle battle(int troopId, boolean canEscape, boolean canLose, boolean boss, int mapId, int eventId) {
            return null;
        }

        /**
         * Sets a move route (RPG::MoveRoute) going on event {@code target} of map {@code mapId} (0: the event running it;
         * -1, the player, is not moved: in the world they walk and fall themselves). Returns whether it is done, to
         * wait on; null when nothing moves.
         */
        default java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int mapId, int eventId) {
            return null;
        }

        /**
         * The game's sound: {@code kind} "bgm", "bgs", "me", "se" with its RPG::AudioFile (null with {@code fade}: fade
         * that one out over so many seconds), "save" / "resume" (the music), "battle" (the music of the fights to come).
         */
        default void audio(String kind, dev.bs2mc.data.RObject file, int fade) {}

        /** A fight of the event's is over (0 won, 1 escaped, 2 lost): the music before it comes back. */
        default void battleOver(int result) {}
        default void battleOver(int result, int map, int event) { battleOver(result); }

        /** Recover All (314): actor {@code actorId}, 0 the whole party - the players heal, their states go. */
        default void recover(int actorId) {}

        /** Game Over (353): the party falls (a wipe to the party's bonfire). */
        default void gameOver() {}
        default void gameOverAfterLoss() { gameOver(); }

        /** The full prologue's collapse gets a visible descent before the original blackout. */
        default boolean prologueFallDone() { return true; }

        /** Set Event Location (203): event {@code eventId} of map {@code mapId} to cell (x, y), facing {@code dir} (0: as it is). */
        default void placeEvent(int eventId, int x, int y, int dir, int mapId) {}

        /** Show Animation (212) on a character (-1 the player, 0 this event, else the event): how long it plays (ticks). */
        default int animation(int target, int animationId, int mapId, int eventId) { return 0; }

        /** Shop Processing (302): the first line also controls selling. The shop owns its entire wait. */
        default java.util.function.BooleanSupplier shop(List<int[]> goods, boolean purchaseOnly) { return null; }

        /** Souls (gold) of the hero running the story; the party's count where there are no heroes (tests). */
        default int gold() { return state().count('g', 0); }

        default void addGold(int n) { state().add('g', 0, n); }
        /**
         * Something gained or lost while switch 22 is on (the game's script 入手インフォ: a line on the map - "Предмет
         * получен! name"): kind 'i' item, 'w' weapon, 'a' armour, 'g' souls; n how many (below 0: lost).
         */
        default void info(char kind, int id, int n) {}
        default void itemUsed(int id, int count) {}
        /** Whether a player holds the game's button {@code b} (2/4/6/8 arrows, 11 A, 13 C...). */
        default boolean pressed(int b) { return false; }

        /**
         * The hero's side of the story: "party" (129: p0 actor, p1 0 add / 1 remove), "exp" (315: p0 delta), "level"
         * (316: p0 delta), "hp" (311: p0 delta, p1 1 may kill), "equip" (319: p0 slot, p1 item), "state" (313: p0 0 add /
         * 1 remove, p1 state).
         */
        default void hero(String what, int p0, int p1) {}
        default int equipped(int slot) { return 0; }

        default void actorEffect(int actor, String what, int p0, int p1) {
            hero(what, p0, p1);
        }

        /**
         * Game data for Control Variables (122 operand 3): type 5 a character's (p1: -1 the player, 0 this event, else
         * the event id) x / y / direction (p2 0/1/2), type 7 other (p1: 0 map id, 1 party size, 2 gold, 3 steps), type 3 an actor's
         * (p2: 0 level, 1 EXP, 2 HP, 3 MP, 4+ parameter p2-4).
         */
        default int gameData(int type, int p1, int p2, int mapId, int eventId) { return 0; }

        /** The highest level actor {@code id} can reach. */
        default int actorMaxLevel(int id) { return 99; }

        /** The key items (item type 2) in the party's bag, for "select item" (104): id and name. */
        default List<Object[]> keyItems() {
            List<Object[]> out = new ArrayList<>();
            for (int id : state().owned('i')) {
                var o = dev.bs2mc.rpg.Hero.dbItem('i', id);
                if (o != null && o.i("itype_id") == 2) out.add(new Object[] {id, o.s("name")});
            }
            return out;
        }

        /** A personal actor check (111/4), scoped to the hero running this event. */
        default boolean actorCondition(int actor, int test, int value) { return test == 0 && actor == 1; }

        /** Does a hero of the party wear this weapon ('w') or armour ('a')? */
        default boolean wears(char kind, int id) { return false; }

        /** Weather (236): 0 none, 1 rain, 2 storm, 3 snow; power 1..9; over {@code ticks}. */
        default void weather(int type, int power, int ticks) {}

        /**
         * A Ruby script of the event's (355 and its 655 lines): the few the mod knows do their part (the bonfire travel
         * list, actors' names, spirits); returns what to wait on (a scene open), or null.
         */
        default java.util.function.BooleanSupplier script(String code, int mapId, int eventId) {
            return Scripts.run(state(), code);
        }

        /** Name Input for actor {@code actorId} (the mod: the name of the player who runs the event). */
        /** The name of the player who runs the event (the name a name input offers first). */
        default String playerName() { return ""; }

        /** The screen: fade, tone, flash, pictures (net.ScreenPayload's ops and numbers). */
        default void screen(String op, int[] args, String name) {}

        /** Balloon icon {@code id} over event {@code target} of map {@code mapId} (-1: the player, 0: the event running). */
        default void balloon(int target, int id, int mapId, int eventId) {}
    }

    /** A battle an event started: -1 while it goes on, then 0 won, 1 escaped, 2 lost; 3: lost and not allowed to (game over). */
    public interface Battle {
        int result();

        /** An answer to a message its own battle events show (they run beside the event that waits for it). */
        default boolean answer(int choice) { return false; }

        /** One of its own battle events shows a message and waits for the answer. */
        default boolean awaiting() { return false; }
    }

    /** What a troop's battle event does to its enemies (331-340); null in events on the map. */
    public interface Troop {
        void command(int code, Cmd c);
        default int enemyData(int member, int parameter) { return 0; }
        default boolean enemyCondition(int member, int test, int state) { return false; }
    }

    private Troop troop;
    private int troopId, troopPage;

    public Interpreter troop(int id, int page, Troop t) {
        troopId = id;
        troopPage = page;
        return troop(t);
    }

    /** Non-dialogue troop notices only. Keep the window and battle hold until StoryCard's timer expires. */
    private boolean timedNotice(int at, int next) {
        if (troop == null || stack.size() != 1 || adult()) return false;
        return switch (troopId) {
            case 24 -> troopPage == 1 && at == 2 && next == 121;  // failed summons
            case 179 -> troopPage == 2 && at == 3 && next == 121;
            case 42 -> troopPage == 1 && at == 9 && next == 333;  // gravedigger arrives
            case 196, 197, 316 -> troopPage == 1 && (at == 4 || at == 12 || at == 20) && next == 0; // cake
            case 544 -> troopPage == 1 && at == 0 && next == 250; // snow before 223 and 339
            default -> false;
        };
    }

    /** This interpreter runs a troop's battle event: its enemy commands go to {@code t}. */
    public Interpreter troop(Troop t) {
        this.troop = t;
        return this;
    }

    /** A failed reinforcement must not run later switches on the same troop page (e.g. T534p1 #8). */
    void stopTroopPage() {
        if (troop != null) stack.clear();
    }

    StoryBattle activeBattle() {
        return battle instanceof StoryBattle b ? b : null;
    }

    /** A door may only interrupt a live, escapable field encounter, never a message or route. */
    StoryBattle fieldBattle() {
        return !awaiting() && routeDone == null && battle instanceof StoryBattle b && b.doorAllowed() ? b : null;
    }

    void abandonPatrol() {
        if (battle instanceof StoryBattle active) active.abandon();
    }

    private Battle battle;
    private java.util.function.BooleanSupplier routeDone;
    /** What {@link #routeDone} waits for is a screen the player answers (a shop, the travel list): never cut short. */
    private boolean screenWait;
    /** In an adult scene's branch (the game's switch 20, "Hシーン表示しない", off): from its 111 in frame number
     * {@code adultDepth} (counted from the bottom) until that 111's 412; -1: not. Called events inherit it. */
    private int adultDepth = -1, adultIndent;

    /** Commands at most in one tick (a loop that never waits must not hang the server). */
    static final int PER_TICK = 2000;

    // Delayed item actions can be cancelled or refunded. Announce them on their success branch.
    private int sourceItem;
    private int quotedCount = -1;
    void sourceItem(int id) { sourceItem = id; }

    // These menu items are charged by their own common event only after the last reply.
    // The number, SEN and level preview belong to the hero who opened it.
    static boolean personalUse(int id, int common) {
        return id > 0 && common >= 220 && common <= 233;
    }

    void sourceItem(int id, int common) {
        sourceItem(id);
        if (personalUse(id, common)) quotedCount = host.state().count('i', id);
    }

    void checkBuyer(boolean available) {
        if (quotedCount < 0 || available && quotedCount > 0 && host.state().count('i', sourceItem) >= quotedCount) return;
        awaiting = false;
        stack.clear();
    }

    private void usedTool() {
        host.itemUsed(sourceItem, 1);
        sourceItem = 0;
    }

    private static final class Frame {
        final List<Cmd> list;
        final int mapId, eventId;
        boolean deathPaid;
        int index;
        final Map<Integer, Integer> branch = new HashMap<>();
        /** The end (404) of a choice picked from joined ones -> past the last of them. */
        final Map<Integer, Integer> jumps = new HashMap<>();

        Frame(List<Cmd> list, int mapId, int eventId) {
            this.list = list;
            this.mapId = mapId;
            this.eventId = eventId;
        }

        /** Game_Interpreter#get_character: the player follows the transfer. Local events stay behind. */
        int characterMap(int target, int currentMap) {
            if (currentMap <= 0 || currentMap == mapId) return mapId;
            return target < 0 ? currentMap : -1;
        }

        /** Both a live call and a restored parent point just past 117. PartyDeath already charged a 603 loss. */
        private int strikeFacing = -1;

        Frame child(StoryData.Common ce, int currentMap) {
            // Game_Interpreter#command_117 sets the child's map at call time. Keep the parent for self switches.
            Frame child = currentMap > 0 && currentMap != mapId
                    ? new Frame(ce.list(), currentMap, 0) : new Frame(ce.list(), mapId, eventId);
            if (ce.id() == PartyDeath.DEATH_EVENT) {
                int depth = list.get(index - 1).indent();
                for (int i = index - 2; i >= 0 && depth > 0; i--) {
                    Cmd cmd = list.get(i);
                    if (cmd.indent() >= depth) continue;
                    depth = cmd.indent();
                    if (cmd.code() == 603 && branch.getOrDefault(depth, -1) == 2) {
                        child.deathPaid = true;
                        break;
                    }
                }
            }
            return child;
        }
    }

    private final Host host;
    private final Deque<Frame> stack = new ArrayDeque<>();
    private final Random random = new Random();
    public final int mapId, eventId;
    private int waitTicks, scrollTicks;
    private boolean waitingForScroll;
    private record Transfer(int map, int x, int y, int direction) {}
    private Transfer pendingTransfer;
    private int fadedMap;
    // Scene_Map: fade out 30 frames, hold 15, fade in 30. Server ticks are three frames.
    private static final int TRANSFER_FADE = 10, TRANSFER_HOLD = 5;
    private boolean awaiting;          // a message or choice on the players' screens
    private int choiceIndent = -1;     // the 102 that the awaited answer is for
    private ItemStorage storage;
    private int nameActor, nameMax;    // the actor a name input (303) on screen names (0: none), most characters
    private int numberVar;             // the variable a number input (103) on screen fills (0: none)
    private int numberMin = 0, numberMax = -1;   // its range, as the game's script set_number_range sets it (-1: by digits)
    private int answer;
    private int skipped;
    /** What was passed over, by kind ("cmd 283", "if 6" a condition's type, "var 3/4" game data): for /bs2 dev eventcheck. */
    private final java.util.Map<String, Integer> skippedKinds = new java.util.TreeMap<>();

    private void skip(String kind) {
        skipped++;
        skippedKinds.merge(kind, 1, Integer::sum);
    }

    public java.util.Map<String, Integer> skippedKinds() {
        return skippedKinds;
    }

    public Interpreter(Host host, int mapId, int eventId, List<Cmd> list) {
        this.host = host;
        this.mapId = mapId;
        this.eventId = eventId;
        stack.push(new Frame(list, mapId, eventId));
    }

    boolean scriptedFall() {
        if (stack.isEmpty() || fighting() || awaiting()) return false;
        int index = stack.getLast().index;
        if (PrologueCheckpoint.abyss(mapId, eventId)) return index <= PrologueCheckpoint.ABYSS_BLACKOUT + 1;
        if (mapId == 130 && eventId == 7) return index <= 6; // S67 collapse, before transfer to 131
        // Check the live call chain, including the parent while CE11 is running.
        // A 603 loss or an unrelated CE77 ring dialogue does not qualify.
        for (var frame : stack) {
            var commands = frame.list;
            for (int i = 0; i < commands.size(); i++) {
                var c = commands.get(i);
                if (c.code() != 117 || c.i(0) != 53) continue;
                if (frame.index == i + 1 || frame.index == i + 2 && i + 1 < commands.size()
                        && commands.get(i + 1).code() == 117 && commands.get(i + 1).i(0) == 11) return true;
                if (frame.index > i) continue;
                for (int j = i - 1; j >= 0; j--) {
                    var test = commands.get(j);
                    if (test.code() == 111 && test.params().equals(List.of(0, 23, 0))
                            && frame.index >= j && PlaytestFall.matches(commands, j)) return true;
                }
            }
        }
        return false;
    }

    /** Sample the original north-facing guard at the instant of interaction. A later
     * mouse turn must not turn a successful 602 into an empty door branch. */
    void checkDoorFacing() {
        var f = stack.peek();
        if (f != null && f.index == 0 && !f.list.isEmpty()
                && f.list.getFirst().equals(new Cmd(111, 0, List.of(6, -1, 8)))) step();
    }

    private boolean invasion;

    static Interpreter parallelPage(Host host, int mapId, int eventId, StoryData.Page page, boolean multiplayer) {
        var in = new Interpreter(host, mapId, eventId, page.list());
        var list = page.list();
        // Invasion pages switch themselves off immediately before their announcement.
        // Do not yield to a reply: the following opacity route must start this tick.
        in.invasion = page.trigger() == 4 && list.size() >= 9 && list.get(0).code() == 250
                && list.get(1).code() == 224 && list.get(2).code() == 230
                && list.get(3).code() == 121 && list.get(4).code() == 101;
        if (mapId == 2 && eventId == 88 && page.trigger() == 4 && page.list().size() > 1
                && page.list().get(0).code() == 250 && page.list().get(1).code() == 205
                && page.list().get(1).i(0) == 87)
            // In a group StoryRunner already waits for viewers to report the street ready.
            in.waitTicks = TRANSFER_HOLD + TRANSFER_FADE + (multiplayer ? 8 : 18);
        return in;
    }

    /** Across a server stop only plain data survives, never the host, entities or command lists. */
    public BattleCheckpoint checkpoint(int arena, int source, int troopId) {
        return new BattleCheckpoint(arena, mapId, eventId, source, troopId, cursors(),
                adultDepth, adultIndent, List.of(), List.of(), List.of());
    }

    List<BattleCheckpoint.Cursor> cursors() {
        var frames = new ArrayList<BattleCheckpoint.Cursor>();
        for (Frame f : stack.reversed()) {
            int index = f.index;
            // A transfer before its midpoint has not happened yet.
            if (pendingTransfer != null && f == stack.peek()) index--;
            // Reopen the unanswered prompt. 303 has advanced one command, 101 and 105 past their lines.
            if (awaiting && f == stack.peek()) {
                int at = index - 1;
                if (nameActor > 0 && at >= 0 && f.list.get(at).code() == 303) index = at;
                while (at >= 0 && (f.list.get(at).code() == 401 || f.list.get(at).code() == 405)) at--;
                if (at >= 0 && (f.list.get(at).code() == 101 || f.list.get(at).code() == 105)) index = at;
            }
            // A troop page stores its delay in Round. A pending transfer replays 201 from the start.
            int delay = f == stack.peek() && pendingTransfer == null && troop == null ? waitTicks : 0;
            frames.add(new BattleCheckpoint.Cursor(index, BattleCheckpoint.Cursor.layout(f.list),
                    Map.copyOf(f.branch), Map.copyOf(f.jumps), delay));
        }
        return List.copyOf(frames);
    }

    /** Rebuild the call stack without replaying any command before the battle. Reject outdated positions. */
    public static Interpreter resumeBattle(Host host, BattleCheckpoint saved, List<Cmd> root) {
        Interpreter in = restore(host, saved, root);
        if (in == null) return null;
        Frame f = in.stack.peek();
        Cmd c = f.list.get(f.index);
        if (c.code() != 301 || (c.i(0) == 0 && c.i(1) != saved.troop())) return null;
        in.resumedTroop = saved.troop();
        return in;
    }

    static Interpreter resumeOutcome(Host host, BattleCheckpoint saved, List<Cmd> root) {
        Interpreter in = restore(host, saved, root);
        if (in == null) return null;
        if (saved.chaosBossOutcome()) return in;
        // Use the recorded troop's own result. 175/e6 can nest a second battle inside the first victory.
        Frame caller = in.stack.getLast();
        for (int k = 0; k < caller.index; k++) {
            Cmd c = root.get(k);
            if (c.code() != 301) continue;
            // CE269 can change the variable that originally selected the troop.
            if (c.i(0) == 1 && saved.chaosBattle() && caller.branch.getOrDefault(c.indent(), -1) == 2) return in;
            if (c.i(0) != 0 || c.i(1) != saved.troop()) continue;
            int outcome = caller.branch.getOrDefault(c.indent(), -1);
            if (outcome == 0 || (outcome == 2 && c.b(3))) return in;
        }
        return null;
    }

    private static Interpreter restore(Host host, BattleCheckpoint saved, List<Cmd> root) {
        Interpreter in = new Interpreter(host, saved.map(), saved.event(), root);
        if (!in.restoreStack(saved.frames())) return null;
        in.adultDepth = saved.adultDepth();
        in.adultIndent = saved.adultIndent();
        return in;
    }

    int troopDelay() {
        return waitTicks;
    }

    boolean resumePage(BattleCheckpoint.Round round) {
        if (round.delay() < 0 || !restoreStack(round.frames())) return false;
        waitTicks = round.delay();
        return true;
    }

    /** Restore a fresh interpreter only. Callers discard it if its command lists have changed. */
    int adultDepth() { return adultDepth; }
    int adultIndent() { return adultDepth < 0 ? -1 : adultIndent; }

    boolean restoreScene(int depth, int indent) {
        if (depth == -1) return indent == -1;
        if (depth < 1 || depth > stack.size() || indent < 0) return false;
        adultDepth = depth;
        adultIndent = indent;
        return true;
    }

    static boolean validCursor(BattleCheckpoint.Cursor cursor, List<Cmd> list) {
        if (cursor.index() < 0 || cursor.index() >= list.size()
                || cursor.layout() != BattleCheckpoint.Cursor.layout(list)) return false;
        for (int to : cursor.jumps().values()) if (to < 0 || to > list.size()) return false;
        return true;
    }

    boolean restoreStack(List<BattleCheckpoint.Cursor> frames) {
        if (frames.isEmpty() || frames.size() > 100) return false;
        for (BattleCheckpoint.Cursor cursor : frames) {
            Frame f = stack.peek();
            if (!validCursor(cursor, f.list)) return false;
            f.index = cursor.index();
            f.branch.putAll(cursor.branches());
            f.jumps.putAll(cursor.jumps());
            if (stack.size() == frames.size()) {
                waitTicks = cursor.delay();
                return true;
            }
            if (f.index == 0 || f.list.get(f.index - 1).code() != 117) return false;
            StoryData.Common ce = StoryData.common(f.list.get(f.index - 1).i(0));
            if (ce == null) return false;
            stack.push(f.child(ce, host.currentMap()));
        }
        return false;
    }

    /** A saved wipe was already decided. Continue the permitted loss branch without creating enemies again. */
    public boolean resumeDefeat() {
        if (resumedTroop <= 0 || battle != null || stack.isEmpty()) return false;
        Frame f = stack.peek();
        Cmd c = f.list.get(f.index);
        if (c.code() != 301 || !c.b(3)) return false;
        resumedTroop = 0;
        battle = () -> 2;
        return true;
    }

    // A variable selecting the troop may have changed in the battle itself.
    private int resumedTroop;

    public boolean running() {
        return !stack.isEmpty();
    }

    public boolean awaiting() {
        return awaiting || (battle != null && battle.awaiting());
    }

    /** The player's answer to the message on screen: the choice (0-based), or -1 for cancel. */
    /** A typed answer: the name for the actor of the name input on screen. */
    public void answerText(String text) {
        if (!awaiting || nameActor <= 0) { answer(0); return; }
        awaiting = false;
        String name = text.strip();
        if (name.length() > nameMax) name = name.substring(0, nameMax);
        if (name.isEmpty()) name = host.playerName();
        if (!name.isEmpty()) host.state().setName(nameActor, name);
        nameActor = 0;
    }

    public void answer(int choice) {
        if (!awaiting) {
            if (battle != null) battle.answer(choice);     // (a message of the battle's own events)
            return;
        }
        if (storage != null) {
            awaiting = storage.answer(choice);
            if (!awaiting) storage = null;
            return;
        }
        awaiting = false;
        answer = choice;
        if (selectVar > 0) {                             // select item: the chosen key item, or 0
            host.state().setVar(selectVar, choice >= 0 && choice < selectIds.size() ? selectIds.get(choice) : 0);
            selectVar = 0;
            return;
        }
        if (nameActor > 0) {                             // a name input answered without text: the name offered
            String now = host.playerName();
            if (!now.isEmpty()) host.state().setName(nameActor, now);
            nameActor = 0;
            return;
        }
        if (numberVar > 0) {                             // a number input: the number, kept in its range
            int[] r = numberRange(numberDigits);
            host.state().setVar(numberVar, Math.max(r[0], Math.min(r[1], choice)));
            numberVar = 0;
            numberMin = 0;
            numberMax = -1;
            return;
        }
        if (choiceIndent >= 0 && !stack.isEmpty()) {
            Frame f = stack.peek();
            Choices g = this.choice;
            this.choice = null;
            choiceIndent = -1;
            if (g == null) return;
            // the item picked (cancel: the one cancel stands for, or the cancel branch of the last 102 that has one)
            int pick = choice >= 0 && choice < g.items.size() ? choice : g.cancelPick;
            int at, b;
            if (pick >= 0) { at = g.items.get(pick)[0]; b = g.items.get(pick)[1]; }
            else if (g.cancelAt >= 0) { at = g.cancelAt; b = 4; }
            else { at = g.items.isEmpty() ? g.first : g.items.get(0)[0]; b = g.items.isEmpty() ? 4 : g.items.get(0)[1]; }
            f.index = at + 1;                            // into that 102's branches
            f.branch.put(f.list.get(at).indent(), b);
            f.jumps.put(end404(f, at), g.end + 1);       // past the rest of the joined choices after its end
        }
    }

    // Only CE49 in the opening tick sees the patrol before EventMotion.lock turns it.
    // 0 cannot match a direction (alert or flank). -1 preserves ordinary event contact.
    private int strikeFacing = -1;

    void tickOpening(int facing) {
        strikeFacing = facing;
        try { tick(); }
        finally { strikeFacing = -1; }
    }

    /** Runs until it waits (a message, a wait command) or ends. */
    public void tick() {
        if (scrollTicks > 0 && --scrollTicks == 0) waitingForScroll = false;
        if (waitTicks > 0) {
            waitTicks--;
            if (pendingTransfer != null && waitTicks == TRANSFER_HOLD + TRANSFER_FADE) {
                Transfer t = pendingTransfer;
                pendingTransfer = null;
                host.transfer(t.map, t.x, t.y, t.direction);
            }
            // Game_Interpreter#wait yields exactly duration frames. Resume on the last tick.
            if (waitTicks > 0) return;
        }
        for (int n = 0; n < PER_TICK && !awaiting && !waitingForScroll && waitTicks == 0 && !stack.isEmpty() && !waitingForAction(); n++) step();
    }

    /**
     * A story that has waited on a move route (or a scene) for far longer than any of the game's: it goes on as if that
     * were done - one person standing in the way, a route that cannot finish here, must not stop the whole game (with
     * a story running, no exit, door or talk starts). True when there was such a wait.
     */
    public boolean unstick() {
        if (routeDone == null || screenWait) return false;
        routeDone = null;
        return true;
    }

    /** Where it stands, for a person looking into a story that does not go on: event, command, what it waits for. */
    public String where() {
        Frame f = stack.peek();
        if (f == null) return "done";
        Cmd c = f.index < f.list.size() ? f.list.get(f.index) : null;
        return "map " + f.mapId + " event " + f.eventId + " command #" + f.index + (c == null ? "" : " (" + c.code() + ")")
                + " depth " + stack.size() + (awaiting ? ", waits for an answer" : "") + (waitTicks > 0 ? ", waits " + waitTicks + " ticks" : "")
                + (routeDone != null ? ", waits for a move route" : "") + (fighting() ? ", in a battle" : "");
    }

    /** A field drawing gives way only to its own troop, never to a route or a shop. */
    public boolean fighting() {
        return battle != null;
    }

    // Only the interpreter may advance a route, poll a screen or run a troop page.
    private boolean waitingForAction() {
        if (routeDone != null && routeDone.getAsBoolean()) { routeDone = null; screenWait = false; }
        return (battle != null && battle.result() < 0) || routeDone != null;
    }

    /** The music chosen just before the battle (132) is not the usual battle music: a boss fight, as the VR mod tells. */
    private static dev.bs2mc.data.RObject audioFile(Cmd c) {
        return !c.params().isEmpty() && c.params().get(0) instanceof dev.bs2mc.data.RObject o ? o : null;
    }

    private static boolean bossMusic(Frame f) {
        for (int k = f.index - 1; k >= 0; k--) {
            Cmd c = f.list.get(k);
            if (c.code() != 132) continue;
            String name = !c.params().isEmpty() && c.params().get(0) instanceof dev.bs2mc.data.RObject o ? o.s("name") : "";
            return !name.isEmpty() && !name.equals(StoryData.battleBgm());
        }
        return false;
    }

    /** Whether what runs now is part of an adult scene (see adultDepth). */
    public boolean adult() {
        return adultDepth >= 0;
    }

    /** Commands passed over because they are not ported yet. */
    public int skipped() {
        return skipped;
    }

    // Clock tower: CE56 checks for exactly 1 HP and can call CE11 even if the hit was suppressed.
    // Match the source page, not another 500 HP cost or a common event called on this map.
    private static boolean gearTrap(Frame f) {
        if (f.mapId != 157 || f.index != 2 || f.list.size() != 5) return false;
        var event = StoryData.event(157, f.eventId);
        if (event == null || event.pages().isEmpty()) return false;
        var page = event.pages().getFirst();
        return page.list() == f.list && page.trigger() == 2 && page.characterIndex() == 5
                && "!歯刃".equals(page.characterName()) && f.list.get(0).code() == 250 && f.list.get(1).code() == 224
                && f.list.get(2).params().equals(List.of(0, 0, 1, 0, 500, false))
                && f.list.get(3).code() == 117 && f.list.get(3).params().equals(List.of(56))
                && f.list.getLast().code() == 0;
    }

    // The original Game Over expects a save reload. Our wipe goes to a bonfire instead.
    // Keep the enclosing choice and SEN branches, but no defeated members or rewards from either fight.
    private boolean saveEndingRetry(Frame f, StoryState state) {
        var saved = state.afterBattle();
        if (mapId != 175 || eventId != 6 || stack.size() != 1 || !state.sw(505) || saved == null
                || saved.map() != mapId || saved.event() != eventId || saved.source() < 0 || saved.source() > 2
                || saved.troop() != 310 + saved.source()) return false;
        for (int i = f.index - 1; i > 0; i--) {
            Cmd c = f.list.get(i);
            if (c.code() == 604) return false;
            if (c.code() != 301) continue;
            if (c.i(0) != 0 || c.i(1) != saved.troop() || f.branch.getOrDefault(c.indent(), -1) != 2
                    || f.list.get(i - 1).code() != 132) return false;
            state.retryEnding(saved.source(), new BattleCheckpoint.Cursor(i - 1,
                    BattleCheckpoint.Cursor.layout(f.list), Map.copyOf(f.branch), Map.copyOf(f.jumps)));
            return true;
        }
        return false;
    }

    private void step() {
        Frame f = stack.peek();
        if (f.index >= f.list.size()) {
            stack.pop();
            return;
        }
        Cmd c = f.list.get(f.index);
        StoryState s = host.state();
        int indent = c.indent();
        if (adultDepth >= 0 && (stack.size() < adultDepth || (stack.size() == adultDepth && c.code() == 412 && indent == adultIndent)))
            adultDepth = -1;
        switch (c.code()) {
            case 404 -> {                                   // end of a choice: past the others joined to it
                Integer to = f.jumps.remove(f.index);
                if (to != null) { f.index = to; return; }
            }
            case 0, 108, 408, 401, 405, 505, 655, 118, 412, 605 -> {}               // ends, comments, labels, lines of others
            case 101 -> { message(f, c); return; }
            case 102 -> {
                choiceIndent = indent;
                awaiting = true;
                choice = choices(f, f.index);
                host.message("", 0, 2, "", choice.texts, choice.cancel);
                return;
            }
            case 402 -> { if (f.branch.getOrDefault(indent, -1) != c.i(0)) skip(f); }
            case 403 -> { if (f.branch.getOrDefault(indent, -1) != 4) skip(f); }
            case 111 -> {
                boolean r = condition(f, c, s);
                if (!r && c.i(0) == 0 && c.i(1) == 23 && c.i(2) == 0 && host.protectsFall())
                    r = PlaytestFall.matches(f.list, f.index);
                // the scenes' switch, read while they are on: what follows up to its end is an adult scene
                if (adultDepth < 0 && c.i(0) == 0 && c.i(1) == 20 && !s.sw(20)) { adultDepth = stack.size(); adultIndent = indent; }
                f.branch.put(indent, r ? 1 : 0);
                if (!r) skip(f);
            }
            case 411 -> { if (f.branch.getOrDefault(indent, 0) == 1) skip(f); }
            case 112 -> {}
            case 413 -> {                                   // repeat: back to its loop
                do f.index--; while (f.index > 0 && f.list.get(f.index).indent() != indent);
                return;
            }
            case 113 -> {                                   // break loop: past the 413 of the loop it is in
                while (true) {
                    f.index++;
                    if (f.index >= f.list.size() - 1) break;
                    Cmd k = f.list.get(f.index);
                    if (k.code() == 413 && k.indent() < indent) break;
                }
            }
            case 115 -> { f.index = f.list.size(); return; }
            case 117 -> {
                StoryData.Common ce = StoryData.common(c.i(0));
                f.index++;
                if (ce != null && stack.size() < 100 && (ce.id() != 1 || host.rest())) {
                    Frame child = f.child(ce, host.currentMap());
                    if (ce.id() == 49) child.strikeFacing = strikeFacing;
                    stack.push(child);
                }
                return;
            }
            case 119 -> {
                String label = c.s(0);
                for (int k = 0; k < f.list.size(); k++)
                    if (f.list.get(k).code() == 118 && f.list.get(k).s(0).equals(label)) { f.index = k; break; }
            }
            case 121 -> {
                for (int id = c.i(0); id <= c.i(1); id++) {
                    // switch 20 "Hシーン表示しない" stays off on the server: the scenes run for everyone (the story
                    // the same for all), each player hides them for themselves (client config, CLAUDE.md 9.5)
                    if (id == ADULT_OFF_SWITCH && c.i(2) == 0) continue;
                    s.setSw(id, c.i(2) == 0);
                }
            }
            case 122 -> {
                variables(f, c, s);
                if (sourceItem == 88 && c.i(0) == 38) usedTool(); // CE234 sets SEN unless cancelled
            }
            case 123 -> {
                if (f.eventId > 0) s.setSelf(f.mapId, f.eventId, c.s(0), c.i(1) == 0);
            }
            case 125 -> {
                int n = (c.i(0) == 0 ? 1 : -1) * operand(c.i(1), c.i(2), s);
                if (n < 0 && f.deathPaid) break;
                if (n < 0 && !host.chargeDeathGold()) {
                    var death = StoryData.common(PartyDeath.DEATH_EVENT);
                    if (death != null && f.list == death.list()) break;
                }
                host.addGold(n);
                if (s.sw(INFO_SWITCH)) host.info('g', 0, n);
            }
            case 129 -> {
                int actor = c.i(0);
                boolean add = c.i(1) == 0;
                // Only the nine statues select a new character. A common event inherits the caller's map and event.
                if (stack.size() == 1 && f.mapId == 7 && f.eventId >= 3 && f.eventId <= 11
                        && actor == f.eventId - 1 && add) {
                    host.hero("party", actor, 0);
                } else if (actor > 11) {
                    // Actor 11 is the temporary protagonist on 202. Returning to 2–10 must preserve the old hero.
                    s.companion(actor, add);
                }
            }
            case 311 -> {
                if (gearTrap(f) && host.protectsFall()) {
                    f.index += 2;  // leave the contact sound and flash, skip damage and its death check
                    return;
                }
                host.hero("hp", (c.i(2) == 0 ? 1 : -1) * operand(c.i(3), c.i(4), s), c.b(5) ? 1 : 0);
            }
            case 312 -> host.hero("mp", (c.i(2) == 0 ? 1 : -1) * operand(c.i(3), c.i(4), s), 0);
            case 313 -> {
                // V14 names the story protagonist even when the current speaker has a different origin (CE11).
                int actor = c.i(0) == 0 ? c.i(1) : s.var(c.i(1));
                if (actor <= 11) host.actorEffect(actor, "state", c.i(2), c.i(3));
            }
            case 315 -> {
                int actor = c.i(0) == 0 ? c.i(1) : s.var(c.i(1));
                // 146/e5 records the entire payment in V37 immediately before 315 for Humpty.
                // Only the protagonist's EXP belongs in the player's Hero data.
                if (actor <= 11) host.hero("exp", (c.i(2) == 0 ? 1 : -1) * operand(c.i(3), c.i(4), s), 0);
            }
            case 316 -> host.hero("level", (c.i(2) == 0 ? 1 : -1) * operand(c.i(3), c.i(4), s), 0);
            case 319 -> host.hero("equip", c.i(1), c.i(2));
            case 126, 127, 128 -> {
                char kind = c.code() == 126 ? 'i' : c.code() == 127 ? 'w' : 'a';
                int n = (c.i(1) == 0 ? 1 : -1) * operand(c.i(2), c.i(3), s);
                int id = c.i(0), before = s.count(kind, id);
                s.add(kind, id, n);
                int delta = s.count(kind, id) - before;
                // Bulk removal of 99 clears stacks during rest, a wipe or a story reset.
                if (kind == 'i' && delta < 0) {
                    if (c.i(2) != 0 || c.i(3) != 99) host.itemUsed(id, -delta);
                } else if (s.sw(INFO_SWITCH) && delta != 0) host.info(kind, id, delta);
            }
            case 201 -> {
                if (sourceItem == 18 || sourceItem == 55 || sourceItem == 67) usedTool(); // CE3 / CE36, past both refusal branches
                boolean direct = c.i(0) == 0;
                int map = direct ? c.i(1) : s.var(c.i(1)), x = direct ? c.i(2) : s.var(c.i(2)), y = direct ? c.i(3) : s.var(c.i(3));
                f.index++;
                // Only the ordinary CE11 destination. The first Library visit and map 42 exception are direct.
                if (!direct && c.i(1) == 31 && c.i(2) == 29 && c.i(3) == 30 && host.returnToBonfire()) return;
                int fade = c.i(5);
                if (fade == 0 || fade == 1) {
                    host.screen("transfer", new int[] {fade, TRANSFER_FADE, TRANSFER_HOLD,
                            map != host.currentMap() ? map : 0}, "");
                    pendingTransfer = new Transfer(map, x, y, c.i(4));
                    waitTicks = TRANSFER_FADE * 2 + TRANSFER_HOLD;
                } else {
                    host.transfer(map, x, y, c.i(4));
                }
                return;
            }
            case 230 -> waitTicks = Math.max(1, (c.i(0) + 2) / 3);            // frames at 60 a second, ticks at 20
            case 205 -> {
                var r = c.params().size() > 1 && c.params().get(1) instanceof dev.bs2mc.data.RObject o ? o : null;
                int on = f.characterMap(c.i(0), host.currentMap());
                var done = r == null || on < 0 ? null : host.route(c.i(0), r, on, f.eventId);
                if (done != null && r.b("wait")) { routeDone = done; screenWait = false; }
            }
            case 301 -> {
                if (battle != null) {                       // its result: the branch to take (601 / 602 / 603)
                    int r = battle.result();
                    if (r < 0) return;
                    battle = null;
                    host.battleOver(r, mapId, eventId);
                    if (r == 3) { stack.clear(); return; }   // lost where losing is not allowed: the game would end
                    f.branch.put(indent, r);
                    break;
                }
                int troop = c.i(0) == 0 ? c.i(1) : c.i(0) == 1 ? s.var(c.i(1)) : 0;
                if (resumedTroop > 0) {
                    troop = resumedTroop;
                    resumedTroop = 0;
                }
                battle = host.battle(troop, c.b(2), c.b(3), bossMusic(f), f.mapId, f.eventId);
                if (battle == null) {
                    // nowhere to fight it: counting it as won would carry the story past a boss unfought - the event
                    // stops here (it can be started again)
                    host.note("battle (troop " + troop + ") on map " + f.mapId + " could not start: the event stops");
                    stack.clear();
                }
                return;
            }
            case 601 -> { if (f.branch.getOrDefault(indent, -1) != 0) skip(f); }
            case 602 -> { if (f.branch.getOrDefault(indent, -1) != 1) skip(f); }
            case 603 -> { if (f.branch.getOrDefault(indent, -1) != 2) skip(f); }
            case 241 -> host.audio("bgm", audioFile(c), 0);
            case 242 -> host.audio("bgm", null, c.i(0));
            case 243 -> host.audio("save", null, 0);
            case 244 -> host.audio("resume", null, 0);
            case 245 -> host.audio("bgs", audioFile(c), 0);
            case 246 -> host.audio("bgs", null, c.i(0));
            case 249 -> host.audio("me", audioFile(c), 0);
            case 250 -> host.audio("se", audioFile(c), 0);
            case 132 -> host.audio("battle", audioFile(c), 0);
            case 251 -> host.audio("se", null, 0);
            case 221, 222 -> {                              // fade out / in: half a second, waited for
                if (c.code() == 221) {
                    // Each film normally stops its own grain. If none of S646..648
                    // selected a film, the shared return fade is the last safe point.
                    if (f.mapId == 274 && f.eventId == 4 && s.flag("noise") != null)
                        host.script("end_noise", f.mapId, f.eventId);
                    fadedMap = host.currentMap();
                    host.screen("fade", new int[] {0, 10}, "");
                    // Clear film tint under the return fade, including S647's red frame.
                    if (f.mapId == 274 && f.eventId == 4 && f.index + 1 < f.list.size()) {
                        var next = f.list.get(f.index + 1);
                        if (next.code() == 201 && next.i(0) == 0 && next.i(1) == 260)
                            host.screen("tone", new int[] {0, 0, 0, 0, 10}, "");
                    }
                } else {
                    // A scripted transfer may sit between 221 and 222 (e.g. 158/e3).
                    // CE11 can also resume at a saved checkpoint after the transfer.
                    int map = host.currentMap();
                    var death = StoryData.common(PartyDeath.DEATH_EVENT);
                    if (fadedMap > 0 && fadedMap != map || death != null && f.list == death.list())
                        host.screen("fade", new int[] {255, 10, map}, "");
                    else host.screen("fade", new int[] {255, 10}, "");
                    fadedMap = 0;
                }
                waitTicks = 10;
            }
            case 223 -> {                                   // tint the screen
                var t = audioFile(c);
                int ticks = (c.i(1) + 2) / 3;
                if (f.index == PrologueCheckpoint.ABYSS_BLACKOUT && PrologueCheckpoint.abyss(f.mapId, f.eventId)) {
                    if (!host.prologueFallDone()) {
                        // Keep the checkpoint before the blackout until the descent has finished.
                        waitTicks = 1;
                        return;
                    }
                    host.screen("fade", new int[] {0, ticks}, "");
                } else if (t != null) host.screen("tone", new int[] {t.i("red"), t.i("green"), t.i("blue"), t.i("gray"), ticks}, "");
                if (c.b(2)) waitTicks = Math.max(1, ticks);
            }
            case 224 -> {                                   // flash
                var col = audioFile(c);
                int ticks = (c.i(1) + 2) / 3;
                if (col != null) {
                    int r = col.i("red"), g = col.i("green"), b = col.i("blue"), alpha = col.i("alpha");
                    if (troop != null && stack.size() == 1) alpha = BattleTone.flashAlpha(r, g, b, alpha);
                    host.screen("flash", new int[] {r, g, b, alpha, ticks}, "");
                }
                if (c.b(2)) waitTicks = Math.max(1, ticks);
            }
            case 225 -> {                                   // shake the screen: power, speed, frames, wait
                int ticks = (c.i(2) + 2) / 3;
                host.screen("shake", new int[] {c.i(0), c.i(1), ticks}, "");
                if (c.b(3)) waitTicks = Math.max(1, ticks);
            }
            case 314 -> {
                int actor = c.i(0) == 0 ? c.i(1) : s.var(c.i(1));
                if (actor <= 11) host.recover(actor);
            }
            case 354 -> {                                   // Return to Title, terminal even inside a common event
                s.reachTitle(mapId, eventId);
                host.screen("tone", new int[] {0, 0, 0, 0, 10}, "");
                host.screen("fade", new int[] {255, 10}, "");
                stack.clear();
                return;
            }
            case 353 -> {
                if (saveEndingRetry(f, s)) host.gameOverAfterLoss();
                else host.gameOver();
                stack.clear();
                return;
            }
            case 231, 232 -> {                              // show / move picture
                boolean move = c.code() == 232;
                int x = c.i(3) == 0 ? c.i(4) : s.var(c.i(4)), y = c.i(3) == 0 ? c.i(5) : s.var(c.i(5));
                int ticks = move ? (c.i(10) + 2) / 3 : 0;
                host.screen("pic", new int[] {c.i(0), c.i(2), x, y, c.i(6), c.i(7), c.i(8), c.i(9), ticks}, move ? "" : c.s(1));
                if (move && c.b(11)) waitTicks = Math.max(1, ticks);
            }
            case 235 -> host.screen("erase", new int[] {c.i(0)}, "");
            case 103 -> {                                   // number input: [variable, digits]
                numberVar = c.i(0);
                numberDigits = Math.max(1, c.i(1));
                int[] r = numberRange(numberDigits);
                awaiting = true;
                host.message("", 0, 2, "", List.of(String.valueOf(r[0]), String.valueOf(r[1]), String.valueOf(numberDigits)), NUMBER_INPUT);
            }
            case 355 -> {
                StringBuilder code = new StringBuilder(c.s(0));
                for (int k = f.index + 1; k < f.list.size() && f.list.get(k).code() == 655; k++) code.append('\n').append(f.list.get(k).s(0));
                if (code.toString().strip().equals("call_keep")) {
                    storage = new ItemStorage(host);
                    awaiting = true;
                    break;
                }
                // the lines the mod's little Ruby runs (variables, parameters, items...); the rest as before
                StringBuilder rest = new StringBuilder();
                Ruby.run(code.toString(), world(), line -> rest.append(rest.isEmpty() ? "" : "\n").append(line));
                if (!rest.isEmpty()) {
                    var done = host.script(rest.toString(), f.mapId, f.eventId);
                    if (done != null) { routeDone = done; screenWait = true; }      // (a scene: the event waits for it)
                }
            }
            case 302 -> {                                   // shop: its goods, then the lines of more (605)
                List<int[]> goods = new java.util.ArrayList<>();
                goods.add(new int[] {c.i(0), c.i(1), c.i(2), c.i(3)});
                for (int k = f.index + 1; k < f.list.size() && f.list.get(k).code() == 605; k++) {
                    Cmd g = f.list.get(k);
                    goods.add(new int[] {g.i(0), g.i(1), g.i(2), g.i(3)});
                }
                var done = host.shop(goods, c.b(4));
                if (done != null) { routeDone = done; screenWait = true; }      // (the event waits for the shop to close)
            }
            case 303 -> {                                   // name input: [actor, max characters] - typed by the player
                nameActor = c.i(0);
                nameMax = Math.max(1, c.i(1));
                awaiting = true;
                String now = host.playerName();
                if (now.isEmpty()) now = s.name(nameActor);
                host.message("", 0, 2, "", List.of(String.valueOf(Math.max(1, c.i(1))), now == null ? "" : now), NAME_INPUT);
            }
            case 320 -> s.setName(c.i(0), c.s(1));          // change actor name
            case 203 -> {                                   // set event location: direct / by variables
                if (c.i(1) <= 1 && f.characterMap(c.i(0), host.currentMap()) >= 0) {
                    int x = c.i(1) == 0 ? c.i(2) : s.var(c.i(2)), y = c.i(1) == 0 ? c.i(3) : s.var(c.i(3));
                    host.placeEvent(c.i(0) == 0 ? f.eventId : c.i(0), x, y, c.i(4), f.mapId);
                }
            }
            case 212 -> {                                   // show animation on a character
                int on = f.characterMap(c.i(0), host.currentMap());
                if (on < 0) break;
                int ticks = host.animation(c.i(0), c.i(1), on, f.eventId);
                if (c.b(2) && ticks > 0) waitTicks = ticks;
            }
            case 213 -> {                                   // balloon icon
                int on = f.characterMap(c.i(0), host.currentMap());
                if (on < 0) break;
                // Edith's empty marker two rows above her has no entity. Anchor both signs to her head.
                int target = on == 85 && f.eventId == 9 && c.i(0) == 10 ? 7 : c.i(0);
                host.balloon(target, c.i(1), on, f.eventId);
                if (c.b(2)) waitTicks = 26;                 // (8 frames of 8, and a little after: 76 frames)
            }
            case 322 -> {                                   // change actor graphic: kept, for the sprite and face
                s.setFlag("sprite" + c.i(0), c.s(1) + "|" + c.i(2));
                s.setFlag("face" + c.i(0), c.s(3) + "|" + c.i(4));
            }
            case 134, 135, 136 -> s.setFlag(c.code() == 134 ? "noSave" : c.code() == 135 ? "noMenu" : "noEncounter",
                    c.i(0) == 0 ? "1" : null);              // 0 = disable, 1 = enable
            case 204 -> {
                if (troop != null) break;
                // Only a previous scroll blocks this command. Dialogue starts during the new one.
                if (scrollTicks > 0) { waitingForScroll = true; return; }
                double perFrame = Math.pow(2, c.i(2)) / 256.0;
                scrollTicks = Math.max(1, (int) Math.ceil(c.i(1) / perFrame / 3));
                Cmd next = f.index + 1 < f.list.size() ? f.list.get(f.index + 1) : null;
                int animation = next != null && next.code() == 212 && next.b(2) ? next.i(1) : 0;
                host.screen("scroll", new int[] {f.mapId, f.eventId, c.i(0), c.i(1), scrollTicks, animation}, "");
            }
            case 104 -> {                                   // select item: a key item's id into the variable, 0 = none
                List<Object[]> keys = host.keyItems();
                selectVar = c.i(0);
                selectIds = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (Object[] k : keys) { selectIds.add((Integer) k[0]); names.add((String) k[1]); }
                if (names.isEmpty()) { s.setVar(selectVar, 0); selectVar = 0; }
                else {
                    awaiting = true;
                    host.message("", 0, 2, "", names, names.size() + 1);
                }
            }
            case 236 -> {                                   // weather: :none / :rain / :storm / :snow, power, frames, wait
                host.weather(switch (c.s(0)) { case "rain" -> 1; case "storm" -> 2; case "snow" -> 3; default -> 0; },
                        c.i(1), (c.i(2) + 2) / 3);
                if (c.b(3)) waitTicks = Math.max(1, (c.i(2) + 2) / 3);
            }
            case 124 -> {                                   // timer: start (seconds) / stop
                if (c.i(0) == 0) s.setFlag("timer", String.valueOf(System.currentTimeMillis() + c.i(1) * 1000L));
                else s.setFlag("timer", null);
            }
            case 105 -> {                                   // scrolling text: shown as one message, its 405 lines
                StringBuilder text = new StringBuilder();
                int k = f.index + 1;
                while (k < f.list.size() && f.list.get(k).code() == 405) {
                    if (!text.isEmpty()) text.append('\n');
                    text.append(f.list.get(k).s(0));
                    k++;
                }
                f.index = k;
                awaiting = true;
                host.message("", 0, 1, expand(text.toString(), s), List.of(), 0);
                return;
            }
            case 331, 332, 333, 334, 335, 336, 337, 339, 340 -> { if (troop != null) troop.command(c.code(), c); }
            case 318 -> host.actorEffect(c.i(0) == 0 ? c.i(1) : s.var(c.i(1)), c.i(2) == 0 ? "learn" : "forget", c.i(3), 0);   // change skills: [kind, actor, op, skill]
            case 604 -> {
                // A concurrent patrol or CE11 can overwrite V4. Never enter another roll after the result.
                if (indent == 1) {
                    int after = EscapeDoor.afterRoll(f.mapId, f.eventId, f.list);
                    if (after >= 0) f.index = after - 1;
                }
            }
            case 352, 206, 283, 284, 281, 138, 211, 216, 261 -> {}   // save screen, vehicles, battle end, battle
                                                            // background, parallax, map name, window colour, transparency,
                                                            // followers, movie: nothing of them here                             // save screen (Minecraft saves itself); vehicles (none here)
            default -> skip("cmd " + c.code());
        }
        f.index++;
    }

    /** Past the commands nested deeper than the current one (a branch that does not run). */
    private static void skip(Frame f) {
        int indent = f.list.get(f.index).indent();
        while (f.index + 1 < f.list.size() && f.list.get(f.index + 1).indent() > indent) f.index++;
    }

    /** {@code cancelType} of a message that is a number input (103): its choices are min, max and digits. */
    public static final int NUMBER_INPUT = -2;
    /** The game's switch that shows what is gained (CUSTOM_GET_WINDOW::DISPLAY_FLAG of the script 入手インフォ). */
    static final int INFO_SWITCH = 22;
    /** A message's cancel type for a name input (303): its "choices" are the most characters and the name offered. */
    public static final int NAME_INPUT = -3;
    private int selectVar;
    private List<Integer> selectIds = List.of();
    private int numberDigits = 1;

    /** The range of a number input: as set_number_range set it, else 0 to the largest number of its digits. */
    private int[] numberRange(int digits) {
        int top = (int) Math.min(Integer.MAX_VALUE, Math.pow(10, digits) - 1);
        int max = numberMax >= 0 ? Math.min(numberMax, top) : top;
        return new int[] {Math.min(numberMin, max), max};
    }

    /** What the game's Ruby lines reach: the story's state, and the hero of the one who runs the event. */
    private Ruby.World world() {
        StoryState st = host.state();
        return new Ruby.World() {
            public int var(int id) { return st.var(id); }
            public void setVar(int id, int value) { st.setVar(id, value); }
            public int gold() { return host.gold(); }
            public int items(int id) { return st.count('i', id); }
            public void gainItem(int id, int n) {
                int before = st.count('i', id);
                st.add('i', id, n);
                int spent = before - st.count('i', id);
                if (spent > 0) {
                    if (id == sourceItem) quotedCount = -1;
                    host.itemUsed(id, spent);
                }
            }
            public int actor(int id, int what) {
                if (what == -2) return host.actorMaxLevel(id);
                return host.gameData(3, id, what == -1 ? 0 : 4 + what, mapId, eventId);
            }
            public void addParam(int actorId, int k, int v) { host.hero("param", k, v); }
            public void changeEquip(int actorId, int slot, int itemId) {
                if (!host.actorCondition(actorId, 0, 0)) return;
                // CE266 enumerates every actor before counting the bag. Scripted removal
                // trades the worn item back just like the menu, including its stack limit.
                if (itemId == 0) {
                    int worn = host.equipped(slot);
                    char kind = slot == 0 ? 'w' : 'a';
                    if (worn <= 0 || st.count(kind, worn) >= 99) return;
                    st.add(kind, worn, 1);
                }
                host.hero("equip", slot, itemId);
            }
            public String name(int actorId) { return actorName(st, actorId); }
            public void setName(int actorId, String name) { st.setName(actorId, name); }
            public void numberRange(int min, int max) { numberMin = min; numberMax = max; }
            public void recipe(char kind, int id, boolean on) { dev.bs2mc.rpg.Synthesis.set(st, kind, id, on); }
            public boolean recipeOn(char kind, int id) { return dev.bs2mc.rpg.Synthesis.on(st, kind, id); }
            public void selfSwitches(int mapId, int eventId, String ch, boolean on) {
                if (!on) st.clearSelf(mapId, eventId, ch);
                else if (mapId >= 0 && eventId >= 0)                   // (on for "all": not in the game)
                    for (String c : ch == null ? List.of("A", "B", "C", "D") : List.of(ch)) st.setSelf(mapId, eventId, c, true);
            }
        };
    }

    /** 101 and its 401 lines; with the choices of a 102 right after it, as the game shows them together. */
    private void message(Frame f, Cmd c) {
        StringBuilder text = new StringBuilder();
        int k = f.index + 1;
        while (k < f.list.size() && f.list.get(k).code() == 401) {
            if (!text.isEmpty()) text.append('\n');
            text.append(f.list.get(k).s(0));
            k++;
        }
        String t = expand(text.toString(), host.state());
        if (invasion && f.index == 4 && k < f.list.size() && f.list.get(k).code() == 205) {
            f.index = k;
            host.invasion(t);
            return;
        }
        // The S6 notification goes straight into CE50. Keep the damage and animation on the original page.
        if (troop != null && host.state().sw(6) && k < f.list.size()
                && f.list.get(k).code() == 117 && f.list.get(k).i(0) == 50) {
            f.index = k;
            host.backstab(t.replace("\\.", "").replace("\\^", ""));
            return;
        }
        // A short standalone line during a live troop page has no player answer.
        // Leave choices, number/name/item input, scripted pauses and exchanges modal.
        if (troop != null && !adult() && k == f.index + 2 && k < f.list.size()
                && !t.isBlank() && t.length() <= 100 && !t.contains("\\")
                && switch (f.list.get(k).code()) {
                    case 101, 102, 103, 104, 105, 303 -> false;
                    default -> true;
                }) {
            String name = StoryData.speaker(host.state(), f.list, f.index);
            if (host.battleLine(name.isBlank() ? t : name + " — " + t)) {
                f.index = k;
                return;
            }
        }
        // Two seconds plus the original character time. Never reinterpret explicit waits or inputs.
        if (k == f.index + 2 && k < f.list.size() && c.s(0).isEmpty()
                && timedNotice(f.index, f.list.get(k).code()) && !t.contains("\\") && !t.startsWith("\""))
            t += "\\|\\|\\^";
        // Keep the exact text used by timed cards, credits and the opening. The story
        // screen styles each line separately, so the name cannot recolour the reply.
        if (f.mapId != 7 && f.mapId != 99 && f.mapId != 110 && f.mapId != 121
                && !t.isBlank() && !t.contains("\\^")) {
            String speaker = StoryData.speaker(host.state(), f.list, f.index);
            if (!speaker.isBlank()) t = "\\C[6]" + speaker + "\\C[0]\n" + t;
        }
        awaiting = true;
        if (k < f.list.size() && f.list.get(k).code() == 102) {
            Cmd ch = f.list.get(k);
            f.index = k;                                  // the answer is for this 102
            choiceIndent = ch.indent();
            Choices g = choices(f, k);
            choice = g;
            host.message(c.s(0), c.i(1), c.i(3), t, g.texts, g.cancel);
        } else {
            f.index = k;
            host.message(c.s(0), c.i(1), c.i(3), t, List.of(), 0);
        }
    }

    /**
     * The choices on screen (the game's script 選択肢拡張): 102s one right after another (each after the 404 of the one
     * before, same indent) are one list; an item with if(...) in its text whose condition is false is left out.
     * Items: {index of its 102, its index there}.
     */
    private record Choices(List<String> texts, List<int[]> items, int cancel, int cancelPick, int cancelAt, int first, int end) {}

    private Choices choice;

    private Choices choices(Frame f, int at) {
        List<String> texts = new ArrayList<>();
        List<int[]> items = new ArrayList<>();
        int cancelPick = -1, cancelAt = -1, end = at, k = at;
        int indent = f.list.get(at).indent();
        while (k < f.list.size() && f.list.get(k).code() == 102 && f.list.get(k).indent() == indent) {
            Cmd c = f.list.get(k);
            List<?> opts = c.list(0);
            int ct = c.i(1);                             // 0: no cancel, 1-4: as that item, 5: its own branch
            if (ct == 5) { cancelAt = k; cancelPick = -1; }
            for (int n = 0; n < opts.size(); n++) {
                String t = opts.get(n) instanceof String str ? str : "";
                Matcher m = CHOICE_IF.matcher(t);
                if (m.find()) {
                    if (!choiceCondition(m.group(1))) continue;
                    t = m.replaceAll("");
                }
                t = CHOICE_EN.matcher(t).replaceAll("");
                if (ct == n + 1) { cancelPick = items.size(); cancelAt = -1; }   // (the later 102's cancel wins)
                items.add(new int[] {k, n});
                texts.add(expand(t.strip(), host.state()));
            }
            end = end404(f, k);
            k = end + 1;
        }
        // to the client: whether cancel does anything (it sends -1); here: what it picks
        int cancel = cancelPick >= 0 ? cancelPick + 1 : cancelAt >= 0 ? 5 : 0;
        return new Choices(texts, items, cancel, cancelPick, cancelAt, at, end);
    }

    /** The 404 that ends the 102 at {@code at}. */
    private static int end404(Frame f, int at) {
        int indent = f.list.get(at).indent();
        for (int k = at + 1; k < f.list.size(); k++) if (f.list.get(k).code() == 404 && f.list.get(k).indent() == indent) return k;
        return f.list.size() - 1;
    }

    private static final Pattern CHOICE_IF = Pattern.compile("if\\((.+?)\\)"), CHOICE_EN = Pattern.compile("en\\((.+?)\\)");

    /** A choice's condition, as the script evaluates it: s[n] a switch, v[n] a variable, with ==, !=, >=, <=, >, <, !, &&, ||. */
    private boolean choiceCondition(String expr) {
        try {
            String e = expr.replaceAll("\\s+", "");
            for (String or : e.split("\\|\\|")) {
                boolean all = true;
                for (String and : or.split("&&")) all &= choiceTerm(and);
                if (all) return true;
            }
            return false;
        } catch (RuntimeException ex) {
            return true;                                 // (not understood: shown)
        }
    }

    private boolean choiceTerm(String t) {
        if (t.startsWith("!")) return !choiceTerm(t.substring(1));
        Matcher m = Pattern.compile("^(.+?)(==|!=|>=|<=|>|<)(.+)$").matcher(t);
        if (!m.find()) return choiceValue(t) != 0;
        long a = choiceValue(m.group(1)), b = choiceValue(m.group(3));
        return switch (m.group(2)) {
            case "==" -> a == b; case "!=" -> a != b; case ">=" -> a >= b; case "<=" -> a <= b; case ">" -> a > b; default -> a < b;
        };
    }

    private long choiceValue(String t) {
        StoryState st = host.state();
        Matcher m = Pattern.compile("^([sv])\\[(\\d+)\\]$").matcher(t);
        if (m.find()) return m.group(1).equals("s") ? (st.sw(Integer.parseInt(m.group(2))) ? 1 : 0) : st.var(Integer.parseInt(m.group(2)));
        if (t.equals("true")) return 1;
        if (t.equals("false")) return 0;
        return Long.parseLong(t);
    }


    private static final Pattern VAR = Pattern.compile("\\\\[Vv]\\[(\\d+)]"), NAME = Pattern.compile("\\\\[NnPp]\\[(\\d+)]");

    /** The game's \V[n] (a variable) and \N[n] / \P[n] (an actor's name) put in; the client draws or drops the rest. */
    static String expand(String t, StoryState s) {
        for (int pass = 0; pass < 2; pass++) {                  // (a variable can hold... no: names can hold \V)
            Matcher m = VAR.matcher(t);
            StringBuilder b = new StringBuilder();
            while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(String.valueOf(s.var(Integer.parseInt(m.group(1))))));
            m.appendTail(b);
            t = b.toString();
            m = NAME.matcher(t);
            b = new StringBuilder();
            while (m.find()) {
                int id = Integer.parseInt(m.group(1));
                int actor = m.group().charAt(1) == 'P' || m.group().charAt(1) == 'p' ? 1 : id;
                m.appendReplacement(b, Matcher.quoteReplacement(actorName(s, actor)));
            }
            m.appendTail(b);
            t = b.toString();
        }
        return t;
    }

    private static String actorName(StoryState s, int actor) {
        String given = s.name(actor);
        return given != null ? given : StoryData.actorName(actor);
    }

    private boolean condition(Frame f, Cmd c, StoryState s) {
        return switch (c.i(0)) {
            case 0 -> s.sw(c.i(1)) == (c.i(2) == 0);
            case 1 -> {
                int a = s.var(c.i(1)), b = c.i(2) == 0 ? c.i(3) : s.var(c.i(3));
                yield switch (c.i(4)) {
                    case 0 -> a == b;
                    case 1 -> a >= b;
                    case 2 -> a <= b;
                    case 3 -> a > b;
                    case 4 -> a < b;
                    default -> a != b;
                };
            }
            case 2 -> s.self(f.mapId, f.eventId, c.s(1)) == (c.i(2) == 0);
            case 4 -> switch (c.i(2)) {
                case 1 -> actorName(s, c.i(1)).equals(c.s(3));     // the prologue names actor 1 before class selection
                case 0 -> s.hasCompanion(c.i(1)) || host.actorCondition(c.i(1), 0, 0);
                case 2, 3, 4, 5, 6 -> host.actorCondition(c.i(1), c.i(2), c.i(3));
                default -> { skip("if actor " + c.i(2)); yield false; }
            };
            case 5 -> {
                // In 111 the index always addresses one troop slot, never the whole party (-1 in 331).
                if (troop == null || c.params().size() < 3 || !(c.params().get(1) instanceof Number)
                        || !(c.params().get(2) instanceof Number) || c.i(1) < 0
                        || !(c.i(2) == 0 || c.i(2) == 1 && c.i(3) > 0)) {
                    skip("if 5");
                    yield false;
                }
                yield troop.enemyCondition(c.i(1), c.i(2), c.i(3));
            }
            case 7 -> {
                int g = host.gold(), v = c.i(1);
                yield switch (c.i(2)) {
                    case 0 -> g >= v;
                    case 1 -> g <= v;
                    default -> g < v;
                };
            }
            case 11 -> host.pressed(c.i(1));             // a button held (the player's moving keys as the game's arrows)
            case 12 -> Ruby.truthy(Ruby.eval(c.s(1), world()));   // a script
            case 6 -> (c.i(1) == 0 && f.strikeFacing >= 0 ? f.strikeFacing
                    : host.gameData(5, c.i(1), 2, f.mapId, f.eventId)) == c.i(2);   // a character faces a direction (-1 the player)
            case 8 -> s.count('i', c.i(1)) > 0;
            case 9 -> s.count('w', c.i(1)) > 0 || (c.b(2) && host.wears('w', c.i(1)));     // (include equipped)
            case 10 -> s.count('a', c.i(1)) > 0 || (c.b(2) && host.wears('a', c.i(1)));
            default -> {
                skip("if " + c.i(0));
                yield false;                              // timer, enemies, facing, buttons, scripts, vehicles: not yet
            }
        };
    }

    // Actor 62 starts at level 1 and has no EXP source other than donations. CE201
    // resets both the actor and V37, so old worlds need no additional saved counter.
    private static int humptyLevel(int paid) {
        int level = 1;
        while (level < 99 && dev.bs2mc.rpg.Hero.expFor(62, level + 1) <= paid) level++;
        return level;
    }

    private void variables(Frame f, Cmd c, StoryState s) {
        int value = switch (c.i(3)) {
            case 0 -> c.i(4);
            case 1 -> s.var(c.i(4));
            case 2 -> c.i(4) + random.nextInt(Math.max(1, c.i(5) - c.i(4) + 1));
            case 3 -> switch (c.i(4)) {                  // game data
                case 0 -> s.count('i', c.i(5));
                case 1 -> s.count('w', c.i(5));
                case 2 -> s.count('a', c.i(5));
                case 7 -> switch (c.i(5)) {
                    case 2 -> host.gold();
                    case 3 -> s.steps();
                    default -> host.gameData(7, c.i(5), c.i(6), f.mapId, f.eventId);
                };
                case 4 -> troop == null ? 0 : troop.enemyData(c.i(5), c.i(6));
                case 3 -> c.i(5) == 62 && c.i(6) == 0 ? humptyLevel(s.var(37))
                        : host.gameData(3, c.i(5), c.i(6), f.mapId, f.eventId);
                case 5 -> host.gameData(5, c.i(5), c.i(6), f.mapId, f.eventId);
                default -> { skip("var 3/" + c.i(4)); yield 0; }
            };
            case 4 -> Ruby.toInt(Ruby.eval(c.s(4), world()));   // a script's value
            default -> { skip("var " + c.i(3)); yield 0; }
        };
        for (int id = c.i(0); id <= c.i(1); id++) {
            int a = s.var(id);
            int r = switch (c.i(2)) {
                case 0 -> value;
                case 1 -> a + value;
                case 2 -> a - value;
                case 3 -> a * value;
                case 4 -> value == 0 ? a : a / value;
                default -> value == 0 ? a : a % value;
            };
            int now = Math.clamp(r, -99_999_999, 99_999_999);
            s.setVar(id, now);
            if (id == StoryState.SEN && now != a && !(c.i(2) == 0 && value == 100))
                host.senChanged(now, now - a);
        }
    }

    /** A constant, or the value of variable {@code value} (operand type 1). */
    private static int operand(int type, int value, StoryState s) {
        return type == 0 ? value : s.var(value);
    }
}
