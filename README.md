# Moredoor

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/moredoor"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Doors with depth, doors that lock, doors that swing together, and the same six variants for every wood in the game.

![Oak's six doors side by side in one wall: solid, classic, glass, barred, full glass, full barred](screenshots/doors.jpg)

## Good to know

- **Six doors and four trapdoors for every wood**: solid, classic, glass, barred, full glass and full barred. **Solid is the default**: the plain six-plank recipe makes the solid door and trapdoor in place of vanilla's.
- **Every door is drawn with depth**, vanilla's twenty-two doors as well as the seventy-eight here.
- **Look at a door and use `/doors lock` to lock it.** It opens for its owner and nobody else.
- **Doors of one kind, hung on the same side and filling a rectangle, are one door** whatever its size, and **doors side by side open together**.
- **Sneak and right-click a door with an empty hand** to open its menu: how it hangs, how it slides, joining and cutting loose, and the lock.
- **Trapdoors laid together are one hatch** that swings open as one leaf, or slides.
- **Fences connect to doors, and fence gates side by side are one gate.**

## Learn more

- [Six doors per wood](docs/variants.md): every variant and its recipe, the stonecutter, solid doors keeping the light out, and doors drawn with depth.
- [Locked doors](docs/locks.md): locking, the three lock states, letting others in, and the `/doors` commands and action menu.
- [A door is made of squares](docs/big-doors.md): growing a door, the door menu, sliding doors, wide doors that swing, doors opening together, and redstone.
- [Trapdoors, fences and gates](docs/trapdoors-fences-and-gates.md): hatches and shutters, fence jambs beside doors, and large gates.

## For server owners

### Pandorical

Moredoor goes on the server only, with [Fabric API](https://modrinth.com/mod/fabric-api), and **[Pandorical](https://github.com/fatlard1993/pandorical) is required there and on every player's client**: the door and trapdoor variants are new blocks, and a server running Pandorical turns away a Java game without it. Pandorical also draws the depth, the joined doors, hatches and gates, and the jambs, and opens the sneak right-click menus for doors, trapdoors and gates. It draws the jamb where a fence meets a door too.

### Operator commands

| command | who | does |
| --- | --- | --- |
| `/doors hang <pos> <swing>` | operators | hangs the whole door at that position; swing is `left`, `right`, `slide_left`, `slide_right`, `slide_up` or `slide_down` |

### Mods that do the same job

Couplings and Double Doors open doors, trapdoors and gates together too. Each is listed as a conflict in this mod's manifest, so the loader says so at startup.

### Development

Installing and the art pipeline are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
