# Behaviour

Not designed yet.

## In game

What a companion does on its own, according to its mode: follow its owner,
stay, wander, stay around its home, and behaviours that depend on what it is
doing.

Decision: a companion stops while a player interacts with it. Its screen
stays open only while the player is within reach (`../companion/07-inventory.md`),
and a companion that walks away closes it (seen on the prototype).

## How it is built

What is known, at the macro level:

- **The Brain**: vanilla's AI system of villagers and piglins (memories,
  sensors, activities). It accepts any living entity, a companion included.
  Vanilla already has a memory for a home (`MemoryModuleType.HOME`) and
  activities such as idle, work, rest and fight.
- **The motor**: turns the Brain's intentions (go there, look at that) into
  movement (move, jump, turn). Decision: vanilla's own, since the companion
  is a `PathfinderMob` (`../companion/01-entity.md`): its navigation, its
  move, look and jump controls, and the random positions (`LandRandomPos`,
  `DefaultRandomPos`). The Brain behaviours that drive them,
  `MoveToTargetSink` and `LookAtTargetSink`, work on it as they are.

Open questions, designed with the first behaviour that moves (follow):

- its movement speed: the living entity's default, 0.7, makes it walk about
  three times as fast as a zombie (0.23, seen on the prototype);
- moving a following companion to another dimension: an ordinary entity,
  with its ticket moved to the new dimension;
- whether hostile mobs attack a companion: vanilla's hostile mobs aim at
  players, which a companion is not on the server (inferred, not checked).
