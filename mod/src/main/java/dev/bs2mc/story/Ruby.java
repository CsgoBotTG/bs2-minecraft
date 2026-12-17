package dev.bs2mc.story;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The little Ruby the game's events hold (Script 355/655, Control Variables by script, Conditional Branch by script):
 * 68 kinds of line in the whole game (counted 10.12.2026), all of them small - variables and arithmetic, the
 * conditional {@code a > b ? x : y}, {@code for i in 1..8 ... end}, {@code x if cond}, and calls on a handful of the
 * engine's objects: {@code $game_variables[n]}, {@code $game_actors[n].param(k) / .level / .name / .add_param(k, v)
 * / .change_equip_by_id(slot, id)}, {@code $game_party.gold / .item_container(RPG::Item)[id] / .gain_item($data_items[id], n)},
 * {@code [a, b].min}, {@code .to_f .ceil}. A statement it does not know (a weather effect, a scene, the spirits...)
 * goes whole to {@code other}, as the mod handled such lines before (Scripts, StoryRunner).
 *
 * <p>Not a Ruby: no classes, no blocks, no strings beyond literals. Enough to run the game's own lines faithfully;
 * a line beyond it is passed over the way it was before.
 */
public final class Ruby {
    /** What the lines read and change: the story's state and the hero (the player who runs the event). */
    public interface World {
        int var(int id);
        void setVar(int id, int value);
        default int gold() { return 0; }
        default int items(int id) { return 0; }
        default void gainItem(int id, int n) {}
        /** param k (0 mhp ... 7 luk), or -1 the level, -2 the max level, of actor {@code id}. */
        default int actor(int id, int what) { return 0; }
        default void addParam(int actorId, int k, int v) {}
        default void changeEquip(int actorId, int slot, int itemId) {}
        default String name(int actorId) { return ""; }
        default void setName(int actorId, String name) {}
        /** set_number_range(min, max): the range of the next number input. */
        default void numberRange(int min, int max) {}
        /** The synthesis script's recipes (w_recipe_switch_on(id) ...): kind 'i' / 'w' / 'a', id 0 = all of the kind. */
        default void recipe(char kind, int id, boolean on) {}
        default boolean recipeOn(char kind, int id) { return false; }
        /** adv_self_switches(map, event, channel, value): -1 / null = "all". */
        default void selfSwitches(int mapId, int eventId, String ch, boolean on) {}
    }

    private static final java.util.regex.Pattern RECIPE =
            java.util.regex.Pattern.compile("(?:([iwa])_)?recipe_(all_)?switch_(on|off)(\\?)?");

    private final World w;
    private final Consumer<String> other;
    private final Map<String, Object> locals = new HashMap<>();
    private List<Tok> toks;
    private int pos;
    private String src;

    private Ruby(World w, Consumer<String> other) {
        this.w = w;
        this.other = other;
    }

    /** Runs {@code code}; each statement it cannot run goes to {@code other} as its source text. */
    public static void run(String code, World w, Consumer<String> other) {
        Ruby r = new Ruby(w, other);
        try {
            r.toks = lex(code);
            r.src = code;
            r.pos = 0;
            r.block(false);
        } catch (RuntimeException e) {
            other.accept(code);                          // (could not even read it: as before, whole)
        }
    }

