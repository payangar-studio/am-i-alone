package com.payangar.amialone.mixin;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.ClassTreeIdRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Vanilla's numbering of synched data, private there: the companion reads from it where the ids
 * it shares with its client player end ({@code Companion.SHARED_DATA_IDS}).
 */
@Mixin(SynchedEntityData.class)
public interface SynchedEntityDataAccessor {
    @Accessor("ID_REGISTRY")
    static ClassTreeIdRegistry am_i_alone$idRegistry() {
        throw new AssertionError("applied by Mixin");
    }
}
