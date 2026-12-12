package com.payangar.amialone.companion;

import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.behaviour.HomeWaypoints;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ArmorSlot;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ticks.ContainerSingleItem;
import org.jspecify.annotations.Nullable;

/**
 * The companion's screen, on both sides: its armor, its designated weapons, its storage,
 * and the inventory of the player who opened it, behind tabs. The client builds it from the
 * companion's entity id and an empty container, which the server's menu sync fills.
 *
 * <p>The client tells the server the open tab with vanilla's menu button packet ({@link
 * #clickMenuButton}). The storage is open on the {@link Tab#INVENTORY} tab only, the armor and the
 * designated weapons on the others only: a closed slot takes and gives nothing, whatever a client
 * sends.
 *
 * <p>While it is open, the server sends the client the companion's home ({@link HomeInfo}) at the
 * opening and whenever it changes; the client's "Show in world" asks the server for the waypoint
 * on it ({@link #SHOW_HOME_BUTTON}).
 *
 */
public class CompanionMenu extends CompanionViewMenu {
    public static final int ARMOR_START = 0;
    public static final int WEAPONS_START = 4;
    public static final int STORAGE_START = 6;
    public static final int PLAYER_START = STORAGE_START + CompanionInventory.STORAGE_SIZE;
    public static final int PLAYER_END = PLAYER_START + 36;

    /** The menu button of "Show in world": the waypoint on the companion's bed ({@link HomeWaypoints}). */
    public static final int SHOW_HOME_BUTTON = 13;

    /**
     * Where the slots' items are, in pixels from the window's top left corner, as the screen's
     * textures draw their boxes, an item 1 pixel inside its box. On the Info and Debug tabs, the
     * armor left of the companion's view, the designated weapons right of it, on its two lower
     * rows; on the Inventory tab, the storage in their place, four rows of nine. The player's
     * inventory under them, on every tab.
     */
    public static final int ARMOR_X = 8;
    public static final int WEAPONS_X = 77;
    public static final int COMPANION_Y = 8;
    public static final int WEAPONS_Y = COMPANION_Y + 2 * 18;
    public static final int STORAGE_X = 36;
    public static final int STORAGE_COLUMNS = 9;
    public static final int PLAYER_X = 36;
    public static final int PLAYER_Y = 88;

    static final List<EquipmentSlot> ARMOR =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    public static final List<Identifier> ARMOR_ICONS = List.of(
            InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS);
    public static final Identifier PRIMARY_WEAPON_ICON = Identifier.withDefaultNamespace("container/slot/sword");

    /** The tabs, in their order; the ordinal is the menu button that opens one. */
    public enum Tab {
        /** Its armor, its weapons, its name, its bars and its home. */
        INFO,
        /** Its storage. */
        INVENTORY,
        /** As Info, its owner and its opinion in place of its home; only in a screen the server opened with the debug stick. */
        DEBUG
    }

