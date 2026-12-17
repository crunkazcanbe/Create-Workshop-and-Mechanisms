"""Workshop 0.2 Shop module assets: machine models (Create casings + our own textures), moving parts, item art,
blockstates, recipes. Called from gen_assets.py (gen())."""
from gen_assets import *

C = 'create:block/'
NAMES = {'hydraulic_press': 'Hydraulic Press', 'rolling_mill': 'Rolling Mill', 'wire_drawing_machine': 'Wire Drawing Machine', 'gear_cutter': 'Gear Cutter',
         'riveting_machine': 'Riveting Machine', 'screw_machine': 'Screw Machine', 'polishing_drum': 'Polishing Drum', 'sorting_carousel': 'Sorting Carousel',
         'reciprocating_pump': 'Reciprocating Pump', 'automated_foundry': 'Automated Foundry', 'riveted_iron_panel': 'Riveted Iron Panel',
         'riveted_copper_panel': 'Riveted Copper Panel', 'riveted_brass_panel': 'Riveted Brass Panel'}
ITEMS = {'iron_wire': 'Iron Wire', 'copper_wire': 'Copper Wire', 'gold_wire': 'Gold Wire', 'gear_blank': 'Gear Blank', 'machined_gear': 'Machined Gear',
         'rivets': 'Rivets', 'bolts': 'Bolts'}
MACHINES = ('hydraulic_press', 'rolling_mill', 'wire_drawing_machine', 'gear_cutter', 'riveting_machine', 'screw_machine', 'polishing_drum',
            'reciprocating_pump', 'automated_foundry')
GOLD, GOLD_D, GOLD_L = (236, 196, 60, 255), (170, 124, 28, 255), (255, 240, 140, 255)
WATER = (64, 110, 200, 255)


