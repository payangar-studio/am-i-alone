package com.payangar.amialone.client.behaviour;

import com.payangar.amialone.behaviour.BedOwnerInfo;
import com.payangar.amialone.behaviour.BedOwnerRequest;
import com.payangar.amialone.behaviour.Beds;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * Whose bed the player aims at, in a tooltip drawn as vanilla draws an item's, near the middle of
 * the screen. The client does not know a bed's owner: it asks the server ({@link BedOwnerRequest})
 * when its crosshair lands on a bed, either half, then every second while it stays, and shows the
 * last answer ({@link BedOwnerInfo}) for that bed. A free bed, or one whose owner the server did not
 * find, shows nothing; so does a server without the mod, which is never asked.
 *
 * <p>A HUD element after the crosshair: vanilla's deferred tooltips are only drawn by a screen. It
 * draws nothing while a screen is open, nor with the HUD hidden.
 */
public final class BedTooltip implements HudElement {
    /** The client's only one, which its entrypoint registers. */
    public static final BedTooltip INSTANCE = new BedTooltip();

    /** The crosshair staying on a bed asks again this often, in ticks, so a change shows within a second. */
    static final int REQUEST_INTERVAL = 20;
    /**
     * A newly aimed bed is asked about once this many ticks passed since the last request, whatever
     * its bed: the server drops a request within {@link Beds#ANSWER_INTERVAL} ticks of its last
     * answer. Two ticks more, as the requests may reach it closer together than they left.
     */
    static final int REQUEST_SPACING = Beds.ANSWER_INTERVAL + 2;
    private static final Component HEADER =
            Component.translatable("hud.am_i_alone.bed.assigned").withStyle(ChatFormatting.GRAY);

    /** The head of the bed under the crosshair; none when it is on no bed. */
    private @Nullable BlockPos aimed;
    /** Whether {@link #aimed} was asked about already. */
    private boolean asked;
    /** Ticks since the last request, for any bed. */
    private int ticksSinceRequest = REQUEST_INTERVAL;
    /** The owner's line of the last answer for {@link #aimed}; none for a free bed or before any answer. */
    private @Nullable BedOwnerLine owner;

    private BedTooltip() {}

    /** At the end of each client tick: follows the crosshair, and asks about the bed it is on. */
    public void tick(Minecraft minecraft) {
        ticksSinceRequest = Math.min(ticksSinceRequest + 1, REQUEST_INTERVAL);
        BlockPos head = minecraft.level != null && minecraft.player != null ? aimedBed(minecraft) : null;
        if (head == null) {
            aimed = null;
            owner = null;
            return;
        }
        if (!head.equals(aimed)) {
            aimed = head;
            owner = null;
            asked = false;
        }
        int wait = asked ? REQUEST_INTERVAL : REQUEST_SPACING;
        if (ticksSinceRequest >= wait && ClientPlayNetworking.canSend(BedOwnerRequest.TYPE)) {
            ClientPlayNetworking.send(new BedOwnerRequest(head));
            ticksSinceRequest = 0;
            asked = true;
        }
    }

    /** The server's answer: kept while the crosshair is still on that bed. */
    public void receive(Minecraft minecraft, BedOwnerInfo info) {
        if (minecraft.level != null && info.head().equals(aimed)) {
            owner = info.owner().map(found -> BedOwnerLine.of(found, minecraft.level.registryAccess())).orElse(null);
        }
    }

    /** The name the tooltip shows now, if it shows. */
    public Optional<Component> shownOwner() {
        return Optional.ofNullable(owner).map(BedOwnerLine::name);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        BedOwnerLine line = owner;
        if (line == null || minecraft.gui.screen() != null || minecraft.gui.hud.isHidden()) {
            return;
        }
        List<ClientTooltipComponent> lines = List.of(ClientTooltipComponent.create(HEADER.getVisualOrderText()), line);
        graphics.tooltip(
                minecraft.font,
                lines,
                graphics.guiWidth() / 2,
                graphics.guiHeight() / 2,
                DefaultTooltipPositioner.INSTANCE,
                null,
                true);
    }

    /** The head of the bed under the crosshair, which the crosshair reaches only within reach. */
    private static @Nullable BlockPos aimedBed(Minecraft minecraft) {
        HitResult hit = minecraft.hitResult;
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return Beds.head(minecraft.level, block.getBlockPos()).orElse(null);
    }
}
