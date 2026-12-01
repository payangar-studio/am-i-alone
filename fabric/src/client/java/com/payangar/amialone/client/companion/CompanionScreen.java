package com.payangar.amialone.client.companion;

import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.CompanionMenu.Panel;
import com.payangar.amialone.companion.CompanionMenu.Tab;
import com.payangar.amialone.companion.CompanionOwner;
import com.payangar.amialone.companion.Companions;
import com.payangar.amialone.vendor.gui.Draw;
import com.payangar.amialone.vendor.gui.Theme;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A companion's screen, for its owner or an operator with the debug stick: its armor and designated
 * weapons in slots, its home (Companion tab) or the debug options (Debug tab) under its bars, and,
 * on the Companion tab only, a drawer with its storage (Inventory) and its attributes (Attributes).
 *
 * <p>The home line shows a house and its bed's distance, or the dimension it is in, or, the house
 * dimmed, "No home", and its coordinates in a tooltip; "Show in world" ends the line, a compass pointing at the bed, active
 * while the bed's chunk is loaded on this client. It closes the screen, makes the bed glow here
 * ({@link HomeGlow}) and asks the server for the waypoint on it, with vanilla's menu button packet.
 *
 * <p>The client's menu opens the storage only once the drawer is fully out on the Inventory panel:
 * until then vanilla neither draws nor reaches its slots. The server is told at the click, as for
 * the tabs.
 */
public class CompanionScreen extends CompanionViewScreen<CompanionMenu> {
    /** The drawer's panel left open when a companion's screen last closed, for the session. */
    private static @Nullable Panel remembered;
    /** The size of a vanilla icon button, as the accessibility and language buttons. */
    private static final int SHOW_SIZE = 20;
    /**
     * The home line's icon: a house in its own colours, as large as an item's icon. The line is a
     * row as high as "Show in world", one pixel under the hearts, the house and the text centred
     * in it.
     */
    private static final Identifier HOUSE = sprite("home");
    private static final int HOUSE_SIZE = 16;
    private static final int ICON_GAP = 3;
    /** The house without a home: dimmed. */
    private static final int NO_HOME_TINT = 0xFF808080;

    private @Nullable ShowHomeButton show;
    /** Where the home line's row was last drawn, from the screen's top: one pixel under the hearts. */
    private int homeRowY;

    public CompanionScreen(CompanionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        show = addRenderableWidget(new ShowHomeButton());
        show.place();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        if (show != null) {
            show.place();
        }
    }

    @Override
    protected List<Component> tabTitles() {
        return menu.tabs().stream()
                .map(tab -> (Component) Component.translatable(KEY + "tab." + tab.name().toLowerCase(Locale.ROOT)))
                .toList();
    }

    @Override
    protected int selectedTab() {
        return menu.tabs().indexOf(menu.tab());
    }

    @Override
    protected void tabClicked(int index) {
        selectTab(menu.tabs().get(index));
    }

    @Override
    protected List<Panel> panels() {
        return List.of(Panel.values());
    }

    /** The drawer belongs to the Companion tab. */
    @Override
    protected boolean drawerAvailable() {
        return menu.tab() == Tab.COMPANION;
    }

    @Override
    protected @Nullable Panel remembered() {
        return remembered;
    }

    @Override
    protected void remember(@Nullable Panel panel) {
        remembered = panel;
    }