    /** The value of an expression (Control Variables by script: a number; Conditional Branch: true or not). */
    public static Object eval(String code, World w) {
        try {
            return evalStrict(code, w);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** As {@link #eval}, but what it cannot work out throws (for /bs2 dev rubycheck). */
    static Object evalStrict(String code, World w) {
        Ruby r = new Ruby(w, s -> {});
        r.toks = lex(code);
        r.src = code;
        r.pos = 0;
        Object v = null;
        while (r.peek().k != K.END) {
            if (r.peek().k == K.NL) { r.pos++; continue; }
            v = r.statement(true);
        }
        return v;
    }

    /** A number or a list of numbers, as a list. */
    private static List<Integer> ids(Object v) {
        if (v instanceof List<?> l) return l.stream().map(Ruby::toInt).toList();
        return List.of(toInt(v));
    }

    public static int toInt(Object v) {
        if (v instanceof Number n) return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, n.longValue()));
        if (v instanceof Boolean b) return b ? 1 : 0;
        return 0;
    }

    public static boolean truthy(Object v) {
        return v != null && !Boolean.FALSE.equals(v);
    }

    // ---- reading -----------------------------------------------------------------------------------------------------

    private enum K { NUM, STR, ID, GLOBAL, CONST, OP, NL, END }

    private record Tok(K k, String s, double n, int at) {}

    private static List<Tok> lex(String c) {
        List<Tok> out = new ArrayList<>();
        int i = 0, n = c.length();
        while (i < n) {
            char ch = c.charAt(i);
            if (ch == '#') { while (i < n && c.charAt(i) != '\n') i++; continue; }
            if (ch == '\n' || ch == ';') { out.add(new Tok(K.NL, "\n", 0, i)); i++; continue; }
            if (Character.isWhitespace(ch)) { i++; continue; }
            int start = i;
            if (Character.isDigit(ch)) {
                while (i < n && (Character.isDigit(c.charAt(i)) || c.charAt(i) == '_')) i++;
                if (i + 1 < n && c.charAt(i) == '.' && Character.isDigit(c.charAt(i + 1))) {
                    i++;
                    while (i < n && Character.isDigit(c.charAt(i))) i++;
                }
                out.add(new Tok(K.NUM, c.substring(start, i), Double.parseDouble(c.substring(start, i).replace("_", "")), start));
                continue;
            }
            if (ch == '"' || ch == '\'') {
                i++;
                StringBuilder b = new StringBuilder();
                while (i < n && c.charAt(i) != ch) { if (c.charAt(i) == '\\' && i + 1 < n) i++; b.append(c.charAt(i++)); }
                i++;
                out.add(new Tok(K.STR, b.toString(), 0, start));
                continue;
            }
            if (ch == '$' || ch == '@' || Character.isLetter(ch) || ch == '_') {
                i++;
                while (i < n && (Character.isLetterOrDigit(c.charAt(i)) || c.charAt(i) == '_')) i++;
                if (i < n && (c.charAt(i) == '?' || c.charAt(i) == '!') && ch != '$' && (i + 1 >= n || c.charAt(i + 1) != '=')
                        && (i + 1 >= n || !Character.isWhitespace(c.charAt(i + 1)) || c.charAt(i) == '!')) i++;   // (empty? save!)
                String s = c.substring(start, i);
                // RPG::Item and the like: one name
                while (i + 2 < n && c.startsWith("::", i)) {
                    i += 2;
                    while (i < n && (Character.isLetterOrDigit(c.charAt(i)) || c.charAt(i) == '_')) i++;
                    s = c.substring(start, i);
                }
                out.add(new Tok(ch == '$' ? K.GLOBAL : Character.isUpperCase(ch) ? K.CONST : K.ID, s, 0, start));
                continue;
            }
            String[] ops = {"**", "==", "!=", ">=", "<=", "&&", "||", "+=", "-=", "*=", "/=", "..", "<<"};
            String op = null;
            for (String o : ops) if (c.startsWith(o, i)) { op = o; break; }
            if (op == null) op = String.valueOf(ch);
            i += op.length();
            out.add(new Tok(K.OP, op, 0, start));
        }
        out.add(new Tok(K.END, "", 0, n));
        return out;
    }

    private Tok peek() {
        return toks.get(pos);
    }

    private Tok next() {
        return toks.get(pos++);
    }

    private boolean isOp(String s) {
        Tok t = peek();
        return t.k == K.OP && t.s.equals(s);
    }

    private boolean isWord(String s) {
        Tok t = peek();
        return t.k == K.ID && t.s.equals(s);
    }

    private void expect(String s) {
        Tok t = next();
        if (!t.s.equals(s)) throw new IllegalStateException("expected " + s + " at " + t.at);
    }

    /** Newlines inside an expression that is not over (after an operator, a comma, an opening bracket). */
    private void skipNl() {
        while (peek().k == K.NL) pos++;
    }

    // ---- statements -------------------------------------------------------------------------------------------------

    /** Statements up to the end (or, inside a block, to its {@code end}/{@code else}). */
    private void block(boolean inner) {
        while (true) {
            Tok t = peek();
            if (t.k == K.END) return;
            if (t.k == K.NL) { pos++; continue; }
            if (inner && t.k == K.ID && (t.s.equals("end") || t.s.equals("else"))) return;
            int start = pos;
            try {
                statement(false);
                if (peek().k != K.NL && peek().k != K.END && !(inner && (isWord("end") || isWord("else"))))
                    throw new Unknown();
            } catch (Unknown u) {
                // the whole statement as written, to whoever knows it
                pos = start;
                int depth = 0;
                while (peek().k != K.END && !(depth == 0 && peek().k == K.NL)) {
                    Tok x = next();
                    if (x.k == K.OP && (x.s.equals("(") || x.s.equals("["))) depth++;
                    if (x.k == K.OP && (x.s.equals(")") || x.s.equals("]"))) depth--;
                }
                int from = toks.get(start).at, to = peek().at;
                other.accept(src.substring(from, Math.min(to, src.length())).trim());
            }
        }
    }

    /** Something Ruby that is not ours: the statement goes elsewhere. */
    private static final class Unknown extends RuntimeException {
        Unknown() { super(null, null, false, false); }
    }

    private Object statement(boolean value) {
        if (isWord("for")) {
            pos++;
            String var = next().s;
            if (!isWord("in")) throw new Unknown();
            pos++;
            int from = toInt(expr()), to;
            boolean exclusive = isOp(".") ;
            expect("..");
            if (isOp(".")) { pos++; exclusive = true; }
            to = toInt(expr());
            if (isWord("do")) pos++;
            int body = pos;
            for (int i = from; exclusive ? i < to : i <= to; i++) {
                locals.put(var, (long) i);
                pos = body;
                block(true);
            }
            if (from > to) { pos = body; skipBlock(); }
            expect("end");
            return null;
        }
        if (isWord("if") || isWord("unless")) {
            boolean unless = next().s.equals("unless");
            boolean c = truthy(expr()) != unless;
            if (isWord("then")) pos++;
            if (c) {
                block(true);
                if (isWord("else")) { pos++; skipBlock(); }
            } else {
                skipBlock();
                if (isWord("else")) { pos++; block(true); }
            }
            expect("end");
            return null;
        }
        int start = pos;
        Object v = simple();
        if (isWord("if") || isWord("unless")) {           // x if cond: run x only then (so read it again then)
            boolean unless = next().s.equals("unless");
            int afterStmt = pos;
            boolean c = truthy(expr()) != unless;
            int end = pos;
            if (c) {
                pos = start;
                v = simpleRun();
                pos = end;
            }
            return v;
        }
        return v;
    }

    /** The statement read once without running (for "x if cond"): then run when the condition holds. */
    private boolean dry;

    private Object simple() {
        dry = true;
        try {
            int start = pos;
            Object v = assignment();
            if (isWord("if") || isWord("unless")) return v;
            pos = start;
            dry = false;
            return assignment();
        } finally {
            dry = false;
        }
    }

    private Object simpleRun() {
        dry = false;
        return assignment();
    }

    private void skipBlock() {
        int depth = 0;
        while (peek().k != K.END) {
            Tok t = peek();
            if (t.k == K.ID && (t.s.equals("for") || t.s.equals("while") || t.s.equals("do"))) depth++;
            if (t.k == K.ID && t.s.equals("if") && (pos == 0 || toks.get(pos - 1).k == K.NL)) depth++;
            if (t.k == K.ID && t.s.equals("end")) {
                if (depth == 0) return;
                depth--;
            }
            if (t.k == K.ID && t.s.equals("else") && depth == 0) return;
            pos++;
        }
    }

    private Object assignment() {
        int start = pos;
        Tok t = peek();
        // $game_variables[e] (op)= v
        if (t.k == K.GLOBAL && t.s.equals("$game_variables") && toks.get(pos + 1).s.equals("[")) {
            pos += 2;
            skipNl();
            int id = toInt(expr());
            expect("]");
            String op = peek().k == K.OP ? peek().s : "";
            if (op.equals("=") || op.equals("+=") || op.equals("-=") || op.equals("*=") || op.equals("/=")) {
                pos++;
                skipNl();
                Object v = expr();
                if (dry) return null;
                long cur = w.var(id), x = v instanceof Number n ? (op.equals("=") ? (long) Math.floor(n.doubleValue()) : n.longValue()) : toInt(v);
                long r = switch (op) {
                    case "+=" -> cur + x;
                    case "-=" -> cur - x;
                    case "*=" -> cur * x;
                    case "/=" -> x == 0 ? cur : Math.floorDiv(cur, x);
                    default -> x;
                };
                w.setVar(id, (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, r)));
                return r;
            }
            pos = start;
        }
        // local = v
        if (t.k == K.ID && toks.get(pos + 1).k == K.OP && toks.get(pos + 1).s.equals("=")) {
            pos += 2;
            skipNl();
            Object v = expr();
            if (!dry) locals.put(t.s, v);
            return v;
        }
        // $game_actors[a].name = v
        if (t.k == K.GLOBAL && t.s.equals("$game_actors")) {
            pos++;
            expect("[");
            int id = toInt(expr());
            expect("]");
            if (isOp(".") && toks.get(pos + 1).s.equals("name") && toks.get(pos + 2).s.equals("=")) {
                pos += 3;
                Object v = expr();
                if (!dry) w.setName(id, v == null ? "" : v.toString());
                return v;
            }
            pos = start;
        }
        return expr();
    }

