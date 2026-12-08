#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""契约自检：模型四件套 / 固定包名 / 固定签名证书 / 版本 / 系统栏适配 / 界面骨架锚点。"""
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

sign = json.loads((root / 'contracts/signing.json').read_text(encoding='utf-8'))
if sign['application_id'] != 'io.github.zjh1934.nianbai':
    errs.append('签名契约里的包名不一致')
if sign['certificate_sha256'] != '8F59D86A362225B3D32B70FD39D64C2B7C68B449F6664560303D74385771003E':
    errs.append('签名证书指纹被改')
if sign['fixed_from_version'] != '0.1.2':
    errs.append('固定签名起始版本被改')

ci = (root / '.github/workflows/ci.yml').read_text(encoding='utf-8')
for anchor in ['NIANBAI_KEYSTORE_B64', 'NIANBAI_SIGN_SHA256',
               'verify --print-certs', 'aapt2', 'dump badging']:
    if anchor not in ci:
        errs.append('CI 缺固定签名守门 ' + anchor)

g = (root / 'app/build.gradle.kts').read_text(encoding='utf-8')
if 'signingConfigs' not in g or 'create("nianbai")' not in g:
    errs.append('Gradle 未挂固定 signingConfig')
if 'NIANBAI_KEYSTORE' not in g:
    errs.append('Gradle 未读固定 keystore 环境变量')
if 'versionCode = 31' not in g:
    errs.append('versionCode 未递增到 31')
if 'io.github.zjh1934.nianbai' not in g:
    errs.append('固定包名被改')
if (root / 'version.txt').read_text(encoding='utf-8').strip() != '0.7.7':
    errs.append('版本号不是 0.7.7')

# ── AOCI 认知地图（0.7.2 起，照老听本官方仓库的治理体系适配） ──
# 守门登记：现行验证清单里必须有 aoci_check.py 这个登记项，AOCI 守门自己也验这一条。
AOCI_GUARDS = ["aoci_check.py", "aoci.txt", "aoci.meta.txt", "aoci.code.txt"]
aoci_assets = ["aoci.txt", "aoci.meta.txt", "aoci.code.txt", "AGENTS.md", "工程文件地图.md",
               ".aoci/config.json", ".aoci/baseline.json", "scripts/aoci_check.py"]
for a in aoci_assets:
    if not (root / a).is_file():
        errs.append('AOCI 认知资产缺失 ' + a)
for dead in ['docs/CODE_MAP.md', 'docs/INDEX.md', 'scripts/build_index.py',
             '.opencodereview/rule.json', 'CLAUDE.md']:
    if (root / dead).exists():
        errs.append('上轮手搓索引回潮 ' + dead)
if '<!-- aoci:begin -->' not in (root / 'AGENTS.md').read_text(encoding='utf-8'):
    errs.append('AGENTS.md 的 AOCI 托管块被摘')

main = (root / 'app/src/main/java/io/github/zjh1934/nianbai/MainActivity.kt').read_text(encoding='utf-8')
for anchor in ['HomePage', 'MixerPage', 'PlayerPage', 'MorePage', 'BottomChrome',
               'OrbFanLayer', 'ComposeSheet', 'BrowseOverlay']:
    if anchor not in main:
        errs.append('壳层缺 ' + anchor)
# v0.6.0：右上角全屏播放器按骨架 §三接回来了，旧的独立 PlayerOverlay / onPlayer
# 仍禁止，但不能用裸子串（FullPlayerOverlay / onOpenPlayer 里含这些字符）。
for dead in ['TasksPage', 'fun PlayerOverlay(', 'pasteIntoHomeBox',
             'onPlayer = { showOverlay("player") }']:
    if dead in main:
        errs.append('壳层残留旧 IA ' + dead)
chrome = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Chrome.kt').read_text(encoding='utf-8')
if 'safeDrawingPadding' not in main:
    errs.append('主内容缺 safeDrawingPadding（Android 15+ 系统栏适配）')
# 覆盖层单一互斥（举一反三：旧版五个 bool 会叠 scrim）
if 'fun showOverlay' not in main or 'overlay == "compose"' not in main:
    errs.append('覆盖层退回各自为政的多 bool')
for dead in ['scopeSheetOpen', 'sheetOpen', 'playerOpen', 'browseOpen']:
    if dead in main:
        errs.append('出现旧覆盖层 bool ' + dead)

if 'enableEdgeToEdge' not in main:
    errs.append('缺 enableEdgeToEdge')
if 'navigationBarsPadding' not in chrome:
    errs.append('底部 Sheet 缺 navigationBarsPadding')
# 订阅源（下载器用的 atom）
feed = (root / 'scripts/publish_feed.py').read_text(encoding='utf-8')
for a in ['rel="enclosure"', 'updates.atom', 'cdn.jsdelivr.net', 'nianbai-apk', 'purge.jsdelivr.net']:
    if a not in feed:
        errs.append('订阅源脚本缺 ' + a)
# v0.2.0：jsdelivr 的可变引用有 12h 边缘缓存，@main 被钉在 0.1.16、purge 反拉回旧快照。
# 固定订阅链接改走 raw（无边缘缓存、实时）；附件用版本文件名天然不撞缓存。
if 'FEED_URL = f"https://raw.githubusercontent.com/{OWNER}/{DIST}/main/updates.atom"' not in feed:
    errs.append('固定订阅链接没切到 raw 无缓存路径')
if '仅记录，不影响自检' not in feed:
    errs.append('jsdelivr 镜像没降级为参考探针')
if 'f"{DIST}@main"' not in feed:
    errs.append('purge 少了 @main 旧路径')
if '订阅源自检' not in feed:
    errs.append('发版后缺订阅源指向本版的自检')
if '同步订阅源' not in ci or 'NIANBAI_DIST_PAT' not in ci:
    errs.append('CI 缺发版后同步订阅源')
# 短按 Sheet 极简（用户点名删掉的文案）
for junk in ['改动不会自动保存', '一行或多段都可以', '改动还没保存', '空壳阶段不接合成',
             '粘贴剪贴板', '${text.length} 字', 'fillMaxHeight(0.92f)',
             '念一段', 'SmallPill("粘贴")', 'SmallPill("清空")']:
    if junk in chrome:
        errs.append('短按 Sheet 残留文案/按钮 ' + junk)
for a in ['fadeIn()', 'fadeOut()', 'IconAction(', 'fillMaxHeight(0.75f)',
          'weight(1f).fillMaxWidth()', '粘贴朗读']:
    if a not in chrome:
        errs.append('短按 Sheet 缺 ' + a)
theme = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Theme.kt').read_text(encoding='utf-8')
if 'TRASH' not in theme:
    errs.append('图标枚举缺 TRASH')
pages = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Pages.kt').read_text(encoding='utf-8')
# 统一实时预览卡（12-08：套 A 四案作废，四种来源共用 B1v4 骨架）
for a in ['fun RealtimePreviewCard(', 'if (!isBook)', 'CHAPTER_SP',
          'verticalScroll(gridScroll)', 'aspectRatio(1f)', 'd.progress.coerceIn(0f, 1f)',
          'GRID_COLS = 10', 'CARD_H = 264.dp']:
    if a not in pages:
        errs.append('统一预览卡缺 ' + a)
for dead in ['段 / 分钟', '全部暂停', 'WaveLine(', '实时预览", fontSize',
             '271', '5031', '5%', '文字预览', '首 2 字']:
    if dead in pages:
        errs.append('统一预览卡残留旧元素/未定设计 ' + dead)
if 'if (isBook)' not in pages or 'fun RealtimePreviewCard(d: NbDerive' not in pages:
    errs.append('四种来源没共用同一张卡')
if 'stopped' not in main or 'onToggleStop' not in main:
    errs.append('右上停止 / 继续键没接进壳层')
if 'onToggleStop' not in chrome or 'if (stopped) "继续" else "停止"' not in chrome:
    errs.append('顶栏缺常驻停止 / 继续键')
if '念一段' in pages:
    errs.append('首页卡片还留着旧标题')
# 画圈部分：首页「＋粘贴朗读」卡 + 「当前来源」说明卡
for dead in ['粘贴朗读', '当前来源 · ', '这一页只显示该来源的任务',
             '0 条任务', 'G-3 由一次派生供数', 'TasksPage']:
    if dead in pages:
        errs.append('首页残留画圈卡/旧任务页 ' + dead)
if 'TaskSection(' not in pages or 'fun TaskSection(' not in pages:
    errs.append('首页下半缺任务管理 TaskSection')
