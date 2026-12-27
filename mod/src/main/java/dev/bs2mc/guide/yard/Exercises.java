package dev.bs2mc.guide.yard;

import dev.bs2mc.guide.practice.Sparring;
import dev.bs2mc.guide.lessons.FlaskLesson;
import dev.bs2mc.rpg.HeldGear;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Menus;
import dev.bs2mc.story.StoryState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import java.util.List;

final class Exercises {
    private final Court court;
    private final int id;
    private Sparring fight;
    private StoryState preview;
    private int gold;
    private FlaskLesson drink;
    private int practice;
    private boolean bought, selected;
    private String previous;
    private float health;

    Exercises(ServerPlayer p, Court court, int id) {
        this.court = court;
        this.id = id;
        var bag = StoryState.get(p.level().getServer());
        switch (id) {
            case 3 -> {
                court.move(p,5,0,-90);
                // Repeated exchanges return the sword to the bag. Never fill a stack by resetting.
                if (bag.count('w',101) > 0) bag.add('w',101,-1);
                Hero.equip(p,0,101);
                Hero.equip(p,3,0);
                if (bag.count('w',222) < p.level().getServer().getPlayerList().getPlayerCount()) bag.add('w',222,1);
                if (bag.count('a',1) < p.level().getServer().getPlayerList().getPlayerCount()) bag.add('a',1,1);
                Hero.sync(p);
            }
            case 4,5 -> {
                court.move(p,5,0,-90);
                health = p.getMaxHealth() / 2;
                p.setHealth(health);
                drink = new FlaskLesson(id == 5,Hero.flasks(p));
            }
            case 15 -> {
                court.move(p,5,5,-90);
                Hero.addGold(p,500-Hero.of(p).gold());
                gold = Hero.of(p).gold();
            }
            case 16 -> {
                court.move(p,0,-6,180);
                // Same thresholds as the campaign, but never touch a party's switches.
                preview = new StoryState();
                scene(100);
            }
            default -> {
                court.move(p,id == 14 ? 0 : -2,0,90);
                if (id == 6) Hero.learn(p,132,true);
                if (id == 7) Hero.equip(p,0,222);
                fight = new Sparring(p,id,court.x()+.5,practice);
            }
        }
    }

    void clear() {
        if (fight != null) fight.clear();
        if (preview != null) scene(100);
    }

    private void scene(int sen) {
        preview.setVar(StoryState.SEN,sen);
        for (int x = -1; x <= 1; x++) {
            court.put(x,0,-9,preview.sw(15) ? Blocks.CRYING_OBSIDIAN : Blocks.CHISELED_STONE_BRICKS);
            court.put(x,1,-9,preview.sw(15) ? Blocks.SOUL_LANTERN : Blocks.LANTERN);
        }
    }

    boolean examine(ServerPlayer p) {
        if (id == 19) {
            fight.clear();
            practice = (practice + 1) % 3;
            court.move(p,-2,0,90);
            GuideYard.restore(p);
            fight = new Sparring(p,id,court.x()+.5,practice);
            return true;
        }
        if (id == 15) {
            Menus.openShop(p,List.of(new int[]{0,5,0,0}), false, () -> p.isAlive() && p.level() == court.level());
            return true;
        }
        if (id == 16) {
            scene(preview.sw(15) ? 100 : 20);
            return true;
        }
        return false;
    }

    boolean tick(ServerPlayer p) {
        boolean done = switch (id) {
            case 3 -> Hero.of(p).weapon() == 222 && Hero.of(p).equip(3) == 1;
            case 4,5 -> {
                // Refresh before sampling. Otherwise a slot change can inherit yesterday's icon for one tick.
                HeldGear.tick(p);
                var gear = HeldGear.visible(p);
                var flask = Hero.dbItem('i',1);
                boolean holding = gear != null && flask != null && gear.consumable() > 0
                        && gear.consumable() == flask.i("icon_index");
                // Peaceful ticks heal one point even below food 18. Keep a wound until the delayed sip.
                if (p.getHealth() > health && p.getHealth() <= health + 1) p.setHealth(health);
                drink.observe(holding ? p.getInventory().getSelectedSlot() : -1, Hero.flasks(p), p.getHealth() > health);
                yield drink.stage() == FlaskLesson.Stage.DONE;
            }
            case 15 -> {
                int now = Hero.of(p).gold();
                bought |= now < gold;
                boolean sold = bought && now > gold;
                gold = now;
                yield sold;
            }
            case 16 -> {
                selected |= preview.sw(15);
                yield selected && !preview.sw(15);
            }
            default -> fight.tick(p);
        };
        if (done) return true;
        String message = switch (id) {
            case 3 -> Hero.of(p).weapon() == 222 ? "armor" : "saw";
            case 4,5 -> switch (drink.stage()) {
                case SELECT -> "task5";
                case MOVE -> "move";
                case WAIT, DONE -> "wait";
                case RETRY -> "retryFlask";
                case USE -> id == 4 ? "task4" : "use";
            };
            case 19 -> "free" + practice;
            case 15 -> bought ? "sell" : "task15";
            case 16 -> selected ? "restore" : "task16";
            default -> fight != null && fight.reason() != null ? fight.reason() : "task" + id;
        };
        boolean failure = switch (message) {
            case "seen", "plain", "retry", "retryFlask", "outside", "empty", "face", "early", "late" -> true;
            default -> false;
        };
        if (!failure && !dev.bs2mc.guide.world.GuideWorld.hints(p)) return false;
        if (!message.equals(previous) || p.tickCount % 25 == 0) {
            previous = message;
            String key = switch (id) {
                case 2 -> "sprint";
                case 3,4 -> "bs2mc.hero";
                case 5 -> message.equals("use") ? "bs2mc.flask" : "bs2mc.hero";
                case 6,7 -> "bs2mc.skills";
                case 8,11,12,13 -> "attack";
                case 9 -> "use";
                case 10,18 -> "bs2mc.evade";
                default -> "bs2mc.talk";
            };
            if (message.equals("seen") || message.startsWith("retry")) key = "bs2mc.guide";
            p.sendSystemMessage(Component.translatable("guide.bs2mc.yard." + message,
                    Component.keybind("key." + key),Component.keybind("key.attack")),true);
        }
        return false;
    }
}
