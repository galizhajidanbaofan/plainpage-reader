# 设计系统 · 简页（iOS 风格）

> 2026-12-06 起，界面语言从「纸与墨」改为 **iOS 风格**：大标题、分组列表、分段控件、底部标签栏。
> 取值全部在代码里（`ui/theme/ThemeTokens.kt`、`ui/theme/PlainPageTextStyles.kt`、`ui/components/IosComponents.kt`），
> 本文只解释**为什么这样定**；改值请连同 `ThemeTokensTest` 一起改。

## 1. 取向

1. **借语言，不借品牌。** 只借 iOS 的结构语法（大标题、insets 分组、分段控件、标签栏），色板与字族都自己定，不抄 SF Symbols 与系统蓝以外的赠品。
2. **系统色优先。** 背景用 iOS 的 grouped 底（浅色 `#F2F2F7`、深色纯黑），内容放在白色/深灰圆角卡里，分割线是发丝线——这样在深色模式下也能一眼看懂层级。
3. **颜色只出现在该出现的地方。** 蓝色强调色只给「可点」「选中」「进度」；正文永远是黑（深色下白），不拿强调色当装饰。
4. **不引图标依赖。** 底部标签栏三个图标是自己画的 `ImageVector`（`ui/components/IosIcons.kt`），不引入 `material-icons-extended`（那会多几 MB 包体，而且风格也不是 iOS 的）。

## 2. 配色（三主题，同一套语义名）

| 语义 | 浅色 | 深色 | 护眼 | 用途 |
|---|---|---|---|---|
| `paper` | `#F2F2F7` iOS grouped 底 | `#000000` | `#F2EBDC` | 页面底色（分组列表背后那层） |
| `card` | `#FFFFFF` | `#1C1C1E` | `#FBF4E4` | 分组卡、阅读页纸面（`page` 就是它的别名） |
| `surface` | `#F9F9FB` | `#161618` | `#EFE6D3` | 导航栏底（比 `paper` 略亮/略暗一层） |
| `fill` | `#E9E9EF` | `#2C2C2E` | `#E5D8BE` | 分段控件轨道、次要填充 |
| `textPrimary` | `#000000` | `#FFFFFF` | `#33291B` | 书名、正文 |
| `textSecondary` | `#636366` | `#9A9AA0` | `#6A5942` | 副标题、元信息、未选中项 |
| `accent` | `#007AFF` | `#0A84FF` | `#9A5B1C` | 可点文字、选中态、进度线 |
| `divider` | `#D9D9DF` | `#38383A` | `#D8C9A9` | 发丝线（1dp） |
| `coverWash` | `#E5E5EA` | `#2C2C2E` | `#EADFC4` | 没有封面时的占位底 |
| `onAccent` | 恒为白色 | 恒为白色 | 恒为白色 | 蓝底按钮上的字 |

约束（`ThemeTokensTest` 守着）：

- 正文/纸面 浅色 ≥ 7:1，深色 ≥ 4.5:1；次级文字 ≥ 4.5:1。深色主题 `textPrimary` 纯白与纯黑底是 21:1。
- 强调色与纸面 ≥ 3:1（它承担「可点」的语义）。
- 护眼主题是暖纸色，强调色退回赭石，避免蓝色压在黄纸上发灰。

## 3. 字体与字阶

- **界面字族**：系统无衬线（iOS 的 SF 在 Android 上由 Roboto/Noto 顶上），字重只用 Regular / Medium / SemiBold / Bold。
- **阅读字族**：默认仍是系统衬线，可切「默认黑体 / 宋体 / 楷体 / 等线」，楷体随包内置（LXGW WenKai Lite，OFL-1.1）。

| 角色（`PlainPageTextStyles`） | 字号 / 行高 | 字重 | 用在哪 |
|---|---|---|---|
| `largeTitle` | 34 / 41，字距 -0.4 | Bold | 书库 / 最近 / 设置的大标题 |
| `navTitle` | 17 | SemiBold | 导航栏标题、标签栏上一级 |
| `rowTitle` | 17 | Regular | 列表行的主文字、书名 |
| `rowValue` | 17 | Regular | 行右侧的值（版本号、许可） |
| `rowSubtitle` | 13 / 18 | Regular | 行内副标题、元信息 |
| `sectionHeader` | 13 | Regular | 分组小标题（大写化交给文案，不自动转） |
| `caption` | 12 | Regular | 标签栏文字、封面格式标签 |
| `readingBody` | 17.5 / 33 | Regular | 正文（衬线，段首缩进两字） |
| `emptyTitle` | 22 | SemiBold | 空状态标题 |

