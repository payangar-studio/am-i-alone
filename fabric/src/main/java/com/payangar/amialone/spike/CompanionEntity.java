package com.payangar.amialone.spike;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/** SPIKE: the passive form, a player that is an ordinary entity saved with its chunk. */
public class CompanionEntity extends Player {
    public CompanionEntity(Level level) {
        // FIXME: fake profile, the name and skin come later.
        super(level, new GameProfile(UUID.randomUUID(), "Companion"));
    }

    @Override
    public EntityType<?> getType() {
        return CompanionTypes.COMPANION;
    }

    @Override
    public Holder<EntityType<?>> typeHolder() {
        return CompanionTypes.COMPANION.builtInRegistryHolder();
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        // Player takes its UUID from its profile; the entity keeps the one it was saved with.
        // FIXME: fake, the profile itself should be saved and restored.
        input.read("UUID", net.minecraft.core.UUIDUtil.CODEC).ifPresent(this::setUUID);
    }

    @Override
    public GameType gameMode() {
        return GameType.SURVIVAL;
    }

    @Override
    public boolean isClientAuthoritative() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        // Entity's rule, which Player turns off.
        return (getRemovalReason() == null || getRemovalReason().shouldSave()) && !isPassenger();
    }
}
