package com.payangar.amialone.client.companion;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.CompanionMenu.Tab;
import com.payangar.amialone.companion.CompanionOwner;
import com.payangar.amialone.companion.Companions;
import com.payangar.amialone.vendor.gui.Draw;
import com.payangar.amialone.vendor.gui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
 * Debug with the debug stick, the open one's name above it. The player's inventory is at the bottom
 * on every tab.
 *
 * <p>Info and Debug show the companion in 3D between its armor and its designated weapons, and, in
 * the dark panel at its right, its name and its armor and health bars, then, on Debug, its owner and
 * its opinion of the player. The panel scrolls with the wheel, without a scrollbar, when its content
 * outgrows it. Inventory shows its storage in their place.
 *
 * <p>Out of the window, at its top right where the player's inventory shows the effects, "Show in
 * world": a compass pointing at the bed, whose tooltip says where the home is, or that there is
 * none. Active while the bed's chunk is loaded on this client, it closes the screen, makes the bed
 * glow here ({@link HomeGlow}) and asks the server for the waypoint on it, with vanilla's menu
 * button packet.
 */
public class CompanionScreen extends CompanionViewScreen<CompanionMenu> {
    private static final Identifier INFO_TEXTURE = texture("companion");
    private static final Identifier INVENTORY_TEXTURE = texture("companion_inventory");

    /** Vanilla's creative tabs, under the window, each overlapping its bottom border. */
    private static final int TAB_WIDTH = 26;
    private static final int TAB_HEIGHT = 32;
    private static final int TAB_PITCH = 27;
    private static final int TAB_OVERLAP = 4;
    private static final Identifier[] TAB_SELECTED = tabSprites("selected");
    private static final Identifier[] TAB_UNSELECTED = tabSprites("unselected");

    /** Under the hearts' last row, the Debug tab's lines. */
    private static final int LINES_GAP = 2;

    /** "Show in world", a vanilla icon button out of the window's top right corner, as the effects. */
    private static final int SHOW_SIZE = 20;
    private static final int SHOW_GAP = 2;

    /** The tab left open when a companion's screen last closed, for the session. */
    private static @Nullable Tab remembered;

    private @Nullable ShowHomeButton show;

