# 架构说明

本文说明「简页」的分层、线程模型与可切换 UI 的注入点。更新于 2026-10-25。

## 分层

```
ui/                      Compose 界面与 ViewModel —— 只有它认识 Android 资源与 Context
  PlainPageApp.kt        导航宿主 + 底部导航 + 外观注入
  shelf/ recent/ reader/ settings/
  theme/                 ThemeTokens（纯数据）+ PlainPageTheme（映射到 Material3）
  format/                DisplayFormats（纯函数，可单测）
  library/               LibraryViewModel（书架/最近共用的状态持有者）

domain/                  纯 Kotlin，无 Android 依赖（除了模型里的值类型）
  model/                 Book / BookFormat / ReadingLocation（+ Codec）
  repository/            BookRepository 接口
  importing/             ImportRules（文件名净化、格式判定、存储名）
  engine/                ReaderEngine 接口（open/loadOutline/restoreProgress/saveProgress/close）

data/                    实现层
  local/                 Room：BookEntity / BookDao / PlainPageDatabase
  repository/            RoomBookRepository
  importing/             BookImporter（SAF → 私有目录复制）
  cover/                 CoverStore（EPUB 封面抽取 → 与书同目录的 .cover.jpg，24 条 LRU）

di/                      AppContainer：手写组合根（不引 Hilt/Koin）
```

依赖方向单向向内：`ui → domain ← data`。`domain` 不认识 Room、Compose、Uri。

## 线程模型

| 工作 | 线程 |
|---|---|
| Compose 组合、导航、状态读取 | 主线程（只做这些） |
| SAF 查询/复制、文件大小校验 | `Dispatchers.IO`（`BookImporter` 内部 `withContext`） |
| Room 读写 | Room 自身调度（`Flow` 查询 + `suspend` 写） |
| 将来的 EPUB/TXT 解析 | 计划：`Dispatchers.Default` 上分章，配 `Semaphore`/`Mutex` 防并发重复解析 |
| 将来的 PDF 渲染 | 计划：单线程 `newSingleThreadContext`（`PdfRenderer` 非线程安全） |

导入路径的关键约束：**复制用 64 KB 缓冲流式写**，边写边累加字节数，超过上限立即抛异常并清理半成品，不把整个文件读进内存。

## 可切换 UI 的注入点

- `AppearanceState`（`ui/Appearance.kt`）= 主题 + 书架布局 + 翻页方式，一个快照。
- `ThemeTokens`（`ui/theme/ThemeTokens.kt`）= 纯数据配色（`paper` / `card` / `surface` / `fill` / `textPrimary` / `textSecondary` / `accent` / `divider` / `coverWash` / `onAccent`），三种主题各一套；`page` 是 `card` 的别名，供阅读页取「纸面」色。`PlainPageTheme` 把它映射成 `ColorScheme`，Material3 组件（弹窗、下拉菜单、sheet）自动跟随主题。
- `ui/components/IosComponents.kt` + `IosIcons.kt` = iOS 语法的最小实现：`IosLargeTitleHeader`、`IosNavBar`、`IosListCard`、`IosRow`、`IosSegmentedControl`、`IosProgressLine`、`IosTabBar`。三个标签图标是自绘 `ImageVector`，不引 `material-icons-extended`（省几 MB 包体）。
- `LocalAppearance` / `LocalThemeTokens` = 组合局部变量，界面读取它们而不是读全局单例。
- 书架列表/网格：`ShelfScreen` 内部只按 `ShelfLayout` 选渲染结构，数据与回调完全相同。
- **业务层不认识主题**：`domain`、`data`、`ViewModel` 里没有主题/布局判断，只传数据。

阶段 1 里 `AppearanceState` 存在内存 + `rememberSaveable`；阶段 2 会由 `AppearanceRepository`（DataStore）以 Flow 提供，签名不变，UI 无需改动。

## 阅读引擎接口

`domain/engine/ReaderEngine.kt` 定义统一契约，各格式各自实现：

