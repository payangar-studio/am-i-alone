package com.payangar.amialone.client.companion;

import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.RecruitMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A companion's recruitment screen: the companion's Info tab read-only, without its tabs. Its armor
 * and designated weapons are icons with their tooltips, where the companion's screen has slots; at
 * the bottom of the dark panel, Recruit, which carries the price: what the panel shows of the
 * companion scrolls above it. Recruit is greyed while the player has fewer emeralds than the price.
 */
public class RecruitScreen extends CompanionViewScreen<RecruitMenu> {
    private static final List<Identifier> EQUIPMENT_ICONS = List.of(
            CompanionMenu.ARMOR_ICONS.get(0),
            CompanionMenu.ARMOR_ICONS.get(1),
            CompanionMenu.ARMOR_ICONS.get(2),
            CompanionMenu.ARMOR_ICONS.get(3),
            CompanionMenu.PRIMARY_WEAPON_ICON,
            InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD);
    /** Recruit, at the bottom of the dark panel, two pixels from its borders. */
    private static final int BUTTON_X = 102;
    private static final int BUTTON_WIDTH = 117;
    private static final int BUTTON_GAP = 2;
    private static final int BUTTON_Y = PANEL_Y1 - BUTTON_GAP - RecruitButton.HEIGHT;

    private @Nullable RecruitButton recruit;
    /** Whether Recruit was last made active; none before the first frame. */
    private @Nullable Boolean shownCanPay;

    public RecruitScreen(RecruitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        recruit = addRenderableWidget(new RecruitButton(
                BUTTON_WIDTH, Component.translatable(KEY + "recruit"), menu.price(), menu.basePrice(), this::pressRecruit));
        shownCanPay = null;
        placeRecruit();
    }

    /** Asks the server to recruit, which checks the payment again. */
    public void pressRecruit() {
        if (menu.canPay(minecraft.player)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RecruitMenu.RECRUIT_BUTTON);
        }
    }

    /** Follows the screen, and greys Recruit while the player cannot pay. */
    private void placeRecruit() {
        if (recruit == null) {
            return;
        }
        recruit.setPosition(leftPos + BUTTON_X, topPos + BUTTON_Y);
        boolean canPay = menu.canPay(minecraft.player);
        if (shownCanPay == null || shownCanPay != canPay) {
            shownCanPay = canPay;
            recruit.active = canPay;
            recruit.setTooltip(canPay ? null : Tooltip.create(Component.translatable(KEY + "recruit.need", menu.price())));
        }
    }

    /** Whether Recruit is active: the player can pay. */
    public boolean recruitActive() {
        return recruit != null && recruit.active;
    }

    @Override
    protected Component label() {
        return Component.translatable(KEY + "recruitment");
    }

    /** What the panel shows of the companion stops above Recruit. */
    @Override
    protected int contentBottom() {
        return BUTTON_Y - BUTTON_GAP;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        placeRecruit();
        extractWindow(graphics, INFO_TEXTURE);
        extractCompanion(graphics, mouseX, mouseY);
        extractEquipment(graphics);
    }

    /**
     * Its armor and designated weapons as the companion's screen places its slots: the item, or the
     * empty slot's icon.
     */
    private void extractEquipment(GuiGraphicsExtractor graphics) {
        List<ItemStack> equipment = menu.equipment();
        for (int i = 0; i < equipment.size(); i++) {
            int x = leftPos + equipmentX(i);
            int y = topPos + equipmentY(i);
            ItemStack stack = equipment.get(i);
            if (stack.isEmpty()) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EQUIPMENT_ICONS.get(i), x, y, 16, 16);
            } else {
                graphics.item(stack, x, y);
                graphics.itemDecorations(font, stack, x, y);
            }
        }
    }

    /** The hovered piece of equipment's tooltip, as a slot's, when no slot is hovered. */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null || !menu.getCarried().isEmpty()) {
            return;
        }
        List<ItemStack> equipment = menu.equipment();
        for (int i = 0; i < equipment.size(); i++) {
            ItemStack stack = equipment.get(i);
            if (!stack.isEmpty() && isHovering(equipmentX(i), equipmentY(i), 16, 16, mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
            }
        }
    }

    private static int equipmentX(int index) {
        return index < CompanionMenu.ARMOR_ICONS.size() ? CompanionMenu.ARMOR_X : CompanionMenu.WEAPONS_X;
    }

    private static int equipmentY(int index) {
        int armor = CompanionMenu.ARMOR_ICONS.size();
        return index < armor ? CompanionMenu.COMPANION_Y + index * 18 : CompanionMenu.WEAPONS_Y + (index - armor) * 18;
    }
}
