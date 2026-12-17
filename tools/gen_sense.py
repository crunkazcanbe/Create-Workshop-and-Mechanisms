"""Sense module assets (0.2): sensors, logic gate, programmable sequencer, CNC mill + milled block.
Own PIL textures in Create's palette; models reference Create Legacy+'s MIT-era textures (create:block/...).
Called from gen_assets.py (gen())."""
import math
from PIL import Image, ImageDraw
from gen_assets import *

C = 'create:block/'
NAMES = {'pressure_gauge': 'Pressure Gauge', 'tachometer': 'Tachometer', 'temperature_probe': 'Temperature Probe',
         'position_sensor': 'Position Sensor', 'load_cell': 'Load Cell', 'programmable_sequencer': 'Programmable Sequencer',
         'mechanical_logic_gate': 'Mechanical Logic Gate', 'cnc_mill': 'CNC Mill', 'milled_block': 'Milled Block'}
ITEMS = {}
RED = (196, 44, 36, 255)


def dial(im, cx, cy, r, face, rim, tick, zones):
    d = ImageDraw.Draw(im)
    d.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], fill=rim)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=face)
    for a0, a1, col in zones:
        d.arc([cx - r, cy - r, cx + r, cy + r], a0, a1, fill=col)
    for a in range(180, 361, 30):
        x = cx + (r - 1.5) * math.cos(math.radians(a)); y = cy + (r - 1.5) * math.sin(math.radians(a))
        d.point((round(x), round(y)), fill=tick)
    d.rectangle([cx - 1, cy, cx, cy + 1], fill=DARK)


def textures():
    # pressure gauge face (housing side 3..13 shows): brass plate, cream dial centred (8, 8.5), red zone at the top end
    im = core('brass_casing')
    ImageDraw.Draw(im).rectangle([3, 3, 12, 12], fill=BRASS, outline=BRASS_D)
    dial(im, 8, 9, 4, CREAM, BRASS_D, DARK, [(315, 360, RED)])
    save('block', 'pressure_dial', im)
    # tachometer: brass casing, dark speed dial (centre (8, 10)), green -> red band
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([2, 3, 13, 12], fill=(40, 34, 30, 255), outline=BRASS_D)
    dial(im, 8, 10, 5, (40, 34, 30, 255), BRASS_D, CREAM, [(180, 270, (80, 170, 70, 255)), (270, 330, (230, 180, 60, 255)), (330, 360, RED)])
    d.rectangle([7, 10, 8, 11], fill=BRASS_L)
    save('block', 'tachometer_dial', im)
    # position sensor lens: copper casing, dark round lens, red emitter
    im = core('copper_casing'); d = ImageDraw.Draw(im)
    d.ellipse([3, 3, 12, 12], fill=(30, 26, 26, 255), outline=COPPER_D)
    d.ellipse([5, 5, 10, 10], fill=(70, 20, 18, 255))
    d.rectangle([7, 7, 8, 8], fill=(255, 70, 50, 255)); d.point((6, 6), fill=(200, 200, 210, 255))
    save('block', 'position_lens', im)
    # load cell plate: checker steel
    im, d = new(IRON)
    for y in range(16):
        for x in range(16):
            if (x // 2 + y // 2) % 2 == 0 and (x + y) % 2 == 0: d.point((x, y), fill=IRON_L)
            elif (x + y) % 4 == 1: d.point((x, y), fill=shade(IRON, 0.85))
    d.rectangle([0, 0, 15, 15], outline=IRON_D)
    save('block', 'load_plate', im)
    # sequencer drum: wooden barrel with brass pegs
    im, d = new(WOOD)
    for x in range(16):
        d.line([(x, 0), (x, 15)], fill=WOOD_L if x % 4 == 0 else WOOD if x % 4 != 3 else WOOD_D)
    for (x, y) in ((2, 2), (6, 5), (10, 2), (13, 9), (4, 11), (9, 13), (12, 6), (1, 7)):
        d.rectangle([x, y, x + 1, y + 1], fill=BRASS_L); d.point((x + 1, y + 1), fill=BRASS_D)
    save('block', 'seq_drum', im)
    # cnc bed: andesite with T-slots
    im = core('andesite_casing'); d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 13, 13], fill=(118, 120, 116, 255), outline=(78, 80, 78, 255))
    for x in (4, 8, 12):
        d.line([(x - 1, 3), (x - 1, 12)], fill=(58, 60, 58, 255)); d.line([(x, 3), (x, 12)], fill=(44, 46, 44, 255))
    save('block', 'cnc_bed', im)
    # logic gate end plate: brass with a gate symbol
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 12], fill=(40, 34, 30, 255), outline=BRASS_D)
    d.line([(4, 6), (7, 6)], fill=CREAM); d.line([(4, 9), (7, 9)], fill=CREAM)
    d.pieslice([5, 4, 11, 11], 270, 450, fill=BRASS_L); d.rectangle([6, 4, 8, 11], fill=BRASS_L)
    d.line([(11, 7), (12, 7)], fill=CREAM)
    save('block', 'logic_face', im)
    gui_seq(); gui_cnc()


