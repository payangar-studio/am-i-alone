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
 * src/gametest/resources/templates/bed_tooltip_companion.png and bed_tooltip_villager.png). Then the
 * companion asleep in its bed, seen from the side, its head lying on the pillow
 * (companion_asleep.png).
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
            aimAt(server, Vec3.atCenterOf(companionBed.north()).add(0.0, -0.2, 0.0));
            waitForOwner(context, "Aldric Fenwood");
            context.waitTicks(5);
            if (compare) {
                Screenshots.compare(context, "bed_tooltip_companion");
            }
            // Its head half: the same.
            aimAt(server, Vec3.atCenterOf(companionBed).add(0.0, -0.2, 0.0));
            context.waitFor(client -> client.hitResult != null && client.hitResult.getLocation().z > companionBed.getZ());
            waitForOwner(context, "Aldric Fenwood");

            // A free bed: no tooltip, after more than one second of answers.
            aimAt(server, Vec3.atCenterOf(freeBed).add(0.0, -0.2, 0.0));
            context.waitTicks(40);
            Optional<Component> free = context.computeOnClient(client -> BedTooltip.INSTANCE.shownOwner());
            check(free.isEmpty(), "a free bed shows a tooltip: " + free);

            // A villager's bed: its profession's name, and its face.
            aimAt(server, Vec3.atCenterOf(villagerBed).add(0.0, -0.2, 0.0));
            waitForOwner(context, Component.translatable("entity.minecraft.villager.farmer").getString());
            context.waitTicks(5);
            if (compare) {
                Screenshots.compare(context, "bed_tooltip_villager");
            }

            // The companion asleep in its bed, seen from its side, the HUD hidden.
            server.runOnServer(s -> {
                Companion owner = (Companion) player(s).level().getEntity(companion);
                owner.startSleeping(companionBed);
                ServerPlayer player = player(s);
                // Between the companion's bed and the villager's.
                player.connection.teleport(origin.getX() + 2.5, origin.getY(), origin.getZ() + 2.5, 0.0F, 0.0F);
            });
            aimAt(server, Vec3.atCenterOf(companionBed.north()).add(0.0, 0.2, 0.0));
            context.waitFor(client -> client.level.getEntity(companion) instanceof LivingEntity owner
                    && owner.getPose() == Pose.SLEEPING
                    && owner.getSleepingPos().filter(companionBed::equals).isPresent());
            context.runOnClient(client -> client.gui.hud.toggle());
            context.waitTicks(20);
            if (compare) {
                Screenshots.compare(context, "companion_asleep");
            }
            context.runOnClient(client -> client.gui.hud.toggle());
        }
    }

    private static void waitForOwner(ClientGameTestContext context, String name) {
        context.waitFor(
                client -> BedTooltip.INSTANCE.shownOwner().map(Component::getString).filter(name::equals).isPresent(), 100);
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

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean condition, String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