def textures():
    # wire coils
    for n, (c, cd, cl) in (('iron_wire', (IRON, IRON_D, IRON_L)), ('copper_wire', (COPPER, COPPER_D, COPPER_L)), ('gold_wire', (GOLD, GOLD_D, GOLD_L))):
        im, d = new()
        for k, col in enumerate((cd, c, cl, c, cd)):
            d.ellipse([2 + k, 3 + k, 13 - k, 12 - k], outline=col)
        d.line([(12, 9), (15, 14)], fill=cl)
        save('item', n, im)
    # gear blank: plain disc with a bore; machined gear: teeth cut
    im, d = new()
    d.ellipse([2, 2, 13, 13], fill=IRON, outline=IRON_D); d.ellipse([5, 5, 10, 10], outline=IRON_L); d.ellipse([7, 7, 8, 8], fill=DARK)
    save('item', 'gear_blank', im)
    im, d = new()
    import math
    for a in range(0, 360, 30):
        x, y = 7.5 + 6.5 * math.cos(math.radians(a)), 7.5 + 6.5 * math.sin(math.radians(a))
        d.rectangle([x - 1, y - 1, x + 1, y + 1], fill=IRON_D)
    d.ellipse([2, 2, 13, 13], fill=IRON_L, outline=IRON_D); d.ellipse([4, 4, 11, 11], fill=IRON); d.ellipse([6, 6, 9, 9], fill=DARK, outline=BRASS)
    save('item', 'machined_gear', im)
    im, d = new()
    for (x, y) in ((3, 3), (9, 4), (4, 9), (10, 10)):
        d.rectangle([x, y, x + 3, y + 1], fill=IRON_L); d.rectangle([x + 1, y + 2, x + 2, y + 4], fill=IRON); d.point((x + 1, y + 4), fill=IRON_D)
    save('item', 'rivets', im)
    im, d = new()
    for (x, y) in ((2, 2), (9, 7)):
        d.rectangle([x, y, x + 4, y + 2], fill=IRON_L, outline=IRON_D)
        for k in range(5):
            d.point((x + 1 + (k % 2), y + 3 + k), fill=IRON if k % 2 else IRON_D); d.point((x + 2 + (k % 2), y + 3 + k), fill=IRON_L)
    save('item', 'bolts', im)
    # riveted panels
    for n, (c, cd, cl) in (('iron', (IRON, IRON_D, IRON_L)), ('copper', (COPPER, COPPER_D, COPPER_L)), ('brass', (BRASS, BRASS_D, BRASS_L))):
        im, d = new(c)
        for i in range(30):
            d.point((random.randrange(16), random.randrange(16)), fill=shade(c, random.choice((0.92, 1.06))))
        d.line([(0, 7), (15, 7)], fill=cd); d.line([(0, 8), (15, 8)], fill=cl)
        d.rectangle([0, 0, 15, 15], outline=cd)
        for p in ((2, 2), (13, 2), (2, 13), (13, 13), (2, 5), (13, 5), (2, 10), (13, 10), (7, 2), (7, 13)):
            d.point(p, fill=cl); d.point((p[0] + 1, p[1] + 1), fill=cd)
        save('block', 'riveted_%s_panel' % n, im)
    # roller (polished steel, spiral line), hob (teeth), drum (hex staves), crucible (glow), carousel top, pump window
    im, d = new(IRON)
    for y in range(16):
        d.line([(0, y), (15, y)], fill=shade(IRON, 0.8 + 0.35 * (1 - abs(y - 7.5) / 8)))
    save('block', 'shop_roller', im)
    im, d = new(IRON_D)
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], fill=IRON_L); d.point((x + 1, (x * 3) % 16), fill=BRASS)
    save('block', 'shop_hob', im)
    im, d = new(WOOD)
    for x in range(16):
        d.line([(x, 0), (x, 15)], fill=WOOD_L if x % 4 == 0 else WOOD if x % 4 < 3 else WOOD_D)
    d.line([(0, 3), (15, 3)], fill=IRON_D); d.line([(0, 12), (15, 12)], fill=IRON_D)
    save('block', 'shop_drum', im)
    im, d = new((70, 62, 58, 255))
    for i in range(40):
        d.point((random.randrange(16), random.randrange(16)), fill=random.choice(((90, 80, 74, 255), (56, 50, 46, 255))))
    d.rectangle([0, 0, 15, 15], outline=(40, 34, 30, 255))
    save('block', 'shop_crucible', im)
    im, d = new((255, 150, 40, 255))
    for i in range(50):
        d.point((random.randrange(16), random.randrange(16)), fill=random.choice(((255, 210, 90, 255), (230, 90, 20, 255))))
    save('block', 'shop_molten', im)
    im, d = new()
    d.ellipse([0, 0, 15, 15], fill=(150, 152, 146, 255), outline=(96, 98, 94, 255))
    for a in range(0, 360, 45):
        x, y = 7.5 + 5 * math.cos(math.radians(a)), 7.5 + 5 * math.sin(math.radians(a))
        d.ellipse([x - 1.5, y - 1.5, x + 1.5, y + 1.5], fill=(120, 122, 118, 255), outline=BRASS_D)
    d.ellipse([6, 6, 9, 9], fill=BRASS, outline=BRASS_D)
    save('block', 'shop_table', im)
    im = core('copper_casing'); d = ImageDraw.Draw(im)
    d.rectangle([3, 4, 12, 11], fill=DARK); d.rectangle([4, 5, 11, 10], fill=WATER); d.line([(4, 5), (11, 5)], fill=(140, 180, 240, 255))
    d.rectangle([3, 4, 12, 11], outline=COPPER_D)
    save('block', 'shop_water_window', im)


