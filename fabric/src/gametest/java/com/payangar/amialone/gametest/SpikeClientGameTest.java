package com.payangar.amialone.gametest;

import com.payangar.amialone.spike.CompanionEntity;
import com.payangar.amialone.spike.CompanionForms;
import com.payangar.amialone.spike.CompanionPlayer;
import com.payangar.amialone.spike.client.ClientCompanion;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** SPIKE probe: the two forms of a companion, seen from a client. FIXME: throwaway. */
public class SpikeClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        TestWorldSave save;
        UUID active;
        UUID passive;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            var server = world.getServer();

            // 1. Passive form: an entity a client builds as a remote player.
            passive = server.computeOnServer(s -> CompanionForms.spawnPassive(s.overworld(), host(s).add(0, 0, 3)).getUUID());
            seenAsClientCompanion(context, passive, "passive");
            context.takeScreenshot("spike-passive");

            // 2. Active form: a player of the world, still built as a client companion.
            active = server.computeOnServer(s -> CompanionForms.spawnPassive(s.overworld(), host(s).add(-2, 0, 0)).getUUID());
            server.runOnServer(s -> CompanionForms.activate((CompanionEntity) s.overworld().getEntity(active)));
            seenAsClientCompanion(context, active, "active");
            check(server.computeOnServer(s -> s.getPlayerCount() == 1), "the active form counts as a connected player");
            check(server.computeOnServer(s -> s.overworld().players().stream().anyMatch(p -> p.getUUID().equals(active))),
                    "the active form is not a player of the world");
            check(context.computeOnClient(c -> c.getConnection().getListedOnlinePlayers().size() == 1), "Tab lists a companion");

            // 3. The active form loads chunks where it goes; the passive one does not.
            server.runOnServer(s -> {
                activeBody(s, active).teleportTo(4000.5, 100, 4000.5);
                s.overworld().getEntity(passive).teleportTo(-4000.5, 100, -4000.5);
            });
            context.waitTicks(100);
            check(server.computeOnServer(s -> s.overworld().getChunkSource().hasChunk(250, 250)),
                    "the active form did not keep its chunk loaded");
            check(server.computeOnServer(s -> !s.overworld().getChunkSource().hasChunk(-251, -251)),
                    "the passive form kept its chunk loaded");
            server.runOnServer(s -> activeBody(s, active).teleportTo(host(s).x() - 2, host(s).y(), host(s).z()));
            context.waitTicks(20);

            // 4. Back and forth between the forms.
            server.runOnServer(s -> CompanionForms.passivate(activeBody(s, active)));
            seenAsClientCompanion(context, active, "passivated");
            String found = server.computeOnServer(s -> {
                Entity e = s.overworld().getEntity(active);
                return e == null ? "null" : e.getClass().getSimpleName() + " removed=" + e.isRemoved() + " at " + e.position();
            });
            check(found.startsWith("CompanionEntity"), "passivating did not give an entity: " + found);
            server.runOnServer(s -> CompanionForms.activate((CompanionEntity) s.overworld().getEntity(active)));
            seenAsClientCompanion(context, active, "reactivated");
            save = world.getWorldSave();
        }

        // 5. Reopened: the active form comes back active, once; the passive one comes back from its chunk.
        try (TestSingleplayerContext world = save.open()) {
            world.getConnection().waitForChunksRender();
            var server = world.getServer();
            context.waitTicks(20);
            check(server.computeOnServer(s -> s.overworld().players().stream()
                            .filter(p -> p.getUUID().equals(active)).count() == 1),
                    "the active form was not restored once");
            seenAsClientCompanion(context, active, "restored active");
            server.runOnServer(s -> {
                var chunk = new net.minecraft.world.level.ChunkPos(-251, -251);
                s.overworld().getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.FORCED, chunk, 2);
                s.overworld().waitForEntities(chunk, 1);
            });
            context.waitTicks(20);
            check(server.computeOnServer(s -> s.overworld().getEntity(passive) instanceof CompanionEntity),
                    "the passive form was not saved with its chunk");
        }
    }

    private static Vec3 host(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst().position();
    }

    private static CompanionPlayer activeBody(MinecraftServer server, UUID id) {
        return CompanionForms.active(server).stream().filter(p -> p.getUUID().equals(id)).findFirst().orElseThrow();
    }

    private static void seenAsClientCompanion(ClientGameTestContext context, UUID id, String form) {
        context.waitFor(c -> c.level != null && c.level.getEntity(id) instanceof ClientCompanion, 200);
        Entity entity = context.computeOnClient(c -> c.level.getEntity(id));
        check(entity instanceof AbstractClientPlayer, form + " is not an AbstractClientPlayer on the client");
    }

    private static void check(boolean condition, String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
