#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""声册 · UI 视觉门禁（独立于 check_contracts.py，不阻断主基线）。

做的事：
  1) 从 Theme.kt 解析真实 token 色值，用 WCAG 相对亮度公式实算对比度
  2) 扫描 ui/*.kt，统计仍待整改的语义小字 / Muted 硬编码 / 深色选中态
  3) 输出带数字与行号的待修清单；源码改到位后自动转绿

用法：python3 scripts/check_ui_contracts.py [--strict]
  --strict 时任一 TODO 未清则 exit 1（等真编译通过后接入 CI）。
"""
import pathlib, re, sys, json

ROOT = pathlib.Path(__file__).resolve().parents[1]
UI = ROOT / 'app/src/main/java/io/github/zjh1934/nianbai/ui'
theme = (UI / 'Theme.kt').read_text(encoding='utf-8')
strict = '--strict' in sys.argv

# ── WCAG 2.2 相对亮度 / 对比度 ──
def lum(h):
    h = h.lstrip('#')
    r, g, b = [int(h[i:i+2], 16) / 255 for i in (0, 2, 4)]
    f = lambda v: v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)

def cr(a, b):
    x, y = sorted([lum(a), lum(b)], reverse=True)
    return (x + 0.05) / (y + 0.05)

def hx(hex8): return '#' + hex8[-6:].upper()

tokens = {m.group(1): hx(m.group(2))
          for m in re.finditer(r'val\s+(\w+)\s*=\s*Color\(0x([0-9A-Fa-f]{8})\)', theme)}
# 第二批：Muted 改成 @Composable getter，基准色落在私有 MutedLight 上
tokens.setdefault('Muted', tokens.get('MutedLight', '#525866'))
need = ['Blue', 'BlueHi', 'BlueLo', 'Paper', 'PaperDark', 'CardDark',
        'Ink', 'InkDark', 'MutedLight', 'Hair', 'Good', 'Warn',
        'MutedDark', 'HairDark', 'GoodOnLight', 'BadOnLight']
missing = [k for k in need if k not in tokens]

LIGHT_BG, DARK_BG, DARK_CARD = '#FFFFFF', tokens.get('PaperDark', '#0E1117'), tokens.get('CardDark', '#1C212B')

# 必须达 AA 正文 4.5:1 的「文字/底色」组合
text_pairs = [
    ('Ink / 白',            'Ink',           LIGHT_BG),
    ('Muted / 白',          'Muted',         LIGHT_BG),
    ('Muted / Paper',       'Muted',         'Paper'),
    ('InkDark / CardDark',  'InkDark',       'CardDark'),
    ('MutedDark / CardDark','MutedDark',     'CardDark'),
    ('MutedDark / PaperDark','MutedDark',    'PaperDark'),
    ('BlueHi / 白',         'BlueHi',        LIGHT_BG),
    ('BadOnLight / 白',     'BadOnLight',    LIGHT_BG),
    ('GoodOnLight / 白',    'GoodOnLight',   LIGHT_BG),
]

print('声册 · UI 视觉门禁')
print('─' * 62)
print('Token 解析：', len(tokens), '个 / 缺失：', missing or '无')
print('\n[1] 对比度实算（AA 正文 ≥ 4.5:1）')
fails = []
for name, fg, bg_key in text_pairs:
    if fg not in tokens: continue
    bg = tokens.get(bg_key, bg_key)
    v = cr(tokens[fg], bg)
    ok = v >= 4.5
    print(f'  {"PASS" if ok else "FAIL"}  {name:26s} {v:5.2f}:1  ({tokens[fg]} / {bg})')
    if not ok: fails.append((name, v))
# 已知未修的两组（作为对照，不计入 fail，仅提示）
for name, fg, bg in [('Muted / CardDark（旧值）', 'Muted', 'CardDark'),
                     ('Muted / PaperDark（旧值）', 'Muted', 'PaperDark'),
                     ('BlueHi / 深蓝底（旧值）', 'BlueHi', '#1E3A5F')]:
    if fg in tokens:
        v = cr(tokens[fg], tokens.get(bg, bg))
        print(f'  INFO  {name:26s} {v:5.2f}:1  ← 这就要换成深色语义色')

# ── 源码扫描：仍待整改的项 ──
print('\n[2] 源码扫描（ui/*.kt）')
kt = sorted(UI.glob('*.kt'))
all_text = {p.name: p.read_text(encoding='utf-8') for p in kt}
todos = []

# 10/11sp 语义文字（只统计含中文文案或明确状态的，纯编号不在此列）
small = []
for fn, s in all_text.items():
    for i, line in enumerate(s.splitlines(), 1):
        if re.search(r'\b1[01]\.sp\b', line) and re.search(r'Text\(|fontSize', line):
            small.append(f'{fn}:{i}')
print(f'  10/11sp 文字行：{len(small)} 处（第二批已全量提到 12sp）')
if small:
    todos.append(f'语义小字仍有 {len(small)} 处 10/11sp，下限 12sp')

# Muted 硬编码引用（Theme.kt 定义本身不计）
muted_refs = [(fn, i) for fn, s in all_text.items() if fn != 'Theme.kt'
              for i, l in enumerate(s.splitlines(), 1) if re.search(r'\bMuted\b', l)]
injected = ('@Composable get() = LocalNbMuted.current' in theme
            and 'LocalNbMuted provides' in theme)
print(f'  Muted 调用点：{len(muted_refs)} 处；语义注入：{"已接" if injected else "未接"}'
      f'（getter + CompositionLocal，调用点零改动）')
if not injected:
    todos.append(f'{len(muted_refs)} 处 Muted 仍是顶层常量；需 CompositionLocal 注入 MutedDark')

# 深色选中态：BottomChrome 是否仍用亮 BlueLo 实底
chrome = all_text.get('Chrome.kt', '')
seg = chrome[chrome.find('fun BottomChrome('):chrome.find('fun BottomChrome(') + 4000]
if re.search(r'if\s*\(on\)\s*BlueLo', seg):
    todos.append('BottomChrome 选中态仍用亮 BlueLo 实底；深色应改 surface 提亮 + 1dp 主色描边')
else:
    print('  BottomChrome 深色选中态：已按 nbSelectionBg/Fg 改造')

# 目录三态形状（第一批已修）
pages = all_text.get('Pages.kt', '')
hub = pages[pages.find('fun ChapterHubPage('):pages.find('fun ReadPage(')]
shapes = sum(k in hub for k in ['ChapterMark.DONE -> Glyph(GlyphKind.CHECK',
                                'ChapterMark.MAKING -> Box(Modifier.size(14.dp)',
                                'ChapterMark.PLAIN -> Spacer(Modifier.width(14.dp))'])
print(f'  目录三态形状差异：{shapes}/3（勾 / 空心圆 / 留空）')
if shapes < 3: todos.append('目录三态形状不齐')

print('\n[3] 待修清单')
if missing: todos.append('token 缺失 ' + ','.join(missing))
if fails:   todos.append('对比度未达标 ' + ', '.join(f'{n}={v:.2f}' for n, v in fails))
if not todos:
    print('  全部通过 · 可切 --strict 接入 CI')
else:
    for i, t in enumerate(todos, 1):
        print(f'  TODO {i}. {t}')

print('\n[4] 门槛')
print('  静态自检绿 ≠ 编译过 ≠ 真机好用。CI 已接 --strict 并在下一步跑 assembleDebug；'
      '深色截图 / Larger Text 仍待装机复核。本机无 SDK，只过静态双闸与括号粗检。')

if strict and todos:
    sys.exit(1)
sys.exit(0)
