"""Drive module (0.2): drivetrain parts - textures (own PIL art in Create's palette), models, blockstates, recipes.
Called from gen_assets.py (run from the repo root)."""
from gen_assets import *

NAMES = {'variable_speed_gearbox': 'Variable-Speed Gearbox', 'industrial_flywheel': 'Industrial Flywheel', 'mechanical_accumulator': 'Mechanical Accumulator',
         'mechanical_oscillator': 'Mechanical Oscillator', 'centrifugal_clutch': 'Centrifugal Clutch', 'overrunning_clutch': 'Overrunning Clutch',
         'torque_limiter': 'Torque Limiter', 'brake_assembly': 'Mechanical Brake Assembly', 'power_splitter': '4-Way Power Splitter',
         'eccentric_camshaft': 'Eccentric Camshaft', 'chain_tensioner': 'Chain Tensioner'}
ITEMS = {}
C = 'create:block/'
D = M + ':block/'


def textures():
    # variable-speed gearbox side: brass casing with a dark window and a gauge strip
    im = core('brass_casing'); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 10], fill=DARK, outline=BRASS_D)
    for x in range(4, 12, 2): d.point((x, 4), fill=BRASS_L)
    d.rectangle([3, 12, 12, 13], fill=CREAM_D); d.line([(4, 12), (9, 12)], fill=(200, 60, 40, 255))
    save('block', 'vsg_window', im)
    # flywheel face: spoked iron wheel
    im, d = new()
    d.ellipse([0, 0, 15, 15], fill=IRON_D, outline=(60, 62, 68, 255))
    d.ellipse([2, 2, 13, 13], fill=(70, 72, 78, 255))
    for a, b in (((7, 2), (8, 13)), ((2, 7), (13, 8))): d.rectangle([a, b], fill=IRON)
    d.line([(4, 4), (11, 11)], fill=IRON); d.line([(11, 4), (4, 11)], fill=IRON)
    d.ellipse([5, 5, 10, 10], fill=IRON_L, outline=IRON_D); d.point((7, 7), fill=DARK)
    save('block', 'flywheel_face', im)
    im, d = new(IRON_D)
    for y in range(16): d.line([(0, y), (15, y)], fill=shade(IRON, 0.7 + 0.08 * (y % 4)))
    save('block', 'flywheel_rim', im)
    # brake disc: drilled steel with a heat ring
    im, d = new()
    d.ellipse([0, 0, 15, 15], fill=(170, 172, 176, 255), outline=(96, 98, 104, 255))
    d.ellipse([3, 3, 12, 12], outline=(132, 120, 110, 255))
    for (x, y) in ((7, 1), (13, 7), (7, 13), (1, 7), (3, 3), (11, 3), (3, 11), (11, 11)): d.point((x, y), fill=DARK)
    d.ellipse([5, 5, 10, 10], fill=IRON_D); d.point((7, 7), fill=DARK)
    save('block', 'brake_disc', im)
    # spring steel coil
    im, d = new((52, 54, 60, 255))
    for y in range(0, 16, 2): d.line([(0, y), (15, y)], fill=(150, 156, 166, 255))
    save('block', 'spring_steel', im)
    # ratchet: brass wheel with teeth
    im, d = new()
    d.ellipse([1, 1, 14, 14], fill=BRASS, outline=BRASS_D)
    for i, (x, y) in enumerate(((7, 0), (14, 7), (7, 14), (0, 7), (2, 2), (12, 2), (2, 12), (12, 12))): d.rectangle([x, y, x + 1, y + 1], fill=BRASS_D)
    d.ellipse([5, 5, 10, 10], fill=BRASS_L, outline=BRASS_D)
    save('block', 'ratchet_wheel', im)


def frame(casing, gear, extra=()):
    """open frame along Y: end plates (shaft faces) top and bottom, four corner posts - the moving part shows between"""
    return [box([0, 0, 0], [16, 2, 16], {'d': 'g', 'u': 'c', '*': 'c'}), box([0, 14, 0], [16, 16, 16], {'u': 'g', 'd': 'c', '*': 'c'}),
            box([0, 2, 0], [3, 14, 3], 'c'), box([13, 2, 0], [16, 14, 3], 'c'), box([0, 2, 13], [3, 14, 16], 'c'), box([13, 2, 13], [16, 14, 16], 'c')] + list(extra)


