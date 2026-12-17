#!/usr/bin/env python3
"""Create: Workshop & Mechanisms - textures (PIL, our own pixel art in Create's palette), block/item models (our own
shapes; they reference Create Legacy+'s MIT-era textures create:block/... where a Create part is meant), blockstates,
lang (incl. Ponder texts parsed from WsPonder.java), recipes, the punch card GUI.
Run from the repo root: python3 tools/gen_assets.py   (the .bbmodel copies for Blockbench: tools/to_bbmodel.py)"""
import json, os, re, random
from PIL import Image, ImageDraw

M = 'createworkshop'
A = 'src/main/resources/assets/' + M
CORE = os.path.expanduser('~/mc-mods/create-legacy/src/main/resources/assets/create/textures/block/')
random.seed(7)


def w(path, obj):
    path = A + '/' + path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1) if not isinstance(obj, str) else f.write(obj)


def core(name):
    return Image.open(CORE + name + '.png').convert('RGBA').crop((0, 0, 16, 16))


def save(kind, name, im):
    p = A + '/textures/%s/%s.png' % (kind, name)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)


def new(c=(0, 0, 0, 0), size=16):
    im = Image.new('RGBA', (size, size), c)
    return im, ImageDraw.Draw(im)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + (c[3] if len(c) > 3 else 255,)


# Create palette
BRASS, BRASS_D, BRASS_L = (232, 184, 84, 255), (166, 112, 44, 255), (252, 228, 140, 255)
COPPER, COPPER_D, COPPER_L = (196, 98, 64, 255), (126, 54, 38, 255), (232, 146, 104, 255)
IRON, IRON_D, IRON_L = (150, 154, 160, 255), (82, 86, 94, 255), (204, 208, 214, 255)
WOOD, WOOD_D, WOOD_L = (142, 102, 62, 255), (92, 62, 36, 255), (178, 134, 84, 255)
DARK = (36, 30, 26, 255)
CREAM, CREAM_D = (240, 230, 206, 255), (210, 196, 166, 255)
LEATHER, LEATHER_D, LEATHER_L = (120, 74, 44, 255), (80, 46, 28, 255), (150, 96, 58, 255)
TERRA, TERRA_D, TERRA_L = (176, 96, 62, 255), (134, 68, 44, 255), (202, 122, 84, 255)


