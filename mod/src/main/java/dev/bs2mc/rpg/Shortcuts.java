package dev.bs2mc.rpg;

import dev.bs2mc.data.RObject;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.StoryState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Personal references into the shared bag or the hero's spells. No item stacks live in this array. */
public final class Shortcuts {
    private Shortcuts() {}
    private static final String KINDS = "iwam";
    public static final int FLASK = 4;
    private static final MenuPayload.Entry EMPTY = new MenuPayload.Entry("", "", "", false, false);

    static int code(char kind, int id) { return id * 4 + KINDS.indexOf(kind); }

    static void assign(int[] slots, int slot, int binding) {
        if (binding > 0) for (int i = 0; i < slots.length; i++) {
            if (slots[i] == binding) {
                slots[i] = slots[slot];
                break;
            }
        }
        slots[slot] = binding;
    }

    private static boolean owned(ServerPlayer p, int binding) {
        if (binding < 4) return false;
        int id = binding / 4;
        char kind = KINDS.charAt(binding % 4);
        if (kind == 'm') return Skills.known(p).contains(id) && Skills.grant(Hero.of(p), id) == null
                && Skills.raw(id).i("occasion") != 3;
        return binding == FLASK || StoryState.get(p.level().getServer()).count(kind, id) > 0 && Hero.dbItem(kind, id) != null;
    }

    private static boolean activate(ServerPlayer p, int binding) {
        if (!owned(p, binding) || p.isUsingItem()) return false;
        int id = binding / 4;
        char kind = KINDS.charAt(binding % 4);
        if (kind == 'm') {
            if (Menus.combatItemsAllowed(p) && Skills.raw(id).i("occasion") == 2) return false;
            Skills.use(p, id);
            return true;
        }
        RObject item = Hero.dbItem(kind, id);
        if (item == null) return false;
        if (kind == 'i') {
            if (item.i("itype_id") == 2 || item.i("occasion") == 3) return false;
            if (Menus.canUseInBattle(item) && !Menus.combatItemWouldHelp(p, item)) return false;
            return Menus.useItem(p, id);
        }
        if (!Menus.heroAllowed(p)) return false;
        var d = Hero.of(p);
        var equip = Menus.Act.putOn(d, kind, id, item);
        return equip.exchange(StoryState.get(p.level().getServer()), d, value -> Hero.equip(p, equip.slot(), value));
    }

    public static void handle(ServerPlayer p, int slot, int expected, int binding) {
        if (slot < 0 || slot >= 9 || p.level().dimension() != dev.bs2mc.map.MapWorld.WONDERLAND
                || !Menus.heroAllowed(p) && !Menus.combatItemsAllowed(p)) return;
        var data = Hero.of(p);
        int[] slots = data.shortcuts;
        if (slots[slot] != expected) { sync(p); return; }
        if (binding == -1) {
            long tick = p.level().getGameTime();
            if (slot != p.getInventory().getSelectedSlot() || data.lastShortcutTick == tick || expected == 0) return;
            data.lastShortcutTick = tick;
            if (!activate(p, expected)) p.sendSystemMessage(Component.translatable("message.bs2mc.unavailable"), true);
            for (var player : p.level().getServer().getPlayerList().getPlayers()) {
                if (player.level() == p.level()) sync(player);
            }
            return;
        }
        if (binding != 0 && !owned(p, binding)) return;
        assign(slots, slot, binding);
        Hero.get(p.level().getServer()).setDirty();
        sync(p);
    }

    static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(MenuPayload.TYPE)
                || p.level().dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        List<MenuPayload.Entry> bar = new ArrayList<>(9);
        var hero = Hero.of(p);
        for (int binding : hero.shortcuts) bar.add(entry(p,binding));
        int weapon = equipmentIcon('w', hero.weapon()), offhand = equipmentIcon('a', hero.equip(1));
        HeldGear.update(p,weapon,offhand,bar.get(p.getInventory().getSelectedSlot()));
        PacketDistributor.sendToPlayer(p, MenuPayload.hotbar(weapon,offhand,bar));
    }

    static MenuPayload.Entry entry(ServerPlayer p, int binding) {
        if (binding < 4) return EMPTY;
        var bag = StoryState.get(p.level().getServer());
        int id = binding / 4;
        char kind = KINDS.charAt(binding % 4);
        var obj = kind == 'm' ? Skills.raw(id) : Hero.dbItem(kind, id);
        if (obj == null) return new MenuPayload.Entry("?", "", "", false, false, 0, binding);
        int amount = binding == FLASK ? Hero.flasks(p) : kind == 'm' ? Skills.mpCost(p, obj) : bag.count(kind, id);
        boolean ready = kind == 'm' ? owned(p, binding) && Hero.mp(p) >= amount && Skills.cooling(p, id) <= 0 : amount > 0;
        String usage = kind == 'i' && obj.b("consumable") && obj.i("itype_id") != 2 ? "consumable" : "";
        return new MenuPayload.Entry(obj.s("name"), usage, Integer.toString(amount), ready, false, obj.i("icon_index"), binding);
    }

    static int equipmentIcon(char kind, int id) {
        if (id == 0) return 0;
        var item = Hero.dbItem(kind, id);
        return item != null && item.i("icon_index") > 0 ? item.i("icon_index") : -1;
    }
}
