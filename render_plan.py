"""Mockups for the 1.2 plan: type-and-talk sheet, wake state, and the new settings sections."""
from PIL import Image, ImageDraw, ImageFont
import render_mock as rm

W, H, INSET = rm.W, rm.H, rm.INSET
px, rgb, rr, label, chevron = rm.px, rm.rgb, rm.rr, rm.label, rm.chevron
BG, SURF, RAISED, BORDER = rm.BG, rm.SURF, rm.RAISED, rm.BORDER
ACC, ON_ACC, TEXT, DIM = rm.ACC, rm.ON_ACC, rm.TEXT, rm.DIM


def base_remote(status='Connected', dot=0x2FD35B):
    img, d = rm.canvas()
    side, top = INSET, 14
    rm.icon_button(d, side, top, 44, RAISED, BORDER, 'up', ACC, 14)
    label(d, W / 2 - 30, top + 22, 'TCL TV', 17, TEXT, 'lm', bold=1)
    chevron(d, W / 2 + 28, top + 22, 10, 'down', DIM, 2)
    d.ellipse([px(W / 2 + 42), px(top + 19), px(W / 2 + 50), px(top + 27)], fill=rgb(dot))
    rm.gear_icon(img, W - side - 22, top + 22, 24)
    my = top + 56
    for i, name in enumerate(['prev', 'rew', 'play', 'ff', 'next']):
        bw = 48
        bx = W / 2 - (5 * bw + 4 * 12) / 2 + i * (bw + 12)
        rr(d, (bx, my + 8, bx + bw, my + 8 + bw), bw / 2, ACC if name == 'play' else SURF, BORDER, 1.4)
    pager_top, pager_bottom = my + 64, H - 10 - 200 - 22 - 40
    cx, cy = W / 2, (pager_top + pager_bottom) / 2
    r = 170
    d.ellipse([px(cx - r), px(cy - r), px(cx + r), px(cy + r)], fill=rgb(SURF), outline=rgb(ACC), width=px(2))
    glyph = 340 * 0.114
    dist = (340 * 0.19 + 170) / 2
    rm.dpad_arrow(d, cx, cy - dist, 'up', glyph / 2, glyph * 0.2, TEXT, glyph * 0.16)
    rm.dpad_arrow(d, cx, cy + dist, 'down', glyph / 2, glyph * 0.2, TEXT, glyph * 0.16)
    rm.dpad_arrow(d, cx - dist, cy, 'left', glyph / 2, glyph * 0.2, TEXT, glyph * 0.16)
    rm.dpad_arrow(d, cx + dist, cy, 'right', glyph / 2, glyph * 0.2, TEXT, glyph * 0.16)
    ok_r = 340 * 0.19
    d.ellipse([px(cx - ok_r), px(cy - ok_r), px(cx + ok_r), px(cy + ok_r)], fill=rgb(ACC))
    label(d, cx, cy, 'OK', ok_r * 0.62, ON_ACC, 'mm', bold=1)
    dy = pager_bottom + 20
    for i in range(2):
        dx = W / 2 - 16 + i * 32
        d.ellipse([px(dx - 3.5), px(dy - 3.5), px(dx + 3.5), px(dy + 3.5)], fill=rgb(ACC if i == 0 else BORDER))
    label(d, W / 2, dy + 20, status, 12, DIM, 'mm')
    # bottom row
    by = H - 10 - 200
    pill_w, pill_h = 56, 172
    py = by + (200 - pill_h) / 2
    for px0, marks in ((side, ('CH', DIM)), (W - side - pill_w, ('VOL', ON_ACC))):
        rr(d, (px0, py, px0 + pill_w, py + pill_h), 26, SURF, BORDER, 1.4)
        chevron(d, px0 + pill_w / 2, py + pill_h * 0.25, 13, 'up', TEXT, 2.4)
        label(d, px0 + pill_w / 2, py + pill_h / 2, marks[0], 10, marks[1], 'mm')
        chevron(d, px0 + pill_w / 2, py + pill_h * 0.75, 13, 'down', TEXT, 2.4)
    grid_left, grid_right = side + pill_w + 10, W - side - pill_w - 10
    bw = 50
    for ri, names in enumerate([['home', 'menu', 'keyboard'], ['back', 'mic', 'mute']]):
        total = len(names) * bw + (len(names) - 1) * 8
        gx = (grid_left + grid_right) / 2 - total / 2
        gy = by + 200 / 2 - (2 * bw + 10) / 2 + ri * (bw + 10)
        for i, name in enumerate(names):
            bx = gx + i * (bw + 8)
            rr(d, (bx, gy, bx + bw, gy + bw), bw / 2, SURF, BORDER, 1.4)
            mx, myy = bx + bw / 2, gy + bw / 2
            if name == 'keyboard':
                rr(d, (mx - 10, myy - 7, mx + 10, myy + 7), 3, None, TEXT, 1.8)
                for k in range(3):
                    d.point((px(mx - 6 + k * 6), px(myy - 2)), fill=rgb(TEXT))
            elif name == 'mic':
                rr(d, (mx - 4, myy - 10, mx + 4, myy + 3), 4, TEXT, None)
                d.arc([px(mx - 8), px(myy - 4), px(mx + 8), px(myy + 12)], 0, 180, fill=rgb(TEXT), width=px(2))
            elif name == 'home':
                d.polygon([(px(mx), px(myy - 9)), (px(mx + 10), px(myy)), (px(mx - 10), px(myy))], fill=rgb(TEXT))
                d.rectangle([px(mx - 6), px(myy), px(mx + 6), px(myy + 9)], fill=rgb(TEXT))
            elif name == 'back':
                chevron(d, mx, myy, 16, 'left', TEXT, 2.2)
            elif name == 'mute':
                d.polygon([(px(mx - 9), px(myy - 5)), (px(mx - 3), px(myy - 5)), (px(mx + 3), px(myy - 10)),
                           (px(mx + 3), px(myy + 10)), (px(mx - 3), px(myy + 5)), (px(mx - 9), px(myy + 5))], fill=rgb(TEXT))
            else:
                for k in range(3):
                    d.line([(px(mx - 8), px(myy - 6 + k * 6)), (px(mx + 8), px(myy - 6 + k * 6))], fill=rgb(TEXT), width=px(2))
    return img, d


