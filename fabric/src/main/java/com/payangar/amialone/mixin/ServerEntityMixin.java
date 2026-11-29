package com.payangar.amialone.mixin;

import com.payangar.amialone.companion.Companion;
import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Keeps a companion's {@code Mob} data off the network: a client builds it as a player, which
 * numbers those ids as its own data and disconnects on a value it cannot read. Both paths that
 * send synched data go through here: the values a client gets when it starts tracking the entity,
 * and the dirty values of each update. Its reason is in the design (companion, entity).
 */
@Mixin(ServerEntity.class)
abstract class ServerEntityMixin {
    @Shadow
    @Final
    private Entity entity;

    @ModifyArg(
            method = {"sendPairingData", "sendDirtyEntityData"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ClientboundSetEntityDataPacket;<init>(ILjava/util/List;)V"),
            index = 1,
            require = 2)
    private List<SynchedEntityData.DataValue<?>> am_i_alone$keepSharedData(List<SynchedEntityData.DataValue<?>> values) {
        return Companion.sharedWithClients(entity, values);
    }
}
