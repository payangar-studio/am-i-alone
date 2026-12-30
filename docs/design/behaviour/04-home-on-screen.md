# Home on the screen

What the owner sees of their companion's home on its screen, and how they find
that bed in the world.

## In game

The need (from the user): managing a companion. Its owner checks on its
screen that it has a home, and that it is the right bed. Later, the same place
on the screen lets them choose the bed (`01-home.md`, "Later: a player
choosing the bed").

Decision: the home is a single icon button out of the companion's window,
at its top right corner, where the player's inventory shows the effects
(`../companion/08-screen.md`), on every tab: "Show in world", a vanilla button
showing a plain compass whose needle points at the bed, live, as the compass
in the player's hand points at its target. Without a home, or with the bed in
another dimension, the needle spins without ever settling, as a compass does
in the Nether, and the button is greyed out. The dark panel has no home line
and no house icon (the user's choice, in game, 2026-12-13).

Decision: hovering the button tells everything about the home, in its
tooltip:

| Case | Tooltip |
|---|---|
| A home | "Home"; the bed's distance from the player in blocks, or the dimension's name when it is in another; its coordinates as vanilla's F3 writes a block position, `x, y, z`; then "Show in world" in yellow, or in red why the button is greyed out |
| No home | "No home" |

Why there (reasoning given with the user): the compass says at a glance
whether it has a home (a still needle) and where (the direction), without
taking room in the panel; the details are one hover away. Choosing a bed
later happens in the world, on the bed.

Decision: "Show in world" works only when the bed's chunk is loaded on that
player's client. Otherwise the button is greyed out and its tooltip says why
(too far, or in another dimension).

Decision: pressing it closes the screen, then plays the effect for the player
who pressed it only, for 10 seconds, a fixed time, as the glowing of a
spectral arrow:

- the bed glows as a glowing entity does (the Glowing effect's outline), in
  white, seen through walls;
- the locator bar shows a waypoint on the bed, with an icon of a bed tinted in
  the bed's colour.

Fact: a container screen does not pause the game, but it darkens the world
behind it with a gradient from `0xC0101010` to `0xD0101010`
(`AbstractContainerScreen.java:541-546`, `Screen.java:425-427`, `:474`): an
effect played behind it would hardly be seen. Hence the screen closes.

Fact: the locator bar shows a waypoint only within 60 degrees of where the
player looks (`LocatorBar.java:56`), never writes the distance
(`WaypointStyle.java:45-64`), gives way to the experience bar for 100 ticks
after an experience change (`Hud.java:1309-1326`), and is turned off by the
`locator_bar` gamerule (`GameRules.java:45`). The glow does not depend on it.

Fact: vanilla shows coordinates in chat whatever `reduced_debug_info` says
(`LocateCommand.java:59`, `:175`); the gamerule hides only F3 and its debug
keys (`DebugScreenEntry.java:10-11`, `KeyboardHandler.java:203`, `:214`,
`:308`). Showing the bed's coordinates in a tooltip does not go against it.

Ruled out:

| Option | Why |
|---|---|
| A "Home" tab | Tabs are kept for real changes of page (`../companion/08-screen.md`); this one would hold one line |
| A home line in the dark panel: a house icon, the distance, the button at its end (the first version) | The user moved it all to the button out of the window, once seen in game |
| A slot-like badge under the weapon slots, showing the bed | It looks like an item slot: players would try to put a bed in it. "Show" would hide behind a click on it |
| The bed's outline as vanilla's block selection lines | Hidden behind walls, as vanilla's selection is; drawn through walls it no longer looks vanilla |
| Vanilla's `Gizmos` cuboid | Only debug renderers and the structure block's frame use it: it reads as a tool |
| Particles only (wax-like sparks on the bed, a `trail` from the player to the bed) | Not an outline: they say "something happened here", not "this bed" |
| Showing it permanently, or until the player reaches the bed | The user chose a fixed time |

Decision: the effect starts with the sound of a lodestone compass binding to
a position (`item.lodestone_compass.lock`, `CompassItem.java:53`), played for
that player only, at the companion: the sound comes from whoever the player
was looking at, while the glow and the waypoint point away to the bed.

Fact: the locator bar draws no text, whatever the player does: only its
background, the waypoints' sprites and an arrow up or down
(`LocatorBar.java:41-88`). The only text there is the experience level, drawn
by the experience bar (`ContextualBar.java:35-43`). Decision: the mod adds
none.

Fact, proven by a spike (throwaway branch, client gametest screenshots, then
played in game by the user, with and without Sodium 0.9.2): the white glow on
both halves of the bed, seen through a wall; the tinted bed icon on the
locator bar; both gone after 10 seconds. The user validated the look and the
sound.

## How it is built

Decision: the client plays everything the player sees: the sound and the glow
start on the client when the button is pressed, since it knows the bed from
the home message. The server only adds the waypoint. The press reaches it
through vanilla's menu button packet (`ServerboundContainerButtonClickPacket`,
`clickMenuButton`), as the screen's tabs do
(`../companion/08-screen.md`).

### The compass

Fact: a compass carrying the `lodestone_tracker` component points at the
tracker's target; with no target, or a target in another dimension, its
needle spins at random (`CompassAngleState.java:75-79`, `:106-111`). Drawn on
a screen with `graphics.item`, its owner is the local player, so the needle
follows the player's position and view and wobbles as in the hand
(`GuiGraphicsExtractor.java:876-877`, `CompassAngleState.java:58-73`). The
tracker gives the compass the enchantment glint (`CompassItem.java:30-32`).

Decision: the button draws a compass stack built on the client, with a
`LodestoneTracker` on the bed's head (or no target without a home), not
tracked, and `enchantment_glint_override` set to false so that it looks like
a plain compass. The server never sees that stack.

### What the client knows

Decision: while the screen is open, the server sends the companion's home: its
position, its dimension and the bed's block, again when it changes; or that it
has none. As the attributes do (`../companion/08-screen.md`): `HOME` lives in
the companion's Brain on the server (`01-home.md`).

Decision: the client decides the rest from what it has: the distance from its
player, and whether the bed's chunk is loaded in its own level, which is
exactly "loaded on that player's client".

### The glow

Fact, read in the 26.3 code, not yet seen in game: a mod can make a block glow
without a mixin. On Fabric's `LevelRenderEvents.COLLECT_SUBMITS`, it submits
each half of the bed as outline only (`BlockModelRenderState.submitOnlyOutline`,
`BlockModelRenderState.java:126-130`), translated by the camera as vanilla
does (`LevelRenderer.java:1052-1056`). The outline post-effect runs as soon as
anything sits in the outline phase, not only for glowing entities
(`LevelRenderer.java:206`, `FeatureRenderDispatcher.java:295`), and draws with
no depth, through walls (`LevelRenderer.java:695`). The colour is given per
submit; white is the colour of an entity with no team
(`EntityRenderer.java:242`).

Decision: the glow stops after 10 seconds, or earlier when the block is no
longer a bed or the player leaves the dimension.

Fact, proven by the spike: Sodium 0.9.2 draws the glow unchanged.

### The waypoint

Fact: the server can send one player a waypoint on a fixed position, with a
style and a colour of its own, through public API
(`ClientboundTrackedWaypointPacket.addWaypointPosition`,
`ClientboundTrackedWaypointPacket.java:30-40`; `Waypoint.Icon`,
`Waypoint.java:51-55`). A style is a client resource,
`waypoint_style/<id>.json`, whose sprites sit under `hud/locator_bar_dot/`
(`WaypointStyleManager.java:18`, `WaypointStyle.java:18-29`). A waypoint
within 3 blocks of an entity with the same UUID snaps to it
(`TrackedWaypoint.java:288-294`): it takes a fresh UUID.

Decision: the server adds the waypoint, as a `WaypointTransmitter` of the mod
registered with the level's waypoint manager (`trackWaypoint`), which connects
to the player who pressed the button only, and removed after 200 ticks
(`untrackWaypoint`). The manager keeps vanilla's handling: no connection while
the `locator_bar` gamerule is off (`ServerWaypointManager.java:101-118`), a
disconnection when the player leaves the level (`ServerLevel.java:2057`). Raw
packets would bypass it (`MinecraftServer.java:2088-2095`). Proven by the
spike.

Decision: the waypoint's style is the mod's, `waypoint_style/bed.json`, one
sprite of a bed, 9 by 9, grey shades with a black outline as vanilla's dots,
so that the tint gives it the bed's colour (`DyeColor.getTextureDiffuseColor`).
The whole sprite takes the tint, pillow included.
