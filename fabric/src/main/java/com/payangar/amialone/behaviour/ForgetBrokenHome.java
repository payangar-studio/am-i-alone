package com.payangar.amialone.behaviour;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

/**
 * Forgets the companion's bed once the bed is broken: its point of interest is gone. It replaces
 * vanilla's {@code ValidateNearbyPoi}, which also releases a bed a player sleeps in: a companion
 * keeps its bed then, and only lies down once the player gets up.
 *
 * <p>As vanilla's, it checks only within 16 blocks of the bed, in its dimension, so it never loads
 * a far chunk to check.
 */
final class ForgetBrokenHome {
    private static final double CHECK_DISTANCE = 16.0;

    private ForgetBrokenHome() {}

    static BehaviorControl<LivingEntity> create() {
        return BehaviorBuilder.create(i -> i.group(i.present(MemoryModuleType.HOME)).apply(i, home -> (level, body, timestamp) -> {
            GlobalPos bed = i.get(home);
            if (level.dimension() != bed.dimension() || !bed.pos().closerToCenterThan(body.position(), CHECK_DISTANCE)) {
                return false;
            }
            if (!level.getPoiManager().exists(bed.pos(), type -> type.is(PoiTypes.HOME))) {
                home.erase();
            }
            return true;
        }));
    }
}