    /**
     * What the server sends the client when it opens the screen: the companion's entity id, and
     * whether it opened the screen with the debug stick, which gives it the {@link Tab#DEBUG} tab.
     */
    public record Opening(int companionId, boolean debug) {
        public static final StreamCodec<ByteBuf, Opening> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Opening::companionId, ByteBufCodecs.BOOL, Opening::debug, Opening::new);
    }

    private final boolean debug;
    /** On the Debug tab, the companion's opinion of the player who opened it, synced each tick. */
    private final DataSlot opinion = DataSlot.standalone();
    private Tab tab = Tab.INFO;
    /** On the server, the home last sent; on the client, the one last received. */
    private Optional<HomeInfo.Home> home = Optional.empty();
    private boolean homeSent;

    /** The server's menu, over the companion itself; {@code debug} when opened with the debug stick. */
    public CompanionMenu(int containerId, Inventory playerInventory, Companion companion, boolean debug) {
        this(containerId, playerInventory, companion, companion.inventory(), debug);
    }

    /** The client's menu, built from what the server sent. */
    public CompanionMenu(int containerId, Inventory playerInventory, Opening opening) {
        this(
                containerId,
                playerInventory,
                find(playerInventory.player, opening.companionId()),
                new CompanionInventory(),
                opening.debug());
    }

    private CompanionMenu(
            int containerId,
            Inventory playerInventory,
            LivingEntity companion,
            Container inventory,
            boolean debug) {
        super(Companions.MENU, containerId, playerInventory, companion);
        this.debug = debug;
        for (int i = 0; i < ARMOR.size(); i++) {
            EquipmentSlot slot = ARMOR.get(i);
            addSlot(new ArmorSlot(equipment(companion, slot), companion, slot, 0, ARMOR_X, COMPANION_Y + i * 18, ARMOR_ICONS.get(i)) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return equipmentOpen() && super.mayPlace(stack);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return equipmentOpen() && super.mayPickup(player);
                }

                @Override
                public boolean isActive() {
                    return equipmentOpen();
                }
            });
        }
        addSlot(new WeaponSlot(inventory, CompanionInventory.PRIMARY_WEAPON, WEAPONS_X, WEAPONS_Y, PRIMARY_WEAPON_ICON));
        addSlot(new WeaponSlot(
                inventory,
                CompanionInventory.SECONDARY_WEAPON,
                WEAPONS_X,
                WEAPONS_Y + 18,
                InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD));
        for (int i = 0; i < CompanionInventory.STORAGE_SIZE; i++) {
            addSlot(new StorageSlot(inventory, i, STORAGE_X + i % STORAGE_COLUMNS * 18, COMPANION_Y + i / STORAGE_COLUMNS * 18));
        }
        addPlayerInventory(playerInventory, PLAYER_X, PLAYER_Y, true);
        if (debug) {
            addDataSlot(opinion);
        }
    }

    /**
     * Opens the companion's screen for {@code player}, with its {@link Tab#DEBUG} tab when {@code
     * debug}: the caller decides it, the debug stick in an operator's hand.
     */
    public static void open(ServerPlayer player, Companion companion, boolean debug) {
        player.openMenu(new ExtendedMenuProvider<Opening>() {
            @Override
            public Opening getScreenOpeningData(ServerPlayer target) {
                return new Opening(companion.getId(), debug);
            }

            @Override
            public Component getDisplayName() {
                return companion.getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player opener) {
                return new CompanionMenu(containerId, inventory, companion, debug);
            }
        });
    }

    /** One equipment slot of {@code entity} as a container, for vanilla's {@link ArmorSlot}. */
    private static Container equipment(LivingEntity entity, EquipmentSlot slot) {
        return new ContainerSingleItem() {
            @Override
            public ItemStack getTheItem() {
                return entity.getItemBySlot(slot);
            }

            @Override
            public void setTheItem(ItemStack stack) {
                entity.setItemSlot(slot, stack);
            }

            @Override
            public void setChanged() {}

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
    }

    /**
     * The companion's opinion of the player who opened the screen, for the Debug tab: on the
     * client, as the server last synced it; 0 without the debug stick.
     */
    public int opinion() {
        return opinion.get();
    }

    /**
     * Before vanilla's sync, the opinion the Debug tab shows, which changes as the companion hears or
     * is healed; after it, the companion's home if it changed.
     */
    @Override
    public void broadcastChanges() {
        if (debug && viewer() != null && companion() instanceof Companion companion) {
            opinion.set(companion.opinionOf(viewer()));
        }
        super.broadcastChanges();
        sendHome();
    }

    /**
     * Sends the viewer the companion's home, unless it is the one it already has. Without a check of
     * the client's channels: the mod is required on both sides, and the side check refuses a client
     * without it.
     */
    private void sendHome() {
        if (viewer() == null || !(companion() instanceof Companion companion)) {
            return;
        }
        Optional<HomeInfo.Home> now = HomeInfo.of(companion);
        if (homeSent && now.equals(home)) {
            return;
        }
        home = now;
        homeSent = true;
        ServerPlayNetworking.send(viewer(), new HomeInfo(containerId, now));
    }

    /** The companion's home: on the client, as the server last sent it; none until the first message. */
    public Optional<HomeInfo.Home> home() {
        return home;
    }

    /** The client's side: takes the home the server sent for this menu. */
    public void receive(HomeInfo message) {
        if (message.containerId() == containerId) {
            home = message.home();
        }
    }

    /** Whether the server opened it with the debug stick, which gives it the {@link Tab#DEBUG} tab. */
    public boolean debug() {
        return debug;
    }

    /** The tabs this screen has, in their order. */
    public List<Tab> tabs() {
        return debug ? List.of(Tab.values()) : List.of(Tab.INFO, Tab.INVENTORY);
    }

    public Tab tab() {
        return tab;
    }

    /** Whether the storage is open, on the {@link Tab#INVENTORY} tab: only then does it take and give items. */
    public boolean storageOpen() {
        return tab == Tab.INVENTORY;
    }

    /**
     * Whether the armor and the designated weapons are open, on any tab but {@link Tab#INVENTORY}:
     * only then do they take and give items.
     */
    public boolean equipmentOpen() {
        return tab != Tab.INVENTORY;
    }

    /**
     * The client's choice: opens the tab whose ordinal is {@code id}, if this screen has it. On the
     * server, {@link #SHOW_HOME_BUTTON} shows the player the waypoint on the companion's bed.
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == SHOW_HOME_BUTTON) {
            return player instanceof ServerPlayer server
                    && companion() instanceof Companion companion
                    && HomeWaypoints.show(server, companion);
        }
        if (id < 0 || id >= Tab.values().length || !tabs().contains(Tab.values()[id])) {
            return false;
        }
        tab = Tab.values()[id];
        return true;
    }

    /**
     * Valid while the companion is alive and within reach, as a horse's inventory, and, unless
     * opened with the debug stick, while the player is its owner.
     */
    @Override
    public boolean stillValid(Player player) {
        return companionInReach(player) && (debug || Companion.isOwner(companion(), player));
    }

    /**
     * Shift-click: from the player, on the Inventory tab, to the storage; on the others, armor to
     * its slot, a weapon or a shield to a free designated weapon slot. From the companion, back to
     * the player.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack moved = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveToCompanion(stack)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, moved);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == moved.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return moved;
    }

    private boolean moveToCompanion(ItemStack stack) {
        // Checked here: moveItemStackTo merges into a matching stack without asking the slot.
        if (storageOpen()) {
            return moveItemStackTo(stack, STORAGE_START, PLAYER_START, false);
        }
        int armor = ARMOR.indexOf(companion().getEquipmentSlotForItem(stack));
        if (armor >= 0 && moveItemStackTo(stack, ARMOR_START + armor, ARMOR_START + armor + 1, false)) {
            return true;
        }
        return stack.is(CompanionInventory.WEAPONS) && moveItemStackTo(stack, WEAPONS_START, STORAGE_START, false);
    }

    /**
     * A storage slot, open while the storage is open only. Otherwise it is hidden on the client and
     * takes and gives nothing; double-click gathering asks {@link #mayPickup} too.
     */
    private class StorageSlot extends Slot {
        StorageSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return storageOpen();
        }

        @Override
        public boolean mayPickup(Player player) {
            return storageOpen();
        }

        @Override
        public boolean isActive() {
            return storageOpen();
        }
    }

    /**
     * A designated weapon slot: one item of {@link CompanionInventory#WEAPONS}, open while the
     * equipment is open only, as the storage's.
     */
    private class WeaponSlot extends Slot {
        private final Identifier emptyIcon;

        WeaponSlot(Container container, int slot, int x, int y, Identifier emptyIcon) {
            super(container, slot, x, y);
            this.emptyIcon = emptyIcon;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return equipmentOpen() && container.canPlaceItem(getContainerSlot(), stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return equipmentOpen();
        }

        @Override
        public boolean isActive() {
            return equipmentOpen();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public @Nullable Identifier getNoItemIcon() {
            return emptyIcon;
        }
    }
}
