package com.payangar.amialone.client.companion;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.companion.CompanionGroup;
import com.payangar.amialone.companion.CompanionIdentity;
import com.payangar.amialone.companion.RecruitMenu;
import com.payangar.amialone.companion.CompanionViewMenu;
import com.payangar.amialone.companion.Companions;
import com.payangar.amialone.vendor.gui.Draw;
import com.payangar.amialone.vendor.gui.Theme;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The recruitment screen's layout, which the companion's screen had before its textures: the
 * companion in 3D following the mouse, between the armor's and the designated weapons' places;
 * right of them its name, its armor and health bars and the screen's lines; the player's inventory
 * below; the tabs above. Scaffolding drawn with the kit's colours and a few sprites of the mod.
 *
 * <p>Its static parts are shared with {@link CompanionScreen}: the 3D view and the name.
 */
public abstract class CompanionViewScreen<M extends CompanionViewMenu> extends AbstractContainerScreen<M> {
    protected static final String KEY = "container.am_i_alone.companion.";
    private static final int PANEL_Y = RecruitMenu.PANEL_Y;
    protected static final int PADDING = RecruitMenu.PADDING;
    private static final int WIDTH = RecruitMenu.PANEL_WIDTH;
    /** Down to the hotbar's boxes, then the padding and the border. */
    private static final int HEIGHT = RecruitMenu.HOTBAR_Y - 1 + 18 + PADDING;
    /** The tabs stand above the panel, as folder tabs; the chosen one opens into it. */
    private static final int TABS_X = 6;
    private static final int TAB_HEIGHT = PANEL_Y;
    private static final int TAB_MARGIN = 8;
    /**
     * The unselected tabs form a stack behind the panel, and behind the selected one: each runs
     * this far under what is in front of it, past its border and bevel, so that its covered edge is
     * hidden, as a folder tab behind a page.
     */
    private static final int TUCK = 3;
    /** The unselected tabs' border and bevel light, dimmer than the selected one's. */
    private static final int BEHIND_BORDER = Theme.BORDER_DISABLED;
    private static final int BEHIND_BEVEL_LIGHT = 0x12FFFFFF;
    /** The box of the companion's 3D view, between the armor and the weapons. */
    private static final int VIEW_X = 26;
    private static final int VIEW_Y = RecruitMenu.COMPANION_Y - 1;
    private static final int VIEW_WIDTH = 52;
    private static final int VIEW_HEIGHT = 72;
    /**
     * The column right of the weapons, a padding away from their boxes: its name, its bars, the
     * tab's lines. Its width, which sizes the panel's, holds a long name with its symbol, "Rowena
     * Brightwater" (98 pixels, then 4 and up to 8): 113, odd so that the player's inventory is
     * centred to the pixel. A longer name ends with an ellipsis.
     */
    protected static final int INFO_X = RecruitMenu.WEAPONS_X - 1 + 18 + PADDING;
    protected static final int INFO_WIDTH = WIDTH - PADDING - INFO_X;
    private static final int NAME_Y = PANEL_Y + 8;
    private static final int BARS_Y = NAME_Y + 12;
    /** Between the hearts' last row and the screen's lines: with one row, 24 under the bars' top. */
    protected static final int OWNER_GAP = 5;
    private static final Identifier FEMALE = sprite("female");
    private static final Identifier MALE = sprite("male");
    private final HealthBars bars = new HealthBars();

