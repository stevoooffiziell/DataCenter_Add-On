"""Writes the block models for racks stacked up to three high (see client/RackStacks.java).

Data Center's Rack, Hosting Rack and AI Rack are one-block cabinets with a roof, a floor and a frame
drawn around the edges of their textures. Stacked, they should read as one tall cabinet: the bottom
block keeps the floor, the top block the roof, and the frame lines between them disappear.

No texture is copied. The models use Data Center's own textures (so resource packs still apply) and
split the side, back and inner faces into strips whose UVs skip the frame rows and repeat rows of the
pattern instead (the dots on the side every 3 pixels, the mesh on the back every 2, the inner rails
every 4). The layouts below are those of Data Center 2.1.3's 32x32 textures, the same for all three racks.

Output: src/main/resources/assets/data_center_addon/models/block/stack/<segment>.json (geometry, texture
variables) and stack/<rack>_<segment>.json (the rack's textures).

usage: python tools/generate-rack-stacks.py
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODELS = os.path.join(ROOT, 'src/main/resources/assets/data_center_addon/models/block/stack')

RACKS = ['rack', 'hosting_rack', 'ai_rack']
SEGMENTS = ['bottom', 'middle', 'top']
ROWS = 32

# texture layouts in pixel rows (top = 0): frame band at the top and bottom, the repeating body and its period
SIDE = dict(top=7, bottom=6, body=(7, 25), period=3)
BACK = dict(top=4, bottom=4, body=(4, 27), period=2)
INNER = dict(top=2, bottom=2, body=(2, 29), period=4)


def filler(spec, first_row, rows):
    """First source row for `rows` rows of body pattern that stand where row `first_row` would be."""
    lo, hi = spec['body']
    p = spec['period']
    for s in range(lo, hi - rows + 2):
        if s % p == first_row % p:
            return s
    raise ValueError(f'no body rows for {spec}')


def pieces(spec, segment, y_lo=0.0, y_hi=16.0):
    """Strips of a full-height face as (y0, y1, v0, v1) in model units, clipped to [y_lo, y_hi]."""
    open_top = segment in ('bottom', 'middle')
    open_bottom = segment in ('middle', 'top')
    t, b = spec['top'], spec['bottom']
    runs = []  # (first row, rows, first source row)
    runs.append((0, t, filler(spec, 0, t) if open_top else 0))
    runs.append((t, ROWS - t - b, t))
    runs.append((ROWS - b, b, filler(spec, ROWS - b, b) if open_bottom else ROWS - b))
    merged = []
    for r, n, s in runs:
        if merged and merged[-1][0] + merged[-1][1] == r and merged[-1][2] + merged[-1][1] == s:
            merged[-1] = (merged[-1][0], merged[-1][1] + n, merged[-1][2])
        else:
            merged.append((r, n, s))
    out = []
    for r, n, s in merged:
        y1, y0 = 16 - r / 2, 16 - (r + n) / 2
        v0 = s / 2
        c0, c1 = max(y0, y_lo), min(y1, y_hi)
        if c1 <= c0:
            continue
        out.append((c0, c1, v0 + (y1 - c1), v0 + (y1 - c0)))
    return out


def auto_u(face, x0, x1, z0, z1):
    return {'north': (16 - x1, 16 - x0), 'south': (x0, x1), 'west': (z0, z1), 'east': (16 - z1, 16 - z0)}[face]


def strip_elements(name, face, texture, spec, segment, x0, x1, z0, z1, y_lo=0.0, y_hi=16.0, cull=None):
    """One element per strip, each with only `face`."""
    u0, u1 = auto_u(face, x0, x1, z0, z1)
    elements = []
    for y0, y1, v0, v1 in pieces(spec, segment, y_lo, y_hi):
        f = {'uv': [u0, v0, u1, v1], 'texture': texture}
        if cull:
            f['cullface'] = cull
        elements.append({'name': f'{name} {face}', 'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': {face: f}})
    return elements


def segment_model(segment):
    top = segment == 'top'
    bottom = segment == 'bottom'
    elements = []
    for name, x0, x1, outer, inner in (('left wall', 0, 1, 'west', 'east'), ('right wall', 15, 16, 'east', 'west')):
        core = {'north': {'texture': '#front', 'cullface': 'north'}}
        if top:
            core['up'] = {'texture': '#top', 'cullface': 'up'}
        if bottom:
            core['down'] = {'texture': '#back', 'cullface': 'down'}
        elements.append({'name': name, 'from': [x0, 0, 0], 'to': [x1, 16, 16], 'faces': core})
        elements += strip_elements(name, outer, '#side', SIDE, segment, x0, x1, 0, 16, cull=outer)
        elements += strip_elements(name, inner, '#inner', INNER, segment, x0, x1, 0, 16)
        elements += strip_elements(name, 'south', '#back', BACK, segment, x0, x1, 0, 16, cull='south')
    if top:
        elements.append({'name': 'roof', 'from': [1, 15, 0], 'to': [15, 16, 16], 'faces': {
            'up': {'texture': '#top', 'cullface': 'up'}, 'north': {'texture': '#front', 'cullface': 'north'},
            'south': {'texture': '#back', 'cullface': 'south'}, 'down': {'texture': '#inner'}}})
    if bottom:
        elements.append({'name': 'floor', 'from': [1, 0, 0], 'to': [15, 1, 16], 'faces': {
            'down': {'texture': '#back', 'cullface': 'down'}, 'north': {'texture': '#front', 'cullface': 'north'},
            'south': {'texture': '#back', 'cullface': 'south'}, 'up': {'texture': '#inner'}}})
    # the backplane reaches the roof or floor where there is one, and the next block where there is none
    y_lo, y_hi = (1 if bottom else 0), (15 if top else 16)
    elements.append({'name': 'backplane', 'from': [1, y_lo, 13], 'to': [15, y_hi, 16], 'faces': {
        'north': {'texture': '#inner'}}})
    elements += strip_elements('backplane', 'south', '#back', BACK, segment, 1, 15, 13, 16, y_lo, y_hi, cull='south')
    for i, y in enumerate((3.7, 6.5, 9.3, 12.1), start=1):
        for side, x0, x1, face in (('L', 1, 1.6, 'east'), ('R', 14.4, 15, 'west')):
            elements.append({'name': f'rail {side}{i}', 'from': [x0, y, 0.5], 'to': [x1, y + 0.2, 12.5], 'faces': {
                'up': {'texture': '#front'}, 'down': {'texture': '#front'}, face: {'texture': '#front'},
                'north': {'texture': '#front'}}})
    return {
        '_comment': f'Generated by tools/generate-rack-stacks.py: the {segment} block of a stacked rack.',
        'parent': 'minecraft:block/block',
        'textures': {'particle': '#side'},
        'elements': elements,
    }


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def main():
    for segment in SEGMENTS:
        write(os.path.join(MODELS, f'{segment}.json'), segment_model(segment))
        for rack in RACKS:
            textures = {k: f'datacenter:block/{rack}_{k}' for k in ('side', 'front', 'back', 'top', 'inner')}
            textures['particle'] = f'datacenter:block/{rack}_side'
            write(os.path.join(MODELS, f'{rack}_{segment}.json'),
                  {'parent': f'data_center_addon:block/stack/{segment}', 'textures': textures})
    print('wrote', len(SEGMENTS) * (len(RACKS) + 1), 'models to', MODELS)


if __name__ == '__main__':
    main()
