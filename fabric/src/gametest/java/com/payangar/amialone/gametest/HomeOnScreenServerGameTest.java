package com.payangar.amialone.gametest;

import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.behaviour.HomeWaypoints;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.Companions;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The companion's home on its screen, on the server: the home message, and the waypoint "Show in
 * world" adds to the locator bar of the player who pressed it, for 200 ticks, through the level's
 * waypoint manager. The press goes through vanilla's menu button packet, with its checks.
 *
 * <p>The companions have no AI: their home stays what the test gives them.
 */
public class HomeOnScreenServerGameTest {
    /** Locator bar off, in a batch of its own: the gamerule is the level's, every test's. */
    private static final String NO_LOCATOR_BAR = "am_i_alone_gametest:no_locator_bar";

    /**
     * The open screen's menu sends its player the companion's home: none, then the bed once it has
     * one (its head, dimension and block), nothing while it stays, then none once the bed is broken.
     */
    @GameTest
    public void menuSendsTheHome(GameTestHelper helper) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, "home_viewer", connection);
        try {
            Companion companion = companion(helper);
            player.snapTo(helper.absoluteVec(new Vec3(1.5, 2.0, 3.5)));
            BlockPos head = Homes.placeBed(helper, helper.absolutePos(new BlockPos(3, 2, 1)), Direction.SOUTH);
            homes(channel);

            CompanionMenu.open(player, companion, true);
            CompanionMenu menu = (CompanionMenu) player.containerMenu;
            List<HomeInfo> opening = homes(channel);
            helper.assertValueEqual(opening, List.of(new HomeInfo(menu.containerId, Optional.empty())), "the home at the opening");

            Homes.giveHome(helper, companion, head);
            menu.broadcastChanges();
            helper.assertValueEqual(
                    homes(channel),
                    List.of(new HomeInfo(
                            menu.containerId,
                            Optional.of(new HomeInfo.Home(
                                    GlobalPos.of(helper.getLevel().dimension(), head), Optional.of(Blocks.BED.red()))))),
                    "the home once it has a bed");

            menu.broadcastChanges();
            helper.assertValueEqual(homes(channel), List.of(), "messages without a change");

            Homes.breakBed(helper, head);
            menu.broadcastChanges();
            helper.assertValueEqual(
                    homes(channel), List.of(new HomeInfo(menu.containerId, Optional.empty())), "the home once the bed is broken");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * "Show in world" sends the player who pressed it a waypoint on the bed, in the mod's style and
     * the bed's colour, and nothing to a second player beside them; 200 ticks later it is removed.
     */
    @GameTest(maxTicks = 400)
    public void waypointReachesThePresserOnlyAndGoesAfter200Ticks(GameTestHelper helper) {
        Viewer presser = viewer(helper, "home_presser", helper.absoluteVec(new Vec3(1.5, 2.0, 3.5)));
        Viewer other = viewer(helper, "home_bystander", helper.absoluteVec(new Vec3(2.5, 2.0, 3.5)));
        Companion companion = companion(helper);
        BlockPos head = Homes.placeBed(helper, helper.absolutePos(new BlockPos(3, 2, 1)), Direction.SOUTH);
        Homes.giveHome(helper, companion, head);
        List<ClientboundTrackedWaypointPacket> track = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> tracks(helper, presser.player(), head))
                .thenExecute(() -> {
                    waypoints(presser.channel());
                    waypoints(other.channel());
                    CompanionMenu.open(presser.player(), companion, true);
                    press(presser.player());
                    track.addAll(bedWaypoints(waypoints(presser.channel())));
                    helper.assertValueEqual(track.size(), 1, "bed waypoints sent to the presser");
                    helper.assertTrue(track.getFirst().toString().contains("operation=TRACK"), "not a new waypoint: " + track);
                    helper.assertValueEqual(
                            track.getFirst().waypoint().icon().color,
                            Optional.of(DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF),
                            "the waypoint's colour");
                    helper.assertValueEqual(
                            bedWaypoints(waypoints(other.channel())), List.of(), "bed waypoints sent to the other player");
                })
                .thenExecuteAfter(HomeWaypoints.TICKS - 5, () -> helper.assertValueEqual(
                        removals(waypoints(presser.channel()), id(track)), 0L, "removals before 200 ticks"))
                .thenExecuteAfter(7, () -> helper.assertValueEqual(
                        removals(waypoints(presser.channel()), id(track)), 1L, "removals after 200 ticks"))
                .thenExecute(() -> {
                    disconnect(helper, presser);
                    disconnect(helper, other);
                })
                .thenSucceed();
    }

    /** With the {@code locator_bar} gamerule off, "Show in world" sends no waypoint. */
    @GameTest(environment = NO_LOCATOR_BAR)
    public void noWaypointWithTheLocatorBarOff(GameTestHelper helper) {
        Viewer presser = viewer(helper, "home_presser_no_bar", helper.absoluteVec(new Vec3(1.5, 2.0, 3.5)));
        Companion companion = companion(helper);
        BlockPos head = Homes.placeBed(helper, helper.absolutePos(new BlockPos(3, 2, 1)), Direction.SOUTH);
        Homes.giveHome(helper, companion, head);
        helper.startSequence()
                .thenWaitUntil(() -> tracks(helper, presser.player(), head))
                .thenExecute(() -> {
                    CompanionMenu.open(presser.player(), companion, true);
                    press(presser.player());
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertValueEqual(bedWaypoints(waypoints(presser.channel())), List.of(), "bed waypoints sent");
                    disconnect(helper, presser);
                })
                .thenSucceed();
    }

    /**
     * A bed whose chunk the player does not track (far away, beyond their view): "Show in world"
     * sends no waypoint. On a plot of its own, so that the far bed is in no other test.
     */
    @GameTest(structure = Homes.PLOT, maxTicks = 200)
    public void noWaypointForABedTheyDoNotTrack(GameTestHelper helper) {
        // The player and the companion in a corner of the plot, the far bed in the opposite one.
        BlockPos corner = Homes.ground(helper, -50, -50);
        Viewer presser = viewer(helper, "home_presser_far", Vec3.atBottomCenterOf(corner.south(2)));
        Companion companion = Homes.companionAt(helper, corner);
        companion.setNoAi(true);
        BlockPos near = Homes.placeBed(helper, Homes.ground(helper, -48, -50), Direction.EAST);
        BlockPos far = Homes.placeBed(helper, Homes.ground(helper, 50, 50), Direction.EAST);
        Homes.giveHome(helper, companion, far);
        helper.startSequence()
                // The near bed tracked: the chunks around the player were sent.
                .thenWaitUntil(() -> tracks(helper, presser.player(), near))
                .thenExecute(() -> {
                    helper.assertFalse(tracked(helper, presser.player(), far), "the player tracks the far bed's chunk");
                    CompanionMenu.open(presser.player(), companion, true);
                    press(presser.player());
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertValueEqual(bedWaypoints(waypoints(presser.channel())), List.of(), "bed waypoints sent");
                    disconnect(helper, presser);
                    companion.discard();
                })
                .thenSucceed();
    }

    /** A connected player and the channel the server sends them packets over. */
    private record Viewer(ServerPlayer player, EmbeddedChannel channel) {}

    /** A player connected at {@code pos}, absolute, the server's chunk tracking moved there. */
    private static Viewer viewer(GameTestHelper helper, String name, Vec3 pos) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, name, connection);
        player.snapTo(pos);
        helper.getLevel().getChunkSource().move(player);
        return new Viewer(player, channel);
    }

    private static void disconnect(GameTestHelper helper, Viewer viewer) {
        helper.getLevel().getServer().getPlayerList().remove(viewer.player());
    }

    /** A companion without AI at 1, 2, 1. */
    private static Companion companion(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        companion.setNoAi(true);
        return companion;
    }

    /**
     * Whether {@code player} tracks the chunk of {@code pos}, absolute. A test's player has no
     * client that acknowledges the chunks sent: this acknowledges them, so that the server sends
     * the next ones.
     */
    private static boolean tracks(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        player.connection.chunkSender.onChunkBatchReceivedByClient(64.0F);
        if (!tracked(helper, player, pos)) {
            throw helper.assertionException("the player does not track the chunk of " + pos + " yet");
        }
        return true;
    }

    private static boolean tracked(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        return helper.getLevel().getChunkSource().chunkMap.isChunkTracked(
                player, SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    /** "Show in world", as the client's menu button packet. */
    private static void press(ServerPlayer player) {
        player.connection.handleContainerButtonClick(
                new ServerboundContainerButtonClickPacket(player.containerMenu.containerId, CompanionMenu.SHOW_HOME_BUTTON));
    }

    /** The home messages the server sent over {@code channel} since the last read. */
    private static List<HomeInfo> homes(EmbeddedChannel channel) {
        List<HomeInfo> messages = new ArrayList<>();
        for (Object message; (message = channel.readOutbound()) != null; ) {
            if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof HomeInfo home) {
                messages.add(home);
            }
        }
        return messages;
    }

    /**
     * The waypoint packets the server sent over {@code channel} since the last read. During a tick
     * the server writes them without flushing: this flushes them.
     */
    private static List<ClientboundTrackedWaypointPacket> waypoints(EmbeddedChannel channel) {
        channel.flush();
        List<ClientboundTrackedWaypointPacket> packets = new ArrayList<>();
        for (Object message; (message = channel.readOutbound()) != null; ) {
            if (message instanceof ClientboundTrackedWaypointPacket packet) {
                packets.add(packet);
            }
        }
        return packets;
    }

    /** The waypoints in the mod's bed style among {@code packets}: the other players' are not. */
    private static List<ClientboundTrackedWaypointPacket> bedWaypoints(List<ClientboundTrackedWaypointPacket> packets) {
        return packets.stream().filter(packet -> packet.waypoint().icon().style == HomeWaypoints.STYLE).toList();
    }

    private static UUID id(List<ClientboundTrackedWaypointPacket> track) {
        return track.getFirst().waypoint().id().left().orElseThrow();
    }

    /** How many of {@code packets} remove the waypoint {@code id}. */
    private static long removals(List<ClientboundTrackedWaypointPacket> packets, UUID id) {
        return packets.stream()
                .filter(packet -> packet.toString().contains("operation=UNTRACK")
                        && packet.waypoint().id().left().filter(id::equals).isPresent())
                .count();
    }
}
