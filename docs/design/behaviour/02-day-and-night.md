# Day and night

What a companion does on its own through the day, as a villager without a job.

## In game

Decision: a companion follows a villager's day:

| Time of day (ticks) | Activity | What it does |
|---|---|---|
| From 10 (dawn) to 12000 | Idle | Strolls around its bed and through the village, stops now and then, looks at the players and creatures nearby |
| From 12000 (dusk) to dawn | Rest | Walks back to its bed, lies down and sleeps; gets up at dawn |

A villager works and meets at the bell during the day; a companion has no job
and no bell, so it strolls all day.

Decision: without a bed, it strolls by day as with one, and at night ambles
where it stands or heads for a bed it could claim, as a villager without a bed
does. It never sleeps without a bed. Fact: it ambles only under a roof (vanilla's
`InsideBrownianWalk` refuses a spot that sees the sky); in the open it stands
where it is and looks around.

Decision: when its bed is out of reach tonight, it spends the night as a
companion without a bed, and keeps its bed. Out of reach means:

- its bed is in another dimension; or
- for one minute (1200 ticks) it has found no path that reaches its bed.

It then stops heading for its bed until the morning, and tries again the next
night. It does not look for another bed: it still has one.

Examples:

- A companion's bed is walled off at dusk. It walks to the wall, as close to
  the bed as it can get, and stays there a minute. Then it gives up for the
  night: under a roof it ambles, in the open it stands. The next night it
  walks to the wall again; if the wall is gone, it reaches its bed and
  sleeps.
- A companion's bed is 100 blocks away when the night falls. Its paths reach
  only 48 blocks, so it walks on paths that stop short of the bed, about 2.5
  blocks a second, until one reaches it some 50 blocks and 20 seconds later:
  well within the minute. It sleeps in its bed.

Decision: the minute is the villager's: a villager gives up its bed after the
same minute without a path, with the same speed and the same 150-block range
for its walk home. The companion gives up the night instead of the bed.

Decision: at all times, it opens and closes doors on its way and swims to
stay afloat, as a villager.

Decision: it walks at a villager's speed, a little faster than a zombie. Its
attributes panel shows that speed as 100%, its usual speed, in the default
colour (`../companion/08-screen.md`).

Decision: while a player has its screen or its recruitment screen open, it
stops where it is and looks at that player. It walks on once every such
screen is closed. Without it, a strolling companion walks out of reach and
the screen closes (found on the prototype).

Decision: a sleeping companion lies in its bed on every client, as a sleeping
villager or player does.

Fact: lying down, it overshoots its bed on the clients for a moment, then
settles. Vanilla's client moves it into the bed while it still eases the last
step of its walk (`AbstractInterpolationHandler`), and counts the step twice
until the server sends its position again, every 60 ticks
(`ServerEntity.sendChanges`). It is vanilla's path for any sleeping mob; in
play the last step is short.

Question: what a sleeping companion does when a player opens its screen. As
designed, nothing wakes it but the dawn: it stays asleep while the screen is
open. To check in game whether that reads well, or whether opening its screen
should wake it.

## How it is built

### The Brain

Decision: the companion builds a vanilla Brain in `makeBrain`, as `Villager`
does (`Villager.java:192-196`), with three activities: core, idle and rest.
It ticks it in `customServerAiStep`, as `Villager` (`Villager.java:228-231`):
`Mob` does not tick a Brain on its own.

Decision: `makeBrain` sets the schedule each time it builds a Brain, as
`Villager.registerBrainGoals` (`Villager.java:205-213`): a Brain loaded from
the save is built again through `makeBrain` (`LivingEntity.java:821`) and
would lose a schedule set once.

Decision: the schedule is vanilla's `villager_activity`
(`EnvironmentAttributes.java:175-177`), which vanilla's villager timeline
sets (`Timelines.java:184-191`): idle at 10, work at 2000, meet at 9000, idle
at 11000, rest at 12000.

Fact: the companion registers no work nor meet activity. A scheduled activity
that is not registered falls back to the Brain's default
(`Brain.java:295-300`, `432-435`), idle (`Brain.java:48`). So the
companion is idle from dawn to dusk with no code for it, and a datapack that
changes the villagers' timeline changes the companions' day too. The timeline
runs on the overworld's clock (`Timelines.java:182`) in every vanilla
dimension (`TimelineTagsProvider.java:17-20`).

Decision: the activities, from the villager's packages
(`VillagerGoalPackages.java`), with what is kept and what replaces the pieces
typed `Villager`:

