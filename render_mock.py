"""Renders design mocks of the app screens with the real palette, fonts and measurements.

This is a drawing of the layout the Java builds, not a screenshot: there is no phone or emulator
here. The numbers below are copied from the same constants the app uses (dp values, colours).
"""
from PIL import Image, ImageDraw, ImageFont
import math

S = 2
W, H = 411, 892
INSET = 24
BG, SURF, RAISED, BORDER = 0x0A0A0A, 0x262626, 0x303030, 0x3A3A3A
ACC, ON_ACC, TEXT, DIM = 0xFFC400, 0x141005, 0xE2E2E2, 0x9A9A9A
FONT_DIR = 'assets/fonts/'
FACES = {'Inter': 'Inter.ttf', 'Poppins': 'Poppins-Regular.ttf', 'Rubik': 'Rubik.ttf',
         'Space Grotesk': 'SpaceGrotesk.ttf', 'Cairo': 'cairo.ttf',
         'IBM Plex Sans Arabic': 'IBMPlexSansArabic-Regular.ttf'}


def px(v):
    return int(round(v * S))


def rgb(c):
    return ((c >> 16) & 255, (c >> 8) & 255, c & 255)


def ui(size):
    return ImageFont.truetype(FONT_DIR + 'Inter.ttf', px(size))


def face(name, size):
    return ImageFont.truetype(FONT_DIR + FACES.get(name, 'Inter.ttf'), px(size))


def canvas(h=None):
    img = Image.new('RGB', (px(W), px(h or H)), rgb(BG))
    return img, ImageDraw.Draw(img)


def rr(d, box, radius, fill=None, outline=None, width=1):
    d.rounded_rectangle([px(box[0]), px(box[1]), px(box[2]), px(box[3])], radius=px(radius),
                        fill=rgb(fill) if fill is not None else None,
                        outline=rgb(outline) if outline is not None else None, width=max(1, px(width)))


def label(d, x, y, s, size, color, anchor='la', bold=0, font=None):
    d.text((px(x), px(y)), s, font=font or ui(size), fill=rgb(color), anchor=anchor,
           stroke_width=bold, stroke_fill=rgb(color))


def chevron(d, cx, cy, size, direction, color, thickness=2.0):
    h = size / 2.0
    if direction == 'left':
        pts = [(cx + h / 2, cy - h), (cx - h / 2, cy), (cx + h / 2, cy + h)]
    elif direction == 'right':
        pts = [(cx - h / 2, cy - h), (cx + h / 2, cy), (cx - h / 2, cy + h)]
    elif direction == 'up':
        pts = [(cx - h, cy + h / 2), (cx, cy - h / 2), (cx + h, cy + h / 2)]
    else:
        pts = [(cx - h, cy - h / 2), (cx, cy + h / 2), (cx + h, cy - h / 2)]
    d.line([(px(x), px(y)) for x, y in pts], fill=rgb(color), width=px(thickness), joint='curve')


def dpad_arrow(d, cx, cy, direction, half, depth, color, thickness):
    if direction == 'up':
        pts = [(cx - half, cy + depth), (cx, cy - depth), (cx + half, cy + depth)]
    elif direction == 'down':
        pts = [(cx - half, cy - depth), (cx, cy + depth), (cx + half, cy - depth)]
    elif direction == 'left':
        pts = [(cx + depth, cy - half), (cx - depth, cy), (cx + depth, cy + half)]
    else:
        pts = [(cx - depth, cy - half), (cx + depth, cy), (cx - depth, cy + half)]
    d.line([(px(x), px(y)) for x, y in pts], fill=rgb(color), width=px(thickness), joint='curve')


def gear_icon(img, cx, cy, size):
    icon = Image.open('/tmp/gear_dim.png').convert('RGBA').resize((px(size), px(size)), Image.LANCZOS)
    img.paste(icon, (px(cx - size / 2), px(cy - size / 2)), icon)


def gear(d, cx, cy, r, color, thickness):
    d.ellipse([px(cx - r * 0.62), px(cy - r * 0.62), px(cx + r * 0.62), px(cy + r * 0.62)],
              outline=rgb(color), width=px(thickness))
    for i in range(8):
        a = math.radians(i * 45)
        d.line([px(cx + r * 0.66 * math.cos(a)), px(cy + r * 0.66 * math.sin(a)),
                px(cx + r * math.cos(a)), px(cy + r * math.sin(a))], fill=rgb(color), width=px(thickness))