    /**
     * Tells the server, which opens or closes the storage at once. Here the storage opens once the
     * drawer is out ({@link #drawerOut}), and closes at once.
     */
    @Override
    protected void drawerChanged(@Nullable Panel panel) {
        int button = panel != null ? panel.button() : CompanionMenu.CLOSE_DRAWER_BUTTON;
        if (panel != Panel.INVENTORY) {
            menu.clickMenuButton(minecraft.player, button);
        }
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void drawerOut(Panel panel) {
        if (panel == Panel.INVENTORY && !menu.storageOpen()) {
            menu.clickMenuButton(minecraft.player, CompanionMenu.OPEN_STORAGE_BUTTON);
        }
    }

    @Override
    protected boolean inDrawer(Slot slot) {
        return slot.index >= CompanionMenu.STORAGE_START && slot.index < CompanionMenu.PLAYER_START;
    }

    /**
     * Opens {@code tab} here and tells the server, with vanilla's menu button packet. The menu
     * stays: the item on the cursor and the view do not move. Leaving the Companion tab closes the
     * drawer, on both sides.
     */
    public void selectTab(Tab tab) {
        if (tab != menu.tab() && menu.clickMenuButton(minecraft.player, tab.ordinal())) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, tab.ordinal());
            if (tab != Tab.COMPANION) {
                dropDrawer();
            }
        }
    }

    /**
     * On the Companion tab, its home; on the Debug tab, its owner and its opinion of the player
     * looking at it.
     */
    @Override
    protected void extractLines(GuiGraphicsExtractor graphics, int x, int y) {
        homeRowY = y - OWNER_GAP + 1 - topPos;
        if (menu.tab() == Tab.DEBUG) {
            Draw.text(graphics, font, owner(), x, y, INFO_WIDTH, Theme.TEXT);
            Component opinion = Component.translatable(KEY + "debug.opinion", menu.opinion());
            Draw.text(graphics, font, opinion, x, y + font.lineHeight + 2, INFO_WIDTH, Theme.TEXT);
            return;
        }
        HomeInfo.Home home = menu.home().orElse(null);
        int rowY = topPos + homeRowY;
        graphics.blitSprite(
                RenderPipelines.GUI_TEXTURED, HOUSE, x, rowY + (SHOW_SIZE - HOUSE_SIZE) / 2, HOUSE_SIZE, HOUSE_SIZE, houseTint(home));
        // The text stops short of "Show in world", at the line's end; a long dimension's name ends
        // with an ellipsis.
        int textX = x + HOUSE_SIZE + ICON_GAP;
        int end = x + INFO_WIDTH - SHOW_SIZE - ICON_GAP;
        int textY = rowY + (SHOW_SIZE - (font.lineHeight - 1)) / 2;
        Draw.text(graphics, font, homeText(home), textX, textY, end - textX, home == null ? Theme.TEXT_DIM : Theme.TEXT);
    }

    /** The house's tint: none, in its own colours; dimmed without a home. */
    private static int houseTint(HomeInfo.@Nullable Home home) {
        return home == null ? NO_HOME_TINT : 0xFFFFFFFF;
    }

    /** The home line's text: where the bed is, or "No home". */
    private Component homeText(HomeInfo.@Nullable Home home) {
        return home == null ? Component.translatable(KEY + "home.none") : where(home);
    }

    /**
     * Where the bed is from the player: its distance in blocks, from the bed's head, or the name
     * of its dimension when it is in another.
     */
    private Component where(HomeInfo.Home home) {
        if (home.bed().dimension() != minecraft.level.dimension()) {
            return dimensionName(home.bed().dimension());
        }
        int distance = Mth.floor(Math.sqrt(minecraft.player.distanceToSqr(Vec3.atCenterOf(home.bed().pos()))));
        return Component.translatable(KEY + (distance == 1 ? "home.distance.one" : "home.distance"), distance);
    }

    /** A dimension's name: a translation of the mod for vanilla's, its identifier for any other. */
    private static Component dimensionName(ResourceKey<Level> dimension) {
        Identifier id = dimension.identifier();
        return Component.translatableWithFallback(
                KEY + "home.dimension." + id.getNamespace() + "." + id.getPath(), id.toString());
    }

    /** The home line's text as it reads, for the tests. */
    public String homeLine() {
        return homeText(menu.home().orElse(null)).getString();
    }

    /** The home line's icon's tint, for the tests. */
    public int homeIconTint() {
        return houseTint(menu.home().orElse(null));
    }

    /** The home line's row, from the screen's top: its top and its bottom, past its last pixel, for the tests. */
    public int homeRowTop() {
        return homeRowY;
    }

    public int homeRowBottom() {
        return homeRowY + SHOW_SIZE;
    }

    /** The room the home line's text has before "Show in world", in pixels, for the tests. */
    public static int homeTextRoom() {
        return INFO_WIDTH - SHOW_SIZE - 2 * ICON_GAP - HOUSE_SIZE;
    }

    /**
     * The home line's tooltip, over the line, short of "Show in world": its title, then the bed's
     * coordinates as F3 writes a block position, then its dimension.
     */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        HomeInfo.Home home = menu.home().orElse(null);
        if (home == null
                || hoveredSlot != null
                || !menu.getCarried().isEmpty()
                || menu.tab() != Tab.COMPANION
                || coveredUpTo(INFO_X + INFO_WIDTH)) {
            return;
        }
        int left = leftPos + INFO_X;
        int top = topPos + homeRowY;
        if (mouseX >= left && mouseX < left + INFO_WIDTH - SHOW_SIZE && mouseY >= top && mouseY < top + SHOW_SIZE) {
            BlockPos pos = home.bed().pos();
            graphics.setComponentTooltipForNextFrame(
                    font,
                    List.of(
                            Component.translatable(KEY + "home"),
                            Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ())
                                    .withStyle(ChatFormatting.GRAY),
                            dimensionName(home.bed().dimension()).copy().withStyle(ChatFormatting.GRAY)),
                    mouseX,
                    mouseY);
        }
    }

    /**
     * Why "Show in world" is greyed out: no home, a bed in another dimension, or one whose chunk
     * this client has not loaded; none when it is active.
     */
    private Optional<Component> cannotShow() {
        HomeInfo.Home home = menu.home().orElse(null);
        if (home == null) {
            return Optional.of(Component.translatable(KEY + "home.show.none"));
        }
        if (home.bed().dimension() != minecraft.level.dimension()) {
            return Optional.of(Component.translatable(KEY + "home.show.other_dimension"));
        }
        if (!minecraft.level.isLoaded(home.bed().pos())) {
            return Optional.of(Component.translatable(KEY + "home.show.too_far"));
        }
        return Optional.empty();
    }

    /** Whether "Show in world" is shown and active. */
    public boolean showActive() {
        return show != null && show.visible && show.active;
    }

    /**
     * Shows the bed in the world: asks the server for the waypoint, with vanilla's menu button
     * packet while the menu is still open, closes the screen, and makes the bed glow here. Nothing
     * while the button is greyed out.
     */
    public void pressShowHome() {
        HomeInfo.Home home = menu.home().orElse(null);
        if (home == null || cannotShow().isPresent()) {
            return;
        }
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CompanionMenu.SHOW_HOME_BUTTON);
        onClose();
        HomeGlow.INSTANCE.show(minecraft, home.bed().pos(), menu.companion());
    }

    /** Its owner's name, as they were called when they recruited it; none before. */
    private Component owner() {
        CompanionOwner owner = menu.companion().getAttached(Companions.OWNER);
        Component name = owner != null ? Component.literal(owner.name()) : Component.translatable(KEY + "owner.none");
        return Component.translatable(KEY + "owner", name);
    }

    /**
     * "Show in world", a vanilla button at the home line's end showing a compass whose needle
     * points at the bed, live, as one in the hand does; without a home, or with the bed in another
     * dimension, the needle spins. The compass is built here and never reaches the server; its
     * tracker would give it the glint, which a plain compass has not.
     */
    private final class ShowHomeButton extends AbstractButton {
        private Optional<GlobalPos> target = Optional.empty();
        private ItemStack compass = compass(target);
        /** The tooltip last set: why it is greyed out, or its name. */
        private @Nullable Component shownTooltip;

        ShowHomeButton() {
            super(0, 0, SHOW_SIZE, SHOW_SIZE, Component.translatable(KEY + "home.show"));
            active = false;
        }

        private static ItemStack compass(Optional<GlobalPos> target) {
            ItemStack stack = new ItemStack(Items.COMPASS);
            stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(target, false));
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
            return stack;
        }

        /** The compass drawn: its target the bed's head, none without a home. */
        ItemStack compass() {
            return compass;
        }

        /**
         * Follows the screen, which moves as the drawer slides, and the home line under the
         * hearts; on the Companion tab only, and hidden while the drawer covers it.
         */
        void place() {
            setPosition(leftPos + INFO_X + INFO_WIDTH - SHOW_SIZE, topPos + homeRowY);
            visible = menu.tab() == Tab.COMPANION && !coveredUpTo(INFO_X + INFO_WIDTH);
            Optional<GlobalPos> now = menu.home().map(HomeInfo.Home::bed);
            if (!now.equals(target)) {
                target = now;
                compass = compass(now);
            }
            Optional<Component> reason = cannotShow();
            active = reason.isEmpty();
            Component tooltip = reason.orElse(getMessage());
            if (!tooltip.equals(shownTooltip)) {
                shownTooltip = tooltip;
                // Without narration when it is its name: the message narrates it already.
                setTooltip(Tooltip.create(tooltip, reason.isPresent() ? tooltip : null));
            }
        }

        @Override
        public void onPress(InputWithModifiers input) {
            pressShowHome();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            extractDefaultSprite(graphics);
            graphics.item(compass, getX() + (width - 16) / 2, getY() + (height - 16) / 2);
        }

        /** No tooltip over an item on the cursor, as over the slots. */
        @Override
        protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            if (menu.getCarried().isEmpty()) {
                super.extractTooltipForNextRenderPass(graphics, mouseX, mouseY);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** The compass "Show in world" draws, for the tests. */
    public ItemStack showCompass() {
        return show != null ? show.compass() : ItemStack.EMPTY;
    }
}