| 实现 | 解析方式 | 进度定位 |
|---|---|---|
| `TxtReaderEngine` | 流式读取 + 编码探测（BOM → UTF-8 严格校验 → GBK/GB18030 回退）+ 正则分章 | 字符偏移 + 章节序号 + 百分比 |
| `EpubReaderEngine` | 自研最小 EPUB2/3（ZIP + `container.xml` → OPF spine → NCX/nav 目录） | href + 章节内百分比 |
| `PdfReaderEngine` | 平台 `PdfRenderer` 渲染位图 | 页码 + 页内滚动比例 |
| `DocumentTextEngine` | DOCX（`word/document.xml`）/ ODT（`content.xml`）/ RTF（自写 tokenizer）/ Markdown / HTML 一次性抽成纯文本 | 字符偏移 + 章节序号 + 百分比（与 TXT 同一套坐标） |
| `ComicReaderEngine` | CBZ 里按自然序取图、降采样解码成整页位图 | 页码 + 页内比例（与 PDF 同一套坐标） |

### 阅读页的数据流（当前已接入 TXT / EPUB / DOCX / Markdown / HTML）

```
Room(book 行) ──find()──▶ ReaderViewModel ──engineFactory──▶ TxtReaderEngine / EpubReaderEngine / DocumentTextEngine
                              │                                 │
                              │◀── loadOutline() / restoreProgress()
                              │
        ReaderPager(charCount) 把「字符偏移」换算成页码/百分比
                              │
                              ▼
                     ReaderUiState.Ready ──▶ ReaderContent（纯展示）
```

- **翻页不重开文件**：`TxtPageReader` 用随机访问的缓冲读，一次只取一个「读取窗口」（默认 `ReaderPager.DEFAULT_WINDOW_CHARS = 1200`，界面上报后约为两屏的字数）。
- **进度写回由引擎外抛**：引擎不认识 Room，构造时注入 `progressSink`，组合根把它接到 `BookRepository.saveLocation`。
- **恢复进度落到字符锚点**：`ReaderViewModel` 用引擎的 `charOffsetOf(location)` 把 locator 换回字符偏移，作为 `pageStart`；换字号、换设备都从同一个字符开始，不会错位到半句话。
- **UI 只吃状态**：`ReaderContent` 不碰文件、不碰数据库，所以截图测试可以直接喂假状态。

分页分两步，各管一件事：

1. **读取窗口（字符）**：`ReaderViewModel` 一次从引擎取「估算一屏字数 × 2」的字，够一屏用，又与字体/屏幕无关。
2. **实测分页（像素）**：`ReaderContent` 把这一窗字交给 `TextMeasurer`，在真实宽高约束下量一次，`PageMeasure.fitPage()` 取「底边仍在可视高度内的最后一行」，多出来的字留给下一页，并把**这一页实际消费的字符数**回报给 ViewModel（`onPageMeasured`）。

为什么最后要实测：按字符数估一屏容量永远算不准——中文断行、段首缩进、行末标点、字号与行高的取整都会让真实容量偏离估算值，估多了最后一行就被父容器裁掉半截（这正是用户报过的「最后一行只显示上半部分」）。实测的代价是每页多一次文本测量（几十微秒），换来的是屏幕上的最后一行永远是完整的一行。

进度仍然只存**字符偏移**（`ReadingLocation` 的 charOffset / locator），与设备、字号无关；`PageMeasure.indentWithMap()` 会把「截断位置」精确映射回原文下标，所以换设备恢复时不会错位到半句话中间。

### 两种阅读模式：一套坐标，两套骨架

`ReadingMode` 从 `AppearanceState` 读出来（`SettingsScreen` 里切换），只影响 `ReaderContent` 用哪套骨架，不影响引擎、进度、目录：

```
ReaderUiState.Ready ──mode==PAGED──▶ PagedBody：AnimatedContent + 实测分页（PageMeasure）
                    └─mode==SCROLL─▶ ScrollBody：LazyColumn + 定长分块（ScrollChunkMath.CHUNK_CHARS = 1500）
```

- **左右翻页**：`pageTurnGestures` 一次手势里自己判断——横向累计位移超过 `56.dp` 就翻页（左负右正），否则位移小于 `24f` 的算轻点，按落点位于左 1/3 / 右 2/3 决定上一页或下一页，中间不动。纵向滑动不消费、也不滚动正文。
  为什么不叠 `detectTapGestures` + `detectHorizontalDragGestures`：两个检测器都要抢第一下触摸，叠起来会出现滑动被当点击、或点击被吞。
