package com.payangar.amialone.gametest;

import com.payangar.amialone.client.behaviour.BedTooltip;
import com.payangar.amialone.client.companion.ClientCompanion;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionIdentity;
import com.payangar.amialone.companion.CompanionSkin;
import com.payangar.amialone.companion.Companions;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

/**
 * The bed tooltip, over the network of a singleplayer world: aiming at either half of a
 * companion's bed shows its name, a free bed shows nothing, a villager's bed shows its profession;
 * the tooltip with the companion's face and with the villager's (compared with the reference renders
 * src/gametest/resources/templates/bed_tooltip_companion.png and bed_tooltip_villager.png); a bed
 * aimed at right after another shows its owner within a second. Then the
 * companion asleep in its bed, seen from the side, its head lying on the pillow as vanilla's
 * Mannequin's in the next bed (companion_asleep.png).
 *
 * <p>The companion and the villager have no AI: they stay where they are put, and the companion
 * stays asleep.
 */
public class BedTooltipClientGameTest implements FabricClientGameTest {
    private static final CompanionIdentity IDENTITY = new CompanionIdentity(
            "Aldric",
            "Fenwood",
            Optional.of(ResourceKey.create(
                    CompanionSkin.REGISTRY, Identifier.fromNamespaceAndPath("am_i_alone", "placeholder_steve"))));

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            TestServerContext server = world.getServer();
            BlockPos origin = server.computeOnServer(s -> player(s).blockPosition());
            // In front of the player, three beds side by side, their heads to the south.
            BlockPos companionBed = origin.offset(0, 0, 3);
            BlockPos freeBed = origin.offset(-3, 0, 3);
            BlockPos villagerBed = origin.offset(3, 0, 3);
            UUID companion = server.computeOnServer(s -> {
                ServerLevel level = player(s).level();
                placeBed(level, companionBed.north());
                placeBed(level, freeBed.north());
                placeBed(level, villagerBed.north());
                Companion owner = (Companion) Companions.TYPE.create(level, EntitySpawnReason.COMMAND);
                owner.setNoAi(true);
                owner.setAttached(Companions.IDENTITY, IDENTITY);
                owner.snapTo(Vec3.atBottomCenterOf(origin.offset(1, 0, 5)), 180.0F, 0.0F);
                level.addFreshEntity(owner);
                giveHome(level, owner, companionBed);
                Villager farmer = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                farmer.setNoAi(true);
                RegistryAccess registries = level.registryAccess();
                farmer.setVillagerData(farmer.getVillagerData()
                        .withType(registries, VillagerType.PLAINS)
                        .withProfession(registries, VillagerProfession.FARMER));
                farmer.snapTo(Vec3.atBottomCenterOf(origin.offset(4, 0, 5)), 180.0F, 0.0F);
                level.addFreshEntity(farmer);
                giveHome(level, farmer, villagerBed);
                return owner.getUUID();
            });
            context.waitFor(client -> client.level.getEntity(companion) instanceof ClientCompanion owner
                    && owner.getAttached(Companions.IDENTITY) != null);
            boolean compare = System.getProperty("mod.testProfile") == null;

            // Its foot half: the server is asked about the head, and names the companion.
            aimAt(server, topOf(companionBed.north()));
            waitForOwner(context, "Aldric Fenwood");
            context.waitTicks(5);
            if (compare) {
                Screenshots.compare(context, "bed_tooltip_companion");
            }
            // Its head half: the same.
            aimAt(server, topOf(companionBed));
            context.waitFor(client -> client.hitResult != null && client.hitResult.getLocation().z > companionBed.getZ());
            waitForOwner(context, "Aldric Fenwood");

            // A free bed: no tooltip, after more than one second of answers.
            aimAt(server, topOf(freeBed));
            context.waitTicks(40);
            Optional<Component> free = context.computeOnClient(client -> BedTooltip.INSTANCE.shownOwner());
            check(free.isEmpty(), "a free bed shows a tooltip: " + free);

            // A villager's bed: its profession's name, and its face.
            aimAt(server, topOf(villagerBed));
            waitForOwner(context, Component.translatable("entity.minecraft.villager.farmer").getString());
            context.waitTicks(5);
            if (compare) {
                Screenshots.compare(context, "bed_tooltip_villager");
            }