    // ---- expressions -----------------------------------------------------------------------------------------------

    private Object expr() {
        Object c = or();
        if (isOp("?")) {
            pos++;
            skipNl();
            Object a = expr();
            skipNl();
            expect(":");
            skipNl();
            Object b = expr();
            return truthy(c) ? a : b;
        }
        return c;
    }

    private Object or() {
        Object a = and();
        while (isOp("||") || isWord("or")) {
            pos++;
            skipNl();
            Object b = and();
            a = truthy(a) ? a : b;
        }
        return a;
    }

    private Object and() {
        Object a = not();
        while (isOp("&&") || isWord("and")) {
            pos++;
            skipNl();
            Object b = not();
            a = truthy(a) ? b : a;
        }
        return a;
    }

    private Object not() {
        if (isOp("!") || isWord("not")) {
            pos++;
            return !truthy(not());
        }
        return compare();
    }

    private Object compare() {
        Object a = add();
        while (peek().k == K.OP && List.of("==", "!=", ">", "<", ">=", "<=").contains(peek().s)) {
            String op = next().s;
            skipNl();
            Object b = add();
            if (op.equals("==")) a = eq(a, b);
            else if (op.equals("!=")) a = !eq(a, b);
            else {
                double x = num(a), y = num(b);
                a = switch (op) { case ">" -> x > y; case "<" -> x < y; case ">=" -> x >= y; default -> x <= y; };
            }
        }
        return a;
    }