def plate(d, W, H):
    d.rectangle([0, 0, W - 1, H - 1], fill=(138, 98, 46, 255))
    d.rectangle([1, 1, W - 2, H - 2], fill=(214, 168, 86, 255))
    d.rectangle([3, 3, W - 4, H - 4], fill=(170, 124, 58, 255))
    d.rectangle([4, 4, W - 5, H - 5], fill=(238, 222, 186, 255))
    for y in range(4, H - 4, 3): d.line([(4, y), (W - 5, y)], fill=(232, 214, 176, 255))
    for (x, y) in ((6, 6), (W - 8, 6), (6, H - 8), (W - 8, H - 8)): d.rectangle([x, y, x + 2, y + 2], fill=(150, 110, 52, 255))


def gui_seq():
    g = Image.new('RGBA', (256, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(g)
    W, H, ROW, TOP = 200, 200, 17, 26
    plate(d, W, H)
    d.rectangle([4, 4, W - 5, 18], fill=(214, 168, 86, 255)); d.line([(4, 18), (W - 5, 18)], fill=(150, 110, 52, 255))   # title band
    for r in range(8):   # step rows: ruled lines, step number plate
        y = TOP + r * ROW
        d.line([(10, y + 15), (W - 11, y + 15)], fill=(210, 190, 150, 255))
        d.rectangle([11, y + 1, 26, y + 13], fill=(226, 206, 160, 255), outline=(160, 128, 80, 255))
    d.rectangle([10, H - 34, W - 11, H - 33], fill=(160, 128, 80, 255))
    # lamp off (200, 0), lamp on (214, 0), 13x13
    d.ellipse([201, 1, 211, 11], fill=(92, 40, 30, 255), outline=(120, 92, 54, 255))
    d.ellipse([215, 1, 225, 11], fill=(255, 96, 64, 255), outline=(120, 92, 54, 255)); d.point((218, 4), fill=(255, 220, 200, 255))
    # duration field (200, 16) 44x15 and count field (200, 32) 26x18: Create's grey scroll-input plates
    for (x, y, w, h) in ((200, 16, 44, 15), (200, 32, 26, 18)):
        d.rectangle([x, y, x + w - 1, y + h - 1], fill=(64, 64, 64, 255), outline=(40, 40, 40, 255))
        d.line([(x + 1, y + 1), (x + w - 2, y + 1)], fill=(96, 96, 96, 255))
    os.makedirs(A + '/textures/gui', exist_ok=True)
    g.save(A + '/textures/gui/sequencer_program.png')


def gui_cnc():
    g = Image.new('RGBA', (256, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(g)
    W, H, CELL, GX, GY = 212, 176, 13, 16, 32
    plate(d, W, H)
    d.rectangle([16, 11, 126, 27], fill=(78, 60, 46, 255), outline=(52, 40, 30, 255))   # name plate
    d.rectangle([GX - 1, GY - 1, GX + 8 * CELL + 1, GY + 8 * CELL + 1], fill=(120, 92, 54, 255))   # grid frame
    d.rectangle([GX + 8 * CELL + 6, GY, GX + 8 * CELL + 9, GY + 8 * CELL], fill=(160, 128, 80, 255))
    # preset button (0, 176) and hover (0, 190), 62x13
    for v, c in ((176, (82, 82, 82, 255)), (190, (60, 96, 140, 255))):
        d.rectangle([0, v, 61, v + 12], fill=c, outline=(36, 36, 36, 255)); d.line([(1, v + 1), (60, v + 1)], fill=shade(c, 1.3))
    g.save(A + '/textures/gui/cnc_program.png')


def models():
    # pressure gauge (authored along Y, like the flow meter): pipe + brass gauge housing with dials on the sides
    model('pressure_gauge', {'particle': C + 'brass_casing', 'p': C + 'fluid_pipe_body_u', 'f': M + ':block/pressure_dial', 'c': C + 'brass_casing', 'fl': C + 'fluid_pipe_flange'}, [
        box([4, 0, 4], [12, 16, 12], {'*': 'p'}, 'nsew'),
        box([3, 3, 3], [13, 13, 13], {'u': 'c', 'd': 'c', '*': 'f'}),
        box([3.5, 0, 3.5], [12.5, 2, 12.5], 'fl', 'nsewud'), box([3.5, 14, 3.5], [12.5, 16, 12.5], 'fl', 'nsewud'),
    ])
    w('models/block/tachometer.json', {'parent': 'create:block/encased_shaft/block_brass', 'textures': {'casing': M + ':block/tachometer_dial', 'particle': C + 'brass_casing'}})
    # temperature probe (front = -z reads): copper back plate, stem, brass tip, glass tube + red bulb on top
    model('temperature_probe', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'b': C + 'brass_block', 'i': C + 'industrial_iron', 'g': 'minecraft:blocks/glass', 'r': 'minecraft:blocks/redstone_block'}, [
        box([4, 4, 13], [12, 12, 16], 'c'),
        box([6.5, 6.5, 3], [9.5, 9.5, 13], 'c'), box([7, 7, 0], [9, 9, 3], 'b'),
        box([6, 8, 11], [10, 9, 13], 'i'),
        box([7, 9, 12], [9, 10.5, 14], 'r'), box([7, 10.5, 12], [9, 16, 14], 'g'),
    ])
    model('probe_mercury', {'particle': 'minecraft:blocks/redstone_block', 'r': 'minecraft:blocks/redstone_block'}, [box([7.5, 10, 12.5], [8.5, 15.5, 13.5], 'r')])
    model('position_sensor', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'l': M + ':block/position_lens'}, [box([0, 0, 0], [16, 16, 16], {'n': 'l', '*': 'c'})])
    # load cell: andesite frame, the plate is a moving part
    model('load_cell', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'a': C + 'andesite_block'}, [
        box([0, 0, 0], [16, 2, 16], 'c'),
        box([0, 2, 0], [1, 4, 16], 'a'), box([15, 2, 0], [16, 4, 16], 'a'), box([1, 2, 0], [15, 4, 1], 'a'), box([1, 2, 15], [15, 4, 16], 'a'),
    ])
    model('load_plate', {'particle': M + ':block/load_plate', 't': M + ':block/load_plate', 'i': C + 'industrial_iron'}, [box([1, 2, 1], [15, 4, 15], {'u': 't', '*': 'i'})])
    # programmable sequencer (front -z): andesite casing with a window onto the peg drum, shaft from below
    model('programmable_sequencer', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 'g': C + 'gearbox', 'b': C + 'brass_block'}, [
        box([0, 0, 10], [16, 16, 16], {'d': 'g', '*': 'c'}),
        box([0, 0, 0], [3, 16, 10], {'d': 'g', '*': 'c'}), box([13, 0, 0], [16, 16, 10], {'d': 'g', '*': 'c'}),
        box([3, 12, 0], [13, 16, 10], 'c'), box([3, 0, 0], [13, 4, 10], {'d': 'g', '*': 'c'}),
        box([2.5, 3.5, -0.5], [13.5, 4.5, 0.5], 'b'), box([2.5, 11.5, -0.5], [13.5, 12.5, 0.5], 'b'),
    ])
    model('seq_drum', {'particle': M + ':block/seq_drum', 'd': M + ':block/seq_drum', 'b': C + 'brass_block', 'a': C + 'axis'}, [
        box([3.5, 5, 4], [12.5, 11, 10], {'w': 'b', 'e': 'b', '*': 'd'}), box([3, 7, 6], [13, 9, 8], 'a', 'ew'),
    ])
    # logic gate (output north, inputs west / east, windows top / bottom)
    model('mechanical_logic_gate', {'particle': C + 'brass_casing', 'c': C + 'brass_casing', 'g': C + 'brass_gearbox', 'f': M + ':block/logic_face'}, [
        box([0, 0, 0], [16, 16, 2], {'n': 'g', '*': 'c'}),
        box([0, 0, 2], [2, 16, 16], {'w': 'g', '*': 'c'}), box([14, 0, 2], [16, 16, 16], {'e': 'g', '*': 'c'}),
        box([2, 0, 14], [14, 16, 16], {'s': 'f', '*': 'c'}),
        box([2, 0, 2], [14, 1, 4], 'c'), box([2, 15, 2], [14, 16, 4], 'c'), box([2, 0, 12], [14, 1, 14], 'c'), box([2, 15, 12], [14, 16, 14], 'c'),
    ])
    model('gate_gears', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'a': C + 'axis', 'i': C + 'industrial_iron'}, [
        box([3, 10, 3], [13, 12, 13], 'b'), box([7, 12, 7], [9, 16, 9], 'a'),
        box([2, 10, 7], [3, 12, 9], 'b'), box([13, 10, 7], [14, 12, 9], 'b'), box([7, 10, 2], [9, 12, 3], 'b'), box([7, 10, 13], [9, 12, 14], 'b'),
        box([5, 6, 5], [11, 8, 11], 'i'), box([7, 8, 7], [9, 10, 9], 'a'),
    ])
    # dial needle (pivot at (8, 8) on the face plane z = 0)
    model('sense_needle', {'particle': 'minecraft:blocks/redstone_block', 'r': 'minecraft:blocks/redstone_block', 'i': C + 'industrial_iron'}, [
        box([7.6, 8, -0.4], [8.4, 11.8, -0.05], 'r'), box([7.3, 7.3, -0.5], [8.7, 8.7, -0.05], 'i')])
    # CNC mill (front -z, shaft at the back)
    model('cnc_mill', {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 't': M + ':block/cnc_bed', 'b': C + 'brass_casing', 'g': C + 'brass_gearbox', 'i': C + 'industrial_iron'}, [
        box([0, 0, 0], [16, 4, 16], {'u': 't', '*': 'c'}),
        box([0, 4, 14], [16, 15, 16], {'s': 'g', '*': 'b'}),
        box([0, 4, 1], [2, 6, 14], 'i'), box([14, 4, 1], [16, 6, 14], 'i'),
    ])
    model('cnc_gantry', {'particle': C + 'brass_block', 'b': C + 'brass_casing', 'i': C + 'industrial_iron'}, [
        box([0, 6, 7], [2, 13, 9], 'i'), box([14, 6, 7], [16, 13, 9], 'i'), box([0, 13, 6.5], [16, 15, 9.5], 'b'),
    ])
    model('cnc_spindle', {'particle': C + 'copper_casing', 'c': C + 'copper_casing', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([6, 12, 6], [10, 15.5, 10], 'c'), box([7.5, 10.5, 7.5], [8.5, 12, 8.5], 'i'), box([7.25, 9.5, 7.25], [8.75, 10.5, 8.75], 'b'),
    ])
    w('models/block/milled_block.json', {'parent': 'block/block', 'textures': {'particle': 'minecraft:blocks/stonebrick'}})
    model('milled_block_item', {'particle': 'minecraft:blocks/stonebrick', 's': 'minecraft:blocks/stonebrick'}, [
        box([0, 0, 0], [16, 8, 16], 's'), box([0, 8, 0], [16, 16, 4], 's'), box([0, 8, 12], [16, 12, 16], 's'), box([0, 8, 4], [3, 14, 12], 's'), box([13, 8, 4], [16, 14, 12], 's')])


