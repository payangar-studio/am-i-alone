# The companion's screen

## In game

A right-click on a companion opens its screen: everything a player does with
it goes through there.

Decision: the screen is drawn with the mod's textures, in vanilla's style,
and has pages under tabs, as the creative inventory (the user's choice, from
the textures they drew):

| Tab | What it shows | Who sees it |
|---|---|---|
| Info | Its armor, its 3D view and its designated weapons; in the dark panel, its name, its armor and health bars, and its mode (a list to pick from) once the modes exist | Whoever opens the screen |
| Inventory | Its storage | Whoever opens the screen |
| Debug | As Info, with debug options under the bars: its owner, later changing it; its opinion of the player looking (`../ownership/02-reputation.md`), live | An operator holding the companion debug stick (`../debug/00-overview.md`) |

Decision: the layout of the Info and Debug tabs (`gui/container/companion`):

- At the top left, its armor slots, its view in 3D and, right of the view,
  its two designated weapon slots on the two lower rows.
- At their right, a dark panel: its name as the heading, with an icon of its
  group (pink for a woman, blue for a man; a name too long for the panel ends
  with "…"); right under the name, its armor and health bars; under the last
  row of hearts, the tab's content.
- Below, the player's inventory, centred, without a label.

Decision: the dark panel scrolls with the wheel when its content outgrows it,
many rows of hearts for instance, without a scrollbar (the user's choice:
vanilla has no track for the creative scroller outside the creative
texture). The content scrolls as a whole, the name included.

Decision: the open tab's name is the screen's title, on a label above the
window, centred, drawn as the window's own border and joined to it as
vanilla's tabs are (`companion/title`). The window keeps one size on every
tab: a title inside it would have made the Inventory tab taller.

Decision: out of the window, at its top right corner where the player's
inventory shows the effects, on every tab, "Show in world", the companion's
home as a compass button (`../behaviour/04-home-on-screen.md`).

Decision: the Inventory tab (`gui/container/companion_inventory`) shows its
storage where the Info tab shows the companion: 4 rows of 9, as a chest. The
player's inventory stays at the same place on every tab, so that switching
tabs moves nothing under the cursor. The armor and the designated weapons are
on the Info and Debug tabs only.

Decision: the tabs are vanilla's creative tabs under the window
(`container/creative_inventory/tab_bottom_*`), left to right: Info,
Inventory, Debug. Each shows a 16 by 16 icon of the mod in colour, as
the creative tabs show items (a note with a portrait, an open chest after the
"plenty" pottery pattern, a wrench), and its name as a tooltip. The
screen remembers its tab for the session: it opens again on it.

Decision: the companion's attributes are not shown (the user's decision,
2026-12-12): the panel of the first version is gone, with its data.

Decision: the Info tab does not show the owner. Only its owner opens that
screen, so the line told them nothing; the owner shows on the Debug tab
only.

Decision: the screen shows only what works. Until the modes exist, the
Info tab has no mode list; until the owner can be changed, the Debug tab
only shows the current owner and the companion's opinion of the player looking at it.

Decision: the opinion reaches the client through a data slot of the menu,
synced each tick while the Debug tab exists: rumours never reach clients
otherwise (`../ownership/02-reputation.md`).

Decision: the mode is a list: a click opens the possible modes, one is picked
(`../ownership/`). The modes themselves are not designed yet.

Decision: the gestures, whatever the player holds:

| Gesture | What happens |
|---|---|
| Right-click | Opens the screen for its owner; opens the recruitment screen when it has no owner (`../ownership/01-recruitment.md`); for anyone else, nothing |
| Sneak and right-click | The held item acts as on any entity (a name tag renames it, a splash potion is thrown) |
| Right-click with the companion debug stick in the clicking hand, as an operator | Opens the screen with the Debug tab, whoever owns the companion; for anyone else, or in the other hand, the stick is any item |

Decision: a companion cannot be leashed. As a `Mob` it is `Leashable`
(`Mob.java:100`); it refuses a lead (`canBeLeashed` answers false) until leads
are decided (`01-entity.md`).

Until a player recruits it (`../ownership/01-recruitment.md`), a companion
has no owner, so only the debug stick opens its screen.

Decision: the health and armor bars look and behave exactly as the player's
own in the HUD: the same hearts (half hearts, rows, hardcore, poisoned,
withered, frozen, absorption, the blink when hit and the bounce of
regeneration) and the same armor icons. They follow the companion live: a hit
while the screen is open takes the hearts away as on the player's bar. A
resource pack that retextures them applies.

Decision: mods that change how the HUD draws hearts or armor (Overflowing Bars,
Colorful Hearts) do not apply to the companion's bars. A compatibility with
Overflowing Bars comes later, as an optional adapter.

## How it is built

### One menu, tabs on the client

Decision: the screen is one container menu, the one of the inventory screen
grown (`07-inventory.md`): armor, designated weapons, storage and the player's
inventory are its slots. Switching tabs closes nothing:
the item held on the cursor stays, and the view does not move.

