# The entity

Technical page: what a companion is on the server.

## In game

A companion is a character of the world like a villager: it is saved where it
stands, freezes when its area unloads, never despawns, and dies like a
creature. It moves through the world as vanilla's creatures do: it finds its
way around obstacles and through doors, jumps and swims.

## How it is built

Decision: on the server, a companion is one entity, `Companion`, extending
`PathfinderMob`, the class of vanilla's creatures that find paths (villagers,
zombies, golems). It is never a `Player` on the server, never a `Mob` on the
client, and never changes class.

Why: the server entity does not have to be what the client shows. The
animation happens on the client (`02-facade.md`); the server needs an entity
that moves the way vanilla moves its creatures. Vanilla's whole movement stack
is typed `Mob` or `PathfinderMob`: the navigation (`PathNavigation`,
`NodeEvaluator`), the controls (`MoveControl`, `LookControl`, `JumpControl`),
the Brain behaviours that drive them (`MoveToTargetSink`, `LookAtTargetSink`)
and the random positions (`LandRandomPos`, `DefaultRandomPos`). As a
`PathfinderMob`, the companion uses them as they are, with no movement code of
its own. Everything a `Player` would bring on the server (a profile, a
player's scoreboard name, a player's death, a connection) is still what the
companion must not have.

Fact: Naturalist's creatures are plain `Mob`s that use vanilla's movement
untouched; their good feel comes from their client animation. For a
companion, that animation is the player animation mods on the facade.

Decision: the companion has its own entity type, `am_i_alone:companion`,
declared as `EntityType<LivingEntity>`, the closest class both sides share.
Its factory returns a `Companion` (a `PathfinderMob`) on the server and a
`ClientCompanion` (a `RemotePlayer`) on the client, split by side.

Facts, read in the 26.3 code, that follow from not being a `Player`:

- Its UUID is its entity UUID, saved and loaded by vanilla like any entity.
- Its scoreboard name is its UUID (`Entity.getScoreboardName`,
  `Entity.java:3370`): it never collides with a player's name. `Player` would
  have used its profile name (`Player.java:1672`).
- It is saved with its chunk and frozen when the chunk unloads, like any
  entity.

Decision: its attributes are a mob's: a living entity's plus `FOLLOW_RANGE`,
which pathfinding reads (`Mob.createMobAttributes`, `Mob.java:165-167`), the
attack attributes of `07-inventory.md`, and a villager's movement speed, 0.5
(`../behaviour/02-day-and-night.md`). Not a player's: a player's
waypoint transmit range would put every companion on every player's locator
bar. A player's ability to be found that way, if ever wanted, is chosen on
purpose.

### Synched data

Fact: each class numbers its synched data after its parent's
(`ClassTreeIdRegistry.java:32`). The two sides share `Entity` (0 to 7) and
`LivingEntity` (8 to 14), then differ:

| Id | Server `Companion` | Client `ClientCompanion` |
|---|---|---|
| 0 to 14 | `Entity`, `LivingEntity` | The same |
| 15 | `Mob`'s flags, a byte: left-handed, aggressive, no AI (`Mob.java:1298-1322`) | `Avatar`'s main arm, a `HUMANOID_ARM` (`Avatar.java:38`) |
| 16 | Nothing: `PathfinderMob` adds no data | `Avatar`'s skin layers, a byte (`Avatar.java:39`) |
| 17 to 20 | Nothing | `Player`'s absorption, score, shoulder parrots |

Fact: a value the client cannot read, because its serializer does not match
(`SynchedEntityData.java:118-131`) or its id does not exist there,
disconnects the client (`ClientCommonPacketListenerImpl.java:118-122`).
Vanilla sets `Mob`'s flags on its own: left-handed for 5% of mobs at spawn
(`Mob.finalizeSpawn`, `Mob.java:1085`), aggressive from attack goals,
left-handed and no AI from the save (`Mob.java:404`, `407`).

Fact: the other packets a `Mob` sends about itself cannot disconnect the
client. The entity events a mob can send are handled by the `RemotePlayer` as
by a mob, or ignored (event 20, the spawn poof). The leash packet is ignored
by a `RemotePlayer`, which is not `Leashable` (`ClientPacketListener.java:1161`).
Attributes come from the shared type, and `FOLLOW_RANGE` is not syncable.

