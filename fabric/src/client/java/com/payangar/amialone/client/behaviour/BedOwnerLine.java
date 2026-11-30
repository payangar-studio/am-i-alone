package com.payangar.amialone.client.behaviour;

import com.payangar.amialone.behaviour.BedOwnerInfo;
import com.payangar.amialone.companion.CompanionSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The owner's line of the bed tooltip: indented by a space, as vanilla indents an attribute's base
 * line, then the owner's face and its name in white, after vanilla's {@code
 * ClientActivePlayersTooltip}.
 */
final class BedOwnerLine implements ClientTooltipComponent {
    /** A player's face is drawn this size, as in vanilla's active players tooltip. */
    private static final int FACE_SIZE = 10;
    private static final int FACE_GAP = 2;
    private static final int HEIGHT = 12;
    private static final int WHITE = 0xFFFFFFFF;

    private final Component name;
    /** A companion's skin texture; none for a villager. */
    private final @Nullable Identifier skin;
    /** A villager's face; none for a companion. */
    private final @Nullable VillagerFace villagerFace;

    private BedOwnerLine(Component name, @Nullable Identifier skin, @Nullable VillagerFace villagerFace) {
        this.name = name;
        this.skin = skin;
        this.villagerFace = villagerFace;
    }

    /** The line of {@code owner}: its skin's texture, or its villager face, resolved now. */
    static BedOwnerLine of(BedOwnerInfo.Owner owner, RegistryAccess registries) {
        return switch (owner) {
            case BedOwnerInfo.OfCompanion companion -> new BedOwnerLine(
                    companion.name(),
                    companion.identity().skin()
                            .flatMap(key -> registries.lookupOrThrow(CompanionSkin.REGISTRY).getOptional(key))
                            .map(entry -> entry.texture().texturePath())
                            .orElseGet(DefaultPlayerSkin::getDefaultTexture),
                    null);
            case BedOwnerInfo.OfVillager villager -> new BedOwnerLine(
                    villager.name(),
                    null,
                    VillagerFace.of(villager.villagerType(), villager.profession(), Minecraft.getInstance().getResourceManager()));
        };
    }

    Component name() {
        return name;
    }

    @Override
    public int getHeight(Font font) {
        return HEIGHT;
    }

    @Override
    public int getWidth(Font font) {
        return font.width(" ") + FACE_SIZE + FACE_GAP + font.width(name);
    }

    @Override
    public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor graphics) {
        int faceX = x + font.width(" ");
        if (villagerFace != null) {
            // Narrower than a player's face, centred in its place, as tall.
            villagerFace.draw(graphics, faceX + (FACE_SIZE - VillagerFace.WIDTH) / 2, y);
        } else if (skin != null) {
            PlayerFaceExtractor.extractRenderState(graphics, skin, faceX, y, FACE_SIZE, true, false, -1);
        }
        graphics.text(font, name, faceX + FACE_SIZE + FACE_GAP, y + 1, WHITE);
    }
}
