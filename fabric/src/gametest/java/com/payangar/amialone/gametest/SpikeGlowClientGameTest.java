package com.payangar.amialone.gametest;

import com.payangar.amialone.fabric.client.HomeGlowSpike;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

// FIXME: fake. Throwaway spike: screenshots of a glowing bed and its waypoint.
public class SpikeGlowClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            TestServerContext server = world.getServer();
            BlockPos origin = server.computeOnServer(s -> player(s).blockPosition());
            BlockPos foot = origin.offset(0, 0, 6);
            server.runOnServer(s -> {
                ServerLevel level = player(s).level();
                BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
                level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
                level.setBlockAndUpdate(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD));
                player(s).connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 20.0F);
            });
            context.waitTicks(20);
            context.takeScreenshot("spike_before");
            context.runOnClient(client -> HomeGlowSpike.show(foot));
            context.waitTicks(10);
            context.takeScreenshot("spike_glow");
            // A wall between the player and the bed.
            server.runOnServer(s -> {
                ServerLevel level = player(s).level();
                for (int x = -3; x <= 3; x++) {
                    for (int y = 0; y < 4; y++) {
                        level.setBlockAndUpdate(origin.offset(x, y, 3), Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            });
            context.waitTicks(10);
            context.takeScreenshot("spike_glow_wall");
            // Looking aside: the bed off the centre of the view, on the locator bar.
            server.runOnServer(s -> player(s).connection.teleport(
                    origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 35.0F, 0.0F));
            context.waitTicks(10);
            context.takeScreenshot("spike_locator");
            // After 10 seconds: nothing left.
            context.waitTicks(200);
            server.runOnServer(s -> player(s).connection.teleport(
                    origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 20.0F));
            context.waitTicks(10);
            context.takeScreenshot("spike_after");
        }
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }
}
