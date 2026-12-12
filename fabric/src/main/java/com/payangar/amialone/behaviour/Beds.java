package com.payangar.amialone.behaviour;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.Companion;
import java.util.Comparator;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Who owns a bed, and the messages that tell a client: a {@link BedOwnerRequest} from the client
 * whose crosshair is on a bed, a {@link BedOwnerInfo} in answer; a companion's home for its screen
 * ({@link HomeInfo}), and the waypoint on it ({@link HomeWaypoints}).
 *
 * <p>No registry of beds: a bed's point of interest knows only that it is taken, and the owner is
 * whoever has the bed in its {@code HOME}, as vanilla's debug renderer of points of interest finds
 * it. A second record beside the Brains and the tickets could disagree with them.
 */
public final class Beds {
    /** How far from a bed its owner is looked for: as far as a bed is claimed from. */
    public static final int OWNER_RANGE = CompanionBrain.HOME_RANGE;
    /** A player gets at most one answer in this many server ticks; the requests in between are dropped. */
    public static final int ANSWER_INTERVAL = 5;

    /** The server tick of the last answer sent to a player. Not saved. */
    private static final AttachmentType<Integer> LAST_ANSWER =
            AttachmentRegistry.create(Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "last_bed_owner_answer"));

    private Beds() {}

    /** Called once when the mod loads. */
    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(BedOwnerRequest.TYPE, BedOwnerRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BedOwnerInfo.TYPE, BedOwnerInfo.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HomeInfo.TYPE, HomeInfo.STREAM_CODEC);
        HomeWaypoints.register();
        ServerPlayNetworking.registerGlobalReceiver(
                BedOwnerRequest.TYPE,
                (request, context) -> answer(context.player(), request.head()).ifPresent(context.responseSender()::sendPacket));
    }

    /** The head of the bed at {@code pos}, either half, as the bed itself finds it; empty for anything else. */
    public static Optional<BlockPos> head(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof AbstractBedBlock)) {
            return Optional.empty();
        }
        return Optional.of(state.getValue(AbstractBedBlock.PART) == BedPart.HEAD
                ? pos
                : pos.relative(state.getValue(AbstractBedBlock.FACING)));
    }

    /**
     * The answer {@code player} gets for the bed of {@code head}, if any. As vanilla checks a
     * pick-block ({@code ServerGamePacketListenerImpl.handlePickItemFromBlock}): within the player's
     * block reach plus one block, and loaded; then it must hold a bed's head. A player gets one
     * answer every {@link #ANSWER_INTERVAL} ticks at most.
     */
    public static Optional<BedOwnerInfo> answer(ServerPlayer player, BlockPos head) {
        ServerLevel level = player.level();
        if (!player.isWithinBlockInteractionRange(head, 1.0) || !level.isLoaded(head) || !isBedHead(level, head)) {
            return Optional.empty();
        }
        int now = level.getServer().getTickCount();
        Integer last = player.getAttached(LAST_ANSWER);
        if (last != null && now >= last && now - last < ANSWER_INTERVAL) {
            return Optional.empty();
        }
        player.setAttached(LAST_ANSWER, now);
        return Optional.of(new BedOwnerInfo(head, ownerOf(level, head).map(Beds::describe)));
    }

    /**
     * The owner of the bed whose head is {@code head}: the loaded companion or villager within {@link
     * #OWNER_RANGE} blocks whose {@code HOME} is that bed, in that dimension; the closest, should
     * more than one name it. Empty for a bed nobody names, and for a bed whose owner is not loaded
     * there. A bed broken and placed again still has its owner, though its ticket is free.
     */
    public static Optional<LivingEntity> ownerOf(ServerLevel level, BlockPos head) {
        GlobalPos bed = GlobalPos.of(level.dimension(), head);
        return level.getEntitiesOfClass(
                        LivingEntity.class,
                        new AABB(head).inflate(OWNER_RANGE),
                        entity -> (entity instanceof Companion || entity instanceof Villager)
                                && entity.isAlive()
                                && entity.getBrain().isMemoryValue(MemoryModuleType.HOME, bed))
                .stream()
                .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(Vec3.atCenterOf(head))));
    }

    private static boolean isBedHead(ServerLevel level, BlockPos pos) {
        return head(level, pos).filter(pos::equals).isPresent();
    }

    /** What the client needs of {@code owner}, a companion or a villager, to show it. */
    private static BedOwnerInfo.Owner describe(LivingEntity owner) {
        if (owner instanceof Companion companion) {
            return new BedOwnerInfo.OfCompanion(companion.getDisplayName(), companion.identity());
        }
        Villager villager = (Villager) owner;
        return new BedOwnerInfo.OfVillager(
                villager.getDisplayName(),
                villager.getVillagerData().type(),
                villager.getVillagerData().profession());
    }
}