def models():
    tex = lambda cas, gear, **k: dict({'particle': C + cas, 'c': C + cas, 'g': C + gear}, **k)
    # ---- relays, authored facing north (output -z, input +z)
    model('variable_speed_gearbox', tex('brass_casing', 'brass_gearbox', win=D + 'vsg_window'), [
        box([0, 0, 0], [16, 16, 2], {'n': 'g', '*': 'c'}), box([0, 0, 14], [16, 16, 16], {'s': 'g', '*': 'c'}),
        box([0, 0, 2], [2, 16, 14], {'w': 'win', '*': 'c'}), box([14, 0, 2], [16, 16, 14], {'e': 'win', '*': 'c'}),
        box([2, 0, 2], [14, 2, 14], 'c'), box([2, 14, 2], [14, 16, 14], 'c')])
    model('flywheel_frame', tex('andesite_casing', 'gearbox', i=C + 'industrial_iron'), [
        box([0, 0, 3], [16, 2, 13], 'c'), box([0, 2, 6], [2, 14, 10], 'c'), box([14, 2, 6], [16, 14, 10], 'c'),
        box([0, 14, 5], [16, 16, 11], 'c'), box([6, 6, 0], [10, 10, 3], 'i'), box([6, 6, 13], [10, 10, 16], 'i')])
    w('models/block/industrial_flywheel.json', {'parent': M + ':block/flywheel_frame'})
    model('mechanical_accumulator', tex('andesite_casing', 'gearbox', cu=C + 'copper_casing'), [
        box([0, 0, 0], [16, 16, 2], {'n': 'g', '*': 'c'}), box([0, 0, 14], [16, 16, 16], {'s': 'g', '*': 'c'}),
        box([0, 0, 2], [16, 2, 14], 'c'), box([0, 2, 2], [2, 14, 14], 'cu'), box([14, 2, 2], [16, 14, 14], 'cu'), box([2, 14, 4], [14, 16, 12], 'cu')])
    model('mechanical_oscillator', tex('andesite_casing', 'gearbox'), [
        box([0, 0, 0], [16, 16, 2], {'n': 'g', '*': 'c'}), box([0, 0, 14], [16, 16, 16], {'s': 'g', '*': 'c'}),
        box([0, 0, 2], [16, 3, 14], 'c'), box([0, 3, 2], [2, 10, 14], 'c'), box([14, 3, 2], [16, 10, 14], 'c')])
    # ---- split shafts / camshaft, authored along Y
    model('centrifugal_clutch', tex('andesite_casing', 'gearbox'), frame('andesite_casing', 'gearbox'))
    model('overrunning_clutch', tex('andesite_casing', 'gearbox', b=C + 'brass_block'), frame('andesite_casing', 'gearbox', [box([3, 6, 1], [5, 10, 3], 'b')]))
    model('torque_limiter', tex('brass_casing', 'brass_gearbox'), frame('brass_casing', 'brass_gearbox'))
    model('brake_assembly', tex('copper_casing', 'gearbox', i=C + 'industrial_iron'), frame('copper_casing', 'gearbox', [
        box([0, 5, 5], [3, 11, 11], 'c'), box([3, 6.5, 6], [4, 9.5, 10], 'i')]))
    model('eccentric_camshaft', tex('andesite_casing', 'gearbox'), frame('andesite_casing', 'gearbox'))
    model('power_splitter', tex('andesite_casing', 'gearbox', b=C + 'brass_block', t=C + 'gearbox_top'), [
        box([0, 0, 0], [16, 16, 16], {'n': 'g', 's': 'g', 'e': 'g', 'w': 'g', 'u': 'c', 'd': 'c'}),
        box([1, 16, 1], [3, 17, 3], 'b'), box([13, 16, 1], [15, 17, 3], 'b'), box([1, 16, 13], [3, 17, 15], 'b'), box([13, 16, 13], [15, 17, 15], 'b')])
    # ---- chain tensioner (presses on the chain drive at -z)
    model('chain_tensioner', tex('andesite_casing', 'gearbox', i=C + 'industrial_iron', s=D + 'spring_steel', b=C + 'brass_block'), [
        box([3, 3, 10], [13, 13, 12], 'c'), box([5, 5, 12], [11, 11, 13], 'b'),
        box([7, 7, 5], [9, 9, 10], 'i'), box([6, 6, 6.5], [10, 10, 9.5], 's'), box([6, 7, 3], [10, 9, 5], 'i')])
    # ---- moving parts
    model('vsg_gears', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([7, 7, 2], [9, 9, 14], 'i'), box([3, 3, 4], [13, 13, 6], 'b'), box([5, 5, 6], [11, 11, 8], 'b'), box([5.5, 5.5, 10], [10.5, 10.5, 12], 'b'), box([4, 4, 8], [12, 12, 10], 'i')])
    model('fly_wheel', {'particle': D + 'flywheel_rim', 'f': D + 'flywheel_face', 'r': D + 'flywheel_rim', 'i': C + 'industrial_iron'}, [
        box([2.5, 2.5, 5], [13.5, 13.5, 11], {'n': 'f', 's': 'f', '*': 'r'}),
        box([4, 4, 5.2], [12, 12, 10.8], 'r', 'nsewud', rot={'angle': 45, 'axis': 'z', 'origin': [8, 8, 8]}),
        box([7, 7, 2], [9, 9, 14], 'i')])
    model('clutch_shoes', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([6, 3, 6], [10, 13, 10], 'i'), box([2, 6, 6], [5, 10, 10], 'b'), box([11, 6, 6], [14, 10, 10], 'b'), box([6, 6, 2], [10, 10, 5], 'b'), box([6, 6, 11], [10, 10, 14], 'b')])
    model('ratchet', {'particle': D + 'ratchet_wheel', 'r': D + 'ratchet_wheel', 'b': C + 'brass_block'}, [box([3, 7, 3], [13, 9, 13], {'u': 'r', 'd': 'r', '*': 'b'})])
    model('brake_disc', {'particle': D + 'brake_disc', 'd': D + 'brake_disc', 'i': C + 'industrial_iron'}, [box([2, 7, 2], [14, 9, 14], {'u': 'd', 'd': 'd', '*': 'i'}), box([6, 5, 6], [10, 11, 10], 'i')])
    model('limiter_plates', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([3, 5, 3], [13, 6, 13], 'b'), box([3.5, 7.5, 3.5], [12.5, 8.5, 12.5], 'i'), box([3, 10, 3], [13, 11, 13], 'b'), box([6, 4, 6], [10, 12, 10], 'i')])
    model('tension_sprocket', {'particle': C + 'chain_drive_chain', 'ch': C + 'chain_drive_chain', 'i': C + 'industrial_iron'}, [
        box([4, 7.5, 4], [12, 8.5, 12], {'u': 'ch', 'd': 'ch', '*': 'i'}), box([7, 6.5, 7], [9, 9.5, 9], 'i')])
    model('osc_crank', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [
        box([4, 4, 5], [12, 12, 7], 'i'), box([9, 7, 7], [11, 9, 10], 'b')])
    model('osc_rocker', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [
        box([2, 10.5, 9], [14, 11.5, 11], 'b'), box([7, 9.5, 8.5], [9, 12.5, 11.5], 'i'), box([1, 10, 8.5], [3, 13, 11.5], 'i'), box([13, 10, 8.5], [15, 13, 11.5], 'i')])
    model('cam_lobe', {'particle': C + 'industrial_iron', 'i': C + 'industrial_iron', 'b': C + 'brass_block'}, [box([6, 6.5, 6], [12.5, 9.5, 10], 'i'), box([11, 6.5, 6.5], [13, 9.5, 9.5], 'b')])
    model('cam_follower', {'particle': C + 'brass_block', 'b': C + 'brass_block', 'i': C + 'industrial_iron'}, [box([6, 12, 6], [10, 13, 10], 'b'), box([7, 13, 7], [9, 16, 9], 'i')])
    model('spring_coil', {'particle': D + 'spring_steel', 's': D + 'spring_steel', 'i': C + 'industrial_iron'}, [
        box([2, 2, 7], [14, 3, 9], 's'), box([2, 13, 7], [14, 14, 9], 's'), box([2, 3, 7], [3, 13, 9], 's'), box([13, 3, 7], [14, 13, 9], 's'),
        box([4.5, 4.5, 7], [11.5, 5.5, 9], 's'), box([4.5, 10.5, 7], [11.5, 11.5, 9], 's'), box([4.5, 5.5, 7], [5.5, 10.5, 9], 's'), box([10.5, 5.5, 7], [11.5, 10.5, 9], 's'),
        box([7, 7, 2], [9, 9, 14], 'i')])


