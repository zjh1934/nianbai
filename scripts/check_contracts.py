#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G-0/G-1 契约自检：模型四件套、固定包名、版本、界面骨架锚点。"""
import json, pathlib, re, sys
root = pathlib.Path(__file__).resolve().parents[1]
errs = []

m = json.loads((root / 'contracts/model-manifest.json').read_text(encoding='utf-8'))
if len(m.get('models', [])) != 4:
    errs.append('模型契约不是 4 份')
if not m['models'][0].get('sha256', '').startswith('1883beee'):
    errs.append('底座校验值不符')
if m.get('synthesis_ready_modes') != ['voice_design', 'custom_voice', 'base']:
    errs.append('三模式口径不符')

g = (root / 'app/build.gradle.kts').read_text(encoding='utf-8')
if 'io.github.zjh1934.nianbai' not in g:
    errs.append('固定包名被改')
if (root / 'version.txt').read_text(encoding='utf-8').strip() != '0.1.1':
    errs.append('版本号不是 0.1.1')

main = (root / 'app/src/main/java/io/github/zjh1934/nianbai/MainActivity.kt').read_text(encoding='utf-8')
for anchor in ['HomePage', 'MixerPage', 'TasksPage', 'MorePage', 'BottomChrome',
               'OrbFanLayer', 'ComposeSheet', 'BrowseOverlay', 'PlayerOverlay']:
    if anchor not in main:
        errs.append('壳层缺 ' + anchor)
chrome = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Chrome.kt').read_text(encoding='utf-8')
if 'safeDrawingPadding' not in main:
    errs.append('主内容缺 safeDrawingPadding（Android 15+ 系统栏适配）')
if 'enableEdgeToEdge' not in main:
    errs.append('缺 enableEdgeToEdge')
if 'navigationBarsPadding' not in chrome:
    errs.append('底部 Sheet 缺 navigationBarsPadding')
if 'DropdownMenu' in chrome:
    errs.append('左上角又退回锚定下拉菜单了')
if 'ScopeSwitchSheet' not in chrome:
    errs.append('缺切换来源底部 Sheet')
if 'withTimeoutOrNull(380L)' not in chrome:
    errs.append('球长按 380ms 被改')
if 'padding(end = 70.dp)' not in chrome:
    errs.append('坞与球 70dp 预留被改')

if errs:
    print('FAIL · ' + ' / '.join(errs))
    sys.exit(1)
print('OK · 四模型 / 固定包名 / 0.1.1 / 四 Tab / 球扇形 / 380ms / 70dp 预留 / 系统栏适配')