def icon_button(d, x, y, size, fill, outline, glyph, glyph_color, glyph_size=None):
    rr(d, (x, y, x + size, y + size), size / 2, fill, outline, 1.4)
    chevron(d, x + size / 2, y + size / 2, glyph_size or size * 0.42, glyph, glyph_color)


# ---------------------------------------------------------------- settings screen
def toggle(d, x1, ry, on, row=54):
    """The switch exactly as SwitchView draws it: 52x30, accent when on, bordered when off."""
    tw, th = 52, 30
    tx, ty = x1 - 16 - tw, ry + (row - th) / 2
    rr(d, (tx, ty, tx + tw, ty + th), 15, ACC if on else RAISED, None if on else BORDER, 1.4)
    if on:
        d.ellipse([px(tx + tw - 27), px(ty + 3), px(tx + tw - 3), px(ty + 27)], fill=rgb(ON_ACC))
    else:
        d.ellipse([px(tx + 3), px(ty + 3), px(tx + 27), px(ty + 27)], fill=rgb(DIM))


def settings():
    """The whole settings screen as one tall scroll: five cards, shipped values."""
    TALL = 1450
    img, d = canvas(TALL)
    rr(d, (24, 8, 68, 52), 22, SURF, BORDER, 1.4)
    chevron(d, 46, 30, 16, 'left', TEXT, 2)
    label(d, W / 2, 30, 'Settings', 20, TEXT, 'mm', bold=1)

    def header(y, text):
        label(d, 26, y + 16, text.upper(), 11, DIM, bold=1)
        return y + 16 + 16 + 8

    def toggle_row(ry, name, on):
        label(d, x0 + 18, ry + ROW / 2, name, 15, TEXT, 'lm')
        toggle(d, x1, ry, on)

    def value_row(ry, name, value):
        label(d, x0 + 18, ry + ROW / 2, name, 15, TEXT, 'lm')
        label(d, x1 - 34, ry + ROW / 2, value, 13, DIM, 'rm')
        chevron(d, x1 - 22, ry + ROW / 2, 12, 'right', DIM, 1.6)

    def divider(ry):
        d.line([px(x0 + 18), px(ry + ROW), px(x1), px(ry + ROW)], fill=rgb(BORDER), width=px(1))

    x0, x1 = INSET, W - INSET
    ROW = 54
    y = header(58, 'Appearance')
    card_h = 5 * ROW + 5 + (3 * 46 + 2 * 8 + 16)
    rr(d, (x0, y, x1, y + card_h), 18, SURF, BORDER, 1.4)

    # theme row: dark / light
    ry = y
    label(d, x0 + 18, ry + ROW / 2, 'Theme', 15, TEXT, 'lm')
    for i, (name, sel) in enumerate([('Dark', True), ('Light', False)]):
        cw = 68
        cx = x1 - 16 - (2 * cw + 2 * 8) + i * (cw + 8)
        rr(d, (cx, ry + 10, cx + cw, ry + 44), 13, ACC if sel else RAISED,
           None if sel else BORDER, 1.4)
        label(d, cx + cw / 2, ry + 27, name, 13, ON_ACC if sel else TEXT, 'mm', bold=1)
    divider(ry)

    # accent row
    ry += ROW + 1
    label(d, x0 + 18, ry + ROW / 2, 'Accent', 15, TEXT, 'lm')
    accents = [0xFFC400, 0x4ADE80, 0xFF6B6B]
    disc = 32
    gap = 8
    count = len(accents) + 1
    total = count * disc + (count - 1) * gap
    ax = (x1 - 16) - total
    for i, color in enumerate(accents + [None]):
        x = ax + i * (disc + gap)
        cy = ry + (ROW - disc) / 2
        selected = i == 0
        if color is None:
            d.ellipse([px(x), px(cy), px(x + disc), px(cy + disc)], fill=rgb(RAISED),
                      outline=rgb(BORDER), width=px(1.6))
            # droplet: the "pick any colour" mark
            d.polygon([(px(x + disc / 2), px(cy + 7)), (px(x + disc / 2 - 6), px(cy + 17)),
                       (px(x + disc / 2 + 6), px(cy + 17))], fill=rgb(TEXT))
            d.ellipse([px(x + disc / 2 - 6), px(cy + 12), px(x + disc / 2 + 6), px(cy + 24)],
                      fill=rgb(TEXT))
            continue
        d.ellipse([px(x), px(cy), px(x + disc), px(cy + disc)], fill=rgb(color),
                  outline=rgb(TEXT if selected else BORDER), width=px(1.6))
        if selected:
            ink = (0x14, 0x10, 0x05) if (color >> 16 & 255) > 128 else (0xED, 0xED, 0xED)
            d.ellipse([px(x + 12), px(cy + 12), px(x + 22), px(cy + 22)], fill=ink)
    divider(ry)

    # font row + grid
    ry += ROW + 1
    label(d, x0 + 18, ry + ROW / 2, 'Font', 15, TEXT, 'lm')
    label(d, x1 - 16, ry + ROW / 2, 'Inter', 13, DIM, 'rm')

    ry += ROW
    fonts = ['Inter', 'Poppins', 'Rubik', 'Space Grotesk', 'Cairo', 'IBM Plex Sans Arabic']
    inner_x0, inner_x1 = x0 + 14, x1 - 14
    cw = (inner_x1 - inner_x0 - 16) / 2.0
    for row in range(3):
        for col in range(2):
            i = row * 2 + col
            cx = inner_x0 + 4 + col * (cw + 8)
            cy = ry + row * (46 + 8)
            sel = i == 0
            rr(d, (cx, cy, cx + cw, cy + 46), 13, ACC if sel else RAISED, None if sel else BORDER, 1.4)
            size = 13
            while size > 8:
                f = face(fonts[i], size)
                if d.textlength(fonts[i], font=f) <= px(cw) - px(14):
                    break
                size -= 0.5
            label(d, cx + cw / 2, cy + 23, fonts[i], size, ON_ACC if sel else TEXT, 'mm',
                  font=face(fonts[i], size))
    ry += 3 * 46 + 2 * 8 + 16
    divider(ry)

    # buttons per row
    label(d, x0 + 18, ry + ROW / 2, 'Buttons', 15, TEXT, 'lm')
    seg_w = 3 + 4 * 38 + 3
    sx = x1 - 16 - seg_w
    rr(d, (sx, ry + (ROW - 36) / 2, sx + seg_w, ry + (ROW - 36) / 2 + 36), 13, RAISED, BORDER, 1.4)
    for i, c in enumerate([3, 4, 5, 6]):
        cx = sx + 3 + i * 38 + 2
        sel = c == 3
        if sel:
            rr(d, (cx, ry + (ROW - 36) / 2 + 3, cx + 34, ry + (ROW - 36) / 2 + 33), 10, ACC)
        label(d, cx + 17, ry + ROW / 2, str(c), 13, ON_ACC if sel else DIM, 'mm', bold=1)
    ry += ROW + 1
    divider(ry)

    # button size
    label(d, x0 + 18, ry + ROW / 2, 'Button size', 15, TEXT, 'lm')
    seg_w2 = 3 + 3 * 38 + 3
    sx2 = x1 - 16 - seg_w2
    rr(d, (sx2, ry + (ROW - 36) / 2, sx2 + seg_w2, ry + (ROW - 36) / 2 + 36), 13, RAISED, BORDER, 1.4)
    for i, name in enumerate(['S', 'M', 'L']):
        cx = sx2 + 3 + i * 38 + 2
        sel = name == 'M'
        if sel:
            rr(d, (cx, ry + (ROW - 36) / 2 + 3, cx + 34, ry + (ROW - 36) / 2 + 33), 10, ACC)
        label(d, cx + 17, ry + ROW / 2, name, 13, ON_ACC if sel else DIM, 'mm', bold=1)

    # --- Keyboard and voice: defaults typeOnTv=true, keyboardAuto=true, voiceAuto=false
    y += card_h
    y = header(y, 'Keyboard and voice')
    rr(d, (x0, y, x1, y + 4 * ROW + 3), 18, SURF, BORDER, 1.4)
    toggle_row(y, 'Type on the TV', True)
    divider(y)
    toggle_row(y + ROW + 1, 'Open the keyboard automatically', True)
    divider(y + ROW + 1)
    toggle_row(y + 2 * (ROW + 1), 'Voice sends automatically', False)
    divider(y + 2 * (ROW + 1))
    value_row(y + 3 * (ROW + 1), 'Voice language', 'Phone language')

    # --- Power on: wakeOnLan=true, mac empty until pairing fills it, wakeOnLaunch=false
    y += 4 * ROW + 3
    y = header(y, 'Power on')
    rr(d, (x0, y, x1, y + 3 * ROW + 2), 18, SURF, BORDER, 1.4)
    toggle_row(y, 'Wake on LAN', True)
    divider(y)
    value_row(y + ROW + 1, 'TV MAC address', 'Not set')
    divider(y + ROW + 1)
    toggle_row(y + 2 * (ROW + 1), 'Wake when the app opens', False)

    y += 3 * ROW + 2
    y = header(y, 'Show on the remote')
    card2 = 4 * ROW + 3
    rr(d, (x0, y, x1, y + card2), 18, SURF, BORDER, 1.4)
    for i, name in enumerate(['Media row', 'Page dots', 'Channel pill', 'Volume pill']):
        ry = y + i * (ROW + 1)
        toggle_row(ry, name, True)
        if i < 3:
            divider(ry)

    y += card2
    y = header(y, 'TV')
    rr(d, (x0, y, x1, y + 2 * ROW + 1), 18, SURF, BORDER, 1.4)
    for i, name in enumerate(['Pair a TV', 'Diagnostics']):
        ry = y + i * (ROW + 1)
        label(d, x0 + 18, ry + ROW / 2, name, 15, TEXT, 'lm')
        chevron(d, x1 - 16 - 9, ry + ROW / 2, 12, 'right', DIM, 1.6)
        if i == 0:
            divider(ry)

    label(d, W / 2, y + 2 * ROW + 1 + 24, 'TV Remote 1.2.0', 11, DIM, 'mm')
    img.save('/downloads/tvremote/settings-render-1.2.0.png')


