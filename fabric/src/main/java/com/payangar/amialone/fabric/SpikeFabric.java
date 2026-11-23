package com.payangar.amialone.fabric;

import com.mojang.brigadier.Command;
import com.mojang.serialization.Codec;
import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.spike.CompanionEntity;
import com.payangar.amialone.spike.CompanionForms;
import com.payangar.amialone.spike.CompanionPlayer;
import com.payangar.amialone.spike.CompanionTypes;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** SPIKE: wiring of the two-form companion on Fabric. FIXME: fake, throwaway. */
public final class SpikeFabric {
    public static final AttachmentType<Map<UUID, CompoundTag>> ACTIVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "active_companions"),
            builder -> builder.persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, CompoundTag.CODEC))
                    .initializer(Map::of));

    private SpikeFabric() {}

    static void register() {
        CompanionTypes.init();
        FabricDefaultAttributeRegistry.register(CompanionTypes.COMPANION, Player.createAttributes());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            CompanionForms.restore(server, server.globalAttachments().getAttachedOrCreate(ACTIVE));
            restored = server;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> restored = null);
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> snapshot(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(SpikeFabric::snapshot);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, selection) -> dispatcher.register(
                Commands.literal("companion")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("spawn").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            CompanionForms.spawnPassive(player.level(), player.position());
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("activate").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            player.level()
                                    .getEntitiesOfClass(
                                            CompanionEntity.class, player.getBoundingBox().inflate(16))
                                    .stream()
                                    .min(Comparator.comparingDouble(player::distanceToSqr))
                                    .ifPresent(CompanionForms::activate);
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("passivate").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            CompanionForms.active(context.getSource().getServer()).stream()
                                    .min(Comparator.comparingDouble(player::distanceToSqr))
                                    .ifPresent(CompanionForms::passivate);
                            return Command.SINGLE_SUCCESS;
                        }))));
    }

    /** The server whose active companions are back: before that, a save would forget them. */
    private static MinecraftServer restored;

    private static void snapshot(MinecraftServer server) {
        if (restored != server) {
            return;
        }
        server.globalAttachments().setAttached(ACTIVE, CompanionForms.snapshot(server));
    }
}