# ---------------------------------------------------------------- type to the TV
def type_sheet():
    img, d = base_remote()
    # dim the remote behind the sheet
    overlay = Image.new('RGBA', img.size, (0, 0, 0, 150))
    img.paste(Image.alpha_composite(img.convert('RGBA'), overlay).convert('RGB'), (0, 0))
    d = ImageDraw.Draw(img)

    sheet_top = H * 0.44
    d.rectangle([0, px(sheet_top + 22), img.width, img.height], fill=rgb(0x141414))
    rr(d, (0, sheet_top, W, sheet_top + 44), 22, 0x141414)
    handle = (W / 2 - 18, sheet_top + 8, W / 2 + 18, sheet_top + 12)
    rr(d, handle, 2, BORDER)

    label(d, INSET, sheet_top + 34, 'Type to the TV', 18, TEXT, 'lm', bold=1)
    d.line([px(W - INSET - 14), px(sheet_top + 27), px(W - INSET), px(sheet_top + 41)], fill=rgb(DIM), width=px(2))
    d.line([px(W - INSET), px(sheet_top + 27), px(W - INSET - 14), px(sheet_top + 41)], fill=rgb(DIM), width=px(2))

    # field state
    d.ellipse([px(INSET), px(sheet_top + 58), px(INSET + 8), px(sheet_top + 66)], fill=rgb(0x2FD35B))
    label(d, INSET + 14, sheet_top + 62, 'Text field on the TV is ready', 11, DIM, 'lm')

    # the text field
    field = (INSET, sheet_top + 78, W - INSET, sheet_top + 134)
    rr(d, field, 14, SURF, ACC, 1.6)
    label(d, INSET + 14, (field[1] + field[3]) / 2, 'the batman', 15, TEXT, 'lm')
    caret_x = INSET + 14 + d.textlength('the batman', font=rm.ui(15)) / 2
    d.line([(px(caret_x), px(field[1] + 14)), (px(caret_x), px(field[3] - 14))], fill=rgb(ACC), width=px(1.6))

    # actions
    ay = field[3] + 16
    d.ellipse([px(INSET), px(ay), px(INSET + 52), px(ay + 52)], fill=rgb(RAISED), outline=rgb(BORDER), width=px(1.4))
    mx, my = INSET + 26, ay + 26
    rr(d, (mx - 4, my - 11, mx + 4, my + 2), 4, ACC, None)
    d.arc([px(mx - 9), px(my - 5), px(mx + 9), px(my + 12)], 0, 180, fill=rgb(ACC), width=px(2))
    d.line([(px(mx), px(my + 12)), (px(mx), px(my + 16))], fill=rgb(ACC), width=px(2))

    rr(d, (INSET + 64, ay + 4, W - INSET, ay + 48), 22, ACC)
    label(d, (INSET + 64 + W - INSET) / 2, ay + 26, 'Send to the TV', 14, ON_ACC, 'mm', bold=1)
    label(d, W / 2, ay + 74, 'Hold the mic to dictate; the words land here before they are sent',
          10, DIM, 'mm')

    # the phone keyboard below the sheet
    kb_top = ay + 92
    d.rectangle([0, px(kb_top), img.width, img.height], fill=rgb(0x0F0F0F))
    rows = ['qwertyuiop', 'asdfghjkl', 'zxcvbnm']
    ky = kb_top + 12
    for row in rows:
        kw = 32
        total = len(row) * kw + (len(row) - 1) * 4
        kx = W / 2 - total / 2
        for ch in row:
            rr(d, (kx, ky, kx + kw, ky + 34), 6, RAISED)
            label(d, kx + kw / 2, ky + 17, ch, 13, TEXT, 'mm')
            kx += kw + 4
        ky += 38
    # space bar row fills the rest of the keyboard area
    rr(d, (W / 2 - 90, ky + 4, W / 2 + 90, ky + 38), 6, RAISED)
    label(d, W / 2, ky + 21, 'space', 12, DIM, 'mm')
    img.save('/downloads/tvremote/plan-type-to-tv.png')