# ---------------------------------------------------------------- type sheet
def textsheet():
    """The Type to the TV sheet in its two states, drawn over the remote screen."""
    frame_w, frame_h, gap = W, H, 24
    img = Image.new('RGB', (px(frame_w * 2 + gap), px(frame_h)), rgb(BG))
    d = ImageDraw.Draw(img)

    def sheet(ox, ready, text):
        # dimmed screen behind the sheet
        d.rectangle([px(ox), 0, px(ox + frame_w), px(frame_h)], fill=rgb(0x050505))
        sheet_h = 286
        top = frame_h - sheet_h
        d.rounded_rectangle([px(ox), px(top), px(ox + frame_w), px(frame_h + 22)], radius=px(22),
                            fill=rgb(SURF))
        cx = ox + frame_w / 2
        rr(d, (cx - 18, top + 14, cx + 18, top + 18), 2, BORDER)
        label(d, ox + 20, top + 40, 'Type to the TV', 18, TEXT, 'lm', bold=1)
        # close button
        d.ellipse([px(ox + frame_w - 20 - 40), px(top + 20), px(ox + frame_w - 20),
                   px(top + 60)], fill=rgb(SURF))
        cxc, cyc = ox + frame_w - 40, top + 40
        d.line([px(cxc - 6), px(cyc - 6), px(cxc + 6), px(cyc + 6)], fill=rgb(DIM), width=px(1.8))
        d.line([px(cxc - 6), px(cyc + 6), px(cxc + 6), px(cyc - 6)], fill=rgb(DIM), width=px(1.8))
        # state line
        dot_color = 0x2FD35B if ready else 0xFFA726
        d.ellipse([px(ox + 20), px(top + 76), px(ox + 28), px(top + 84)], fill=rgb(dot_color))
        label(d, ox + 36, top + 80,
              'Text field on the TV is ready' if ready
              else 'No text field on the TV yet - open a search box there', 11, DIM, 'lm')
        # the field
        fy = top + 96
        rr(d, (ox + 20, fy, ox + frame_w - 20, fy + 48), 14, RAISED, BORDER, 1.4)
        if text:
            label(d, ox + 34, fy + 24, text, 15, TEXT, 'lm')
            caret = px(ox + 34) + d.textlength(text, font=ui(15)) + px(2)
            d.line([(caret, px(fy + 13)), (caret, px(fy + 35))], fill=rgb(ACC), width=px(1.6))
        else:
            label(d, ox + 34, fy + 24, 'Type here', 15, DIM, 'lm')
        # mic + send
        ay = fy + 62
        d.ellipse([px(ox + 20), px(ay), px(ox + 72), px(ay + 52)], fill=rgb(RAISED))
        # mic glyph
        d.rounded_rectangle([px(ox + 40), px(ay + 13), px(ox + 52), px(ay + 30)], radius=px(6),
                            fill=rgb(ACC))
        d.arc([px(ox + 34), px(ay + 22), px(ox + 58), px(ay + 38)], 0, 180, fill=rgb(ACC),
              width=px(1.8))
        d.line([px(ox + 46), px(ay + 38), px(ox + 46), px(ay + 42)], fill=rgb(ACC), width=px(1.8))
        send_x0, send_x1 = ox + 84, ox + frame_w - 20
        rr(d, (send_x0, ay + 4, send_x1, ay + 48), 22, ACC)
        label(d, (send_x0 + send_x1) / 2, ay + 26, 'Send to the TV', 14, ON_ACC, 'mm', bold=1)
        label(d, cx, ay + 52 + 12 + 6,
              "Dictation uses the phone's speech recognition; the words", 10, DIM, 'mm')
        label(d, cx, ay + 52 + 12 + 22, "land here before they are sent.", 10, DIM, 'mm')

    sheet(0, True, 'stranger things')
    sheet(frame_w + gap, False, '')
    img.save('/downloads/tvremote/typesheet-render-1.2.0.png')


