package com.payangar.amialone.behaviour;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Walks the companion to its bed: a copy of vanilla's {@code SetWalkTargetFromBlockMemory} on
 * {@code HOME}, which is typed {@code Villager}, without its release of the bed. Where vanilla's
 * gives the bed up (in another dimension, out of reach for a while), this one gives up the night
 * instead ({@link CompanionBrain#HOME_OUT_OF_REACH}) and keeps the bed.
 *
 * <p>Out of reach for a while: {@code CANT_REACH_WALK_TARGET_SINCE}, which {@code MoveToTargetSink}
 * sets when it finds no full path to the bed and erases once it finds one, is older than {@code
 * tooLongUnreachable} ticks. A far bed towards which no step is found counts as out of reach too.
 */
final class WalkToHome {
    /**
     * Tries at a position towards a far bed before it gives up for this tick. Fewer than vanilla's
     * 1000, spent once before it releases the bed: this one tries again every tick.
     */
    static final int MAX_TRIES = 10;

    private WalkToHome() {}

    /**
     * @param closeEnoughDist how close to the bed is close enough, in blocks
     * @param tooFarDistance beyond this distance, it first walks to a position towards the bed
     * @param tooLongUnreachable after this many ticks without a path to the bed, it gives up the night
     */
    static OneShot<PathfinderMob> create(float speedModifier, int closeEnoughDist, int tooFarDistance, int tooLongUnreachable) {
        return BehaviorBuilder.create(i -> i.group(
                        i.registered(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE),
                        i.absent(MemoryModuleType.WALK_TARGET),
                        i.present(MemoryModuleType.HOME),
                        i.absent(CompanionBrain.HOME_OUT_OF_REACH))
                .apply(i, (cantReachSince, walkTarget, home, outOfReach) -> (level, body, timestamp) -> {
                    GlobalPos bed = i.get(home);
                    Optional<Long> unreachableSince = i.tryGet(cantReachSince);
                    if (bed.dimension() != level.dimension()
                            || unreachableSince.isPresent() && timestamp - unreachableSince.get() > tooLongUnreachable) {
                        outOfReach.set(Unit.INSTANCE);
                        return true;
                    }
                    BlockPos at = body.blockPosition();
                    int distance = bed.pos().distManhattan(at);
                    if (distance > tooFarDistance) {
                        Vec3 towards = stepTowards(
                                () -> DefaultRandomPos.getPosTowards(body, 15, 7, Vec3.atBottomCenterOf(bed.pos()), (float) (Math.PI / 2)),
                                step -> BlockPos.containing(step).distManhattan(at) <= tooFarDistance);
                        if (towards == null) {
                            if (unreachableSince.isEmpty()) {
                                cantReachSince.set(timestamp);
                            }
                            return false;
                        }
                        walkTarget.set(new WalkTarget(towards, speedModifier, closeEnoughDist));
                        return true;
                    }
                    if (distance > closeEnoughDist) {
                        walkTarget.set(new WalkTarget(bed.pos(), speedModifier, closeEnoughDist));
                    }
                    return true;
                }));
    }

    /** The first of at most {@link #MAX_TRIES} positions from {@code candidates} that is {@code near} enough; none otherwise. */
    static @Nullable Vec3 stepTowards(Supplier<@Nullable Vec3> candidates, Predicate<Vec3> near) {
        for (int tries = 0; tries < MAX_TRIES; tries++) {
            Vec3 step = candidates.get();
            if (step != null && near.test(step)) {
                return step;
            }
        }
        return null;
    }
}