    public CompanionScreen(CompanionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, HEIGHT);
    }

    private static Identifier[] tabSprites(String state) {
        Identifier[] sprites = new Identifier[3];
        for (int i = 0; i < sprites.length; i++) {
            sprites[i] = Identifier.withDefaultNamespace("container/creative_inventory/tab_bottom_" + state + "_" + (i + 1));
        }
        return sprites;
    }

    /** The open tab's name. */
    @Override
    protected Component label() {
        return tabName(menu.tab());
    }

    /** Its tabs, which hang under the window. */
    @Override
    protected int heightUnderWindow() {
        return TAB_HEIGHT - TAB_OVERLAP;
    }

    /** Opens the tab left open last time, if this screen has it. */
    @Override
    protected void init() {
        super.init();
        show = addRenderableWidget(new ShowHomeButton());
        show.place();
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
            scrollTo(0);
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
        return super.mouseClicked(event, doubleClick);
    }

    /** The tabs under the window and "Show in world" are part of the screen: a click there throws nothing. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && tabAt(mouseX, mouseY) < 0
                && (show == null || !show.isMouseOver(mouseX, mouseY));
    }

    /** Whether this tab has the dark panel: Info and Debug. */
    @Override
    protected boolean panelShown() {
        return menu.tab() != Tab.INVENTORY;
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
        extractWindow(graphics, texture);
        extractTab(graphics, tabs.indexOf(menu.tab()), true, mouseX, mouseY);
        if (show != null) {
            show.place();
        }
        if (panelShown()) {
            extractCompanion(graphics, mouseX, mouseY);
        }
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
                icon.height());
    }

    /** On the Debug tab, its owner and its opinion. */
    @Override
    protected int extractLines(GuiGraphicsExtractor graphics, int x, int y) {
        if (menu.tab() != Tab.DEBUG) {
            return y;
        }
        int ownerY = y + LINES_GAP;
        Draw.text(graphics, font, owner(), x, ownerY, CONTENT_WIDTH, Theme.TEXT);
        Component opinion = Component.translatable(KEY + "debug.opinion", menu.opinion());
        int opinionY = ownerY + font.lineHeight + 2;
        Draw.text(graphics, font, opinion, x, opinionY, CONTENT_WIDTH, Theme.TEXT);
        return opinionY + font.lineHeight;
    }

    /**
     * "Show in world"'s tooltip: "Home", where the bed is from the player (its distance in blocks,
     * or its dimension when it is in another), its coordinates as F3 writes a block position, then
     * what a click does, or why it cannot; "No home" without one.
     */
    private List<Component> homeTooltip() {
        HomeInfo.Home home = menu.home().orElse(null);
        if (home == null) {
            return List.of(Component.translatable(KEY + "home.none"));
        }
        BlockPos pos = home.bed().pos();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "home"));
        lines.add(where(home).copy().withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).withStyle(ChatFormatting.GRAY));
        Optional<Component> reason = cannotShow();
        lines.add(reason.isPresent()
                ? reason.get().copy().withStyle(ChatFormatting.RED)
                : Component.translatable(KEY + "home.show").withStyle(ChatFormatting.YELLOW));
        return lines;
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

    /** "Show in world"'s tooltip as it reads, one string per line, for the tests. */
    public List<String> homeTooltipLines() {
        return homeTooltip().stream().map(Component::getString).toList();
    }

    /** The middle of {@code tab}, on the screen, for the tests. */
    public ScreenPosition tabCentre(Tab tab) {
        int index = menu.tabs().indexOf(tab);
        return new ScreenPosition(
                leftPos + index * TAB_PITCH + TAB_WIDTH / 2, topPos + imageHeight - TAB_OVERLAP + TAB_HEIGHT / 2);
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

    /** A tab's icon: a sprite of the mod, and its size. */
    private record TabIcon(Identifier sprite, int width, int height) {
        private static final TabIcon INFO = new TabIcon(CompanionViewScreen.sprite("info"), 16, 16);
        private static final TabIcon INVENTORY = new TabIcon(CompanionViewScreen.sprite("inventory"), 16, 16);
        private static final TabIcon DEBUG = new TabIcon(CompanionViewScreen.sprite("debug"), 16, 16);

        static TabIcon of(Tab tab) {
            return switch (tab) {
                case INFO -> INFO;
                case INVENTORY -> INVENTORY;
                case DEBUG -> DEBUG;
            };
        }
    }

    /** A tab's name, as its tooltip. */
    private static Component tabName(Tab tab) {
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
     * "Show in world", a vanilla button out of the window showing a compass whose needle points at
     * the bed, live, as one in the hand does; without a home, or with the bed in another dimension,
     * the needle spins. The compass is built here and never reaches the server; its tracker would
     * give it the glint, which a plain compass has not.
     */
    private final class ShowHomeButton extends AbstractButton {
        private Optional<GlobalPos> target = Optional.empty();
        private ItemStack compass = compass(target);
        /** The tooltip last set. */
        private @Nullable List<Component> shownTooltip;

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

        /** Follows the window's top right corner, the home, and the player's distance to it. */
        void place() {
            setPosition(leftPos + imageWidth + SHOW_GAP, topPos);
            Optional<GlobalPos> now = menu.home().map(HomeInfo.Home::bed);
            if (!now.equals(target)) {
                target = now;
                compass = compass(now);
            }
            active = cannotShow().isEmpty();
            List<Component> tooltip = homeTooltip();
            if (!tooltip.equals(shownTooltip)) {
                shownTooltip = tooltip;
                MutableComponent text = Component.empty();
                for (int i = 0; i < tooltip.size(); i++) {
                    text.append(i == 0 ? Component.empty() : Component.literal("\n")).append(tooltip.get(i));
                }
                setTooltip(Tooltip.create(text));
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
