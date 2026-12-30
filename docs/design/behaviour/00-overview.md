# Behaviour

What a companion does on its own. Its first brick is designed: a home, a day
and a night, the same whether the companion has an owner or not. Following
and the owner's orders come later.

## In game

A companion lives like a villager. It claims a bed in the village it lives
in: that bed is its home. By day it strolls around it, looks at the players
who pass and opens the doors on its way. At night it walks back to its bed
and sleeps there, then gets up in the morning. A player who aims at a bed
sees whose it is. Its owner sees its home on its screen, and can make the
bed glow for a few seconds to find it.

Decision: for now, companions live in villages, where the beds are
(`../places/00-overview.md`). Until the places are designed, they appear by
`/summon`.

Decision: owned or not, a companion behaves the same in this brick. Recruiting
it changes nothing in its day: it keeps its bed and its habits until its owner
can give it orders.

Decision: a companion stops and looks at the player while that player has its
screen or its recruitment screen open (`02-day-and-night.md`). Its screens
stay open only within reach (`../companion/08-screen.md`), and the prototype
showed a walking companion closing them.

| Page | What it answers |
|---|---|
| `01-home.md` Home | How a companion gets a bed, when it loses it, and how the server finds who owns a bed |
| `02-day-and-night.md` Day and night | What it does by day and by night, its speed, and why it stops for a player at its screen |
| `03-bed-tooltip.md` Bed tooltip | What a player sees when aiming at a bed, and how the client learns it |
| `04-home-on-screen.md` Home on the screen | The home button of the companion's screen, and showing the bed in the world: its glow and its waypoint |

## How it is built

Decision: the companion has a vanilla Brain, the AI system of villagers and
piglins (memories, sensors, activities), with three activities: core (always
on), idle (the day) and rest (the night). Vanilla's villager schedule switches
between idle and rest. The motor is vanilla's own, since the companion is a
`PathfinderMob` (`../companion/01-entity.md`): navigation, move, look and jump
controls, driven by `MoveToTargetSink` and `LookAtTargetSink`.

| Part | What it holds | Detail |
|---|---|---|
| Memories | `HOME` (its bed), the walk and look targets, `CANT_REACH_WALK_TARGET_SINCE`, `LAST_SLEPT`, `LAST_WOKEN`; the mod's `home_out_of_reach` (its bed out of reach tonight) | `01-home.md`, `02-day-and-night.md` |
| Core activity | Swim, doors, the two sinks, wake up, claim a bed, stop for an open screen | `01-home.md`, `02-day-and-night.md` |
| Idle activity | Stroll around its bed, look at players | `02-day-and-night.md` |
| Rest activity | Walk to its bed, check it (broken, or occupied by anything but a sleeping player), sleep; with no bed or its bed out of reach, the night without one | `01-home.md`, `02-day-and-night.md` |
| Schedule | Vanilla's `villager_activity` | `02-day-and-night.md` |

Decision: most behaviours are vanilla's, reused as they are: they are typed
`LivingEntity`, `Mob` or `PathfinderMob`. The few typed `Villager`, or that
release a bed when a companion must keep it, are replaced by small copies of
the mod's own.

## Open questions

- Following its owner, and moving a following companion to another
  dimension: an ordinary entity, with its ticket moved to the new dimension.
- The word for an owner's order: "mode" clashes with Minecraft's game mode.
  The pages keep "mode" until a word is chosen.
- A player choosing a companion's bed: a "Choose a bed" button on the
  companion's screen, then a click on the bed (`01-home.md`).
- Whether hostile mobs attack a companion: vanilla's hostile mobs aim at
  players, which a companion is not on the server (inferred, not checked).
- What a sleeping companion does when a player opens its screen
  (`02-day-and-night.md`).

Resolved: its movement speed, a villager's (`02-day-and-night.md`); a bed
broken and placed again, the same bed, whoever sleeps in it keeping it
(`01-home.md`); a bed out of reach, a
night without it, the bed kept (`02-day-and-night.md`); a sleeping
companion's bed stays occupied for a player, as intended (`01-home.md`); the
villager's face under Fresh Animations (`03-bed-tooltip.md`).
