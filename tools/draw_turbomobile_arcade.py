#!/usr/bin/env python3
"""Draw TurboMobile's launcher art and the optional FlashTurbo2021 colors."""

import argparse
import json
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw

SIZE = 256
SCALE = 3
ROOT = Path(__file__).resolve().parents[1]
TEXTURES = Path('assets/vaporworks/textures/gui/phone/arcade')
FILTER = '{"texture":{"blur":true,"clamp":true}}\n'


def scaled(box):
    return tuple(round(n * SCALE) for n in box)


class Canvas:
    def __init__(self):
        self.image = Image.new('RGBA', (SIZE * SCALE, SIZE * SCALE))
        self.draw = ImageDraw.Draw(self.image)

    def oval(self, box, color):
        self.draw.ellipse(scaled(box), fill=color)

    def rect(self, box, color, radius=0):
        self.draw.rounded_rectangle(scaled(box), radius * SCALE, fill=color)

    def polygon(self, points, color):
        self.draw.polygon([scaled(point) for point in points], fill=color)

    def line(self, points, color, width):
        self.draw.line([scaled(point) for point in points], fill=color, width=width * SCALE, joint='curve')

    def gradient(self, shape, box, stops, radius=0):
        mask = Image.new('L', self.image.size)
        brush = ImageDraw.Draw(mask)
        if shape == 'oval':
            brush.ellipse(scaled(box), fill=255)
        else:
            brush.rounded_rectangle(scaled(box), radius * SCALE, fill=255)
        bands = Image.new('RGBA', (1, self.image.height))
        colors = [ImageColor.getrgb(stop) for stop in stops]
        for row in range(self.image.height):
            ratio = max(0, min(1, (row / SCALE - box[1]) / (box[3] - box[1])))
            band = ratio * (len(colors) - 1)
            offset = min(int(band), len(colors) - 2)
            bands.putpixel((0, row), tuple(round(a + (b - a) * (band - offset))
                                           for a, b in zip(colors[offset], colors[offset + 1])) + (255,))
        self.image.paste(bands.resize(self.image.size), (0, 0), mask)

    def paste(self, source, box):
        left, top, right, bottom = scaled(box)
        pixels = source.image.resize((right - left, bottom - top), Image.Resampling.LANCZOS)
        self.image.alpha_composite(pixels, (left, top))

    def save(self, path):
        path.parent.mkdir(parents=True, exist_ok=True)
        self.image.resize((SIZE, SIZE), Image.Resampling.LANCZOS).save(path, optimize=True)
        path.with_suffix('.png.mcmeta').write_text(FILTER, encoding='utf-8')


def tile(high, low):
    c = Canvas()
    c.gradient('rect', (3, 3, 252, 252), (high, low), 60)
    return c


def swift():
    c = Canvas()
    c.polygon([(85, 151), (22, 185), (125, 172), (17, 211), (133, 188), (147, 161)], '#3c3b66')
    c.polygon([(106, 153), (56, 70), (38, 31), (131, 77), (175, 130)], '#4c537f')
    c.polygon([(40, 38), (74, 80), (118, 112), (131, 132), (131, 82)], '#777baf')
    c.oval((101, 109, 213, 192), '#707fa5')
    c.oval((130, 143, 212, 192), '#fbe5c2')
    c.oval((161, 98, 222, 164), '#324763')
    c.polygon([(211, 125), (243, 140), (213, 146)], '#f0a763')
    c.oval((196, 120, 209, 133), '#fff4df')
    c.oval((201, 121, 209, 130), '#151e35')
    c.polygon([(161, 148), (81, 41), (103, 113), (126, 158), (146, 171)], '#42527f')
    c.line([(82, 44), (116, 94), (146, 119)], '#8a8fc2', 6)
    return c


