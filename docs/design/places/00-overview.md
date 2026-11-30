# Where companions live

Not designed yet.

## In game

Companions appear without owner in the world: in village taverns, and sometimes
in structures. A player meets them there and can make one their own.

Decision: for now, companions live in villages, where each claims a bed
(`../behaviour/01-home.md`). Until this feature is designed, they appear by
`/summon`.

## How it is built

Not designed. What is known: an unowned companion is an ordinary entity saved
with its chunk, with no ticket (`../companion/01-entity.md`), so a structure
can hold several at the cost of villagers.
