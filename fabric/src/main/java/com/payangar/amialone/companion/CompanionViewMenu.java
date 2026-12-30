package com.payangar.amialone.companion;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/**
 * What the screens that show a companion share, on both sides: the companion, and the player's
 * inventory under it.
 */
public abstract class CompanionViewMenu extends AbstractContainerMenu {
    private final LivingEntity companion;
    /** On the server, the player who opened the screen; none on the client. */
    private final @Nullable ServerPlayer viewer;

    protected CompanionViewMenu(MenuType<?> type, int containerId, Inventory playerInventory, LivingEntity companion) {
        super(type, containerId);
        this.companion = companion;
        this.viewer = playerInventory.player instanceof ServerPlayer player ? player : null;
    }

    /** The companion of an opened screen, on the client, from its entity id. */
    protected static LivingEntity find(Player player, int id) {
        if (player.level().getEntity(id) instanceof LivingEntity entity) {
            return entity;
        }
        throw new IllegalStateException("The companion " + id + " of an opened screen is not on the client");
    }

    /**
     * The player's inventory as vanilla lays it out, its first row's first item at {@code x, y}: its
     * three rows, then its hotbar.
     */
    protected void addPlayerInventory(Inventory playerInventory, int x, int y) {
        for (int i = 9; i < 36; i++) {
            addSlot(new Slot(playerInventory, i, x + i % 9 * 18, y + (i / 9 - 1) * 18));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(playerInventory, i, x + i * 18, y + 58));
        }
    }

    public LivingEntity companion() {
        return companion;
    }

    /** On the server, the player who opened the screen; none on the client. */
    protected @Nullable ServerPlayer viewer() {
        return viewer;
    }

    /** Whether the companion is alive and within reach of {@code player}, as a horse's inventory. */
    protected boolean companionInReach(Player player) {
        return companion.isAlive() && player.isWithinEntityInteractionRange(companion, 4.0);
    }
}
