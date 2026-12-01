package com.payangar.amialone.behaviour;

import com.payangar.amialone.companion.Companion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Checks the companion's bed at night, as a villager's ({@code ValidateNearbyPoi}): within 16 blocks
 * of it, in its dimension, so it never loads a far chunk, and reading the bed's position only.
 *
 * <ul>
 *   <li>The bed's point of interest is gone (broken): it forgets the bed.
 *   <li>The bed is occupied while the companion is awake:
 *       <ul>
 *         <li>a player sleeps in it: it keeps it, where vanilla's releases it, and lies down once the
 *             player gets up;
 *         <li>a villager or another companion sleeps in it: it gives the bed up to the sleeper, and
 *             leaves the ticket taken, the sleeper's, as vanilla does for a sleeping villager;
 *         <li>anything else, or nobody (a flag left behind): it forgets the bed and frees its ticket,
 *             as vanilla does for a bed taken by anything but a villager. It could never sleep there.
 *       </ul>
 * </ul>
 *
 * <p>It does not read the ticket: a bed broken and placed again is the same bed to it, as to a
 * villager.
 */
final class ValidateHome {
    private static final double CHECK_DISTANCE = 16.0;

    private ValidateHome() {}

    static BehaviorControl<LivingEntity> create() {
        return BehaviorBuilder.create(i -> i.group(i.present(MemoryModuleType.HOME), i.registered(CompanionBrain.HOME_OUT_OF_REACH))
                .apply(i, (home, outOfReach) -> (level, body, timestamp) -> {
                    GlobalPos bed = i.get(home);
                    BlockPos pos = bed.pos();
                    if (level.dimension() != bed.dimension() || !pos.closerToCenterThan(body.position(), CHECK_DISTANCE)) {
                        return false;
                    }
                    if (!level.getPoiManager().exists(pos, type -> type.is(PoiTypes.HOME))) {
                        home.erase();
                        outOfReach.erase();
                    } else if (!body.isSleeping() && isOccupied(level.getBlockState(pos))) {
                        List<LivingEntity> sleepers = sleepersOtherThan(level, pos, body);
                        if (sleepers.stream().anyMatch(ValidateHome::takesTheBed)) {
                            home.erase();
                            outOfReach.erase();
                        } else if (sleepers.stream().noneMatch(Player.class::isInstance)) {
                            home.erase();
                            outOfReach.erase();
                            level.getPoiManager().release(pos);
                            level.debugSynchronizers().updatePoi(pos);
                        }
                    }
                    return true;
                }));
    }

    private static boolean isOccupied(BlockState state) {
        return state.is(BlockTags.VILLAGERS_CAN_SLEEP_ON_BED) && state.getValue(BedBlock.OCCUPIED);
    }

    /** Who sleeps in the bed at {@code pos}, {@code body} aside: the entities in its block, as vanilla. */
    private static List<LivingEntity> sleepersOtherThan(ServerLevel level, BlockPos pos, LivingEntity body) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), entity -> entity != body && entity.isSleeping());
    }

    /** Whether {@code sleeper} takes the bed with its ticket: a villager, or another companion. */
    private static boolean takesTheBed(LivingEntity sleeper) {
        return sleeper instanceof Villager || sleeper instanceof Companion;
    }
}