Decision: the companion declares no synched data of its own, and the server
never sends a companion's id 15 or above. One mixin on `ServerEntity` removes,
for a companion, every synched data entry from id 15 on from the lists both
packets that carry them are built from: the non-default values kept for the
pairing packet, when a client starts tracking it (`getNonDefaultValues`), and
the dirty values of each change (`packDirty`). A list left empty becomes null,
for which vanilla sends no packet: a change to `Mob`'s data alone sends
nothing. The limit is `LivingEntity`'s last id plus one, read from vanilla
rather than written as 15.

Why a mixin: it closes the whole family of disconnections in one place:
vanilla's flags, those of later versions, and data another mod would add to
`Mob` or `PathfinderMob`. It is surgical: one class, the three calls in
`ServerEntity` that read those lists, entries removed only for a companion.

Decision: a test fails if the filter stops applying: a companion with
left-handed, aggressive and no AI set, seen by a client of a dedicated
server, keeps the client connected; a change to `Mob`'s data alone, and a
companion with only `Mob`'s data set, send no data packet. The mixin requires
its three injection points, so a version that moves them fails at launch.

Decision: the client decides for itself what it needs from ids 15 and 16:
the skin layers are set in `ClientCompanion`'s constructor, and the main arm is
the client's default (`02-facade.md`).

### `Mob`'s defaults

Fact, read in the 26.3 code: `Mob` brings defaults that contradict the
design. `Companion` neutralises each of them.

| `Mob` default | What it would do to a companion | Decision |
|---|---|---|
| Despawning (`Mob.checkDespawn`, `Mob.java:681-703`; `removeWhenFarAway` answers true) | Discard it far from players, with everything it carries. The persistence flag lives in the save (`Mob.java:396`): a save written without it loads despawnable | Always persistent: `requiresCustomPersistence` answers true and `removeWhenFarAway` false, declared by the class, not by the save |
| Death loot (`Mob.dropCustomDeathLoot`, `Mob.java:883-905`) | Drop each equipment slot only by its drop chance (8.5% by default, `DropChances`), with random durability, through `spawnAtLocation` | Overridden without `Mob`'s part: every item goes through the companion's own drop (`07-inventory.md`) |
| A lead (`Mob` is `Leashable`, `Mob.java:100`; `canBeLeashed` answers true for anything that is not an `Enemy`, `Mob.java:1279`) | A sneaking player could leash it | Refused (`canBeLeashed` answers false) until leads are decided |
| Name tag and spawn egg (`Mob.interact`, `Mob.java:1142-1163`) | A spawn egg of its type would spawn an offspring | The companion answers the click itself and passes it on only for a sneaking player (`08-screen.md`); no spawn egg exists for its type |
| One size for every pose (`Avatar.POSES` is protected, `Avatar.java:24`) | Standing height while crouching, swimming, gliding or sleeping | `Avatar.POSES` copied into `Companion` |
| Left-handed for 5% at spawn (`Mob.finalizeSpawn`, `Mob.java:1085`) | Saved as `LeftHanded` (`Mob.java:381`) while it is right-handed everywhere: `getMainArm` answers right, as its client player | Cleared after `Mob`'s `finalizeSpawn` |
| Attributes (`Mob.createMobAttributes`) | Missing `FOLLOW_RANGE`, which pathfinding reads | Registered (above) |

Question: whether a companion takes a lead, and how a name tag and a spawn
egg act on it, now that `Mob` handles them. Until then, it refuses a lead and
answers the click itself.

### Mods that act on every `Mob`

Fact, from a scan of the 81 jars of grimoire-et-sortileges: no mod adds
synched data to `Entity`, `LivingEntity`, `Mob`, `PathfinderMob`, `Avatar` or
`Player` (only to `AbstractHorse`, `Strider` and `Spider`). Nothing despawns,
throttles, scales or equips every `Mob`. The server-side mods that act on any
`Mob`:

| Mod | What it does to a `Mob` | For a companion |
|---|---|---|
| My Nether's Delight (Poaching enchantment) | Captures the death drops that go through `Entity.spawnAtLocation` for a `Mob` | Nothing: the companion's drop adds its items with `addFreshEntity`, and `Mob.dropCustomDeathLoot` is overridden |
| Better Horses (cart) | Neutralises a `Mob` passenger's attacks, and unloads it on a sneak-click | To decide |
| Naturalist | Rats do not sleep near a `Mob` that is not a rat | Cosmetic |
| Salt's Animal Farm | Counts it as crowding | Cosmetic |

Question: what a companion in a Better Horses cart should do: whether its
attacks stay neutralised, and whether a sneak-click may unload it.

### Checked in game

Fact (prototype on branch `spike/companion-mob`, not merged), checked by the
side matrix and by client game tests on a real dedicated server, then by hand
with Fresh Animations and its Player Extension, Not Enough Animations,
Touch'n Motion, Better Combat, the Player Animation Library, EMF and ETF:

