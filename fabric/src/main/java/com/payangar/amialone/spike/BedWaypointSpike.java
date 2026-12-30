package com.payangar.amialone.spike;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.payangar.amialone.CommonEntrypoint;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.waypoints.Waypoint;
import net.minecraft.world.waypoints.WaypointStyleAssets;
import net.minecraft.world.waypoints.WaypointTransmitter;

// FIXME: fake. Throwaway spike: a server-side waypoint on a bed, for one player, for 10 seconds.
public final class BedWaypointSpike {
    private record Active(ServerLevel level, Transmitter transmitter, long until) {}

    private static final List<Active> ACTIVE = new ArrayList<>();

    private BedWaypointSpike() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
                Commands.literal("spikewaypoint")
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .then(Commands.argument("color", IntegerArgumentType.integer())
                                                        .executes(c -> {
                                                            ServerPlayer player = c.getSource().getPlayerOrException();
                                                            BlockPos pos = new BlockPos(
                                                                    IntegerArgumentType.getInteger(c, "x"),
                                                                    IntegerArgumentType.getInteger(c, "y"),
                                                                    IntegerArgumentType.getInteger(c, "z"));
                                                            Waypoint.Icon icon = new Waypoint.Icon();
                                                            icon.style = ResourceKey.create(
                                                                    WaypointStyleAssets.ROOT_ID,
                                                                    Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "bed"));
                                                            icon.color = Optional.of(IntegerArgumentType.getInteger(c, "color") & 0xFFFFFF);
                                                            ServerLevel level = player.level();
                                                            Transmitter transmitter = new Transmitter(player.getUUID(), pos, icon);
                                                            level.getWaypointManager().trackWaypoint(transmitter);
                                                            ACTIVE.add(new Active(level, transmitter, level.getGameTime() + 200));
                                                            return 1;
                                                        })))))));
        ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(active -> {
            if (active.level.getGameTime() < active.until) {
                return false;
            }
            active.level.getWaypointManager().untrackWaypoint(active.transmitter);
            return true;
        }));
    }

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
