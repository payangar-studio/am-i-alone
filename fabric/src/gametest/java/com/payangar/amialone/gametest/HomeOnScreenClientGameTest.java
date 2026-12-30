package com.payangar.amialone.gametest;

import com.payangar.amialone.behaviour.HomeWaypoints;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.client.companion.CompanionScreen;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.CompanionMenu.Tab;
import com.payangar.amialone.companion.Companions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.waypoints.TrackedWaypoint;

/**
 * The companion's home on its screen, over the network of a singleplayer world: "Show in world"'s
 * tooltip with the bed's distance and coordinates, then "No home" once the bed is broken, the
 * dimension's name for a bed in the Nether; the button greyed out for those and for a bed too far
 * for the client, and its compass pointing at the bed. With 200 health, the wheel scrolls the
 * dark panel. Its press closes the screen, makes the bed glow behind a wall
 * (home_glow.png) and puts it on the locator bar (home_locator_bar.png), both for 10 seconds; the
 * glow ends earlier once the bed is broken.
 *
 * <p>The companion has no AI: its home stays what the test gives it.
 */
public class HomeOnScreenClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            TestServerContext server = world.getServer();
            BlockPos origin = server.computeOnServer(s -> player(s).blockPosition());
            // Ahead of the player, a red bed behind a wall; the companion behind the player.
            BlockPos foot = origin.offset(0, 0, 6);
            BlockPos head = foot.east();
            UUID companion = server.computeOnServer(s -> {
                ServerPlayer player = player(s);
                ServerLevel level = player.level();
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 20.0F);
                placeBed(level, foot);
                for (int x = -3; x <= 3; x++) {
                    for (int y = 0; y < 4; y++) {
                        level.setBlockAndUpdate(origin.offset(x, y, 3), Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
                Companion owner = (Companion) Companions.TYPE.create(level, EntitySpawnReason.COMMAND);
                owner.setNoAi(true);
                owner.snapTo(Vec3.atBottomCenterOf(origin.north(2)), 0.0F, 0.0F);
                level.addFreshEntity(owner);
                return owner.getUUID();
            });
            GlobalPos home = GlobalPos.of(Level.OVERWORLD, head);

            // No home: "No home", the button greyed out, its compass without a target.
            openScreen(context, server, companion);
            context.waitFor(client -> screen(client).homeTooltipLines().equals(List.of("No home")));
            // With 20 health, the Info tab's panel holds its name and bars without scrolling.
            context.waitTicks(2);
            check(!context.computeOnClient(client -> screen(client).scrollable()), "the panel scrolls with 20 health");
            // With 200 health, ten rows of hearts, the Debug tab's lines are past the panel's end:
            // the wheel over the panel scrolls to them.
            server.runOnServer(s -> {
                Companion owner = companion(s, companion);
                owner.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
                owner.setHealth(200.0F);
            });
            context.waitFor(client -> ((LivingEntity) client.level.getEntity(companion)).getMaxHealth() == 200.0F);
            context.runOnClient(client -> screen(client).selectTab(Tab.DEBUG));
            context.waitTicks(2);
            check(context.computeOnClient(client -> screen(client).scrollable()), "the panel does not scroll with 200 health");
            check(!context.computeOnClient(client -> screen(client).scrolledToEnd()), "the panel opened scrolled to its end");
            ScreenPosition centre = context.computeOnClient(client -> screen(client).panelCentre());
            // A fine wheel's steps, under half a pixel each, add up.
            context.runOnClient(client -> {
                for (int i = 0; i < 1000; i++) {
                    screen(client).mouseScrolled(centre.x(), centre.y(), 0.0, -0.04);
                }
            });
            check(context.computeOnClient(client -> screen(client).scrolledToEnd()), "a fine wheel did not scroll the panel");
            context.runOnClient(client -> screen(client).mouseScrolled(centre.x(), centre.y(), 0.0, 100.0));
            int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
            context.getInput().setCursorPos(centre.x() * scale, centre.y() * scale);
            context.getInput().scroll(-20.0);
            context.waitTicks(2);
            check(context.computeOnClient(client -> screen(client).scrolledToEnd()), "the wheel did not scroll the panel to its end");
            context.runOnClient(client -> screen(client).selectTab(Tab.INFO));
            context.waitFor(client -> !screen(client).showActive());
            check(target(context).isEmpty(), "the compass has a target without a home");

            // A home: its distance, the button active, its compass pointing at the bed, as a plain compass.
            server.runOnServer(s -> giveHome(player(s).level(), companion(s, companion), head));
            String distance = context.computeOnClient(client -> Mth.floor(Math.sqrt(client.player.distanceToSqr(Vec3.atCenterOf(head)))) + " blocks");
            context.waitFor(client -> where(client).equals(distance));
            context.waitFor(client -> screen(client).showActive());
            check(target(context).equals(Optional.of(home)), "the compass does not point at the bed: " + target(context));
            List<String> tooltip = context.computeOnClient(client -> screen(client).homeTooltipLines());
            check(
                    tooltip.equals(List.of("Home", distance, head.getX() + ", " + head.getY() + ", " + head.getZ(), "Show in world")),
                    "the tooltip with a home: " + tooltip);
            check(
                    Boolean.FALSE.equals(context.computeOnClient(client ->
                            screen(client).showCompass().get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))),
                    "the compass has the glint");

            // The bed broken: none.
            server.runOnServer(s -> breakBed(player(s).level(), head));
            context.waitFor(client -> screen(client).homeTooltipLines().equals(List.of("No home")));
            context.waitFor(client -> !screen(client).showActive());

            // A bed too far for the client: its distance, the button greyed out.
            BlockPos far = origin.offset(600, 0, 0);
            server.runOnServer(s -> {
                placeBed(player(s).level(), far.west());
                giveHome(player(s).level(), companion(s, companion), far);
            });
            context.waitFor(client -> where(client).startsWith("60"));
            context.waitFor(client -> !screen(client).showActive());

            // A bed in the Nether: the dimension's name, the button greyed out.
            server.runOnServer(s -> companion(s, companion).getBrain()
                    .setMemory(MemoryModuleType.HOME, GlobalPos.of(Level.NETHER, origin)));
            context.waitFor(client -> where(client).equals("The Nether"));
            context.waitFor(client -> !screen(client).showActive());

            // The bed in sight again: the press closes the screen, the bed glows behind the wall
            // and shows on the locator bar.
            server.runOnServer(s -> {
                placeBed(player(s).level(), foot);
                giveHome(player(s).level(), companion(s, companion), head);
            });
            context.waitFor(client -> where(client).equals(distance) && screen(client).showActive());
            context.runOnClient(client -> screen(client).pressShowHome());
            context.waitFor(client -> client.gui.screen() == null);
            check(HomeGlow.INSTANCE.shown().equals(Optional.of(head)), "the bed does not glow");
            context.waitFor(client -> bedWaypoints(client) == 1);
            boolean compare = System.getProperty("mod.testProfile") == null;
            context.waitTicks(10);
            if (compare) {
                Screenshots.compare(context, "home_glow");
            }
            // Looking aside: the bed off the centre of the view, on the locator bar.
            server.runOnServer(s -> player(s).connection.teleport(
                    origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 35.0F, 0.0F));
            context.waitTicks(10);
            if (compare) {
                Screenshots.compare(context, "home_locator_bar");
            }

            // 10 seconds after the press, both end.
            context.waitTicks(HomeWaypoints.TICKS - 40);
            check(HomeGlow.INSTANCE.shown().isPresent(), "the glow ended before 10 seconds");
            context.waitFor(client -> HomeGlow.INSTANCE.shown().isEmpty() && bedWaypoints(client) == 0, 40);

            // Shown again, the bed broken: the glow ends at once.
            openScreen(context, server, companion);
            context.waitFor(client -> screen(client).showActive());
            context.runOnClient(client -> screen(client).pressShowHome());
            context.waitFor(client -> HomeGlow.INSTANCE.shown().isPresent());
            server.runOnServer(s -> breakBed(player(s).level(), head));
            context.waitFor(client -> HomeGlow.INSTANCE.shown().isEmpty(), 10);
        }
    }

    private static void openScreen(ClientGameTestContext context, TestServerContext server, UUID companion) {
        server.runOnServer(s -> CompanionMenu.open(player(s), companion(s, companion), true));
        context.waitForScreen(CompanionScreen.class);
    }

    private static CompanionScreen screen(Minecraft client) {
        return (CompanionScreen) client.gui.screen();
    }

    /** Where "Show in world"'s tooltip says the bed is: its distance or its dimension; none without a home. */
    private static String where(Minecraft client) {
        List<String> lines = screen(client).homeTooltipLines();
        return lines.size() > 1 ? lines.get(1) : "";
    }

    /** The target of the compass "Show in world" draws. */
    private static Optional<GlobalPos> target(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            ItemStack compass = screen(client).showCompass();
            LodestoneTracker tracker = compass.get(DataComponents.LODESTONE_TRACKER);
            return tracker == null ? Optional.<GlobalPos>empty() : tracker.target();
        });
    }

    /** How many waypoints in the mod's bed style the client's locator bar has. */
    private static int bedWaypoints(Minecraft client) {
        List<TrackedWaypoint> waypoints = new ArrayList<>();
        client.player.connection.getWaypointManager().forEachWaypoint(client.player, waypoints::add);
        return (int) waypoints.stream().filter(waypoint -> waypoint.icon().style == HomeWaypoints.STYLE).count();
    }

    /** A red bed whose foot is at {@code foot} and whose head is to the east. */
    private static void placeBed(ServerLevel level, BlockPos foot) {
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        level.setBlockAndUpdate(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void breakBed(ServerLevel level, BlockPos head) {
        level.removeBlock(head, false);
        level.removeBlock(head.west(), false);
    }

    /** Makes {@code head}'s bed {@code companion}'s home, taking its ticket, as claiming it does. */
    private static void giveHome(ServerLevel level, Companion companion, BlockPos head) {
        level.getPoiManager().take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(head), head, 1);
        companion.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), head));
    }

    private static Companion companion(MinecraftServer server, UUID id) {
        return (Companion) player(server).level().getEntity(id);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean condition, String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