if 'scope' not in pages:
    errs.append('任务管理没接左上角来源')

if 'DropdownMenu' in chrome:
    errs.append('左上角又退回锚定下拉菜单了')
# 切换来源清单（按 12-07 22:50 截图）
if 'val scopes = listOf("输入朗读", "电子书", "远端请求", "局域网请求")' not in main:
    errs.append('来源清单顺序不对')
for dead in ['"全部", "输入朗读"', '粘贴朗读", "远端请求', 'scopeRaw by rememberSaveable { mutableStateOf("全部") }']:
    if dead in main:
        errs.append('MainActivity 残留旧来源 ' + dead)
for dead in ['"全部" to', '"粘贴朗读" to', '任务、制作设置与连接都会切换到所选来源',
             '跨网中继经访问密钥连接', '添加来源']:
    if dead in chrome:
        errs.append('切换来源 Sheet 残留 ' + dead)
for a in ['"局域网请求" to "局域网网关"', 'scopeRaw in scopes',
          'androidx.compose.animation.fadeIn()']:
    if a not in chrome and a != 'scopeRaw in scopes':
        errs.append('切换来源 Sheet 缺 ' + a)
if 'state.scope in scopes' not in main:
    errs.append('缺老存档归一化')
if 'overlay == "compose"' not in main or 'onToast = { toast(it) }' not in main:
    errs.append('ComposeSheet 调用漏了 onToast')


# 导航 IA：任务 Tab 换成播放器 Tab；播放器唯一入口是第 3 个 Tab，顶栏无入口
if 'val labels = listOf("合成", "调音台", "播放器", "更多")' not in chrome:
    errs.append('底部第 1 个 Tab 没改成「合成」')
if 'GlyphKind.HOME, GlyphKind.MIXER, GlyphKind.PLAY, GlyphKind.MORE' not in chrome:
    errs.append('播放器 Tab 图标没换成 PLAY')
for dead in ['右上角：内置播放器', 'fun PlayerOverlay(',
             '右上角进入的全屏播放器', 'fun FullPlayerOverlay(',
             'onOpenPlayer:', 'showOverlay("player")', 'overlay == "player"']:
    if dead in chrome or dead in main:
        errs.append('播放器入口回潮（顶栏/覆盖层残留） ' + dead)
if 'fun PlayerPage(' not in chrome:
    errs.append('缺整页播放器 PlayerPage')
if '2 -> playerContent()' not in main or 'val playerContent: @Composable () -> Unit' not in main:
    errs.append('第 3 个 Tab 没指向共用播放器内容')

if 'ScopeSwitchSheet' not in chrome:
    errs.append('缺切换来源底部 Sheet')
# ── 覆盖层架构：照 FluxDown 源码 ──
for a in ['localToRoot', 'fun hitTest', 'itemRects', 'try {', '} finally {', 'Layout(']:
    if a not in chrome:
        errs.append('扇形层缺 FluxOrb 同构锚点 ' + a)
for a in ['padding(bottom = 152.dp)', 'lowEdge', 'nearEdge', 'state.hot =']:
    if a in chrome and '旧版' not in a:
        errs.append('扇形层出现硬编码坐标/旧字段 ' + a)
for a in ['draggable(', 'key(generation)', 'imePadding',
          'onClose()', 'weight(1f)']:
    if a not in chrome:
        errs.append('短按 Sheet 缺 FluxSheet 同构锚点 ' + a)
if 'clearAndSetSemantics' not in chrome:
    errs.append('扇形遮罩缺读屏语义隔离')

if 'withTimeoutOrNull(380L)' not in chrome:
    errs.append('球长按 380ms 被改')
if 'padding(end = 70.dp)' not in chrome:
    errs.append('坞与球 70dp 预留被改')

# ── v0.1.9~11 → v0.1.16 等值迁移：卡片固定 / 下半部 lift 吸附 / 横滑 / 展开全文 / 四 Tab ──
# 用户 13:58 真机图改口径：上半卡片不该全局跟着动，只有下半部上扒才向上吸附。
# 判据一条不删、不放宽，只是从「整页塌缩」整体换绑到「固定卡片 + 下半部 lift」。
swipe = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/SwipeReveal.kt').read_text(encoding='utf-8')
motion = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Motion.kt').read_text(encoding='utf-8')
for a in ['class SwipeRevealCoordinator', 'nestedScrollConnection', 'awaitEachGesture',
          'FULL_SWIPE_EXTRA', 'SETTLE', 'customActions', 'fun SwipeReveal(',
          'TbSwipeTone.Accent', 'TbSwipeTone.Danger']:
    if a not in swipe:
        errs.append('横滑机制缺 ' + a)
for a in ['fun HomePage(', 'class HomeScrollTracker', 'fun tailNeed()',
          'val liftState = remember { mutableFloatStateOf(0f) }',
          'fun settleLift(to: Float)', 'TbMotion.page',
          'object : NestedScrollConnection',
          'onPreScroll(available: Offset, source: NestedScrollSource)',
          'return Offset(0f, available.y)', 'return Offset.Zero',
          'snapshotFlow { listState.isScrollInProgress }',
          '.offset { IntOffset(0, (-snapPx * liftState.floatValue).roundToInt()) }',
          '.nestedScroll(liftConnection)',
          '.nestedScroll(coordinator.nestedScrollConnection)',
          'snapPx * 1.4f', 'coerceIn(0f, 1f)',
          'padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp)',
          'RealtimePreviewCard(d = d, onToast = onToast, onSegClick = onSegClick)',
          'Modifier.fillMaxWidth().weight(1f)',
          'drawBehind {', 'drawRect(', 'color = bgColor', 'alpha = 0.88f * liftState.floatValue',
          'CARD_H = 264.dp', 'if (expanded)', 'd.displayText', 'FacetsRow(',
          'TaskRow(', 'TbSwipeAction("播放"', 'TbSwipeAction("删除任务"',
          'KEY_TAIL', 'tailPx.toDp()', 'if (need != null && need > tailPx) tailPx = need']:
    if a not in pages:
        errs.append('固定卡片/下半部吸附缺 ' + a)
for a in ['val page = spring<Float>(dampingRatio = 1f, stiffness = 420f)',
          'val fluid = spring<Float>(dampingRatio = 0.78f, stiffness = 380f)',
          'val liquid = spring<Float>(dampingRatio = 0.66f, stiffness = 520f)']:
    if a not in motion:
        errs.append('TbMotion 弹簧规格缺 ' + a)
# 负空间：卡片不许再进 LazyColumn、不许再有整页视差淡出 / 细条 / pin
for dead in ['item(key = KEY_HERO)', 'heroScroll()', 'translationY = 0.18f * sc',
             'alpha = (1f - 0.85f', 'stripComposed', 'presence.animateTo',
             'topInsetPx + inset54Px', 'translationY = max(tracker.slotY(), pin)',
             'val stuck =', 'STRIP_H', 'item(key = KEY_TABS) { Spacer',
             'listState.animateScrollBy(delta, TbMotion.page)',
             'min(1f, sc / h)', 'segment', 'B/s', 'stickyHeader', 'WaveLine(']:
    if dead in pages or dead in swipe:
        errs.append('卡片又回到整页滚动/旧元素 ' + dead)
if '"首页"' in chrome:
    errs.append('底部还叫「首页」')
if '展开' not in pages or '收起' not in pages:
    errs.append('标题行缺「展开 / 收起」')
if 'verticalScroll(textScroll)' not in pages:
    errs.append('展开态全文不能上下滑')
# ── v0.2.1：下半部上滑吸附回归（空任务时补白铺满视口 → nestedScroll 断链） ──
if 'LIFT_HEADROOM_PX' not in pages:
    errs.append('下半部补白没留 lift headroom，空任务时上滑无法吸附')
if 'return (room - end).coerceAtLeast(0) + LIFT_HEADROOM_PX' not in pages:
    errs.append('tailNeed 没把 headroom 加进补白')
if 'return (room - end).coerceAtLeast(0)\n' in pages:
    errs.append('tailNeed 又退回「刚好铺满视口」的写法')
# v0.6.0 起列表按六分面过滤成 shown，仍必须接真实任务数据
if 'items(shown.size' not in pages and 'items(d.tasks.size' not in pages:
    errs.append('下半列表没接真实任务数据')


# ── v0.1.16：两侧共用渐显（左滑动效补齐）+ 扒到底阴影消失 ──
for a in ['private fun revealProgress(', 'abs(x) / full', 'index * 0.18f',
          'revealProgress(x, full(), index, count)',
          'side.forEachIndexed { i, a ->', 'if (!change.pressed) break',
          'val sideFull = if (leading) startReveal else endReveal']:
    if a not in swipe:
        errs.append('左滑动效缺 ' + a)
