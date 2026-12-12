package com.payangar.amialone.client.companion;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.companion.CompanionMenu;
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
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A companion's screen, for its owner or an operator with the debug stick, drawn with the mod's
 * textures in vanilla's style, its tabs under it as the creative inventory's: Info, Inventory, and
 * Debug with the debug stick. The player's inventory is at the bottom on every tab.
 *
 * <p>Info and Debug show the companion in 3D between its armor and its designated weapons, and, in
 * the dark panel at its right, its name, its armor and health bars, then its home (Info) or its
 * owner and its opinion of the player (Debug). The panel scrolls, with the wheel or vanilla's
 * scroller, when its content outgrows it. Inventory shows its storage in their place.
 *
 * <p>The home line shows a house and its bed's distance, or the dimension it is in, or, the house
 * dimmed, "No home", and its coordinates in a tooltip; "Show in world" ends the line, a compass
 * pointing at the bed, active while the bed's chunk is loaded on this client. It closes the screen,
 * makes the bed glow here ({@link HomeGlow}) and asks the server for the waypoint on it, with
 * vanilla's menu button packet.
 */
public class CompanionScreen extends AbstractContainerScreen<CompanionMenu> {
    private static final String KEY = CompanionViewScreen.KEY;
    private static final int WIDTH = 230;
    private static final int HEIGHT = 170;
    private static final Identifier INFO_TEXTURE = texture("companion");
    private static final Identifier INVENTORY_TEXTURE = texture("companion_inventory");

    /** Vanilla's creative tabs, under the window, each overlapping its bottom border. */
    private static final int TAB_WIDTH = 26;
    private static final int TAB_HEIGHT = 32;
    private static final int TAB_PITCH = 27;
    private static final int TAB_OVERLAP = 4;
    private static final Identifier[] TAB_SELECTED = tabSprites("selected");
    private static final Identifier[] TAB_UNSELECTED = tabSprites("unselected");
    /** The tabs' monochrome icons, in the colour of vanilla's labels. */
    private static final int TAB_ICON_COLOUR = 0xFF404040;

    /** The companion's 3D view: the black box of the texture. */
    private static final int VIEW_X0 = 26;
    private static final int VIEW_Y0 = 8;
    private static final int VIEW_X1 = 75;
    private static final int VIEW_Y1 = 78;

    /** The dark panel's inside, between its borders, where its content scrolls. */
    private static final int PANEL_X0 = 100;
    private static final int PANEL_Y0 = 9;
    private static final int PANEL_X1 = 221;
    private static final int PANEL_Y1 = 77;
    /** Around the content, inside the panel. */
    private static final int INSET = 3;
    private static final int CONTENT_X = PANEL_X0 + INSET;
    /** Vanilla's creative scroller, on the panel's right edge, while the content outgrows it. */
    private static final Identifier SCROLLER = Identifier.withDefaultNamespace("container/creative_inventory/scroller");
    private static final int SCROLLER_WIDTH = 12;
    private static final int SCROLLER_HEIGHT = 15;
    private static final int SCROLLER_X = PANEL_X1 - 1 - SCROLLER_WIDTH;
    private static final int SCROLLER_TRACK_Y0 = PANEL_Y0 + 1;
    private static final int SCROLLER_TRACK_Y1 = PANEL_Y1 - 1;
    /** How far a notch of the wheel scrolls: a row of hearts. */
    private static final int SCROLL_STEP = 10;

    /** Under the name, the bars; under the hearts' last row, the tab's lines. */
    private static final int BARS_GAP = 12;
    private static final int LINES_GAP = 1;
    /** The size of a vanilla icon button, as the accessibility and language buttons. */
    private static final int SHOW_SIZE = 20;
    /**
     * The home line's icon: a house in its own colours, as large as an item's icon. The line is a
     * row as high as "Show in world", the house and the text centred in it.
     */
    private static final Identifier HOUSE = CompanionViewScreen.sprite("home");
    private static final int HOUSE_SIZE = 16;
    private static final int ICON_GAP = 3;
    /** The house without a home: dimmed. */
    private static final int NO_HOME_TINT = 0xFF808080;

    /** The tab left open when a companion's screen last closed, for the session. */
    private static @Nullable Tab remembered;

    private final HealthBars bars = new HealthBars();
    private @Nullable ShowHomeButton show;
    /** How far the panel's content is scrolled, in pixels. */
    private int scroll;
    /** The panel's content's height as last drawn: none before the first frame. */
    private int contentHeight;
    /** Whether the scroller is being dragged. */
    private boolean scrolling;
    /** Where the home line's row was last drawn, from the window's top, scrolled. */
    private int homeRowY;

