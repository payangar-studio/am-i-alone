# Home

A companion's home is a bed, which it claims and keeps as a villager does,
except that only breaking the bed takes it away.

## In game

Decision: a companion's home is a bed, exactly as a villager's. On its own, it
claims the closest free bed within 48 blocks that it can walk to. A bed has one
owner: two companions never share one, nor a companion and a villager.

Decision: a companion takes a free bed whether villagers sleep in that village
or not. A villager who has no bed yet may find the free beds taken by
companions: accepted.

Decision: a companion with no free bed around has no home. It wanders, as by
day, and keeps looking: once a bed is placed or freed within reach, it takes
it.

Decision: a companion loses its bed only when the bed is broken. Unlike a
villager, it keeps it:

| What happens | A villager | A companion |
|---|---|---|
| The bed is broken | Loses it | Loses it, and looks for another |
| A player sleeps in it | Loses it | Keeps it; it cannot lie down until the player gets up |
| It cannot reach the bed for a minute (1200 ticks) | Loses it | Keeps it, and tries again |
| It is in another dimension | Loses it | Keeps it |
| It dies | The bed is freed | The bed is freed |

Decision: a player cannot wake a sleeping companion by clicking its bed: the
bed answers "This bed is occupied", as for a bed where another player sleeps.
Vanilla only kicks villagers out. Accepted.

Fact, accepted: a claimed bed makes its area a village, as a villager's bed
does. A player with Bad Omen there starts a raid, and zombie sieges can
happen there.

Examples:

- A companion summoned in a village with three beds, two of them taken by
  villagers, claims the third within a couple of seconds.
- A player sleeps in that bed for a night. The companion stands beside it,
  then lies down once the player gets up. It still owns the bed in the
  morning.
- The player breaks the bed. The companion forgets it the next time it comes
  within 16 blocks of it, and claims another free bed if there is one.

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

| Behaviour | When it releases the bed | Where |
|---|---|---|
| `ValidateNearbyPoi` | Within 16 blocks: the point of interest is gone, or the bed is occupied while the villager is not sleeping (a player in it) | `ValidateNearbyPoi.java:26-35` |
| `SetWalkTargetFromBlockMemory` (rest) | The bed is in another dimension, or unreachable for longer than 1200 ticks (`VillagerGoalPackages.java:127`), or 1000 tries find no position towards it | `SetWalkTargetFromBlockMemory.java:28-53` |

Decision: the companion uses neither:

- its own validator, in the core activity, forgets `HOME` when the bed's point
  of interest is gone. It checks within 16 blocks of the bed and in its
  dimension, as `ValidateNearbyPoi` (`:26`), so it never loads a far chunk to
  check. An occupied bed changes nothing.
- its own copy of `SetWalkTargetFromBlockMemory`, which walks it to its bed
  and never releases it: a bed in another dimension, or out of reach, gives no
  walk target that tick, and the next tries again. The vanilla one is typed
  `Villager` anyway (`SetWalkTargetFromBlockMemory.java:14`).

Fact: `SleepInBed` refuses an occupied bed (`SleepInBed.java:60-63`), so a
companion whose bed has a player in it stands beside it until the bed is free.

Fact: a player clicking an occupied bed only kicks out a sleeping `Villager`
(`AbstractBedBlock.java:126-133`); otherwise they get "This bed is occupied"
(`AbstractBedBlock.java:100-103`).

Fact, edge case: a bed broken and placed again at the same spot while the
companion is more than 16 blocks away is a new point of interest with a free
ticket, which the companion still names in `HOME`. Another claimant may take
it. Vanilla's villager has the same window.

### Releasing it

Decision: the companion frees its bed when it dies, as `Villager.die` does
through `releaseAllPois` (`Villager.java:580-596`): with vanilla's guard that
the point of interest still exists and is still a home
(`Villager.java:609-625`), then `PoiManager.release`.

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
