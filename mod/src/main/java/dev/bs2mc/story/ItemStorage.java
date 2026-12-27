package dev.bs2mc.story;

import dev.bs2mc.rpg.Hero;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The bear's call_keep scene. No reservation: only a confirmed count moves items. */
final class ItemStorage {
    private enum Step { ACTION, CATEGORY, LIST, AMOUNT }
    private static final List<String> CATEGORIES = List.of("Предметы", "Оружие", "Броня", "Ключевые предметы", "Назад");
    private static final Pattern LIMIT = Pattern.compile("<保存制限[：:](\\d+)>");
    private final Interpreter.Host host;
    private final StoryState state;
    private Step step;
    private boolean deposit;
    private int category;
    private List<Row> rows;
    private Row selected;

    private record Row(char kind, int id, String name, int bag, int kept, int limit) {
        int available(boolean deposit) {
            return deposit ? Math.min(bag, limit - kept) : Math.min(kept, 99 - bag);
        }
    }

    ItemStorage(Interpreter.Host host) {
        this.host = host;
        this.state = host.state();
        action();
    }

    private void menu(Step next, String title, List<String> options) {
        step = next;
        host.message("", 0, 2, title, List.copyOf(options), options.size() + 1);
    }

    private void action() {
        menu(Step.ACTION, "Хранилище", List.of("Оставить на хранение", "Забрать", "Уйти"));
    }

    private String verb() { return deposit ? "Оставить" : "Забрать"; }

    private void list(String receipt) {
        char kind = "iwai".charAt(category);
        var ids = deposit ? state.owned(kind) : state.storedIds(kind);
        rows = new ArrayList<>();
        var options = new ArrayList<String>();
        for (int id : ids) {
            var item = Hero.dbItem(kind, id);
            if (item == null || item.s("name").isBlank()) continue;
            if (kind == 'i' && item.i("itype_id") != (category == 3 ? 2 : 1)) continue;
            String note = item.s("note");
            if (note.contains("<保存禁止>")) continue;
            var cap = LIMIT.matcher(note);
            int limit = cap.find() ? Integer.parseInt(cap.group(1)) : 999;
            var row = new Row(kind, id, item.s("name"), state.count(kind, id), state.stored(kind, id), limit);
            rows.add(row);
            options.add(row.name + "   " + row.bag + " / " + row.kept);
        }
        options.add("Назад");
        String title = verb() + " · " + CATEGORIES.get(category);
        String hint = rows.isEmpty() ? "Нет доступных вещей." : "В сумке / в хранилище";
        menu(Step.LIST, title + "\n" + (receipt.isEmpty() ? hint : receipt + "\n" + hint), options);
    }

    boolean answer(int choice) {
        switch (step) {
            case ACTION -> {
                if (choice < 0 || choice > 1) return false;
                deposit = choice == 0;
                menu(Step.CATEGORY, verb(), CATEGORIES);
            }
            case CATEGORY -> {
                if (choice < 0 || choice >= CATEGORIES.size() - 1) action();
                else {
                    category = choice;
                    list("");
                }
            }
            case LIST -> {
                if (choice < 0 || choice >= rows.size()) {
                    menu(Step.CATEGORY, verb(), CATEGORIES);
                    break;
                }
                selected = rows.get(choice);
                int max = selected.available(deposit);
                if (max <= 0) {
                    list(deposit ? "Хранилище заполнено." : "В сумке нет места.");
                    break;
                }
                step = Step.AMOUNT;
                host.message("", 0, 2, verb() + " · " + selected.name + "\nКоличество от 0 до " + max + ". 0 — отмена.",
                        List.of("0", Integer.toString(max), "2"), Interpreter.NUMBER_INPUT);
            }
            case AMOUNT -> {
                Row r = selected;
                if (choice <= 0) list("");
                else if (choice > r.available(deposit) || state.count(r.kind, r.id) != r.bag
                        || state.stored(r.kind, r.id) != r.kept) {
                    list("Количество изменилось. Выберите вещь ещё раз.");
                } else {
                    state.moveToStorage(r.kind, r.id, deposit ? choice : -choice);
                    list((deposit ? "Принято" : "Выдано") + " · " + r.name + " ×" + choice);
                }
            }
        }
        return true;
    }
}
