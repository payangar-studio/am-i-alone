package com.payangar.amialone.spike.client;

import com.mojang.authlib.GameProfile;
import com.payangar.amialone.spike.CompanionTypes;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;

/** SPIKE: what a client builds for a companion, in either form: a remote player. */
public class ClientCompanion extends RemotePlayer {
    public ClientCompanion(ClientLevel level) {
        // FIXME: fake profile; the entity's UUID comes from the spawn packet.
        super(level, new GameProfile(UUID.randomUUID(), "Companion"));
    }

    public static void init() {
        CompanionTypes.clientFactory = (type, level) -> new ClientCompanion((ClientLevel) level);
    }

    @Override
    public EntityType<?> getType() {
        return CompanionTypes.COMPANION;
    }

    @Override
    public Holder<EntityType<?>> typeHolder() {
        return CompanionTypes.COMPANION.builtInRegistryHolder();
    }
}
