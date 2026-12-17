"""0.2 engineering system assets: status lamp, auto-lubricator, grease, grease gun, spare bearings (our own art)."""
from gen_assets import *

NAMES = {'machine_status_lamp': 'Machine Status Lamp', 'auto_lubricator': 'Auto-Lubricator'}
ITEMS = {'grease': 'Grease', 'grease_gun': 'Grease Gun', 'spare_bearings': 'Spare Bearings'}
GREASE, GREASE_D, GREASE_L = (196, 150, 52, 255), (138, 96, 28, 255), (232, 196, 96, 255)


def textures():
    # lamp lenses: off / green / amber / red (red flashes: 2-frame animation)
    for name, c in (('off', (70, 66, 62, 255)), ('green', (96, 220, 96, 255)), ('amber', (255, 176, 40, 255)), ('red', (238, 52, 40, 255))):
        frames = 2 if name == 'red' else 1
        im = Image.new('RGBA', (16, 16 * frames), (0, 0, 0, 0))
        for fr in range(frames):
            col = c if fr == 0 else shade(c, 0.35)
            d = ImageDraw.Draw(im)
            d.rectangle([0, fr * 16, 15, fr * 16 + 15], fill=col)
            d.rectangle([0, fr * 16, 15, fr * 16 + 15], outline=shade(col, 0.7))
            d.rectangle([3, fr * 16 + 3, 6, fr * 16 + 6], fill=shade(col, 1.35))   # highlight
            for x in range(1, 15, 3):
                d.line([(x, fr * 16 + 1), (x, fr * 16 + 14)], fill=shade(col, 0.88))   # fresnel ribs
        save('block', 'lamp_' + name, im)
        if frames > 1:
            w('textures/block/lamp_red.png.mcmeta', {'animation': {'frametime': 6}})
    # grease in the lubricator glass
    im, d = new(GREASE)
    for i in range(30):
        d.point((random.randrange(16), random.randrange(16)), fill=random.choice((GREASE_D, GREASE_L)))
    save('block', 'grease_fill', im)
    # lubricator glass window on copper
    im = core('copper_casing'); d = ImageDraw.Draw(im)
    d.rectangle([4, 3, 11, 12], fill=(200, 226, 232, 110)); d.rectangle([4, 3, 11, 12], outline=COPPER_D)
    d.line([(5, 4), (5, 11)], fill=(240, 250, 255, 160))
    for y in (5, 8, 11): d.point((11, y), fill=COPPER_L)   # level marks
    save('block', 'lubricator_window', im)
    # items
    it, d = new()
    d.rectangle([3, 6, 12, 14], fill=IRON, outline=IRON_D); d.rectangle([3, 5, 12, 6], fill=IRON_L)
    d.ellipse([4, 3, 11, 7], fill=GREASE, outline=GREASE_D); d.point((6, 4), fill=GREASE_L)
    d.line([(4, 10), (11, 10)], fill=(200, 60, 40, 255))
    save('item', 'grease', it)
    it, d = new()
    d.rectangle([2, 5, 10, 9], fill=COPPER, outline=COPPER_D)          # barrel / cartridge
    d.line([(3, 6), (9, 6)], fill=COPPER_L)
    d.line([(10, 7), (14, 7)], fill=IRON_D); d.point((15, 7), fill=GREASE)   # nozzle
    d.rectangle([4, 9, 6, 14], fill=IRON_D)                             # grip
    d.line([(7, 10), (9, 13)], fill=BRASS)                              # lever
    d.rectangle([0, 6, 2, 8], fill=BRASS, outline=BRASS_D)             # plunger cap
    save('item', 'grease_gun', it)
    it, d = new()
    d.ellipse([2, 2, 13, 13], fill=IRON, outline=IRON_D)
    d.ellipse([5, 5, 10, 10], fill=(0, 0, 0, 0), outline=IRON_D)
    for (x, y) in ((7, 3), (11, 6), (11, 9), (7, 12), (3, 9), (3, 6)):
        d.point((x, y), fill=IRON_L)
    d.ellipse([6, 6, 9, 9], fill=(0, 0, 0, 0))
    save('item', 'spare_bearings', it)


