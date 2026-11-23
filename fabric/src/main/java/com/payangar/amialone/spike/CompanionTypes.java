package com.payangar.amialone.spike;

import com.payangar.amialone.CommonEntrypoint;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;

/** SPIKE: the companion entity type, shared by both forms on the network. */
public final class CompanionTypes {
    /** Set by the client entrypoint: a client builds a client player, as vanilla does for mannequins. */
    public static EntityType.EntityFactory<Entity> clientFactory;

    public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "companion"));

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final EntityType<CompanionEntity> COMPANION = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            KEY,
            EntityType.Builder.<CompanionEntity>of(
                            (EntityType.EntityFactory) (EntityType.EntityFactory<Entity>) CompanionTypes::create,
                            MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .vehicleAttachment(Avatar.DEFAULT_VEHICLE_ATTACHMENT)
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .build(KEY));

    private CompanionTypes() {}

    private static Entity create(EntityType<Entity> type, Level level) {
        return level.isClientSide() ? clientFactory.create(type, level) : new CompanionEntity(level);
    }

    public static void init() {}
}
