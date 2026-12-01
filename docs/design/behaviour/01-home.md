# Home

A companion's home is a bed, which it claims and checks as a villager does,
except that a player sleeping in it, or a bed out of reach, never takes it
away.

## In game

Decision: a companion's home is a bed, exactly as a villager's. On its own, it
claims the closest free bed within 48 blocks that it can walk to. A bed has one
owner; when two claimants name the same bed (a known limitation, below),
whoever sleeps in it keeps it.

Decision: a companion takes a free bed whether villagers sleep in that village
or not. A villager who has no bed yet may find the free beds taken by
companions: accepted.

Decision: a companion with no free bed around has no home. It wanders, as by
day, and keeps looking: once a bed is placed or freed within reach, it takes
it.

Decision: a companion checks its bed as a villager does, at night only, once
within 16 blocks of it. It loses the bed when the bed is broken, or when it
finds the bed occupied by anything but a sleeping player. Unlike a villager,
it keeps it otherwise:

| What happens | A villager | A companion |
|---|---|---|
| The bed is broken | Loses it that night | Loses it that night, and looks for another |
| The bed is broken and placed again at the same spot | Keeps it, while the new bed's ticket is free for anyone | The same |
| A villager sleeps in it | Loses it, and leaves the ticket to the sleeper | The same |
| Another companion sleeps in it | Loses it, and frees the ticket | Loses it, and leaves the ticket to the sleeper |
| A player sleeps in it | Loses it, and frees the ticket | Keeps it; it cannot lie down until the player gets up |
| Anything else occupies it: another mob asleep in it (a mob of another mod), or the bed marked occupied with nobody inside | Loses it, and frees the ticket | The same |
| It cannot reach the bed for a minute (1200 ticks) | Loses it | Keeps it, spends that night without it, and tries again the next night (`02-day-and-night.md`) |
| It is in another dimension | Loses it | Keeps it, and spends the night without it (`02-day-and-night.md`) |
| It dies | The bed is freed | The bed is freed |

Decision: whoever sleeps in a bed keeps it. When a companion comes to its bed
at night and finds a villager or another companion already asleep in it, it
gives the bed up to the sleeper and looks for another. A sleeping player never
makes it lose its bed: a player does not own beds the way villagers do.

Decision: only a sleeping player lets a companion keep a bed it finds
occupied. Anything else in it (a mob of another mod that sleeps in beds, or
nobody at all under an occupied flag left behind) makes it forget the bed and
free the ticket, as a villager does. Otherwise it would keep a bed it can never
lie down in, every night.

Fact, accepted (known limitation): a bed broken and placed again keeps its
owner, but its ticket is free, so another claimant (a villager, or a companion)
can take it, by day or while the owner is away. The bed then has two owners
until, one night, one of them finds the other asleep in it. Vanilla has the
same gap between villagers.

Decision, intended: a player cannot wake a sleeping companion by clicking its
bed: the bed answers "This bed is occupied", as for a bed where another
player sleeps. Vanilla only kicks villagers out. A companion's bed is its
own, as a player's is.

Fact, accepted: a claimed bed makes its area a village, as a villager's bed
does. A player with Bad Omen there starts a raid, and zombie sieges can
happen there.

Examples:

- A companion summoned in a village with three beds, two of them taken by
  villagers, claims the third within a couple of seconds.
- A player sleeps in that bed for a night. The companion stands beside it,
  then lies down once the player gets up. It still owns the bed in the
  morning.
- The player breaks the bed by day. The companion keeps strolling around the
  spot until dusk, then forgets the bed on its way home, and claims another
  free bed if there is one.
- The player breaks the bed and places it again where it was. The companion
  keeps it and sleeps in it that night. A villager without a bed may claim the
  new bed in the meantime; that night, the first of the two to lie down keeps
  it, and the other gives it up.
- A mob of another mod lies down in the companion's bed. That night the
  companion finds it there, forgets the bed, frees it, and looks for another.

## How it is built

### Claiming a bed

Decision: the companion claims its bed with vanilla's `AcquirePoi` on
`PoiTypes.HOME`, the same behaviour, the same bed test and the same memory
(`MemoryModuleType.HOME`) as a villager (`VillagerGoalPackages.java:57`). It
runs in the core activity, only while `HOME` is empty.

Fact, how `AcquirePoi` works (`AcquirePoi.java:61-116`):