PARTS = {0: 'vsg_gears', 1: 'fly_wheel', 2: 'clutch_shoes', 3: 'ratchet', 4: 'brake_disc', 6: 'tension_sprocket', 8: 'osc_crank', 9: 'osc_rocker',
         10: 'cam_lobe', 11: 'cam_follower', 12: 'spring_coil', 13: 'limiter_plates'}


def blockstates():
    for n in ('variable_speed_gearbox', 'industrial_flywheel', 'mechanical_accumulator', 'mechanical_oscillator', 'chain_tensioner'):
        w('blockstates/%s.json' % n, {'variants': {'facing=%s' % f: v(n, **r) for f, r in FACING_ROT.items()}})
    for n in ('centrifugal_clutch', 'overrunning_clutch', 'torque_limiter', 'brake_assembly', 'eccentric_camshaft', 'power_splitter'):
        w('blockstates/%s.json' % n, {'variants': {k: v(n, uvlock=True, **r) for k, r in AXIS_Y.items()}})
    w('blockstates/render_part_drive.json', {'variants': {'part=%d' % k: v(PARTS.get(k, 'vsg_gears')) for k in range(16)}})
    for n in NAMES: w('models/item/%s.json' % n, {'parent': M + ':block/' + n})


def recipes():
    ING = lambda n: ('create:ingredient', {'electron_tube': 10, 'precision_mechanism': 14, 'andesite_alloy': 15, 'copper_sheet': 22, 'brass_sheet': 23, 'iron_sheet': 24}[n])
    CAS_A, CAS_C, CAS_B = ('create:casing', 0), ('create:casing', 1), ('create:casing', 2)
    X, GEAR, BOLTS, ROD = 'create:shaft', M + ':machined_gear', M + ':bolts', M + ':iron_rod'
    shaped('variable_speed_gearbox', [' P ', 'XCX', ' G '], {'P': ING('precision_mechanism'), 'X': X, 'C': CAS_B, 'G': GEAR})
    shaped('industrial_flywheel', [' B ', 'XCX', ' B '], {'B': 'minecraft:iron_block', 'X': X, 'C': CAS_A})
    shaped('mechanical_accumulator', ['RRR', 'XCX', 'RRR'], {'R': ROD, 'X': X, 'C': CAS_A})
    shaped('mechanical_oscillator', [' R ', 'XCX', ' G '], {'R': ROD, 'X': X, 'C': CAS_A, 'G': GEAR})
    shaped('centrifugal_clutch', [' I ', 'XCX', ' I '], {'I': ING('iron_sheet'), 'X': X, 'C': CAS_A})
    shaped('overrunning_clutch', [' B ', 'XCX', ' G '], {'B': BOLTS, 'X': X, 'C': CAS_A, 'G': GEAR})
    shaped('torque_limiter', [' S ', 'XCX', ' B '], {'S': ING('brass_sheet'), 'X': X, 'C': CAS_B, 'B': BOLTS})
    shaped('brake_assembly', [' I ', 'XCX', ' R '], {'I': ING('iron_sheet'), 'X': X, 'C': CAS_C, 'R': 'minecraft:redstone'})
    shaped('power_splitter', [' L ', 'LGL', ' L '], {'L': 'minecraft:lever', 'G': 'create:gearbox'})
    shaped('eccentric_camshaft', [' T ', 'XCX', ' R '], {'T': 'minecraft:redstone_torch', 'X': X, 'C': CAS_A, 'R': ROD})
    shaped('chain_tensioner', ['A', 'R', 'D'], {'A': ING('andesite_alloy'), 'R': ROD, 'D': 'create:encased_chain_drive'})


def gen():
    textures(); models(); blockstates(); recipes()