| Activity | Behaviour | Origin | Typed |
|---|---|---|---|
| Core | `Swim` (0.8) | Vanilla, `:36` | `Mob` |
| Core | `InteractWithDoor` | Vanilla, `:37` | `LivingEntity` |
| Core | `LookAtTargetSink` (45, 90), `MoveToTargetSink` | Vanilla, `:38`, `:45` | `Mob` |
| Core | `WakeUp` | Vanilla, `:40` | `LivingEntity` |
| Core | `AcquirePoi` on `home` | Vanilla, `:57` (`01-home.md`) | `PathfinderMob` |
| Core | Stop for an open screen | The mod's, after `LookAndFollowTradingPlayerSink` (below) | |
| Idle | One of: `StrollAroundPoi` on `HOME`, `VillageBoundRandomStroll`, `DoNothing` | Vanilla | `PathfinderMob`, `LivingEntity` |
| Idle | Look at players and creatures (`SetEntityLookTarget`) | Vanilla, `:274-292` | `LivingEntity` |
| Idle, rest | `UpdateActivityFromSchedule` | Vanilla, `:143`, `:215` | `LivingEntity` |
| Rest | Walk to its bed, or give up the night when it is out of reach | The mod's copy of `SetWalkTargetFromBlockMemory`, which never releases the bed (`01-home.md`, below) | |
| Rest | Check its bed: forget it when broken, or when a villager or another companion sleeps in it | The mod's copy of `ValidateNearbyPoi` (`:128`), which keeps the bed with a player in it (`01-home.md`) | |
| Rest | `SleepInBed` | Vanilla, `:129` | `LivingEntity` |
| Rest | Without a bed, or with its bed out of reach tonight, one of: `SetClosestHomeAsWalkTarget`, `InsideBrownianWalk`, `DoNothing` | Vanilla, `:130-141`, without `GoToClosestVillage`, typed `Villager` | `PathfinderMob`, `LivingEntity` |

Left out: everything about jobs, trades, gifts, breeding, the bell, raids and
panic.

Decision: `SetLookAndInteract` is left out too. In the villager it sets an
interaction target that `ShowTradesToPlayer` clears once the trades are shown
(`VillagerGoalPackages.java:192`). With no trades, nothing would clear it: it
would fire once and stay stuck. The look at players and creatures covers a
player passing by.

Decision: the idle choices and their weights, and how far from its bed
`StrollAroundPoi` applies, are tuned in game, starting from the villager's.
Fact: `StrollAroundPoi` picks a spot within 8 blocks of the companion, at most
every 180 ticks, only while it is within the given distance of its bed
(`StrollAroundPoi.java:14-33`); `VillageBoundRandomStroll` picks one within
10 blocks, drawn towards the closest village when outside one
(`VillageBoundRandomStroll.java:22-39`). A claimed bed is itself a village
(`01-home.md`).

Decision: the sensors are those these behaviours read: nearest living
entities and nearest players, as the villager's (`Villager.java:129-130`).

### Sleeping

Fact, vanilla's sleep, reused as it is:

1. At 12000, the schedule switches the Brain to rest.
2. The companion's copy of `SetWalkTargetFromBlockMemory` gives a walk target
   at its bed.
3. Within 16 blocks of the bed, its copy of `ValidateNearbyPoi` checks the bed
   every tick: broken, or with a villager or another companion asleep in it,
   the bed is forgotten (`01-home.md`).
4. `SleepInBed` starts once the companion is within 2 blocks of its bed, the
   bed free and in its dimension, and not within 100 ticks of being woken
   (`SleepInBed.java:41-64`). It closes the doors the companion opened, calls
   `startSleeping` and sets `LAST_SLEPT` (`SleepInBed.java:78-99`).
5. At dawn the schedule leaves rest; `WakeUp` calls `stopSleeping`
   (`WakeUp.java:8-16`).

Decision: the companion overrides `stopSleeping` to set `LAST_WOKEN`, as
`Villager.stopSleeping` does (`Villager.java:899-902`); `SleepInBed` reads it
(`SleepInBed.java:52-58`).

### Out of reach

Decision: the walk home ends in failure for the night, and the companion falls
back on the behaviours of a night without a bed, keeping `HOME`:

1. Its copy of `SetWalkTargetFromBlockMemory` runs while it has no walk
   target. It reads `CANT_REACH_WALK_TARGET_SINCE`, vanilla's memory that
   `MoveToTargetSink` sets when the path it finds to the walk target stops
   short of it, and erases when a path reaches it or the target is reached
   (`MoveToTargetSink.java:113-125`, `:61`).