## 4. 组件（`ui/components/IosComponents.kt`）

| 组件 | 规格 | 说明 |
|---|---|---|
| `IosLargeTitleHeader` | 上下 12dp / 左右 20dp，标题 34sp，副标题 13sp | 大标题随内容滚动（不做吸顶折叠） |
| `IosNavBar` | 高 44dp，左侧 `‹ 返回`（蓝），中间标题 + 副标题，右侧动作 | 阅读页 / PDF / 媒体页共用 |
| `IosListCard` | 16dp 外边距、12dp 圆角、`card` 底 | 一屏一张卡装多行，首末行各自圆角 |
| `IosRow` | 最小高 52dp，分隔线起点 16dp（有 leading 时 72dp） | 右侧可放值文字 / 勾选 / `›` |
| `IosSegmentedControl` | 轨道 `fill` + 选中白块 + 7dp 圆角，段高 32dp | 三选一（主题）/ 二选一（翻页、布局） |
| `IosProgressLine` | 高 3dp（列表里）/ 2dp（阅读页底部） | 进度只用线表达，不写「第 N 页」 |
| `IosTabBar` | 图标 26dp + 12sp 标签，`navigationBarsPadding()`，顶部 0.5dp 线 | 三个去处：书库 / 最近 / 设置 |
| `IosButton` | 蓝色实心、12dp 圆角、高 48dp | 空状态里的「导入第一本书」 |
| `IosIcons` | 24×24 视口、1.9 线宽、圆头圆角 | Books / Clock / Sliders / Plus / ChevronRight / Checkmark |

## 5. 版式与动效

- **外边距**：页面左右 16dp（分组卡）/ 20dp（大标题与分组小标题）；卡片内行左 16dp。
- **分隔线**：列表行从文字起点内缩（不顶到卡片边缘），这就是 iOS「insets grouped」的观感来源。
- **越界省略**：书名最多 2 行，元信息 1 行；长书名不许把整行挤坏。
- **转场**：标签间淡入淡出 160ms；进阅读页从右侧压上（1/8 屏宽，300ms，`FastOutSlowInEasing`）；退出向右滑出 + 淡出（260ms），像把书合上放回架子。
- **不做**：卡片阴影、悬浮按钮、图标装饰、渐变。

## 6. 已知取舍

- **没有用 Material3 的 `TopAppBar` / `NavigationBar`**：它们的默认高度、阴影与图标槽位都和 iOS 语法冲突，自己用 `Row` + `Text` 拼更省事、也更好看。
- **自适应图标目录仍带 `-v26`**：`mipmap-anydpi`（无版本限定）会让 AAPT 找不到 `mipmap/ic_launcher`，所以保留 `mipmap-anydpi-v26`，lint 的 `ObsoleteSdkInt` 是已知误报。
- **`font_deng`（等线）在离屏截图里回落成默认字**：Robolectric 里没有等线字体，真机上走系统 `sans-serif` 的等线近似族。

## 玻璃效果（可开关）

设置 → 界面 → 玻璃效果。开启后导航栏与标签栏换成玻璃材质：

- **基底**：`liquidGlass()` 先铺一层很薄的兜底底色（`card × 0.16`，拿不到模糊时保证文字还能读），
  再叠 Haze 的背景模糊，玻璃自身 tint 只有 0.38——两者加起来约 0.54。**不要再把底色加厚**：
  第一次做的时候底色用了 0.88，模糊被整层盖住，真机上只看得出「颜色变了」；
- **光学层**：`liquidOptics()` 画 45° 对角高光（0.30 → 0.02 → 0 → 0.02 → 0.26）、上缘 1.5px 亮线、
  下缘 1.5px 暗沿、左右各 6dp 的边缘折射带、内缩 1.5px 的淡暗环，读起来像「一块有厚度的玻璃」；
- **色彩**：`GlassStyle.regular` 上加了 `chromaMultiplier(1.12f)`（**不再加 `contrast`**：增量叠加会把浅色底压成灰调，用户实测说过「偏灰黑」），
  模糊后的背景不发灰（`contrast` 是 -1..1 的增量，传 1.06 会直接抛 IllegalArgumentException）；