- **上下滚动**：整本按 `1500` 字符切块，`LazyColumn` 只渲染看得见的块；每块内容走 `ReaderViewModel.textChunk(index)`，命中 24 条的 LRU 缓存就不碰文件，未命中才在 IO 线程 `readText`。左右滑动不接任何手势。
- **进度只有一套坐标**：滚动模式用「第一块可见的块」×`1500` 换算成 `anchorChar`，与翻页模式存的是同一个「全书字符偏移」；`_scrollFraction` 只负责底部那条 2dp 进度线。滚动时的写盘做 300ms 防抖，退出阅读页时 `flushScrollProgress` 不等防抖。
- **底栏**：两种模式都只剩一条 2dp 进度线（底衬 `divider` + 填充 `accent`），不再有页码与「上一页 / 下一页」按钮——翻页模式下那两个按钮与左右轻点功能重复，还占掉一行正文。

### EPUB：把「章节资源」压平成一条全书文本

EPUB 的坐标本来是「href + 章内位置」，阅读页只有一套翻页逻辑，所以 `EpubReaderEngine` 打开时做一次**流式压平**：

1. `EpubArchive` 打开 ZIP，只认 `mimetype`/`META-INF/container.xml`；
2. `EpubPackageParser` 解 OPF：`dc:title`、`dc:creator`、manifest、spine（`linear="no"` 跳过）；
3. 按 spine 顺序逐章读 XHTML，`HtmlTextExtractor` 去掉标签（跳过 `head`/`script`/`style`/`iframe`/`object` 与 svg 里的 `<text>`，块级标签换行，实体解码），拼成全书文本并记录每章 `[charStart, charEnd)`；同时把 `<img>` / `<image>` 的地址、`alt` 与「本该出现在第几个字之间」记下来，留给插图用。两条细节：**纯图页（正文为空）不建章节**，只把图记到当前偏移；**XHTML 首行标题与目录标题相同时丢掉正文里那一行**，否则同一句标题会连着出现两次；
4. `EpubOutlineParser` 取目录：NCX → EPUB3 `nav[epub:type=toc]` → spine 兜底（兜底标题是「第 N 节」，**不拿文件名当标题**——真实书里那是 `ch1`、`cover`、`titlepage`、`9`，落到目录和正文里就是占位符）；
5. 进度双向换算：`positionOf(offset)` 给出 `ReadingLocation.Epub(href, 章内百分比)`，`charOffsetOf(locator)` 换回全书偏移。

安全性（EPUB 是外部来的不可信文件）：

| 风险 | 处理 |
|---|---|
| ZIP 路径穿越（`../../x`） | `ZipPaths.normalize` 解析成绝对路径的一律丢弃；条目名不一致的也别想读到 |
| 条目解压炸弹 | 单条目上限 `MAX_CHAPTER_BYTES`，XML 上限 `MAX_XML_BYTES`，超限抛 `TOO_LARGE` 而不是 OOM |
| XML 外部实体（XXE） | 关闭外部 DTD/实体，实体解析器返回空串，绝不发起 IO |
| 正文过大 | 全书文本上限 `EpubLimits.MAX_TOTAL_CHARS`，超出后剩余章节不读入并置 `truncated`（对外表现为 `lossyDecoding = true`），界面提示「可能不完整」 |

代价与取舍：样式与脚注跳转在 P0 仍不进文本流（只留文字），换来的是「翻页与进度和 TXT 完全同构」。图片则是例外——它不占字符，但读者要看到它，所以用「锚点 + 独占一屏」的方式接进来，见下。

**已知限制（P1 再补）**：EPUB 自带的**字号、颜色、粗体斜体、缩进、居中**在 P0 全部丢失——正文是纯文本 + 一套统一排版。要还原这些不能只改渲染层：`PaginatedEngine.readText` 返回的是 `String`，字符窗口按字符数切页，样式一旦存在就必须改成「带样式区间的字符流」（`List<Span(start, end, style)>` 或 `AnnotatedString` 拼装），分页、目录跳转、进度百分比都要跟着按字符偏移重建。这是一次跨层的模型改造，属于 P1 的页面设置/排版完善，不在 P0 收口范围内。