def pet_device(author=False):
    c = Canvas()
    c.oval((98, 9, 158, 66), '#384c64')
    c.oval((103, 10, 153, 60), '#afc3d6')
    c.oval((115, 18, 142, 49), (0, 0, 0, 0))
    c.oval((28, 35, 229, 244), '#151f41')
    shell = ('#ffc28f', '#b97ccc', '#654480') if author else ('#adf5de', '#57b9c9', '#24537f')
    c.gradient('oval', (29, 30, 226, 236), shell)
    c.gradient('oval', (38, 40, 217, 226), (shell[1], shell[2]), 0)
    c.gradient('oval', (39, 38, 215, 210), shell)
    c.line([(50, 93), (61, 70), (88, 52), (121, 48)], '#e3efe2', 5)
    c.line([(51, 101), (47, 123), (48, 147)], shell[0], 4)
    c.rect((59, 59, 198, 169), '#24334d', 23)
    c.rect((63, 63, 193, 163), '#5f766a', 18)
    c.gradient('rect', (69, 69, 187, 157), ('#a6bb88', '#d2dda0', '#9eb17f'), 13)
    c.oval((43, 139, 50, 146), '#eef8b8')
    c.oval((48, 155, 56, 163), '#dae8fc')
    c.oval((202, 81, 209, 88), '#f4f6c0')
    for key in (81, 128, 175):
        c.oval((key - 19, 179, key + 19, 209), '#324461')
        c.gradient('oval', (key - 15, 180, key + 15, 203), ('#ffefcc', '#ffbc8f', '#996da3'))
    c.line([(109, 233), (148, 233)], shell[2], 3)
    return c


def courier(c, g, author=False):
    shadow = '#3d3158' if author else '#26335d'
    c.oval((153, 35, 218, 100), '#ffe3a1')
    c.polygon([(18, 201), (119, 108), (144, 108), (238, 201), (230, 226), (27, 226)], shadow)
    c.line([(120, 118), (101, 168), (81, 223)], '#b7eee8', 5)
    c.line([(145, 118), (165, 168), (187, 223)], '#b7eee8', 5)
    parcels = [(71, 108), (139, 81), (198, 112), (198, 175), (138, 205), (71, 172)]
    c.polygon(parcels, '#fbb275')
    c.polygon([(71, 108), (138, 141), (138, 205), (71, 172)], '#d96874')
    c.polygon([(138, 141), (198, 112), (198, 175), (138, 205)], '#ab4891' if author else '#895c95')
    c.polygon([(92, 99), (108, 92), (175, 124), (175, 156), (159, 164), (159, 132)], '#ffec9e')
    g.polygon(parcels, 'white')
    g.line([(73, 110), (138, 142), (196, 112)], (0, 0, 0, 0), 9)
    g.line([(138, 143), (138, 205)], (0, 0, 0, 0), 9)
    g.line([(56, 127), (35, 127)], 'white', 12)
    g.line([(56, 152), (44, 152)], 'white', 12)


