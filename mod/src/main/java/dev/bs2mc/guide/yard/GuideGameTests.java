package dev.bs2mc.guide.yard;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.guide.lessons.DoorCrossing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

public final class GuideGameTests {
    private GuideGameTests() {}

    public static void register(IEventBus bus) {
        DeferredRegister<Consumer<GameTestHelper>> tests = DeferredRegister.create(Registries.TEST_FUNCTION, Bs2Mc.MODID);
        var gate = tests.register("guide_escape", () -> GuideGameTests::escape);
        tests.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> {
            var id = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "guide_escape");
            var environment = event.registerEnvironment(id);
            event.registerTest(id, new FunctionGameTestInstance(gate.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 60, 0, true)));
        });
    }

    private static void escape(GameTestHelper helper) {
        var state = Court.escapeGate();
        var pos = helper.absolutePos(BlockPos.ZERO);
        helper.assertTrue(state.getCollisionShape(helper.getLevel(), pos).isEmpty(), "Escape gate catches the runner");
        // A lesson switch replaces an existing two-block door, not an empty cell.
        var lower = helper.absolutePos(new BlockPos(2,1,1));
        var level = helper.getLevel();
        level.setBlock(lower.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
        var door = Blocks.IRON_DOOR.defaultBlockState();
        level.setBlock(lower,door,Block.UPDATE_CLIENTS);
        level.setBlock(lower.above(),door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),Block.UPDATE_CLIENTS);
        Court.replaceDoor(level,lower);
        helper.assertTrue(level.getBlockState(lower).equals(state) && level.isEmptyBlock(lower.above()),
                "Door still blocks escape");
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(lower).inflate(1)).isEmpty(),
                "Switching to escape dropped a door");
        // Same slightly off-centre position as the failed Adventure run.
        var crossing = new DoorCrossing();
        int passes = 0;
        for (double z = -3.2; z > -6; z -= .21) if (crossing.crossed(.439 - .5, z)) passes++;
        helper.assertTrue(passes == 1, "Expected a single exit through the gate");
        // The key used to be reachable from behind the gatehouse through a solid pillar.
        var pillar = new BlockPos(1,1,1);
        helper.setBlock(pillar,Blocks.POLISHED_BASALT);
        var centre = Vec3.atCenterOf(helper.absolutePos(pillar));
        var target = new AABB(helper.absolutePos(pillar.south())).inflate(.08);
        helper.assertTrue(!GuideYard.visible(helper.getLevel(),centre.add(0,0,-1),
                new Vec3(0,0,1),target),"Key visible through pillar");
        helper.assertTrue(GuideYard.visible(helper.getLevel(),centre.add(0,0,2),
                new Vec3(0,0,-1),target),"Clear approach to key blocked");
        var first = helper.makeMockPlayer(GameType.ADVENTURE);
        var second = helper.makeMockPlayer(GameType.ADVENTURE);
        GuideYard.mark(first,14);
        GuideYard.mark(second,17);
        GuideYard.mark(first,14);
        GuideYard.mark(first,0);
        helper.assertTrue(GuideYard.marks(first) == (1 << 14 | 1), "Retry changed personal marks");
        helper.assertTrue(GuideYard.marks(second) == 1 << 17, "Another pupil changed these marks");
        helper.succeed();
    }
}
