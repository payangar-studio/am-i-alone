package com.payangar.amialone.behaviour;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.Companion;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Unit;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.ActivityData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.behavior.InsideBrownianWalk;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.LookAtTargetSink;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.behavior.RunOne;
import net.minecraft.world.entity.ai.behavior.SetClosestHomeAsWalkTarget;
import net.minecraft.world.entity.ai.behavior.SetEntityLookTarget;
import net.minecraft.world.entity.ai.behavior.SleepInBed;
import net.minecraft.world.entity.ai.behavior.StrollAroundPoi;
import net.minecraft.world.entity.ai.behavior.Swim;
import net.minecraft.world.entity.ai.behavior.UpdateActivityFromSchedule;
import net.minecraft.world.entity.ai.behavior.VillageBoundRandomStroll;
import net.minecraft.world.entity.ai.behavior.WakeUp;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A companion's Brain: vanilla's AI system of villagers, with three activities, core (always on),
 * idle (the day) and rest (the night), switched by vanilla's villager schedule. Its behaviours are
 * vanilla's where their types allow, from the villager's packages ({@code VillagerGoalPackages});
 * the mod's own replace those that are typed {@code Villager} or that would release its bed.
 *
 * <p>No work nor meet activity: the schedule's work and meet hours fall back to the Brain's
 * default, idle. So a companion strolls all day, and a datapack that changes the villagers'
 * timeline changes the companions' day too.
 */
public final class CompanionBrain {
    /** The speed modifier its behaviours walk at, a villager's ({@code Villager.SPEED_MODIFIER}). */
    public static final float SPEED_MODIFIER = 0.5F;
    /** How far it looks for a free bed, and how far its navigation finds a path ({@code AcquirePoi.SCAN_RANGE}). */
    public static final int HOME_RANGE = AcquirePoi.SCAN_RANGE;
    /** Within this distance of its bed, strolling by day picks spots around it. */
    private static final int STROLL_AROUND_HOME = 16;
    /**
     * Unable to walk to its bed for this many ticks, it gives the bed up for the night: one minute,
     * as long as a villager tries before it releases its bed ({@code VillagerGoalPackages.getRestPackage}).
     */
    private static final int TOO_LONG_UNREACHABLE = 1200;

