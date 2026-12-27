package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapLayout;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A party can leave one safe spot between two bodies in an aisle. */
final class FormationGapGameTest {
    static void run(GameTestHelper h) {
        var level = h.getLevel();
        var first = EntityType.ARMOR_STAND.create(level, EntitySpawnReason.EVENT);
        var second = EntityType.ARMOR_STAND.create(level, EntitySpawnReason.EVENT);
        var enemy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
        enemy.setEnemy(1, true);
        enemy.matchFieldHeight(0.5F);
        h.assertTrue(enemy.getBbWidth() <= 1, "expected a narrow reinforcement");
        var base = h.absolutePos(new BlockPos(3, 2, 4));
        var map = new MapLayout(9003, 0, base.getX(), base.getY() + 1, base.getZ(), 1, 1,
                new int[3], new int[]{base.getY()}, new int[0], false);
        var corner = Vec3.atLowerCornerOf(base.above());
        var expected = corner.add(0.5, 0, 1);
        try {
            level.setBlock(base, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(base.south(), Blocks.STONE.defaultBlockState(), 2);
            var free = corner.add(0.5, 0, 0.5);
            var clear = new BattleFooting(level, map, 0, free);
            h.assertTrue(free.equals(clear.find(enemy, free, List.of())), "moved a valid formation");
            first.snapTo(expected.add(0, 0, -0.88), 0, 0);
            second.snapTo(expected.add(0, 0, 0.88), 0, 0);
            h.assertTrue(level.addFreshEntity(first) && level.addFreshEntity(second), "missing flanks");
            Vec3 anchor = corner.add(0.1, 0, 1);
            var formation = new BattleFooting(level, map, 0, anchor);
            var landing = formation.find(enemy, anchor, List.of());
            h.assertTrue(expected.equals(landing), "missed the open half-block between two bodies: " + landing);
            level.setBlock(base, Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(formation.find(enemy, anchor, List.of()) == null, "placed a reinforcement over a gap");
        } finally {
            first.discard();
            second.discard();
            level.setBlock(base, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(base.south(), Blocks.AIR.defaultBlockState(), 2);
        }
    }
}