def models():
    S = lambda n: M + ':block/' + n
    # hydraulic press: copper casing base + two posts + crown with the cylinder; ram is a part
    model('hydraulic_press', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'w': S('shop_water_window'), 'i': C + 'industrial_iron', 'g': C + 'gearbox', 'd': C + 'depot_top'}, [
        box([0, 0, 0], [16, 3, 16], {'u': 'd', '*': 'c'}),
        box([0, 3, 0], [3, 16, 3], 'i'), box([13, 3, 0], [16, 16, 3], 'i'), box([0, 3, 13], [3, 16, 16], 'i'), box([13, 3, 13], [16, 16, 16], 'i'),
        box([0, 12, 0], [16, 16, 16], {'n': 'w', 's': 'g', '*': 'c'}),
        box([3, 3, 13], [13, 12, 16], {'s': 'g', '*': 'c'}),
    ])
    model('shop_ram', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'h': C + 'mechanical_press_head', 'p': C + 'mechanical_press_pole'}, [
        box([7, 8, 7], [9, 12, 9], 'p'), box([4, 4, 4], [12, 8, 12], {'d': 'h', '*': 'i'})])
    # rolling mill (shaft along x): iron cheeks, andesite base, guide table at the front
    model('rolling_mill', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'i': C + 'industrial_iron', 'g': C + 'gearbox', 'a': C + 'andesite_block'}, [
        box([0, 0, 0], [16, 3, 16], 'a'),
        box([0, 3, 2], [3, 15, 14], {'w': 'g', '*': 'i'}), box([13, 3, 2], [16, 15, 14], {'e': 'g', '*': 'i'}),
        box([3, 13, 3], [13, 15, 13], 'c'),
        box([3, 5, 0], [13, 6, 4], 'c'),
    ])
    model('shop_roller', {'particle': S('shop_roller'), 'r': S('shop_roller'), 'b': C + 'brass_block'}, [
        box([3, 5.5, 5.5], [13, 10.5, 10.5], 'r'), box([2.5, 6.5, 6.5], [3, 9.5, 9.5], 'b'), box([13, 6.5, 6.5], [13.5, 9.5, 9.5], 'b')])
    # wire drawing: andesite bed, die block at the front, spool part behind
    model('wire_drawing_machine', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'i': C + 'industrial_iron', 'g': C + 'gearbox', 'b': C + 'brass_block'}, [
        box([0, 0, 0], [16, 4, 16], 'c'),
        box([1, 4, 12], [15, 14, 16], {'s': 'g', '*': 'c'}),
        box([5, 4, 1], [11, 10, 4], 'i'), box([7, 7, 0], [9, 9, 1], 'b'),
        box([1, 4, 5], [2, 12, 11], 'c'), box([14, 4, 5], [15, 12, 11], 'c'),
    ])
    model('shop_spool', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': S('shop_roller')}, [
        box([2, 4, 4], [3, 12, 12], 'b'), box([13, 4, 4], [14, 12, 12], 'b'), box([3, 5.5, 5.5], [13, 10.5, 10.5], 'i')])
    # gear cutter: brass casing column with the hob arm, work table
    model('gear_cutter', {'particle': C + 'brass_casing', 'c': C + 'brass_casing', 'g': C + 'brass_gearbox', 'a': C + 'andesite_casing', 'd': C + 'depot_top', 'i': C + 'industrial_iron'}, [
        box([0, 0, 0], [16, 5, 16], {'u': 'd', '*': 'a'}),
        box([2, 5, 11], [14, 16, 16], {'s': 'g', '*': 'c'}),
        box([4, 13, 4], [12, 16, 11], 'c'),
        box([1, 9, 5], [3, 13, 9], 'i'), box([13, 9, 5], [15, 13, 9], 'i'),
    ])
    model('shop_hob', {'particle': S('shop_hob'), 'h': S('shop_hob'), 'a': C + 'axis'}, [
        box([3, 6, 6], [13, 10, 10], 'h'), box([1, 7, 7], [15, 9, 9], 'a')])
    # riveting machine: copper C-frame, anvil block, ram part
    model('riveting_machine', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'g': C + 'gearbox', 'i': C + 'industrial_iron', 'f': M + ':block/anvil_face'}, [
        box([0, 0, 0], [16, 4, 16], 'c'),
        box([2, 4, 11], [14, 16, 16], {'s': 'g', '*': 'c'}),
        box([3, 13, 3], [13, 16, 11], 'c'),
        box([4, 4, 3], [12, 7, 11], {'u': 'f', '*': 'i'}),
    ])
    model('shop_rivet_ram', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([6, 9, 5], [10, 13, 9], 'i'), box([7, 7.5, 6], [9, 9, 8], 'b')])
    # screw machine: lathe bed (andesite), headstock (brass) at the back, tool post
    model('screw_machine', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'b': C + 'brass_casing', 'g': C + 'brass_gearbox', 'i': C + 'industrial_iron'}, [
        box([0, 0, 0], [16, 5, 16], 'c'),
        box([2, 5, 10], [14, 14, 16], {'s': 'g', '*': 'b'}),
        box([10, 5, 2], [14, 9, 6], 'i'), box([9, 8, 3], [11, 9, 5], 'i'),
        box([5, 5, 0], [11, 6, 3], 'c'),
    ])
    model('shop_chuck', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([5, 5, 8], [11, 11, 10], 'b'), box([6, 10, 6], [10, 11, 8], 'i'), box([6, 5, 6], [10, 6, 8], 'i'), box([5, 6, 6], [6, 10, 8], 'i'), box([10, 6, 6], [11, 10, 8], 'i')])
    # polishing drum (shaft along x): andesite cradle; the drum is a part
    model('polishing_drum', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'a': C + 'andesite_block', 'g': C + 'gearbox'}, [
        box([0, 0, 0], [16, 2, 16], 'a'),
        box([0, 2, 5], [2, 12, 11], {'w': 'g', '*': 'c'}), box([14, 2, 5], [16, 12, 11], {'e': 'g', '*': 'c'}),
    ])
    model('shop_drum', {'particle': S('shop_drum'), 'd': S('shop_drum'), 'i': C + 'industrial_iron'}, [
        box([2, 2, 4], [14, 14, 12], 'd'), box([2, 4, 2], [14, 12, 14], 'd'),
        box([2.5, 7, 0.9], [13.5, 9, 2], 'i')])
    # sorting carousel: andesite drum base, brass rim; the turntable is a part
    model('sorting_carousel', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'b': C + 'brass_casing', 'g': C + 'gearbox'}, [
        box([0, 0, 0], [16, 8, 16], {'d': 'g', '*': 'c'}),
        box([0, 8, 0], [16, 10, 2], 'b'), box([0, 8, 14], [16, 10, 16], 'b'), box([0, 8, 2], [2, 10, 14], 'b'), box([14, 8, 2], [16, 10, 14], 'b'),
    ])
    model('shop_table', {'particle': S('shop_table'), 't': S('shop_table'), 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([2, 8, 2], [14, 9, 14], {'u': 't', '*': 'i'}),
        box([7, 9, 7], [9, 12, 9], 'b'),
    ])
    # reciprocating pump (crank axis x): copper body, cylinder at the front, crank case at the back
    model('reciprocating_pump', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'g': C + 'gearbox', 'i': C + 'industrial_iron', 'p': C + 'pump', 'w': S('shop_water_window')}, [
        box([0, 0, 0], [16, 3, 16], 'c'),
        box([0, 3, 9], [16, 13, 16], {'w': 'g', 'e': 'g', '*': 'c'}),
        box([4, 3, 0], [12, 11, 5], {'n': 'w', '*': 'c'}),
        box([6, 5, 5], [10, 9, 9], 'i'),
    ])
    model('shop_crank', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([4, 7, 7], [12, 9, 9], 'i'), box([6, 9, 7], [8, 11, 9], 'b'), box([8, 5, 7], [10, 7, 9], 'b')])
    model('shop_piston', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([7, 6.5, 2], [9, 7.5, 9], 'i'), box([5, 5, 1], [11, 9, 2], 'b')])
    # automated foundry: brass casing body over the burner, mold table at the front, crucible part above
    model('automated_foundry', {'particle': C + 'brass_casing', 'c': C + 'brass_casing', 'g': C + 'brass_gearbox', 'cu': C + 'copper_casing', 'd': C + 'depot_top', 'i': C + 'industrial_iron'}, [
        box([0, 0, 0], [16, 4, 16], {'u': 'd', '*': 'cu'}),
        box([1, 4, 9], [15, 9, 16], {'s': 'g', '*': 'c'}),
        box([1, 9, 9], [3, 15, 11], 'i'), box([13, 9, 9], [15, 15, 11], 'i'),
        box([4, 4, 2], [12, 5, 8], 'i'),
    ])
    model('shop_crucible', {'particle': S('shop_crucible'), 'k': S('shop_crucible'), 'm': S('shop_molten'), 'i': C + 'industrial_iron'}, [
        box([4, 9, 6], [12, 15, 13], 'k'), box([5, 14.6, 7], [11, 14.6, 12], {'u': 'm'}, 'u'), box([7, 13, 5], [9, 14.5, 6], 'k'),
        box([3, 11, 8.5], [4, 12, 10.5], 'i'), box([12, 11, 8.5], [13, 12, 10.5], 'i')], ao=False)
    for n in ('iron', 'copper', 'brass'):
        w('models/block/riveted_%s_panel.json' % n, {'parent': 'block/cube_all', 'textures': {'all': M + ':block/riveted_%s_panel' % n}})