    private static boolean eq(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return x.doubleValue() == y.doubleValue();
        return a == null ? b == null : a.equals(b);
    }

    private Object add() {
        Object a = mul();
        while (isOp("+") || isOp("-")) {
            String op = next().s;
            skipNl();
            Object b = mul();
            if (op.equals("+") && (a instanceof String || b instanceof String)) a = String.valueOf(a) + b;
            else a = arith(a, b, op);
        }
        return a;
    }

    private Object mul() {
        Object a = unary();
        while (isOp("*") || isOp("/") || isOp("%") || isOp("**")) {
            String op = next().s;
            skipNl();
            a = arith(a, unary(), op);
        }
        return a;
    }

    private static Object arith(Object a, Object b, String op) {
        boolean ints = a instanceof Long && b instanceof Long;
        if (ints) {
            long x = (Long) a, y = (Long) b;
            return switch (op) {
                case "+" -> x + y;
                case "-" -> x - y;
                case "*" -> x * y;
                case "/" -> y == 0 ? 0L : Math.floorDiv(x, y);
                case "%" -> y == 0 ? 0L : Math.floorMod(x, y);
                default -> (long) Math.pow(x, y);
            };
        }
        double x = num(a), y = num(b);
        return switch (op) {
            case "+" -> x + y;
            case "-" -> x - y;
            case "*" -> x * y;
            case "/" -> y == 0 ? 0.0 : x / y;
            case "%" -> y == 0 ? 0.0 : x % y;
            default -> Math.pow(x, y);
        };
    }

