package com.payangar.amialone.gametest;

import com.payangar.amialone.behaviour.BedOwnerInfo;
import com.payangar.amialone.behaviour.Beds;
import com.payangar.amialone.companion.Companion;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.phys.Vec3;

/**
 * Who owns a bed, as the server answers a player who aims at it: a companion or a villager whose
 * {@code HOME} is that bed, nothing for a free bed or an owner it does not find; nothing for a
 * request beyond reach, or that is not a bed's head; at most one answer every few ticks. Each test
 * has its own plot ({@link Homes#PLOT}): its beds are out of the other tests' companions' reach.
 */
public class BedOwnerServerGameTest {
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY)
    public void namesACompanion(GameTestHelper helper) {
        BlockPos foot = Homes.ground(helper, 2, 0);
        BlockPos bed = Homes.placeBed(helper, foot, Direction.EAST);
        Companion companion = Homes.companionAt(helper, Homes.ground(helper, -3, 0));
        companion.setCustomName(Component.literal("Aldric"));
        Homes.giveHome(helper, companion, bed);
        ServerPlayer player = playerBeside(helper, "companion_bed");
        try {
            Optional<BedOwnerInfo> answer = Beds.answer(player, bed);
            helper.assertValueEqual(
                    answer.map(BedOwnerInfo::owner),
                    Optional.of(Optional.of(new BedOwnerInfo.OfCompanion(companion.getDisplayName(), companion.identity()))),
                    "the answer's owner");
            helper.assertValueEqual(
                    answer.flatMap(BedOwnerInfo::owner).map(owner -> owner.name().getString()), Optional.of("Aldric"), "the owner's name");
            helper.assertValueEqual(answer.map(BedOwnerInfo::head), Optional.of(bed), "the answer's bed");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            companion.discard();
        }
        helper.succeed();
    }

    /** A villager by its name tag's name, else by its profession's, with its biome type and profession. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY)
    public void namesAVillagerByItsCustomNameOrItsProfession(GameTestHelper helper) {
        BlockPos named = Homes.placeBed(helper, Homes.ground(helper, 2, 0), Direction.EAST);
        BlockPos farmer = Homes.placeBed(helper, Homes.ground(helper, -2, 0), Direction.WEST);
        Villager bob = villager(helper, VillagerType.SNOW, VillagerProfession.LIBRARIAN);
        bob.setCustomName(Component.literal("Bob"));
        Villager anonymous = villager(helper, VillagerType.SWAMP, VillagerProfession.FARMER);
        Homes.giveHome(helper, bob, named);
        Homes.giveHome(helper, anonymous, farmer);
        ServerPlayer first = playerBeside(helper, "villager_bed_1");
        ServerPlayer second = playerBeside(helper, "villager_bed_2");
        try {
            Optional<BedOwnerInfo.Owner> bobs = Beds.answer(first, named).flatMap(BedOwnerInfo::owner);
            Optional<BedOwnerInfo.Owner> farmers = Beds.answer(second, farmer).flatMap(BedOwnerInfo::owner);
            helper.assertValueEqual(
                    bobs,
                    Optional.of(new BedOwnerInfo.OfVillager(
                            bob.getDisplayName(), bob.getVillagerData().type(), bob.getVillagerData().profession())),
                    "the named villager's bed's owner");
            helper.assertValueEqual(bobs.map(owner -> owner.name().getString()), Optional.of("Bob"), "the named villager's name");
            helper.assertTrue(
                    farmers.filter(owner -> owner instanceof BedOwnerInfo.OfVillager villager
                                    && villager.villagerType().is(VillagerType.SWAMP)
                                    && villager.profession().is(VillagerProfession.FARMER))
                            .isPresent(),
                    "the farmer's bed's owner: " + farmers);
            helper.assertValueEqual(
                    farmers.map(BedOwnerInfo.Owner::name),
                    Optional.of(anonymous.getDisplayName()),
                    "the farmer's displayed name");
            helper.assertValueEqual(
                    farmers.map(owner -> owner.name().getString()),
                    Optional.of(Component.translatable("entity.minecraft.villager.farmer").getString()),
                    "the farmer's name");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(first);
            helper.getLevel().getServer().getPlayerList().remove(second);
            bob.discard();
            anonymous.discard();
        }
        helper.succeed();
    }

    /** A free bed, and a taken bed whose owner is not found within 48 blocks, have no owner. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY)
    public void noOwnerForAFreeBedNorATakenBedWhoseOwnerIsNotFound(GameTestHelper helper) {
        BlockPos free = Homes.placeBed(helper, Homes.ground(helper, 2, 0), Direction.EAST);
        BlockPos taken = Homes.placeBed(helper, Homes.ground(helper, -2, 0), Direction.WEST);
        // Its owner far away, beyond the 48 blocks the owner is looked for within.
        Companion far = Homes.companionAt(helper, Homes.ground(helper, -52, 0));
        Homes.giveHome(helper, far, taken);
        ServerPlayer first = playerBeside(helper, "free_bed");
        ServerPlayer second = playerBeside(helper, "taken_bed");
        try {
            helper.assertValueEqual(Beds.answer(first, free).map(BedOwnerInfo::owner), Optional.of(Optional.empty()), "the free bed's answer");
            helper.assertTrue(Homes.taken(helper, taken), "the bed is not taken");
            helper.assertValueEqual(Beds.answer(second, taken).map(BedOwnerInfo::owner), Optional.of(Optional.empty()), "the taken bed's answer");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(first);
            helper.getLevel().getServer().getPlayerList().remove(second);
            far.discard();
        }
        helper.succeed();
    }

    /** A bed beyond the player's reach, or its foot rather than its head, gets no answer. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY)
    public void noAnswerOutOfReachNorForTheFoot(GameTestHelper helper) {
        BlockPos foot = Homes.ground(helper, 2, 0);
        BlockPos bed = Homes.placeBed(helper, foot, Direction.EAST);
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, "far_from_bed");
        try {
            player.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, -8, 0)));
            helper.assertValueEqual(Beds.answer(player, bed), Optional.empty(), "the answer out of reach");
            player.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, 0, 1)));
            helper.assertValueEqual(Beds.answer(player, foot), Optional.empty(), "the answer for the foot");
            helper.assertTrue(Beds.answer(player, bed).isPresent(), "no answer within reach");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** A player asking again within a few ticks gets no answer, then gets one again. */
    @GameTest(structure = Homes.PLOT, environment = Homes.DAY)
    public void answersAPlayerAtMostEveryFewTicks(GameTestHelper helper) {
        BlockPos bed = Homes.placeBed(helper, Homes.ground(helper, 2, 0), Direction.EAST);
        ServerPlayer player = playerBeside(helper, "asks_often");
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(Beds.answer(player, bed).isPresent(), "no first answer");
                    helper.assertTrue(Beds.answer(player, bed).isEmpty(), "an answer to a second request in the same tick");
                })
                .thenIdle(Beds.ANSWER_INTERVAL - 1)
                .thenExecute(() -> helper.assertTrue(Beds.answer(player, bed).isEmpty(), "an answer before the interval"))
                .thenIdle(1)
                .thenExecute(() -> {
                    helper.assertTrue(Beds.answer(player, bed).isPresent(), "no answer once the interval passed");
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** A player standing in the middle of the plot, beside its beds. */
    private static ServerPlayer playerBeside(GameTestHelper helper, String name) {
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, name);
        player.snapTo(Vec3.atBottomCenterOf(Homes.ground(helper, 0, 1)));
        return player;
    }

    private static Villager villager(
            GameTestHelper helper, ResourceKey<VillagerType> type, ResourceKey<VillagerProfession> profession) {
        Villager villager = Homes.villagerAt(helper, Homes.ground(helper, 0, -3));
        RegistryAccess registries = helper.getLevel().registryAccess();
        villager.setVillagerData(villager.getVillagerData()
                .withType(registries, type)
                .withProfession(registries, profession));
        return villager;
    }
}
