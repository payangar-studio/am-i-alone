package com.payangar.amialone.behaviour;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.CompanionIdentity;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;

/**
 * The server's answer to a {@link BedOwnerRequest}: the bed's owner, if the bed is taken and its
 * owner found ({@link Beds#ownerOf}), for the client's bed tooltip.
 *
 * @param head the bed's head, as asked
 */
public record BedOwnerInfo(BlockPos head, Optional<Owner> owner) implements CustomPacketPayload {
    public static final Type<BedOwnerInfo> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "bed_owner_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BedOwnerInfo> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            BedOwnerInfo::head,
            Owner.STREAM_CODEC.apply(ByteBufCodecs::optional),
            BedOwnerInfo::owner,
            BedOwnerInfo::new);

    @Override
    public Type<BedOwnerInfo> type() {
        return TYPE;
    }

    /** A bed's owner, as the tooltip shows it: its name as it is displayed elsewhere, and its face. */
    public sealed interface Owner {
        StreamCodec<RegistryFriendlyByteBuf, Owner> STREAM_CODEC = ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().dispatch(
                owner -> owner instanceof OfVillager,
                villager -> villager ? OfVillager.STREAM_CODEC : OfCompanion.STREAM_CODEC);

        /** Its displayed name: a name tag's, a team's colour, as everywhere else. */
        Component name();
    }

    /** A companion, whose identity gives its face, from its skin. */
    public record OfCompanion(Component name, CompanionIdentity identity) implements Owner {
        static final StreamCodec<RegistryFriendlyByteBuf, OfCompanion> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC,
                OfCompanion::name,
                CompanionIdentity.STREAM_CODEC,
                OfCompanion::identity,
                OfCompanion::new);
    }

    /** A villager, whose biome type and profession give its face. */
    public record OfVillager(Component name, Holder<VillagerType> villagerType, Holder<VillagerProfession> profession)
            implements Owner {
        static final StreamCodec<RegistryFriendlyByteBuf, OfVillager> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC,
                OfVillager::name,
                ByteBufCodecs.holderRegistry(Registries.VILLAGER_TYPE),
                OfVillager::villagerType,
                ByteBufCodecs.holderRegistry(Registries.VILLAGER_PROFESSION),
                OfVillager::profession,
                OfVillager::new);
    }
}
