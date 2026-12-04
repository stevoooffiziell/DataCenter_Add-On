"""Draws the Control Tablet's item texture (16x16): a dark tablet with the Control Center on its screen."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pngio  # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/assets/data_center_addon/textures/item/control_tablet.png')

CLEAR = [0, 0, 0, 0]
EDGE = [24, 28, 34, 255]
FRAME = [52, 60, 70, 255]
FRAME_HI = [84, 94, 106, 255]
SCREEN = [16, 40, 52, 255]
NAV = [28, 64, 80, 255]
ACCENT = [90, 176, 224, 255]
GOOD = [96, 200, 120, 255]
WARN = [255, 210, 74, 255]


def main():
    px = [[CLEAR[:] for _ in range(16)] for _ in range(16)]
    # body: columns 2..13, rows 1..14
    for y in range(1, 15):
        for x in range(2, 14):
            edge = y in (1, 14) or x in (2, 13)
            px[y][x] = EDGE[:] if edge else FRAME[:]
    for x in range(3, 13):
        px[2][x] = FRAME_HI[:]
    # screen: columns 4..11, rows 3..12
    for y in range(3, 13):
        for x in range(4, 12):
            px[y][x] = SCREEN[:]
    # navigation strip on the left of the screen
    for y in range(3, 13):
        px[y][4] = NAV[:]
    for y in (4, 6, 8):
        px[y][4] = ACCENT[:]
    # title line
    for x in range(6, 11):
        px[4][x] = ACCENT[:]
    # bars of the overview
    for x, h, c in ((6, 3, GOOD), (8, 5, GOOD), (10, 4, WARN)):
        for y in range(12 - h, 12):
            px[y][x] = c[:]
    # home button
    px[13][7] = FRAME_HI[:]
    px[13][8] = FRAME_HI[:]
    pngio.write(OUT, px)
    print('wrote', os.path.normpath(OUT))


if __name__ == '__main__':
    main()