- no disconnection with left-handed, aggressive and no AI set, across chunk
  unload and reload and a relog, with the animation mods loaded;
- the body follows the head while standing, with no snap when a client tracks
  it again (`02-facade.md`);
- walking is smooth, with no jitter from the velocity packets;
- it survives a reload, and does not despawn at 150 blocks where a control
  zombie does;
- old saves, written as an `Avatar`, load: `Mob`'s keys are read with
  defaults.

Fact (same prototype): what it showed that the design must take in:

- the living entity's default `MOVEMENT_SPEED`, 0.7, makes a mob walk about
  three times as fast as a zombie (0.23): set to a villager's, 0.5
  (`../behaviour/02-day-and-night.md`);
- a walking companion leaves the reach of its open screen, and the screen
  closes: it stops while a player has its screen open
  (`../behaviour/02-day-and-night.md`);
- the head yaw is not saved, as for any vanilla mob.

### Risks

| Risk | Consequence | Mitigation | Residual |
|---|---|---|---|
| A value from id 15 on reaches a client: a vanilla flag, a later version's data, a mod's data on `Mob` | The client is disconnected | The `ServerEntity` filter on the lists both packets are built from; the test with every flag set | A path that sends synched data outside `ServerEntity` (none known) |
| A port moves the filter's injection points | The filter is gone, and disconnections come back | The mixin requires its three points: launch fails; the test fails | None |
| A port adds data to `Entity` or `LivingEntity` | Ids shift on both sides; a fixed limit would cut the new shared value or let `Mob`'s through | The limit is read from `LivingEntity`'s last id | None |
| The body stays on `yRot` while the head turns | Head up to 180° off the body | `ClientCompanion.tickHeadTurn` as vanilla's mobs (`02-facade.md`) | None seen |
| Despawning | The companion and its inventory are lost | Persistent by class | None |
| `Mob`'s death loot | Items lost or damaged; Poaching captures them | `dropCustomDeathLoot` overridden; own drop with `addFreshEntity` | None |
| A mod acting on every `Mob` | Behaviour nobody designed | Scan of the pack | Better Horses' cart to decide; mods outside the pack not checked |
| `Mob`-only interactions | Leashed, or an offspring from a spawn egg | Lead refused; the click handled by the companion | Lead, name tag and spawn egg to decide |
| Old saves written as an `Avatar` | Load failure | `Mob`'s keys read with defaults | None (checked) |
| The default movement speed | Walks three times as fast as a zombie | A villager's speed, 0.5 (`../behaviour/02-day-and-night.md`) | None |
| A walking companion leaves its screen's reach | The screen closes | It stops while a player has its screen open (`../behaviour/02-day-and-night.md`) | None |
| A standing companion's `deltaMovement.y` is -0.078 on the client (its type tracks deltas, the player type does not) | None seen in game | None | To watch |

### Ruled out

| Option | Why |
|---|---|
| Staying an `Avatar`, with a motor of its own | Vanilla's movement is typed `Mob`: the motor would be a copy of vanilla's navigation retyped on `LivingEntity` (Citizens2 keeps 600 to 900 lines of it), maintained at every port |
| A hidden proxy `Mob` that computes the paths | A hidden helper entity, with everything it must be hidden from |
| A motor without pathfinding | Fails at obstacles and doors |
| A `Mob` on the client too, drawn with the player model | The player animation mods do not animate it (`02-facade.md`) |
| Sending the companion as vanilla's player type, with a player-info entry (Polymer and Taterzens) | A Tab entry per companion (leaks reported), a profile, and a mixin library that rewrites the type and filters the data |
| Overriding the setters of `Mob`'s flags instead of the filter | Covers only vanilla's known flags, not later versions' nor other mods' |

Fact, from a survey of other mods: a server `Mob` with a client player is the
usual pattern for player-shaped NPCs that move (Taterzens through Polymer,
which rewrites the type to vanilla's player type and filters the synched data
by id and serializer in a mixin on `ClientboundSetEntityDataPacket`;
DisguiseLib); both need a player-info entry per NPC. Citizens2 uses a fake
`ServerPlayer` and a fork of vanilla's navigation. Easy NPC, Guard Villagers,
Human Companions, Villager Recruits and MCA are `Mob`s drawn with a humanoid
model, which the player animation mods do not animate. None fixes the body
rotation on the client; Taterzens and Citizens force `yRot` on the server and
still have rotation bugs in their trackers (Taterzens #50, #53).
