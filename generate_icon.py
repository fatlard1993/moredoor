#!/usr/bin/env python3
"""Generate Moredoor's mod menu icon: three of the mod's doors shut side by
side in a stone brick wall that fills the frame, seen front-on: a solid
spruce door, a glass cherry door and a barred acacia door, three woods and three of
the six variants every wood gets.

Each door is built the way the mod's models build every door rather than as
a flat slab: two stiles and four rails at full thickness, the panel set back
a pixel inside them, and a handle standing proud of the face. A low sun from
the upper left makes the depth show: the frame casts a pixel of shadow onto
the recessed panel, the handle casts its own, and each door sits a pixel back
in its doorway so the lintel and jamb shade its top and left edge. Through
the glass and the bars is the grass behind the wall.

The view is an oblique projection: the wall's face square on at two icon
pixels a texel, depth drawn one pixel a texel up and to the right, so the tops
and east faces of things show. Each pixel casts a ray into a handful of boxes
and takes the one texel it meets first, then a second ray toward the sun to
see whether that texel is in shadow; nothing is smoothed.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow,
the same script generated art approach as the rest of the suite.
Deterministic: re-running produces identical bytes. Vanilla pixels are read
straight out of the Minecraft jar, the doors' out of the mod's own textures.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""


import glob
import math
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/moredoor-justfatlard/icon.png")

_JAR = None


def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def shade(px, factor):
    return (min(255, int(px[0] * factor)), min(255, int(px[1] * factor)),
            min(255, int(px[2] * factor)), px[3])



def tint(px, colour):
    return (px[0] * colour[0] // 255, px[1] * colour[1] // 255,
            px[2] * colour[2] // 255, px[3])


SIZE = 128
GRASS_TINT = (0x91, 0xBD, 0x59)
BLOCK = os.path.join(HERE, "src/main/resources/assets/moredoor-justfatlard/textures/block")
# The door's own geometry, from generate_door_models.py: three thick, a frame
# three wide round a panel set back a pixel from each face, rails at both ends
# of each half, and a handle a pixel proud of both faces on the rows either
# side of the seam. The thin faces read the sheet's outer two columns.
THICK, FRAME, INSET, EDGE = 3, 3, 1, 2
HANDLE_U, HANDLE_Y = (11, 14), (15, 18)


def mod_texture(name):
    with open(os.path.join(BLOCK, name + ".png"), "rb") as f:
        return decode_png(f.read())


class Box:
    """An axis-aligned box lo..hi in world texels; paint(face, q) gives the
    texel a face shows at world point q. glass names the door a box belongs
    to when its see-through texels are glazed, so a ray through them is
    tinted once for that door."""

    def __init__(self, lo, hi, paint, glass=None, shadows=True):
        self.lo, self.hi, self.paint, self.glass, self.shadows = lo, hi, paint, glass, shadows


class View:
    """A parallel projection: screen = M . world + origin, in icon pixels.
    Rays go into the scene along -v, v being the direction toward the eye."""

    def __init__(self, m, origin, light):
        self.m, self.origin, self.light = m, origin, light
        (a, b, c), (d, e, f) = m
        # v solves M v = 0, taken with its z positive (toward the eye)
        v = (b * f - c * e, c * d - a * f, a * e - b * d)
        if v[2] < 0:
            v = tuple(-x for x in v)
        self.v = v
        self.det = a * e - b * d

    def ray(self, sx, sy):
        (a, b, c), (d, e, f) = self.m
        X, Y = sx + 0.5 - self.origin[0], sy + 0.5 - self.origin[1]
        x = (X * e - b * Y) / self.det
        y = (a * Y - d * X) / self.det
        # start well in front of everything, so no box contains the eye
        n = 400.0 / self.v[2]
        return (x + self.v[0] * n, y + self.v[1] * n, self.v[2] * n), tuple(-t for t in self.v)


FACES = (("west", "east"), ("down", "up"), ("north", "south"))
NORMAL = {"east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0),
          "south": (0, 0, 1), "north": (0, 0, -1)}


def hits(p, d, boxes):
    """Every box the ray p + t d (t > 0) enters, nearest first, as
    (t, box, face, point just inside the face, texel)."""
    out = []
    for box in boxes:
        t0, t1, face = -1e18, 1e18, None
        for i in range(3):
            if abs(d[i]) < 1e-12:
                if not box.lo[i] <= p[i] <= box.hi[i]:
                    t0 = 1e18
                continue
            ta = (box.lo[i] - p[i]) / d[i]
            tb = (box.hi[i] - p[i]) / d[i]
            fa, fb = FACES[i]
            if ta > tb:
                ta, tb, fa, fb = tb, ta, fb, fa
            if ta > t0:
                t0, face = ta, fa
            t1 = min(t1, tb)
        if t0 >= t1 or t0 <= 1e-4:
            continue
        q = tuple(p[i] + d[i] * (t0 + 1e-6) for i in range(3))
        out.append((t0, box, face, q, box.paint(face, q)))
    out.sort(key=lambda h: h[0])
    return out


def lit(q, face, boxes, sun):
    """Whether the sun reaches this point of a face: a ray toward it, from
    just off the face, meets nothing opaque on the way."""
    if sum(a * b for a, b in zip(NORMAL[face], sun)) <= 0:
        return False
    p = tuple(q[i] + NORMAL[face][i] * 2e-3 for i in range(3))
    for t, box, f, r, c in hits(p, sun, [b for b in boxes if b.shadows]):
        if c is not None and c[3]:
            return False
    return True


def render(view, boxes, background, sun, shadow, glass_tint):
    px = [[None] * SIZE for _ in range(SIZE)]
    for sy in range(SIZE):
        for sx in range(SIZE):
            p, d = view.ray(sx, sy)
            glazed = set()
            colour = background
            for t, box, face, q, c in hits(p, d, boxes):
                if c is None or not c[3]:
                    if box.glass is not None:
                        glazed.add(box.glass)
                    continue
                colour = shade(c, view.light[face])
                if not lit(q, face, boxes, sun):
                    colour = shade(colour, shadow)
                break
            for _ in glazed:
                colour = tuple(int(colour[i] * (1 - glass_tint[3]) + glass_tint[i] * glass_tint[3])
                               for i in range(3)) + (255,)
            px[sy][sx] = colour
    return px


def fl(v):
    return int(math.floor(v + 1e-7))


def tiled(tex):
    """A block texture laid in world space, 16 texels a block, on every face."""
    def paint(face, q):
        x, y, z = q
        if face in ("north", "south"):
            u, v = x, -y
        elif face in ("east", "west"):
            u, v = -z, -y
        else:
            u, v = x, z
        return tex[fl(v) % 16][fl(u) % 16]
    return paint


def leaf_boxes(sheet, place, mirror=False, glass=None):
    """The mod's door leaf, two blocks tall, built in its own frame: u across
    as the leaf hangs shut seen from outside, y up, w through (w = THICK is
    the outer face). place maps that frame to the world, place(u, y, w) ->
    (x, y, z), turned only by quarter turns. mirror flips the sheet for a
    right-hung leaf, as the mod's models do, so the handle is at the free edge."""

    def texel(u, v):
        u = max(0, min(15, fl(u)))
        return sheet[max(0, min(31, fl(v)))][15 - u if mirror else u]

    o = place(0, 0, 0)
    eu = [a - b for a, b in zip(place(1, 0, 0), o)]
    ew = [a - b for a, b in zip(place(0, 0, 1), o)]

    def unplace(q):
        r = [q[i] - o[i] for i in range(3)]
        u = sum(r[i] * eu[i] for i in range(3))
        w = sum(r[i] * ew[i] for i in range(3))
        return u, q[1], w

    def face_kind(face):
        n = NORMAL[face]
        if n[1]:
            return "cap"
        if sum(n[i] * ew[i] for i in range(3)):
            return "wide"
        return "edge"

    def part(handle=False):
        def paint(face, q):
            u, y, w = unplace(q)
            v = 31.999 - y
            kind = face_kind(face)
            if kind == "wide":
                return texel(u, v)
            if kind == "cap":
                # a cap is the frame's end grain: the sheet's outer column
                # where the box is frame, and see-through where it is window
                c = texel(u, v)
                if not c[3]:
                    return c
                if handle:
                    return texel(HANDLE_U[0] + 1, v)
                return texel(0, v)
            col = fl((w + (1 if handle else 0)) * (3 if handle else EDGE) / (THICK + (2 if handle else 0)))
            if handle:
                return texel(HANDLE_U[0] + min(2, col), v)
            return texel(min(EDGE - 1, col), v)
        return paint

    def box(u0, u1, y0, y1, w0, w1, handle=False):
        a, b = place(u0, y0, w0), place(u1, y1, w1)
        lo = tuple(min(a[i], b[i]) for i in range(3))
        hi = tuple(max(a[i], b[i]) for i in range(3))
        return Box(lo, hi, part(handle), glass)

    out = [box(0, 16, 0, 32, INSET, THICK - INSET)]                  # the panel, set back
    out.append(box(0, FRAME, 0, 32, 0, THICK))                       # stiles
    out.append(box(16 - FRAME, 16, 0, 32, 0, THICK))
    for y0 in (0, 13, 16, 29):                                       # rails, both ends of each half
        out.append(box(FRAME, 16 - FRAME, y0, y0 + 3, 0, THICK))
    hu = (16 - HANDLE_U[1], 16 - HANDLE_U[0]) if mirror else HANDLE_U
    out.append(box(hu[0], hu[1], HANDLE_Y[0], HANDLE_Y[1], -1, THICK + 1, handle=True))
    return out


