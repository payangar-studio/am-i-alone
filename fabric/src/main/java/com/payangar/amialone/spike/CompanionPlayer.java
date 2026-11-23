package com.payangar.amialone.spike;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * SPIKE: the active form, a player of the world (not of the server's player list) so that it loads
 * chunks as a player does. Clients see it as a companion, not as minecraft:player.
 */
public class CompanionPlayer extends ServerPlayer {
    public CompanionPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
        super(server, level, profile, ClientInformation.createDefault());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity serverEntity) {
        return new ClientboundAddEntityPacket(
                getId(),
                getUUID(),
                serverEntity.getPositionBase().x(),
                serverEntity.getPositionBase().y(),
                serverEntity.getPositionBase().z(),
                serverEntity.getLastSentXRot(),
                serverEntity.getLastSentYRot(),
                CompanionTypes.COMPANION,
                0,
                serverEntity.getLastSentMovement(),
                serverEntity.getLastSentYHeadRot());
    }

    @Override
    public void tick() {
        super.tick();
        xo = getX();
        yo = getY();
        zo = getZ();
        doTick();
    }
}
