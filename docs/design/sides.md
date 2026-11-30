# Sides

Technical page, for the whole mod.

## How it is built

`mod.toml` (this project's description of the mod, from which the build writes
`fabric.mod.json`) sets `both-required`: the mod runs on the server and on the
client.

| Side | What runs there |
|---|---|
| Server | The companions (`Companion`, a `PathfinderMob`), their Brain and vanilla's movement, their beds, the tickets of following companions, saving; who owns a bed |
| Client | The facade of each companion (`ClientCompanion`, a `RemotePlayer`), drawn by the player renderer; its skin layers, main arm and body rotation, which the server does not send; the bed tooltip |

Decision: the server entity is not what the client shows. Both build from
the same entity type; they share only the classes up to `LivingEntity`, and
so only the synched data of those classes, ids 0 to 14
(`companion/01-entity.md`).

What crosses from the server to the client:

| What | When | What for | Detail |
|---|---|---|---|
| Spawn packet, type `am_i_alone:companion` | A companion comes into view | The client builds a `ClientCompanion` | `companion/02-facade.md` |
| Synched data, ids 0 to 14 (`Entity`, `LivingEntity`); from 15 on, filtered out in `ServerEntity` | Then, and on every change | Health, pose, the hand in use, the bed it sleeps in | `companion/01-entity.md`, `behaviour/02-day-and-night.md` |
| Position, rotation, head rotation, velocity (vanilla's entity tracking) | Then, and while it moves | The facade moves and looks where the companion does; the client computes its body rotation | `companion/02-facade.md` |
| Identity (synced attachment) | Then, and on every change | Name and skin variant on the facade | `companion/04-identity.md` |
| Skin variants (registry) | When a client joins | The textures a skin variant names | `companion/04-identity.md` |
| Equipment (`ClientboundSetEquipmentPacket`) | When it comes into view, and on every change | Its armor on the facade | `companion/07-inventory.md` |
| Effects (`ClientboundUpdateMobEffectPacket`, `ClientboundRemoveMobEffectPacket`) | When it comes into view, and when one is added, updated or removed | The heart types of its health bar | `companion/08-screen.md` |
| Absorption (synced attachment) | When it comes into view, and on every change | The absorption hearts | `companion/08-screen.md` |
| Its screen's menu (opening with the entity id and the debug flag, then vanilla's slot sync) | When a player opens its screen, then on every change | The screen, its slots | `companion/08-screen.md` |
| Its attribute values (a message of the mod) | While its screen is open: at opening, then when one changes | The attributes panel | `companion/08-screen.md` |
| `BedOwnerInfo` (a message of the mod): a bed's head, and its owner if found, a companion or a villager | In answer to `BedOwnerRequest`, at most every few ticks per player | The bed tooltip | `behaviour/03-bed-tooltip.md` |

What goes from the client to the server:

| What | When | What for | Detail |
|---|---|---|---|
| Vanilla's container clicks | A player moves items in the companion's screen | Its armor, designated weapons, storage | `companion/07-inventory.md` |
| Vanilla's menu button packet | A player switches tabs or opens, switches or closes the drawer | The server knows the open tab and drawer panel | `companion/08-screen.md` |
| `BedOwnerRequest` (a message of the mod): a bed's head | The crosshair lands on a bed, then every second while it stays; only if the server has the channel | Who owns that bed | `behaviour/03-bed-tooltip.md` |