            // A bed aimed at one tick after another: the server drops a request that comes within 5
            // ticks of its last answer, so the tooltip asks about the second bed a little later, and
            // still shows it well within the second it otherwise waits between two requests.
            context.runOnClient(client -> client.player.setXRot(-90.0F));
            context.waitTicks(20);
            aimOnClient(context, topOf(companionBed.north()));
            context.waitTick();
            aimOnClient(context, topOf(villagerBed.north()));
            waitForOwner(context, Component.translatable("entity.minecraft.villager.farmer").getString(), 15);

            // The companion asleep in its bed, seen from its side, the HUD hidden; beside it, in the
            // free bed, vanilla's Mannequin, drawn by the same player renderer, asleep too.
            server.runOnServer(s -> {
                ServerLevel level = player(s).level();
                ((Companion) level.getEntity(companion)).startSleeping(companionBed);
                LivingEntity mannequin = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
                mannequin.snapTo(Vec3.atBottomCenterOf(freeBed.offset(0, 0, 2)), 0.0F, 0.0F);
                level.addFreshEntity(mannequin);
                mannequin.startSleeping(freeBed);
                // Between the companion's bed and the villager's.
                ServerPlayer player = player(s);
                player.connection.teleport(origin.getX() + 2.5, origin.getY(), origin.getZ() + 2.5, 0.0F, 0.0F);
            });
            aimAt(server, topOf(companionBed.north()).add(0.0, 0.2, 0.0));
            context.waitFor(client -> client.level.getEntity(companion) instanceof LivingEntity owner
                    && owner.getPose() == Pose.SLEEPING
                    && owner.getSleepingPos().filter(companionBed::equals).isPresent());
            // Lying down, the client moves it to its bed on its own while it still interpolates the
            // server's move there, and overshoots, as for any sleeping mob; the server's position,
            // sent again every 60 ticks, brings it back.
            context.waitTicks(80);
            Vec3 inBed = server.computeOnServer(s -> player(s).level().getEntity(companion).position());
            Vec3 shown = context.computeOnClient(client -> client.level.getEntity(companion).position());
            check(shown.distanceTo(inBed) < 0.01, "the client shows the companion at " + shown + ", not in its bed at " + inBed);
            context.runOnClient(client -> client.gui.hud.toggle());
            context.waitTicks(5);
            if (compare) {
                Screenshots.compare(context, "companion_asleep");
            }
            context.runOnClient(client -> client.gui.hud.toggle());
        }
    }

    private static void waitForOwner(ClientGameTestContext context, String name) {
        waitForOwner(context, name, 100);
    }

    private static void waitForOwner(ClientGameTestContext context, String name, int ticks) {
        context.waitFor(
                client -> BedTooltip.INSTANCE.shownOwner().map(Component::getString).filter(name::equals).isPresent(), ticks);
    }

    /** A red bed whose foot is at {@code foot} and whose head is to the south. */
    private static void placeBed(ServerLevel level, BlockPos foot) {
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        level.setBlockAndUpdate(foot.south(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** Makes {@code head}'s bed {@code entity}'s home, taking its ticket, as claiming it does. */
    private static void giveHome(ServerLevel level, LivingEntity entity, BlockPos head) {
        level.getPoiManager().take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(head), head, 1);
        entity.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), head));
    }

    /** The middle of the top of a bed's half at {@code pos}, which the crosshair hits first. */
    private static Vec3 topOf(BlockPos pos) {
        return Vec3.atBottomCenterOf(pos).add(0.0, 0.55, 0.0);
    }

    /** Turns the player, where it stands, to look at {@code target}. */
    private static void aimAt(TestServerContext server, Vec3 target) {
        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            Vec3 look = target.subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0F;
            float pitch = (float) -(Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
        });
    }

    /** Turns the client's player to look at {@code target}, at once: its next tick aims there. */
    private static void aimOnClient(ClientGameTestContext context, Vec3 target) {
        context.runOnClient(client -> {
            Vec3 look = target.subtract(client.player.getEyePosition());
            client.player.setYRot((float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0F);
            client.player.setXRot((float) -(Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG));
        });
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
