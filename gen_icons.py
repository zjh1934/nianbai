# -*- coding: utf-8 -*-
"""念白 logo A「开卷成声」→ Android 启动图标资源（几何自绘，无外部素材）。"""
import os, math
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
BLUE = (59, 130, 246)
BLUE_D = (37, 99, 235)
PAGE = (226, 235, 250)
INK_LINE = (160, 185, 225)
BG = (244, 245, 247)
WHITE = (255, 255, 255)

DENS = {'mdpi': 1.0, 'hdpi': 1.5, 'xhdpi': 2.0, 'xxhdpi': 3.0, 'xxxhdpi': 4.0}


def draw_mark(d, cx, cy, s, blue=BLUE, page=PAGE, line=INK_LINE, spine=BLUE_D):
    """s = 缩放系数（相对 100 单位设计稿）。"""
    def P(x, y): return (cx + x * s, cy + y * s)
    # 左页
    d.polygon([P(-44, -34), P(-2, -40), P(4, -34), P(4, 40), P(-44, 40)], fill=page)
    d.line([P(-44, -34), P(-2, -40), P(4, -34)], fill=blue, width=max(2, int(2.4 * s)), joint='curve')
    # 右页（无折角，让声纹从书脊右侧渐开）
    d.polygon([P(4, -40), P(44, -34), P(44, 40), P(4, 40)], fill=page)
    d.line([P(4, -40), P(44, -34)], fill=blue, width=max(2, int(2.4 * s)))
    # 书脊
    d.line([P(4, -40), P(4, 40)], fill=spine, width=max(2, int(2.8 * s)))
    # 左页文字横线
    for i in range(4):
        yy = -22 + i * 13
        d.line([P(-36, yy), P(-10, yy)], fill=line, width=max(1, int(2 * s)))
    # 右页折角（右上）
    d.polygon([P(30, -36), P(44, -30), P(30, -30)], fill=WHITE)
    d.line([P(30, -36), P(44, -30), P(30, -30)], fill=blue, width=max(1, int(2 * s)), joint='curve')
    # 声纹：从书脊向右渐开再收
    hs = [0.26, 0.44, 0.70, 1.0, 0.80, 0.54, 0.34]
    for i, h in enumerate(hs):
        x = 12 + i * 5.4
        hh = 46 * h
        w = max(2, int(3.2 * s))
        d.rounded_rectangle([P(x, -hh / 2)[0], P(x, -hh / 2)[1],
                             P(x + 3.2, hh / 2)[0], P(x + 3.2, hh / 2)[1]],
                            radius=w / 2, fill=blue)


def make_legacy(size, round_icon=False):
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    r = int(size * 0.22)
    d.rounded_rectangle((0, 0, size - 1, size - 1), radius=size / 2 if round_icon else r, fill=BG)
    draw_mark(d, size / 2, size / 2, size / 100 * 0.78)
    return im


def make_adaptive_layer(size, kind):
    im = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if kind == 'background':
        d.rectangle((0, 0, size - 1, size - 1), fill=BG)
    else:
        # 108dp 画布，内容落在中间 72dp 安全区 → 缩放约 0.66
        draw_mark(d, size / 2, size / 2, size / 108 * 0.66)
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
print('OK 图标资源', len(DENS), '档密度 × 4 张 + 2 个 adaptive xml')
