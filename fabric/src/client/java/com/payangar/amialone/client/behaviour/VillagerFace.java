package com.payangar.amialone.client.behaviour;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.metadata.animation.VillagerMetadataSection;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;

/**
 * A villager's face seen from the front, composed from the textures its renderer layers, in the same
 * order ({@code VillagerRenderer}, {@code VillagerProfessionLayer}): its base skin, its biome type,
 * then its profession unless it has none. From each: the head's front face, the hat's, and the
 * nose's, which stands in front of both.
 *
 * <p>The type's hat shows by the renderer's rule: unless the profession's hat covers it. The hats
 * come from each texture's metadata, read when the face is made.
 *
 * <p>Over the heads, the features the Fresh Animations resource pack draws apart from the head so
 * that it can move them, from a region of the textures below the head's ({@link #FEATURES}): its
 * villager texture's face has no eyes, brow nor mouth. The region is empty in vanilla's villager
 * textures, so without such a pack it changes nothing.
 */
record VillagerFace(List<Layer> layers) {
    /** The face's size, in pixels: a texel each. */
    static final int WIDTH = 8;
    static final int HEIGHT = 10;

    private static final Identifier BASE = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
    private static final int TEXTURE_SIZE = 64;
    /** The head's front face on a villager texture ({@code VillagerModel}: an 8×10×8 box at 0,0). */
    private static final int HEAD_U = 8;
    private static final int HEAD_V = 8;
    /** The hat's, on the box at 32,0. */
    private static final int HAT_U = 40;
    private static final int HAT_V = 8;
    /** The nose's, a 2×4×2 box at 24,0; it hangs 7 texels down the face, centred, one below the chin. */
    private static final int NOSE_U = 26;
    private static final int NOSE_V = 2;
    private static final int NOSE_WIDTH = 2;
    private static final int NOSE_HEIGHT = 4;
    private static final int NOSE_X = 3;
    private static final int NOSE_Y = 7;

    /**
     * Fresh Animations' face features, back to front as its model stacks them ({@code
     * optifine/cem/villager.jem}, under {@code nose/face}): the eyes' whites and the mouth, the
     * pupils over the whites, the brow. Each is a strip 8 texels wide at u 13, drawn across the
     * face at the row where the model puts it.
     */
    private static final List<Feature> FEATURES = List.of(
            new Feature(22, 1, 6),
            new Feature(23, 1, 8),
            new Feature(21, 1, 6),
            new Feature(19, 2, 4));
    private static final int FEATURES_U = 13;

    /** A texture of the face, and whether its hat shows. */
    record Layer(Identifier texture, boolean hat) {}

    /** A strip of face features at row {@code v} of the texture, {@code height} rows, drawn at row {@code y} of the face. */
    private record Feature(int v, int height, int y) {}

    /** The face of a villager of {@code type} and {@code profession}, its hats read from {@code resources}. */
    static VillagerFace of(Holder<VillagerType> type, Holder<VillagerProfession> profession, ResourceManager resources) {
        Optional<Identifier> professionTexture = profession.is(VillagerProfession.NONE)
                ? Optional.empty()
                : texture("profession", profession);
        VillagerMetadataSection.Hat typeHat = texture("type", type).map(id -> hat(resources, id)).orElse(VillagerMetadataSection.Hat.NONE);
        VillagerMetadataSection.Hat professionHat = professionTexture.map(id -> hat(resources, id)).orElse(VillagerMetadataSection.Hat.NONE);
        boolean typeHatShows = professionHat == VillagerMetadataSection.Hat.NONE
                || professionHat == VillagerMetadataSection.Hat.PARTIAL && typeHat != VillagerMetadataSection.Hat.FULL;
        List<Layer> layers = new ArrayList<>();
        layers.add(new Layer(BASE, true));
        texture("type", type).ifPresent(id -> layers.add(new Layer(id, typeHatShows)));
        professionTexture.ifPresent(id -> layers.add(new Layer(id, true)));
        return new VillagerFace(List.copyOf(layers));
    }

    /**
     * Draws the face at {@code x}, {@code y}: every layer's head, then their face features, then
     * their hats, which stand in front of every head, then their noses, in front of everything.
     */
    void draw(GuiGraphicsExtractor graphics, int x, int y) {
        for (Layer layer : layers) {
            blit(graphics, layer.texture(), x, y, HEAD_U, HEAD_V, WIDTH, HEIGHT);
        }
        for (Feature feature : FEATURES) {
            for (Layer layer : layers) {
                blit(graphics, layer.texture(), x, y + feature.y(), FEATURES_U, feature.v(), WIDTH, feature.height());
            }
        }
        for (Layer layer : layers) {
            if (layer.hat()) {
                blit(graphics, layer.texture(), x, y, HAT_U, HAT_V, WIDTH, HEIGHT);
            }
        }
        for (Layer layer : layers) {
            blit(graphics, layer.texture(), x + NOSE_X, y + NOSE_Y, NOSE_U, NOSE_V, NOSE_WIDTH, NOSE_HEIGHT);
        }
    }

    private static void blit(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int u, int v, int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, width, height, TEXTURE_SIZE, TEXTURE_SIZE, -1);
    }

    /** The texture of {@code holder} in the villager's {@code folder}, as {@code VillagerProfessionLayer} names it. */
    private static Optional<Identifier> texture(String folder, Holder<?> holder) {
        return holder.unwrapKey()
                .map(key -> key.identifier().withPath(path -> "textures/entity/villager/" + folder + "/" + path + ".png"));
    }

    /** The hat {@code texture}'s metadata declares, none without one ({@code VillagerProfessionLayer.getHatData}). */
    private static VillagerMetadataSection.Hat hat(ResourceManager resources, Identifier texture) {
        return resources.getResource(texture)
                .flatMap(resource -> {
                    try {
                        return resource.metadata().getSection(VillagerMetadataSection.TYPE).map(VillagerMetadataSection::hat);
                    } catch (IOException e) {
                        return Optional.empty();
                    }
                })
                .orElse(VillagerMetadataSection.Hat.NONE);
    }
}