PARTS = {0: 'shop_ram', 1: 'shop_roller', 2: 'shop_spool', 3: 'shop_hob', 5: 'shop_rivet_ram', 6: 'shop_chuck', 7: 'shop_drum', 8: 'shop_table',
         9: 'shop_piston', 10: 'shop_crank', 11: 'shop_crucible'}


def blockstates():
    for n in MACHINES:
        w('blockstates/%s.json' % n, {'variants': {'facing=%s' % f: v(n, **r) for f, r in H.items()}})
    w('blockstates/sorting_carousel.json', {'variants': {'facing=%s' % f: v('sorting_carousel') for f in H}})
    for n in ('iron', 'copper', 'brass'):
        w('blockstates/riveted_%s_panel.json' % n, {'variants': {'normal': v('riveted_%s_panel' % n)}})
    w('blockstates/render_part_shop.json', {'variants': {'part=%d' % k: v(PARTS.get(k, 'shop_ram')) for k in range(16)}})
    for n in MACHINES + ('sorting_carousel',) + tuple('riveted_%s_panel' % m for m in ('iron', 'copper', 'brass')):
        w('models/item/%s.json' % n, {'parent': M + ':block/' + n})
    for n in ITEMS:
        w('models/item/%s.json' % n, {'parent': 'item/generated', 'textures': {'layer0': M + ':item/' + n}})


