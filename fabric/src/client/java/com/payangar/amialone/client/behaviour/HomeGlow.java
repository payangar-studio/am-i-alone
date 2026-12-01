package com.payangar.amialone.client.behaviour;

import com.mojang.blaze3d.vertex.PoseStack;
import com.payangar.amialone.behaviour.Beds;
import com.payangar.amialone.behaviour.HomeWaypoints;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A bed shown in the world from the companion's screen, for the player who pressed "Show in
 * world" only: the lodestone compass's lock sound at the companion, then both halves glowing in white
 * through walls, as a glowing entity's outline, for {@link HomeWaypoints#TICKS} ticks. It ends
 * earlier once the block is no longer a bed or the player leaves the dimension.
 *
 * <p>Each half is submitted as outline only, which vanilla's outline post-effect draws with no
 * depth: no mixin.
 */
public final class HomeGlow {
    public static final HomeGlow INSTANCE = new HomeGlow();
    /** The outline's colour, as an entity's with no team. */
    private static final int COLOUR = 0xFFFFFFFF;
    /** Full brightness, as the outline does not depend on light. */
    private static final int LIGHT = 0xF000F0;

    private final BlockModelRenderState model = new BlockModelRenderState();
    private @Nullable BlockModelResolver resolver;
    /** The bed's head while it glows; none otherwise. */
    private @Nullable BlockPos head;
    private @Nullable ResourceKey<Level> dimension;
    /** The level's game time the glow ends at. */
    private long until;

    private HomeGlow() {}

    /**
     * Shows the bed at {@code pos}, either half, in the client's level, the sound played at {@code
     * companion}, whose screen showed it; nothing when it holds no bed.
     */
    public void show(Minecraft client, BlockPos pos, Entity companion) {
        ClientLevel level = client.level;
        if (level == null) {
            return;
        }
        Optional<BlockPos> bed = Beds.head(level, pos);
        if (bed.isEmpty()) {
            return;
        }
        head = bed.get();
        dimension = level.dimension();
        until = level.getGameTime() + HomeWaypoints.TICKS;
        level.playLocalSound(
                companion.getX(),
                companion.getY(),
                companion.getZ(),
                SoundEvents.LODESTONE_COMPASS_LOCK,
                SoundSource.PLAYERS,
                1.0F,
                1.0F,
                false);
    }

    /** The head of the bed glowing now, if any. */
    public Optional<BlockPos> shown() {
        return Optional.ofNullable(head);
    }

    /** Ends the glow once its time is up, the player left the dimension, or the bed is gone. */
    public void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (head != null
                && (level == null
                        || level.dimension() != dimension
                        || level.getGameTime() >= until
                        || !(level.getBlockState(head).getBlock() instanceof AbstractBedBlock))) {
            head = null;
        }
    }

    /** Submits both halves of the glowing bed as outline only, translated by the camera as vanilla does. */
    public void submit(LevelRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (head == null || level == null) {
            return;
        }
        BlockState headState = level.getBlockState(head);
        if (!(headState.getBlock() instanceof AbstractBedBlock)) {
            return;
        }
        if (resolver == null) {
            resolver = new BlockModelResolver(client.getModelManager());
        }
        BlockPos foot = head.relative(AbstractBedBlock.getConnectedDirection(headState));
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        for (BlockPos pos : new BlockPos[] {head, foot}) {
            resolver.update(model, level.getBlockState(pos), BlockDisplayContext.create());
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            model.submitOnlyOutline(pose, context.submitNodeCollector(), LIGHT, OverlayTexture.NO_OVERLAY, COLOUR);
            pose.popPose();
        }
    }
}