# ---------------------------------------------------------------- waking state
def waking():
    img, d = base_remote(status='Waking the TV...', dot=0xFFA726)
    # a progress ring around the power button
    d.arc([px(INSET - 3), px(11), px(INSET + 47), px(61)], 0, 270, fill=rgb(ACC), width=px(2.4))
    img.save('/downloads/tvremote/plan-wake.png')


type_sheet()
waking()
print('plan renders written')


# ---------------------------------------------------------------- settings with the new sections
def settings_plan():
    img, d = rm.canvas()
    x0, x1 = INSET, W - INSET
    ROW = 54

    rr(d, (INSET, 8, INSET + 44, 52), 22, SURF, BORDER, 1.4)
    chevron(d, INSET + 22, 30, 16, 'left', TEXT, 2)
    label(d, W / 2, 30, 'Settings', 20, TEXT, 'mm', bold=1)

    def header(y, text):
        label(d, x0 + 6, y + 16, text.upper(), 11, DIM, bold=1)
        return y + 16 + 16 + 8

    def card(y, rows):
        height = len(rows) * ROW + (len(rows) - 1)
        rr(d, (x0, y, x1, y + height), 18, SURF, BORDER, 1.4)
        return height

    def row_label(y, text):
        label(d, x0 + 18, y + ROW / 2, text, 15, TEXT, 'lm')

    def switch(y, on=True):
        tw, th = 52, 30
        tx, ty = x1 - 16 - tw, y + (ROW - th) / 2
        rr(d, (tx, ty, tx + tw, ty + th), 15, ACC if on else RAISED, None if on else BORDER, 1.4)
        cx = tx + tw - 15 if on else tx + 15
        d.ellipse([px(cx - 12), px(ty + 3), px(cx + 12), px(ty + 27)],
                  fill=rgb(ON_ACC if on else DIM))

    def chevron_end(y):
        chevron(d, x1 - 16 - 9, y + ROW / 2, 12, 'right', DIM, 1.6)

    def divider(y):
        d.line([px(x0 + 18), px(y), px(x1), px(y)], fill=rgb(BORDER), width=px(1))

    # --- Appearance (condensed: theme, accent, font)
    y = header(58, 'Appearance')
    h = card(y, [1, 1, 1])
    row_label(y, 'Theme')
    for i, (name, sel) in enumerate([('Dark', True), ('Light', False)]):
        cw = 68
        cx = x1 - 16 - (2 * cw + 2 * 8) + i * (cw + 8)
        rr(d, (cx, y + 10, cx + cw, y + 44), 13, ACC if sel else RAISED, None if sel else BORDER, 1.4)
        label(d, cx + cw / 2, y + 27, name, 13, ON_ACC if sel else TEXT, 'mm', bold=1)
    divider(y + ROW)
    y += ROW + 1
    row_label(y, 'Accent')
    accents = [0xFFC400, 0x4ADE80, 0xFF6B6B, None]
    disc, gap = 32, 8
    ax = (x1 - 16) - (len(accents) * disc + (len(accents) - 1) * gap)
    for i, color in enumerate(accents):
        x = ax + i * (disc + gap)
        cy = y + (ROW - disc) / 2
        if color is None:
            d.ellipse([px(x), px(cy), px(x + disc), px(cy + disc)], fill=rgb(RAISED), outline=rgb(BORDER), width=px(1.6))
            d.polygon([(px(x + disc / 2), px(cy + 7)), (px(x + disc / 2 - 6), px(cy + 17)),
                       (px(x + disc / 2 + 6), px(cy + 17))], fill=rgb(TEXT))
            d.ellipse([px(x + disc / 2 - 6), px(cy + 12), px(x + disc / 2 + 6), px(cy + 24)], fill=rgb(TEXT))
            continue
        d.ellipse([px(x), px(cy), px(x + disc), px(cy + disc)], fill=rgb(color),
                  outline=rgb(TEXT if i == 0 else BORDER), width=px(1.6))
        if i == 0:
            d.ellipse([px(x + 11), px(cy + 11), px(x + 21), px(cy + 21)], fill=rgb(ON_ACC))
    divider(y + ROW)
    y += ROW + 1
    row_label(y, 'Font')
    label(d, x1 - 16, y + ROW / 2, 'Inter', 13, DIM, 'rm')
    y += ROW + 1

    # --- Keyboard and voice
    y = header(y, 'Keyboard and voice')
    rows = ['Type on the TV', 'Open the keyboard automatically', 'Voice sends automatically',
            'Voice language']
    h = card(y, rows)
    for i, name in enumerate(rows):
        ry = y + i * (ROW + 1)
        row_label(ry, name)
        if i == 3:
            label(d, x1 - 16 - 26, ry + ROW / 2, 'Phone language', 13, DIM, 'rm')
            chevron_end(ry)
        else:
            switch(ry, on=(i != 2))
        if i < len(rows) - 1:
            divider(ry + ROW)
    y += h

    # --- Power on
    y = header(y, 'Power on')
    rows = ['Wake on LAN', 'TV MAC address', 'Wake when the app opens']
    h = card(y, rows)
    for i, name in enumerate(rows):
        ry = y + i * (ROW + 1)
        row_label(ry, name)
        if i == 0:
            switch(ry, on=True)
        elif i == 1:
            label(d, x1 - 16 - 26, ry + ROW / 2, 'A4:2B:8C:1D:9F:03', 12, DIM, 'rm')
            chevron_end(ry)
        else:
            switch(ry, on=False)
        if i < len(rows) - 1:
            divider(ry + ROW)
    y += h + 20

    # --- the rest, clipped by the screen
    y = header(y, 'Show on the remote')
    h = card(y, [1, 1, 1, 1])
    for i, name in enumerate(['Media row', 'Page dots', 'Channel pill', 'Volume pill']):
        ry = y + i * (ROW + 1)
        row_label(ry, name)
        switch(ry, on=True)
        if i < 3:
            divider(ry + ROW)

    img.save('/downloads/tvremote/plan-settings.png')


settings_plan()
print('settings plan render written')