def blockstates():
    w('blockstates/pressure_gauge.json', {'variants': {k: v('pressure_gauge', **r) for k, r in AXIS_Y.items()}})
    w('blockstates/tachometer.json', {'variants': {k: v('tachometer', uvlock=True, **r) for k, r in AXIS_Y.items()}})
    for n in ('temperature_probe', 'position_sensor'):
        w('blockstates/%s.json' % n, {'variants': {'facing=%s' % f: v(n, **r) for f, r in FACING_ROT.items()}})
    w('blockstates/mechanical_logic_gate.json', {'variants': {'facing=%s' % f: v('mechanical_logic_gate', **r) for f, r in FACING_ROT.items()}})
    w('blockstates/load_cell.json', {'variants': {'facing=%s' % f: v('load_cell') for f in FACING_ROT}})
    for n in ('programmable_sequencer', 'cnc_mill'):
        w('blockstates/%s.json' % n, {'variants': {'facing=%s' % f: v(n, **r) for f, r in H.items()}})
    w('blockstates/milled_block.json', {'variants': {'normal': v('milled_block')}})
    parts = {0: 'sense_needle', 1: 'seq_drum', 2: 'load_plate', 3: 'cnc_gantry', 4: 'cnc_spindle', 5: 'gate_gears', 6: 'probe_mercury'}
    w('blockstates/render_part_sense.json', {'variants': {'part=%d' % k: v(parts.get(k, 'sense_needle')) for k in range(16)}})
    for n in ('pressure_gauge', 'tachometer', 'temperature_probe', 'position_sensor', 'programmable_sequencer', 'mechanical_logic_gate', 'cnc_mill'):
        w('models/item/%s.json' % n, {'parent': M + ':block/' + n})
    # the load cell item shows frame + plate
    w('models/item/load_cell.json', {'parent': 'block/block', 'textures': {'particle': C + 'andesite_casing', 'c': C + 'andesite_casing', 't': M + ':block/load_plate', 'i': C + 'industrial_iron'},
                                     'elements': [box([0, 0, 0], [16, 2, 16], 'c'), box([1, 2, 1], [15, 4, 15], {'u': 't', '*': 'i'})]})
    w('models/item/milled_block.json', {'parent': M + ':block/milled_block_item'})


