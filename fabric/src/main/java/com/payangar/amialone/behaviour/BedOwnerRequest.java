package com.payangar.amialone.behaviour;

import com.payangar.amialone.CommonEntrypoint;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * What a client asks while its crosshair is on a bed: who owns it. The server answers with a {@link
 * BedOwnerInfo}, or not at all (out of reach, not a bed, asked too often).
 *
 * @param head the bed's head, where its point of interest is
 */
public record BedOwnerRequest(BlockPos head) implements CustomPacketPayload {
    public static final Type<BedOwnerRequest> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "bed_owner_request"));

    public static final StreamCodec<FriendlyByteBuf, BedOwnerRequest> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, BedOwnerRequest::head, BedOwnerRequest::new);

    @Override
    public Type<BedOwnerRequest> type() {
        return TYPE;
    }
}
