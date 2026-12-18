#!/usr/bin/env python3
"""A rectangle of trapdoors drawn as one trapdoor.

A trapdoor sheet is a frame round a panel. Laid side by side, every tile shows its own frame and
the rectangle reads as tiles. Here a tile keeps only the sides of the frame that lie on the
rectangle's edge, and stretches the sheet's interior across the rest, so a two-by-three hatch
reads as one hatch built to the hole. The same for a rectangle of open trapdoors standing
against a wall, which is a shutter.

A tile is put together as it is drawn, from nine pieces per state, in the sheet's own terms:

  trapdoor_mega_<bottom|top|open>                    the sheet's two broad faces, whole frame
  trapdoor_mega_<state>_rims_u_<x|l|r|lr>            the slab's thin edges along u, on its t and
                                                     b sides, for a tile keeping the u sides named
  trapdoor_mega_<state>_rims_v_<x|t|b|tb>            the thin edges along v, on its l and r sides

  l: u=0 side   r: u=16 side   t: v=0 side   b: v=16 side

Lying flat, u runs east and v runs south; standing open, u runs along the wall and v runs down
from the top. Pandorical's client cuts the sheet across both axes where the frame meets the panel
(FRAME pixels in), drops the sides of the frame a tile does not keep and stretches the middle
over the room they leave - the stretch the sheet's interior always had - and turns the open
pieces for their facing. The rims are not stretched: each reads the sheet at its own place, so a
tile takes the one cut for the sides it keeps. Sheet and rims together are, face for face, the
tile this generator used to write whole, sixteen per state.

The geometry is shared; each trapdoor's copy is one line naming its sheet. Deterministic.
Usage: python3 generate_trapdoor_models.py [jar]
"""
import json
import os
import re
import zipfile

from generate_door_jambs import find_jar

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "src/main/resources/assets")
MOD_ID = "moredoor-justfatlard"
TEMPLATES = os.path.join(ASSETS, "minecraft/models/block")

FRAME = 2.0
THICK = 3.0
# The slab's thin edges read the sheet the way vanilla's template does: its last THICK rows,
# pixel for pixel, at the edge's own place along the sheet. Reading the frame's two rows instead
# stretched them over three pixels of edge, and the east and west edges read the top of the
# sheet turned on its side.
RIM = 16.0 - THICK


def pieces(low, high):
    """How a tile's 16 pixels map onto the sheet along one axis: (a0, a1, s0, s1) pieces."""
    out = []
    if low:
        out.append((0.0, FRAME, 0.0, FRAME))
    inner = (FRAME if low else 0.0, 16.0 - FRAME if high else 16.0)
    out.append((inner[0], inner[1], FRAME, 16.0 - FRAME))
    if high:
        out.append((16.0 - FRAME, 16.0, 16.0 - FRAME, 16.0))
    return out


def face(u1, v1, u2, v2, cull=None, rotation=None):
    f = {"uv": [u1, v1, u2, v2], "texture": "#texture"}
    if cull:
        f["cullface"] = cull
    if rotation:
        f["rotation"] = rotation
    return f


def tile(state, l, r, t, b):
    """The sub-boxes of one tile, each face reading its piece of the sheet the way vanilla's
    template reads the whole."""
    elements = []
    for (a0, a1, u0, u1) in pieces(l, r):
        for (b0, b1, v0, v1) in pieces(t, b):
            faces = {}
            if state == "open":
                # Standing at the block's south edge, facing north as vanilla's template does:
                # u along x, v down from the top, the slab three thick in z.
                y0, y1 = 16.0 - b1, 16.0 - b0
                box = {"from": [a0, y0, 13.0], "to": [a1, y1, 16.0]}
                faces["north"] = face(u0, v1, u1, v0)
                faces["south"] = face(u0, v1, u1, v0, "south")
                if a0 == 0.0:
                    faces["west"] = face(16.0, b0, RIM, b1, "west")
                if a1 == 16.0:
                    faces["east"] = face(RIM, b0, 16.0, b1, "east")
                if y0 == 0.0:
                    faces["down"] = face(a0, RIM, a1, 16.0, "down")
                if y1 == 16.0:
                    faces["up"] = face(a0, 16.0, a1, RIM, "up")
            else:
                # Lying flat at the bottom or top of the block: u along x, v along z.
                y0, y1 = (0.0, THICK) if state == "bottom" else (16.0 - THICK, 16.0)
                box = {"from": [a0, y0, b0], "to": [a1, y1, b1]}
                faces["down"] = face(u0, v0, u1, v1, "down" if y0 == 0.0 else None)
                faces["up"] = face(u0, 16.0 - v0, u1, 16.0 - v1, "up" if y1 == 16.0 else None)
                if b0 == 0.0:
                    faces["north"] = face(a0, 16.0, a1, RIM, "north")
                if b1 == 16.0:
                    faces["south"] = face(a0, 16.0, a1, RIM, "south")
                if a0 == 0.0:
                    faces["west"] = face(b0, 16.0, b1, RIM, "west")
                if a1 == 16.0:
                    faces["east"] = face(b0, 16.0, b1, RIM, "east")
            box["faces"] = faces
            elements.append(box)
    return elements