### EPUB 插图：记锚点，不插进文本流

图片如果直接塞进正文流，那一屏的字符窗口就会被图挤爆（窗口是定长字符，多出来的正文会被裁掉）。所以走「锚点」：

1. `HtmlTextExtractor` 扫到 `<img>` 时在输出里留一个私用区占位符，把 `src`/`alt` 记进 `ExtractedImage`，归一化时再把占位符换成「它在纯文本里的字符下标」；`data:` / `javascript:` / 空地址直接跳过。
   - `<img>` 走 `src`，`<image>` 走 `href` / `xlink:href`——EPUB3 的封面和大量插图是 `<svg><image xlink:href="…"/></svg>` 包起来的，所以 **`svg` 不能整体跳过**，只跳过它里面的 `<text>`（矢量文字）。
2. `EpubIndexer` 把地址相对所在章目录解析成压缩包内绝对路径（`ZipPaths.resolve`，含百分号解码，越界 `..` 直接丢），偏移换算成全书坐标 `bodyStart + offset`，得到 `PictureRef(at, path, alt)`。入表前过三道筛：
   - **整页只有图的页不能整章跳过**：封面页/整页插画的正文是空的，早先按"没文字"跳过，结果这些页上的图连同锚点一起消失（实测某本合集一次丢掉 41 张插图）；
   - **同一路径只记一次**：装饰图会被每一章重复引用（实测 `star.png` 出现 1125 次），不去重的话真插图会被 `MAX_PICTURES` 截断；
   - **按体积与像素尺寸丢装饰**：`< 6 KB` 或任一边 `< 96 px` 的都当作分隔线/角花（40×40 的方块 JPEG 能有 9 KB，所以不能只看体积；尺寸用 `ImageHeaders` 读文件头，不解码位图）。
3. 封面单独补一张：OPF 的 `properties="cover-image"` → `<meta name="cover">` → guide 的 `<reference type="cover">`（只要指向的是图片）。封面通常**不出现在任何正文 XHTML 里**，只从正文找图的话封面永远不显示；正文已经引过同一张图时不重复插，且封面排在正文第一页之前（`PageSlots.BEFORE_FIRST_PAGE`）。
4. 取图时大小写兜底：href 写 `COVER.JPG`、条目叫 `Cover.jpg` 是跨平台打包的常见坑，`EpubArchive` 先精确匹配、再按小写匹配一次。
5. 翻页模式：`PageSlots.build` 把「正文屏」和「插图纸」排成一条序列——偏移落在某页窗口内的图排在该页之后，落在书末的图追加在最后，**永不丢图**；图屏 → `PicturePage`（等比例 `ContentScale.Fit` + 图注）。
6. 滚动模式：`ChunkPictures` 在所属块之后渲染，`LaunchedEffect(chunkIndex)` 懒加载，没滚到的图不解码。
7. 解码：`EpubReaderEngine.pictureBytes(path)` 读原始字节（`EpubLimits.MAX_PICTURE_BYTES` 上限）→ `BitmapFactory` 先只读尺寸再按 `inSampleSize` 降到约 1600px 解码，4 张的 LRU 缓存；解不出来就当这一屏没有图、退回该位置正文，绝不留白屏。

这套设计的代价是「图的上下文要往前翻一屏」，收益是任何一屏都不会被图挤爆，而且图片坏掉不影响读正文。

### 版面高度：正文不会压进系统导航条

`MainActivity` 开了 `enableEdgeToEdge()`，窗口会铺满整块屏幕（含状态栏与导航条）。
三个「内容铺到底」的页面都在根容器加了内边距：`ui/reader/ReaderScreen.kt` 的根 `Column`
用 `navigationBarsPadding()`，`ui/reader/pdf/PdfReaderScreen.kt` 与
`ui/reader/media/MediaPlayerScreen.kt` 同样处理。

不加这一层时，三键导航机型的导航条会整条盖在正文/进度条上，看起来就是「最后一行被裁掉一半」。
配合实测分页（`PageMeasure.fitPage`）、绘制时的 `maxLines = 测量出的完整行数`、
`TextOverflow.Clip` 与 `BOTTOM_SAFETY = 12.dp`，一共四道防线，任何一道单独都不会再画出半截字。