def models():
    C = 'create:block/'
    # lamp, authored pointing north (base against the machine on the south side)
    for st in ('off', 'green', 'amber', 'red'):
        model('status_lamp_' + st, {'particle': C + 'brass_casing', 'b': C + 'brass_casing', 'i': C + 'industrial_iron', 'l': M + ':block/lamp_' + st}, [
            box([4, 4, 15], [12, 12, 16], 'i'),
            box([5, 5, 13], [11, 11, 15], 'b'),
            box([5.5, 5.5, 10], [10.5, 10.5, 13], 'l'),
            box([5, 5, 10.5], [11, 6, 11.5], 'b'), box([5, 10, 10.5], [11, 11, 11.5], 'b'),   # cage bars
        ])
    # auto-lubricator: copper casing, glass grease pot, shaft in at the back (south), drip pipes at the sides
    model('auto_lubricator', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'g': C + 'gearbox', 'w': M + ':block/lubricator_window', 'i': C + 'industrial_iron', 'gl': 'minecraft:blocks/glass'}, [
        box([0, 0, 0], [16, 8, 16], {'s': 'g', 'n': 'w', '*': 'c'}),
        box([5, 8, 5], [11, 15, 11], 'gl', 'nsew'),
        box([4, 15, 4], [12, 16, 12], 'i'),
        box([-1, 3, 7], [0, 5, 9], 'i', 'nsewud'), box([16, 3, 7], [17, 5, 9], 'i', 'nsewud'),
    ])
    model('lube_plunger', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([7.5, 14, 7.5], [8.5, 18, 8.5], 'i'), box([6.5, 18, 6.5], [9.5, 19, 9.5], 'b')])


def blockstates():
    w('blockstates/machine_status_lamp.json', {'variants': {'facing=%s,status=%d' % (f, s): v('status_lamp_' + ('off', 'green', 'amber', 'red')[s], **r)
                                                           for f, r in FACING_ROT.items() for s in range(4)}})
    w('blockstates/auto_lubricator.json', {'variants': {'facing=%s' % f: v('auto_lubricator', **r) for f, r in H.items()}})
    w('blockstates/render_part_eng.json', {'variants': {'part=%d' % k: v('lube_plunger') for k in range(16)}})
    w('models/item/machine_status_lamp.json', {'parent': M + ':block/status_lamp_green'})
    w('models/item/auto_lubricator.json', {'parent': M + ':block/auto_lubricator'})
    for n in ITEMS:
        w('models/item/%s.json' % n, {'parent': 'item/generated', 'textures': {'layer0': M + ':item/' + n}})


def recipes():
    ING = lambda n: ('create:ingredient', {'electron_tube': 10, 'andesite_alloy': 15, 'copper_sheet': 22, 'brass_sheet': 23}[n])
    shapeless('grease', ['minecraft:slime_ball', 'minecraft:coal', ('minecraft:dye', 15)], {'item': M + ':grease', 'count': 4})
    shaped('grease_gun', ['  B', 'ICI', 'I  '], {'B': 'minecraft:bucket', 'C': ING('copper_sheet'), 'I': 'minecraft:iron_ingot'})
    shapeless('spare_bearings', ['minecraft:iron_nugget'] * 4 + [ING('andesite_alloy'), M + ':grease'], {'item': M + ':spare_bearings', 'count': 2})
    shaped('machine_status_lamp', [' G ', 'RER', ' S '], {'G': 'minecraft:glass', 'R': 'minecraft:redstone', 'E': ING('electron_tube'), 'S': ING('brass_sheet')}, 2)
    shaped('auto_lubricator', [' G ', 'CKC', ' X '], {'G': 'minecraft:glass', 'C': ING('copper_sheet'), 'K': ('create:casing', 1), 'X': 'create:shaft'})


def gen():
    textures(); models(); blockstates(); recipes()
