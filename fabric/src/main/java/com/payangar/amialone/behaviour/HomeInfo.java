package com.payangar.amialone.behaviour;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.Companion;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;

/**
 * What the server sends the client while a companion's screen is open, at its opening and again
 * when it changes: the companion's home, or none. {@code HOME} lives in the companion's Brain, on
 * the server only.
 *
 * @param containerId the open menu's id, so that a late message does not reach another screen
 */
public record HomeInfo(int containerId, Optional<Home> home) implements CustomPacketPayload {
    public static final Type<HomeInfo> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "home_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HomeInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            HomeInfo::containerId,
            Home.STREAM_CODEC.apply(ByteBufCodecs::optional),
            HomeInfo::home,
            HomeInfo::new);

    /**
     * A home: its bed's head and dimension, and the bed's block, which gives its colour; no block
     * while the bed's chunk is not loaded on the server, which does not load it to read it.
     */
    public record Home(GlobalPos bed, Optional<Block> block) {
        static final StreamCodec<RegistryFriendlyByteBuf, Home> STREAM_CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC,
                Home::bed,
                ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs::optional),
                Home::block,
                Home::new);
    }

    /**
     * {@code companion}'s home, read on the server: none without a {@code HOME}, or when the block
     * there, loaded, is no bed (broken by day, the companion forgets it at night only).
     */
    public static Optional<Home> of(Companion companion) {
        GlobalPos bed = companion.getBrain().getMemory(MemoryModuleType.HOME).orElse(null);
        if (bed == null) {
            return Optional.empty();
        }
        ServerLevel level = companion.level().getServer().getLevel(bed.dimension());
        if (level == null || !level.isLoaded(bed.pos())) {
            return Optional.of(new Home(bed, Optional.empty()));
        }
        Block block = level.getBlockState(bed.pos()).getBlock();
        return block instanceof BedBlock ? Optional.of(new Home(bed, Optional.of(block))) : Optional.empty();
    }

    @Override
    public Type<HomeInfo> type() {
        return TYPE;
    }
}