### 分页位图：PDF 与 CBZ 共用一套阅读页

`PdfReaderEngine`（`PdfRenderer` 画页）和 `ComicReaderEngine`（ZIP 里解码图片）在阅读页上的需求一模一样：
总页数、每页高宽比（占位用）、按屏幕宽度渲染一页。所以抽出 `PagedReaderEngine`（`domain/engine/paged/PagedReaderEngine.kt`，
继承 `ReaderEngine` 并加 `pageCount` / `aspectOf` / `pageImage`），两个引擎都实现它，
`PdfReaderViewModel` + `PdfReaderScreen` 一份代码同时服务 PDF 与 CBZ。

CBZ 的三个约定：

- 只支持 CBZ（CBR 是 RAR、CB7 要 7z，解码器许可证要单独核实，P0 不引入）；
- 页面按文件名**自然排序**（`p2.jpg` 在 `p10.jpg` 前），不是字节序；
- 单页 16MB 上限、总页数 5000 上限、解码时按目标宽做 `inSampleSize` + 缩放，避免整页扫描图打爆内存。

### 文档格式：先抽文本，再复用同一套翻页

DOCX / Markdown / HTML 的共同点是「文字量有限、能整篇进内存」，所以它们不学 EPUB 压平 ZIP、也不学 TXT 边解码边取窗口，而是**打开时一次抽完**：

| 格式 | 抽取 | 章节来源 |
|---|---|---|
| DOCX | `DocxTextExtractor`：`word/document.xml` 里 `<w:p>` 一段一行，`<w:t>` 拼文字，`<w:tab>` 制表、`<w:br>/<w:cr>` 换行；标题作者来自 `docProps/core.xml` | `<w:pStyle w:val="Heading1..6">`（中文版 Word 的 `1..6` 也认），超 80 字的标题样式视为误判 |
| Markdown | `MarkdownTextExtractor`：ATX 标题 → 章节、围栏代码保留内容、行首列表/引用记号去掉、链接留文字、图片留 alt | `#`..`######` |
| HTML | `HtmlDocumentExtractor`：正文复用 EPUB 的 `HtmlTextExtractor`（同一套跳过规则），编码走 BOM → UTF-8 → GB18030 | `<h1>` / `<h2>`；首个标题前不足 40 字的导航文字丢弃 |

几个刻意的取舍：

- **一次性抽完而不是每次翻页解析**：DOCX 的 XML 解析一次要几百毫秒，翻页时重解析会让每页卡一下；抽完 200 万字也就约 4MB，换来稳定手感。超过 `DocumentLimits.MAX_CHARS = 2_000_000` 截断并复用「正文可能不完整」的提示位（`lossyDecoding`）。
- **XML 解析复用 EPUB 那套加固过的 `EpubXml`**（关 DTD、关外部实体、空实体解析器）：多写一个 XML 入口就多一个 XXE 面。解析失败翻译成 `DocumentTextException` → `ReaderException`。
- **没有新依赖**：DOCX 用 `java.util.zip` + 现有 DOM 解析器，Markdown 是纯正则，HTML 复用 EPUB 的字符扫描器。
- **表格按单元格文字平铺、图片丢弃、页眉页脚与批注不进正文**：读得下去优先于还原版式，样式统一交给阅读页。

### PDF：一张位图一页，独立状态机

PDF 和 TXT/EPUB 没有共同的可读结构：它没有「字符偏移」，只有「第几页 + 页内比例」；渲染一页是几张 MB 的位图，不是几十 KB 的字符串。所以 PDF 不去套字符窗口那套骨架，而是并行一套：