    protected CompanionViewScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        inventoryLabelX = RecruitMenu.PLAYER_X;
        inventoryLabelY = RecruitMenu.PLAYER_Y - 12;
    }

    static Identifier sprite(String name) {
        return Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "companion/" + name);
    }

    /** The titles of its tabs, in their order. */
    protected abstract List<Component> tabTitles();

    /** The index of the open tab among {@link #tabTitles}. */
    protected abstract int selectedTab();

    /** A click on the tab at {@code index} among {@link #tabTitles}. */
    protected void tabClicked(int index) {}

    /**
     * Draws the screen's lines in the column, from {@code y} under the hearts, {@code x} its left
     * edge and {@link #INFO_WIDTH} wide.
     */
    protected abstract void extractLines(GuiGraphicsExtractor graphics, int x, int y);

    /** What a screen draws of the companion's equipment besides its slots: nothing by default. */
    protected void extractEquipment(GuiGraphicsExtractor graphics) {}

    private int tabWidth(Component title) {
        return font.width(title) + 2 * TAB_MARGIN;
    }

    /** The index of the tab under the mouse; -1 for none. */
    private int tabAt(double mouseX, double mouseY) {
        if (mouseY < topPos || mouseY >= topPos + TAB_HEIGHT) {
            return -1;
        }
        int x = leftPos + TABS_X;
        List<Component> titles = tabTitles();
        for (int i = 0; i < titles.size(); i++) {
            int width = tabWidth(titles.get(i));
            if (mouseX >= x && mouseX < x + width) {
                return i;
            }
            x += width - 1;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int tab = tabAt(event.x(), event.y());
        if (tab >= 0) {
            tabClicked(tab);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** The tabs' row beside the tabs is not part of the screen: a click there throws, as outside it. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        boolean besideTabs = mouseY < top + TAB_HEIGHT && tabAt(mouseX, mouseY) < 0;
        return super.hasClickedOutside(mouseX, mouseY, left, top) || besideTabs;
    }

    /** The health and armor bars, with their blink state. */
    public HealthBars bars() {
        return bars;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        extractTabs(graphics, mouseX, mouseY, false);
        Draw.box(graphics, leftPos, topPos + PANEL_Y, imageWidth, imageHeight - PANEL_Y, Theme.SURFACE, Theme.BORDER);
        extractTabs(graphics, mouseX, mouseY, true);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                sunken(graphics, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
            }
        }
        int viewX = leftPos + VIEW_X;
        int viewY = topPos + VIEW_Y;
        sunken(graphics, viewX, viewY, VIEW_WIDTH, VIEW_HEIGHT);
        extractCompanionFollowsMouse(
                graphics,
                viewX + 1,
                viewY + 1,
                viewX + VIEW_WIDTH - 1,
                viewY + VIEW_HEIGHT - 1,
                30,
                0.0625F,
                mouseX,
                mouseY,
                menu.companion());
        extractEquipment(graphics);
        extractInfo(graphics);
    }

    /**
     * Vanilla's {@code InventoryScreen.extractEntityInInventoryFollowsMouse}, without the name tag:
     * a player always shows their name, and the view would cut it. Vanilla's has no option for it.
     */
    static void extractCompanionFollowsMouse(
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
     * The tabs above the panel, side by side, neighbours meeting on a border: the others, drawn
     * before the panel from the back ({@link #fromTheBack}), darker and dimmer, behind it and each
     * other; the chosen one, drawn after, a box in the panel's colour, open at the bottom, so it
     * joins the panel.
     */
    private void extractTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean chosen) {
        List<Component> tabs = tabTitles();
        int anchor = selectedTab();
        int[] xs = new int[tabs.size()];
        int x = leftPos + TABS_X;
        for (int i = 0; i < tabs.size(); i++) {
            xs[i] = x;
            x += tabWidth(tabs.get(i)) - 1;
        }
        if (chosen) {
            extractTab(graphics, tabs.get(anchor), xs[anchor], 0, false);
            return;
        }
        int hovered = tabAt(mouseX, mouseY);
        for (int i : fromTheBack(tabs.size(), anchor)) {
            extractTab(graphics, tabs.get(i), xs[i], i - anchor, i == hovered);
        }
    }

    /**
     * A tab, {@code fromChosen} places after the chosen one (before it when negative); the chosen
     * one at 0.
     */
    private void extractTab(GuiGraphicsExtractor graphics, Component title, int x, int fromChosen, boolean hovered) {
        int width = tabWidth(title);
        boolean chosen = fromChosen == 0;
        if (chosen) {
            Draw.box(graphics, x, topPos, width, TAB_HEIGHT + 1, Theme.SURFACE, Theme.BORDER);
            Draw.fill(graphics, x + 1, topPos + TAB_HEIGHT, width - 2, 1, Theme.SURFACE);
        } else {
            // Under the panel, and under its neighbour nearer the chosen tab, which are drawn over it.
            int left = fromChosen > 0 ? TUCK : 0;
            int right = fromChosen < 0 ? TUCK : 0;
            int face = hovered ? Theme.ROW_HOVER : Theme.BAND;
            behind(graphics, x - left, topPos + 2, width + left + right, TAB_HEIGHT - 2 + TUCK, face);
        }
        int colour = chosen ? Theme.HEADING : Theme.TEXT_DIM;
        int textY = topPos + (chosen ? 0 : 2) + (TAB_HEIGHT - (chosen ? 0 : 2) - font.lineHeight) / 2 + 1;
        Draw.text(graphics, font, title, x + TAB_MARGIN, textY, colour);
    }

    /**
     * The order to draw a row of {@code count} tabs in, from the back, without the one at {@code
     * anchor}, the selected one: the farthest from it first, so that of two neighbours the one
     * nearer the anchor covers the other's edge.
     */
    private static List<Integer> fromTheBack(int count, int anchor) {
        return IntStream.range(0, count)
                .filter(i -> i != anchor)
                .boxed()
                .sorted(Comparator.comparingInt((Integer i) -> Math.abs(i - anchor)).reversed())
                .toList();
    }

    /**
     * An unselected tab: the kit's raised box, darker and dimmer than the selected one's, for a place
     * behind it.
     */
    private static void behind(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int face) {
        Draw.fill(graphics, x, y, width, height, face);
        Draw.bevel(graphics, x + 1, y + 1, width - 2, height - 2, BEHIND_BEVEL_LIGHT, Theme.BEVEL_DARK);
        Draw.outline(graphics, x, y, width, height, BEHIND_BORDER);
    }

    protected static void sunken(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        Draw.fill(graphics, x, y, width, height, Theme.BACKGROUND);
        Draw.bevel(graphics, x, y, width, height, Theme.BEVEL_DARK, Theme.BEVEL_LIGHT);
    }

    /** The kit's highlight under the hovered slot's item, instead of vanilla's sprite. */
    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        if (slot == hoveredSlot) {
            Draw.fill(graphics, slot.x, slot.y, 16, 16, Theme.SURFACE_HOVER);
        }
        super.extractSlot(graphics, slot, mouseX, mouseY);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Draw.text(graphics, font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, Theme.TEXT_DIM);
    }

    /**
     * The column right of the weapons: its name as the heading, with the symbol of its group; its
     * bars; the screen's lines.
     */
    private void extractInfo(GuiGraphicsExtractor graphics) {
        int x = leftPos + INFO_X;
        extractName(graphics, font, title, menu.companion(), x, topPos + NAME_Y, INFO_WIDTH);
        // The lines follow the hearts, whose rows grow with the health and the absorption.
        int linesY = bars.extract(graphics, menu.companion(), x, topPos + BARS_Y, minecraft.gui.hud.getGuiTicks()) + OWNER_GAP;
        extractLines(graphics, x, linesY);
    }

    /**
     * A companion's name as a heading, cut to {@code width} with an ellipsis, followed by the symbol
     * of its group.
     */
    static void extractName(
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