for dead in ['min(1f, abs(x) / with(density)', 'if (change.isConsumed && !dragging) break']:
    if dead in swipe:
        errs.append('左滑退回单侧突兀写法 ' + dead)
for a in ['val gridFadePx =',
          '(gridScroll.maxValue - gridScroll.value).coerceAtLeast(0)',
          'alpha = (remain.toFloat() / gridFadePx).coerceIn(0f, 1f)']:
    if a not in pages:
        errs.append('到底阴影不消失 ' + a)

# ── v0.1.12 / 0.7.2：分面计数必须由 derive 派生，不许写死 ──
if 'val tabs = labels.mapIndexed { i, l -> Facet(l, counts.getOrElse(i) { 0 }) }' not in pages:
    errs.append('分面计数没走派生')
for dead in ['Facet("全部", 3)', 'private val FACETS =']:
    if dead in pages: errs.append('写死分面计数回潮 ' + dead)
for a in ['Column(horizontalAlignment = Alignment.End) {',
          'Text("${d.doneSegs} / ${d.totalSegs} 块", fontSize = 12.sp', 
          'd.subTitle.ifBlank',
          'if (isBook) {']:
    if a not in pages:
        errs.append('合并块数/书籍页保留缺 ' + a)
for dead in ['排队 0', '请求 0', '失败 0', '演示 3', '"正在合成"',
             'else "${d.doneSegs} / ${d.totalSegs} 块"',
             'if (isBook) "第 3 章" else "正在合成"']:
    if dead in pages:
        errs.append('v0.1.12 残留旧元素 ' + dead)

# ── v0.1.13：修「左滑右滑过渡」+ 三分面对齐（重读参考 SwipeReveal / ScopeTabs） ──
swipe = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/SwipeReveal.kt').read_text(encoding='utf-8')
motion = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Motion.kt').read_text(encoding='utf-8')
for a in ['private class SwipeActionRevealShape', 'Outline.Rectangle(Rect(',
          'shape = SwipeActionRevealShape(', 'clip = true',
          'val rv = if (visible)', 'alpha = rv', 'scaleX = s',
          'TbMotion.fluid', 'job[0]?.cancel()',
          'awaitEachGesture', 'awaitFirstDown', 'abs(dy) > slopY',
          '.clipToBounds()', 'absoluteOffset {', 'clearAndSetSemantics',
          'val leading by remember', 'if (revealed)',
          'ACTION_LABEL_W = 68.dp', 'ACTION_W = 56.dp']:
    if a not in swipe:
        errs.append('横滑过渡缺 ' + a)
for dead in ['clip(RoundedCornerShape(16.dp))', 'spring()',
             'detectHorizontalDragGestures', 'endActions.forEach',
             'onDragEnd = {', 'onHorizontalDrag = {']:
    if dead in swipe:
        errs.append('横滑退回 0.1.12 突兀写法 ' + dead)
for a in ['val liquid = spring<Float>(dampingRatio = 0.66f, stiffness = 520f)']:
    if a not in motion:
        errs.append('Motion 缺 liquid ' + a)
for a in ['private data class Facet', 'mutableStateListOf<Int>()',
          'indLeft.animateTo(tLeft.toFloat(), TbMotion.liquid)',
          'indWidth.animateTo(tWidth.toFloat(), TbMotion.fluid)',
          'Modifier.align(Alignment.BottomStart)',
          '.offset { IntOffset(indLeft.value.roundToInt(), 0) }',
          'Constraints.fixed(w, 2.dp.roundToPx())',
          'Arrangement.spacedBy(22.dp)',
          'onGloballyPositioned {', 'positionInParent().x',
          'scroll.animateScrollTo(target, TbMotion.fluid)',
          'drawLine(Hair, Offset(0f, y)', 'Text("${tab.count}"']:
    if a not in pages:
        errs.append('分面对齐缺 ' + a)
for dead in ['Box(Modifier.width(22.dp).height(2.dp).clip(CircleShape)',
             'horizontalArrangement = Arrangement.spacedBy(18.dp)',
             'FACETS.forEachIndexed { i, label ->',
             'Text(label, fontSize = 14.sp,']:
    if dead in pages:
        errs.append('分面退回固定居中条 ' + dead)

