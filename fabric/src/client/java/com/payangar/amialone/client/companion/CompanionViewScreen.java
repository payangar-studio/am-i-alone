package com.payangar.amialone.client.companion;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.CompanionGroup;
import com.payangar.amialone.companion.CompanionIdentity;
import com.payangar.amialone.companion.CompanionViewMenu;
import com.payangar.amialone.companion.Companions;
import com.payangar.amialone.vendor.gui.Draw;
import com.payangar.amialone.vendor.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * What the screens that show a companion share, in the mod's textures: the window, its title on a
 * label above it, which takes no room in the window, the companion in 3D following the mouse, and the dark panel with its name and its armor and health bars.
 *
 * <p>The panel's content scrolls with the wheel, without a scrollbar, when it outgrows the panel.
 */
public abstract class CompanionViewScreen<M extends CompanionViewMenu> extends AbstractContainerScreen<M> {
    protected static final String KEY = "container.am_i_alone.companion.";
    protected static final Identifier INFO_TEXTURE = texture("companion");
    private static final int WIDTH = 230;
    private static final int HEIGHT = 170;

    /** The title's label, centred above the window and open into it, over its top border. */
    private static final Identifier TITLE = sprite("title");
    private static final int TITLE_HEIGHT = 17;
    private static final int TITLE_OVERLAP = 3;
    private static final int TITLE_MARGIN = 10;
    private static final int TITLE_TEXT_Y = 5;
    /** The colour of vanilla's labels. */
    private static final int TITLE_COLOUR = 0xFF404040;

    /** The companion's 3D view: the black box of the texture. */
    private static final int VIEW_X0 = 26;
    private static final int VIEW_Y0 = 8;
    private static final int VIEW_X1 = 75;
    private static final int VIEW_Y1 = 78;

    /** The dark panel's inside, between its borders. */
    private static final int PANEL_X0 = 100;
    private static final int PANEL_Y0 = 9;
    private static final int PANEL_X1 = 221;
    protected static final int PANEL_Y1 = 77;
    /** Around the content, inside the panel. */
    private static final int INSET = 3;
    private static final int CONTENT_X = PANEL_X0 + INSET;
    protected static final int CONTENT_WIDTH = PANEL_X1 - INSET - CONTENT_X;
    /** How far a notch of the wheel scrolls: a row of hearts. */
    private static final int SCROLL_STEP = 10;
    /** Under the name, the bars. */
    private static final int BARS_GAP = 12;

    private static final Identifier FEMALE = sprite("female");
    private static final Identifier MALE = sprite("male");
    private final HealthBars bars = new HealthBars();
    /** How far the panel's content is scrolled, in pixels: fractions add up, as a fine wheel sends them. */
    private double scroll;
    /** The panel's content's height as last drawn: none before the first frame. */
    private int contentHeight;

