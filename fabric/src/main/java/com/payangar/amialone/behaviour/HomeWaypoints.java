package com.payangar.amialone.behaviour;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.Companion;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.waypoints.Waypoint;
import net.minecraft.world.waypoints.WaypointStyleAsset;
import net.minecraft.world.waypoints.WaypointStyleAssets;
import net.minecraft.world.waypoints.WaypointTransmitter;

/**
 * The waypoint on a companion's bed that its screen's "Show in world" adds to one player's locator
 * bar, for {@link #TICKS} ticks. It goes through the level's waypoint manager, which keeps
 * vanilla's handling: nothing while the {@code locator_bar} gamerule is off, a disconnection when
 * the player leaves the level.
 */
public final class HomeWaypoints {
    /** How long the waypoint stays, as the glow on the client: 10 seconds. */
    public static final int TICKS = 200;
    /** The mod's style, a bed tinted in the bed's colour (assets/am_i_alone/waypoint_style/bed.json). */
    public static final ResourceKey<WaypointStyleAsset> STYLE =
            ResourceKey.create(WaypointStyleAssets.ROOT_ID, Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "bed"));

    /** A waypoint shown, and the server tick it goes at. */
    private record Shown(ServerLevel level, Transmitter transmitter, int until) {}

    /** The waypoint shown to each player, by their UUID: one at a time. Not saved. */
    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    private HomeWaypoints() {}

    /** Called once when the mod loads. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> SHOWN.values().removeIf(shown -> {
            if (server.getTickCount() < shown.until()) {
                return false;
            }
            shown.level().getWaypointManager().untrackWaypoint(shown.transmitter());
            return true;
        }));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SHOWN.clear());
    }

    /**
     * Shows {@code player} a waypoint on {@code companion}'s bed, replacing the one they had: only
     * while the companion has a home whose chunk the player tracks, so in their level, and which is
     * still a bed. Returns whether it did.
     */
    public static boolean show(ServerPlayer player, Companion companion) {
        GlobalPos home = companion.getBrain().getMemory(MemoryModuleType.HOME).orElse(null);
        ServerLevel level = player.level();
        if (home == null || !home.dimension().equals(level.dimension())) {
            return false;
        }
        BlockPos head = home.pos();
        int chunkX = SectionPos.blockToSectionCoord(head.getX());
        int chunkZ = SectionPos.blockToSectionCoord(head.getZ());
        // Tracked, so loaded: reading the block loads nothing.
        if (!level.getChunkSource().chunkMap.isChunkTracked(player, chunkX, chunkZ)
                || !(level.getBlockState(head).getBlock() instanceof BedBlock bed)) {
            return false;
        }
        Waypoint.Icon icon = new Waypoint.Icon();
        icon.style = STYLE;
        icon.color = Optional.of(bed.getColor().getTextureDiffuseColor() & 0xFFFFFF);
        Transmitter transmitter = new Transmitter(player.getUUID(), head, icon);
        Shown previous = SHOWN.put(
                player.getUUID(), new Shown(level, transmitter, level.getServer().getTickCount() + TICKS));
        if (previous != null) {
            previous.level().getWaypointManager().untrackWaypoint(previous.transmitter());
        }
        level.getWaypointManager().trackWaypoint(transmitter);
        return true;
    }

    /**
     * A waypoint on a fixed position, connected to one player only. Its UUID is its own: a waypoint
     * within 3 blocks of an entity with the same UUID would snap to it.
     */
    private static final class Transmitter implements WaypointTransmitter {
        private final UUID id = UUID.randomUUID();
        private final UUID receiver;
        private final BlockPos pos;
        private final Waypoint.Icon icon;

        Transmitter(UUID receiver, BlockPos pos, Waypoint.Icon icon) {
            this.receiver = receiver;
            this.pos = pos;
            this.icon = icon;
        }

        @Override
        public boolean isTransmittingWaypoint() {
            return true;
        }

        @Override
        public Optional<Connection> makeWaypointConnectionWith(ServerPlayer player) {
            if (!player.getUUID().equals(receiver)) {
                return Optional.empty();
            }
            return Optional.of(new Connection() {
                @Override
                public void connect() {
                    player.connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, pos));
                }

                @Override
                public void disconnect() {
                    player.connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
                }

                @Override
                public void update() {}

                @Override
                public boolean isBroken() {
                    return false;
                }
            });
        }

        @Override
        public Waypoint.Icon waypointIcon() {
            return icon;
        }
    }
}
