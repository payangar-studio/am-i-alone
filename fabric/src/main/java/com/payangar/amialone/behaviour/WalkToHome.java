package com.payangar.amialone.behaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/**
 * Walks the companion to its bed: a copy of vanilla's {@code SetWalkTargetFromBlockMemory} on
 * {@code HOME}, which is typed {@code Villager}, without its release of the bed. Where vanilla's
 * gives the bed up (in another dimension, out of reach for a minute, no position found towards
 * it), this one gives no walk target this time, and tries again the next.
 */
final class WalkToHome {
    /** Vanilla's tries at a position towards a far bed before it gives up for this time. */
    private static final int MAX_TRIES = 1000;

    private WalkToHome() {}

    /**
     * @param closeEnoughDist how close to the bed is close enough, in blocks
     * @param tooFarDistance beyond this distance, it first walks to a position towards the bed
     */
    static OneShot<PathfinderMob> create(float speedModifier, int closeEnoughDist, int tooFarDistance) {
        return BehaviorBuilder.create(i -> i.group(i.absent(MemoryModuleType.WALK_TARGET), i.present(MemoryModuleType.HOME))
                .apply(i, (walkTarget, home) -> (level, body, timestamp) -> {
                    GlobalPos bed = i.get(home);
                    if (bed.dimension() != level.dimension()) {
                        return false;
                    }
                    BlockPos at = body.blockPosition();
                    int distance = bed.pos().distManhattan(at);
                    if (distance > tooFarDistance) {
                        for (int tries = 0; tries < MAX_TRIES; tries++) {
                            Vec3 towards = DefaultRandomPos.getPosTowards(
                                    body, 15, 7, Vec3.atBottomCenterOf(bed.pos()), (float) (Math.PI / 2));
                            if (towards != null && BlockPos.containing(towards).distManhattan(at) <= tooFarDistance) {
                                walkTarget.set(new WalkTarget(towards, speedModifier, closeEnoughDist));
                                return true;
                            }
                        }
                        return false;
                    }
                    if (distance > closeEnoughDist) {
                        walkTarget.set(new WalkTarget(bed.pos(), speedModifier, closeEnoughDist));
                    }
                    return true;
                }));
    }
}
