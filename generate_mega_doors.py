#!/usr/bin/env python3
"""A bank of doors drawn as one door.

Doors of one kind, hung the same way and standing in a full rectangle, are one door here, and a
door has one frame: stiles down its outer edges, rails along its top and bottom, a handle at the
swinging edge of its bottom row. Every leaf inside the rectangle keeps only the parts of the frame
that lie on the rectangle's edge and stretches the sheet's interior across the rest, so the whole
reads as one large door built to the opening rather than a grid of small ones.

A leaf is put together as it is drawn, from ten pieces per door:

  door_mega_<bottom|top>_<left|right>          the leaf with both stiles, off the bank's edge row
  door_mega_<bottom|top>_<left|right>_edge     the same on the edge row (the bottom row for a
                                               bottom half, the top row for a top), with its rail
  door_mega_bottom_<left|right>_handle         the handle, for the swinging leaf of the bottom row

left and right are the sheet's hand: a left-hung door shut, or a right-hung one open, reads it as
it is painted, and the other two read it mirrored. Pandorical's client picks a leaf's pieces from
the rectangle it finds and cuts the body across its width where the stiles meet the panel (FRAME
pixels in from either side): a stile the leaf does not keep is dropped and the middle stretched
over the room it leaves, the same stretch the sheet's interior always had. Then it turns the
pieces by vanilla's own door rotation. A cut body is, face for face, the leaf this generator used
to write whole, once per position in the bank.

The geometry is shared: every door's own copy is one line naming its sheets - the originals for
the knob, and the handle-free copies from generate_plain_sheets.py for the leaf - generated here
for every door the game ships and every one this mod adds. Deterministic.

Usage: python3 generate_mega_doors.py [jar]
"""
import json
import os
import re
import zipfile

from generate_door_models import (EDGE, FRAME, HANDLE_PROUD, HANDLE_U, PANEL_INSET, THICK, broad, face,
                                  full_kind, seamless)
from generate_door_jambs import find_jar

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "src/main/resources/assets")
MOD_ID = "moredoor-justfatlard"
TEMPLATES = os.path.join(ASSETS, "minecraft/models/block")
# The full doors' templates: no rails anywhere, the middle one included, since their sheets paint
# none. Bars run the sheet's whole height through every leaf. Glass paints the pane's own border
# on its outer rows, so where one leaf meets the next those rows are left out, as a rail's are.
FULL_TEMPLATES = os.path.join(ASSETS, MOD_ID, "models/block")
FULL_PREFIXES = {"barred": "template_full_", "glass": "template_full_glass_"}

# The leaf's columns across its width, low z to high: a stile, the middle, a stile. Each reads the
# same columns of the sheet; the middle is what Pandorical stretches across a leaf without stiles.
COLUMNS = ((0.0, FRAME), (FRAME, 16.0 - FRAME), (16.0 - FRAME, 16.0))


def box(texture, x1, x2, y1, y2, z1, z2, u1, u2, v1, v2, flip, edge_uv=None):
    """A box whose wide faces read the sheet between u1..u2 across z1..z2 and v1..v2 down y."""
    ua, ub = (16 - u1, 16 - u2) if flip else (u1, u2)
    eu1, eu2 = edge_uv if edge_uv else (0.0, EDGE)
    lo, hi = min(ua, ub), max(ua, ub)
    return {
        "from": [x1, y1, z1],
        "to": [x2, y2, z2],
        "faces": {
            "west": face(texture, ua, v1, ub, v2, "west" if x1 == 0 else None),
            "east": face(texture, ub, v1, ua, v2, "east" if x2 == 16 else None),
            "north": face(texture, eu2, v1, eu1, v2, "north" if z1 == 0 else None),
            "south": face(texture, eu1, v1, eu2, v2, "south" if z2 == 16 else None),
            "up": face(texture, eu1, lo, eu2, hi, "up" if y2 == 16 else None, 90),
            "down": face(texture, eu1, lo, eu2, hi, "down" if y1 == 0 else None, 90),
        },
    }


def rows(half, edge):
    """Which sheet rows the leaf shows down its 16 pixels: the outer rail's only on the edge row."""
    if edge:
        return 0.0, 16.0
    return (FRAME, 16.0) if half == "top" else (0.0, 16.0 - FRAME)


def body(half, flip, edge, full=None):
    """A leaf with both stiles: a recessed panel, the stiles, the middle rail's share and, on the
    edge row, the outer rail."""
    # The leaf is drawn from the sheet without its painted handle: a large door has one handle,
    # the knob below, and every leaf's sheet would otherwise show one. Only the knob reads the
    # original, which is where the handle's own pixels are.
    texture = "#bottom_plain" if half == "bottom" else "#top_plain"
    v1, v2 = (0.0, 16.0) if full == "barred" else rows(half, edge)
    elements = []

    # The panel, recessed, a column at a time so the middle stretches on its own. A full door has
    # no rail over the panel's end on the rectangle's outer edge, so there the middle is closed.
    outer = ("up",) if half == "top" else ("down",)
    for z1, z2 in COLUMNS:
        keep = outer if full and edge and (z1, z2) == COLUMNS[1] else ()
        elements.append(broad(box(texture, PANEL_INSET, THICK - PANEL_INSET, 0.0, 16.0, z1, z2,
                                  z1, z2, v1, v2, flip), keep=keep))

    # The stiles.
    for z1, z2 in (COLUMNS[0], COLUMNS[2]):
        elements.append(box(texture, 0.0, THICK, 0.0, 16.0, z1, z2, z1, z2, v1, v2, flip))

    # Rails run between the stiles, reading their own rows of the sheet: the middle rail's share
    # always, the outer rail on the edge row.
    if not full:
        rails = [(0.0, FRAME)] if half == "top" else [(16.0 - FRAME, 16.0)]
        if edge:
            rails.append((16.0 - FRAME, 16.0) if half == "top" else (0.0, FRAME))
        z1, z2 = COLUMNS[1]
        for y1, y2 in rails:
            elements.append(box(texture, 0.0, THICK, y1, y2, z1, z2, z1, z2, 16 - y2, 16 - y1, flip))
    return seamless(elements, half)


