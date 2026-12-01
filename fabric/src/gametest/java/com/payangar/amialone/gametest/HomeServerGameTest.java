package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A companion's home: it claims the closest free bed it can walk to, one bed per claimant, keeps it
 * through saving and while a player sleeps in it, forgets it at night once it is broken or another
 * villager or companion sleeps in it, forgets and frees it at night once anything else occupies it,
 * and frees it when it dies. Each test has its own plot ({@link Homes#PLOT}).
 */
public class HomeServerGameTest {
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 400)
    public void claimsTheClosestFreeBedAndKeepsItThroughSaving(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos far = Homes.placeBed(helper, Homes.ground(helper, -10, 0), Direction.WEST);
        BlockPos near = Homes.placeBed(helper, Homes.ground(helper, 4, 0), Direction.EAST);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(near), "the companion's home"))
                .thenExecute(() -> {
                    helper.assertTrue(Homes.taken(helper, near), "the bed it claimed is still free for others");
                    helper.assertTrue(!Homes.taken(helper, far), "the other bed is taken");
                    Companion loaded = saveAndLoad(helper, companion);
                    helper.assertValueEqual(Homes.home(loaded), Optional.of(near), "the loaded companion's home");
                    companion.discard();
                })
                .thenSucceed();
    }

    /** Two companions and one bed between them: one claims it, the other has no home and stays without. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 400)
    public void twoCompanionsAndOneBedOneGetsIt(GameTestHelper helper) {
        Homes.layFloor(helper);
        List<Companion> companions = List.of(
                Homes.companionAt(helper, Homes.ground(helper, -3, 0)),
                Homes.companionAt(helper, Homes.ground(helper, 3, 0)));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 0, -1), Direction.NORTH);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        companions.stream().anyMatch(companion -> Homes.home(companion).isPresent()), "no companion claimed the bed"))
                .thenIdle(100)
                .thenExecute(() -> {
                    List<Optional<BlockPos>> homes = companions.stream().map(Homes::home).toList();
                    helper.assertTrue(
                            homes.contains(Optional.of(bed)) && homes.contains(Optional.empty()),
                            "the homes are not one bed and none: " + homes);
                    companions.forEach(Entity::discard);
                })
                .thenSucceed();
    }

    /** With every bed taken, it has no home; it claims a bed placed later. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 500)
    public void withNoFreeBedItHasNoneThenClaimsOnePlacedLater(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos taken = Homes.placeBed(helper, Homes.ground(helper, 3, 0), Direction.EAST);
        Homes.take(helper, taken);
        BlockPos[] placed = new BlockPos[1];
        helper.startSequence()
                .thenExecuteFor(150, () -> helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home"))
                .thenExecute(() -> placed[0] = Homes.placeBed(helper, Homes.ground(helper, 0, 5), Direction.SOUTH))
                .thenWaitUntil(() -> helper.assertValueEqual(
                        Homes.home(companion), Optional.of(placed[0]), "its home once a bed was placed"))
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /**
     * A player asleep in its bed does not take the bed away, at night, when the bed is checked: a
     * villager would lose it, and vanilla would free it. The companion stands beside the bed, then
     * lies down once the player gets up.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 600)
    public void aPlayerAsleepInItsBedDoesNotMakeItLoseIt(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 5, 0), Direction.EAST);
        Homes.giveHome(helper, companion, bed);
        // In the level, as a real player is: the check looks for the sleeper in the bed's block.
        Player sleeper = helper.makeMockPlayer(GameType.SURVIVAL);
        sleeper.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, 0, 6)), 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(sleeper);
        int[] ticksNearby = new int[1];
        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(sleeper.startSleeping(bed), "the player could not lie down"))
                .thenExecuteFor(200, () -> {
                    if (companion.distanceToSqr(Vec3.atCenterOf(bed)) < 16.0 * 16.0) {
                        ticksNearby[0]++;
                    }
                    helper.assertTrue(companion.getBrain().isActive(Activity.REST), "it does not rest at night");
                    helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home with a player in the bed");
                    helper.assertTrue(Homes.taken(helper, bed), "the bed was freed with a player in it");
                    helper.assertTrue(!companion.isSleeping(), "it lay down with a player in the bed");
                })
                .thenExecute(() -> {
                    helper.assertTrue(ticksNearby[0] >= 150, "it was within 16 blocks of its bed for " + ticksNearby[0] + " ticks only");
                    sleeper.stopSleeping();
                })
                .thenWaitUntil(() -> helper.assertValueEqual(
                        companion.getSleepingPos(), Optional.of(bed), "the bed it sleeps in once the player got up"))
                .thenExecute(() -> {
                    companion.discard();
                    sleeper.discard();
                })
                .thenSucceed();
    }

    /**
     * Its bed broken by day, it keeps naming it all day, and claims no other: a bed is checked only at
     * night, as a villager's. At night, within 16 blocks of it, it forgets it and claims the other.
     *
     * <p>A bed is checked only within 16 blocks of it, and a stroll can lead farther: walls keep the
     * companion and the other bed within 12 blocks of the first, so the bed would be checked on every
     * tick of the day, and is at night.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY_TO_NIGHT, maxTicks = 800)
    public void aBrokenBedIsKeptByDayThenForgottenAtNightAndAnotherClaimed(GameTestHelper helper) {
        Homes.layFloor(helper);
        wallIn(helper, 6);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos first = Homes.placeBed(helper, Homes.ground(helper, 3, 0), Direction.EAST);
        BlockPos[] second = new BlockPos[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(first), "its first home"))
                .thenExecute(() -> {
                    Homes.breakBed(helper, first);
                    second[0] = Homes.placeBed(helper, Homes.ground(helper, -4, 0), Direction.WEST);
                })
                .thenExecuteFor(200, () -> {
                    helper.assertTrue(
                            first.closerToCenterThan(companion.position(), 16.0),
                            "it is more than 16 blocks from its bed, where the bed is not checked: " + companion.position());
                    helper.assertTrue(companion.getBrain().isActive(Activity.IDLE), "it is not idle by day");
                    helper.assertValueEqual(Homes.home(companion), Optional.of(first), "its home by day once broken");
                })
                .thenExecute(() -> {
                    long now = Homes.clock(helper);
                    Homes.setClock(helper, now - Math.floorMod(now, 24000L) + 13000L);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(
                        Homes.home(companion), Optional.of(second[0]), "its home at night"))
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /**
     * Its bed broken and placed again at night, beside it: the same bed to it, which it keeps and
     * sleeps in. The ticket is not read: the new bed's stays free, as for a villager.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 400)
    public void aBedBrokenAndPlacedAgainBesideItStaysItsHome(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos foot = Homes.ground(helper, 3, 0);
        BlockPos bed = Homes.placeBed(helper, foot, Direction.EAST);
        Homes.giveHome(helper, companion, bed);
        helper.startSequence()
                .thenExecute(() -> {
                    Homes.breakBed(helper, bed);
                    Homes.placeBed(helper, foot, Direction.EAST);
                    helper.assertTrue(!Homes.taken(helper, bed), "the bed placed again is taken");
                })
                .thenExecuteFor(40, () -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home once placed again"))
                .thenWaitUntil(() -> helper.assertValueEqual(companion.getSleepingPos(), Optional.of(bed), "the bed it sleeps in"))
                .thenExecute(() -> {
                    // Forgotten even for a tick, it would have claimed it again, and taken its ticket.
                    helper.assertTrue(!Homes.taken(helper, bed), "it forgot the bed placed again, then claimed it again");
                    companion.discard();
                })
                .thenSucceed();
    }

    /**
     * A villager asleep in its bed at night, one that names the bed too (as once the bed is placed
     * again): the companion gives the bed up to it, and leaves the ticket taken, the sleeper's.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 400)
    public void aVillagerAsleepInItsBedTakesItWithTheTicket(GameTestHelper helper) {
        Homes.layFloor(helper);
        givesItsBedUpTo(helper, Homes.villagerAt(helper, Homes.ground(helper, 0, 6)));
    }

    /** Another companion asleep in its bed at night: the same as a villager. */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 400)
    public void anotherCompanionAsleepInItsBedTakesItWithTheTicket(GameTestHelper helper) {
        Homes.layFloor(helper);
        givesItsBedUpTo(helper, Homes.companionAt(helper, Homes.ground(helper, 0, 6)));
    }

    /**
     * A companion with a bed, and {@code sleeper} asleep in it, naming it too: the companion forgets
     * the bed, does not claim it back, and the ticket stays taken.
     */
    private static void givesItsBedUpTo(GameTestHelper helper, LivingEntity sleeper) {
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 5, 0), Direction.EAST);
        Homes.giveHome(helper, companion, bed);
        sleeper.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(helper.getLevel().dimension(), bed));
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(sleeper.startSleeping(bed), "the sleeper could not lie down");
                    helper.assertTrue(companion.getBrain().isActive(Activity.REST), "it does not rest at night");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home with a sleeper in it"))
                .thenExecuteFor(100, () -> {
                    helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home once given up");
                    helper.assertValueEqual(sleeper.getSleepingPos(), Optional.of(bed), "the bed the sleeper sleeps in");
                    helper.assertTrue(Homes.taken(helper, bed), "the ticket was released");
                })
                .thenExecute(() -> {
                    companion.discard();
                    sleeper.discard();
                })
                .thenSucceed();
    }

    /**
     * Its bed marked occupied at night with nobody in it, a flag left behind: it could never sleep
     * there. The companion forgets the bed and frees its ticket, as vanilla does for a bed taken by
     * anything but a villager.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 400)
    public void aBedOccupiedByNobodyIsForgottenAndFreed(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 5, 0), Direction.EAST);
        Homes.giveHome(helper, companion, bed);
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(bed, level.getBlockState(bed).setValue(BedBlock.OCCUPIED, true));
        forgetsAndFreesItsBed(helper, companion, bed, Optional.empty());
    }

    /**
     * Another mob asleep in its bed at night, neither a villager, a companion nor a player: a pig, for
     * a modded mob that sleeps in beds. The companion forgets the bed and frees its ticket.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.NIGHT, maxTicks = 400)
    public void anotherMobAsleepInItsBedTakesItAndFreesIt(GameTestHelper helper) {
        Homes.layFloor(helper);
        ServerLevel level = helper.getLevel();
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 5, 0), Direction.EAST);
        Homes.giveHome(helper, companion, bed);
        Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        pig.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, 0, 6)), 0.0F, 0.0F);
        // Without AI, it stays in the bed as a sleeper does: a pig's own AI walks it out.
        pig.setNoAi(true);
        level.addFreshEntity(pig);
        helper.assertTrue(pig.startSleeping(bed), "the pig could not lie down");
        forgetsAndFreesItsBed(helper, companion, bed, Optional.of(pig));
    }

    /**
     * A companion whose bed is occupied, by {@code sleeper} or by nobody: it forgets the bed, frees its
     * ticket, and does not claim it back while the bed stays occupied.
     */
    private static void forgetsAndFreesItsBed(
            GameTestHelper helper, Companion companion, BlockPos bed, Optional<LivingEntity> sleeper) {
        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(companion.getBrain().isActive(Activity.REST), "it does not rest at night"))
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home in an occupied bed"))
                .thenExecuteFor(100, () -> {
                    helper.assertTrue(helper.getLevel().getBlockState(bed).getValue(BedBlock.OCCUPIED), "the bed is no longer occupied");
                    sleeper.ifPresent(entity -> {
                        helper.assertValueEqual(entity.getSleepingPos(), Optional.of(bed), "the bed the sleeper sleeps in");
                        helper.assertTrue(entity.getBoundingBox().intersects(new AABB(bed)), "the sleeper is out of the bed");
                    });
                    helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home once given up");
                    helper.assertTrue(!Homes.taken(helper, bed), "the ticket is still taken");
                })
                .thenExecute(() -> {
                    companion.discard();
                    sleeper.ifPresent(Entity::discard);
                })
                .thenSucceed();
    }

    /** Its death frees its bed: a villager, which takes only a free bed, claims it then. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 500)
    public void itsDeathFreesTheBedForAVillager(GameTestHelper helper) {
        Homes.layFloor(helper);
        ServerLevel level = helper.getLevel();
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 3, 0), Direction.EAST);
        Villager[] villager = new Villager[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "the companion's home"))
                .thenExecute(() -> {
                    companion.kill(level);
                    villager[0] = Homes.villagerAt(helper, Homes.ground(helper, -2, 0));
                    helper.assertTrue(!Homes.taken(helper, bed), "the bed is still taken after the companion died");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(villager[0]), Optional.of(bed), "the villager's home"))
                .thenExecute(() -> villager[0].discard())
                .thenSucceed();
    }

    /**
     * Walls of stone 3 high around the middle of the plot, {@code inside} blocks of floor on each side
     * of it: nothing inside walks out.
     */
    private static void wallIn(GameTestHelper helper, int inside) {
        BlockPos middle = Homes.ground(helper, 0, 0);
        int wall = inside + 1;
        for (int dx = -wall; dx <= wall; dx++) {
            for (int dz = -wall; dz <= wall; dz++) {
                if (Math.abs(dx) == wall || Math.abs(dz) == wall) {
                    for (int dy = 0; dy < 3; dy++) {
                        helper.getLevel().setBlockAndUpdate(middle.offset(dx, dy, dz), Blocks.STONE.defaultBlockState());
                    }
                }
            }
        }
    }

    /** {@code companion} saved, then loaded again, without entering the world. */
    private static Companion saveAndLoad(GameTestHelper helper, Companion companion) {
        ServerLevel level = helper.getLevel();
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        helper.assertTrue(companion.save(output), "the companion is not saved with its chunk");
        Entity loaded = EntityType.loadEntityRecursive(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()),
                level,
                EntitySpawnReason.LOAD,
                entity -> entity);
        helper.assertTrue(loaded instanceof Companion, "the save did not load back as a companion: " + loaded);
        return (Companion) loaded;
    }
}