def recipes():
    ING = lambda n: ('create:ingredient', {'electron_tube': 10, 'precision_mechanism': 14, 'andesite_alloy': 15, 'copper_ingot': 16, 'brass_ingot': 18,
                                           'copper_sheet': 22, 'brass_sheet': 23, 'iron_sheet': 24}[n])
    CAS_A, CAS_C, CAS_B = ('create:casing', 0), ('create:casing', 1), ('create:casing', 2)
    ROD = M + ':iron_rod'
    shaped('hydraulic_press', ['RPR', 'RCR', ' X '], {'R': ROD, 'P': 'create:press', 'C': CAS_C, 'X': 'create:shaft'})
    shaped('rolling_mill', ['SIS', 'XAX', 'SIS'], {'S': ING('iron_sheet'), 'I': 'minecraft:iron_block', 'X': 'create:shaft', 'A': CAS_A})
    shaped('wire_drawing_machine', [' D ', 'RCR', ' X '], {'D': 'minecraft:diamond', 'R': ROD, 'C': CAS_A, 'X': 'create:shaft'})
    shaped('gear_cutter', [' M ', 'SCS', ' X '], {'M': ING('precision_mechanism'), 'S': ING('iron_sheet'), 'C': CAS_B, 'X': 'create:shaft'})
    shaped('riveting_machine', [' R ', 'ICI', ' X '], {'R': ROD, 'I': 'minecraft:iron_ingot', 'C': CAS_C, 'X': 'create:shaft'})
    shaped('screw_machine', [' S ', 'RCR', ' X '], {'S': ING('brass_sheet'), 'R': ROD, 'C': CAS_A, 'X': 'create:shaft'})
    shaped('polishing_drum', ['PSP', 'XAX', 'PPP'], {'P': 'ore:plankWood', 'S': 'minecraft:sand', 'X': 'create:shaft', 'A': CAS_A})
    shaped('sorting_carousel', [' T ', 'BCB', ' X '], {'T': 'create:turntable', 'B': ING('brass_sheet'), 'C': CAS_A, 'X': 'create:shaft'})
    shaped('reciprocating_pump', ['SPS', 'XCX', ' R '], {'S': ING('copper_sheet'), 'P': 'minecraft:piston', 'X': 'create:shaft', 'C': CAS_C, 'R': ROD})
    shaped('automated_foundry', ['B B', 'SCS', 'BXB'], {'B': 'minecraft:brick_block', 'S': ING('brass_sheet'), 'C': CAS_B, 'X': 'create:shaft'})
    shapeless('rivets_from_nuggets', ['minecraft:iron_nugget'] * 3, {'item': M + ':rivets', 'count': 4})
    shapeless('gear_blank_from_ingots', ['minecraft:iron_ingot', 'minecraft:iron_ingot', M + ':iron_rod'], {'item': M + ':gear_blank'})


def gen():
    textures(); models(); blockstates(); recipes()
