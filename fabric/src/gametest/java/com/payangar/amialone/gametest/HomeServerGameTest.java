package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A companion's home: it claims the closest free bed it can walk to, one bed per claimant, keeps it
 * through saving and while a player sleeps in it, forgets it once it is broken (placed again, it is a
 * new bed), and frees it when it dies. Each test has its own plot ({@link Homes#PLOT}), by day.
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
     * A player sleeping in its bed does not take the bed away: a villager would lose it, and vanilla
     * would free it. Vanilla checks within 16 blocks of the bed, where the companion strolls by day
     * most of the time.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 400)
    public void aPlayerSleepingInItsBedDoesNotMakeItLoseIt(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 3, 0), Direction.EAST);
        Player sleeper = helper.makeMockPlayer(GameType.SURVIVAL);
        int[] ticksNearby = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home"))
                .thenExecute(() -> helper.assertTrue(sleeper.startSleeping(bed), "the player could not lie down"))
                .thenExecuteFor(100, () -> {
                    if (companion.distanceToSqr(Vec3.atCenterOf(bed)) < 16.0 * 16.0) {
                        ticksNearby[0]++;
                    }
                    helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home with a player in the bed");
                    helper.assertTrue(Homes.taken(helper, bed), "the bed was freed with a player in it");
                })
                .thenExecute(() -> {
                    sleeper.stopSleeping();
                    companion.discard();
                    helper.assertTrue(ticksNearby[0] >= 50, "it was within 16 blocks of its bed for " + ticksNearby[0] + " ticks only");
                })
                .thenSucceed();
    }

    /** Its bed broken, it forgets it, and claims another free one. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 500)
    public void aBrokenBedIsForgottenAndAnotherClaimed(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos first = Homes.placeBed(helper, Homes.ground(helper, 3, 0), Direction.EAST);
        BlockPos[] second = new BlockPos[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(first), "its first home"))
                .thenExecute(() -> Homes.breakBed(helper, first))
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home once broken"))
                .thenExecute(() -> second[0] = Homes.placeBed(helper, Homes.ground(helper, -4, 0), Direction.WEST))
                .thenWaitUntil(() -> helper.assertValueEqual(
                        Homes.home(companion), Optional.of(second[0]), "its home once a second bed was placed"))
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /**
     * Its bed broken and placed again at the same spot is a new bed, whose ticket nobody holds: it
     * forgets it. While a player lies in it, it cannot claim it again; once the player gets up, it
     * claims it as any free bed.
     */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 500)
    public void aBedBrokenAndPlacedAgainIsANewBed(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos foot = Homes.ground(helper, 3, 0);
        BlockPos bed = Homes.placeBed(helper, foot, Direction.EAST);
        Player sleeper = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home"))
                .thenExecute(() -> {
                    Homes.breakBed(helper, bed);
                    Homes.placeBed(helper, foot, Direction.EAST);
                    helper.assertTrue(!Homes.taken(helper, bed), "the bed placed again is not free");
                    helper.assertTrue(sleeper.startSleeping(bed), "the player could not lie down");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.empty(), "its home once placed again"))
                .thenExecute(sleeper::stopSleeping)
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home once the player got up");
                    helper.assertTrue(Homes.taken(helper, bed), "it claimed the bed without its ticket");
                })
                .thenExecute(companion::discard)
                .thenSucceed();
    }

    /** Its bed broken and placed again next to a villager without a bed: they never both have it. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY, maxTicks = 500)
    public void aVillagerNeverSharesABedPlacedAgain(GameTestHelper helper) {
        Homes.layFloor(helper);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, 0, 0));
        BlockPos foot = Homes.ground(helper, 3, 0);
        BlockPos bed = Homes.placeBed(helper, foot, Direction.EAST);
        Villager[] villager = new Villager[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(Homes.home(companion), Optional.of(bed), "its home"))
                .thenExecute(() -> {
                    villager[0] = Homes.villagerAt(helper, Homes.ground(helper, 3, 2));
                    Homes.breakBed(helper, bed);
                    Homes.placeBed(helper, foot, Direction.EAST);
                })
                .thenExecuteFor(200, () -> helper.assertTrue(
                        !Homes.home(companion).equals(Optional.of(bed)) || !Homes.home(villager[0]).equals(Optional.of(bed)),
                        "the companion and the villager both have the bed"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            Homes.home(companion).equals(Optional.of(bed)) || Homes.home(villager[0]).equals(Optional.of(bed)),
                            "nobody claimed the bed placed again");
                    helper.assertTrue(Homes.taken(helper, bed), "the bed placed again is free");
                    companion.discard();
                    villager[0].discard();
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