    /**
     * Set at night once its bed is out of reach: in another dimension, or no path to it for {@link
     * #TOO_LONG_UNREACHABLE} ticks. It then spends the night as a companion without a bed, and keeps
     * its bed. Erased when the night ends, so it tries again the next night; not saved.
     */
    public static final MemoryModuleType<Unit> HOME_OUT_OF_REACH = Registry.register(
            BuiltInRegistries.MEMORY_MODULE_TYPE,
            Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "home_out_of_reach"),
            new MemoryModuleType<>(Optional.empty()));

    private static final Brain.Provider<Companion> PROVIDER = Brain.provider(
            List.of(SensorType.NEAREST_LIVING_ENTITIES, SensorType.NEAREST_PLAYERS),
            companion -> List.of(
                    ActivityData.create(Activity.CORE, core()),
                    // A path it could not find by day does not count against its bed at night.
                    ActivityData.create(
                            Activity.IDLE, idle(), ImmutableSet.of(), ImmutableSet.of(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)),
                    ActivityData.create(Activity.REST, rest(), ImmutableSet.of(), ImmutableSet.of(HOME_OUT_OF_REACH))));

    private CompanionBrain() {}

    /** Called once when the mod loads, before any companion: registers {@link #HOME_OUT_OF_REACH}. */
    public static void register() {}

    /**
     * A Brain for {@code companion}, with the memories of {@code packed}, and the villager schedule.
     * The schedule is not saved: it is set again on every Brain built, the one loaded from a save
     * included, as {@code Villager.registerBrainGoals} does.
     */
    public static Brain<Companion> make(Companion companion, Brain.Packed packed) {
        Brain<Companion> brain = PROVIDER.makeBrain(companion, packed);
        brain.setSchedule(EnvironmentAttributes.VILLAGER_ACTIVITY);
        brain.updateActivityFromSchedule(
                companion.level().environmentAttributes(), companion.level().getGameTime(), companion.position());
        return brain;
    }

    /**
     * Always on: it swims, opens doors, looks and walks where the other behaviours say, wakes up
     * once the night is over, claims a free bed while it has none, and stops for a player who has its
     * screen open.
     */
    private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Companion>>> core() {
        return ImmutableList.of(
                Pair.of(0, new Swim<>(0.8F)),
                Pair.of(0, InteractWithDoor.create()),
                Pair.of(0, new LookAtTargetSink(45, 90)),
                Pair.of(0, WakeUp.create()),
                Pair.of(1, new MoveToTargetSink()),
                Pair.of(3, new StopForViewers()),
                // As a villager, without the entity event a client's player does not handle.
                Pair.of(10, AcquirePoi.create(
                        type -> type.is(PoiTypes.HOME), MemoryModuleType.HOME, false, Optional.empty(), CompanionBrain::isFreeBed)));
    }

    /** By day: it strolls around its bed and through the village, stops now and then, and looks around. */
    private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Companion>>> idle() {
        return ImmutableList.of(
                Pair.of(2, new RunOne<>(ImmutableList.of(
                        Pair.of(StrollAroundPoi.create(MemoryModuleType.HOME, SPEED_MODIFIER, STROLL_AROUND_HOME), 2),
                        Pair.of(VillageBoundRandomStroll.create(SPEED_MODIFIER), 1),
                        Pair.of(new DoNothing(30, 60), 1)))),
                Pair.of(5, lookAround()),
                Pair.of(99, UpdateActivityFromSchedule.create()));
    }

    /**
     * At night: it walks to its bed, checks it ({@link ValidateHome}) and sleeps there. Without a bed,
     * or with its bed out of reach tonight ({@link #HOME_OUT_OF_REACH}), it spends the night as a
     * villager without one: it heads for a bed it could claim, if it has none, or ambles where it
     * stands, and does not sleep.
     */
    private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Companion>>> rest() {
        return ImmutableList.of(
                Pair.of(2, WalkToHome.create(SPEED_MODIFIER, 1, 150, TOO_LONG_UNREACHABLE)),
                Pair.of(3, ValidateHome.create()),
                Pair.of(3, new SleepInBed()),
                Pair.of(5, withoutBed(ImmutableMap.of(MemoryModuleType.HOME, MemoryStatus.VALUE_ABSENT))),
                Pair.of(5, withoutBed(ImmutableMap.of(
                        MemoryModuleType.HOME, MemoryStatus.VALUE_PRESENT, HOME_OUT_OF_REACH, MemoryStatus.VALUE_PRESENT))),
                Pair.of(5, lookAroundAtNight()),
                Pair.of(99, UpdateActivityFromSchedule.create()));
    }

    /**
     * A villager's night without a bed ({@code VillagerGoalPackages.getRestPackage}), while {@code
     * condition} holds. Heading for a bed to claim needs no {@code HOME}: keeping its bed, it only ambles.
     */
    private static RunOne<Companion> withoutBed(ImmutableMap<MemoryModuleType<?>, MemoryStatus> condition) {
        return new RunOne<>(
                condition,
                ImmutableList.of(
                        Pair.of(SetClosestHomeAsWalkTarget.create(SPEED_MODIFIER), 1),
                        Pair.of(InsideBrownianWalk.create(SPEED_MODIFIER), 4),
                        Pair.of(new DoNothing(20, 40), 2)));
    }

    /** A villager's look by day: at the players and creatures around ({@code getFullLookBehavior}). */
    private static BehaviorControl<LivingEntity> lookAround() {
        return new RunOne<>(ImmutableList.of(
                Pair.of(SetEntityLookTarget.create(EntityTypes.CAT, 8.0F), 8),
                Pair.of(SetEntityLookTarget.create(EntityTypes.VILLAGER, 8.0F), 2),
                Pair.of(SetEntityLookTarget.create(EntityTypes.PLAYER, 8.0F), 2),
                Pair.of(SetEntityLookTarget.create(MobCategory.CREATURE, 8.0F), 1),
                Pair.of(SetEntityLookTarget.create(MobCategory.WATER_CREATURE, 8.0F), 1),
                Pair.of(SetEntityLookTarget.create(MobCategory.AXOLOTLS, 8.0F), 1),
                Pair.of(SetEntityLookTarget.create(MobCategory.UNDERGROUND_WATER_CREATURE, 8.0F), 1),
                Pair.of(SetEntityLookTarget.create(MobCategory.WATER_AMBIENT, 8.0F), 1),
                Pair.of(SetEntityLookTarget.create(MobCategory.MONSTER, 8.0F), 1),
                Pair.of(new DoNothing(30, 60), 2)));
    }

    /** A villager's look at night: now and then at a villager or a player ({@code getMinimalLookBehavior}). */
    private static BehaviorControl<LivingEntity> lookAroundAtNight() {
        return new RunOne<>(ImmutableList.of(
                Pair.of(SetEntityLookTarget.create(EntityTypes.VILLAGER, 8.0F), 2),
                Pair.of(SetEntityLookTarget.create(EntityTypes.PLAYER, 8.0F), 2),
                Pair.of(new DoNothing(30, 60), 8)));
    }

    /**
     * Whether the bed at {@code pos} can be claimed: one villagers sleep on, nobody lying in it. A
     * copy of the villager's test ({@code VillagerGoalPackages.validateBedPoi}), which is private.
     */
    static boolean isFreeBed(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.VILLAGERS_CAN_SLEEP_ON_BED) && !state.getValue(BedBlock.OCCUPIED);
    }
}