# ---------------------------------------------------------------- remote screen
def remote(offline=False, status='Connected', dot=0x2FD35B, path='remote-render-1.1.4.png'):
    img, d = canvas()
    side, top, bottom = INSET, 14, 10

    # top bar, with the TV name as a control
    icon_button(d, side, top, 44, RAISED, BORDER, 'up', ACC, 14)
    label(d, W / 2 - 30, top + 22, 'TCL TV', 17, TEXT, 'lm', bold=1)
    chevron(d, W / 2 + 28, top + 22, 10, 'down', DIM, 2)
    d.ellipse([px(W / 2 + 42), px(top + 19), px(W / 2 + 50), px(top + 27)], fill=rgb(dot))
    gear_icon(img, W - side - 22, top + 22, 24)

    # media row: five buttons with their glyphs
    my = top + 56
    for i, name in enumerate(['prev', 'rew', 'play', 'ff', 'next']):
        bw = 48
        bx = W / 2 - (5 * bw + 4 * 12) / 2 + i * (bw + 12)
        fill = ACC if name == 'play' else SURF
        rr(d, (bx, my + 8, bx + bw, my + 8 + bw), bw / 2, fill, BORDER, 1.4)
        cx, cy = bx + bw / 2, my + 8 + bw / 2
        col = ON_ACC if name == 'play' else TEXT
        if name == 'play':
            d.polygon([(px(cx - 6), px(cy - 9)), (px(cx + 9), px(cy)), (px(cx - 6), px(cy + 9))], fill=rgb(col))
        elif name in ('prev', 'next'):
            dirn = -1 if name == 'prev' else 1
            d.polygon([(px(cx + dirn * 7), px(cy - 8)), (px(cx - dirn * 3), px(cy)), (px(cx + dirn * 7), px(cy + 8))], fill=rgb(col))
            d.rectangle([px(cx + dirn * 8 - 1), px(cy - 8), px(cx + dirn * 8 + 1), px(cy + 8)], fill=rgb(col))
        else:
            dirn = -1 if name == 'rew' else 1
            for k in range(2):
                ox = (k - 0.5) * 9 * dirn
                d.polygon([(px(cx + ox + 4 * dirn), px(cy - 7)), (px(cx + ox - 4 * dirn), px(cy)), (px(cx + ox + 4 * dirn), px(cy + 7))], fill=rgb(col))

    # pager / disc
    pager_top = my + 64
    pager_bottom = H - bottom - 200 - 22 - 40
    cx, cy = W / 2, (pager_top + pager_bottom) / 2
    r = 170
    d.ellipse([px(cx - r), px(cy - r), px(cx + r), px(cy + r)], fill=rgb(SURF), outline=rgb(ACC), width=px(2))
    # arrows: 19% of the disc across, centred between the OK button and the ring
    glyph = 340 * 0.114
    dist = (340 * 0.19 + 340 / 2) / 2
    dpad_arrow(d, cx, cy - dist, 'up', glyph / 2, glyph * 0.20, TEXT, glyph * 0.16)
    dpad_arrow(d, cx, cy + dist, 'down', glyph / 2, glyph * 0.20, TEXT, glyph * 0.16)
    dpad_arrow(d, cx - dist, cy, 'left', glyph / 2, glyph * 0.20, TEXT, glyph * 0.16)
    dpad_arrow(d, cx + dist, cy, 'right', glyph / 2, glyph * 0.20, TEXT, glyph * 0.16)
    ok_r = 340 * 0.19
    d.ellipse([px(cx - ok_r), px(cy - ok_r), px(cx + ok_r), px(cy + ok_r)], fill=rgb(ACC))
    label(d, cx, cy, 'OK', ok_r * 0.62, ON_ACC, 'mm', bold=1)

    # page dots + status
    dy = pager_bottom + 20
    for i in range(2):
        dx = W / 2 - 16 + i * 32
        d.ellipse([px(dx - 3.5), px(dy - 3.5), px(dx + 3.5), px(dy + 3.5)], fill=rgb(ACC if i == 0 else BORDER))
    label(d, W / 2, dy + 20, status, 12, DIM, 'mm')

    # bottom row: CH pill, six buttons, VOL pill
    by = H - bottom - 200
    pill_w, pill_h = 56, 172
    py = by + (200 - pill_h) / 2
    rr(d, (side, py, side + pill_w, py + pill_h), 26, SURF, BORDER, 1.4)
    chevron(d, side + pill_w / 2, py + pill_h * 0.25, 13, 'up', TEXT, 2.4)
    label(d, side + pill_w / 2, py + pill_h / 2, 'CH', 10, DIM, 'mm')
    chevron(d, side + pill_w / 2, py + pill_h * 0.75, 13, 'down', TEXT, 2.4)

    grid_left = side + pill_w + 10
    grid_right = W - side - pill_w - 10
    bw = 54
    for ri, names in enumerate([['home', 'menu', 'keyboard'], ['back', 'mic', 'mute']]):
        total = len(names) * bw + (len(names) - 1) * 8
        gx = (grid_left + grid_right) / 2 - total / 2
        gy = by + 200 / 2 - (2 * bw + 10) / 2 + ri * (bw + 10)
        for i, name in enumerate(names):
            bx = gx + i * (bw + 8)
            rr(d, (bx, gy, bx + bw, gy + bw), bw / 2, SURF, BORDER, 1.4)
            mx, myy = bx + bw / 2, gy + bw / 2
            if name == 'home':
                d.polygon([(px(mx), px(myy - 9)), (px(mx + 10), px(myy)), (px(mx - 10), px(myy))], fill=rgb(TEXT))
                d.rectangle([px(mx - 6), px(myy), px(mx + 6), px(myy + 9)], fill=rgb(TEXT))
            elif name == 'back':
                chevron(d, mx, myy, 16, 'left', TEXT, 2.2)
            elif name == 'mic':
                rr(d, (mx - 4, myy - 10, mx + 4, myy + 3), 4, TEXT, None)
                d.arc([px(mx - 8), px(myy - 4), px(mx + 8), px(myy + 12)], 0, 180, fill=rgb(TEXT), width=px(2))
            elif name == 'mute':
                d.polygon([(px(mx - 9), px(myy - 5)), (px(mx - 3), px(myy - 5)), (px(mx + 3), px(myy - 10)), (px(mx + 3), px(myy + 10)), (px(mx - 3), px(myy + 5)), (px(mx - 9), px(myy + 5))], fill=rgb(TEXT))
                d.line([(px(mx + 6), px(myy - 5)), (px(mx + 12), px(myy + 5))], fill=rgb(TEXT), width=px(2))
            elif name == 'keyboard':
                rr(d, (mx - 10, myy - 7, mx + 10, myy + 7), 3, None, TEXT, 1.8)
                for k in range(3):
                    d.point((px(mx - 6 + k * 6), px(myy - 2)), fill=rgb(TEXT))
            else:
                for k in range(3):
                    d.line([(px(mx - 8), px(myy - 6 + k * 6)), (px(mx + 8), px(myy - 6 + k * 6))], fill=rgb(TEXT), width=px(2))

    # volume pill with a liquid level
    vx = W - side - pill_w
    rr(d, (vx, py, vx + pill_w, py + pill_h), 26, SURF, BORDER, 1.4)
    from PIL import ImageChops
    inner = Image.new('L', (px(pill_w), px(pill_h)), 0)
    ImageDraw.Draw(inner).rounded_rectangle([0, 0, px(pill_w), px(pill_h)], radius=px(26), fill=255)
    mask = Image.new('L', (px(pill_w), px(pill_h)), 0)
    ImageDraw.Draw(mask).rectangle([0, px(pill_h * 0.3), px(pill_w), px(pill_h)], fill=255)
    liquid = Image.new('RGB', (px(pill_w), px(pill_h)), rgb(ACC))
    img.paste(liquid, (px(vx), px(py)), ImageChops.multiply(inner, mask))
    chevron(d, vx + pill_w / 2, py + pill_h * 0.25, 13, 'up', TEXT, 2.4)
    label(d, vx + pill_w / 2, py + pill_h / 2 - 8, 'VOL', 10, ON_ACC, 'mm', bold=1)
    label(d, vx + pill_w / 2, py + pill_h / 2 + 12, '70', 13, ON_ACC, 'mm', bold=1)
    chevron(d, vx + pill_w / 2, py + pill_h * 0.75, 13, 'down', TEXT, 2.4)

    if offline:
        bh = 22
        d.rectangle([0, 0, px(W), px(bh)], fill=rgb(0xD32F2F))
        label(d, W / 2, bh / 2, 'No internet connection. Check the TV is on the same Wi-Fi.',
              10, 0xFFFFFF, 'mm')

    img.save('/downloads/tvremote/' + path)