1. Every 20 to 40 ticks (`:71-80`), it lists the closest free beds within 48
   blocks (`SCAN_RANGE`, `:28`), at most 5 (`:96-99`), and keeps those that
   pass the bed test: a bed of the tag `villagers_can_sleep_on_bed`, nobody
   lying in it (`VillagerGoalPackages.java:64-67`).
2. It asks the navigation for one path to any of them (`:102`, `:125-138`).
3. If the path reaches a bed, it takes the bed's ticket and writes the bed in
   `HOME` (`:103-111`).
4. Otherwise it remembers those beds and tries them again later, with a
   growing, jittered delay (`:113-115`).

Fact: the bed is a point of interest of type `home`, on the bed's head only
(`PoiTypes.java:47-51`), with one ticket (`PoiTypes.java:115`). Taking the
ticket is what keeps a second claimant away: `AcquirePoi` lists only points
that still have a free ticket (`PoiManager.Occupancy.HAS_SPACE`,
`AcquirePoi.java:97`).

Fact: both halves are saved. `HOME` is saved with the companion's Brain
(`MemoryModuleType.java:34` has a codec; `LivingEntity.java:757`, `:821`),
the ticket with the point of interest (`PoiRecord.java:29-31`).

Decision: no entity event when it claims a bed (`Optional.empty()`). A
villager sends event 14, green particles (`Villager.java:698`), which a
client's player, the companion's facade, does not handle.

### Keeping it

Fact: vanilla's villager loses its bed through two behaviours:

| Behaviour | When it forgets the bed | Where |
|---|---|---|
| `ValidateNearbyPoi` (rest, `VillagerGoalPackages.java:128`) | Within 16 blocks: the point of interest is gone; or the bed is occupied while the villager is not sleeping. A sleeping `Villager` in it keeps the ticket; anyone else (a player, a companion) has the ticket freed too | `ValidateNearbyPoi.java:26-35`, `:45-53` |
| `SetWalkTargetFromBlockMemory` (rest) | The bed is in another dimension, or unreachable for longer than 1200 ticks (`VillagerGoalPackages.java:127`), or 1000 tries find no position towards it; it frees the ticket | `SetWalkTargetFromBlockMemory.java:28-53` |

Decision: the companion uses neither, but copies of both:

- `ValidateHome`, a copy of `ValidateNearbyPoi` in the rest activity, at the
  same place (priority 3, before `SleepInBed`). Within 16 blocks of the bed and
  in its dimension, so it never loads a far chunk, it reads the bed's position
  only:
  - the point of interest is gone (`PoiManager.exists`): it forgets `HOME`
    (and `home_out_of_reach`, `02-day-and-night.md`);
  - the bed is occupied (`BedBlock.OCCUPIED`) while the companion is not
    sleeping; it looks at who sleeps in the head's block, as vanilla:
    - a `Villager` or another companion: it forgets `HOME` and leaves the
      ticket taken, the sleeper's;
    - a player: nothing changes;
    - anyone else, or nobody: it forgets `HOME` and frees the ticket
      (`PoiManager.release`), as vanilla does for a sleeper that is not a
      `Villager` (`ValidateNearbyPoi.java:32-35`). The point of interest
      exists at that point, which is vanilla's guard: the check for a broken
      bed comes first.
- its own copy of `SetWalkTargetFromBlockMemory`, which walks it to its bed
  and never releases it: a bed in another dimension, or out of reach for a
  minute, ends the walk home for the night instead, and the companion spends
  it as one without a bed (`02-day-and-night.md`). The vanilla one is typed
  `Villager` anyway (`SetWalkTargetFromBlockMemory.java:14`).

Fact: `PoiManager.exists` reads the one section that holds the position
(`PoiManager.java:186-188`). The ticket has no such query: a count of taken
tickets goes through `getInSquare`, which walks `floorDiv(radius, 16) + 1`
chunks around the position over every section height, even at radius 0
(`PoiManager.java:87-93`, `:101-107`): 3 by 3 chunks, about 216 sections.

Ruled out:

| Option | Why |
|---|---|
| Read the ticket, so that a bed broken and placed again (a new point of interest, its ticket free) counts as a new bed and is forgotten | Only a range query reads a ticket: about 216 section lookups, every tick, for each companion within 16 blocks of its bed. The case it settles is rare, and the first-sleeper rule settles it at night |
| Check by day too, every tick within 16 blocks | A villager checks at night only; by day the companion strolls around a broken bed's spot until dusk, which is harmless |

