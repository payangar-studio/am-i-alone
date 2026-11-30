package com.payangar.amialone.gametest;

import com.payangar.amialone.client.companion.ClientCompanion;
import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.Companions;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.server.Eula;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The companion, a mob on the server, seen by a client of a dedicated server, over the network:
 * with every {@code Mob} flag set, sent when the client starts tracking it and when they change, the
 * client stays connected, across the chunk unloading and loading again; the client gives it its
 * skin layers and a right arm itself; standing, its body joins its head, and does not jump when it
 * appears again.
 *
 * <p>A dedicated server starts only once its EULA is accepted: Loom accepts it for the dev client
 * run, the production client run does not, so the test runs on the dev client only.
 */
public class CompanionEntityClientGameTest implements FabricClientGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompanionEntityClientGameTest.class);
    /** How far the player goes so that the client drops the companion and the server unloads it. */
    private static final double AWAY = 3000.0;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!new Eula(Path.of("eula.txt")).hasAgreedToEULA()) {
            LOGGER.warn("Skipped: no dedicated server can start, the EULA is not accepted in this run");
            return;
        }
        try (TestDedicatedServerContext server = context.worldBuilder().createServer();
                TestDedicatedServerConnection connection = server.connect()) {
            connection.waitForChunksRender();
            Vec3 home = server.computeOnServer(s -> player(s).position());

            // Left-handed and without AI before a client sees it: the pairing packet would carry
            // them. No AI also keeps the server's look control from turning its head back.
            UUID id = server.computeOnServer(s -> {
                ServerPlayer player = player(s);
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0.0F, 10.0F);
                Companion companion = (Companion) Companions.TYPE.create(player.level(), EntitySpawnReason.COMMAND);
                companion.snapTo(player.getX(), player.getY(), player.getZ() + 3.0, 180.0F, 0.0F);
                companion.setYBodyRot(180.0F);
                companion.setYHeadRot(180.0F);
                companion.setLeftHanded(true);
                companion.setNoAi(true);
                player.level().addFreshEntity(companion);
                return companion.getUUID();
            });
            context.waitFor(client -> companion(client, id) != null);
            // Aggressive while a client sees it: the dirty values would carry it.
            server.runOnServer(s -> ((Companion) s.overworld().getEntity(id)).setAggressive(true));
            context.waitTicks(20);
            check(connected(context), "the client was disconnected by the companion's mob flags");
            String facade = context.computeOnClient(client -> {
                ClientCompanion companion = companion(client, id);
                boolean allLayers = true;
                for (PlayerModelPart part : PlayerModelPart.values()) {
                    allLayers &= companion.isModelPartShown(part);
                }
                return "layers=" + allLayers + " arm=" + companion.getMainArm();
            });
            check(facade.equals("layers=true arm=" + HumanoidArm.RIGHT),
                    "the client companion lacks its skin layers or its right arm: " + facade);

            // Standing, the head turned 90 degrees away from its yaw: the body joins it.
            server.runOnServer(s -> ((LivingEntity) s.overworld().getEntity(id)).setYHeadRot(270.0F));
            List<float[]> turned = sample(context, id, 40);
            float[] last = turned.getLast();
            check(gap(last) < 1.0F, "the body did not join the head: body " + last[0] + ", head " + last[1]);

            // It appears again, its chunk kept loaded: the body stays with the head from the first tick.
            server.runCommand("forceload add " + (int) Math.floor(home.x) + " " + (int) Math.floor(home.z + 3.0));
            teleport(server, home.add(AWAY, 0.0, 0.0));
            context.waitFor(client -> client.level.getEntity(id) == null, 600);
            teleport(server, home);
            context.waitFor(client -> companion(client, id) != null, 1200);
            List<float[]> again = sample(context, id, 30);
            check(largestStep(again) < 1.0F && largestGap(again) < 1.0F,
                    "the body jumped when the companion appeared again: largest step " + largestStep(again)
                            + ", largest gap to the head " + largestGap(again));

            // Its chunk unloads, so it is saved, then loads again: its flags come back from the save.
            server.runCommand("forceload remove all");
            teleport(server, home.add(AWAY, 0.0, 0.0));
            server.waitFor(s -> s.overworld().getEntity(id) == null, 1200);
            teleport(server, home);
            server.waitFor(s -> s.overworld().getEntity(id) instanceof Companion, 1200);
            boolean leftHanded = server.computeOnServer(s -> {
                Companion companion = (Companion) s.overworld().getEntity(id);
                companion.setAggressive(true);
                return companion.isLeftHanded();
            });
            check(leftHanded, "the companion lost its left-handed flag in its save: the test would not cover it");
            context.waitFor(client -> companion(client, id) != null, 1200);
            context.waitTicks(40);
            check(connected(context), "the client was disconnected after the companion loaded again");
        }
    }

    /** Body and head of the client companion each tick for {@code ticks} ticks, starting now. */
    private static List<float[]> sample(ClientGameTestContext context, UUID id, int ticks) {
        List<float[]> samples = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            // The server may send it again right after the player comes back: a tick without it is skipped.
            float[] sample = context.computeOnClient(client -> {
                ClientCompanion companion = companion(client, id);
                return companion == null ? null : new float[] {companion.yBodyRot, companion.yHeadRot};
            });
            if (sample != null) {
                samples.add(sample);
            }
            context.waitTick();
        }
        return samples;
    }

    private static float gap(float[] sample) {
        return Math.abs(Mth.wrapDegrees(sample[1] - sample[0]));
    }

    private static float largestGap(List<float[]> samples) {
        float largest = 0.0F;
        for (float[] sample : samples) {
            largest = Math.max(largest, gap(sample));
        }
        return largest;
    }

    /** The largest turn of the body between two samples. */
    private static float largestStep(List<float[]> samples) {
        float largest = 0.0F;
        for (int i = 1; i < samples.size(); i++) {
            largest = Math.max(largest, Math.abs(Mth.wrapDegrees(samples.get(i)[0] - samples.get(i - 1)[0])));
        }
        return largest;
    }

    private static ClientCompanion companion(Minecraft client, UUID id) {
        return client.level.getEntity(id) instanceof ClientCompanion companion ? companion : null;
    }

    /** The player at {@code to}, on the ground. */
    private static void teleport(TestServerContext server, Vec3 to) {
        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            ServerLevel level = player.level();
            level.getChunk(Mth.floor(to.x) >> 4, Mth.floor(to.z) >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(to.x), Mth.floor(to.z));
            player.connection.teleport(to.x, y, to.z, player.getYRot(), player.getXRot());
        });
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static boolean connected(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.level != null
                && client.getConnection() != null
                && client.getConnection().getConnection().isConnected());
    }

    private static void check(boolean condition, String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