    private static double num(Object v) {
        return v instanceof Number n ? n.doubleValue() : v instanceof Boolean b && b ? 1 : 0;
    }

    private Object unary() {
        if (isOp("-")) {
            pos++;
            skipNl();                                    // (the game breaks "-\n$game_variables[n]")
            Object v = unary();
            return v instanceof Long l ? (Object) (-l) : (Object) (-num(v));
        }
        if (isOp("+")) { pos++; return unary(); }
        return postfix(primary());
    }

    // the engine's objects as the lines reach them
    private record Actor(int id) {}
    private record Variables() {}
    private record Actors() {}
    private record Party() {}
    private record DataItems() {}
    private record Item(int id) {}
    private record ItemContainer() {}

    private Object primary() {
        Tok t = next();
        switch (t.k) {
            case NUM -> { return t.s.contains(".") ? (Object) t.n : (Object) (long) t.n; }
            case STR -> { return t.s; }
            case GLOBAL -> {
                return switch (t.s) {
                    case "$game_variables" -> new Variables();
                    case "$game_actors" -> new Actors();
                    case "$game_party" -> new Party();
                    case "$data_items" -> new DataItems();
                    default -> throw new Unknown();
                };
            }
            case CONST -> {
                if (t.s.startsWith("RPG::")) return t.s;
                throw new Unknown();
            }
            case ID -> {
                switch (t.s) {
                    case "true": return true;
                    case "false": return false;
                    case "nil": return null;
                    default: break;
                }
                if (locals.containsKey(t.s) && !isOp("(")) return locals.get(t.s);
                List<Object> args = callArgs();
                if (t.s.equals("set_number_range") && args.size() == 2) {
                    if (!dry) w.numberRange(toInt(args.get(0)), toInt(args.get(1)));
                    return null;
                }
                if (t.s.equals("adv_self_switches") && args.size() == 4) {
                    if (!dry) {
                        Object m = args.get(0), e = args.get(1), ch = args.get(2);
                        boolean on = truthy(args.get(3));
                        List<Integer> maps = "all".equals(m) ? List.of(-1) : ids(m), events = "all".equals(e) ? List.of(-1) : ids(e);
                        List<String> chs = "all".equals(ch) ? java.util.Collections.singletonList(null)
                                : ch instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(String.valueOf(ch));
                        for (int mi : maps) for (int ei : events) for (String c : chs) w.selfSwitches(mi, ei, c, on);
                    }
                    return null;
                }
                var rm = RECIPE.matcher(t.s);                  // [iwa]_recipe_switch_on/off(id), _on?(id), [iwa_]recipe_all_switch_on/off
                if (rm.matches()) {
                    String kinds = rm.group(1) == null ? "iwa" : rm.group(1);
                    boolean all = rm.group(2) != null, on = rm.group(3).equals("on");
                    if (rm.group(4) != null) return args.size() == 1 && w.recipeOn(kinds.charAt(0), toInt(args.get(0)));
                    if (!dry) for (char k : kinds.toCharArray()) w.recipe(k, all ? 0 : toInt(args.get(0)), on);
                    return null;
                }
                throw new Unknown();
            }
            case OP -> {
                if (t.s.equals("(")) {
                    skipNl();
                    Object v = expr();
                    skipNl();
                    expect(")");
                    return v;
                }
                if (t.s.equals("[")) {
                    List<Object> list = new ArrayList<>();
                    skipNl();
                    while (!isOp("]")) {
                        list.add(expr());
                        skipNl();
                        if (isOp(",")) { pos++; skipNl(); }
                    }
                    pos++;
                    return list;
                }
                throw new Unknown();
            }
            default -> throw new Unknown();
        }
    }