    protected CompanionViewScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    static Identifier sprite(String name) {
        return Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "companion/" + name);
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "textures/gui/container/" + name + ".png");
    }

    /** The title on the label above the window. */
    protected abstract Component label();

    /** How far the screen goes under the window: nothing by default. */
    protected int heightUnderWindow() {
        return 0;
    }

    /** Whether the dark panel is shown. */
    protected boolean panelShown() {
        return true;
    }

    /** Where the panel's content is cut, from the window's top: the panel's bottom by default. */
    protected int contentBottom() {
        return PANEL_Y1;
    }

    /**
     * Draws what follows the hearts in the panel, from {@code y} under their last row; none by
     * default.
     *
     * @return the y just under it
     */
    protected int extractLines(GuiGraphicsExtractor graphics, int x, int y) {
        return y;
    }

    /** Centred with the label above the window and what is under it. */
    @Override
    protected void init() {
        super.init();
        int above = TITLE_HEIGHT - TITLE_OVERLAP;
        topPos = (height - (above + imageHeight + heightUnderWindow())) / 2 + above;
    }

    private int titleWidth() {
        return font.width(label()) + 2 * TITLE_MARGIN;
    }

    private int titleX() {
        return leftPos + (imageWidth - titleWidth()) / 2;
    }

    /** The label is part of the screen: a click there throws nothing. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        int titleY = topPos + TITLE_OVERLAP - TITLE_HEIGHT;
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && !within(mouseX, mouseY, titleX(), titleY, titleWidth(), TITLE_HEIGHT);
    }

    /** The wheel scrolls the panel's content when it outgrows the panel. */
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (maxScroll() > 0 && overPanel(x, y)) {
            scrollTo(scroll - scrollY * SCROLL_STEP);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private boolean overPanel(double mouseX, double mouseY) {
        return panelShown()
                && within(mouseX, mouseY, leftPos + PANEL_X0, topPos + PANEL_Y0, PANEL_X1 - PANEL_X0, PANEL_Y1 - PANEL_Y0);
    }

    protected static boolean within(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** How far the content can scroll: none while it fits the panel. */
    private int maxScroll() {
        return Math.max(0, contentHeight + 2 * INSET - (contentBottom() - PANEL_Y0));
    }

    protected void scrollTo(double offset) {
        scroll = Mth.clamp(offset, 0, maxScroll());
    }

    /** Whether the panel's content outgrows it, and scrolls, for the tests. */
    public boolean scrollable() {
        return maxScroll() > 0;
    }

    /** Whether the panel's content is scrolled to its end, for the tests. */
    public boolean scrolledToEnd() {
        return scroll == maxScroll();
    }

    /** The middle of the dark panel, on the screen, for the tests. */
    public ScreenPosition panelCentre() {
        return new ScreenPosition(leftPos + (PANEL_X0 + PANEL_X1) / 2, topPos + (PANEL_Y0 + PANEL_Y1) / 2);
    }

    /** The health and armor bars, with their blink state. */
    public HealthBars bars() {
        return bars;
    }

    /** The window in {@code texture}, and its title's label over its top border. */
    protected void extractWindow(GuiGraphicsExtractor graphics, Identifier texture) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
        int y = topPos + TITLE_OVERLAP - TITLE_HEIGHT;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TITLE, titleX(), y, titleWidth(), TITLE_HEIGHT);
        graphics.text(font, label(), titleX() + TITLE_MARGIN, y + TITLE_TEXT_Y, TITLE_COLOUR, false);
    }

    /** The companion in 3D and the dark panel's content. */
    protected void extractCompanion(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        extractCompanionFollowsMouse(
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
        extractPanel(graphics);
    }

    /**
     * The dark panel's content, cut and scrolled: the name as the heading, with the symbol of its
     * group; its bars; the screen's lines.
     */
    private void extractPanel(GuiGraphicsExtractor graphics) {
        scrollTo(scroll);
        int x = leftPos + CONTENT_X;
        int top = topPos + PANEL_Y0 + INSET - (int) Math.round(scroll);
        graphics.enableScissor(leftPos + PANEL_X0, topPos + PANEL_Y0, leftPos + PANEL_X1, topPos + contentBottom());
        extractName(graphics, font, title, menu.companion(), x, top, CONTENT_WIDTH);
        // What follows the hearts moves with their rows, which grow with the health and the absorption.
        int bottom = bars.extract(graphics, menu.companion(), x, top + BARS_GAP, minecraft.gui.hud.getGuiTicks());
        bottom = extractLines(graphics, x, bottom);
        graphics.disableScissor();
        contentHeight = bottom - top;
    }

    /** No labels: the textures leave no room for them, as the creative inventory. */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

    /**
     * Vanilla's {@code InventoryScreen.extractEntityInInventoryFollowsMouse}, without the name tag:
     * a player always shows their name, and the view would cut it. Vanilla's has no option for it.
     */
    private static void extractCompanionFollowsMouse(
            GuiGraphicsExtractor graphics,
            int x0,
            int y0,
            int x1,
            int y1,
            int size,
            float offsetY,
            float mouseX,
            float mouseY,
            LivingEntity entity) {
        float xAngle = (float) Math.atan(((x0 + x1) / 2.0F - mouseX) / 40.0F);
        float yAngle = (float) Math.atan(((y0 + y1) / 2.0F - mouseY) / 40.0F);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf xRotation = new Quaternionf().rotateX(yAngle * 20.0F * (float) (Math.PI / 180.0));
        rotation.mul(xRotation);
        EntityRenderState state =
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).createRenderState(entity, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        state.scoreText = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + xAngle * 20.0F;
            living.yRot = xAngle * 20.0F;
            living.xRot = living.pose != Pose.FALL_FLYING ? -yAngle * 20.0F : 0.0F;
            living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
            living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
            living.scale = 1.0F;
        }
        Vector3f translation = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + offsetY, 0.0F);
        graphics.entity(state, size, translation, rotation, xRotation, x0, y0, x1, y1);
    }

    /**
     * A companion's name as a heading, cut to {@code width} with an ellipsis, followed by the symbol
     * of its group.
     */
    private static void extractName(
            GuiGraphicsExtractor graphics, Font font, Component name, LivingEntity companion, int x, int y, int width) {
        Identifier symbol = symbol(companion);
        int symbolWidth = symbol == FEMALE ? 5 : 8;
        FormattedCharSequence fitted = Draw.fit(font, name, width - (symbol != null ? symbolWidth + 4 : 0));
        graphics.text(font, fitted, x, y, Theme.HEADING, false);
        if (symbol != null) {
            int symbolX = x + font.width(fitted) + 4;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, symbol, symbolX, y - 1, symbolWidth, 9);
        }
    }

    /** The symbol of its group, from its skin: female or male; none without a skin. */
    private static @Nullable Identifier symbol(LivingEntity companion) {
        CompanionIdentity identity = companion.getAttached(Companions.IDENTITY);
        if (identity == null) {
            return null;
        }
        return identity.group(companion.registryAccess())
                .map(group -> group == CompanionGroup.WOMAN ? FEMALE : MALE)
                .orElse(null);
    }
}