# The faces that are the sheet itself, by state: the rest are the slab's thin edges.
BROAD = {"bottom": ("up", "down"), "top": ("up", "down"), "open": ("north", "south")}
# The rims along u lie on the t and b sides of the sheet; the rims along v on the l and r sides.
RIMS_U = {"bottom": ("north", "south"), "top": ("north", "south"), "open": ("up", "down")}
RIMS_V = {"bottom": ("west", "east"), "top": ("west", "east"), "open": ("west", "east")}


def only(elements, sides):
    """The elements with only the named faces, and none left with no face at all."""
    kept = []
    for e in elements:
        faces = {side: f for side, f in e["faces"].items() if side in sides}
        if faces:
            kept.append(dict(e, faces=faces))
    return kept


def flags_name(l, r, t, b):
    return "".join(c for c, on in (("l", l), ("r", r), ("t", t), ("b", b)) if on) or "x"


def parts(state):
    """Every piece of one state, by name."""
    yield "trapdoor_mega_%s" % state, only(tile(state, True, True, True, True), BROAD[state])
    for low, high in ((False, False), (True, False), (False, True), (True, True)):
        yield ("trapdoor_mega_%s_rims_u_%s" % (state, flags_name(low, high, False, False)),
               only(tile(state, low, high, False, False), RIMS_U[state]))
    for low, high in ((False, False), (True, False), (False, True), (True, True)):
        yield ("trapdoor_mega_%s_rims_v_%s" % (state, flags_name(False, False, low, high)),
               only(tile(state, False, False, low, high), RIMS_V[state]))


def write(path, model):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(model, f, separators=(",", ":"))
        f.write("\n")


def prune():
    """Remove every mega trapdoor model, under any name it has had, before writing."""
    for folder in (TEMPLATES, os.path.join(ASSETS, MOD_ID, "models/block")):
        for file in os.listdir(folder):
            if re.match(r"(.*_)?trapdoor_mega_.*\.json$", file):
                os.remove(os.path.join(folder, file))


def main():
    prune()
    names = []
    for state in ("bottom", "top", "open"):
        for name, elements in parts(state):
            model = {"textures": {"particle": "#texture"}, "elements": elements}
            if state != "open":
                model = {"parent": "block/thin_block", **model}
            write(os.path.join(TEMPLATES, name + ".json"), model)
            names.append(name)

    trapdoors = []
    with zipfile.ZipFile(find_jar()) as jar:
        for entry in jar.namelist():
            if entry.startswith("assets/minecraft/blockstates/") and entry.endswith("_trapdoor.json"):
                trapdoor = entry[len("assets/minecraft/blockstates/"):-len(".json")]
                variants = json.loads(jar.read(entry))["variants"]
                first = next(iter(variants.values()))
                model_id = (first[0] if isinstance(first, list) else first)["model"].split(":", 1)[-1]
                model = json.loads(jar.read("assets/minecraft/models/%s.json" % model_id))
                trapdoors.append(("minecraft", trapdoor, model["textures"]["texture"]))
    own = os.path.join(ASSETS, MOD_ID, "models/block")
    for file in sorted(os.listdir(own)):
        if file.endswith("_trapdoor_bottom.json"):
            trapdoor = file[:-len("_bottom.json")]
            model = json.load(open(os.path.join(own, file)))
            trapdoors.append((MOD_ID, trapdoor, model["textures"]["texture"]))

    copies = 0
    for namespace, trapdoor, texture in trapdoors:
        for name in names:
            write(os.path.join(ASSETS, namespace, "models/block", trapdoor + name[len("trapdoor"):] + ".json"),
                  {"parent": "minecraft:block/" + name, "textures": {"texture": texture}})
            copies += 1
    print("wrote %d mega trapdoor pieces and %d copies for %d trapdoors" % (len(names), copies, len(trapdoors)))


if __name__ == "__main__":
    main()
