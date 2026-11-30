# Bed tooltip

What a player sees when aiming at a bed: whose bed it is.

## In game

Decision: when a player aims at a bed within reach, on either half, a tooltip
shows near the middle of the screen, drawn exactly as vanilla draws an item's
tooltip (its background and frame):

```
Assigned bed
 [face] Aldric Fenwood
```

- A gray header, "Assigned bed", not indented, as vanilla's "When in Main
  Hand:".
- Under it, indented, the owner's face as an icon and their name in white,
  not bold.

| The bed belongs to | Face | Name |
|---|---|---|
| A companion | Its skin's face, with the hat layer | Its displayed name: its name, or a name tag's |
| A villager | Its own face, built from its textures: skin, biome, profession, and its nose seen from the front | Its name tag's name if any, else vanilla's name for it: its profession ("Farmer"), "Villager" without one |

Decision: a free bed shows nothing. A taken bed whose owner the server cannot
find shows nothing either (`01-home.md`).

Decision: any player within reach sees it, owner or not.

Decision: it hides while a screen is open and while the HUD is hidden (F1).

Decision: it follows changes within a second: a bed claimed, freed or renamed
while the player keeps aiming at it updates by itself.

Question: a baby villager's face. Babies get beds too (vanilla gives one to
each child, `VillagerMakeLove.java:114-116`). Showing a baby's face takes a
baby flag in the server's answer and the baby textures
(`VillagerRenderer.java:16`, `VillagerProfessionLayer.java:65`); without it,
a baby shows an adult's face.

## How it is built

### Who asks, who answers

The client does not know who owns a bed: the owner lives in a Brain on the
server (`01-home.md`). It asks.

1. The client's crosshair lands on a bed (`Minecraft.hitResult`, a block
   hit). It takes the bed's head, where the point of interest is, from either
   half, as the bed itself does (`AbstractBedBlock.java:86-92`).
2. It sends `BedOwnerRequest(head)`, then again every second (20 ticks) while
   the crosshair stays on that bed. It sends only when the server has the
   channel (`ClientPlayNetworking.canSend`): on a server without the mod,
   nothing is sent and nothing shows. A newly aimed bed is asked about once 7
   ticks have passed since the last request, whatever its bed: the server's
   5 ticks (step 3), plus 2 since requests may reach it closer together than
   they left. Asked at once, a bed aimed at right after another would lose its
   request and show its owner only a second later.
3. The server checks the request as vanilla checks a pick-block: the position
   within the player's block reach, plus one block, and loaded
   (`ServerGamePacketListenerImpl.java:704-705`); then that it holds a bed's
   head. It answers each player at most once every 5 ticks, and drops the
   requests in between.
4. It finds the owner (`01-home.md`) and answers
   `BedOwnerInfo(head, owner)`, the owner optional.
5. The client keeps the last answer and shows it while the crosshair stays on
   the bed of that head.

| Packet | Direction | Carries |
|---|---|---|
| `BedOwnerRequest` | Client to server | The bed's head position |
| `BedOwnerInfo` | Server to client | The bed's head position; no owner, or a companion (displayed name, identity), or a villager (displayed name, biome type, profession) |

Decision: the server sends the names it would display, already resolved
(`getDisplayName`), so a name tag shows on the tooltip as everywhere else.
The companion's identity gives the client its skin variant
(`../companion/04-identity.md`).

### Drawing

Fact: vanilla's `setTooltipForNextFrame` only stores the tooltip
(`GuiGraphicsExtractor.java:1191-1206`); it is drawn by
`extractDeferredElements` (`GuiGraphicsExtractor.java:1259-1277`), which only
a screen calls (`Screen.java:117`). Without a screen, it never draws.

Decision: the tooltip is a Fabric HUD element attached after the crosshair
(`HudElementRegistry.attachElementAfter`, `VanillaHudElements.CROSSHAIR`). It
calls `GuiGraphicsExtractor.tooltip` directly (`GuiGraphicsExtractor.java:1208`),
which draws vanilla's background and frame
(`TooltipRenderUtil.extractTooltipBackground`, `GuiGraphicsExtractor.java:1235`).
It draws nothing while a screen is open or while the HUD is hidden
(`Hud.isHidden`, `Hud.java:206-212`, `223`).

Decision: the tooltip's lines, as vanilla's idiom:

- the header, a text in gray, as the slot headers of an item's tooltip
  (`ItemStack.java:970`);
- the owner, a tooltip component of the mod: an indent of one space, as
  vanilla indents an attribute's base line (`ItemAttributeModifiers.java:185`),
  the face icon, then the name in white.

Decision: a companion's face is vanilla's player face, drawn with
`PlayerFaceExtractor.extractRenderState` from its skin variant's texture,
hat layer on (`PlayerFaceExtractor.java:37-53`).

Decision: a villager's face is composed from the textures its renderer
layers, in the same order: the base skin (`VillagerRenderer.java:15`), then
its biome type, then its profession unless it has none
(`VillagerProfessionLayer.java:65-72`, paths at `:84-86`). From each, the
head's front face (8 by 10 at 8,8 on the 64 by 64 texture,
`VillagerModel.java:34`) and the hat's (at 40,8, `VillagerModel.java:35-36`),
the hat following the renderer's rule between the type's and the
profession's hats (`VillagerProfessionLayer.java:62-69`); then the nose's
front face (2 by 4 at 26,2), centred and 7 pixels down the face, where the
model puts it (`VillagerModel.java:41`). A screenshot test proves the icon.

Fact: the Fresh Animations resource pack (from the mods to keep working, on
the home page) moves a villager's eyes, brow and mouth off the head's face,
to animate them. Its `villager.png` has them removed from the head's front
face, and its model (`optifine/cem/villager.jem`, parts under `nose/face`)
draws them from a strip 8 texels wide at u 13 of each villager texture:

| Rows of the texture (v) | What | Row of the face |
|---|---|---|
| 19 to 20 | Brow | 4 to 5 |
| 21 | Pupils | 6, over the whites |
| 22 | Eyes' whites | 6 |
| 23 | Mouth | 8 |

Its weaponsmith texture puts its eye patch in that strip too. Without these
strips, the tooltip showed a face with no eyes.

Decision: the villager's face always draws those strips, for each layer,
after the heads and before the hats, back to front as the pack's model
stacks them: whites and mouth, pupils, brow. No check for the pack: the
region is transparent in every vanilla adult villager texture (base, types,
professions, levels), so the vanilla face is unchanged, and any pack laid
out as Fresh Animations gets its features. Checked on a render with the pack
loaded: the face is then the same, pixel for pixel, as the vanilla one.