def gen_textures():
    # differential window: brass frame, dark window, a bevel ring gear's teeth showing
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 12], fill=DARK)
    for i in range(8):
        x = 4 + i
        d.point((x, 4 if i % 2 == 0 else 5), fill=BRASS_L); d.point((x, 11 if i % 2 == 0 else 10), fill=BRASS_D)
    d.ellipse([5, 5, 10, 10], outline=BRASS); d.point((7, 7), fill=IRON); d.point((8, 8), fill=IRON_D)
    d.rectangle([3, 3, 12, 12], outline=BRASS_D)
    save('block', 'differential_window', im)
    # planetary: andesite frame, ring with three planets
    im = core('andesite_casing'); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 12], fill=DARK)
    d.ellipse([3, 3, 12, 12], outline=IRON)
    for (x, y) in ((7, 4), (4, 9), (10, 9)):
        d.ellipse([x - 1, y - 1, x + 2, y + 2], fill=BRASS, outline=BRASS_D)
    d.rectangle([7, 7, 8, 8], fill=BRASS_L)
    save('block', 'planetary_window', im)
    # bellows leather with folds, board, nozzle
    im, d = new(LEATHER)
    for y in range(16):
        c = LEATHER_L if y % 4 == 0 else LEATHER_D if y % 4 == 2 else LEATHER
        d.line([(0, y), (15, y)], fill=c)
    for i in range(20):
        d.point((random.randrange(16), random.randrange(16)), fill=shade(LEATHER, 0.85))
    save('block', 'bellows_leather', im)
    im, d = new(WOOD)
    for x in range(16):
        d.line([(x, 0), (x, 15)], fill=WOOD_L if x % 5 == 0 else WOOD if x % 5 in (1, 2) else shade(WOOD, 0.9))
    d.rectangle([0, 0, 15, 15], outline=WOOD_D)
    for p in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point(p, fill=IRON_L)
    d.rectangle([6, 6, 9, 9], fill=IRON, outline=IRON_D)
    save('block', 'bellows_board', im)
    # iron ram / anvil steel
    im, d = new(IRON_D)
    for y in range(16):
        d.line([(0, y), (15, y)], fill=shade(IRON, 0.75 + 0.25 * (1 - abs(y - 7) / 8)))
    d.rectangle([0, 0, 15, 15], outline=(60, 62, 68, 255))
    d.line([(1, 1), (14, 1)], fill=IRON_L)
    save('block', 'forge_steel', im)
    im, d = new((92, 96, 104, 255))
    for i in range(40):
        x, y = random.randrange(16), random.randrange(16)
        d.point((x, y), fill=shade((92, 96, 104, 255), random.choice((0.85, 1.12))))
    d.rectangle([0, 0, 15, 15], outline=(58, 60, 66, 255))
    d.line([(1, 7), (14, 7)], fill=(120, 124, 132, 255))
    save('block', 'anvil_face', im)
    # sieve mesh (cutout grid) + three mesh items
    for name, col, step in (('string', (236, 232, 222, 255), 3), ('andesite', (170, 172, 166, 255), 2), ('brass', BRASS, 2)):
        im, d = new()
        for i in range(0, 16, step):
            d.line([(i, 0), (i, 15)], fill=col); d.line([(0, i), (15, i)], fill=shade(col, 0.85))
        d.rectangle([0, 0, 15, 15], outline=shade(col, 0.7))
        save('block', 'mesh_' + name, im)
        it, di = new()
        di.rectangle([1, 1, 14, 14], outline=WOOD_D if name == 'string' else shade(col, 0.6))
        di.rectangle([2, 2, 13, 13], outline=WOOD if name == 'string' else shade(col, 0.8))
        for i in range(3, 13, step):
            di.line([(i, 3), (i, 12)], fill=col); di.line([(3, i), (12, i)], fill=shade(col, 0.85))
        save('item', name + '_mesh', it)
    # potter's wheel top: clay-smeared wood disc
    im, d = new(WOOD)
    d.ellipse([0, 0, 15, 15], fill=(160, 146, 128, 255), outline=WOOD_D)
    d.ellipse([3, 3, 12, 12], outline=(182, 170, 152, 255))
    d.ellipse([6, 6, 9, 9], fill=(150, 136, 118, 255))
    save('block', 'wheel_top', im)
    # kiln: brick body, copper fire door, window; lit = glowing
    def bricks(base=(150, 72, 52, 255), mortar=(196, 180, 160, 255)):
        im, d = new(mortar)
        for row in range(4):
            y = row * 4
            off = 0 if row % 2 == 0 else 4
            for bx in range(-1, 3):
                x = bx * 8 + off
                c = shade(base, random.choice((0.9, 1.0, 1.08)))
                d.rectangle([x, y, x + 6, y + 2], fill=c)
        return im, d
    im, d = bricks(); save('block', 'kiln_side', im)
    im, d = bricks(); d.rectangle([5, 5, 10, 10], fill=DARK); d.rectangle([5, 5, 10, 10], outline=COPPER_D); save('block', 'kiln_top', im)
    for lit in (False, True):
        im, d = bricks()
        d.rectangle([2, 4, 13, 15], fill=COPPER, outline=COPPER_D)
        d.line([(2, 4), (13, 4)], fill=COPPER_L)
        d.rectangle([5, 7, 10, 10], fill=(255, 170, 60, 255) if lit else DARK, outline=COPPER_D)
        if lit:
            d.point((6, 9), fill=(255, 236, 150, 255)); d.point((8, 8), fill=(255, 220, 110, 255))
        for p in ((3, 6), (12, 6), (3, 13), (12, 13)):
            d.point(p, fill=COPPER_L)
        d.rectangle([11, 11, 12, 12], fill=BRASS)
        save('block', 'kiln_front' + ('_lit' if lit else ''), im)
    # terracotta vase (plain + greyscale for painting), roof tiles
    def vase(base):
        im, d = new(base)
        for y in range(16):
            d.line([(0, y), (15, y)], fill=shade(base, 0.9 + 0.1 * ((y // 2) % 2)))
        d.line([(0, 5), (15, 5)], fill=shade(base, 0.75)); d.line([(0, 6), (15, 6)], fill=shade(base, 1.15))
        for x in range(0, 16, 4):
            d.point((x + 1, 9), fill=shade(base, 0.7)); d.point((x + 3, 10), fill=shade(base, 0.7))
        return im
    save('block', 'vase', vase(TERRA))
    save('block', 'vase_paint', vase((214, 210, 204, 255)))
    im, d = new(TERRA_D)
    for row in range(4):
        y = row * 4
        for bx in range(-1, 3):
            x = bx * 6 + (3 if row % 2 else 0)
            d.ellipse([x, y - 1, x + 6, y + 4], fill=shade(TERRA, random.choice((0.92, 1.0, 1.06))), outline=TERRA_D)
            d.line([(x + 1, y + 3), (x + 5, y + 3)], fill=TERRA_L)
    save('block', 'roof_tiles', im)
    # clock face: cream plaster with a faint inner frame
    im, d = new(CREAM)
    for i in range(30):
        d.point((random.randrange(16), random.randrange(16)), fill=CREAM_D)
    d.rectangle([0, 0, 15, 15], outline=(222, 210, 182, 255))
    save('block', 'clock_face', im)
    # paint sprayer canister
    im = core('copper_casing'); d = ImageDraw.Draw(im)
    d.rectangle([4, 3, 11, 12], fill=(60, 70, 78, 255), outline=COPPER_D)
    for y in range(4, 12):
        d.point((5, y), fill=(120, 140, 150, 255))
    d.rectangle([4, 9, 11, 12], fill=(170, 70, 150, 255))
    d.line([(4, 9), (11, 9)], fill=(220, 120, 200, 255))
    save('block', 'sprayer_canister', im)
    # loom: warp threads (cutout), heddle wires, shuttle
    im, d = new()
    for x in range(1, 16, 2):
        d.line([(x, 0), (x, 15)], fill=(236, 230, 214, 255))
    save('block', 'warp_threads', im)
    im, d = new()
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], fill=IRON_L)
        d.point((x, 7), fill=IRON_D); d.point((x, 8), fill=IRON_D)
    save('block', 'heddle_wires', im)
    # dynamometer dial: brass casing with a cream gauge, ticks, red zone (centre at (8, 10))
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([2, 3, 13, 12], fill=CREAM, outline=BRASS_D)
    d.pieslice([3, 4, 12, 15], 180, 360, fill=CREAM_D)
    d.pieslice([4, 5, 11, 14], 180, 360, fill=CREAM)
    d.arc([3, 4, 12, 15], 315, 360, fill=(200, 50, 40, 255))
    for a in range(180, 361, 30):
        import math
        x = 8 + 4.5 * math.cos(math.radians(a)); y = 10 + 4.5 * math.sin(math.radians(a))
        d.point((round(x), round(y)), fill=DARK)
    d.rectangle([7, 10, 8, 11], fill=DARK)
    save('block', 'dynamometer_dial', im)
    # flow meter counter face: brass box, dark amber display window
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 13, 7], fill=(28, 20, 12, 255), outline=BRASS_D)
    d.rectangle([5, 10, 10, 13], fill=COPPER, outline=COPPER_D)
    d.line([(7, 10), (7, 13)], fill=COPPER_L)
    save('block', 'flow_meter_face', im)
    # ------------------------------------------------------------ items
    def head(kind, base, dk, lt):
        im, d = new()
        if kind == 'pickaxe_head':
            d.line([(2, 6), (7, 3), (8, 3), (13, 6)], fill=base, width=2); d.line([(3, 5), (7, 2)], fill=lt); d.rectangle([7, 4, 8, 6], fill=dk)
        elif kind == 'axe_head':
            d.polygon([(6, 3), (12, 2), (13, 9), (8, 10), (6, 7)], fill=base, outline=dk); d.line([(12, 3), (12, 8)], fill=lt); d.rectangle([4, 4, 6, 7], fill=dk)
        elif kind == 'shovel_head':
            d.polygon([(5, 3), (10, 3), (11, 9), (7, 12), (4, 9)], fill=base, outline=dk); d.line([(6, 4), (5, 8)], fill=lt); d.rectangle([7, 1, 8, 3], fill=dk)
        elif kind == 'sword_blade':
            d.line([(3, 12), (12, 3)], fill=base, width=3); d.line([(4, 11), (12, 3)], fill=lt); d.line([(2, 10), (5, 13)], fill=dk, width=2)
        else:
            d.rectangle([3, 3, 12, 5], fill=base, outline=dk); d.rectangle([3, 3, 5, 8], fill=base, outline=dk); d.line([(4, 3), (11, 3)], fill=lt)
        # forge glow line along the edge where it was hammered
        return im
    for m, b, dk, lt in (('iron', (200, 204, 210, 255), IRON_D, (240, 242, 246, 255)), ('gold', (250, 220, 70, 255), (180, 130, 20, 255), (255, 250, 170, 255))):
        for k in ('pickaxe_head', 'axe_head', 'shovel_head', 'sword_blade', 'hoe_head'):
            save('item', '%s_%s' % (m, k), head(k, b, dk, lt))
    im, d = new(); d.line([(3, 13), (13, 3)], fill=IRON_D, width=3); d.line([(3, 12), (12, 3)], fill=(214, 218, 224, 255)); save('item', 'iron_rod', im)
    im, d = new()
    d.polygon([(2, 4), (13, 2), (14, 11), (3, 13)], fill=(236, 230, 214, 255), outline=(176, 168, 150, 255))
    for i in range(3, 13, 2):
        d.line([(3, i + 1), (13, i - 1)], fill=(214, 206, 188, 255))
    d.line([(8, 3), (9, 12)], fill=(200, 190, 170, 255))
    save('item', 'woven_cloth', im)
    im, d = new()
    d.rectangle([2, 1, 13, 14], fill=(226, 206, 160, 255), outline=(160, 128, 80, 255))
    d.polygon([(10, 1), (13, 1), (13, 4)], fill=(0, 0, 0, 0))
    for (x, y) in ((4, 4), (6, 6), (8, 4), (4, 8), (8, 8), (10, 10), (6, 11), (10, 6)):
        d.point((x, y), fill=DARK)
    save('item', 'punch_card', im)
    clay = (168, 172, 186, 255)
    im, d = new(); d.polygon([(4, 6), (11, 6), (10, 13), (5, 13)], fill=clay, outline=shade(clay, .7)); d.rectangle([3, 4, 12, 6], fill=shade(clay, 1.1), outline=shade(clay, .7)); save('item', 'greenware_0', im)
    im, d = new(); d.ellipse([4, 6, 11, 14], fill=clay, outline=shade(clay, .7)); d.rectangle([6, 2, 9, 7], fill=clay, outline=shade(clay, .7)); d.line([(5, 2), (10, 2)], fill=shade(clay, 1.15)); save('item', 'greenware_1', im)
    im, d = new()
    for i in range(3):
        d.chord([2, 3 + i * 3, 13, 9 + i * 3], 180, 360, fill=shade(clay, 1 - i * .08), outline=shade(clay, .7))
    save('item', 'greenware_2', im)
    # rug item: two layers tinted by the item colour handler
    im, d = new(); d.rectangle([1, 4, 14, 11], fill=(255, 255, 255, 255)); save('item', 'rug_base', im)
    im, d = new()
    for (x, y) in ((3, 5), (6, 6), (9, 5), (12, 6), (4, 8), (7, 9), (10, 8), (13, 9)):
        d.rectangle([x - 1, y, x, y + 1], fill=(255, 255, 255, 255))
    d.line([(1, 4), (14, 4)], fill=(235, 235, 235, 255)); d.line([(1, 11), (14, 11)], fill=(235, 235, 235, 255))
    save('item', 'rug_pattern', im)
    # ------------------------------------------------------------ GUI: punch card editor (Create screen style)
    g = Image.new('RGBA', (256, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(g)
    W, H = 200, 168
    d.rectangle([0, 0, W - 1, H - 1], fill=(138, 98, 46, 255))
    d.rectangle([1, 1, W - 2, H - 2], fill=(214, 168, 86, 255))
    d.rectangle([3, 3, W - 4, H - 4], fill=(170, 124, 58, 255))
    d.rectangle([4, 4, W - 5, H - 5], fill=(238, 222, 186, 255))
    for y in range(4, H - 4, 3):
        d.line([(4, y), (W - 5, y)], fill=(232, 214, 176, 255))
    d.rectangle([16, 9, 126, 25], fill=(78, 60, 46, 255), outline=(52, 40, 30, 255))     # name plate
    d.rectangle([16, 30, 16 + 8 * 13 + 7, 30 + 8 * 13 + 7], fill=(226, 206, 160, 255), outline=(160, 128, 80, 255))   # the card
    d.polygon([(16 + 8 * 13 + 7 - 8, 30), (16 + 8 * 13 + 7, 30), (16 + 8 * 13 + 7, 38)], fill=(238, 222, 186, 255))
    d.rectangle([128, 42, 128 + 8 * 7 + 7, 42 + 8 * 7 + 7], fill=(78, 60, 46, 255))          # preview frame
    for (x, y) in ((6, 6), (W - 8, 6), (6, H - 8), (W - 8, H - 8)):
        d.rectangle([x, y, x + 2, y + 2], fill=(150, 110, 52, 255))
    # hole sprites at (200,0) blank and (213,0) punched, 13x13
    d.ellipse([202, 2, 210, 10], outline=(196, 172, 128, 255))
    d.ellipse([215, 2, 223, 10], fill=(40, 30, 24, 255), outline=(120, 92, 54, 255))
    d.point((218, 4), fill=(80, 64, 50, 255))
    os.makedirs(A + '/textures/gui', exist_ok=True)
    g.save(A + '/textures/gui/punch_card.png')


# ------------------------------------------------------------------ models
N = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}


def box(a, b, tex, faces='nsewud', rot=None, tint=False, uv=None):
    t = tex if isinstance(tex, dict) else {k: tex for k in 'nsewud'}
    f = {}
    for k in faces:
        fd = {'texture': '#' + t.get(k, t.get('*', 'x'))}
        if tint: fd['tintindex'] = 0
        if uv and k in uv: fd['uv'] = uv[k]
        f[N[k]] = fd
    e = {'from': a, 'to': b, 'faces': f}
    if rot: e['rotation'] = rot
    return e


def model(name, textures, elements, parent='block/block', ao=True):
    d = {'parent': parent, 'textures': textures, 'elements': elements}
    if not ao: d['ambientocclusion'] = False
    w('models/block/%s.json' % name, d)


def gen_models():
    C = 'create:block/'
    # differential: brass casing open on the back and sides around the cage, shaft plates on output + inputs
    model('differential', {'particle': C + 'brass_casing', 'c': C + 'brass_casing', 'g': C + 'brass_gearbox', 'win': M + ':block/differential_window'}, [
        box([0, 0, 0], [16, 16, 2], {'n': 'g', 's': 'c', '*': 'c'}),
        box([0, 0, 2], [2, 16, 16], {'w': 'g', 'e': 'c', '*': 'c'}),
        box([14, 0, 2], [16, 16, 16], {'e': 'g', 'w': 'c', '*': 'c'}),
        box([2, 0, 14], [14, 2, 16], 'c'), box([2, 14, 14], [14, 16, 16], 'c'),
        box([2, 0, 2], [14, 1, 3], 'c'), box([2, 15, 2], [14, 16, 3], 'c'),
    ])
    # cage (authored with the output up): crown gear + spider + side pinions
    model('diff_cage', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'a': C + 'axis', 'i': C + 'industrial_iron'}, [
        box([3, 10, 3], [13, 12, 13], 'b'),
        box([7, 12, 7], [9, 16, 9], 'a'),
        box([2, 10, 7], [3, 12, 9], 'b'), box([13, 10, 7], [14, 12, 9], 'b'), box([7, 10, 2], [9, 12, 3], 'b'), box([7, 10, 13], [9, 12, 14], 'b'),
        box([4, 6, 6], [12, 8, 10], 'i'),
        box([2, 5, 5], [4, 9, 11], 'b'), box([12, 5, 5], [14, 9, 11], 'b'),
    ])
    # planetary: andesite encased shaft frame along Y with ring windows on two sides
    model('planetary_gearset', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'g': C + 'gearbox', 'win': M + ':block/planetary_window'}, [
        box([0, 0, 0], [16, 2, 16], {'d': 'g', 'u': 'c', '*': 'c'}), box([0, 14, 0], [16, 16, 16], {'u': 'g', 'd': 'c', '*': 'c'}),
        box([0, 2, 0], [2, 14, 16], 'c'), box([14, 2, 0], [16, 14, 16], 'c'),
        box([2, 2, 0], [4, 14, 1], 'c'), box([12, 2, 0], [14, 14, 1], 'c'), box([2, 2, 15], [4, 14, 16], 'c'), box([12, 2, 15], [14, 14, 16], 'c'),
    ])
    model('planets', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([7, 6, 1], [9, 10, 15], 'i'),
        box([6, 7, 1.5], [10, 9, 14.5], 'b'),
        box([3, 7, 6], [6, 9, 10], 'b'), box([10, 7, 6], [13, 9, 10], 'b'),
    ])
    # bellows (nozzle north, crank post south)
    model('mechanical_bellows', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'cu': C + 'copper_casing', 'g': C + 'gearbox', 'w': M + ':block/bellows_board'}, [
        box([0, 0, 0], [16, 4, 16], {'u': 'w', '*': 'c'}),
        box([2, 4, 12], [14, 14, 16], {'s': 'g', '*': 'c'}),
        box([6, 4, 0], [10, 8, 3], 'cu'),
        box([7, 5, -1], [9, 7, 0], 'cu', 'nsewud'),
    ])
    model('bellows_leather', {'particle': M + ':block/bellows_leather', 'l': M + ':block/bellows_leather'}, [box([2, 4, 3], [14, 10, 12], 'l')])
    model('bellows_board', {'particle': M + ':block/bellows_board', 'w': M + ':block/bellows_board', 'i': C + 'industrial_iron'}, [
        box([1, 4, 2], [15, 5.5, 12.5], 'w'), box([6, 5.5, 11], [10, 6.5, 14], 'i')])
    # drop hammer housing (shaft along z authored), guide rails, ram
    model('drop_hammer', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'i': C + 'industrial_iron', 's': M + ':block/forge_steel'}, [
        box([0, 6, 2], [16, 16, 14], 'c'),
        box([1, 0, 7], [3, 6, 9], 's'), box([13, 0, 7], [15, 6, 9], 's'),
        box([0, 4, 6], [4, 6, 10], 'i'), box([12, 4, 6], [16, 6, 10], 'i'),
    ])
    model('drop_ram', {'particle': M + ':block/forge_steel', 's': M + ':block/forge_steel', 'i': C + 'industrial_iron'}, [
        box([4, 2, 4], [12, 7, 12], 's'), box([7, 7, 7], [9, 15, 9], 'i'), box([3, 4, 7], [4, 6, 9], 'i'), box([12, 4, 7], [13, 6, 9], 'i')])
    model('forging_anvil', {'particle': M + ':block/anvil_face', 'f': M + ':block/anvil_face', 's': M + ':block/forge_steel', 'i': C + 'industrial_iron'}, [
        box([2, 0, 2], [14, 3, 14], 'i'), box([4, 3, 5], [12, 7, 11], 's'), box([1, 7, 3], [15, 12, 13], {'u': 'f', '*': 's'}),
        box([15, 9, 6], [16, 12, 10], 's')])
    # sieve (shaft along z authored): posts, rims, funnel
    model('mechanical_sieve', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'a': C + 'andesite_block', 'g': C + 'gearbox'}, [
        box([0, 0, 0], [2, 16, 2], 'a'), box([14, 0, 0], [16, 16, 2], 'a'), box([0, 0, 14], [2, 16, 16], 'a'), box([14, 0, 14], [16, 16, 16], 'a'),
        box([2, 13, 0], [14, 16, 2], 'c'), box([2, 13, 14], [14, 16, 16], 'c'), box([0, 13, 2], [2, 16, 14], 'c'), box([14, 13, 2], [16, 16, 14], 'c'),
        box([3, 0, 3], [13, 4, 13], 'c'), box([0, 6, 6], [16, 10, 10], {'n': 'g', 's': 'g', '*': 'c'}, 'ewud'),
    ])
    model('sieve_mesh', {'particle': M + ':block/mesh_andesite', 'm': M + ':block/mesh_andesite', 'w': C + 'andesite_casing'}, [
        box([1, 10.5, 1], [15, 10.5, 15], 'm', 'ud'), box([1, 10, 1], [15, 11, 2], 'w'), box([1, 10, 14], [15, 11, 15], 'w'),
        box([1, 10, 2], [2, 11, 14], 'w'), box([14, 10, 2], [15, 11, 14], 'w')])
    # potter's wheel
    model('potters_wheel', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'a': C + 'andesite_block', 'p': 'minecraft:blocks/planks_spruce'}, [
        box([0, 0, 0], [16, 2, 16], 'a'), box([2, 2, 2], [14, 10, 14], 'c'), box([0, 10, 0], [16, 11, 16], 'p')])
    model('wheel_disc', {'particle': M + ':block/wheel_top', 't': M + ':block/wheel_top', 'p': 'minecraft:blocks/planks_spruce', 'a': C + 'axis'}, [
        box([2, 11, 2], [14, 13, 14], {'u': 't', '*': 'p'}), box([7, 10.5, 7], [9, 11, 9], 'a')])
    # kiln
    for lit in ('', '_lit'):
        model('kiln' + lit, {'particle': M + ':block/kiln_side', 's': M + ':block/kiln_side', 'f': M + ':block/kiln_front' + lit, 't': M + ':block/kiln_top', 'cu': C + 'copper_casing'}, [
            box([0, 0, 0], [16, 13, 16], {'n': 'f', 'u': 't', '*': 's'}),
            box([1, 13, 1], [15, 14, 15], {'u': 't', '*': 's'}),
            box([5, 14, 5], [11, 16, 11], {'u': 't', '*': 'cu'}),
        ])
    for n, t, tint in (('terracotta_vase', 'vase', False), ('painted_vase', 'vase_paint', True)):
        model(n, {'particle': M + ':block/' + t, 'v': M + ':block/' + t}, [
            box([5, 0, 5], [11, 2, 11], 'v', tint=tint), box([3, 2, 3], [13, 10, 13], 'v', tint=tint), box([5, 10, 5], [11, 13, 11], 'v', tint=tint),
            box([4, 13, 4], [12, 15, 12], 'v', tint=tint), box([5, 14.9, 5], [11, 14.9, 11], {'u': 'x'}, 'u')])
        # (the last face is the dark mouth)
    for n in ('terracotta_vase', 'painted_vase'):
        p = A + '/models/block/%s.json' % n
        d = json.load(open(p)); d['textures']['x'] = 'minecraft:blocks/coal_block'; json.dump(d, open(p, 'w'), indent=1)
    w('models/block/roof_tiles.json', {'parent': 'block/cube_all', 'textures': {'all': M + ':block/roof_tiles'}})
    w('models/block/clock_face.json', {'parent': 'block/cube_all', 'textures': {'all': M + ':block/clock_face'}})
    model('clock_movement', {'particle': C + 'brass_casing', 'c': C + 'brass_casing', 'g': C + 'brass_gearbox'}, [box([0, 0, 0], [16, 16, 16], {'s': 'g', '*': 'c'})])
    # paint sprayer (nozzle north, shaft south)
    model('paint_sprayer', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'k': M + ':block/sprayer_canister', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([2, 2, 6], [14, 12, 14], {'w': 'k', 'e': 'k', '*': 'c'}),
        box([4, 4, 14], [12, 12, 16], 'i'),
        box([5, 5, 3], [11, 11, 6], 'b'), box([6.5, 6.5, 0], [9.5, 9.5, 3], 'i'),
        box([4, 12, 8], [12, 15, 13], 'c'),
    ])
    model('sprayer_rod', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [box([12.5, 3, 6], [14.5, 5, 12], 'i'), box([12, 2.5, 5], [15, 5.5, 6], 'b')])
    # kinetic loom (front north)
    model('kinetic_loom', {'particle': 'minecraft:blocks/planks_spruce', 'p': 'minecraft:blocks/planks_spruce', 'l': 'minecraft:blocks/log_spruce', 'a': C + 'andesite_casing', 't': M + ':block/warp_threads', 'g': C + 'gearbox'}, [
        box([0, 0, 0], [2, 14, 2], 'l'), box([14, 0, 0], [16, 14, 2], 'l'), box([0, 0, 14], [2, 16, 16], 'l'), box([14, 0, 14], [16, 16, 16], 'l'),
        box([0, 14, 0], [2, 16, 16], 'p'), box([14, 14, 0], [16, 16, 16], 'p'),
        box([0, 2, 2], [2, 4, 14], 'p'), box([14, 2, 2], [16, 4, 14], 'p'),
        box([2, 8, 13], [14, 10, 15], 'l'),
        box([2, 9.5, 3], [14, 9.5, 13], 't', 'ud'),
        box([5, 4, 14], [11, 12, 16], {'s': 'g', '*': 'a'}),
    ])
    model('loom_heddle', {'particle': 'minecraft:blocks/planks_spruce', 'p': 'minecraft:blocks/planks_spruce', 'h': M + ':block/heddle_wires'}, [
        box([2, 13, 7], [14, 14, 8], 'p'), box([2, 7, 7.5], [14, 13, 7.5], 'h', 'ns')])
    model('loom_shuttle', {'particle': 'minecraft:blocks/planks_birch', 'w': 'minecraft:blocks/planks_birch', 'b': C + 'brass_block'}, [
        box([5, 9.5, 9], [11, 10.5, 10.5], 'w'), box([4, 9.7, 9.3], [5, 10.3, 10.2], 'b'), box([11, 9.7, 9.3], [12, 10.3, 10.2], 'b')])
    model('loom_beam', {'particle': 'minecraft:blocks/log_spruce', 'l': 'minecraft:blocks/log_spruce'}, [box([2, 8, 1], [14, 10, 3], 'l')])
    model('patterned_rug', {'particle': 'minecraft:blocks/wool_colored_white', 'w': 'minecraft:blocks/wool_colored_white'}, [box([0, 0, 0], [16, 1, 16], 'w', 'nsewd')])
    # dynamometer: brass encased shaft with dial faces (authored along Y)
    w('models/block/dynamometer.json', {'parent': 'create:block/encased_shaft/block_brass', 'textures': {'casing': M + ':block/dynamometer_dial', 'particle': C + 'brass_casing'}})
    model('dyno_needle', {'particle': 'minecraft:blocks/redstone_block', 'r': 'minecraft:blocks/redstone_block', 'i': C + 'industrial_iron'}, [
        box([7.6, 8, -0.4], [8.4, 12.5, -0.05], 'r'), box([7.3, 7.3, -0.5], [8.7, 8.7, -0.05], 'i')])
    # flow meter (authored along Y): pipe + brass counter
    model('flow_meter', {'particle': C + 'brass_casing', 'p': C + 'fluid_pipe_body_u', 'f': M + ':block/flow_meter_face', 'c': C + 'brass_casing', 'fl': C + 'fluid_pipe_flange'}, [
        box([4, 0, 4], [12, 16, 12], {'*': 'p'}, 'nsew'),
        box([3, 3, 3], [13, 13, 13], {'u': 'c', 'd': 'c', '*': 'f'}),
        box([3.5, 0, 3.5], [12.5, 2, 12.5], 'fl', 'nsewud'), box([3.5, 14, 3.5], [12.5, 16, 12.5], 'fl', 'nsewud'),
    ])


