package com.payangar.amialone.companion;

import com.mojang.serialization.Codec;
import com.payangar.amialone.CommonEntrypoint;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * What the companion registers: its entity type, its identity, absorption, owner and price
 * attachments, its screen's and its recruitment screen's menus and the message of its attribute
 * values, its data registries.
 */
public final class Companions {
    /**
     * What a client builds for a companion, set by the client entrypoint, as vanilla does for the
     * Mannequin: a client player, so the player renderer and the animation mods take it.
     */
    public static EntityType.EntityFactory<LivingEntity> clientFactory;

    public static final ResourceKey<EntityType<?>> TYPE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("companion"));

    /**
     * Declared as {@code EntityType<LivingEntity>}, the closest class both sides share: its factory
     * returns a {@link Companion}, a mob, on the server and a client player on the client.
     */
    public static final EntityType<LivingEntity> TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            TYPE_KEY,
            EntityType.Builder.<LivingEntity>of(Companions::create, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(Avatar.DEFAULT_EYE_HEIGHT)
                    .vehicleAttachment(Avatar.DEFAULT_VEHICLE_ATTACHMENT)
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .noLootTable()
                    .build(TYPE_KEY));

    public static final AttachmentType<CompanionIdentity> IDENTITY = AttachmentRegistry.create(
            id("identity"),
            builder -> builder.persistent(CompanionIdentity.CODEC)
                    .syncWith(CompanionIdentity.STREAM_CODEC, AttachmentSyncPredicate.all()));

    /**
     * Its absorption, which a client needs for its health bar: vanilla syncs it for players only,
     * as synched data a companion cannot declare. Not saved here: vanilla saves it with the entity.
     */
    public static final AttachmentType<Float> ABSORPTION = AttachmentRegistry.create(
            id("absorption"), builder -> builder.syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all()));

    /** The player it belongs to, which clients need to answer a right-click and show it; none until recruited. */
    public static final AttachmentType<CompanionOwner> OWNER = AttachmentRegistry.create(
            id("owner"),
            builder -> builder.persistent(CompanionOwner.CODEC)
                    .syncWith(CompanionOwner.STREAM_CODEC, AttachmentSyncPredicate.all()));

    /** Its price in emeralds, drawn once; the recruitment screen sends it to its client. */
    public static final AttachmentType<Integer> PRICE =
            AttachmentRegistry.create(id("price"), builder -> builder.persistent(Codec.INT));

    /** The companion's screen's menu, which sends the entity id and the debug flag to the client. */
    public static final ExtendedMenuType<CompanionMenu, CompanionMenu.Opening> MENU = Registry.register(
            BuiltInRegistries.MENU,
            id("companion"),
            new ExtendedMenuType<>(CompanionMenu::new, CompanionMenu.Opening.STREAM_CODEC));

    /** The recruitment screen's menu, which sends the companion, its price and its equipment to the client. */
    public static final ExtendedMenuType<RecruitMenu, RecruitMenu.Opening> RECRUIT_MENU = Registry.register(
            BuiltInRegistries.MENU,
            id("recruit"),
            new ExtendedMenuType<>(RecruitMenu::new, RecruitMenu.Opening.STREAM_CODEC));

    /** Its usual movement speed, a villager's ({@code Villager.createAttributes}). */
    public static final double MOVEMENT_SPEED = 0.5;

    private Companions() {}

    /** Called once when the mod loads. */
    public static void register() {
        // A mob's, for its pathfinding, with a villager's speed, and a player's attack, which vanilla
        // gives no other living entity: its primary weapon's modifiers apply to it.
        FabricDefaultAttributeRegistry.register(
                TYPE,
                Mob.createMobAttributes()
                        .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                        .add(Attributes.ATTACK_DAMAGE, 1.0)
                        .add(Attributes.ATTACK_SPEED));
        DynamicRegistries.registerSynced(CompanionSkin.REGISTRY, CompanionSkin.CODEC);
        DynamicRegistries.register(CompanionNames.REGISTRY, CompanionNames.CODEC);
        DynamicRegistries.registerSynced(CompanionAttributeGroup.REGISTRY, CompanionAttributeGroup.CODEC);
        DynamicRegistries.registerSynced(CompanionAttribute.REGISTRY, CompanionAttribute.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionAttributeValues.TYPE, CompanionAttributeValues.STREAM_CODEC);
    }

    private static LivingEntity create(EntityType<LivingEntity> type, Level level) {
        return level.isClientSide() && clientFactory != null
                ? clientFactory.create(type, level)
                : createOnServer(type, level);
    }

    /**
     * A {@link Companion} of the shared type: it is declared for {@code LivingEntity}, so the cast
     * to a mob's type is the factory's to make.
     */
    @SuppressWarnings("unchecked")
    public static Companion createOnServer(EntityType<LivingEntity> type, Level level) {
        return new Companion((EntityType<? extends PathfinderMob>) (EntityType<?>) type, level);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, path);
    }
}
