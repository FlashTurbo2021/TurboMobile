#!/usr/bin/env python3
"""Render the 26.3 launcher tiles and their themed glyphs as filtered PNGs."""

import argparse
import base64
import io
from pathlib import Path
import subprocess

from PIL import Image

from draw_turbomobile_arcade import FILTER, ROOT, TEXTURES, pet_device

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


def cutout(shape):
    return f'<path d="{shape}" fill="white" fill-rule="evenodd"/>'


def group(contents, transform):
    return f'<g transform="{transform}">{contents}</g>'


def gradient(name, colors, radial=False):
    stops = ''.join(f'<stop offset="{i / (len(colors) - 1)}" stop-color="{color}"/>'
                    for i, color in enumerate(colors))
    if radial:
        return f'<radialGradient id="{name}" cx=".31" cy=".21" r=".83">{stops}</radialGradient>'
    return f'<linearGradient id="{name}" x2=".24" y2="1">{stops}</linearGradient>'


def paint(name):
    return f'url(#{name})'


def render(content, high=None, low=None):
    if high is not None:
        content = (f'<g clip-path="url(#tile)">{rect(0, 0, 256, 256, paint("tileFill"))}'
                   f'{content}<rect x="1" y="1" width="254" height="254" rx="55" fill="none"'
                   ' stroke="white" stroke-opacity=".16" stroke-width="2"/></g>')
    return f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
        viewBox="0 0 256 256" width="256" height="256">
      <defs>
        <clipPath id="tile">{rect(0, 0, 256, 256, WHITE, 55)}</clipPath>
        {gradient('tileFill', (high or WHITE, low or WHITE))}
        {gradient('ivory', ('#fffce7', '#ffe8bb', '#bf7f52'))}
        {gradient('metal', ('#f2feff', '#a8cbdc', '#527290'))}
        {gradient('mint', ('#efffcb', '#73eeb5', '#188584'))}
        {gradient('amber', ('#fff9b8', '#ffc350', '#ef622a'), True)}
        {gradient('rose', ('#fff3d4', '#ff789d', '#a62586'), True)}
        {gradient('aqua', ('#edffff', '#4bcffb', '#1755bb'), True)}
        {gradient('violet', ('#e1deff', '#a980ff', '#5038b6'))}
        <filter id="blur" x="-.4" y="-.6" width="1.8" height="2.2">
          <feGaussianBlur stdDeviation="7"/>
        </filter>
      </defs>
      {content}
    </svg>'''.encode()


def shadow(x, y, rx, ry):
    return (f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="#101128"'
            ' opacity=".48" filter="url(#blur)"/>')


def sparkle(x, y, size, color):
    k = size * .29
    return path(f'M{x} {y-size} l{k} {size-k} {size-k} {k} -{size-k} {k} -{k} {size-k}'
                f' -{k} -{size-k} -{size-k} -{k} {size-k} -{k}Z', color)


def bird():
    sky = (path('M0 64 Q19 50 40 56 Q52 31 85 44 Q114 41 125 64Z', '#d2f3dd')
           + path('M159 109 Q170 89 190 96 Q213 73 233 97 Q241 90 256 99 V109Z', '#bdeacb')
           + path('M0 206 Q35 172 64 196 Q108 163 161 207 Q210 161 256 191 V256 H0Z', '#418f86')
           + path('M0 221 Q48 201 78 219 Q139 201 200 227 Q228 217 256 228 V256 H0Z', '#256976'))
    wing = 'M140 145 C107 154 79 142 59 119 C44 102 37 81 39 61 C55 75 78 75 96 84 C123 97 136 120 140 145Z'
    body = 'M87 176 C102 169 105 145 121 124 C139 104 154 89 182 96 C205 101 216 122 210 145 C200 181 157 199 115 189 L49 201 79 178 41 178Z'
    art = (sky + shadow(148, 205, 59, 10)
           + path(body, '#104858', '#134e59', 6)
           + path(body, paint('mint'))
           + path('M114 177 C140 151 170 150 202 153 C182 181 155 193 114 184Z', '#f9f2c8')
           + path('M175 98 C191 98 210 112 211 135 C194 126 186 122 169 132Z', '#73d9a8')
           + path('M206 117 Q224 119 237 128 L211 139Z', '#ffbb52')
           + stroke('M212 135 229 128', '#b2652c', 2)
           + disk(193, 120, 10, '#0f3445') + disk(196, 117, 3.2, '#fffce9')
           + path(wing, '#145d69', '#176e76', 5) + path(wing, '#3dad9f')
           + path('M43 69 C82 92 116 93 132 131 C95 114 61 114 43 69Z', '#9ff3c4')
           + stroke('M56 96 Q78 121 115 135', '#298e90', 5)
           + path('M166 151 Q187 158 204 148 L198 159 Q185 171 157 163 L125 184 92 195 99 180 134 165Z',
                  '#ec635b')
           + stroke('M167 151 Q190 158 202 149', '#ffa17f', 4)
           + stroke('M31 143 H50 M22 158 H60', '#d6f8ed', 4))
    glyph = path(body, WHITE) + path(wing, WHITE) + path('M203 118 232 128 206 138Z', WHITE)
    return art, glyph


def bubble(x, y, size, color):
    return (disk(x, y, size + 2, '#252b69') + disk(x, y, size, paint(color))
            + disk(x - size * .31, y - size * .36, max(3, size * .14), '#f8ffff'))


def bubbles():
    art = (stroke('M29 211 Q53 176 95 158 M24 226 Q50 196 89 183', '#71e6ff', 5)
           + bubble(75, 58, 38, 'rose') + bubble(166, 54, 46, 'aqua')
           + bubble(210, 115, 33, 'rose') + bubble(87, 181, 47, 'amber')
           + path('M129 91 147 106 159 84 167 111 195 109 180 132 199 146 169 151'
                  ' 170 176 152 160 131 178 130 153 107 141 130 127Z', '#ffc34c')
           + sparkle(151, 133, 34, '#fff8c7')
           + group(sparkle(0, 0, 19, '#f694fc'), 'translate(206 183) rotate(24)')
           + sparkle(112, 99, 14, '#fff0fe') + disk(130, 194, 5, '#ffc7ef')
           + disk(181, 170, 5, '#ffe193') + disk(50, 106, 5, '#8aeeff'))
    glyph = disk(79, 74, 32, WHITE) + disk(165, 68, 34, WHITE) + disk(97, 171, 40, WHITE)
    glyph += sparkle(172, 142, 29, WHITE)
    return art, glyph


def courier(author):
    sky = '#ffd3a1' if author else '#a7e7ec'
    paint_jacket = '#fa9773' if author else '#f7a640'
    skyline = (
        path('M0 112 25 103 V78 L69 81 65 124 90 125 93 98 115 96 114 146 H0Z', '#6b6697')
        + path('M180 143 185 106 202 104 207 73 253 66 256 150Z', '#82628c')
        + path('M0 132 54 121 53 153 82 150 77 163 H0Z', '#414d78')
        + path('M192 153 224 118 256 105 V160Z', '#54466e')
    )
    art = (disk(172, 68, 49, sky) + skyline
           + path('M105 150 H153 L256 222 V256 H0 V226Z', '#292d53')
           + stroke('M109 157 12 231 M151 157 246 230', '#68eddd', 4)
           + stroke('M116 174 103 196 M147 174 160 197 M88 224 73 249', '#9eaac7', 5)
           + shadow(123, 221, 78, 13)
           + path('M124 145 152 142 167 170 189 196 172 211 143 188 130 165 118 199'
                  ' 94 225 72 211 92 185 99 149Z', '#25294e', '#151e38', 4)
           + path('M123 150 143 150 147 172 136 175 122 193 103 193Z', '#494c7c')
           + path('M175 193 190 190 204 205 202 216 172 216 166 206Z', '#ffe5ae', '#25274d', 4)
           + path('M84 206 98 216 90 232 57 231 54 223 73 215Z', '#ffe6ad', '#25274d', 4)
           + path('M106 100 149 95 174 111 178 138 161 147 153 127 151 154 123 172 90 156'
                  ' 90 131 74 144 59 135 74 108Z', paint_jacket, '#8c4c58', 5)
           + path('M91 125 104 121 104 151 123 160 123 169 90 155Z', '#be5c53')
           + path('M149 111 164 112 172 135 159 141 150 127Z', '#ffd283')
           + path('M67 128 76 139 66 150 52 146 51 139Z', '#efab7d')
           + path('M160 136 176 130 184 140 177 151 161 149Z', '#fbb48a')
           + path('M104 108 158 143 152 153 95 118Z', '#452e64')
           + path('M113 136 146 130 160 144 156 164 126 175 112 165Z', paint('violet'), '#432f6e', 4)
           + stroke('M122 148 147 139', '#f5cbef', 3)
           + path('M102 57 145 52 161 72 166 83 152 87 152 98 131 111 102 99Z',
                  '#e49d73', '#69455d', 4)
           + path('M110 65 146 58 154 72 160 83 147 84 145 97 130 104 108 97Z', '#ffcf9c')
           + disk(148, 77, 3.7, '#32273b') + stroke('M138 93 145 92', '#a45953', 3)
           + path('M94 61 103 36 137 32 155 43 158 60 178 62 174 71 145 76 94 70Z',
                  '#168681', '#1d5866', 4)
           + path('M97 60 106 40 138 36 151 45 153 57 137 62Z', '#64dbc5')
           + path('M140 65 161 59 176 62 171 69 145 73Z', '#b5f6d5')
           + stroke('M30 170 H57 M17 182 H42', '#aae7f2', 4))
    glyph = (path('M91 103 113 84 150 92 163 114 183 122 181 141 151 134 139 118 139 151'
                  ' 174 179 158 195 123 169 103 197 79 212 66 196 91 171 105 142 100 121 67 142 54 125Z', WHITE)
             + path('M93 57 108 38 139 37 151 50 178 56 174 69 151 71 143 87 112 87 97 74Z', WHITE))
    return art, glyph


def virtual_pet(author):
    device = pet_device(author)
    ink = '#4d6243'
    pixels = ('..xx...xx..', '.xxxx.xxxx.', '.xxxxxxxxx.', 'xxxxxxxxxxx', 'xxoxxxxoxxx',
              'xxxxxxxxxxx', 'xxxxoooxxxx', '.xxxxxxxxx.', '..xx...xx..')
    for y, row in enumerate(pixels):
        for x, pixel in enumerate(row):
            if pixel == 'x':
                left, top = 84 + 8 * x, 78 + 8 * y
                device.rect((left, top, left + 8, top + 8), ink)
    payload = io.BytesIO()
    device.image.save(payload, format='PNG')
    embedded = base64.b64encode(payload.getvalue()).decode('ascii')
    art = (shadow(126, 212, 90, 22)
           + '<path d="M-14 208 Q87 148 136 79 Q175 25 260 -5" fill="none" stroke="#fff"'
             ' stroke-width="30" opacity=".19"/>'
           + sparkle(214, 76, 19, '#ffe9d0') + sparkle(48, 172, 13, '#d8fff2')
           + group(f'<image x="8" y="4" width="240" height="240" xlink:href="data:image/png;base64,{embedded}"/>',
                   'rotate(-12 126 130)'))
    glyph = cutout('M128 46 C175 46 206 92 206 149 C206 192 179 214 128 214'
                   ' C77 214 50 192 50 149 C50 92 81 46 128 46Z'
                   ' M89 90 H167 Q177 90 177 100 V143 Q177 153 167 153 H89 Q79 153 79 143 V100 Q79 90 89 90Z'
                   ' M105 182 a7 7 0 1 0 -14 0 a7 7 0 1 0 14 0Z'
                   ' M135 182 a7 7 0 1 0 -14 0 a7 7 0 1 0 14 0Z'
                   ' M165 182 a7 7 0 1 0 -14 0 a7 7 0 1 0 14 0Z')
    return art, glyph


def battleship():
    hull = 'M44 70 127 83 205 124 217 161 178 202 134 205 63 150 35 100Z'
    art = (''.join(stroke(f'M{n} 0 V256 M0 {n} H256', '#3d7093', 2) for n in range(24, 256, 36))
           + stroke('M37 101 Q20 126 65 171 M61 171 Q111 219 153 222 M224 136 Q248 162 215 204',
                    '#5caec2', 4)
           + stroke('M24 144 Q56 189 117 213 M227 174 Q220 201 192 218', '#a5e8e4', 5)
           + shadow(158, 177, 82, 27)
           + path(hull, '#183a56', '#102f50', 5)
           + path('M44 70 121 78 197 120 211 152 171 186 133 185 62 131 35 92Z', paint('metal'))
           + path('M45 79 119 86 188 128 198 151 166 174 136 174 72 125 44 92Z', '#5b8da2')
           + path('M65 89 124 98 182 138 187 150 163 166 138 167 77 121Z', '#78a6b0')
           + stroke('M37 94 64 134 134 187 170 187 210 155', '#d2eff0', 3)
           + path('M75 91 116 76 155 104 156 126 126 143 83 118Z', '#3e5b72')
           + path('M75 91 116 69 156 96 126 119Z', paint('metal'))
           + path('M87 76 115 62 141 80 114 96Z', '#dce7dc')
           + path('M87 76 114 96 114 104 87 87Z', '#31546f')
           + stroke('M117 66 116 38 M100 49 129 54', '#e3efe9', 4)
           + path('M132 137 157 126 177 142 176 154 149 167 132 153Z', '#3e6079')
           + path('M132 137 157 126 177 142 150 154Z', '#d8e6e2')
           + stroke('M158 142 187 163 M165 138 193 158', '#eef3df', 4)
           + stroke('M65 164 97 190 M193 190 204 179', '#e7fff3', 4))
    glyph = (path('M44 130 H211 L181 175 H79Z M85 103 H163 V136 H85Z M110 75 H133 V103 H110Z', WHITE)
             + stroke('M55 190 Q77 199 103 190 T148 190 T196 190', WHITE, 9))
    return art, glyph


KNIGHT = ('M69 176 C75 153 107 142 123 119 L114 106 90 121 Q75 141 55 130 L45 114 69 94'
          ' 95 63 99 40 122 54 Q164 48 185 83 C208 114 190 139 183 176Z')


def chess():
    art = (path('M0 175 256 134 V256 H0Z', '#245846')
           + path('M0 175 79 164 100 181 25 197Z M149 152 222 140 247 153 173 167Z'
                  ' M100 181 173 167 202 185 120 204Z M25 197 120 204 147 229 44 225Z'
                  ' M202 185 256 174 V204 L231 211Z M147 229 231 211 256 233 171 256Z', '#64906d')
           + shadow(129, 210, 93, 18)
           + rect(56, 187, 142, 30, '#70492d', 12) + rect(57, 178, 139, 30, paint('ivory'), 11)
           + path(KNIGHT, paint('ivory'), '#594c3e', 4)
           + path('M121 55 Q165 49 186 85 C208 120 185 150 184 175 H167 C168 145 182 119 172 96'
                  ' Q158 71 129 66Z', '#a56743')
           + stroke('M127 58 Q171 60 185 92', '#ffeac2', 5)
           + stroke('M68 115 82 109 104 85', '#fff1cb', 3)
           + disk(103, 87, 6, '#503429') + disk(103, 86, 2, '#fcdbab')
           + stroke('M74 185 H180', '#fff2d1', 4) + stroke('M68 203 H186', '#ac754e', 3))
    return art, path(KNIGHT, WHITE) + rect(56, 184, 142, 23, WHITE, 10)


def suit(ink):
    return path('M0 44 C-6 28 -40 13 -40 -9 C-40 -35 -11 -39 0 -21'
                ' C11 -39 40 -35 40 -9 C40 12 7 28 0 44Z', ink)


def card(x, y, angle, face, symbol):
    body = (rect(-48, -69, 100, 145, '#292338', 16) + rect(-50, -72, 100, 139, face, 14)
            + stroke('M-42 -54 V-59 Q-42 -65 -35 -65 H30', '#fff8ec', 2)
            + symbol)
    return group(body, f'translate({x} {y}) rotate({angle})')


def cards(kind):
    red = '#dd3252'
    back = (rect(-40, -59, 80, 113, '#a74657', 9)
            + path('M-37 23 30 -54 H39 V-31 L-36 51Z M-39 -25 -13 -57 H6 L-39 -7Z', '#ea8f85'))
    if kind == 'colorcards':
        burst = (disk(0, -2, 33, '#ffefc0') + path('M0 -29 25 -15 25 13 0 27 -25 13 -25 -15Z', '#e43e65')
                 + sparkle(0, -2, 23, '#fffacf'))
        art = (shadow(128, 187, 101, 34) + card(75, 127, -27, '#65dcb0', '')
               + card(169, 122, 22, '#ffc642', '') + card(128, 125, -7, '#e34b75', burst))
        glyph = (group(rect(-42, -60, 84, 120, WHITE, 12), 'translate(99 126) rotate(-23)')
                 + group(rect(-42, -60, 84, 120, WHITE, 12), 'translate(154 125) rotate(21)'))
    elif kind == 'durak':
        diamond = path('M0 -44 30 -2 0 40 -30 -2Z', red)
        art = (shadow(128, 187, 101, 29) + card(91, 123, -22, '#ffdfbb', back)
               + card(158, 132, 16, paint('ivory'), diamond + disk(-30, -52, 5, red)))
        glyph = cutout('M78 42 H180 Q191 42 191 53 V201 Q191 212 180 212 H78 Q67 212 67 201 V53 Q67 42 78 42Z'
                       ' M129 79 164 127 129 176 94 127Z')
    else:
        spade = path('M0 -40 C9 -24 40 -10 38 11 C37 31 11 34 3 19 Q7 35 17 41 H-17 Q-7 35 -3 19'
                     ' C-11 34 -37 31 -38 11 C-40 -10 -9 -24 0 -40Z', '#193b4a')
        art = (shadow(128, 184, 99, 30)
               + card(87, 124, -22, '#eaf6da', suit(red))
               + card(151, 132, 13, '#fff7df', spade + disk(-32, -53, 5, '#295650')))
        glyph = group(spade.replace('#193b4a', WHITE), 'translate(128 125) scale(2)')
    return art, glyph


def crosses():
    board = rect(31, 32, 194, 194, '#131737', 32) + rect(34, 29, 188, 185, '#2b305c', 28)
    board += stroke('M97 54 V187 M159 54 V187 M58 91 H197 M58 150 H197', '#6570a0', 5)
    x1, x2 = 'M67 59 85 78 M85 59 67 78', 'M174 165 194 188 M194 165 174 188'
    art = (shadow(130, 198, 97, 21) + group(board + stroke(x1, '#ffd57b', 9)
           + stroke(x2, '#ffd57b', 9) + stroke('M65 167 86 187 M86 167 65 187', '#ffd57b', 9)
           + cutout('M128 98 a23 23 0 1 0 0 46 a23 23 0 1 0 0 -46Z'
                    ' M128 106 a15 15 0 1 0 0 30 a15 15 0 1 0 0 -30Z').replace('white', '#a1f2de'),
           'rotate(-9 128 128)'))
    glyph = (stroke('M82 84 V174 M174 84 V174 M82 84 H174 M82 174 H174', WHITE, 7)
             + stroke('M46 46 69 69 M69 46 46 69 M186 186 211 211 M211 186 186 211', WHITE, 9)
             + cutout('M128 99 a29 29 0 1 0 0 58 a29 29 0 1 0 0 -58Z'
                      ' M128 109 a19 19 0 1 0 0 38 a19 19 0 1 0 0 -38Z'))
    return art, glyph


def four():
    board = rect(34, 49, 187, 169, '#133279', 27) + rect(32, 40, 190, 166, paint('aqua'), 26)
    holes = ((x, y) for y in (71, 105, 139, 173) for x in (61, 94, 127, 160, 193))
    for x, y in holes:
        board += disk(x, y, 14, '#1d4e98')
    for x, y in ((61, 173), (94, 139), (127, 105), (160, 71)):
        board += disk(x, y, 13, paint('amber')) + disk(x - 4, y - 4, 3.3, '#fff4bd')
    for x, y in ((94, 173), (127, 139), (127, 173), (160, 173), (193, 139)):
        board += disk(x, y, 13, paint('rose'))
    art = shadow(128, 215, 83, 16) + group(board, 'rotate(8 128 128)')
    glyph = ''.join(disk(x, y, 17, WHITE) for x, y in ((64, 183), (107, 146), (149, 109), (191, 72)))
    glyph += ''.join(disk(x, y, 9, WHITE) for x, y in ((107, 184), (149, 184), (149, 146), (191, 184)))
    return art, glyph


def block(x, y, size, color):
    return (rect(x, y + 4, size, size, '#231d4b', 8) + rect(x, y, size, size, paint(color), 8)
            + stroke(f'M{x+5} {y+size-9} V{y+8} Q{x+5} {y+4} {x+12} {y+4} H{x+size-10}', '#ffffff70', 2))


def blocks(falling):
    color = 'violet' if falling else 'aqua'
    cells = ((72, 85), (126, 85), (180, 85), (126, 139)) if falling else ((37, 100), (91, 100), (37, 154), (91, 154))
    shape = ''.join(block(x, y, 50, color) for x, y in cells)
    parts = (block(45, 193, 48, 'amber') + block(98, 193, 48, 'amber') if falling
             else block(148, 145, 50, 'rose') + block(202, 145, 50, 'rose') + block(202, 91, 50, 'rose'))
    arena = (''.join(stroke(f'M{n} 7 V256', '#ffffff18', 2) for n in (42, 96, 150, 204, 258))
             + ''.join(stroke(f'M14 {n} H256', '#ffffff18', 2) for n in (34, 88, 142, 196, 250)))
    art = arena + shadow(131, 190, 102, 43) + group(shape + parts, 'translate(-8 0) rotate(-11 128 128)')
    glyph = ''.join(rect(x, y, 46, 46, WHITE, 6) for x, y in (
        ((56, 80), (105, 80), (154, 80), (105, 129)) if falling
        else ((56, 80), (105, 80), (56, 129), (105, 129), (154, 129))))
    return art, glyph


def snake():
    curl = 'M55 168 C56 207 123 221 162 193 C198 166 176 123 140 133 C111 141 70 153 65 115 Q63 88 104 78'
    head = 'M86 78 C96 45 133 39 158 58 C173 66 184 82 173 97 C166 110 147 117 124 109 Q92 112 86 78Z'
    art = (shadow(125, 201, 88, 17) + stroke(curl, '#1c695d', 37) + stroke(curl, '#91dc60', 30)
           + stroke('M52 167 Q66 200 116 200 Q155 200 166 176', '#d3ef87', 5)
           + path(head, paint('mint'), '#216f67', 4) + disk(139, 70, 10, '#fbf7c6')
           + disk(142, 70, 4.5, '#225050') + disk(166, 84, 2.8, '#225050')
           + stroke('M175 95 191 101 201 97 M191 101 197 105', '#eb746e', 4)
           + bubble(209, 147, 23, 'rose') + stroke('M209 126 Q212 116 224 113', '#98e5a5', 5))
    return art, stroke(curl, WHITE, 25) + path(head, WHITE)


def mines():
    mine = ''.join(group(rect(121, 34, 14, 33, '#282944', 4)
                         + rect(119, 31, 18, 12, '#52536e', 3), f'rotate({a} 128 128)') for a in range(0, 360, 45))
    art = (stroke('M0 92 H256 M0 171 H256 M86 5 V251 M168 5 V251', '#ffa87e', 5)
           + shadow(128, 182, 82, 36) + mine
           + disk(128, 128, 67, '#202941') + disk(127, 122, 62, '#414861')
           + path('M74 110 Q99 69 139 73 Q168 77 178 95 C144 85 102 97 79 128Z', '#788099')
           + disk(128, 124, 26, '#261f3e') + disk(128, 122, 18, paint('rose'))
           + disk(122, 116, 5, '#fed6cd'))
    glyph = disk(128, 128, 53, WHITE) + ''.join(group(rect(122, 40, 12, 42, WHITE, 4),
            f'rotate({a} 128 128)') for a in range(0, 360, 45))
    return art, glyph


DIGITS = {
    '0': 'M5 0 Q0 0 0 7 V19 Q0 26 5 26 H12 Q17 26 17 19 V7 Q17 0 12 0Z',
    '2': 'M0 6 Q0 0 8 0 H10 Q17 0 17 6 Q17 10 12 14 L0 26 H17',
    '4': 'M13 0 0 16 H17 M13 0 V26',
    '8': 'M5 0 H12 Q17 0 17 6 Q17 13 10 13 H7 Q0 13 0 6 Q0 0 5 0Z'
         ' M7 13 H10 Q18 13 18 20 Q18 26 11 26 H6 Q-1 26 -1 20 Q-1 13 7 13Z',
}


def digits(value, x, y, scale, ink):
    word = ''.join(group(stroke(DIGITS[d], ink, 3.3), f'translate({i*24} 0)') for i, d in enumerate(value))
    return group(word, f'translate({x} {y}) scale({scale})')


def merge():
    art = (shadow(130, 185, 90, 33) + group(block(28, 32, 76, 'rose') + digits('2', 58, 52, 1.33, '#431837'),
           'rotate(-14 64 70)') + group(block(151, 140, 72, 'amber') + digits('8', 174, 158, 1.3, '#84352a'),
           'rotate(14 198 173)')
           + rect(24, 88, 207, 89, '#a45334', 22) + rect(24, 81, 207, 87, paint('ivory'), 22)
           + stroke('M40 97 Q44 90 53 90 H209', '#fff9e3', 3) + digits('2048', 49, 103, 1.8, '#784229'))
    return art, digits('2048', 44, 104, 1.9, WHITE)


def sudoku():
    board = rect(35, 40, 187, 188, '#9c6154', 19) + rect(35, 34, 187, 188, '#fff4db', 19)
    board += rect(102, 102, 52, 52, '#ffca9f', 5)
    for n in (97, 159):
        board += stroke(f'M{n} 46 V210 M48 {n} H209', '#ca9b87', 5)
    board += digits('2', 57, 53, 1.3, '#804c5d') + digits('4', 174, 53, 1.3, '#804c5d')
    board += digits('8', 117, 111, 1.25, '#a84557') + digits('4', 57, 175, 1.2, '#804c5d')
    glyph = (stroke('M54 54 H202 V202 H54Z M103 55 V201 M152 55 V201 M55 103 H201 M55 152 H201', WHITE, 7)
             + disk(128, 128, 12, WHITE))
    return shadow(130, 201, 91, 23) + group(board, 'rotate(-7 128 128)'), glyph


def dino():
    dinosaur = ('M33 147 56 157 79 153 103 126 116 118 V70 L131 55 H207 L222 72 V105 H177'
                ' V122 H196 V132 H177 L150 124 153 177 137 179 V204 H117 V181 L98 178 V194'
                ' H79 V169 L56 167Z')
    art = (disk(169, 91, 57, '#ffdf8c')
           + path('M0 170 50 152 80 177 100 168 160 190 256 161 V256 H0Z', '#cb7075')
           + path('M0 206 Q81 183 128 215 Q180 185 256 210 V256 H0Z', '#895366')
           + shadow(133, 205, 88, 13)
           + path(dinosaur, '#23344b', '#1c2b43', 6) + path(dinosaur, '#355565')
           + path('M116 71 132 55 H205 L220 72 205 74 150 71 132 82 132 113 113 139'
                  ' 94 157 80 154 104 123 116 116Z', '#76b4a2')
           + rect(146, 76, 12, 12, '#fdf1ae', 1)
           + stroke('M44 217 H94 M148 217 H206 M59 233 H81', '#f3aa8b', 5))
    return art, path(dinosaur, WHITE)


def clock():
    rim = disk(128, 133, 94, '#141e38') + disk(128, 126, 93, paint('metal'))
    dial = disk(128, 126, 84, '#f5f4e9')
    for i in range(12):
        dial += group(rect(125, 52, 6, 12 if i % 3 == 0 else 8, '#4d5e75', 3), f'rotate({i*30} 128 126)')
    dial += stroke('M128 77 V126 L165 144', '#1d3455', 10)
    dial += stroke('M106 159 148 88', '#f16766', 4) + disk(128, 126, 6, '#ee625f')
    glyph = cutout('M128 40 a88 88 0 1 0 0 176 a88 88 0 1 0 0 -176Z'
                   ' M128 52 a76 76 0 1 0 0 152 a76 76 0 1 0 0 -152Z')
    return shadow(128, 197, 90, 21) + rim + dial, glyph + stroke('M128 77 V126 L165 148', WHITE, 11)


def ideas():
    bulb = ('M128 42 C87 42 65 64 65 98 C65 126 82 137 91 149 Q99 162 99 174 H157'
            ' Q157 162 165 149 C174 137 191 126 191 98 C191 64 169 42 128 42Z')
    art = (shadow(128, 207, 71, 16) + stroke('M43 100 H23 M214 100 H235 M49 53 34 42 M208 54 223 42 M128 31 V16',
           '#ffe088', 6) + rect(106, 191, 44, 25, '#9651a9', 12)
           + rect(98, 161, 60, 42, '#633c8d', 12) + stroke('M104 173 H151 M104 185 H151', '#b68bc5', 5)
           + path(bulb, paint('amber'), '#f7ab5f', 3)
           + stroke('M116 154 112 119 99 102 111 94 128 106 146 94 157 102 144 119 140 154', '#fff0be', 5)
           + path('M82 84 Q89 59 121 54 Q125 56 121 64 Q99 70 90 91Z', '#fffad6'))
    glyph = path(bulb, WHITE) + rect(101, 183, 54, 12, WHITE, 6) + rect(111, 203, 34, 11, WHITE, 5)
    return art, glyph


def editor():
    phone = (rect(67, 25, 117, 208, '#231e57', 24) + rect(62, 20, 118, 207, paint('violet'), 23)
             + rect(69, 26, 105, 194, '#201d41', 18)
             + rect(75, 34, 93, 174, '#21618b', 14)
             + path('M75 166 168 78 V167 L124 208 H89 Q75 208 75 194Z', '#398aaa')
             + path('M75 157 168 71 V89 L75 185Z', '#a1eeec')
             + stroke('M90 39 H150', '#d0fff2', 3)
             + disk(120, 45, 5, '#252a51') + stroke('M102 202 H137', '#bfe3eb', 3))
    cube = (path('M0 -37 36 -20 36 23 0 42 -36 23 -36 -20Z', '#a9ffe0', '#163d60', 4)
            + path('M0 1 36 -20 V23 L0 42Z', '#3bb09e')
            + path('M0 1 -36 -20 V23 L0 42Z', '#75e2bc')
            + stroke('M-34 -20 0 0 35 -20 M0 0 V39', '#e4fff2', 3))
    art = (''.join(stroke(f'M{n} 24 V232 M24 {n} H232', '#7c79bb55', 1) for n in range(32, 234, 24))
           + stroke('M27 67 V42 H51 M205 42 H229 V67 M27 183 V209 H51 M205 209 H229 V183', '#9a97e8', 5)
           + shadow(124, 197, 76, 30) + group(phone, 'rotate(-19 122 128) translate(-4 0)')
           + group(cube, 'translate(162 158)'))
    glyph = (cutout('M66 31 H149 Q166 31 166 49 V205 Q166 222 149 222 H66 Q49 222 49 205 V49 Q49 31 66 31Z'
                    ' M69 44 H146 Q153 44 153 51 V201 Q153 208 146 208 H69 Q62 208 62 201 V51 Q62 44 69 44Z')
             + stroke('M165 100 202 120 V163 L165 184 128 163 V120Z M128 120 165 140 202 120 M165 140 V184',
                      WHITE, 8))
    return art, glyph


def icons(author):
    if author:
        return {
            'courier': ('#a96a9b', '#382a59', courier(True)),
            'pocketpet': ('#995db5', '#403250', virtual_pet(True)),
        }
    return {
        'bird': ('#78cbc8', '#1e525e', bird()),
        'courier': ('#569aaa', '#32285a', courier(False)),
        'orb_burst': ('#7153be', '#292c7d', bubbles()),
        'pocketpet': ('#5ab5a5', '#294a74', virtual_pet(False)),
        'battleship': ('#245785', '#102b4d', battleship()),
        'chess': ('#3f7b66', '#123e3d', chess()),
        'tictactoe': ('#665eba', '#302454', crosses()),
        'four': ('#76bde9', '#1d4e96', four()),
        'colorcards': ('#8655b4', '#492063', cards('colorcards')),
        'solitaire': ('#3ba484', '#18594f', cards('solitaire')),
        'durak': ('#f1906c', '#883d51', cards('durak')),
        'blockblast': ('#5656ba', '#25204c', blocks(False)),
        'tetris': ('#343674', '#202243', blocks(True)),
        'snake': ('#4aab86', '#1d6259', snake()),
        'mines': ('#e88669', '#964962', mines()),
        '2048': ('#ffbe68', '#dc684b', merge()),
        'sudoku': ('#e7aa85', '#9e6189', sudoku()),
        'dino': ('#faa37b', '#8e536d', dino()),
        'clock': ('#3979bf', '#253255', clock()),
        'ideas': ('#7556a2', '#4a2b73', ideas()),
        'editor3d': ('#4d4a9d', '#1b234c', editor()),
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