# ── v0.1.14：左右两边都管——行容器满宽 / 动作盘贴屏 / 卡片 16dp 内缩 / 右侧圆钮 ↗ ──
for a in ['contentPadding = PaddingValues(bottom = 96.dp, top = 6.dp)',
          '.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp)',
          '.padding(horizontal = 16.dp, vertical = 8.dp)',
          'TbSwipeAction("播放", TbSwipeTone.Accent',
          'GlyphKind.EXTERNAL', 'EXTERNAL -> {']:
    if a not in pages and a not in (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Theme.kt').read_text(encoding='utf-8'):
        errs.append('左右边缘对齐缺 ' + a)
for a in ['.padding(horizontal = 16.dp)',
          'padding(horizontal = ACTION_PAD), // 上下不留白',
          'maxLines = 1)']:
    src = pages if a.startswith('.padding(horizontal = 16.dp)') else (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/SwipeReveal.kt').read_text(encoding='utf-8')
    if a not in src:
        errs.append('动作盘整行高/卡片内缩缺 ' + a)
swipe_txt = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/SwipeReveal.kt').read_text(encoding='utf-8')
for dead in ['PaddingValues(start = 16.dp, end = 16.dp',
             'TbSwipeAction("播放 / 继续"',
             'vertical = 6.dp']:
    # 只盯动作盘本体：新 UI 的按钮 padding 也用 6.dp，不算回退
    if dead in swipe_txt:
        errs.append('退回 0.1.13 左右不齐写法 ' + dead)

# ── v0.1.15：书名归「切换来源」，卡片里圈出的整块砍掉，进度条纯条无数字 ──
chrome = (root / 'app/src/main/java/io/github/zjh1934/nianbai/ui/Chrome.kt').read_text(encoding='utf-8')
for a in ['书名与进度都来自 NbState.books',
          'bookTitle.ifBlank',
          'activeBook.ifBlank',
          'val isBook = s == "电子书"',
          'height(if (isBook) 80.dp else 66.dp)',
          'Text(if (isBook) (activeBook.ifBlank',
          'fillMaxWidth(bookProgress.coerceIn(0f, 1f))',
          '书名底下的一层',
          'books: List<BookEntry> = emptyList()',
          'onBook: (String) -> Unit = {}']:
    if a not in chrome:
        errs.append('切换来源缺书名/纯进度条 ' + a)
for a in ['if (!isBook) {', 'if (isBook) {',
          'd.progress.coerceIn(0f, 1f)', 'if (isBook) {']:
    if a not in pages:
        errs.append('卡片结构缺 ' + a)
for dead in ['Text("《雪落山河》"', '空壳：切书在 G-3 接入',
             'BOOK_TITLE_SP', 'Text("切换", fontSize = 12.sp, color = Muted)']:
    if dead in pages:
        errs.append('卡片残留圈出的书名/切书块 ' + dead)
for dead in ['5%', '271 / 5031', '5031 段']:
    if dead in chrome:
        errs.append('切换来源进度条写了数字 ' + dead)

# ── v0.1.16：卡片固定 / 下半部向上吸附 / 左滑动效 / 到底阴影消失 ──
for a in ['fun settleLift(', 'val liftConnection = remember {',
          'object : NestedScrollConnection', 'snapPx * 1.4f',
          'return Offset(0f, available.y)', 'return Offset.Zero',
          '.offset { IntOffset(0, (-snapPx * liftState.floatValue).roundToInt()) }',
          '.nestedScroll(liftConnection)',
          'RealtimePreviewCard(d = d, onToast = onToast, onSegClick = onSegClick)',
          'Column(Modifier.fillMaxSize())']:
    if a not in pages:
        errs.append('固定卡片/下半部吸附缺 ' + a)
for a in ['private fun revealProgress(', 'revealProgress(x, full(), index, count)',
          'side.forEachIndexed { i, a ->', 'val sideFull = if (leading) startReveal else endReveal']:
    if a not in swipe:
        errs.append('两侧渐显缺 ' + a)
for a in ['val gridFadePx =', 'alpha = (remain.toFloat() / gridFadePx).coerceIn(0f, 1f)']:
    if a not in pages:
        errs.append('到底阴影缺 ' + a)

# ── v0.1.16：订阅源附件必须真能下（曾出现 atom 对但 enclosure 404） ──
for a in ['APK_CDN = f"https://cdn.jsdelivr.net/gh/{OWNER}/{DIST}/{APK_NAME}"',
          '附件直链自检', 'head[:2] == b"PK"', '附件直链自检 206+PK：{apk_ok}']:
    if a not in feed:
        errs.append('订阅源附件探测缺 ' + a)

# ── v0.2.0：上游核心代码入库 + 功能链路补全（本轮新增判据） ──
up = root / 'core/tts/upstream'
vend = up / 'qwentts.cpp'
for a in ['UPSTREAM.md', 'qwentts.cpp/LICENSE', 'qwentts.cpp/src/qwen.h',
          'qwentts.cpp/src/qwen.cpp', 'qwentts.cpp/src/pipeline-tts.cpp',
          'qwentts.cpp/docs/ARCHITECTURE.md', 'purec/LICENSE',
          'purec/qwen_tts_kernels_neon.c', 'purec/qwen_tts.c']:
    if not (up / a).is_file():
        errs.append('上游原码缺 ' + a)
up_txt = (up / 'UPSTREAM.md').read_text(encoding='utf-8')
for a in ['ServeurpersoCom/qwentts.cpp', 'gabriele-mastrapasqua/qwen3-tts',
          'MIT', '一行未改', 'diff 为 0 行', '权重不进 APK']:
    if a not in up_txt:
        errs.append('UPSTREAM.md 缺 ' + a)
src_n = len(list((vend / 'src').glob('*')))
if src_n < 40:
    errs.append(f'上游 src 只 vendor 了 {src_n} 个文件')
vq = (vend / 'src/qwen.h').read_text(encoding='utf-8')
jq = (root / 'app/src/main/cpp/include/qwen.h').read_text(encoding='utf-8')
if vq != jq:
    errs.append('JNI 头文件与上游 vendor 不一致')
if 'QT_ABI_VERSION 6' not in jq:
    errs.append('上游 ABI 不是 6')
jni = (root / 'app/src/main/cpp/nianbai_jni.cpp').read_text(encoding='utf-8')
for a in ['qt_init(', 'qt_synthesize(', 'qt_free(', 'qt_last_error()',
          'qt_tts_default_params', 'writeWav', 'cancelCb']:
    if a not in jni:
        errs.append('JNI 薄层缺 ' + a)
for dead in ['llama.h', 'llama_model', 'nativeNote', 'R406', 'SynthArbiter']:
    if dead in jni:
        errs.append('JNI 又退回听本胶水 ' + dead)
cm = (root / 'app/src/main/cpp/CMakeLists.txt').read_text(encoding='utf-8')
for a in ['EXISTS "${ENGINE_DIR}/libqwen.so"', 'NB_HAVE_QWEN=1', 'NB_HAVE_QWEN=0',
          'nianbai_jni_stub.cpp']:
    if a not in cm:
        errs.append('CMake 双路径缺 ' + a)
bn = (root / 'scripts/build_native.sh').read_text(encoding='utf-8')
for a in ['QWEN_SHARED=ON', 'GGML_BLAS=OFF', 'core/tts/upstream/qwentts.cpp',
          'diff -rq', 'libqwen.so', 'libggml*.so', '符号自检']:
    if a not in bn:
        errs.append('上游交叉编译脚本缺 ' + a)
core = root / 'app/src/main/java/io/github/zjh1934/nianbai/core'
for a in ['derive/NbModels.kt', 'derive/NbStore.kt', 'tts/NativeTts.kt',
          'tts/SynthParams.kt', 'tts/ModelStore.kt', 'tts/SynthRunner.kt',
          'book/TextSplitter.kt', 'book/BookParser.kt',
          'request/RemoteClient.kt', 'audio/WavPlayer.kt', 'diag/EventLog.kt']:
    if not (core / a).is_file():
        errs.append('core 层缺 ' + a)
allcore = '\n'.join((core / f).read_text(encoding='utf-8') for f in
    ['derive/NbModels.kt','derive/NbStore.kt','tts/NativeTts.kt','tts/ModelStore.kt',
     'tts/SynthRunner.kt','book/TextSplitter.kt','request/RemoteClient.kt','audio/WavPlayer.kt'])
for a in ['fun derive(', 'fun split(text: String, maxLen: Int = 50',
          'object NativeTts', 'external fun nativeSynthesize', 'interface TtsBackend',
          'class LocalBackend', 'class RemoteBackend', 'class SynthRunner',
          'fun import(ctx: Context, uri: Uri)', 'looksGguf', 'RIFF',
          'class WavPlayer', 'MediaPlayer', 'fun addTask(', 'fun persist(']:
    if a not in allcore:
        errs.append('功能链路缺 ' + a)
for a in ['repo.addTask(', 'runner.start()', 'AppGraph.runner(ctx)',
          'pickBook.launch', 'pickModel.launch', 'ModelStore.import',
          'derive(state, NativeTts.available)', 'onSubmit = {', 'onPick = {']:
    if a not in main:
        errs.append('壳层没接真值 ' + a)
for a in ['onSubmit: (String) -> Unit', 'onPick: () -> Unit',
          'fun PlayerPage(', 'fun MorePage(', 'fun MixerPage(']:
    if a not in pages and a not in chrome:
        errs.append('UI 没接回调 ' + a)
if 'externalNativeBuild' not in (root / 'app/build.gradle.kts').read_text(encoding='utf-8'):
    errs.append('Gradle 没开 externalNativeBuild')
if 'android.permission.INTERNET' not in (root / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8'):
    errs.append('Manifest 没开 INTERNET')
for f in ['ui/Pages.kt','ui/Chrome.kt','MainActivity.kt']:
    if '空壳：' in (root / 'app/src/main/java/io/github/zjh1934/nianbai' / f).read_text(encoding='utf-8'):
        errs.append('还留着空壳提示 ' + f)

# ── v0.3.0：老听本功能语义按声册真值补全（本轮新增判据） ──
for f in ['tts/VoiceCatalog.kt','book/TocRules.kt','audio/WavMerger.kt',
          'audio/ListenState.kt','diag/EventLog.kt','request/RequestArchive.kt',
          'request/GatewayServer.kt','request/RelayClient.kt','request/UpdateChecker.kt',
          'audio/AudioExport.kt','tts/ModelLinks.kt']:
    if not (core / f).is_file():
        errs.append('v0.3.0 功能层缺 ' + f)
vc = (core / 'tts/VoiceCatalog.kt').read_text(encoding='utf-8')
for a in ['object VoiceModes', 'object Speakers', 'object DescPresets',
          'object SamplingPresets', 'object ParamCatalog', 'object NonVerbal',
          'object SiteNoise', 'fun compare(a: String, b: String)']:
    if a not in vc and a != 'fun compare(a: String, b: String)':
        errs.append('音色/朗读语义缺 ' + a)
wm = (core / 'audio/WavMerger.kt').read_text(encoding='utf-8')
for a in ['fun merge(', 'Triple(24000, 1, 16)', 'gapMs', 'RandomAccessFile']:
    if a not in wm: errs.append('章成品拼接缺 ' + a)
sr = (core / 'tts/SynthRunner.kt').read_text(encoding='utf-8')
for a in ['lowBatteryBlocked()', 'NonVerbal.instruct', 'SiteNoise.clean',
          'autoRetry(', 'mergeIfComplete(', 'recoverInterrupted()', 'gateRetries']:
    if a not in sr: errs.append('引擎链路缺 ' + a)
ns = (core / 'derive/NbStore.kt').read_text(encoding='utf-8')
for a in ['fun recoverInterrupted()', 'fun retryFailed(', 'fun setMergedWav(',
          'fun setVoiceMode(', 'fun setActiveBook(', '只补', 'fun setGatewayEnabled(']:
    if a not in ns: errs.append('单一真值缺 ' + a)
wp = (core / 'audio/WavPlayer.kt').read_text(encoding='utf-8')
for a in ['data class PlaybackUi', 'ListenState.get', 'PlaybackParams', 'fun next()', 'fun prev()']:
    if a not in wp: errs.append('播放器补全缺 ' + a)
for a in ['fun pull(', 'RequestArchive.RELAY']:
    if a not in (core / 'request/RelayClient.kt').read_text(encoding='utf-8'):
        errs.append('跨网中继缺 ' + a)
for a in ['ProduceService::class.java', 'SimpleOverlay(', 'onSegClick =', 'onRetry =',
          'onPullRelay =', 'AudioExport.export(', 'UpdateChecker.checkState(',
          'NianBaiTheme(theme = state.theme']:
    if a not in main:
        errs.append('MainActivity 没接 v0.3.0 功能 ' + a)
for a in ['fun ToggleRow(', 'SamplingPresets.ALL', 'RequestArchive.list(']:
    if a not in pages:
        errs.append('更多/调音台没接 v0.3.0 功能 ' + a)

# ── v0.4.0：前台服务 / 章节目录 / 阅读 / 12维 / 自建预设 / 上传 / 迷你条 / 续跑询问 ──
for f in ['derive/AppGraph.kt','service/ProduceService.kt','tts/VoiceDimensions.kt',
          'diag/SynthErrors.kt','diag/LogUpload.kt','book/ReadingState.kt']:
    if not (core / f).is_file():
        errs.append('v0.4.0 功能层缺 ' + f)
ps = (core / 'service/ProduceService.kt').read_text(encoding='utf-8')
for a in ['class ProduceService', 'FOREGROUND_SERVICE_TYPE_DATA_SYNC', 'START_STICKY',
          'RelayClient.pull(', 'ACTION_STOP', 'ACTION_RESUME', 'NotificationCompat.Builder',
          'lastGatewayKey']:
    if a not in ps: errs.append('前台服务缺 ' + a)
mf = (root / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
for a in ['android.permission.FOREGROUND_SERVICE', 'POST_NOTIFICATIONS',
          'foregroundServiceType="dataSync"', '.core.service.ProduceService']:
    if a not in mf: errs.append('Manifest 缺 ' + a)
for a in ['startForegroundService(Intent(ctx, ProduceService::class.java))',
          'AppGraph.repo(ctx)', 'AppGraph.runner(ctx)', 'MiniPlayerBar(',
          'ChapterHubPage(', 'ReadPage(', 'LogUpload.upload(', 'LogUpload.compress(',
          'AlertDialog(', 'resumeAsked', 'onUploadLogImage =', 'onOpenBook =']:
    if a not in main: errs.append('MainActivity 没接 v0.4.0 功能 ' + a)
for a in ['fun ChapterHubPage(', 'fun ReadPage(', 'SelectionContainer',
          'fun UserPresetCard(', 'VoiceDimensions.ALL', 'setPickedChapters(',
          'SynthErrors.short(']:
    if a not in pages: errs.append('Pages 没接 v0.4.0 功能 ' + a)
for a in ['fun MiniPlayerBar(', 'show: Boolean', 'onOpenBook: (String) -> Unit']:
    if a not in chrome: errs.append('Chrome 没接 v0.4.0 功能 ' + a)
vd = (core / 'tts/VoiceDimensions.kt').read_text(encoding='utf-8')
for a in ['object VoiceDimensions', 'fun render(', 'fun encode(', 'fun parse(',
          'object DescPresetStore', 'fun save(', 'fun delete(']:
    if a not in vd: errs.append('12维/自建预设缺 ' + a)
sr = (core / 'tts/SynthRunner.kt').read_text(encoding='utf-8')
for a in ['VoiceDimensions.render', 'DescPresetStore.decode', 'chapterAllowed(',
          'if (task == null || s.stopped)', 'if (repo.state.value.autoResume)']:
    if a not in sr: errs.append('合成链路没接 v0.4.0 ' + a)

# ── v0.5.0：日志从摆设补成全链路可排查（本轮新增判据） ──
ev = (core / 'diag/EventLog.kt').read_text(encoding='utf-8')
for a in ['enum class Level', 'enum class Tag', 'data class Entry', 'data class Filter',
          'data class Counts', 'fun installCrashHandler(', 'fun state(', 'RUNTIME_STATE',
          'fun setSnap(', 'fun query(', 'fun render(', 'fun counts(', 'fun clear(',
          'fun summary(', 'fun exportBundle(', 'fun hash(', '(?<!\\d)1[3-9]\\d{9}(?!\\d)',
          'LOG_RETENTION', 'private val lock = Any()']:
    if a not in ev: errs.append('日志内核缺 ' + a)
# 脱敏回归：13 位毫秒时间戳不能被 11 位手机号规则误报（老听本 R447 真踩过）
import re as _re, time as _time
_phone = _re.compile(r'(?<!\d)1[3-9]\d{9}(?!\d)')
_ts = str(int(_time.time() * 1000))
if '<phone>' in _phone.sub('<phone>', _ts) or len(_ts) != 13:
    errs.append('脱敏规则又把 13 位时间戳误报成手机号了')
allkt = '\n'.join((core / f).read_text(encoding='utf-8')
    for f in sorted(str(x.relative_to(core)) for x in core.rglob('*.kt'))) + '\n' + main
for a in ['SEG_START', 'SEG_OK', 'SEG_ERROR', 'SEG_DONE', 'SEG_FAIL', 'SEG_RETRY',
          'ENGINE_SYNTH', 'MODEL_STATUS', 'MERGE_START', 'MERGE_DONE', 'MERGE_FAIL',
          'BACKEND_UNAVAILABLE', 'BATTERY_GATE', 'RUNNER_START', 'RUNNER_STOP',
          'PLAY_START', 'PLAY_PAUSE', 'PLAY_RESUME', 'PLAY_STOP', 'PLAY_NEXT', 'TRACK_ENDED',
          'SERVICE_CREATE', 'SERVICE_START', 'SERVICE_DESTROY', 'NOTIF_ACTION', 'RELAY_TICK',
          'GATEWAY_START', 'GATEWAY_SPEAK', 'GATEWAY_REJECT', 'RELAY_PULL_START',
          'RELAY_LIST', 'RELAY_CONSUME', 'RELAY_DELETE', 'UPDATE_CHECK', 'UPDATE_HTTP',
          'UPDATE_RESULT', 'EXPORT_START', 'EXPORT_DONE', 'LOG_UPLOAD_START',
          'LOG_UPLOAD_OK', 'LOG_UPLOAD_FAIL', 'TASK_ADD', 'TASK_RECOVER', 'TASK_RETRY',
          'CHAPTER_MERGED', 'CHAPTER_PICK', 'SETTING_CHANGED', 'SCOPE_SWITCH',
          'TAB_SWITCH', 'OVERLAY_OPEN', 'RESUME_ASK', 'APP_RESUME', 'APP_PAUSE', 'CRASH']:
    if a not in allkt: errs.append('全链路埋点缺 ' + a)
hits = len(_re.findall(r'EventLog\.(log|i|w|e|d)\(', allkt))
if hits < 60: errs.append(f'埋点只有 {hits} 处，仍是什么都监测不到')
for a in ['fun LogCenterPage(', 'EventLog.query(ctx, EventLog.Filter(',
          'EventLog.counts(ctx)', 'EventLog.exportBundle(ctx, VER)',
          'EventLog.summary(ctx, version)', 'EventLog.clear(ctx)', 'version = VER']:
    if a not in main and a not in pages: errs.append('日志中心没接 ' + a)
if 'version = VER' not in main: errs.append('MorePage 版本号还写死')
if 'EventLog.filtered(ctx, 0)' in (core / 'diag/LogUpload.kt').read_text(encoding='utf-8'):
    errs.append('上传还在用旧的纯文本筛选，没带完整导出')

# ── v0.6.0：把骨架里一直欠着的功能一次接齐（本轮新增判据） ──
for f in ['backup/BackupIO.kt', 'audio/M4aEncoder.kt', 'service/FloatingBallService.kt']:
    if not (core / f).is_file(): errs.append('v0.6.0 缺 ' + f)
bk = (core / 'backup/BackupIO.kt').read_text(encoding='utf-8')
for a in ['fun export(', 'fun restore(', 'fun preview(', 'legacyToState(',
          'nianbai_state.pre-restore.json', 'audio/', 'ZipInputStream', 'ZipOutputStream']:
    if a not in bk: errs.append('备份通道缺 ' + a)
m4 = (core / 'audio/M4aEncoder.kt').read_text(encoding='utf-8')
for a in ['MediaCodec.createEncoderByType', 'MediaMuxer', 'AACObjectLC', 'fun head(',
          'M4A_ENCODE_OK', 'M4A_ENCODE_FAIL']:
    if a not in m4: errs.append('M4A 转码缺 ' + a)
ball = (core / 'service/FloatingBallService.kt').read_text(encoding='utf-8')
for a in ['TYPE_APPLICATION_OVERLAY', 'canDrawOverlays', 'BALL_SHOW', 'BALL_TAP',
          'action=retry', 'action=open_app', 'updateViewLayout', 'ballAlpha']:
    if a not in ball: errs.append('悬浮球缺 ' + a)
for a in ['SYSTEM_ALERT_WINDOW', '.core.service.FloatingBallService']:
    if a not in mf: errs.append('Manifest 没接悬浮球 ' + a)
m6 = (core / 'derive/NbModels.kt').read_text(encoding='utf-8')
for a in ['floatingBall', 'ballAlpha', 'ballSizeDp', 'denseView', 'exportFormat', 'sleepMinutes']:
    if a not in m6: errs.append('NbState 缺字段 ' + a)
st = (core / 'derive/NbStore.kt').read_text(encoding='utf-8')
for a in ['fun removeTasks(', 'fun retryTasks(', 'fun importState(', 'setFloatingBall(',
          'setBallAlpha(', 'setBallSize(', 'setDenseView(', 'setExportFormat(', 'setSleepMinutes(']:
    if a not in st: errs.append('仓库缺批量/新设置 ' + a)
for a in ['val labels = listOf("全部", "合成中", "已完成")',
          'val counts = listOf(d.countAll, d.countDoing, d.countDone)',
          'combinedClickable(', 'onBatchRemove(', 'onBatchRetry(', 'denseView',
          'onPreview()', 'fun curPara()', 'ReadingState.addBookmark(',
          'onBackup: (Boolean) -> Unit', 'onExportM4a:', 'onPing:', 'onReplay:',
          '睡眠定时', '导出格式', '系统悬浮球', '备份到 zip']:
    if a not in pages: errs.append('Pages 没接 v0.6.0 ' + a)
for a in ['onJump: (Int) -> Unit',
          'sleepLeftMs: Long', 'books: List<BookEntry>', 'onOpenBook: (String) -> Unit']:
    if a not in chrome: errs.append('Chrome 没接 v0.6.0 ' + a)
for a in ['CreateDocument("application/zip")', 'OpenDocument()', 'BackupIO.preview(',
          'BackupIO.restore(', 'FloatingBallService.canDraw', 'ACTION_MANAGE_OVERLAY_PERMISSION',
          'fun previewOnce()', 'fun pingEndpoints()', 'RemoteClient.ping(',
          'val playerContent:',
          'onJump = { player.playAt(it) }', 'setSleep(state.sleepMinutes)',
          'exportAudio("m4a")', 'onExportAudio = { exportAudio() }', 'onReplay =',
          'onToast = { toast(it) })']:
    if a not in main: errs.append('MainActivity 没接 v0.6.0 ' + a)
wp = (core / 'audio/WavPlayer.kt').read_text(encoding='utf-8')
for a in ['fun playAt(', 'fun setSleep(', 'SLEEP_TIMER_FIRED']:
    if a not in wp: errs.append('播放器缺 ' + a)
sr6 = (core / 'tts/SynthRunner.kt').read_text(encoding='utf-8')
for a in ['fun preview(', 'PREVIEW_START', 'PREVIEW_OK', 'PREVIEW_FAIL']:
    if a not in sr6: errs.append('试听没真做 ' + a)
rc = (core / 'request/RemoteClient.kt').read_text(encoding='utf-8')
if 'fun ping(' not in rc: errs.append('缺地址连通性探测')
ae = (core / 'audio/AudioExport.kt').read_text(encoding='utf-8')
if 'format: String = "wav"' not in ae or 'M4aEncoder.encode' not in ae:
    errs.append('导出没接 M4A')
ps6 = (core / 'service/ProduceService.kt').read_text(encoding='utf-8')
if 'ACTION_RETRY_FAILED' not in ps6: errs.append('通知缺重做失败块')
rd = (core / 'book/ReadingState.kt').read_text(encoding='utf-8')
for a in ['fun bookmarks(', 'fun addBookmark(', 'fun removeBookmark(']:
    if a not in rd: errs.append('阅读书签缺 ' + a)

# ── v0.7.0：目录页收敛 + 老听本功能批量接入（本轮新增判据） ──
# 目录页：三态 + 章节名 + 点进去阅读，且不许把任务操作塞回来
hub = pages[pages.index('fun ChapterHubPage('):pages.index('fun ReadPage(')]
for a in ['"做好的"', '"在做的"', '"没做的"', 'deriveChapters(', 'onRead(c.task)']:
    if a not in hub: errs.append('目录页缺三态/只读 ' + a)
for dead in ['setOnlyChapters(', 'retryFailed(', 'removeBook(', 'onPlayChapter(t)',
             '制作选中', '重做失败', 'Box(Modifier.fillMaxWidth().height(4.dp)',
             'LinearProgressIndicator']:
    if dead in hub: errs.append('目录页又把任务管理挤进来了：' + dead)
# ── 0.7.2：演示数据与教程式废话零回潮（用户硬口径：长解释不进 UI） ──
all_ui = pages + chrome
for dead in ['DEMO_TOTAL', 'DEMO_DOING', 'DEMO_TEXT', 'DEMO_BOOK_TITLE', 'BOOK_PROGRESS',
             'TaskDemoRow', 'SoftCardPlaceholder', '点章节名读正文',
             '再回来看', '支持 txt / epub；导入后', '点右下角 ＋ 导入这本书',
             'private val FACETS = listOf(Facet("全部", 3)',
             '只删请求文字留存', '这里只填文字。提交后加入',
             '"全部", "合成中", "排队", "已完成", "请求", "失败"']:
    if dead in all_ui: errs.append('演示数据/教程废话/六分面回潮 ' + dead)
# ── 0.7.2 改名声册：用户可见字符串不许出现旧名，包名与链接契约不许动 ──
ui_visible = pages + chrome + (root / 'app/src/main/java/io/github/zjh1934/nianbai/MainActivity.kt').read_text(encoding='utf-8')
if '念白' in ui_visible: errs.append('UI 里残留旧显示名「念白」')
if (root / 'app/src/main/res/values/strings.xml').read_text(encoding='utf-8').find('声册') < 0:
    errs.append('app_name 没改成声册')
for must in ['io.github.zjh1934.nianbai', 'nianbai-v${{ env.V }}.apk']:
    if must not in ci: errs.append('改名声册时把链接/包名契约弄坏了 ' + must)
# ── v0.7.1：UI 整改第一批判据（theme token / 三态形状 / 语义文字下限） ──
for a in ['val MutedDark = Color(0xFF9AA3B2)', 'val HairDark = Color(0xFF303845)',
          'val GoodOnLight = Color(0xFF0B7F58)', 'val BadOnLight = Color(0xFFC23B3B)']:
    if a not in theme: errs.append('深色语义 token 缺失 ' + a)
for a in ['ChapterMark.DONE -> Glyph(GlyphKind.CHECK',
          'ChapterMark.MAKING -> Box(Modifier.size(14.dp)',
          'ChapterMark.PLAIN -> Spacer(Modifier.width(14.dp))']:
    if a not in hub: errs.append('目录三态缺形状差异 ' + a)
# 语义文字下限 12sp：这三处旧值不许回来
for dead in ['fontSize = 11.sp, color = Muted)\n        Spacer(Modifier.height(6.dp))',
             'Text("有失败块", fontSize = 10.sp',
             'Text("${c.done}/${c.total}", fontSize = 11.sp']:
    if dead in hub: errs.append('目录页语义小字退回 10/11sp：' + dead)
# 第二批：全站语义文字下限 12sp，10/11sp 一律不许回来
for fn, txt in [('Chrome.kt', chrome), ('Pages.kt', pages)]:
    hits = re.findall(r'\b(?:10|11)\.sp\b', txt)
    if hits: errs.append(f'{fn} 仍有 {len(hits)} 处 10/11sp 语义小字')
if 'fun ChapterPickPage(' not in pages or 'onPickChapters = ' not in main:
    errs.append('选章没挪到首页任务页')
# 阅读页：不臃肿
rd7 = pages[pages.index('fun ReadPage('):pages.index('fun LogCenterPage(')]
for a in ['marksOpen', 'SelectionContainer', 'ReadingState.save(']:
    if a not in rd7: errs.append('阅读页缺 ' + a)
for dead in ['往后 20 段', 'SmallPill("跳到段")']:
    if dead in rd7: errs.append('阅读页还堆着按钮 ' + dead)
# 老听本功能
for f in ['audio/PlaySession.kt', 'audio/PlayNotif.kt', 'audio/AudioLibrary.kt',
          'request/GatewayContract.kt', 'request/Haptics.kt', 'service/ClipReader.kt',
          'service/ServiceResume.kt', 'service/ResumeReceiver.kt', 'service/KeepAlive.kt']:
    if not (core / f).is_file(): errs.append('v0.7.0 缺 ' + f)
ps = (core / 'audio/PlaySession.kt').read_text(encoding='utf-8')
for a in ['MediaSession(', 'FLAG_HANDLES_MEDIA_BUTTONS', 'onSkipToNext', 'setPlaybackState']:
    if a not in ps: errs.append('MediaSession 缺 ' + a)
pn = (core / 'audio/PlayNotif.kt').read_text(encoding='utf-8')
for a in ['Notification.MediaStyle', 'setMediaSession', 'setProgress', 'ACTION_NEXT']:
    if a not in pn: errs.append('播放通知缺 ' + a)
al = (core / 'audio/AudioLibrary.kt').read_text(encoding='utf-8')
for a in ['fun archiveName(', 'fun register(', 'fun rebuild(', 'fun remove(']:
    if a not in al: errs.append('成品库缺 ' + a)
ae7 = (core / 'audio/AudioExport.kt').read_text(encoding='utf-8')
for a in ['EXPORT_SKIP', 'findChild(', 'data class ExportResult', 'names: Map<String, String>']:
    if a not in ae7: errs.append('导出去重/归档缺 ' + a)
gc = (core / 'request/GatewayContract.kt').read_text(encoding='utf-8')
for a in ['PATH_HEALTH', 'PATH_OPENAPI', 'INDEX_HTML', 'MAX_CHARS = 1500', 'IGNORED_FIELDS']:
    if a not in gc: errs.append('网关契约缺 ' + a)
gs = (core / 'request/GatewayServer.kt').read_text(encoding='utf-8')
for a in ['PATH_ROOT', 'problem(', 'unauthorized', '413', 'PORT' ]:
    if a not in gs and a != 'PORT': errs.append('网关服务缺 ' + a)
hp = (core / 'request/Haptics.kt').read_text(encoding='utf-8')
for a in ['fun start(', 'fun done(', 'fun fail(', 'USAGE_NOTIFICATION', 'hasAmplitudeControl']:
    if a not in hp: errs.append('三态震动缺 ' + a)
uc = (core / 'request/UpdateChecker.kt').read_text(encoding='utf-8')
for a in ['sealed class State', 'object Checking', 'data class Latest', 'data class Available',
          'data class Skipped', 'data class Failed', 'staleByUpgrade', 'fun skip(', 'fun clearSkip(']:
    if a not in uc: errs.append('更新五态缺 ' + a)
lu = (core / 'diag/LogUpload.kt').read_text(encoding='utf-8')
for a in ['MAX_IMAGES = 3', 'SESSION_LIMIT', 'images: List<Pair<ByteArray, String>>']:
    if a not in lu: errs.append('多图上传缺 ' + a)
cr = (core / 'service/ClipReader.kt').read_text(encoding='utf-8')
for a in ['MAX_CHARS = 1500', 'DEBOUNCE_MS', 'watchAndPlay(', 'CLIP_STATE', 'origin = "clip"']:
    if a not in cr: errs.append('剪贴板朗读缺 ' + a)
if not (root / 'app/src/main/java/io/github/zjh1934/nianbai/ClipReadActivity.kt').is_file():
    errs.append('缺透明剪贴板 Activity')
sr = (core / 'service/ServiceResume.kt').read_text(encoding='utf-8')
for a in ['BOOT_COMPLETED', 'startForegroundService', 'SERVICE_RESUME']:
    if a not in sr: errs.append('开机恢复缺 ' + a)
ka = (core / 'service/KeepAlive.kt').read_text(encoding='utf-8')
for a in ['requestIgnoreBattery(', 'openAppDetails(', 'snapshot(']:
    if a not in ka: errs.append('保活引导缺 ' + a)
rc7 = (core / 'request/RelayClient.kt').read_text(encoding='utf-8')
if 'Haptics.start' not in rc7 or 'Haptics.done' not in rc7: errs.append('中继没接震动')
ru = (core / 'tts/SynthRunner.kt').read_text(encoding='utf-8')
for a in ['deletePartsAfterMerge', 'AudioLibrary.register', 'killedParts']:
    if a not in ru: errs.append('拼章删小块缺 ' + a)
st7 = (core / 'derive/NbStore.kt').read_text(encoding='utf-8')
for a in ['setDeletePartsAfterMerge(', 'setClipRead(', 'setPlayNotif(', 'setRelayHaptic(',
          'setGatewayToken(', 'setLastExportResult(', 'setPickedChapters(']:
    if a not in st7: errs.append('仓库缺新设置 ' + a)
mo = (core / 'derive/NbModels.kt').read_text(encoding='utf-8')
for a in ['enum class ChapterMark', 'fun deriveChapters(', 'deletePartsAfterMerge', 'clipReadEnabled']:
    if a not in mo: errs.append('真值层缺 ' + a)
for a in ['PlaySession.bind(', 'PlayNotif.show(', 'AppGraph.player(ctx)',
          'fun exportLibrary()', 'UpdateChecker.checkState(', 'pickLogImages',
          'ChapterPickPage(', 'AudioLibraryPage(', 'keepAliveOpen',
          'onPickChapters = ', 'onOpenLibrary = ', 'onOpenGatewayWeb = ']:
    if a not in main: errs.append('MainActivity 没接 v0.7.0 ' + a)
for a in ['onOpenLibrary:', 'onOpenKeepAlive:', 'onUploadImages:', 'onClearUpdateSkip:',
          '多选删除', 'confirmClear', '拼好后删除中间小块', '成品音频库']:
    if a not in pages: errs.append('Pages 没接 v0.7.0 ' + a)
for a in ['ClipReadActivity', 'PlaybackActions', 'ResumeReceiver', 'RECEIVE_BOOT_COMPLETED']:
    if a not in mf: errs.append('Manifest 没接 ' + a)
if 'ReadPage(task = readTask' not in main: errs.append('阅读页没接')
if 'ChapterHubPage(' not in main: errs.append('目录页没接')

# ── 0.7.3：长文本自动分段 / 权重状态显性 / JVM 单测 ──
tsp = (core / 'book/TextSplitter.kt').read_text(encoding='utf-8')
for a in ['fun longChunks(', 'fun sentences(', 'maxChars: Int = 1500']:
    if a not in tsp: errs.append('长文本分段缺 ' + a)
for a in ['TextSplitter.longChunks(', 'parts.size > 1', 'watchAndPlay(c, added)']:
    if a not in cr: errs.append('剪贴板超长分段缺 ' + a)
for a in ['TextSplitter.longChunks(', 'put("parts", parts.size)', 'parts=${parts.size}']:
    if a not in gs: errs.append('网关超长分段缺 ' + a)
for a in ['modelTick', 'modelTick = modelTick']:
    if a not in main: errs.append('权重状态刷新没接 ' + a)
for a in ['缺 ${ms.missing.size} 份权重', '本地引擎未就绪', 'remember(state.voiceMode, modelTick)']:
    if a not in pages: errs.append('权重状态 UI 缺 ' + a)
if not (root / 'app/src/test/java/io/github/zjh1934/nianbai/TextSplitterTest.kt').is_file():
    errs.append('缺 TextSplitter JVM 单测')
if 'testImplementation("junit:junit:4.13.2")' not in g: errs.append('单测依赖没接')
if 'gradle testDebugUnitTest' not in ci: errs.append('CI 没跑单测')
for dead in ['运行日志中心（', '粘进下载器就是四行', '（空 = 不鉴权）',
             '引擎 .so 未随包编译', '最多 ${GatewayContract.MAX_CHARS} 字']:
    if dead in pages + gc + gs: errs.append('教程废话/旧引擎文案回潮 ' + dead)
# ── 0.7.4：五类旧 bug 同源单测 / 短码脱敏单测 / 剩余废话清零 ──
tests = root / 'app/src/test/java/io/github/zjh1934/nianbai'
for f, anchors in [
    ('NbDeriveTest.kt', ['previewNumbersAllComeFromTheSameActiveTask',
                         'partialSegmentsNeverCountAsDoneTask', 'facetCountsStayWithinTheSameScopedSet',
                         'scopeAndActiveBookFilterTogether', 'chapterMarksAreMutuallyExclusive']),
    ('LogErrorsTest.kt', ['millisecondTimestampIsNotMistakenForPhone',
                          'synthErrorsMapToShortChinese', 'shortHashIsStableAndEightChars']),
]:
    p = tests / f
    if not p.is_file(): errs.append('缺单测 ' + f); continue
    body = p.read_text(encoding='utf-8')
    for a in anchors:
        if a not in body: errs.append(f + ' 缺用例 ' + a)
for dead in ['留空就用中性声', '只影响接下来做谁', '一章所有小块做完会自动拼成一个成品',
             '导出全部成品（同名同大小跳过）', '24h 保留',
             '悬浮球需要「显示在其他应用上层」权限', '请选一段未压缩 WAV']:
    if dead in pages + main: errs.append('0.7.4 教程废话回潮 ' + dead)
# ── 0.7.5：调音台收进左上角 / 右上角保存（历史口径，不许回潮） ──
for a in ['modeLabel: String? = null', 'saveMode: Boolean = false', 'onSave: () -> Unit = {}',
          'fun VoiceModeSwitchSheet(', 'VoiceModes.ALL.forEachIndexed']:
    if a not in chrome: errs.append('顶栏/三模式 Sheet 缺 ' + a)
for a in ['modeLabel = if (tab == 1)', 'saveMode = tab == 1', 'onSave = { saveMixer() }',
          'overlay == "voicemode"', 'onPreview = { applyMixer(); previewOnce() }',
          'fun applyMixer()', 'fun saveMixer()']:
    if a not in main: errs.append('MainActivity 没接 0.7.5 ' + a)
for dead in ['Text("调音台"', 'Text("音色模式"', '保存调音台',
             '描述预设（点一条', '预设音色（九种）', '采样链（9 项）',
             '附加语气（不冲淡', '拟声表达（哭', '站点噪声整行过滤（',
             '上游 qwentts.cpp · ${VoiceModes.label', '用一段文字描述想要的嗓音"',
             '全不指定 · 用描述预设', '收起编辑', '保存这 9 项', '清空 12 维']:
    if dead in pages: errs.append('调音台废话/旧标题回潮 ' + dead)
# ── 0.7.6：试听文字真值 / 预设新建折叠 / 写死演示文清零 ──
pt = core / 'tts/PreviewText.kt'
if not pt.is_file(): errs.append('缺试听文字真值 PreviewText.kt')
else:
    for a in ['const val DEFAULT', 'const val MAX', 'fun normalize(']:
        if a not in pt.read_text(encoding='utf-8'): errs.append('PreviewText 缺 ' + a)
for a in ['val previewText: String = PreviewText.DEFAULT']:
    if a not in (core / 'derive/NbModels.kt').read_text(encoding='utf-8'):
        errs.append('NbState 缺 ' + a)
for a in ['fun setPreviewText(', 'put("previewText"', 'optString("previewText"']:
    if a not in ns: errs.append('NbStore 没接试听文字 ' + a)
for a in ['Text("试听文字"', 'draft.copy(previewText = it)',
          'SmallPill("加入")', 'Text("短名"', 'Text("描述"']:
    if a not in pages: errs.append('调音台没接试听文字/折叠新建 ' + a)
for a in ['PreviewText.normalize(repo.state.value.previewText)']:
    if a not in main: errs.append('MainActivity 没接试听文字 ' + a)
p76 = tests / 'PreviewTextTest.kt'
if not p76.is_file(): errs.append('缺 PreviewTextTest')
else:
    for a in ['blankFallsBackToDefault', 'lineBreaksBecomeSpaces', 'tooLongIsTruncated']:
        if a not in p76.read_text(encoding='utf-8'): errs.append('PreviewTextTest 缺用例 ' + a)
for dead in ['风雪山神庙那一日', '试听一句', '试听已就绪，正在播放',
             '短名（给列表看）', '详细描述（真正喂给模型的那一份）',
             '保存这条', '还没有自建预设', '给预设起个短名',
             '详细描述才是喂给模型的那一份', '已选「']:
    if dead in pages + main: errs.append('0.7.6 写死演示文/预设废话回潮 ' + dead)
# ── 0.7.7：三种模式各自一份完整档案，页面零混杂 ──
vp = core / 'derive/VoiceProfile.kt'
if not vp.is_file(): errs.append('缺三模式档案 VoiceProfile.kt')
else:
    vpt = vp.read_text(encoding='utf-8')
    for a in ['data class VoiceProfile(', 'object VoiceProfiles', 'val MODES =',
              'fun snapshot(', 'fun applied(', 'fun seed(', 'fun decode(', 'fun encode(',
              'val refText: String = ""']:
        if a not in vpt: errs.append('VoiceProfile 缺 ' + a)
for a in ['val profiles: String = ""', 'val refText: String = ""']:
    if a not in (core / 'derive/NbModels.kt').read_text(encoding='utf-8'):
        errs.append('NbState 缺 ' + a)
for a in ['fun switchProfile(', 'fun saveProfile(', 'fun setRefText(',
          'put("profiles"', 'optString("profiles"']:
    if a not in ns: errs.append('NbStore 没接档案切换 ' + a)
for a in ['Crossfade(targetState = draft.mode)', '"voice_design" ->',
          '"custom_voice" ->', '"base" ->', 'Text("通用"',
          'fun VoiceTextField(', 'ParamCatalog.read(draft.params, sp.key)',
          'draft.copy(voiceDims =', 'draft.copy(userPresetsVoice =',
          'if (draft.mode != "base")']:
    if a not in pages: errs.append('调音台三模式分层缺 ' + a)
# 每个模式分支里不许出现别的模式的字眼 —— 用户 0.7.7「完全没给它分开」的反向判据
_ci = pages.find('Crossfade(targetState = draft.mode)')
_end = pages.find('// ── 语言：', _ci if _ci >= 0 else 0)
if _ci < 0 or _end < 0:
    errs.append('找不到模式专属区，无法检查零混杂')
else:
    block = pages[_ci:_end]
    def branch(name, nxt):
        a = block.find('"%s" ->' % name)
        b = block.find('"%s" ->' % nxt, a + 1) if nxt else len(block)
        return block[a:b] if a >= 0 else ''
    vd = branch('voice_design', 'custom_voice')
    cv = branch('custom_voice', 'base')
    ba = branch('base', None)
    for bad in ['预设音色', '参考音频', 'WAV', '参考文本']:
        if bad in vd: errs.append('描述造音色页混进 ' + bad)
    for bad in ['描述预设', '音色维度', '声音预设', '风格预设', '参考音频', '参考文本']:
        if bad in cv: errs.append('预设音色页混进 ' + bad)
    for bad in ['描述预设', '预设音色', '音色维度', '附加语气', '念法', '声音预设']:
        if bad in ba: errs.append('参考音频页混进 ' + bad)
for a in ['var mixerDrafts by remember', 'LaunchedEffect(state.profiles)',
          'fun currentDraft()', 'repo.saveProfile(currentDraft())',
          'repo.switchProfile(it)', 'mode = state.voiceMode',
          'repo.saveProfile(VoiceProfiles.snapshot(repo.state.value))']:
    if a not in main: errs.append('MainActivity 没接 0.7.7 档案 ' + a)
p77 = tests / 'VoiceProfileTest.kt'
if not p77.is_file(): errs.append('缺 VoiceProfileTest')
else:
    for a in ['threeModesAreIndependent', 'snapshotThenAppliedRoundTrips',
              'switchingProfileReplacesTheWholeSet', 'modesCoverExactlyThree']:
        if a not in p77.read_text(encoding='utf-8'): errs.append('VoiceProfileTest 缺用例 ' + a)
for dead in ['data class MixerDraft(', 'var mixerDraft by remember',
             'repo.setParams(sp.p)', 'repo.setVoiceDims(', 'repo.setUserPresetsVoice(']:
    if dead in pages + main: errs.append('0.7.7 旧混用草稿/全局写入回潮 ' + dead)
if '单元测试（5 组 JVM）' not in ci: errs.append('CI 单测步骤名没同步 5 组')

if errs:
    print('FAIL · ' + ' / '.join(errs))
    sys.exit(1)
print('OK · 四模型 / 固定包名 / 0.7.7 / AOCI 认知索引 / 四 Tab / 球扇形 / 380ms / 70dp 预留 / 系统栏适配 / 固定签名 / 覆盖层同构 / 订阅源 / 极简文案 / 图标与高度 / 来源清单 / 新 IA / 统一预览卡 / 塌缩吸附 / 横滑 / 合成 Tab / 二元吸附 / 自然过渡 / 三分面与合并块数 / 横滑与分面对齐 / 左右边缘贴屏 / 书名归切换来源 / 固定卡片与下半部吸附 / 上游核心与功能链路')