FACING_ROT = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
H = {k: v for k, v in FACING_ROT.items() if k in ('north', 'east', 'south', 'west')}
AXIS_Y = {'axis=x': {'x': 90, 'y': 90}, 'axis=y': {}, 'axis=z': {'x': 90}}


def v(m, **r):
    d = {'model': M + ':' + m}; d.update(r); return d


def gen_blockstates():
    def facing(name, m=None, rots=FACING_ROT, extra=''):
        w('blockstates/%s.json' % name, {'variants': {'facing=%s%s' % (f, extra): v(m or name, **r) for f, r in rots.items()}})
    facing('differential'); facing('paint_sprayer')
    for n in ('mechanical_bellows', 'drop_hammer', 'mechanical_sieve', 'clock_movement', 'kinetic_loom'): facing(n, rots=H)
    w('blockstates/kiln.json', {'variants': {'facing=%s,lit=%s' % (f, l): v('kiln' + ('_lit' if l == 'true' else ''), **r) for f, r in H.items() for l in ('false', 'true')}})
    for n in ('planetary_gearset', 'dynamometer', 'flow_meter'):
        w('blockstates/%s.json' % n, {'variants': {k: v(n, uvlock=True, **r) if n != 'flow_meter' else v(n, **r) for k, r in AXIS_Y.items()}})
    for n in ('forging_anvil', 'potters_wheel', 'terracotta_vase', 'roof_tiles', 'clock_face', 'patterned_rug'):
        w('blockstates/%s.json' % n, {'variants': {'normal': v(n)}})
    colours = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'silver', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
    w('blockstates/painted_vase.json', {'variants': {'color=%s' % c: v('painted_vase') for c in colours}})
    parts = {0: 'diff_cage', 1: 'planets', 2: 'bellows_board', 3: 'bellows_leather', 4: 'drop_ram', 5: 'sieve_mesh', 6: 'wheel_disc', 7: 'loom_heddle',
             8: 'loom_shuttle', 9: 'loom_beam', 10: 'dyno_needle', 11: 'drop_ram', 12: 'sprayer_rod'}
    w('blockstates/render_part.json', {'variants': {'part=%d' % k: v(parts.get(k, 'diff_cage')) for k in range(16)}})
    # item models
    blocks = ('differential', 'planetary_gearset', 'mechanical_bellows', 'drop_hammer', 'forging_anvil', 'mechanical_sieve', 'potters_wheel', 'terracotta_vase',
              'painted_vase', 'roof_tiles', 'clock_movement', 'clock_face', 'paint_sprayer', 'kinetic_loom', 'dynamometer', 'flow_meter')
    for n in blocks: w('models/item/%s.json' % n, {'parent': M + ':block/' + n})
    w('models/item/kiln.json', {'parent': M + ':block/kiln'})
    w('models/item/patterned_rug.json', {'parent': 'item/generated', 'textures': {'layer0': M + ':item/rug_base', 'layer1': M + ':item/rug_pattern'}})
    items = ['iron_rod', 'woven_cloth', 'punch_card', 'string_mesh', 'andesite_mesh', 'brass_mesh'] + ['%s_%s' % (m, k) for m in ('iron', 'gold') for k in ('pickaxe_head', 'axe_head', 'shovel_head', 'sword_blade', 'hoe_head')]
    for n in items: w('models/item/%s.json' % n, {'parent': 'item/generated', 'textures': {'layer0': M + ':item/' + n}})
    for i in range(3): w('models/item/greenware_%d.json' % i, {'parent': 'item/generated', 'textures': {'layer0': M + ':item/greenware_%d' % i}})