def recipes():
    ING = lambda n: ('create:ingredient', {'electron_tube': 10, 'precision_mechanism': 14, 'andesite_alloy': 15, 'copper_ingot': 16, 'brass_ingot': 18,
                                           'copper_sheet': 22, 'brass_sheet': 23, 'iron_sheet': 24}[n])
    CAS_A, CAS_C, CAS_B = ('create:casing', 0), ('create:casing', 1), ('create:casing', 2)
    shaped('pressure_gauge', [' S ', 'PBP'], {'S': ING('copper_sheet'), 'P': 'create:fluid_pipe', 'B': ING('brass_sheet')})
    shaped('tachometer', [' E ', 'XCX', ' R '], {'E': ING('electron_tube'), 'X': 'create:shaft', 'C': CAS_B, 'R': 'minecraft:redstone'})
    shaped('temperature_probe', ['G', 'C', 'B'], {'G': 'minecraft:glass_pane', 'C': ING('copper_ingot'), 'B': ING('brass_sheet')})
    shaped('position_sensor', [' E ', 'GCG', ' R '], {'E': ING('electron_tube'), 'G': 'minecraft:glass', 'C': CAS_C, 'R': 'minecraft:redstone'})
    shaped('load_cell', ['PPP', 'ARA'], {'P': ING('iron_sheet'), 'A': ING('andesite_alloy'), 'R': 'minecraft:redstone'})
    shaped('programmable_sequencer', [' P ', 'RCR', ' X '], {'P': ING('precision_mechanism'), 'R': 'minecraft:redstone', 'C': CAS_A, 'X': 'create:shaft'})
    shaped('mechanical_logic_gate', [' X ', 'XCX', 'RPR'], {'X': 'create:shaft', 'C': CAS_B, 'R': 'minecraft:redstone', 'P': ING('precision_mechanism')})
    shaped('cnc_mill', [' P ', 'BCB', 'AXA'], {'P': ING('precision_mechanism'), 'B': ING('brass_sheet'), 'C': CAS_B, 'A': ING('andesite_alloy'), 'X': 'create:shaft'})


def gen():
    textures(); models(); blockstates(); recipes()
