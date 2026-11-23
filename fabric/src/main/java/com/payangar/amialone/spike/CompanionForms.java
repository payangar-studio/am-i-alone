package com.payangar.amialone.spike;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** SPIKE: switching a companion between its two forms, and saving the active ones. */
public final class CompanionForms {
    private static final Logger LOGGER = LogUtils.getLogger();

    private CompanionForms() {}

    public static CompanionEntity spawnPassive(ServerLevel level, Vec3 position) {
        CompanionEntity entity = new CompanionEntity(level);
        entity.snapTo(position, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    public static CompanionPlayer activate(CompanionEntity entity) {
        ServerLevel level = (ServerLevel) entity.level();
        CompoundTag data = save(entity);
        entity.discard();
        return addActive(level, entity.getUUID(), data);
    }

    public static CompanionEntity passivate(CompanionPlayer player) {
        ServerLevel level = player.level();
        CompoundTag data = save(player);
        level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        CompanionEntity entity = new CompanionEntity(level);
        load(entity, data);
        boolean added = level.addFreshEntity(entity);
        LOGGER.info("SPIKE passivate {} added={} removed={} at {} from player at {}", entity.getUUID(), added, entity.isRemoved(), entity.position(), player.position());
        return entity;
    }

    public static List<CompanionPlayer> active(MinecraftServer server) {
        return java.util.stream.StreamSupport.stream(server.getAllLevels().spliterator(), false)
                .flatMap(level -> level.players().stream())
                .filter(CompanionPlayer.class::isInstance)
                .map(CompanionPlayer.class::cast)
                .toList();
    }

    /** The data of every active companion, which the loader saves with the world. */
    public static Map<UUID, CompoundTag> snapshot(MinecraftServer server) {
        Map<UUID, CompoundTag> saved = new HashMap<>();
        for (CompanionPlayer player : active(server)) {
            saved.put(player.getUUID(), save(player));
        }
        LOGGER.info("SPIKE snapshot {} active companions", saved.size());
        return saved;
    }

    public static void restore(MinecraftServer server, Map<UUID, CompoundTag> saved) {
        LOGGER.info("SPIKE restore {} active companions", saved.size());
        saved.forEach((id, data) -> {
            try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(LOGGER)) {
                ServerPlayer.SavedPosition position = TagValueInput.create(reporter, server.registryAccess(), data)
                        .read(ServerPlayer.SavedPosition.MAP_CODEC)
                        .orElse(ServerPlayer.SavedPosition.EMPTY);
                ServerLevel level = position.dimension().map(server::getLevel).orElseGet(server::overworld);
                Vec3 pos = position.position().orElse(Vec3.ZERO);
                ChunkPos chunk = ChunkPos.containing(BlockPos.containing(pos));
                level.getChunkSource().addTicketWithRadius(TicketType.PLAYER_SPAWN, chunk, 3);
                level.getChunk(chunk.x(), chunk.z());
                addActive(level, id, data);
            }
        });
    }

    private static CompanionPlayer addActive(ServerLevel level, UUID id, CompoundTag data) {
        MinecraftServer server = level.getServer();
        // FIXME: fake profile name.
        CompanionPlayer player = new CompanionPlayer(server, level, new GameProfile(id, "Companion"));
        load(player, data);
        new ServerGamePacketListenerImpl(
                server,
                CompanionConnection.create(),
                player,
                new CommonListenerCookie(player.getGameProfile(), 0, ClientInformation.createDefault(), false));
        level.addNewPlayer(player);
        return player;
    }

    private static CompoundTag save(Entity entity) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(LOGGER)) {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, entity.registryAccess());
            entity.saveWithoutId(output);
            return output.buildResult();
        }
    }

    private static void load(Entity entity, CompoundTag data) {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(LOGGER)) {
            entity.load(TagValueInput.create(reporter, entity.registryAccess(), data));
        }
    }
}
