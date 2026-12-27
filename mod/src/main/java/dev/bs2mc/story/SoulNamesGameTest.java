package dev.bs2mc.story;

import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The two players use the same mock name. Their losses are keyed and picked up by UUID. */
final class SoulNamesGameTest {
    static void saved(GameTestHelper h, CompoundTag saved, ServerPlayer leader, ServerPlayer guest) {
        for (var p : List.of(leader, guest)) {
            var stain = saved.getCompound(p.getUUID().toString()).orElseThrow();
            h.assertTrue(stain.getStringOr("name", "").equals(p.getGameProfile().name()), "missing owner for an offline stain");
        }
        // An old save is upgraded on the next login.
        saved.getCompound(guest.getUUID().toString()).orElseThrow().remove("name");
    }

    private static List<PartyDeath.Stains.Label> labels(GameTestHelper h, Vec3 at) {
        return h.getLevel().getEntitiesOfClass(PartyDeath.Stains.Label.class, AABB.ofSize(at, 20, 6, 20));
    }

    static void show(GameTestHelper h, ServerPlayer leader, ServerPlayer guest, Vec3 at) {
        var level = h.getLevel();
        var stains = PartyDeath.Stains.get(level.getServer());
        stains.show(level.getServer());
        stains.show(level.getServer());
        var labels = labels(h, at);
        h.assertTrue(labels.size() == 2, "missing or duplicated names after reload");
        for (var label : labels) {
            h.assertTrue(!label.shouldBeSaved() && !label.isPickable(), "persistent or solid soul name");
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            label.saveWithoutId(out);
            var tag = out.buildResult();
            var text = ComponentSerialization.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                    tag.get("text")).getOrThrow();
            var owner = label.position().distanceToSqr(at) < 4 ? leader : guest;
            h.assertTrue(text.getString().equals(owner.getGameProfile().name()) && text.getStyle().getColor() != null,
                    "missing colored name");
            h.assertTrue(tag.getStringOr("billboard", "").equals("center") && !tag.getBooleanOr("see_through", false),
                    "name invisible from the side or visible through a wall");
        }
    }

    static void collect(GameTestHelper h, ServerPlayer guest, Vec3 at) {
        var left = labels(h, at);
        h.assertTrue(left.size() == 1 && left.getFirst().position().distanceToSqr(at) > 4, "cleared the wrong name");
        h.assertTrue(PartyDeath.Stains.drop(guest) == 0 && labels(h, at).isEmpty(), "old name survived the next death");
    }
}
