package com.payangar.amialone.gametest;

import com.payangar.amialone.behaviour.HomeWaypoints;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.client.companion.CompanionScreen;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionMenu;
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
 * The companion's home on its screen, over the network of a singleplayer world: the home line with
 * a house and the bed's distance, then "No home" once the bed is broken, the longest
 * texts fitting before the button, the dimension's name for a bed in the
 * Nether; "Show in world" greyed out for those and for a bed too far for the client, and its
 * compass pointing at the bed. Its press closes the screen, makes the bed glow behind a wall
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
            context.waitFor(client -> screen(client).homeLine().equals("No home"));
            check(
                    context.computeOnClient(client -> screen(client).homeIconTint()) == 0xFF808080,
                    "the house is not dimmed without a home");
            // With 20 health, the line fits the panel, which does not scroll.
            context.waitTicks(2);
            check(!context.computeOnClient(client -> screen(client).scrollable()), "the panel scrolls with 20 health");
            check(
                    context.computeOnClient(client -> screen(client).homeRowBottom()) <= CompanionScreen.panelBottom(),
                    "the home line's row ends past the panel with 20 health");
            // With 200 health, ten rows of hearts, the line is past the panel's end: the wheel over
            // the panel scrolls it into view.
            server.runOnServer(s -> {
                Companion owner = companion(s, companion);
                owner.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
                owner.setHealth(200.0F);
            });
            context.waitFor(client -> ((LivingEntity) client.level.getEntity(companion)).getMaxHealth() == 200.0F);
            context.waitTicks(2);
            check(context.computeOnClient(client -> screen(client).scrollable()), "the panel does not scroll with 200 health");
            check(
                    context.computeOnClient(client -> screen(client).homeRowBottom()) > CompanionScreen.panelBottom(),
                    "the home line's row is in the panel before scrolling");
            ScreenPosition centre = context.computeOnClient(client -> screen(client).panelCentre());
            int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
            context.getInput().setCursorPos(centre.x() * scale, centre.y() * scale);
            context.getInput().scroll(-20.0);
            context.waitTicks(2);
            int top = context.computeOnClient(client -> screen(client).homeRowTop());
            int bottom = context.computeOnClient(client -> screen(client).homeRowBottom());
            check(
                    top >= CompanionScreen.panelTop() && bottom <= CompanionScreen.panelBottom(),
                    "the home line's row, " + top + " to " + bottom + ", is not in the panel once scrolled to its end");
            // The longest texts of the line fit before the button, beside the scroller, in English
            // and in French.
            for (String text : List.of(
                    "9999 blocks", "No home", "The Nether", "Overworld", "9999 blocs", "Sans foyer", "Surface")) {
                int width = context.computeOnClient(client -> client.font.width(text));
                check(width <= CompanionScreen.homeTextRoom(), "\"" + text + "\" does not fit the home line: " + width);
            }
            context.waitFor(client -> !screen(client).showActive());
            check(target(context).isEmpty(), "the compass has a target without a home");

            // A home: its distance, the button active, its compass pointing at the bed, as a plain compass.
            server.runOnServer(s -> giveHome(player(s).level(), companion(s, companion), head));
            String distance = context.computeOnClient(client -> Mth.floor(Math.sqrt(client.player.distanceToSqr(Vec3.atCenterOf(head)))) + " blocks");
            context.waitFor(client -> screen(client).homeLine().equals(distance));
            context.waitFor(client -> screen(client).showActive());
            check(target(context).equals(Optional.of(home)), "the compass does not point at the bed: " + target(context));
            check(
                    context.computeOnClient(client -> screen(client).homeIconTint())
                            == 0xFFFFFFFF,
                    "the house is tinted with a home");
            check(
                    Boolean.FALSE.equals(context.computeOnClient(client ->
                            screen(client).showCompass().get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))),
                    "the compass has the glint");

            // The bed broken: none.
            server.runOnServer(s -> breakBed(player(s).level(), head));
            context.waitFor(client -> screen(client).homeLine().equals("No home"));
            context.waitFor(client -> !screen(client).showActive());

            // A bed too far for the client: its distance, the button greyed out.
            BlockPos far = origin.offset(600, 0, 0);
            server.runOnServer(s -> {
                placeBed(player(s).level(), far.west());
                giveHome(player(s).level(), companion(s, companion), far);
            });
            context.waitFor(client -> screen(client).homeLine().startsWith("60"));
            context.waitFor(client -> !screen(client).showActive());

            // A bed in the Nether: the dimension's name, the button greyed out.
            server.runOnServer(s -> companion(s, companion).getBrain()
                    .setMemory(MemoryModuleType.HOME, GlobalPos.of(Level.NETHER, origin)));
            context.waitFor(client -> screen(client).homeLine().equals("The Nether"));
            context.waitFor(client -> !screen(client).showActive());

            // The bed in sight again: the press closes the screen, the bed glows behind the wall
            // and shows on the locator bar.
            server.runOnServer(s -> {
                placeBed(player(s).level(), foot);
                giveHome(player(s).level(), companion(s, companion), head);
            });
            context.waitFor(client -> screen(client).homeLine().equals(distance) && screen(client).showActive());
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
