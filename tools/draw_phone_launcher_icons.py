#!/usr/bin/env python3
"""Render the 26.3 launcher tiles and their themed glyphs as filtered PNGs."""

import argparse
import io
from pathlib import Path
import subprocess

from PIL import Image

from draw_turbomobile_arcade import FILTER, ROOT, TEXTURES

WHITE = '#fff'


def rect(x, y, w, h, color, radius=0):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="{color}"/>'


def disk(x, y, r, color):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{color}"/>'


def path(shape, color, stroke='none', width=1):
    return (f'<path d="{shape}" fill="{color}" stroke="{stroke}" stroke-width="{width}"'
            ' stroke-linecap="round" stroke-linejoin="round"/>')


def stroke(shape, color, width):
    return path(shape, 'none', color, width)


def cutout(shape, color=WHITE):
    return f'<path d="{shape}" fill="{color}" fill-rule="evenodd"/>'


def group(contents, transform):
    return f'<g transform="{transform}">{contents}</g>'


def render(content, high=None, low=None):
    if high is not None:
        content = (f'<g clip-path="url(#tile)">{rect(0, 0, 256, 256, "url(#tileFill)")}'
                   f'{content}<rect x="1" y="1" width="254" height="254" rx="54" fill="none"'
                   ' stroke="white" stroke-opacity=".14" stroke-width="2"/></g>')
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256">
      <defs>
        <clipPath id="tile">{rect(0, 0, 256, 256, WHITE, 54)}</clipPath>
        <linearGradient id="tileFill" x1="0%" y1="0%" x2="90%" y2="100%">
          <stop offset="0" stop-color="{high or WHITE}"/><stop offset="1" stop-color="{low or WHITE}"/>
        </linearGradient>
      </defs>
      {content}
    </svg>'''.encode()


def sparkle(x, y, size, color):
    k = size * .29
    return path(f'M{x} {y-size} l{k} {size-k} {size-k} {k} -{size-k} {k} -{k} {size-k}'
                f' -{k} -{size-k} -{size-k} -{k} {size-k} -{k}Z', color)


def bird():
    body = 'M65 138 C78 131 93 135 106 122 C118 107 124 69 162 65 C195 62 211 87 209 116 C205 158 171 189 124 187 C96 186 78 165 65 138Z'
    wing = 'M55 89 C86 99 110 88 136 101 C157 112 167 133 155 150 C135 175 76 149 55 89Z'
    beak = 'M202 103 231 115 205 133Z'
    art = (stroke('M34 160 H62 M29 181 H78', '#d2f7ff', 8)
           + path(body, '#ffb840') + path('M82 160 C129 170 169 152 184 127 H209 C199 166 171 189 124 187 Q99 187 82 160Z', '#ff933c')
           + path(beak, '#ffecb3') + path(wing, '#ffe287')
           + disk(183, 99, 11, '#172d3a') + disk(186, 96, 3.5, WHITE))
    return art, path(body, WHITE) + path(wing, WHITE) + path(beak, WHITE)


def bubbles():
    art = (disk(128, 113, 62, '#79e9ff') + disk(87, 169, 41, '#ff99da') + disk(173, 168, 42, '#ffe77b')
           + stroke('M95 95 Q104 76 125 73 M63 162 Q67 151 80 146 M167 146 Q181 141 189 153', WHITE, 8)
           + sparkle(198, 71, 23, WHITE))
    glyph = disk(129, 106, 52, WHITE) + disk(73, 173, 34, WHITE) + disk(182, 170, 35, WHITE)
    return art, glyph


def courier(author):
    jacket = '#ffb762' if author else '#ffe47d'
    runner = ('M112 92 Q119 81 140 83 L174 101 192 88 207 103 178 130 153 117 142 143'
              ' 171 160 194 193 174 207 153 178 125 165 107 187 69 209 55 189 84 171 102 138'
              ' 110 113 86 122 73 146 55 137 70 107Z')
    cap = 'M121 71 Q119 44 144 32 Q171 25 185 50 L206 58 Q211 64 203 70Z'
    art = (stroke('M40 89 H90 M35 107 H57 M30 155 H61', '#f7ffff80', 8)
           + path(runner, '#25334e')
           + path('M110 94 Q126 84 143 84 L175 103 192 88 207 103 178 130 153 117 140 151'
                  ' 101 139 110 113 86 122 73 146 55 137 70 107Z', jacket)
           + path('M82 93 111 88 128 117 110 137 81 121Z', '#fa805e' if author else '#fd844e')
           + disk(154, 61, 25, '#ffd2ab') + path(cap, '#f3728a' if author else '#71eee0')
           + stroke('M57 192 70 208 48 216 M175 202 189 215 210 214', WHITE, 12))
    return art, path(runner, WHITE) + path(cap, WHITE)


def virtual_pet(author):
    shell = 'M128 35 C174 35 205 83 205 145 C205 192 178 219 128 219 C78 219 51 192 51 145 C51 83 82 35 128 35Z'
    outline = '#ffa4be' if author else '#ffe27f'
    shade = '#de5787' if author else '#dfa03e'
    pet = 'M103 106 H113 V115 H143 V106 H153 V126 H161 V157 H151 V166 H105 V157 H95 V126 H103Z'
    art = (path(shell, shade) + path(shell, outline, shade, 8)
           + rect(78, 89, 100, 87, '#29424b', 14) + rect(86, 97, 84, 69, '#b8e3b1', 8)
           + path(pet, '#426b5f') + rect(106, 131, 7, 9, '#e0edb8') + rect(143, 131, 7, 9, '#e0edb8')
           + disk(102, 191, 6, shade) + disk(128, 196, 6, shade) + disk(154, 191, 6, shade))
    art = group(art, 'rotate(-10 128 128)')
    glyph = cutout(shell + ' M81 96 H175 V169 H81Z') + group(path(pet, WHITE), 'translate(31 33) scale(.76)')
    return art, glyph


def battleship():
    hull = 'M39 133 H219 L194 166 Q184 176 172 176 H79 Q70 176 63 167Z'
    cabin = 'M75 132 89 99 H158 L179 132Z M104 99 V76 H138 L150 99Z'
    waves = 'M42 191 Q62 181 84 191 T126 191 T168 191 T212 191'
    art = (path(hull, '#f5faff') + path(cabin, '#bfdeef')
           + stroke('M123 76 V54 M144 115 H184 M179 126 H208', '#f5faff', 8)
           + rect(96, 107, 18, 8, '#215d8e', 2) + rect(124, 107, 18, 8, '#215d8e', 2)
           + stroke(waves, '#78ddf0', 13))
    return art, path(hull, WHITE) + path(cabin, WHITE) + stroke(waves, WHITE, 10)


KNIGHT = ('M67 176 C73 150 102 144 126 116 L112 103 87 123 Q74 135 56 127 L44 112'
          ' 80 81 98 62 101 39 125 54 Q165 49 186 80 C211 115 186 147 184 176Z')


def chess():
    art = (path('M0 192 H256 V256 H0Z M0 162 H256 V171 H0Z', '#133f40')
           + path('M0 194 H53 V223 H0Z M53 223 H103 V256 H53Z M103 194 H154 V223 H103Z'
                  ' M154 223 H206 V256 H154Z M206 194 H256 V223 H206Z', '#448774')
           + path(KNIGHT, '#fff3d3')
           + path('M127 55 Q165 49 186 80 C210 113 188 146 184 176 H163 C167 149 191 113 170 83 Q152 61 127 55Z', '#edd1a5')
           + disk(107, 83, 6.5, '#153937') + rect(57, 178, 140, 27, '#fff3d3', 10)
           + rect(54, 201, 146, 12, '#edd1a5', 5))
    return art, path(KNIGHT, WHITE) + rect(56, 179, 144, 28, WHITE, 9)


def suit(ink):
    return path('M0 45 C-7 27 -40 13 -40 -9 C-40 -35 -11 -39 0 -21'
                ' C11 -39 40 -35 40 -9 C40 12 7 28 0 45Z', ink)


def card(x, y, angle, face, symbol=''):
    body = rect(-47, -67, 94, 138, '#172e4a77', 15) + rect(-47, -73, 94, 138, face, 14) + symbol
    return group(body, f'translate({x} {y}) rotate({angle})')


def cards(kind):
    if kind == 'colorcards':
        art = (card(88, 123, -22, '#54d8ac') + card(169, 132, 22, '#788eff')
               + card(128, 125, -4, '#ffd460', sparkle(0, -4, 33, '#73364c')))
        glyph = (group(rect(-38, -57, 76, 114, WHITE, 12), 'translate(92 127) rotate(-23)')
                 + group(rect(-38, -57, 76, 114, WHITE, 12), 'translate(160 123) rotate(21)'))
    elif kind == 'durak':
        diamond = path('M0 -43 30 -1 0 41 -30 -1Z', '#d93858')
        art = (card(88, 119, -21, '#ffc79b', stroke('M-28 33 28 -43 M-28 -29 -5 -56', '#e99378', 7))
               + card(157, 135, 14, '#fff4df', diamond))
        glyph = cutout('M82 42 H175 Q191 42 191 58 V196 Q191 212 175 212 H82'
                       ' Q66 212 66 196 V58 Q66 42 82 42Z M129 79 164 127 129 176 94 127Z')
    else:
        spade = 'M0 -42 C9 -24 40 -10 39 11 C38 31 11 34 3 19 Q7 35 17 42 H-17 Q-7 35 -3 19 C-11 34 -38 31 -39 11 C-40 -10 -9 -24 0 -42Z'
        art = card(88, 122, -22, '#ffe8d9', suit('#d93858')) + card(156, 135, 14, '#fffdf0', path(spade, '#18383d'))
        glyph = group(path(spade, WHITE), 'translate(128 121) scale(2)')
    return art, glyph


def crosses():
    ring = 'M163 129 a29 29 0 1 0 0 58 a29 29 0 1 0 0 -58Z M163 141 a17 17 0 1 0 0 34 a17 17 0 1 0 0 -34Z'
    mark = 'M65 66 104 105 M65 105 104 66'
    grid = 'M122 44 V212 M44 121 H212'
    art = stroke(grid, '#ffffff40', 8) + stroke(mark, '#ffde90', 16) + cutout(ring, '#8ef0ec')
    return art, stroke(mark, WHITE, 16) + cutout(ring)


def four():
    art = rect(32, 46, 192, 165, '#7bcfff', 20)
    diagonal = ((70, 185), (109, 147), (148, 109), (187, 71))
    for j in range(4):
        for i in range(4):
            art += disk(70 + i * 39, 71 + j * 38, 13, '#3179b9')
    art += ''.join(disk(x, y, 13, '#ffdf6e') for x, y in diagonal)
    art += disk(148, 185, 13, '#fa7184') + disk(187, 185, 13, '#fa7184')
    glyph = ''.join(disk(x, y, 17, WHITE) for x, y in ((60, 184), (105, 147), (150, 110), (195, 73)))
    return art, glyph


def cells(points, size, color):
    return ''.join(rect(x, y, size, size, color, 9) for x, y in points)


def blocks(falling):
    if falling:
        main = ((51, 52), (104, 52), (157, 52), (104, 105))
        extra = ((51, 186), (104, 186))
        return cells(main, 48, '#ffd570') + cells(extra, 48, '#27c7ed'), cells(main, 48, WHITE)
    main = ((41, 46), (95, 46), (41, 100), (95, 100))
    extra = ((167, 107), (113, 161), (167, 161))
    return cells(main, 48, '#8ee5fc') + cells(extra, 48, '#f99bdd'), cells(main + extra, 48, WHITE)


def snake():
    curl = 'M58 91 V153 Q58 188 93 188 H149 Q183 188 183 154 Q183 123 150 123 H122'
    head = rect(80, 95, 57, 55, '#b7ef83', 24)
    art = (stroke(curl, '#b7ef83', 36) + head + disk(111, 111, 5, '#164c44')
           + disk(111, 135, 5, '#164c44') + disk(183, 66, 22, '#ff868c')
           + stroke('M185 47 Q189 36 198 35', '#faffc9', 7))
    return art, stroke(curl, WHITE, 32) + head.replace('#b7ef83', WHITE)


def mines():
    mine = ''.join(group(rect(119, 43, 18, 43, '#28334b', 5), f'rotate({a} 128 128)') for a in range(0, 360, 45))
    art = mine + disk(128, 128, 60, '#28334b') + disk(128, 128, 29, '#ff827a') + disk(128, 128, 12, '#ffd6af')
    return art, mine.replace('#28334b', WHITE) + disk(128, 128, 56, WHITE)


DIGITS = {
    '0': 'M5 0 Q0 0 0 7 V19 Q0 26 5 26 H12 Q17 26 17 19 V7 Q17 0 12 0Z',
    '2': 'M0 6 Q0 0 8 0 H10 Q17 0 17 6 Q17 10 12 14 L0 26 H17',
    '4': 'M13 0 0 16 H17 M13 0 V26',
    '8': 'M5 0 H12 Q17 0 17 6 Q17 13 10 13 H7 Q0 13 0 6 Q0 0 5 0Z'
         ' M7 13 H10 Q18 13 18 20 Q18 26 11 26 H6 Q-1 26 -1 20 Q-1 13 7 13Z',
}


def digits(value, x, y, scale, ink):
    word = ''.join(group(stroke(DIGITS[d], ink, 3.8), f'translate({i*24} 0)') for i, d in enumerate(value))
    return group(word, f'translate({x} {y}) scale({scale})')


def merge():
    art = (rect(33, 72, 190, 124, '#d58c45', 20) + rect(33, 61, 190, 124, '#fff0bd', 20)
           + digits('2048', 50, 100, 1.76, '#733f35'))
    return art, digits('2048', 40, 102, 2, WHITE)


def sudoku():
    grid = 'M99 48 V208 M157 48 V208 M48 99 H208 M48 157 H208'
    art = (rect(42, 42, 172, 172, '#f9f4e3', 18) + rect(103, 103, 50, 50, '#fdb894')
           + stroke(grid, '#777fa9', 5)
           + digits('2', 62, 58, 1.18, '#2d4466') + digits('4', 169, 116, 1.14, '#2d4466')
           + digits('8', 117, 171, 1.18, '#2d4466'))
    return art, stroke('M49 49 H207 V207 H49Z ' + grid, WHITE, 8) + disk(128, 127, 13, WHITE)


def dino():
    dinosaur = ('M34 145 63 153 93 141 116 116 V70 L130 56 H204 L218 70 V105 H177'
                ' V122 H196 V132 H177 L152 124 153 177 137 179 V204 H117 V181 L98 178 V194'
                ' H79 V169 L56 167Z')
    art = (disk(153, 99, 55, '#ffdc7f') + path('M0 204 H256 V256 H0Z', '#d78175')
           + path(dinosaur, '#294456') + rect(148, 77, 12, 12, '#ffedb9', 2))
    return art, path(dinosaur, WHITE)


def clock():
    hands = 'M128 76 V128 L168 147'
    art = (disk(128, 132, 93, '#152841') + disk(128, 125, 92, '#fff9ed')
           + stroke('M128 49 V57 M128 193 V201 M52 125 H60 M196 125 H204', '#8993a3', 6)
           + stroke(hands, '#25344b', 12) + disk(128, 128, 7, '#ec796a'))
    ring = 'M128 36 a92 92 0 1 0 0 184 a92 92 0 1 0 0 -184Z M128 49 a79 79 0 1 0 0 158 a79 79 0 1 0 0 -158Z'
    return art, cutout(ring) + stroke(hands, WHITE, 12)


def ideas():
    bulb = 'M128 48 C92 48 66 74 66 106 C66 130 79 145 91 158 Q101 170 101 181 H155 Q155 170 165 158 C177 145 190 130 190 106 C190 74 164 48 128 48Z'
    rays = 'M128 20 V33 M45 58 57 70 M32 107 H48 M211 58 199 70 M224 107 H208'
    base = rect(105, 188, 46, 14, '#ffe592', 6) + rect(116, 207, 24, 10, '#ffe592', 5)
    art = (stroke(rays, '#ffe592', 8) + path(bulb, '#ffd063') + base
           + stroke('M112 163 106 118 128 130 150 118 144 163', '#a86033', 8)
           + stroke('M88 96 Q96 76 116 71', '#fff1b1', 8))
    return art, path(bulb, WHITE) + base.replace('#ffe592', WHITE)


def editor():
    phone = (rect(50, 37, 110, 184, '#99b5ff', 23) + rect(61, 48, 88, 161, '#244290', 16)
             + stroke('M85 192 H125', '#99b5ff', 7))
    cube = 'M166 99 216 126 V176 L166 204 116 176 V126Z'
    seams = 'M116 126 166 153 216 126 M166 153 V204'
    art = (group(phone, 'rotate(-13 105 128)') + path(cube, '#c2faed')
           + path('M116 126 166 153 V204 L116 176Z', '#83e7dc')
           + path('M166 153 216 126 V176 L166 204Z', '#50c7c7'))
    glyph = (stroke('M94 205 H65 Q51 205 51 191 V57 Q51 42 65 42 H140 Q154 42 154 57 V79', WHITE, 12)
             + stroke(cube + ' ' + seams, WHITE, 9))
    return art, glyph


def icons(author):
    if author:
        return {
            'courier': ('#a05195', '#663879', courier(True)),
            'pocketpet': ('#9a66c3', '#5a4ba1', virtual_pet(True)),
        }
    return {
        'bird': ('#75cee8', '#449bd4', bird()),
        'courier': ('#6674b8', '#3c518a', courier(False)),
        'orb_burst': ('#6956bf', '#5143a3', bubbles()),
        'pocketpet': ('#69bcad', '#429994', virtual_pet(False)),
        'battleship': ('#367cb0', '#23577f', battleship()),
        'chess': ('#317962', '#245346', chess()),
        'tictactoe': ('#6f62bd', '#4b4996', crosses()),
        'four': ('#508bd4', '#3161ac', four()),
        'colorcards': ('#aa589f', '#873e87', cards('colorcards')),
        'solitaire': ('#4aa888', '#24765f', cards('solitaire')),
        'durak': ('#c46866', '#a24b60', cards('durak')),
        'blockblast': ('#5862af', '#444783', blocks(False)),
        'tetris': ('#37638f', '#294d7f', blocks(True)),
        'snake': ('#379c7f', '#2a765b', snake()),
        'mines': ('#ffa271', '#e37a6c', mines()),
        '2048': ('#ffbe64', '#dc8952', merge()),
        'sudoku': ('#8191c4', '#5e6fab', sudoku()),
        'dino': ('#ffbd91', '#e99285', dino()),
        'clock': ('#427abe', '#285189', clock()),
        'ideas': ('#9468c3', '#694a9e', ideas()),
        'editor3d': ('#586ada', '#3d50b1', editor()),
    }


def save(output, key, svg):
    target = output / f'{key}.png'
    high_resolution = subprocess.run(['rsvg-convert', '--width=768', '--height=768'],
                                     input=svg, check=True, stdout=subprocess.PIPE)
    image = Image.open(io.BytesIO(high_resolution.stdout))
    image.resize((256, 256), Image.Resampling.LANCZOS).save(target, optimize=True)
    target.with_suffix('.png.mcmeta').write_text(FILTER, encoding='utf-8')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--resources', type=Path, default=ROOT / 'src/client263/resources')
    parser.add_argument('--author', action='store_true', help='Render the FlashTurbo2021 color overrides')
    options = parser.parse_args()
    output = options.resources / TEXTURES / 'launcher'
    output.mkdir(parents=True, exist_ok=True)
    for key, (high, low, (art, glyph)) in icons(options.author).items():
        save(output, key, render(art, high, low))
        if not options.author:
            save(output, f'{key}_glyph', render(glyph))


if __name__ == '__main__':
    main()