NAMES = {'differential': 'Differential', 'planetary_gearset': 'Planetary Gearset', 'mechanical_bellows': 'Mechanical Bellows', 'drop_hammer': 'Drop Hammer',
         'forging_anvil': 'Forging Anvil', 'mechanical_sieve': 'Mechanical Sieve', 'potters_wheel': "Potter's Wheel", 'kiln': 'Kiln', 'terracotta_vase': 'Terracotta Vase',
         'roof_tiles': 'Terracotta Roof Tiles', 'clock_movement': 'Clock Movement', 'clock_face': 'Clock Face', 'paint_sprayer': 'Paint Sprayer', 'kinetic_loom': 'Kinetic Loom',
         'patterned_rug': 'Patterned Rug', 'dynamometer': 'Dynamometer', 'flow_meter': 'Flow Meter', 'render_part': 'Moving Part'}
ITEMS = {'iron_rod': 'Iron Rod', 'woven_cloth': 'Woven Cloth', 'punch_card': 'Punch Card', 'string_mesh': 'String Mesh', 'andesite_mesh': 'Andesite Mesh',
         'brass_mesh': 'Brass Mesh', 'greenware_0': 'Flower Pot Greenware', 'greenware_1': 'Vase Greenware', 'greenware_2': 'Roof Tile Greenware'}