SKY = (0x8E, 0xB4, 0xEC, 0xFF)
LIGHT = {"south": 1.0, "north": 1.0, "up": 0.9, "down": 0.5, "east": 0.72, "west": 0.85}
SUN = (-0.45, 0.75, 0.5)                # toward the sun: up, left and in front
SHADOW = 0.6
GLASS = (0xD8, 0xF0, 0xF8, 0.28)        # glazing: a pale wash over what is behind


def door_sheet(wood, variant):
    name = wood + "_" + (variant + "_" if variant else "") + "door_"
    return mod_texture(name + "top") + mod_texture(name + "bottom")


def scene(doors, k, g, wall_top, wall_depth, recess, origin, left=-40, right=120, ground_back=-300):
    """doors: (x, wood, variant) along one stone brick wall, its face at z = 0
    and wall_depth thick, each door hung left and shut, set back recess from
    the face of its doorway. The wall stands alone on grass, so the windows
    show the field behind it."""
    bricks = tiled(vanilla("block/stone_bricks.png"))
    grass = tiled([[tint(p, GRASS_TINT) for p in row] for row in vanilla("block/grass_block_top.png")])
    boxes = [Box((left, -16, ground_back), (right, 0, 60), grass, shadows=False)]
    edges = [left] + [x for x, _, _ in doors] + [right]
    for i in range(len(edges) - 1):
        a = edges[i] + (16 if i else 0)
        b = edges[i + 1]
        if b > a:
            boxes.append(Box((a, 0, -wall_depth), (b, wall_top, 0), bricks))
    for x, wood, variant in doors:
        boxes.append(Box((x, 32, -wall_depth), (x + 16, wall_top, 0), bricks))
        boxes += leaf_boxes(door_sheet(wood, variant),
                            lambda u, y, w, x=x: (x + u, y, -recess - THICK + w),
                            glass=x if "glass" in variant else None)
    view = View(((k, 0, -g), (0, -k, g)), origin, LIGHT)
    return render(view, boxes, SKY, SUN, SHADOW, GLASS)


# Three doors a block wide with a quarter block of wall between them, filling
# the frame's width at two pixels a texel: one variant each, in woods far apart
# in tone so each door reads on its own at 32 pixels.
DOORS = ((3, "spruce", ""), (24, "cherry", "glass"), (45, "acacia", "barred"))
K, G = 2, 1                             # icon pixels to a texel across, and in depth
WALL_TOP, WALL_DEPTH, RECESS = 60, 16, 2
ORIGIN = (0, 118)                       # where the foot of the wall's face meets the frame's left
GROUND_BACK = -300                      # grass runs on behind the wall, seen through the windows


def build_icon():
    return scene(DOORS, K, G, WALL_TOP, WALL_DEPTH, RECESS, ORIGIN, ground_back=GROUND_BACK)


if __name__ == "__main__":
    write_png(OUT, build_icon())
