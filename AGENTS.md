# 简页（PlainPage）— 本仓库的 UI 硬规则

> 这些是用户在验收里逐条点出来的、明确要求「记住、别再犯」的规则。
> 改任何界面之前先读一遍；提交前逐条自查。违反其中任何一条都算回归。

## 1. 切换态不能改变版面高度

**症状（已发生）**：长按进入多选后，标题区从「大标题 + 副标题」变成一行紧凑的选择栏，
高度骤减，下面的内容整体上跳，看起来像「页面被顶到顶部顶满」。

**规则**：
- 任何「切换态」（普通/多选、列表/网格、翻页/滚动、编辑态）**不得改变上方栏目的总高度**；
- 同一元素（例如分段控件、第一行列表项）在两种态下的 Y 坐标必须一致；
- 用离屏截图把两种态各出一张，逐像素对一下位置再提交；
- 新增任何标题/工具栏时，先问一句「换成别的态时它会不会塌下来」。

参考实现：`ShelfScreen.kt` 里 `SELECTION_HEADER_HEIGHT = 75.dp` 与 `IosLargeTitleHeader`
（12dp 上边距 + 34sp 大标题 + 2dp + 副标题）对齐，并同样加 `statusBarsPadding()`。

## 2. 玻璃必须有真模糊，不能靠加深底色

**症状（已发生）**：底色用 0.88 不透明白，Haze 的模糊被整层盖住，真机上只看得出颜色变化。

**规则**：
- 玻璃 = **Haze 模糊（主）+ 少量 tint（辅）+ 光学层**；
- `liquidGlass()` 的兜底底色 ≤ 0.20，玻璃自身 tint ≤ 0.35；两者相加不要超过 0.5；
- 觉得「看不清字」时，先调光学层的边缘暗环和文字对比，**不要**回去加厚白底；
- 当前参数：`tintAlpha = 0.38f`、`fallbackAlpha = 0.16f`、`chromaMultiplier(1.12f)`（不再用 `contrast`）；
- **深色主题不走向量模糊**：`haze-glass` 的浅色底会把墨黑栏托成灰白，深色一律用 `frostedSurface(card, 0.94)`；
- 排版设置（字号/行距/页边距/对齐）改动后必须重算 `PageWindow`，否则正文一屏会被裁掉；
- `contrast()` 是 **-1..1 的增量**，不是倍数（传 1.06 会直接崩）。
- **材质统一走 `Modifier.frostedSurface(tint, cornerRadius, alpha)`**（`ui/components/Glass.kt`）：
  导航栏 0.86、大标题栏 0.90、按钮 0.94、Toast 0.82、弹窗 0.94；
  内容层不采样背景（NavHost 就是采样源，会自采样糊成一片），真模糊只给 NavHost 之外的底部标签栏。

**离屏也能验模糊**：Robolectric 的 NATIVE 图形模式能跑 Haze 的 `RenderEffect`，
`GlassProbeScreenshotTest`（`build/screenshots/99-glass-probe.png`）用条纹背景对比三种透明度，
能明显看出条纹被糊开。改玻璃参数后先跑它，再跑真实页面截图。

## 3. 标题只出现一次，并且在导航栏里居中

**症状（已发生）**：分类管理页同时放了 `IosNavBar` 和 `IosLargeTitleHeader`，两处都写「分类管理」，
而且下面那个是左对齐的，看起来像标题没居中。

**规则**：二级页只保留 `IosNavBar`（标题居中），不要重复放大标题；
需要的话把说明文字放在导航栏下方，和下面内容留 ≥12dp。

## 4. 所有二级页必须有滑动退出转场

**规则**：`PlainPageNavHost` 里每一个二级路由（分类管理、设置子页、以后新增的任何页）
必须显式声明：
- `enterTransition`：`slideInHorizontally(width / 4)` + `fadeIn(200ms)`；
- `popExitTransition`：`slideOutHorizontally(width)`（整页向右滑走，不要缩放、不要淡出）；
- 手势返回、返回键、导航栏返回按钮都走同一条动画。

参考：`ROUTE_CATEGORIES` 与 `ROUTE_READER_PATTERN` 的转场定义。

## 5. 小字和卡片之间至少 12dp

**症状（已发生）**：分类管理页「共 4 个分类」紧贴下面的列表卡片，像粘在一起。

**规则**：分组说明文字与下方卡片/列表之间 ≥12dp；与上方元素之间 ≥6dp。
统一用 `padding(top = 6.dp, bottom = 12.dp)` 这种写法，别只写一个 `padding(16.dp)` 了事。

## 6. 每次 UI 改动都要出真图自查

- 跑 `./gradlew --offline app:testDebugUnitTest`，图在 `app/build/screenshots/`；
- 至少覆盖：浅色 + 深色、普通态 + 切换态；
- 确认没有「被顶到顶部」「漏出状态栏」「标题偏了」「间距粘连」再提交；
- 截图同时拷一份到 `docs/screenshots/` 并在 README 里引用。

## 7. 工具链与提交约定（沿用）

- 所有 gradle 命令必须带 `.toolchain/` 的 `JAVA_HOME` / `ANDROID_HOME` / `GRADLE_USER_HOME`（见 `docs/environment.md`）；
- **不要**给 gradle 命令接管道，输出重定向到文件后用后台任务读；
- 本地提交用 `-c user.name=... -c user.email=...`，`push` 由用户自己做。