- **安全区**：导航栏 `statusBarsPadding()`、标签栏 `navigationBarsPadding()`，页面上端不再被状态栏压住；
- **叠放**：标签栏不再占一行布局，而是 `Box` 里叠在内容之上，内容可以滚到栏下面（`docs/screenshots/32-glass-overlap.png`）；
- 关掉就回到实心 `surface`，行为一样、只是材质不同；状态存在 `AppearanceState.glass`。

### 顶部标题栏也是玻璃（不随内容滚动）

`ui/components/Glass.kt` 的 `GlassScreen(header, content, headerBlockHeight)` 是骨架：

- `content` 拿到 `Modifier.fillMaxSize().glassSource(state, glassOn)`，必须贴在滚动容器上——它就是采样源；
- `header` 画在采样节点**外面**，`.height(glassHeaderPadding(headerBlockHeight))` + `liquidGlass(state, tokens.card, glassOn)`，
  所以标题栏不动、列表从它身下滑过去，模糊是真采样；
- 大标题栏块高 `GlassHeaderBlockHeight = 84.dp`（12dp 顶距 + 34sp 标题 + 2dp + 副标题），
  书架的选择栏 `SELECTION_HEADER_HEIGHT` 取同一个值，切换多选时的高度不变（规则 1）；
- 内容容器自己留 `glassHeaderPadding(headerBlockHeight)` 的顶部内边距，否则第一行会被压在玻璃下面；
- 玻璃关掉时 `GlassScreen` 退回 `Modifier.background(tokens.card)`，标题栏底色仍然是实心卡片色。

书架、最近、设置三页已经全部换成这个骨架。

**观感参考**：`https://gitee.com/greyd097/yzrt`（纯 CSS 液态玻璃）。那个仓库是 GPL-2.0，
这里没有拷贝它的代码或资源，只按公开的视觉原理重画；坐标、比例、透明度都按字宽/栏高重新算。

**离屏也能验模糊**：Robolectric 的 NATIVE 图形模式**能**跑 Haze 的 `RenderEffect`。
`GlassProbeScreenshotTest`（`app/build/screenshots/99-glass-probe.png`）用红蓝条纹背景对比三种 tint，
条纹被糊成渐变的程度就是模糊强度；改玻璃参数后先跑它，再看真实页面截图。
白纸上的玻璃本来就接近白色——想看效果，让封面滚到栏下面。

## 图标

白蓝配色：`ic_launcher_background` 纯白（`#FFFFFF`）、前景 `ic_launcher_foreground.xml` 用 `#1D6FE8` 的书封 + 白色书脊与字行；启动底色 `launch_background` 用 `#EEF4FF`。预览见 `docs/screenshots/28-app-icon.png`（圆角与圆形各一张，模拟启动器裁剪）。

### 材质铺到哪些控件

| 控件 | 做法 | 不透明度 |
|---|---|---|
| 底部标签栏 | Haze 真模糊（采样 NavHost） | tint 0.30 + 兜底 0.16 |
| 导航栏 `IosNavBar` | `frostedSurface` | 0.86 |
| 大标题栏 `IosLargeTitleHeader` | `frostedSurface` | 0.90 |
| 多选选择栏 `SelectionHeader` | `frostedSurface` | 0.90 |
| 按钮 `IosButton` | `frostedSurface` | 0.94 |
| Toast `IosToast` | `frostedSurface` | 0.82 |
| 弹窗 `IosDialog` | `frostedSurface` | 0.94 |

为什么内容层不用 Haze：这些控件都画在 `NavHost` 里面，而 `NavHost` 正是被 `glassSource` 标记的采样节点，
控件再去采样自己所在的树 = 自采样，画面会糊成一片或不刷新。所以内容层用「半透明 + 光学层」的假磨砂，
观感一致、成本只有一次绘制；真模糊只留给 `NavHost` 之外的浮层（目前是底部标签栏）。

### 深色主题的玻璃走另一条路（2026-12-07）

`haze-glass` 的 `GlassStyle.regular` 自带一层浅色底，压在墨黑卡片上会把标题栏托成灰白（离屏截图可见）。
现在按底色亮度分流：`tokens.card.luminance() < 0.4` 时改用 `frostedSurface(card, 0.94)`（高不透明度磨砂 + 光学层），
只有浅色主题才走 Haze 的真背景模糊。另外 `liquidOptics` 的高光强度按底色亮度缩放（深色 0.32 倍），
否则白色对角高光会在黑底上糊成一层灰罩。