def handle(flip):
    """The knob, standing up into the block above so it is one piece: its lower pixel from the
    bottom sheet, the rest from the top sheet's last rows."""
    z1, z2 = (16 - HANDLE_U[1], 16 - HANDLE_U[0]) if flip else HANDLE_U
    # The box flips the sheet again for a flipped leaf, so it is handed the mirrored columns and
    # lands back on the handle's own. Handed the handle's columns outright it sampled the hinge
    # side of the sheet: plain wood where the knob should be.
    u1, u2 = (16 - HANDLE_U[1], 16 - HANDLE_U[0]) if flip else HANDLE_U
    return seamless([
        box("#bottom", -HANDLE_PROUD, THICK + HANDLE_PROUD, 15.0, 16.0, z1, z2,
            u1, u2, 0.0, 1.0, flip, edge_uv=HANDLE_U),
        box("#top", -HANDLE_PROUD, THICK + HANDLE_PROUD, 16.0, 18.0, z1, z2,
            u1, u2, 14.0, 16.0, flip, edge_uv=HANDLE_U),
    ], "bottom")


def pieces(full=None):
    """Every piece, by name."""
    for half in ("bottom", "top"):
        for hand, flip in (("left", False), ("right", True)):
            for edge in (False, True):
                yield "door_mega_%s_%s%s" % (half, hand, "_edge" if edge else ""), body(half, flip, edge, full)
            if half == "bottom":
                yield "door_mega_bottom_%s_handle" % hand, handle(flip)


def write(path, model):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(model, f, separators=(",", ":"))
        f.write("\n")


def prune():
    """Remove every mega door model, under any name it has had, before writing: the templates and
    each door's copies, in both namespaces. A trapdoor's (oak_trapdoor_mega_...) is not matched."""
    for folder in (TEMPLATES, FULL_TEMPLATES):
        for file in os.listdir(folder):
            if re.match(r"(.*_)?door_mega_.*\.json$", file):
                os.remove(os.path.join(folder, file))


def main():
    prune()
    templates = 0
    names = []
    families = [(TEMPLATES, "", None)] + [(FULL_TEMPLATES, prefix, kind) for kind, prefix in FULL_PREFIXES.items()]
    for folder, prefix, kind in families:
        for name, elements in pieces(kind):
            texture = "#top_plain" if name.startswith("door_mega_top_") else "#bottom_plain"
            write(os.path.join(folder, prefix + name + ".json"), {
                "ambientocclusion": False,
                "textures": {"particle": texture},
                "elements": elements})
            templates += 1
            if kind is None:
                names.append(name)

    # Every door's own copies: one line each, naming its sheets.
    doors = []
    with zipfile.ZipFile(find_jar()) as jar:
        for entry in jar.namelist():
            if entry.startswith("assets/minecraft/blockstates/") and entry.endswith("_door.json"):
                door = entry[len("assets/minecraft/blockstates/"):-len(".json")]
                # Through the blockstate, not by name: a waxed copper door has no models of its
                # own and points at the plain copper door's.
                variants = json.loads(jar.read(entry))["variants"]
                first = next(iter(variants.values()))
                model_id = (first[0] if isinstance(first, list) else first)["model"].split(":", 1)[-1]
                model = json.loads(jar.read("assets/minecraft/models/%s.json" % model_id))
                doors.append(("minecraft", door, model["textures"]))
    own = os.path.join(ASSETS, MOD_ID, "models/block")
    for file in sorted(os.listdir(own)):
        if file.endswith("_door_bottom_left.json") and not file.startswith("template_"):
            door = file[:-len("_bottom_left.json")]
            model = json.load(open(os.path.join(own, file)))
            doors.append((MOD_ID, door, model["textures"]))

    copies = 0
    for namespace, door, textures in doors:
        kind = full_kind(door)
        template = "%s:block/%s" % (MOD_ID, FULL_PREFIXES[kind]) if kind else "minecraft:block/"
        for name in names:
            plain = "%s:block/plain/%s/%s" % (MOD_ID, namespace, door)
            write(os.path.join(ASSETS, namespace, "models/block", door + name[len("door"):] + ".json"),
                  {"parent": template + name,
                   "textures": {"bottom": textures["bottom"], "top": textures["top"],
                                "bottom_plain": plain + "_bottom", "top_plain": plain + "_top"}})
            copies += 1
    print("wrote %d mega door pieces and %d copies for %d doors" % (templates, copies, len(doors)))


if __name__ == "__main__":
    main()