    public CompanionScreen(CompanionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "textures/gui/container/" + name + ".png");
    }

    private static Identifier[] tabSprites(String state) {
        Identifier[] sprites = new Identifier[3];
        for (int i = 0; i < sprites.length; i++) {
            sprites[i] = Identifier.withDefaultNamespace("container/creative_inventory/tab_bottom_" + state + "_" + (i + 1));
        }
        return sprites;
    }

    /**
     * Centred with its tabs, which hang under the window; opens the tab left open last time, if
     * this screen has it.
     */
    @Override
    protected void init() {
        super.init();
        topPos = (height - (imageHeight + TAB_HEIGHT - TAB_OVERLAP)) / 2;
        show = addWidget(new ShowHomeButton());
        if (remembered != null && menu.tabs().contains(remembered)) {
            selectTab(remembered);
        }
    }

    /**
     * Opens {@code tab} here and tells the server, with vanilla's menu button packet. The menu
     * stays: the item on the cursor and the view do not move.
     */
    public void selectTab(Tab tab) {
        remembered = tab;
        if (tab != menu.tab() && menu.clickMenuButton(minecraft.player, tab.ordinal())) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, tab.ordinal());
            scroll = 0;
        }
    }

    /** The index of the tab under the mouse among {@link CompanionMenu#tabs}; -1 for none. */
    private int tabAt(double mouseX, double mouseY) {
        int top = topPos + imageHeight - TAB_OVERLAP;
        if (mouseY < top || mouseY >= top + TAB_HEIGHT) {
            return -1;
        }
        int index = (int) Math.floor((mouseX - leftPos) / TAB_PITCH);
        boolean onTab = mouseX >= leftPos && mouseX - leftPos - index * TAB_PITCH < TAB_WIDTH;
        return onTab && index < menu.tabs().size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int tab = tabAt(event.x(), event.y());
        if (tab >= 0) {
            selectTab(menu.tabs().get(tab));
            return true;
        }
        if (overScroller(event.x(), event.y())) {
            scrolling = true;
            dragScroller(event.y());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrolling) {
            dragScroller(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrolling = false;
        return super.mouseReleased(event);
    }

    /** The wheel scrolls the panel's content when it outgrows the panel. */
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (maxScroll() > 0 && overPanel(x, y)) {
            scrollTo(scroll - (int) Math.round(scrollY * SCROLL_STEP));
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    /** The tabs under the window are part of the screen: a click there throws nothing. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && tabAt(mouseX, mouseY) < 0;
    }

    /** Whether this tab has the dark panel: Info and Debug. */
    private boolean panelShown() {
        return menu.tab() != Tab.INVENTORY;
    }

    private boolean overPanel(double mouseX, double mouseY) {
        return panelShown()
                && within(mouseX, mouseY, leftPos + PANEL_X0, topPos + PANEL_Y0, PANEL_X1 - PANEL_X0, PANEL_Y1 - PANEL_Y0);
    }

    private boolean overScroller(double mouseX, double mouseY) {
        return overPanel(mouseX, mouseY) && maxScroll() > 0 && mouseX >= leftPos + SCROLLER_X;
    }

    private static boolean within(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** How far the content can scroll: none while it fits the panel. */
    private int maxScroll() {
        return Math.max(0, contentHeight + 2 * INSET - (PANEL_Y1 - PANEL_Y0));
    }

    private void scrollTo(int offset) {
        scroll = Mth.clamp(offset, 0, maxScroll());
    }

    /** Puts the scroller's middle under the mouse, as vanilla's creative scroller. */
    private void dragScroller(double mouseY) {
        float track = SCROLLER_TRACK_Y1 - SCROLLER_TRACK_Y0 - SCROLLER_HEIGHT;
        float ratio = (float) (mouseY - topPos - SCROLLER_TRACK_Y0 - SCROLLER_HEIGHT / 2.0F) / track;
        scrollTo(Math.round(Mth.clamp(ratio, 0.0F, 1.0F) * maxScroll()));
    }

    /** The panel's content's width: narrower beside the scroller. */
    private int contentWidth() {
        int right = maxScroll() > 0 ? SCROLLER_X - 2 : PANEL_X1 - INSET;
        return right - CONTENT_X;
    }

    /** The health and armor bars, with their blink state. */
    public HealthBars bars() {
        return bars;
    }

    /**
     * The unselected tabs behind the window, the window in the open tab's texture, then the open
     * tab over its border, as the creative inventory draws them; on Info and Debug, the companion
     * in 3D and the dark panel's content.
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        List<Tab> tabs = menu.tabs();
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i) != menu.tab()) {
                extractTab(graphics, i, false, mouseX, mouseY);
            }
        }
        Identifier texture = panelShown() ? INFO_TEXTURE : INVENTORY_TEXTURE;
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
        extractTab(graphics, tabs.indexOf(menu.tab()), true, mouseX, mouseY);
        if (show != null) {
            show.visible = menu.tab() == Tab.INFO;
        }
        if (!panelShown()) {
            return;
        }
        CompanionViewScreen.extractCompanionFollowsMouse(
                graphics,
                leftPos + VIEW_X0,
                topPos + VIEW_Y0,
                leftPos + VIEW_X1,
                topPos + VIEW_Y1,
                30,
                0.0625F,
                mouseX,
                mouseY,
                menu.companion());
        extractPanel(graphics, mouseX, mouseY, a);
    }

    /** A tab of {@link CompanionMenu#tabs} at {@code index}, its icon in its middle. */
    private void extractTab(GuiGraphicsExtractor graphics, int index, boolean selected, int mouseX, int mouseY) {
        int x = leftPos + index * TAB_PITCH;
        int y = topPos + imageHeight - TAB_OVERLAP;
        if (!selected && within(mouseX, mouseY, x, y, TAB_WIDTH, TAB_HEIGHT)) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        Identifier[] sprites = selected ? TAB_SELECTED : TAB_UNSELECTED;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprites[index], x, y, TAB_WIDTH, TAB_HEIGHT);
        TabIcon icon = TabIcon.of(menu.tabs().get(index));
        graphics.blitSprite(
                RenderPipelines.GUI_TEXTURED,
                icon.sprite(),
                x + (TAB_WIDTH - icon.width()) / 2,
                y + (TAB_HEIGHT - icon.height()) / 2 - 1,
                icon.width(),
                icon.height(),
                TAB_ICON_COLOUR);
    }

    /**
     * The dark panel's content, cut to the panel and scrolled: the name as the heading, with the
     * symbol of its group; its bars; the tab's lines. Then the scroller, while it outgrows the panel.
     */
    private void extractPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        scrollTo(scroll);
        int width = contentWidth();
        int x = leftPos + CONTENT_X;
        int top = topPos + PANEL_Y0 + INSET - scroll;
        graphics.enableScissor(leftPos + PANEL_X0, topPos + PANEL_Y0, leftPos + PANEL_X1, topPos + PANEL_Y1);
        CompanionViewScreen.extractName(graphics, font, title, menu.companion(), x, top, width);
        // The lines follow the hearts, whose rows grow with the health and the absorption.
        int linesY = bars.extract(graphics, menu.companion(), x, top + BARS_GAP, minecraft.gui.hud.getGuiTicks()) + LINES_GAP;
        int bottom;
        if (menu.tab() == Tab.DEBUG) {
            Draw.text(graphics, font, owner(), x, linesY, width, Theme.TEXT);
            Component opinion = Component.translatable(KEY + "debug.opinion", menu.opinion());
            int opinionY = linesY + font.lineHeight + 2;
            Draw.text(graphics, font, opinion, x, opinionY, width, Theme.TEXT);
            bottom = opinionY + font.lineHeight;
        } else {
            extractHome(graphics, x, linesY, width, mouseX, mouseY, a);
            bottom = linesY + SHOW_SIZE;
        }
        graphics.disableScissor();
        contentHeight = bottom - top;
        if (maxScroll() > 0) {
            int track = SCROLLER_TRACK_Y1 - SCROLLER_TRACK_Y0 - SCROLLER_HEIGHT;
            int scrollerY = topPos + SCROLLER_TRACK_Y0 + Math.round(track * (float) scroll / maxScroll());
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER, leftPos + SCROLLER_X, scrollerY, SCROLLER_WIDTH, SCROLLER_HEIGHT);
            if (overScroller(mouseX, mouseY)) {
                graphics.requestCursor(scrolling ? CursorTypes.RESIZE_NS : CursorTypes.POINTING_HAND);
            }
        }
    }

    /**
     * The home line from {@code y}: the house, where the bed is, and "Show in world" at its end,
     * drawn here so that the panel cuts it.
     */
    private void extractHome(GuiGraphicsExtractor graphics, int x, int y, int width, int mouseX, int mouseY, float a) {
        homeRowY = y - topPos;
        HomeInfo.Home home = menu.home().orElse(null);
        graphics.blitSprite(
                RenderPipelines.GUI_TEXTURED, HOUSE, x, y + (SHOW_SIZE - HOUSE_SIZE) / 2, HOUSE_SIZE, HOUSE_SIZE, houseTint(home));
        // The text stops short of "Show in world", at the line's end; a long dimension's name ends
        // with an ellipsis.
        int textX = x + HOUSE_SIZE + ICON_GAP;
        int end = x + width - SHOW_SIZE - ICON_GAP;
        int textY = y + (SHOW_SIZE - (font.lineHeight - 1)) / 2;
        Draw.text(graphics, font, homeText(home), textX, textY, end - textX, home == null ? Theme.TEXT_DIM : Theme.TEXT);
        if (show != null) {
            show.place(x + width - SHOW_SIZE, y);
            show.extractRenderState(graphics, mouseX, mouseY, a);
        }
    }

    /** No labels: the textures leave no room for them, as the creative inventory. */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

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

    /** The home line's row, from the window's top, scrolled: its top and its bottom, past its last pixel, for the tests. */
    public int homeRowTop() {
        return homeRowY;
    }

    public int homeRowBottom() {
        return homeRowY + SHOW_SIZE;
    }

    /** The dark panel's inside, from the window's top: its top and its bottom, past its last pixel, for the tests. */
    public static int panelTop() {
        return PANEL_Y0;
    }

    public static int panelBottom() {
        return PANEL_Y1;
    }

    /** Whether the panel's content outgrows it, and scrolls, for the tests. */
    public boolean scrollable() {
        return maxScroll() > 0;
    }

    /** The middle of {@code tab}, on the screen, for the tests. */
    public ScreenPosition tabCentre(Tab tab) {
        int index = menu.tabs().indexOf(tab);
        return new ScreenPosition(
                leftPos + index * TAB_PITCH + TAB_WIDTH / 2, topPos + imageHeight - TAB_OVERLAP + TAB_HEIGHT / 2);
    }

    /** The middle of the dark panel, on the screen, for the tests. */
    public ScreenPosition panelCentre() {
        return new ScreenPosition(leftPos + (PANEL_X0 + PANEL_X1) / 2, topPos + (PANEL_Y0 + PANEL_Y1) / 2);
    }

    /** The room the home line's text has before "Show in world", beside the scroller, in pixels, for the tests. */
    public static int homeTextRoom() {
        return SCROLLER_X - 2 - CONTENT_X - SHOW_SIZE - 2 * ICON_GAP - HOUSE_SIZE;
    }

    /**
     * The home line's tooltip, over the line's visible part, short of "Show in world": its title,
     * then the bed's coordinates as F3 writes a block position, then its dimension.
     */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        HomeInfo.Home home = menu.home().orElse(null);
        if (home == null
                || hoveredSlot != null
                || !menu.getCarried().isEmpty()
                || menu.tab() != Tab.INFO
                || !overPanel(mouseX, mouseY)) {
            return;
        }
        int left = leftPos + CONTENT_X;
        int top = topPos + homeRowY;
        if (within(mouseX, mouseY, left, top, contentWidth() - SHOW_SIZE, SHOW_SIZE)) {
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

    /** A tab's icon: a monochrome sprite of the mod, and its size. */
    private record TabIcon(Identifier sprite, int width, int height) {
        private static final TabIcon INFO = new TabIcon(CompanionViewScreen.sprite("info"), 16, 16);
        private static final TabIcon INVENTORY = new TabIcon(CompanionViewScreen.sprite("chest"), 11, 10);
        private static final TabIcon DEBUG = new TabIcon(CompanionViewScreen.sprite("debug"), 16, 16);

        static TabIcon of(Tab tab) {
            return switch (tab) {
                case INFO -> INFO;
                case INVENTORY -> INVENTORY;
                case DEBUG -> DEBUG;
            };
        }
    }

    /** A tab's name, as its tooltip, for the tests too. */
    public static Component tabName(Tab tab) {
        return Component.translatable(KEY + "tab." + tab.name().toLowerCase(Locale.ROOT));
    }

    /** The hovered tab's name as its tooltip, as the creative inventory's. */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0 && menu.getCarried().isEmpty()) {
            graphics.setTooltipForNextFrame(font, tabName(menu.tabs().get(tab)), mouseX, mouseY);
        }
    }

    /**
     * "Show in world", a vanilla button at the home line's end showing a compass whose needle
     * points at the bed, live, as one in the hand does; without a home, or with the bed in another
     * dimension, the needle spins. The compass is built here and never reaches the server; its
     * tracker would give it the glint, which a plain compass has not.
     *
     * <p>The screen draws it with the panel, which cuts it; it takes the mouse over its visible
     * part only.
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

        /** Follows the home line, which scrolls, and the home. */
        void place(int x, int y) {
            setPosition(x, y);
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
        public boolean isMouseOver(double mouseX, double mouseY) {
            return super.isMouseOver(mouseX, mouseY) && overPanel(mouseX, mouseY);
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
