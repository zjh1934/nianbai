# -*- coding: utf-8 -*-
"""声册 logo · 几何自绘（无外部素材）。

旧的「开卷成声」是具象书页 + 声纹柱，用户判「丑 / AI 味重」，已废。
现行 MARK = 'ring'：一个不闭合的环 + 中心一道短横，读成一圈声、一页字。
三个候选只在预览图里给用户选；选定后改 MARK 一行，重跑即出全套密度。
"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
INK = (24, 33, 48)
WHITE = (255, 255, 255)

DENS = {'mdpi': 1.0, 'hdpi': 1.5, 'xhdpi': 2.0, 'xxhdpi': 3.0, 'xxxhdpi': 4.0}


def draw_ring(d, cx, cy, s):
    """丙 · 环：开口朝右下的不闭合圆环 + 中心一道短横。s 相对 100 单位设计稿。"""
    box = [cx - 38 * s, cy - 38 * s, cx + 38 * s, cy + 38 * s]
    d.arc(box, start=-58, end=250, fill=WHITE, width=max(2, int(9 * s)))
    d.line([cx - 14 * s, cy, cx + 14 * s, cy], fill=WHITE, width=max(2, int(7 * s)))


def draw_lines(d, cx, cy, s):
    """乙 · 两行：长短两道横线，不画书、不画声波柱。"""
    d.line([cx - 32 * s, cy - 10 * s, cx + 18 * s, cy - 10 * s],
           fill=WHITE, width=max(2, int(7 * s)))
    d.line([cx - 32 * s, cy + 10 * s, cx + 32 * s, cy + 10 * s],
           fill=WHITE, width=max(2, int(7 * s)))


def draw_bar(d, cx, cy, s):
    """甲 · 一声：一道线中间断开一个点。"""
    w = max(2, int(8 * s))
    d.line([cx - 34 * s, cy, cx - 9 * s, cy], fill=WHITE, width=w)
    r = 5.5 * s
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=WHITE)
    d.line([cx + 9 * s, cy, cx + 34 * s, cy], fill=WHITE, width=w)


DRAW = {'ring': draw_ring, 'lines': draw_lines, 'bar': draw_bar}
MARK = 'ring'


def make_legacy(size, round_icon=False):
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    r = int(size * 0.22)
    d.rounded_rectangle((0, 0, size - 1, size - 1),
                        radius=size / 2 if round_icon else r, fill=INK)
    DRAW[MARK](d, size / 2, size / 2, size / 100 * 0.72)
    return im


def make_adaptive_layer(size, kind):
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if kind == 'background':
        d.rectangle((0, 0, size - 1, size - 1), fill=INK)
    else:
        # 108dp 画布，内容落在中间 72dp 安全区 → 缩放约 0.60
        DRAW[MARK](d, size / 2, size / 2, size / 108 * 0.60)
    return im


for dpi, k in DENS.items():
    folder = os.path.join(RES, 'mipmap-' + dpi)
    os.makedirs(folder, exist_ok=True)
    legacy = int(48 * k)
    adaptive = int(108 * k)
    make_legacy(legacy).save(os.path.join(folder, 'ic_launcher.png'))
    make_legacy(legacy, round_icon=True).save(os.path.join(folder, 'ic_launcher_round.png'))
    make_adaptive_layer(adaptive, 'foreground').save(os.path.join(folder, 'ic_launcher_foreground.png'))
    make_adaptive_layer(adaptive, 'background').save(os.path.join(folder, 'ic_launcher_background.png'))

anydpi = os.path.join(RES, 'mipmap-anydpi-v26')
os.makedirs(anydpi, exist_ok=True)
for name in ('ic_launcher', 'ic_launcher_round'):
    with open(os.path.join(anydpi, name + '.xml'), 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@mipmap/ic_launcher_background"/>\n'
                '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
                '</adaptive-icon>\n')
print('OK 图标资源', len(DENS), '档密度 × 4 张 + 2 个 adaptive xml，现行方案', MARK)
