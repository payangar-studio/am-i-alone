package com.payangar.amialone.behaviour;

import com.google.common.collect.ImmutableMap;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionViewMenu;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the companion where it stands, looking at a player, while that player has its screen or its
 * recruitment screen open: a strolling companion would walk out of reach, and the screen would
 * close. After vanilla's {@code LookAndFollowTradingPlayerSink}, which is typed {@code Villager},
 * except that it does not walk up to the player: the screen already closes beyond reach.
 *
 * <p>Each tick, it erases the walk target the other behaviours set, stops the navigation and looks
 * at the closest such player. Once the last screen closes, it erases its look target and lets the
 * other behaviours take over. A sleeping companion stays asleep, and is left alone.
 */
final class StopForViewers extends Behavior<Companion> {
    StopForViewers() {
        super(
                ImmutableMap.of(
                        MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED,
                        MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED),
                Integer.MAX_VALUE);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Companion body) {
        return !body.isSleeping() && viewer(level, body) != null;
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Companion body, long timestamp) {
        return checkExtraStartConditions(level, body);
    }

    @Override
    protected boolean timedOut(long timestamp) {
        return false;
    }

    @Override
    protected void start(ServerLevel level, Companion body, long timestamp) {
        hold(level, body);
    }

    @Override
    protected void tick(ServerLevel level, Companion body, long timestamp) {
        hold(level, body);
    }

    @Override
    protected void stop(ServerLevel level, Companion body, long timestamp) {
        body.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }

    private static void hold(ServerLevel level, Companion body) {
        ServerPlayer viewer = viewer(level, body);
        if (viewer == null) {
            return;
        }
        Brain<Companion> brain = body.getBrain();
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        body.getNavigation().stop();
        brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(viewer, true));
    }

    /** The closest player whose open screen shows {@code companion}, if any. */
    private static @Nullable ServerPlayer viewer(ServerLevel level, Companion companion) {
        return level.players().stream()
                .filter(player -> player.containerMenu instanceof CompanionViewMenu menu && menu.companion() == companion)
                .min(Comparator.comparingDouble(companion::distanceToSqr))
                .orElse(null);
    }
}
