package com.payangar.amialone.behaviour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * The search for a step towards a far bed, which runs every tick while no step is found: it bounds
 * its tries, so a bed it cannot head for costs little each tick.
 */
class WalkToHomeTest {
    @Test
    void triesAtMostTenPositionsATick() {
        int[] tries = new int[1];
        Vec3 step = WalkToHome.stepTowards(
                () -> {
                    tries[0]++;
                    return null;
                },
                candidate -> true);
        assertNull(step);
        assertEquals(10, tries[0]);
    }

    @Test
    void keepsTheFirstPositionNearEnough() {
        int[] tries = new int[1];
        Vec3 step = WalkToHome.stepTowards(() -> new Vec3(++tries[0], 0, 0), candidate -> candidate.x >= 3);
        assertEquals(new Vec3(3, 0, 0), step);
        assertEquals(3, tries[0]);
    }
}