    /** ( a, b ) or a bare call's arguments, when they follow. */
    private List<Object> callArgs() {
        List<Object> args = new ArrayList<>();
        if (!isOp("(")) return args;
        pos++;
        skipNl();
        while (!isOp(")")) {
            args.add(expr());
            skipNl();
            if (isOp(",")) { pos++; skipNl(); }
        }
        pos++;
        return args;
    }

    private Object postfix(Object v) {
        while (true) {
            if (isOp("[")) {
                pos++;
                skipNl();
                Object k = expr();
                skipNl();
                expect("]");
                v = index(v, k);
            } else if (isOp(".") && toks.get(pos + 1).k != K.OP) {
                pos++;
                String m = next().s;
                if (isOp("=") ) throw new Unknown();          // (a setter we do not know)
                v = call(v, m, callArgs());
            } else {
                return v;
            }
        }
    }

    private Object index(Object v, Object k) {
        int i = toInt(k);
        if (v instanceof Variables) return (long) w.var(i);
        if (v instanceof Actors) return new Actor(i);
        if (v instanceof DataItems) return new Item(i);
        if (v instanceof ItemContainer) return (long) w.items(i);
        if (v instanceof List<?> l) return i >= 0 && i < l.size() ? l.get(i) : null;
        throw new Unknown();
    }

    private Object call(Object v, String m, List<Object> a) {
        if (v instanceof Actor actor) {
            switch (m) {
                case "param": return (long) w.actor(actor.id, toInt(a.get(0)));
                case "level": return (long) w.actor(actor.id, -1);
                case "max_level": return (long) w.actor(actor.id, -2);
                case "mhp": return (long) w.actor(actor.id, 0);
                case "mmp": return (long) w.actor(actor.id, 1);
                case "name": return w.name(actor.id);
                case "add_param":
                    if (!dry) w.addParam(actor.id, toInt(a.get(0)), toInt(a.get(1)));
                    return null;
                case "change_equip_by_id":
                    if (!dry) w.changeEquip(actor.id, toInt(a.get(0)), toInt(a.get(1)));
                    return null;
                default: throw new Unknown();
            }
        }
        if (v instanceof Party) {
            switch (m) {
                case "gold": return (long) w.gold();
                case "item_container": return new ItemContainer();
                case "gain_item":
                    if (!(a.size() >= 2 && a.get(0) instanceof Item it)) throw new Unknown();
                    if (!dry) w.gainItem(it.id, toInt(a.get(1)));
                    return null;
                default: throw new Unknown();
            }
        }
        if (v instanceof List<?> l) {
            switch (m) {
                case "min": return l.stream().map(Ruby::num).min(Double::compare).map(Ruby::back).orElse(null);
                case "max": return l.stream().map(Ruby::num).max(Double::compare).map(Ruby::back).orElse(null);
                case "size", "length": return (long) l.size();
                default: throw new Unknown();
            }
        }
        if (v instanceof Number n) {
            switch (m) {
                case "to_f": return n.doubleValue();
                case "to_i", "floor": return (long) Math.floor(n.doubleValue());
                case "ceil": return (long) Math.ceil(n.doubleValue());
                case "round": return Math.round(n.doubleValue());
                case "abs": return n instanceof Long l ? (Object) Math.abs(l) : (Object) Math.abs(n.doubleValue());
                default: throw new Unknown();
            }
        }
        throw new Unknown();
    }

    private static Object back(double d) {
        return d == Math.rint(d) ? (Object) (long) d : (Object) d;
    }
}
