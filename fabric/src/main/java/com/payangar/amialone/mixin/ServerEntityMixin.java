package com.payangar.amialone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.payangar.amialone.companion.Companion;
import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps a companion's {@code Mob} data off the network: a client builds it as a player, which
 * numbers those ids as its own data and disconnects on a value it cannot read. It filters the
 * lists both data packets are built from, where {@code ServerEntity} reads them: the dirty values
 * of each update ({@code packDirty}), and the non-default values kept for a client that starts
 * tracking the entity ({@code getNonDefaultValues}). A list left empty becomes null, for which
 * vanilla sends no packet; the kept values then stay as they were, which only {@code Mob}'s
 * changed. Its reason is in the design (companion, entity).
 */
@Mixin(ServerEntity.class)
abstract class ServerEntityMixin {
    @Shadow
    @Final
    private Entity entity;

    @ModifyExpressionValue(
            method = "sendDirtyEntityData",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/syncher/SynchedEntityData;packDirty()Ljava/util/List;"),
            require = 1)
    private @Nullable List<SynchedEntityData.DataValue<?>> am_i_alone$keepSharedDirtyData(
            @Nullable List<SynchedEntityData.DataValue<?>> values) {
        return Companion.sharedWithClients(entity, values);
    }

    @ModifyExpressionValue(
            method = {"<init>", "sendDirtyEntityData"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/syncher/SynchedEntityData;getNonDefaultValues()Ljava/util/List;"),
            require = 2)
    private @Nullable List<SynchedEntityData.DataValue<?>> am_i_alone$keepSharedPairingData(
            @Nullable List<SynchedEntityData.DataValue<?>> values) {
        return Companion.sharedWithClients(entity, values);
    }
}