def remote_offline():
    remote(offline=True, status='Connecting...', dot=0xFFA726,
           path='remote-offline-render-1.1.6.png')


def pairing():
    img, d = canvas()
    side = INSET
    rr(d, (side, 16, side + 44, 60), 22, SURF, BORDER, 1.4)
    chevron(d, side + 22, 38, 16, 'left', TEXT, 2)
    label(d, side + 56, 38, 'Choose your TV', 20, TEXT, 'lm', bold=1)
    d.arc([px(W - side - 34), px(24), px(W - side - 10), px(48)], 40, 320, fill=rgb(ACC), width=px(2.2))
    d.polygon([(px(W - side - 26), px(22)), (px(W - side - 18), px(30)), (px(W - side - 30), px(30))], fill=rgb(ACC))

    label(d, side, 78, 'No TVs found on this Wi-Fi.', 12, DIM)

    top = 104
    card_h = 18 + 22 + 8 + 100 + 16 + 46 + 10 + 46 + 18
    rr(d, (side, top, W - side, top + card_h), 20, SURF, BORDER, 1.4)
    label(d, side + 18, top + 28, 'No TVs found', 16, TEXT, 'lm', bold=1)
    body = ['The app could not find a TV on this Wi-Fi.',
            'Check the TV is on, that the phone is on the',
            'same Wi-Fi, and that any VPN is off. The scan',
            'keeps running in the background, or you can go',
            'straight to the address.']
    for i, line in enumerate(body):
        label(d, side + 18, top + 52 + i * 20, line, 13, DIM)

    by = top + 18 + 22 + 8 + len(body) * 20 + 16
    rr(d, (side + 18, by, W - side - 18, by + 46), 23, ACC)
    label(d, W / 2, by + 23, 'Scan again', 14, ON_ACC, 'mm', bold=1)
    by += 56
    rr(d, (side + 18, by, W - side - 18, by + 46), 23, RAISED, BORDER, 1.4)
    label(d, W / 2, by + 23, "Enter the TV's IP address", 14, TEXT, 'mm', bold=1)

    label(d, W / 2, by + 80, "Type the TV's IP address instead", 13, ACC, 'mm')
    img.save('/downloads/tvremote/pairing-render-1.1.5.png')