for m, mn in (('iron', 'Iron'), ('gold', 'Golden')):
    for k, kn in (('pickaxe_head', 'Pickaxe Head'), ('axe_head', 'Axe Head'), ('shovel_head', 'Shovel Head'), ('sword_blade', 'Sword Blade'), ('hoe_head', 'Hoe Head')):
        ITEMS['%s_%s' % (m, k)] = '%s %s' % (mn, kn)
COLOUR_NAMES = {'white': 'White', 'orange': 'Orange', 'magenta': 'Magenta', 'lightBlue': 'Light Blue', 'yellow': 'Yellow', 'lime': 'Lime', 'pink': 'Pink', 'gray': 'Gray',
                'silver': 'Light Gray', 'cyan': 'Cyan', 'purple': 'Purple', 'blue': 'Blue', 'brown': 'Brown', 'green': 'Green', 'red': 'Red', 'black': 'Black'}


def gen_lang():
    L = ['itemGroup.%s=Create: Workshop & Mechanisms' % M]
    L += ['tile.%s.%s.name=%s' % (M, k, n) for k, n in NAMES.items()]
    L += ['tile.%s.painted_vase.%s.name=%s Vase' % (M, k, n) for k, n in COLOUR_NAMES.items()]
    L += ['item.%s.%s.name=%s' % (M, k, n) for k, n in ITEMS.items()]
    java = ''.join(open('src/main/java/com/pride/workshop/%s.java' % f).read() for f in ('WsPonder', 'EngPonder', 'DrivePonder', 'ShopPonder', 'SensePonder'))
    for m in re.finditer(r'scene\(r, base, "([a-z_.]+)", b -> \{   // title: ([^\n]+)\n(.*?)\n        \}, ', java, re.S):
        L.append('title.ponder.%s=%s' % (m.group(1), m.group(2)))
        for i, s in enumerate(re.findall(r'b\.addTooltip\([^"]*"([^"]*)"\);', m.group(3))):
            L.append('tooltip.ponder.%s.%d=%s' % (m.group(1), i, s))
    w('lang/en_us.lang', '\n'.join(L) + '\n')