def marbles(c, g):
    c.polygon([(43, 132), (150, 87), (216, 121), (187, 199), (114, 222), (44, 181)], '#1f3555')
    c.polygon([(34, 128), (152, 82), (221, 119), (188, 184), (113, 207), (36, 166)], '#466978')
    for x, y, d, light, dark in [(151, 129, 35, '#f6c1fc', '#964db0'), (61, 128, 33, '#ffe49c', '#d6626f'),
                                 (103, 168, 37, '#ccfff1', '#3974be')]:
        c.oval((x - d + 6, y + 15, x + d + 6, y + 31), '#243d61')
        c.gradient('oval', (x - d, y - d, x + d, y + d), (light, dark))
        c.oval((x - d // 2, y - d // 2, x - d // 5, y - d // 5), '#fffbef')
        g.oval((x - d + 3, y - d + 3, x + d - 3, y + d - 3), 'white')
        g.oval((x - d // 2, y - d // 2, x - d // 5, y - d // 5), (0, 0, 0, 0))


def orb_burst(c, g):
    shards = [
        [(161, 41), (175, 19), (183, 41), (171, 53)],
        [(192, 68), (215, 54), (229, 71), (204, 83)],
        [(192, 108), (226, 114), (213, 135), (195, 126)],
        [(163, 128), (185, 143), (176, 171), (158, 150)],
        [(126, 62), (111, 40), (136, 34), (143, 57)],
    ]
    for i, shard in enumerate(shards):
        c.polygon(shard, ('#f7cb80', '#fa94b3', '#d2adff')[i % 3])
        g.polygon(shard, 'white')
    trail = [(31, 205), (46, 159), (95, 117), (141, 85), (135, 120), (99, 164)]
    c.polygon(trail, '#32899c')
    c.line([(40, 206), (86, 155), (146, 98)], '#88ede0', 11)
    c.gradient('oval', (93, 49, 176, 134), ('#efffff', '#76ead6', '#3288ab'))
    c.oval((110, 64, 129, 83), '#f9fff1')
    g.line([(40, 206), (86, 155), (146, 98)], 'white', 18)
    g.oval((93, 49, 176, 134), 'white')


def bird(c, g):
    """Original pixel-art bird with a coral scarf and a teal dusk palette."""
    clouds = [
        (3, 10, 8, 11), (4, 9, 7, 9), (24, 6, 28, 7), (25, 5, 27, 5),
        (22, 23, 28, 24), (23, 22, 27, 22),
    ]
    for left, top, right, bottom in clouds:
        c.rect((left * 8, top * 8, (right + 1) * 8 - 1, (bottom + 1) * 8 - 1), '#83ded7')
    shape = [
        '..........xxxx....', '.........xpggpx...', '........xgggggpx..', '.......xggwgggsx..',
        '....xxxggwwgsssx..', '..xxgkgkggggsssox.', '.xaggkkkgggsssoox.', 'xagggghhggsssssx..',
        '.xaghhhsssssssx...', '..xahhssrrrrrx....', '...xxxxrrruux.....', '.....xruuxxxx.....',
        '....xrrx..........', '...xrrx...........', '..xxxx............',
    ]
    colors = dict(x='#103552', p='#bff7d9', g='#61e4aa', w='#e9fff6', s='#30a985', o='#ffc063',
                  a='#52bdc4', k='#173556', h='#2a839f', r='#fa7975', u='#ab3c64')
    for y, row in enumerate(shape):
        for x, pixel in enumerate(row):
            if pixel == '.':
                continue
            px, py = 44 + 9 * x, 60 + 9 * y
            box = px, py, px + 9, py + 9
            c.rect(box, colors[pixel])
            g.rect(box, 'white')
    c.rect((155, 94, 163, 106), '#103552')
    g.rect((155, 94, 163, 106), (0, 0, 0, 0))


def pocketpet(c, g, device):
    c.paste(device, (23, 17, 233, 227))
    g.oval((58, 45, 202, 212), 'white')
    g.rect((83, 80, 175, 142), (0, 0, 0, 0), 11)
    for target, ink in ((c, '#476651'), (g, 'white')):
        target.rect((107, 101, 153, 127), ink, 7)
        target.rect((106, 96, 116, 108), ink, 2)
        target.rect((143, 96, 153, 108), ink, 2)
        target.oval((115, 109, 121, 115), '#d2dda0' if target is c else (0, 0, 0, 0))
        target.oval((138, 109, 144, 115), '#d2dda0' if target is c else (0, 0, 0, 0))


def board_icon(c, g, name):
    if name == 'tictactoe':
        for at in (105, 154):
            c.line([(at, 61), (at, 195)], '#6784ad', 5)
            c.line([(60, at), (196, at)], '#6784ad', 5)
        for target in (c, g):
            target.line([(58, 66), (91, 96)], '#ffcbb4' if target is c else 'white', 10)
            target.line([(92, 66), (58, 96)], '#ffcbb4' if target is c else 'white', 10)
            target.oval((109, 112, 145, 148), '#9eefe1' if target is c else 'white')
            target.oval((118, 121, 136, 139), '#42527f' if target is c else (0, 0, 0, 0))
            target.line([(161, 161), (192, 191)], '#ffcbb4' if target is c else 'white', 10)
            target.line([(192, 161), (161, 191)], '#ffcbb4' if target is c else 'white', 10)
    elif name == 'battleship':
        hull = [(48, 137), (206, 137), (185, 176), (77, 176)]
        c.line([(48, 190), (93, 185), (137, 190), (177, 185), (209, 190)], '#65cdee', 8)
        for target in (c, g):
            target.polygon(hull, '#f5c282' if target is c else 'white')
            target.rect((87, 107, 173, 131), '#f7e2bb' if target is c else 'white', 4)
            target.rect((121, 77, 139, 103), '#f7e2bb' if target is c else 'white', 4)
        c.line([(142, 86), (171, 86)], '#a8e7f2', 6)
    elif name == 'chess':
        knight = [(64, 183), (97, 158), (118, 123), (74, 143), (62, 126), (101, 79), (111, 54),
                  (128, 73), (162, 85), (187, 122), (189, 184)]
        for target, ink in ((c, '#ffe1a0'), (g, 'white')):
            target.polygon(knight, ink)
            target.rect((58, 188, 199, 205), ink, 7)
            target.oval((103, 101, 114, 112), '#684975' if target is c else (0, 0, 0, 0))
        c.line([(140, 91), (168, 125), (172, 171)], '#e39e86', 6)
    elif name == 'colorcards':
        fan = [(93, 68), (166, 52), (196, 170), (118, 188)]
        c.polygon(fan, '#ffb578')
        c.rect((65, 78, 159, 200), '#f5f2d6', 13)
        c.rect((72, 85, 152, 193), '#d55c79', 9)
        c.oval((96, 105, 126, 173), '#fff2bb')
        c.oval((104, 115, 119, 164), '#ffbe82')
        g.polygon(fan, 'white')
        g.rect((62, 73, 159, 202), (0, 0, 0, 0), 14)
        g.rect((67, 79, 151, 196), 'white', 11)
        g.oval((94, 103, 125, 172), (0, 0, 0, 0))
    else:
        c.rect((57, 57, 199, 199), '#4a7db5', 24)
        for row in range(3):
            for col in range(3):
                x, y = 71 + col * 42, 71 + row * 42
                c.oval((x, y, x + 29, y + 29), '#ffb885' if col == row else '#172d56')
                if col == row:
                    g.oval((x, y, x + 29, y + 29), 'white')


def streaming(c, g, name):
    if name == 'twitch':
        outline = [(66, 66), (86, 47), (206, 47), (206, 137), (176, 168), (151, 168), (116, 202), (116, 168), (66, 168)]
        window = [(90, 61), (192, 61), (192, 130), (169, 153), (143, 153), (122, 173), (122, 153), (81, 153), (81, 75)]
        for target, gap in ((c, '#6734b2'), (g, (0, 0, 0, 0))):
            target.polygon(outline, 'white')
            target.polygon(window, gap)
            target.rect((118, 85, 128, 121), 'white')
            target.rect((151, 85, 161, 121), 'white')
    else:
        mark = [(56, 56), (111, 56), (111, 93), (131, 93), (131, 75), (151, 75), (151, 56), (205, 56),
                (205, 105), (188, 105), (188, 120), (169, 120), (169, 136), (188, 136), (188, 153),
                (205, 153), (205, 200), (151, 200), (151, 183), (131, 183), (131, 165), (111, 165), (111, 200), (56, 200)]
        c.polygon(mark, '#56f52c')
        g.polygon(mark, 'white')


def render(folder, author=False):
    art = folder / TEXTURES
    device = pet_device(author)
    device.save(art / 'pet_device.png')
    sprite = swift()
    if not author:
        sprite.save(art / 'swift_sprite.png')
    tiles = {
        'courier': ('#f2a0a9', '#544378') if author else ('#7d88d0', '#383a77'),
        'pocketpet': ('#9160a7', '#423054') if author else ('#517f9c', '#2c426e'),
        'bubbles': ('#53628c', '#244463'), 'orb_burst': ('#41356a', '#172b4e'), 'bird': ('#308caa', '#255078'),
        'tictactoe': ('#5874ab', '#353155'), 'battleship': ('#4586a8', '#224c77'),
        'chess': ('#8f658e', '#4b365f'), 'colorcards': ('#6763aa', '#344673'),
        'four': ('#657cae', '#3c487b'), 'twitch': ('#9759e3', '#5326a2'), 'kick': ('#28353a', '#121a20'),
    }
    for name, palette in tiles.items():
        if author and name not in {'courier', 'pocketpet'}:
            continue
        c, g = tile(*palette), Canvas()
        if name == 'courier':
            courier(c, g, author)
        elif name == 'pocketpet':
            pocketpet(c, g, device)
        elif name == 'bird':
            bird(c, g)
        elif name == 'bubbles':
            marbles(c, g)
        elif name == 'orb_burst':
            orb_burst(c, g)
        elif name in {'twitch', 'kick'}:
            streaming(c, g, name)
        else:
            board_icon(c, g, name)
        c.save(art / f'{name}.png')
        if not author:
            mask = g.image.getchannel('A')
            g.image = Image.new('RGBA', g.image.size, 'white')
            g.image.putalpha(mask)
            g.save(art / f'{name}_glyph.png')
    if author:
        pack = {'pack': {'description': 'TurboMobile • Авторская палитра FlashTurbo2021',
                         'min_format': [97, 1], 'max_format': [97, 1]}}
        (folder / 'pack.mcmeta').write_text(json.dumps(pack, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        (folder / 'CREDITS.txt').write_text('TurboMobile\nFlashTurbo2021\nOriginal TurboMobile arcade artwork\n', encoding='utf-8')
        tile_icon = Image.open(art / 'courier.png')
        tile_icon.resize((128, 128), Image.Resampling.LANCZOS).save(folder / 'pack.png')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--author-pack', type=Path, help='Draw author artwork into a resource-pack folder')
    args = parser.parse_args()
    render(args.author_pack or ROOT / 'src/main/resources', author=args.author_pack is not None)


if __name__ == '__main__':
    main()