def compare():
    left = Image.open('/downloads/tvremote/remote-render-1.1.4.png').convert('RGB')
    right = Image.open('/downloads/tvremote/settings-render-1.1.4.png').convert('RGB')
    gap = px(16)
    sheet = Image.new('RGB', (left.width * 2 + gap, left.height), rgb(0x1A1A1A))
    sheet.paste(left, (0, 0))
    sheet.paste(right, (left.width + gap, 0))
    d = ImageDraw.Draw(sheet)
    guide = rgb(0x00E5FF)
    for panel_x in (0, left.width + gap):
        for x in (panel_x + px(INSET), panel_x + left.width - px(INSET)):
            y = 0
            while y < sheet.height:
                d.line([(x, y), (x, y + px(8))], fill=guide, width=2)
                y += px(20)
    sheet.save('/downloads/tvremote/alignment-1.1.12.png')
    print('compare written', sheet.size)


import sys
if '--only-122' not in sys.argv:
    settings()
    textsheet()
    remote()
    compare()
    pairing()
    remote_offline()
    print('renders written')


def pairing_retry():
    """The list screen with a set that is not answering: the status line, and a live card."""
    img, d = canvas()
    side = INSET
    rr(d, (side, 16, side + 44, 60), 22, SURF, BORDER, 1.4)
    chevron(d, side + 22, 38, 16, 'left', TEXT, 2)
    label(d, side + 56, 38, 'Choose your TV', 20, TEXT, 'lm', bold=1)
    d.arc([px(W - side - 34), px(24), px(W - side - 10), px(48)], 40, 320, fill=rgb(ACC), width=px(2.2))
    d.polygon([(px(W - side - 26), px(22)), (px(W - side - 18), px(30)), (px(W - side - 30), px(30))], fill=rgb(ACC))

    status = ['The TV is not answering at 192.168.1.6 yet.',
              'Trying again (2 of 3)...']
    for i, line in enumerate(status):
        label(d, side, 84 + i * 16, line, 12, DIM)

    top = 130
    rr(d, (side, top, W - side, top + 84), 20, SURF, BORDER, 1.4)
    d.rectangle([px(side + 16), px(top + 26), px(side + 42), px(top + 52)], outline=rgb(ACC), width=px(2))
    label(d, side + 56, top + 30, 'G10_4K_GB', 16, TEXT, 'lm', bold=1)
    label(d, side + 56, top + 52, '192.168.1.6', 12, DIM, 'lm')

    label(d, side, top + 110, 'Tap a TV to pair', 12, DIM)
    img.save('/downloads/tvremote/release122/pairing-retry-1.2.2.png')