| 层 | 文件 | 职责 |
|---|---|---|
| 引擎 | `domain/engine/pdf/PdfReaderEngine.kt` | 打开 `PdfRenderer`（`ParcelFileDescriptor` 只读），暴露 `pageCount` / `aspectOf` / `renderPage` / `close`；渲染串行化（`Mutex`），已渲染页进 3 张的 LRU 位图缓存 |
| 纯算术 | `domain/engine/pdf/PdfPageMath.kt` | `bitmapSize(pageWidth, pageHeight, targetWidthPx)`：按屏宽等比例算位图尺寸，宽度不超 2400px、总像素不超 400 万（中端机的位图内存红线），比例尺不低于 0.05；`clampPage(page, count)` 夹紧页码 |
| 状态机 | `ui/reader/pdf/PdfReaderViewModel.kt` | `Loading / Ready(pageIndex, pageCount, image, aspect) / Failed(reason)`；翻页、页码跳转、滚动落库、退出时 flush 页码；同样 300ms 防抖 |
| 界面 | `ui/reader/pdf/PdfReaderScreen.kt` | 两种模式共用同一份状态：翻页模式一次渲染一页（`ContentScale.Fit`，纸白底），滚动模式 `LazyColumn` 每页一项、只解码可见页；页码目录抽屉（P0 不做 PDF 大纲，见下） |

几个刻意的取舍：

- **不进 `ReaderEngine` 的 render/flow 抽象**：`ReaderEngine` 的 `render/flow` 签名是围绕字符窗口和 `PictureSource` 设计的，强行复用会让两边都被迫变形；PDF 只复用 `ReaderEngine` 的 `open / close / loadOutline / restoreProgress / saveProgress` 这半边契约（PDF 的 `loadOutline` 产出的就是「第 N 页」条目）。
- **背面清成纸白**：PDF 页面本身通常没有背景色，`renderPage` 先把位图填 `Color.WHITE` 再渲染，否则深色主题下会看到黑底上的透明页。
- **没有大纲**：P0 按用户决定只做页码跳转（PDF 大纲解析要么引 PdfBox，要么自研一套对象解析器，包体与工期都不划算）。目录抽屉里的每一项就是「第 N 页」。
- **不做文字层**：P0 不抽文本、不选中、不搜索；PDF 的进度只有页码与页内比例，够用且不会因为文本层缺失而失真。
- **内存**：一页位图按屏宽等比例算（手机竖屏通常 1080×1500 左右），加 3 张缓存与预渲染相邻页，峰值在 20–40 MB 量级；再大的 PDF 也不整本载入，`PdfRenderer` 是按需打开页的。

### 媒体：播放器不进 `ReaderEngine`

有声书和视频不是「翻页文本」，`ReaderEngine` 的 `render/flow`（字符窗口 + `PictureSource`）放不进去，硬塞会让接口变形。所以媒体只在书架与路由层面与书本并列，阅读页换成一套独立的状态机：

| 层 | 文件 | 职责 |
|---|---|---|
| 播放 | `ui/reader/media/MediaPlayerViewModel.kt` | 持 `MediaController`（连 `MediaPlaybackService` 的 `MediaSession`），挂 listener 更新状态与字幕 cue、500ms ticker 刷新进度、每 5s 落库、`onCleared` 里 flush 并 `release()` controller |
| 纯算术 | `domain/engine/media/MediaPlayback.kt` | `formatClock`（`m:ss` / `h:mm:ss`）、`clampPosition`、`fraction`、`seekTarget`、`nextSpeed`（0.75→1→1.25→1.5→2→0.75）、`speedLabel` |
| 会话 | `playback/MediaPlaybackService.kt` | `MediaSessionService` + 自己的 `ExoPlayer`（语音用途 `AudioAttributes`、处理音频焦点与耳机拔出）；切后台/锁屏仍可播，系统通知与锁屏通过会话控制 |
| 章节 | `domain/engine/media/MediaChapters.kt` | 读内嵌章节：`.m4b/.m4a/.mp4/.mov` 找 `moov/udta/chpl`（Nero，version 1 是 100ns 单位），`.mp3` 找 ID3v2.3/2.4 的 `CHAP` 帧（再取子帧 `TIT2` 当标题）；`isSane()` 要求 ≥2 章、首章 0、严格递增，否则整份丢弃（宁可不显示也不显示错目录） |
| 定时 | `domain/engine/media/SleepTimer.kt` | 纯算术：档位 15/30/45/60 分循环、按钮文案、剩余时间；到点由 ViewModel ticker 里 `pause()` 并清状态，不做音量淡出（会和用户手动调音量打架） |
| 字幕 | `domain/engine/media/SubtitleSidecar.kt` | 同目录同名（或 `名字.语言标签`）的 `.srt` / `.vtt` / `.ass` / `.ssa`，识别语言标签并排序；只认语言标签形状，`名字.spoiler.srt` 这种不会被误挂 |
| 元数据 | `data/media/MediaMetadataReader.kt` | `MediaMetadataRetriever` 取标题/艺人/时长，视频取第一帧、音频取内嵌图当封面；损坏容器一律静默返回 null |
| 界面 | `ui/reader/media/MediaPlayerScreen.kt` | 音频：封面 + 时间 + 2dp 进度线 + 「−15 秒 / 播放暂停 / +15 秒」；视频：`PlayerSurface` 放进 16:9 黑框，同一套控制条 |