Fact: a bed broken and placed again is a new point of interest with its one
ticket free: breaking the bed removes its point of interest
(`PoiManager.remove`), placing one adds a fresh record (`PoiRecord`, free
tickets at the type's maximum). The companion keeps naming it; nothing holds
its ticket (the known limitation, above).

Fact: why the companion leaves the ticket to the sleeper. A villager or a
companion only lies down in the bed its `HOME` names (`SleepInBed`), so a
sleeper in the companion's bed names it too. Two claimants name one bed only
after it was broken and placed again (or its ticket was freed, below): the
ticket is then the one the other claimant took, and freeing it would let a
third claim the bed. Vanilla does the same for a sleeping villager
(`ValidateNearbyPoi.java:30-35`).

Fact: a bed can stay occupied with nobody in it. `stopSleeping` clears the
flag only when the bed's chunk is loaded (`LivingEntity.java:3822-3828`).
`SleepInBed` refuses such a bed, and the companion's bed test refuses to claim
it, like the villager's: once forgotten, nobody claims it until the flag is
cleared.

Fact: a vanilla villager whose `HOME` is a bed where a companion sleeps forgets
it and frees its ticket, since the sleeper is not a `Villager`
(`ValidateNearbyPoi.java:32-35`). The companion keeps the bed with its ticket
free: a third claimant may take it, and the first-sleeper rule settles it the
next night.

Fact: once it has given its bed up, the companion has no `HOME`, so
`AcquirePoi` looks for a bed again; it does not claim the one it gave up,
whose ticket is taken.

Fact: `SleepInBed` refuses an occupied bed (`SleepInBed.java:60-63`), so a
companion whose bed has a player in it stands beside it until the bed is free.

Fact: a player clicking an occupied bed only kicks out a sleeping `Villager`
(`AbstractBedBlock.java:126-133`); otherwise they get "This bed is occupied"
(`AbstractBedBlock.java:100-103`).

### Releasing it

Decision: the companion frees its bed when it dies, as `Villager.die` does
through `releaseAllPois` (`Villager.java:580-596`): with vanilla's guard that
the point of interest still exists and is still a home
(`Villager.java:609-625`), then `PoiManager.release`.

Fact: a companion that dies while it shares its bed with another claimant
frees the ticket that claimant took: the guard reads only the point of
interest. Vanilla's dying villager does the same.

Fact: a companion removed without dying (discarded) keeps the ticket taken
with no one behind it, as a discarded villager does. The bed tooltip shows
nothing for such a bed (`03-bed-tooltip.md`).

### Village

Fact: a section is a village centre when it holds an occupied point of
interest of the `village` tag (`PoiManager.java:204-209`), which includes
`home` (`PoiTypeTagsProvider.java:34`); `ServerLevel.isVillage` is within one
section of one (`ServerLevel.java:1654-1664`). Vanilla reads it for Bad Omen
(`BadOmenMobEffect.java:21`), raids (`Raid.java:287`) and zombie sieges
(`VillageSiege.java:75`). A companion's bed counts as a villager's.

### Who owns a bed

Fact: a point of interest knows only that it is taken: its position, type and
free tickets (`PoiRecord.java:12-27`). The owner is whoever has that bed in
its `HOME`. Vanilla's own debug renderer finds owners that way, by looking for
the bed in every Brain it knows (`PoiDebugRenderer.java:87-94`).

Decision: the server finds a bed's owner among the loaded companions and
villagers within 48 blocks of the bed: the one whose `HOME` is that bed's head,
in that dimension. No registry of beds: it would be a second source of truth
beside the Brains and the tickets.

Why it is enough (reasoning given by the user): whoever looks at a bed has its
area loaded, so a companion strolling around its bed is loaded too. Later,
once companions follow their owner:

- a companion with its owner elsewhere is loaded around its owner: the search
  then covers every loaded companion of the server;
- one away with a disconnected owner sits in the world attachment planned in
  `../companion/05-saving.md`: the search reads it too.

Decision: a taken ticket with no owner found (a villager carried far away, an
entity discarded) shows nothing.

### Later: a player choosing the bed

Not in this brick. A "Choose a bed" button on the companion's screen, then a
click on the exact bed. Vanilla's pattern is `VillagerMakeLove`, which takes a
bed's ticket (`VillagerMakeLove.java:90-91`) and sets the child's `HOME`
(`VillagerMakeLove.java:114-116`).