2. When the bed is in another dimension, or that memory is older than 1200
   ticks, it sets a memory of the mod, `am_i_alone:home_out_of_reach`, and
   gives no walk target. While it is set, the walk home does not run.
3. The night without a bed runs while `HOME` is empty, as before, or while
   `HOME` and `home_out_of_reach` are both set: the same choice of
   `SetClosestHomeAsWalkTarget`, `InsideBrownianWalk` and `DoNothing`. With
   its bed kept, `SetClosestHomeAsWalkTarget` never starts (it needs `HOME`
   empty), so it only ambles or stands.
4. `home_out_of_reach` is erased when the rest activity ends, as the Brain
   erases an activity's memories when it stops (`Brain.java:303-322`): the
   next night it tries again. It is not saved: a companion loaded during the
   night tries again too.
5. `CANT_REACH_WALK_TARGET_SINCE` is erased when the idle activity ends: a
   path missed while strolling by day does not count against the bed at
   dusk.
6. Forgetting its bed (`01-home.md`) erases `home_out_of_reach` too, so a
   bed claimed later that night is walked to.

Decision: a bed farther than 150 blocks is first walked to through spots
towards it (`DefaultRandomPos.getPosTowards`). A tick where no such spot is
found starts the same clock, as vanilla marks the bed unreachable when its
search fails. The search tries 10 spots a tick: vanilla tries 1000 once,
then releases the bed, while the companion's runs every tick.

Fact, before this rule: with no path, the companion walked to the closest
point to its bed (right under a bed on a pillar) and stood there all night,
`MoveToTargetSink` asking for a path to the bed about every 3 ticks. With its
bed in another dimension, it stood still all night.

Ruled out:

| Option | Why not |
|---|---|
| Try again later the same night | It would walk back to the same wall every few minutes; a bed that becomes reachable waits for the next night, which keeps the rule simple |
| Count only the time it makes no progress | Needs a measure of progress of its own; vanilla's minute already covers a walk of 150 blocks on partial paths |

### Navigation

Decision: its navigation opens doors and floats, set in its constructor as in
`Villager`'s (`Villager.java:180-181`). `InteractWithDoor` opens and closes
them; `Swim` keeps it afloat.

Decision: its navigation also gets the villager's required path length of 48
(`Villager.java:182`). Without it, a mob finds paths only within its follow
range, 16 blocks, and could not claim a bed 48 blocks away: `AcquirePoi`
claims only a bed its path reaches.

### Speed

Decision: its `MOVEMENT_SPEED` attribute is 0.5, a villager's
(`Villager.java:223-225`), and its behaviours walk at a speed modifier of 0.5,
the villager's (`Villager.java:111`, `143-163`). Fact: a living entity's
default is 0.7, which made the prototype walk about three times as fast as a
zombie (0.23).

Decision: the attributes panel reads the movement speed against 0.5, the
companion's own default, both for its percentage and for its colour
(`../companion/08-screen.md`).

### Stopping for an open screen

Fact: vanilla keeps a trading villager by its customer with
`LookAndFollowTradingPlayerSink`: while a player trades with it within 4
blocks, it sets its walk target at the player and looks at them
(`LookAndFollowTradingPlayerSink.java:20-52`). It is typed `Villager`.

Decision: the companion's own core behaviour runs while a player has its
screen or its recruitment screen open: the server finds them among the
players whose open menu is one of the companion's (`CompanionViewMenu`,
`../ownership/01-recruitment.md`). Each tick, it erases the walk target,
stops the navigation and sets the look target at that player. When the last
such screen closes, it erases its look target, and the other behaviours take
over. Unlike the villager, it does not walk up to the player: the screen
already closes beyond reach.

### On the client

Fact: sleeping needs nothing more on the facade. The pose (`Entity`'s synched
data id 6, `Entity.java:279`) and the sleeping position (`LivingEntity`'s id
14, `LivingEntity.java:195`) are below the filter of
`../companion/01-entity.md`, so they reach the client. `RemotePlayer` does not
recompute its pose (`updatePlayerPose` is empty, `RemotePlayer.java:89-90`),
and `LivingEntityRenderer` lays a sleeping entity along its bed
(`LivingEntityRenderer.java:76-80`, `175-177`, `270`).

Decision: a screenshot test proves it, with a look at the head while lying
down: `ClientCompanion.tickHeadTurn` computes the body rotation on the client
(`../companion/02-facade.md`), and the bed sets the body's angle.