def key(it):
    if isinstance(it, tuple): return {'item': it[0], 'data': it[1]}
    if it.startswith('ore:'): return {'type': 'forge:ore_dict', 'ore': it[4:]}
    if it in ('minecraft:sand', 'minecraft:coal', 'create:gearbox', 'minecraft:log', 'minecraft:planks', 'minecraft:stone', 'minecraft:dye', 'minecraft:wool', 'create:ingredient', 'create:casing'):
        return {'item': it, 'data': 0}   # items with subtypes need a data value
    return {'item': it}


def shaped(name, pattern, k, count=1, result=None):
    w('recipes/%s.json' % name, {'type': 'forge:ore_shaped', 'pattern': pattern, 'key': {c: key(i) for c, i in k.items()},
                                 'result': result or {'item': M + ':' + name, 'count': count}})


def shapeless(name, ingredients, result):
    w('recipes/%s.json' % name, {'type': 'forge:ore_shapeless', 'ingredients': [key(i) for i in ingredients], 'result': result})


def gen_recipes():
    ING = lambda n: ('create:ingredient', {'electron_tube': 10, 'precision_mechanism': 14, 'andesite_alloy': 15, 'copper_ingot': 16, 'brass_ingot': 18,
                                           'copper_sheet': 22, 'brass_sheet': 23, 'iron_sheet': 24, 'propeller': 7}[n])
    CAS_A, CAS_C, CAS_B = ('create:casing', 0), ('create:casing', 1), ('create:casing', 2)
    ROD = M + ':iron_rod'
    shaped('differential', [' X ', 'XCX', ' P '], {'X': 'create:shaft', 'C': CAS_B, 'P': ING('precision_mechanism')})
    shaped('planetary_gearset', [' S ', 'XCX', ' S '], {'S': 'create:cogwheel_small', 'X': 'create:shaft', 'C': CAS_A})
    shaped('mechanical_bellows', ['PPP', 'LLL', 'AXA'], {'P': 'ore:plankWood', 'L': 'minecraft:leather', 'A': ING('andesite_alloy'), 'X': 'create:shaft'})
    shaped('drop_hammer', [' X ', 'RCR', ' I '], {'X': 'create:shaft', 'R': ROD, 'C': CAS_C, 'I': 'minecraft:iron_block'})
    shaped('forging_anvil', ['III', ' i ', 'AAA'], {'I': 'minecraft:iron_block', 'i': 'minecraft:iron_ingot', 'A': ING('andesite_alloy')})
    shaped('mechanical_sieve', ['A A', 'RXR', 'ACA'], {'A': ING('andesite_alloy'), 'R': ROD, 'X': 'create:shaft', 'C': CAS_A})
    shaped('potters_wheel', ['SSS', 'ACA', ' X '], {'S': 'ore:slabWood', 'A': ING('andesite_alloy'), 'C': CAS_A, 'X': 'create:shaft'})
    shaped('kiln', ['BBB', 'BFB', 'BCB'], {'B': 'minecraft:brick_block', 'F': 'minecraft:furnace', 'C': ING('copper_sheet')})
    shaped('clock_movement', ['P', 'C', 'X'], {'P': ING('precision_mechanism'), 'C': CAS_B, 'X': 'create:shaft'})
    shaped('clock_face', ['QQQ', 'QBQ', 'QQQ'], {'Q': 'minecraft:quartz', 'B': ING('brass_sheet')}, 8)
    shaped('paint_sprayer', [' B ', 'CKC', ' X '], {'B': 'minecraft:bucket', 'C': ING('copper_sheet'), 'K': CAS_C, 'X': 'create:shaft'})
    shaped('kinetic_loom', ['RSR', 'PAP', 'PXP'], {'R': ROD, 'S': 'minecraft:string', 'P': 'ore:plankWood', 'A': ING('andesite_alloy'), 'X': 'create:shaft'})
    shaped('dynamometer', [' E ', 'XCX', ' S '], {'E': ING('electron_tube'), 'X': 'create:shaft', 'C': CAS_B, 'S': ING('brass_sheet')})
    shaped('flow_meter', [' E ', 'PBP'], {'E': ING('electron_tube'), 'P': 'create:fluid_pipe', 'B': ING('brass_sheet')}, 2)
    shaped('punch_card', ['PP', 'PP'], {'P': 'minecraft:paper'}, 2)
    shaped('string_mesh', ['SSS', 'SSS', 'SSS'], {'S': 'minecraft:string'})
    shaped('andesite_mesh', ['A A', ' S ', 'A A'], {'A': ING('andesite_alloy'), 'S': M + ':string_mesh'})
    shaped('brass_mesh', ['B B', ' S ', 'B B'], {'B': ING('brass_sheet'), 'S': M + ':andesite_mesh'})
    shaped('roof_tiles_from_bricks', ['BB', 'BB'], {'B': 'minecraft:brick'}, result={'item': M + ':roof_tiles', 'count': 2})
    # forged heads + sticks = the tool, Unbreaking I (the forging is worth it)
    tools = {'pickaxe_head': ('pickaxe', 2), 'axe_head': ('axe', 2), 'shovel_head': ('shovel', 2), 'sword_blade': ('sword', 1), 'hoe_head': ('hoe', 2)}
    for m, vm in (('iron', 'iron'), ('gold', 'golden')):
        for k, (tool, sticks) in tools.items():
            shapeless('%s_%s_from_head' % (m, tool), [M + ':%s_%s' % (m, k)] + ['ore:stickWood'] * sticks,
                      {'item': 'minecraft:%s_%s' % (vm, tool), 'nbt': {'ench': [{'id': 34, 'lvl': 1}]}})
    shapeless('sail_from_cloth', [M + ':woven_cloth', 'ore:stickWood', 'ore:stickWood'], {'item': 'create:sail', 'count': 2})


MODULES = ('gen_eng', 'gen_drive', 'gen_shop', 'gen_sense')   # 0.2 modules: each has gen() + NAMES / ITEMS dicts


if __name__ == '__main__':
    import importlib, sys
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    gen_textures(); gen_models(); gen_blockstates(); gen_recipes()
    for mn in MODULES:
        if not os.path.exists(os.path.join(os.path.dirname(os.path.abspath(__file__)), mn + '.py')): continue
        mod = importlib.import_module(mn)
        mod.gen(); NAMES.update(getattr(mod, 'NAMES', {})); ITEMS.update(getattr(mod, 'ITEMS', {}))
    gen_lang()
    print('ok')