def code_entry():
    """The six-character screen, drawn while a live session is waiting."""
    img, d = canvas()
    side = INSET
    rr(d, (side, 16, side + 44, 60), 22, SURF, BORDER, 1.4)
    chevron(d, side + 22, 38, 16, 'left', TEXT, 2)
    label(d, side + 56, 38, 'Choose your TV', 20, TEXT, 'lm', bold=1)

    label(d, W / 2, 110, 'Enter the code on your TV', 18, TEXT, 'mm', bold=1)
    label(d, W / 2, 136, 'Six characters, shown on the TV screen.', 12, DIM, 'mm')

    digits = '39B2C3'
    total = 6 * 44 + 5 * 8
    x = (W - total) / 2
    for i, ch in enumerate(digits):
        rr(d, (x, 172, x + 44, 228), 12, SURF, BORDER, 1.4)
        label(d, x + 22, 200, ch, 24, ACC, 'mm')
        x += 52

    rr(d, (side, 292, W - side, 344), 26, ACC)
    label(d, W / 2, 318, 'Pair', 16, ON_ACC, 'mm', bold=1)
    label(d, W / 2, 372, 'Cancel', 13, DIM, 'mm')
    img.save('/downloads/tvremote/release122/code-entry-1.2.2.png')


def remote_122():
    remote(path='release122/remote-1.2.2.png')


pairing_retry()
code_entry()
remote_122()
print('1.2.2 renders written')
