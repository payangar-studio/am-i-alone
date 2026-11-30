package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionMenu;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * A companion's day and night: it strolls around its bed by day, walks to it at night, sleeps and
 * gets up in the morning, opens doors on its way, and stands still for a player at its screen. Each
 * test has its own plot ({@link Homes#PLOT}).
 */
public class DayAndNightServerGameTest {
    /** By day it moves, and stays around its bed: within the reach it claims beds from. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 1000)
    public void byDayItMovesAroundItsBedAndStaysWithinReachOfIt(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 2, 0), Direction.EAST);
        Vec3[] start = new Vec3[1];
        double[] farthestMoved = new double[1];
        double[] farthestFromBed = new double[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home"))
                .thenExecute(() -> start[0] = companion.position())
                .thenExecuteFor(600, () -> {
                    helper.assertTrue(
                            companion.getBrain().isActive(Activity.IDLE), "it is not idle by day: " + companion.getBrain().getActiveActivities());
                    farthestMoved[0] = Math.max(farthestMoved[0], horizontalDistance(companion.position(), start[0]));
                    farthestFromBed[0] = Math.max(farthestFromBed[0], horizontalDistance(companion.position(), Vec3.atCenterOf(bed)));
                })
                .thenExecute(() -> {
                    companion.discard();
                    helper.assertTrue(farthestMoved[0] >= 3.0, "it moved " + farthestMoved[0] + " blocks at most in 30 seconds");
                    helper.assertTrue(
                            farthestFromBed[0] <= 32.0, "it went " + farthestFromBed[0] + " blocks away from its bed");
                })
                .thenSucceed();
    }

    /** At night it claims a bed, walks to it and sleeps there; in the morning it gets up. */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT_TO_MORNING, maxTicks = 800)
    public void atNightItWalksToItsBedAndSleepsThenWakesUpInTheMorning(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 8, 4), Direction.EAST);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(companion.getBrain().isActive(Activity.REST), "it does not rest at night");
                    helper.assertTrue(companion.isSleeping(), "it is not asleep");
                    helper.assertValueEqual(companion.getSleepingPos(), Optional.of(bed), "the bed it sleeps in");
                })
                .thenExecute(() -> {
                    helper.assertTrue(companion.getBrain().getMemory(MemoryModuleType.LAST_SLEPT).isPresent(), "it did not remember sleeping");
                    // The next morning, an hour after dawn.
                    long now = Homes.clock(helper);
                    Homes.setClock(helper, now - Math.floorMod(now, 24000L) + 24000L + 1000L);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(companion.getBrain().isActive(Activity.IDLE), "it is not idle in the morning");
                    helper.assertTrue(!companion.isSleeping(), "it is still asleep in the morning");
                    helper.assertTrue(companion.getBrain().getMemory(MemoryModuleType.LAST_WOKEN).isPresent(), "it did not remember waking up");
                })
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /**
     * Shut in a room whose only way out is a closed oak door, it claims a bed outside and goes to
     * sleep in it at night: it walks through the door.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 800)
    public void itGoesThroughAClosedWoodenDoor(GameTestHelper helper) {
        Homes.layFloor(helper);
        ServerLevel level = helper.getLevel();
        BlockPos middle = Homes.ground(helper, 0, 0);
        // A room of 3 by 3 inside, its walls 3 high, a door in the east wall.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    for (int dy = 0; dy < 3; dy++) {
                        level.setBlockAndUpdate(middle.offset(dx, dy, dz), Blocks.STONE.defaultBlockState());
                    }
                }
            }
        }
        BlockPos door = middle.offset(2, 0, 0);
        BlockState closed = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
        level.setBlockAndUpdate(door, closed.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        level.setBlockAndUpdate(door.above(), closed.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        Companion companion = Homes.companionAt(helper, middle);
        BlockPos bed = Homes.placeBed(helper, middle.offset(7, 0, 0), Direction.EAST);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(companion.isSleeping(), "it is not asleep");
                    helper.assertValueEqual(companion.getSleepingPos(), Optional.of(bed), "the bed it sleeps in");
                })
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /**
     * It stands where it is and looks at a player while the player has its screen open, then walks on
     * once the screen is closed.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 800)
    public void itStandsStillWhileAPlayerHasItsScreenOpen(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, "viewer");
        player.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, 0, 2)));
        Vec3[] held = new Vec3[1];
        helper.startSequence()
                .thenExecute(() -> {
                    CompanionMenu.open(player, companion, true);
                    helper.assertTrue(player.containerMenu instanceof CompanionMenu, "its screen did not open");
                })
                // One tick for the Brain to see the screen open.
                .thenIdle(1)
                .thenExecute(() -> held[0] = companion.position())
                .thenExecuteFor(300, () -> {
                    helper.assertTrue(player.containerMenu instanceof CompanionMenu, "its screen closed");
                    helper.assertTrue(
                            horizontalDistance(companion.position(), held[0]) < 0.01,
                            "it moved with its screen open: " + companion.position() + " from " + held[0]);
                    helper.assertTrue(
                            companion.getBrain().getMemory(MemoryModuleType.LOOK_TARGET)
                                    .filter(target -> target instanceof EntityTracker tracker && tracker.getEntity() == player)
                                    .isPresent(),
                            "it does not look at the player");
                })
                .thenExecute(player::closeContainer)
                .thenWaitUntil(() -> helper.assertTrue(
                        horizontalDistance(companion.position(), held[0]) > 1.0, "it did not walk on once its screen closed"))
                .thenExecute(() -> {
                    helper.getLevel().getServer().getPlayerList().remove(player);
                    companion.discard();
                })
                .thenSucceed();
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
    }
}
