# Locked doors

Look at a door and use `/doors lock` to lock it. Nothing about it looks different; it opens for its owner and nobody else.

The lock button on the door's menu (sneak and right-click it with an empty hand) does the same and goes round three states: **Unlocked**, **Locked**, and **Open to everyone**, where anybody can walk through. Only the owner and operators can change the lock.

A locked door takes no notice of levers, buttons, pressure plates, villagers or wind charges either. **Open to everyone** lets them work it again, and an iron door, which no hand opens, answers redstone locked or not. A lock does not hold up the door: a blast, or taking away the block it stands on, still brings it down.

Only the owner, players they have let in, and operators can break, turn or re-hang a locked door, open to everyone or not. The owner lets others in by looking at the door and using `/doors allow` or `/doors deny` (see Commands). Operators are always let through and can use the commands on anybody's door.

**A door locks as a whole**: every leaf that opens with the one locked is locked with it.

## Commands

Each acts on the door you are looking at, within 6 blocks.

| command | who | does |
| --- | --- | --- |
| `/doors allow <player>` | owner, operators | lets that player through a locked door |
| `/doors deny <player>` | owner, operators | takes that back |
| `/doors list` | anyone | who locked the door and who they let through |
| `/doors lock` | anyone | locks the door you are looking at |
| `/doors unlock` | owner, operators | removes the lock |

Press **J** (Pandorical's "Open action menus" key) and its **Door** menu offers Who has it, Lock, Unlock, Share and Unshare as buttons, in the same words as the locks in [Chest Utils](https://github.com/fatlard1993/chest-utils) and [Big Boats](https://github.com/fatlard1993/big-boats).

A locked door aboard a [Big Boats](https://github.com/fatlard1993/big-boats) ship stays locked, at sea and wherever she docks, from Big Boats 1.8.5 on.