Decision: the server knows the open tab. The client tells it with vanilla's
menu button packet (`ServerboundContainerButtonClickPacket`, which the server
checks against the open menu and its validity before calling
`clickMenuButton`, `ServerGamePacketListenerImpl.java:2046-2059`). The storage
slots take and give nothing on the server unless the Inventory tab is open,
and the armor and designated weapon slots nothing while it is. Shift-click
from the player's inventory goes to the storage on the Inventory tab, to the
armor and weapon slots on the others.

Fact: hiding a slot (`Slot.isActive`) only acts on the client's drawing and
hover (`Slot.java:92-94`, `AbstractContainerScreen.java:133,223,268`); the
server's clicks, shift-click and double-click gathering ignore it. Without the
checks above, a modified client would reach the storage from the Info tab.

Decision: the Debug tab exists only when the server opened the screen with the
debug stick: the server decides it when it opens the menu and sends it with
the companion's entity id (Fabric's `ExtendedMenuType`). The menu's validity
adds: whoever opened it without the stick must still be the owner.

Fact: slot positions are fixed once the menu is built, so the storage slots
sit where the armor, the view and the weapons are, and only the open tab's
slots are active.

### Opening

Decision: the companion answers the right-click itself (`interact`), before
any item: it opens the screen for its owner, the recruitment screen when it
has no owner, and lets the click pass when the
player sneaks, or holds the debug stick with the gamemaster permission. The debug stick opens the screen with
the Debug tab from its own `interactLivingEntity`, which vanilla calls when the
entity let the click pass (`Player.java:806-842`).

### Health and armor bars

Fact, read in the 26.3 code: vanilla draws the player's hearts and armor in
private methods of `Hud` (`extractHearts`, `extractArmor`, `Hud.java:817-896`),
tied to the camera player and to the HUD's position. Fabric API wraps their
call sites in the HUD (`HudMixin`); Overflowing Bars and Colorful Hearts
replace those HUD elements and draw for the camera player only.

Decision: the screen draws the bars itself, with vanilla's sprites
(`minecraft:hud/heart/*`, `minecraft:hud/armor_*`) and vanilla's rules (rows,
row height, absorption, heart types, hardcore, low-health wobble, regeneration
bounce, blink), its own blink state kept by the screen.

Fact: what a client knows of a companion for the bars:

| Data | Reaches the client | By |
|---|---|---|
| Health, max health | Yes | Synched health; `MAX_HEALTH` is a synced attribute (`Attributes.java:65-70`) |
| Armor value | Yes | `ARMOR` is a synced attribute, with the equipment's modifiers applied on the server (`AttributeMap.java:26-31`) |
| Frozen | Yes | Synched data (`Entity.java:280`) |
| Hit (blink) | Yes | `ClientboundDamageEventPacket` to the clients that see it (`ServerLevel.java:1203-1205`) |
| Effects (poison, wither, regeneration) | No | Vanilla sends them to the player concerned and to riders only (`LivingEntity.java:1074-1079`) |
| Absorption | No | Only `Player` syncs it, as synched data a companion cannot declare (`01-entity.md`) |

Decision: the companion sends its effects to the clients that see it, with
vanilla's own packets (`ClientboundUpdateMobEffectPacket`,
`ClientboundRemoveMobEffectPacket`), when an effect is added, updated or
removed, and all of them when a client starts seeing it. Fact: the client
applies them to any living entity (`ClientPacketListener.java:1746-1758`,
`1902-1906`).

Decision: its absorption travels as a Fabric synced attachment, as its
identity does (`04-identity.md`).

Ruled out:

| Option | Why |
|---|---|
| A hub screen whose Inventory button opens another screen | Each switch goes through the server and recentres the cursor; the item held on the cursor goes back to the inventory |
| The inventory first, with the orders as buttons beside the slots (most companion mods) | The screen must welcome modes and other features; the inventory is one part of it |
| Drawing the HUD's own health and armor elements for the companion | Only possible as a workaround: swapping the camera entity at each frame, Fabric's internal classes, vanilla's private methods by reflection. Overflowing Bars and Colorful Hearts keep their blink and displayed health in one shared object, so the companion's bar and the player's own would disturb each other |
| Mode buttons (Follow, Stay) | Replaced by a list: the modes will grow |
| A drawer sliding out of the window's edge, with the storage and the attributes, under tabs above the window (the first version) | Replaced by the textured pages and the creative tabs, the user's choice once they drew the textures |
| A title band inside the window, 11 pixels taller on every tab | The user preferred the label above, which leaves the window as it is |
| Three rows of storage, to make room for a title | Takes 9 slots from the companion |
| The storage as a second window beside the first | Two windows side by side; the tabs keep one window, and the player's inventory in place |
| A panel of its attributes, filled by data | Dropped by the user: the screen shows no attributes |
| A tall 3D view over the whole height, or the bars in the right column | Tried on mockups: the view out of proportion with the rest, the bars misaligned |