- **进度字段**：`ReadingLocation.Media(positionMs, durationMs)`，编码成 `media|position|duration`；解码时把 `positionMs` 夹到 `durationMs` 以内，负数与坏输入一律判无效。
- **书架进度条**：媒体没有「字符数」，比例由 `positionMs / durationMs` 现算；总时长未知（`durationMs <= 0`）时留白，不画一条会骗人的线。
- **为什么要 `ACCESS_NETWORK_STATE` 移除**：Media3 自带的 manifest 里有网络状态权限，我们完全离线播放，用 `tools:node="remove"` 显式删掉；合并后只剩 `WAKE_LOCK`（后台播放需要）。
- **字幕怎么进来**：`MediaItem` 用 `SubtitleConfiguration` 外挂字幕文件（Media3 自带的 SubRip / WebVTT / SSA 解析器），`onCues` 只取当下第一条 cue 的文字叠在画面底部；`onTracksChanged` 里看有没有 `C.TRACK_TYPE_TEXT` 轨来决定要不要显示「字幕 · 开 / 关」。SRT/WebVTT 支持完整；ASS 走 Media3 的基础解析，定位/特效不还原（要还原得引 libass + 原生库，与「不加包体」冲突，暂不做）。
- **画中画**：视频页按返回先 `enterPictureInPictureMode`（只给宽高比，不给 source rect——画面铺满整屏，没有更小的矩形可给），只有 `FEATURE_PICTURE_IN_PICTURE` 且当前是 Activity 时才尝试；lint 的 `PictureInPictureIssue` 因此显式关掉（我们在 `MediaPlayerScreen` 里自己设了宽高比并包了 `runCatching`）。
- **视频画面用「全区域舞台」而不是「按元数据开框」**：`PlayerSurface` 占满控制条以上的可用空间，由 ExoPlayer 自己按视频真实宽高比做 letterbox。原因是容器里的宽高比不可靠——手机竖拍视频常写成 `1920×1080 + rotation=90`（`Player.getVideoSize()` 拿到的是未旋转尺寸），自己按它算框会把竖屏画面压成中间一条，用户看到的现象就是「竖屏视频放不出来」。宽高比现在只用于两处：`videoAspect()` 做旋转修正（供画中画），`pipAspect()` 把比值夹进 Android 允许的 0.42–2.39（超出 `setAspectRatio` 会抛 `IllegalArgumentException`）。
- **服务导出**：`MediaPlaybackService` 设 `android:exported="false"`——控制只来自应用内 `MediaController` 与系统媒体控制，不暴露给第三方应用；需要外部控制（如车机）时再评估导出与权限。

## 为什么不引这些依赖

| 依赖 | 结论 | 原因 |
|---|---|---|
| Readium Kotlin Toolkit | 不引 | BSD-3-Clause 没问题，但为「最小离线阅读器」带进整套分页排版与导航，包体和复杂度都超出 P0，且会把渲染锁死到 WebView 路线 |
| PdfBox-Android | 不引 | Apache-2.0 合规，但依赖链带 BouncyCastle 三件套（数 MB、反射多、R8 难裁）；P0 不要 PDF 大纲 |
| juniversalchardet | 不引 | MPL-1.1，且 TXT 编码探测自己写更可控 |
| Hilt / Koin | 不引 | 组合根只有几个对象，`AppContainer` 手写足够，省一个注解处理器 |
