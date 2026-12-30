package com.payangar.amialone.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// FIXME: fake. Throwaway spike: /showbed makes the aimed bed glow for 10 seconds and asks the server for a waypoint.
public final class HomeGlowSpike {
    private static BlockPos head;
    private static long until;
    private static BlockModelResolver resolver;
    private static final BlockModelRenderState STATE = new BlockModelRenderState();

    private HomeGlowSpike() {}

    /** Shows the bed at {@code pos}, either half: false when it is no bed. */
    public static boolean show(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        BlockState state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock bed)) {
            return false;
        }
        head = state.getValue(AbstractBedBlock.PART) == BedPart.HEAD
                ? pos
                : pos.relative(state.getValue(AbstractBedBlock.FACING));
        until = mc.level.getGameTime() + 200;
        mc.level.playLocalSound(head, SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1.0F, 1.0F, false);
        int color = bed.getColor().getTextureDiffuseColor() & 0xFFFFFF;
        mc.player.connection.sendCommand("spikewaypoint " + head.getX() + " " + head.getY() + " " + head.getZ() + " " + color);
        return true;
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("showbed").executes(c -> {
                    // The closest bed within 32 blocks.
                    Minecraft mc = Minecraft.getInstance();
                    BlockPos closest = null;
                    for (BlockPos pos : BlockPos.withinManhattan(mc.player.blockPosition(), 32)) {
                        if (mc.level.getBlockState(pos).getBlock() instanceof BedBlock) {
                            closest = pos.immutable();
                            break;
                        }
                    }
                    return closest != null && show(closest) ? 1 : 0;
                })));
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            if (head == null || level == null || level.getGameTime() >= until) {
                return;
            }
            BlockState headState = level.getBlockState(head);
            if (!(headState.getBlock() instanceof AbstractBedBlock)) {
                head = null;
                return;
            }
            if (resolver == null) {
                resolver = new BlockModelResolver(mc.getModelManager());
            }
            BlockPos foot = head.relative(AbstractBedBlock.getConnectedDirection(headState));
            Vec3 camera = context.levelState().cameraRenderState.pos;
            PoseStack pose = context.poseStack();
            for (BlockPos pos : new BlockPos[] {head, foot}) {
                resolver.update(STATE, level.getBlockState(pos), BlockDisplayContext.create());
                pose.pushPose();
                pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                STATE.submitOnlyOutline(pose, context.submitNodeCollector(), 0xF000F0, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
                pose.popPose();
            }
        });
    }
}
