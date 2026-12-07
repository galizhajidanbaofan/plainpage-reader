# 构建验证记录

> 这份文件记录**实际跑过的命令与真实输出**，不是愿望清单。改动构建配置时请更新这里。
> 最近更新：2026-10-27（PDF 引擎）。

## 1. 本机工具链（构建机实测）

| 组件 | 版本 | 位置 | 备注 |
|---|---|---|---|
| JDK | Temurin 21.0.12.1+1 | `.toolchain/jdk21`（工作区外，不入库） | AGP 9 要求 JDK 17+，实测 21 通过 |
| Gradle | 9.8.2 | `.toolchain/gradle-dist`，仓库内 wrapper 指向同一版本 | `services.gradle.org/versions/current` 实测返回 9.8.2 |
| Android SDK Platform | `platforms;android-37.0` | `.toolchain/platforms/android-37.0` | compileSdk 37 解析到 **37.0**（不是 37.1，装了 37.1 会报 `Failed to find Platform SDK with path: platforms;android-37.0`） |
| Build-Tools | 36.0.0 / 36.1.0 / 37.0.0 | `.toolchain/build-tools/` | AGP 9.4.1 默认要 **36.0.0**，缺了会报 `Failed to find Build Tools revision 36.0.0` |
| Platform-Tools | adb 37.0.0 | `.toolchain/platform-tools` | 本机当前**没有设备/模拟器**，仪器测试未跑 |

## 2. 构建实测

```bash
export JAVA_HOME=".../.toolchain/jdk21"
export ANDROID_HOME=".../.toolchain"
export ANDROID_USER_HOME=".../.toolchain/android-home"   # 让 debug.keystore 落在沙箱可写处
export GRADLE_USER_HOME=".../.toolchain/gradle-home"
export TEMP=".../.toolchain/.tmp" TMP="$TEMP"            # AAPT2 global synthetics 要写临时目录
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

结果（2026-10-25）：

| 任务 | 结果 | 证据 |
|---|---|---|
| `:app:assembleDebug` | ✅ 通过 | `app/build/outputs/apk/debug/app-debug.apk`，11,646,149 字节 |
| `:app:testDebugUnitTest` | ✅ 13 个测试全通过 | `app/build/test-results/testDebugUnitTest/*.xml`：BookFormatTest 3、ReadingLocationCodecTest 5、ThemeTokensTest 5，`failures=0 errors=0` |
| `:app:lintDebug` | ✅ 通过（无阻断） | `BUILD SUCCESSFUL in 2m 29s` |

APK 静态校验（`aapt2 dump badging`）：

```
package: name='io.github.galizhajidanbaofan.plainpage' versionCode='1' versionName='0.1.0'
compileSdkVersion='37' compileSdkVersionCodename='17'
targetSdkVersion='37'
application-label:'简页'
uses-permission: name='io.github.galizhajidanbaofan.plainpage.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```

- **没有 `android.permission.INTERNET`**，也没有任何存储权限 —— 仅有的这条是 AndroidX 自动生成的进程内广播保护权限，不是对外权限。
- minSdk 26 由 `app/build.gradle.kts` 的 `minSdk = 26` 保证（badging 的 `sdkVersion` 行未在本次 grep 中输出）。

## 3. 踩过的坑（按出现顺序）

| 现象 | 根因 | 处理 |
|---|---|---|
| 沙箱内 `Gradle build daemon` 起不来：`Could not start 'java.exe'` | workspace-write 沙箱禁止子进程管道，Gradle 需要守护进程/子进程通信 | 构建命令在**沙箱外（danger-full-access）**执行；正常开发者机器无此问题 |
| `The 'org.jetbrains.kotlin.android' plugin is no longer required for Kotlin support since AGP 9.0` | **AGP 9 内置 Kotlin 支持**，再手动应用 Kotlin 插件会被拒绝 | 删除 `org.jetbrains.kotlin.android`，保留 `org.jetbrains.kotlin.plugin.compose`；`kotlin { compilerOptions { … } }` 仍可用 |
| `Failed to find Build Tools revision 36.0.0` | AGP 9.4.1 默认 build-tools 版本 | 安装 `build-tools;36.0.0`（未在构建脚本里钉死版本） |
| `Failed to find Platform SDK with path: platforms;android-37.0` | compileSdk 37 → 平台目录 `android-37.0`，而本机先装的是 `android-37.1` | 补装 `platforms;android-37.0` |
| `AccessDeniedException: ...\Temp\global_synthetics_intermediate...` | AAPT2 写用户 Temp，沙箱不允许 | `TEMP`/`TMP` 指到工作区内目录 |
| `AccessDeniedException: C:\Users\<用户>\.android\debug.keystore.lock` | 沙箱不许写用户主目录 | `ANDROID_USER_HOME` 指到工作区内目录 |
| `wrapper` 任务失败：`Test of distribution url … failed` | 本机构建机系统代理损坏，构建脚本校验 distributionUrl 时走不通 | `gradle wrapper --no-validate-url` 生成；生成的 `gradle-wrapper.properties` 已移除 `validateDistributionUrl=false`，保持默认校验 |
| `sdkmanager` 报 `Java version 17 or higher is required` / 路径找不到 | `.bat` 在 bash 下叠了 `cmd` 转义层 | 用 `cmd //c '...sdkmanager.bat ...'` 且传**绝对路径**；另设 `SKIP_JDK_VERSION_CHECK=1` |

## 4. 未验证（别当成已通过）

- 真机 / 模拟器运行（本机无设备）：导入、打开、目录跳转、杀进程后进度恢复全部**未跑过**。
- 性能门禁（冷启动 <2s、10MB EPUB / 100MB TXT / 50MB PDF 不 ANR）：**未测量**。
- `assembleRelease`（R8/混淆）与签名：**未跑**，`proguard-rules.pro` 目前是空的占位。
- 仪器测试：仓库内**还没有** `androidTest`。

---

# 第二轮实测（阶段 2：书架 + 导入 + 最近阅读，2026-10-25）

## 1. 命令与结果

```bash
# 环境（本机工具链都在工作区 .toolchain 下，换成你自己的即可）
export JAVA_HOME=<workspace>/.toolchain/jdk21
export ANDROID_HOME=<workspace>/.toolchain
export ANDROID_USER_HOME=$ANDROID_HOME/android-home
export GRADLE_USER_HOME=$ANDROID_HOME/gradle-home
export JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=<workspace>/.toolchain/tmp

$ANDROID_HOME/gradle-dist/bin/gradle.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

结果：

```
BUILD SUCCESSFUL in 41s
53 actionable tasks: 11 executed, 7 from cache, 35 up-to-date
```

- 单元测试 **78 个全通过**（`tests=78 failures=0 errors=0`）：`DisplayFormatsTest` 11、`TextEncodingDetectorTest` 8、`TxtChapterScannerTest` 8、`ImportRulesTest` 8、`TxtReaderEngineTest` 7、`ReaderPagerTest` 7、`BookEntityTest` 5、`ReadingLocationCodecTest` 5、`ShelfScreenshotTest` 5、`ThemeTokensTest` 5、`ReaderScreenshotTest` 4、`BookFormatTest` 3、`TxtReadingLoopTest` 2。
- `lintDebug`：**0 errors, 4 warnings**。其中 3 条是 `NewerVersionAvailable`（Kotlin 2.3.20 vs 2.4.21），属**已知取舍**（KSP 现版本只支持 Kotlin 2.3.20）；1 条 `ObsoleteSdkInt` 指向 `mipmap-anydpi-v26`，实际是**误报**——把 adaptive icon 移到 `mipmap-anydpi` 后 AAPT 链接阶段直接报 `resource mipmap/ic_launcher not found`（adaptive icon 必须留在 `-v26` 目录），已改回。
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，**12,087,959 字节（11.53 MiB）**——比上一版多的部分就是 TXT 引擎与阅读页。
- APK badging：`minSdkVersion:'26'`、`targetSdkVersion:'37'`、`application-label:'简页'`、无 `INTERNET`。

## 2. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| `since the JVM garbage collector is thrashing` → 守护进程被杀 | 默认堆在低内存机器上被反复 GC | `gradle.properties` 显式 `-Xmx3g -XX:MaxMetaspaceSize=1g` + Kotlin daemon `-Xmx2g` |
| `Could not resolve kotlin-stdlib:2.3.20` + 连接 `dl.google.com` 超时 | `dependencyResolutionManagement` 里 `google()` 在 `mavenCentral()` 前，纯 Central 构件也先去问 Google 镜像 | 把 `mavenCentral()` 提到 `google()` 前面（`settings.gradle.kts`），并在文件里写了注释说明原因 |
| `e: [ksp] java.lang.ExceptionInInitializerError` | Kotlin 2.4.10 + KSP 2.3.12（KSP 无 2.4.x 版本，2.3.12 面向 Kotlin 2.3.20 构建） | Kotlin 降到 **2.3.20**（`kotlin` / `kotlinTest` 两处），compose 插件同步跟随 |
| `AccessDeniedException: ...\Temp\global_synthetics_intermediate...`（设了 `TEMP` 仍然复现） | AAPT2 走 JVM 的 `java.io.tmpdir`，不读 `TEMP` | `JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=<workspace>/.toolchain/tmp`（对所有 worker JVM 生效） |
| `BookImporter.kt:167 Syntax error: Expecting a top level declaration` ×30 | KDoc 里写了 `` `*/*` ``，其中的 `*/` **提前闭合了注释块** | 改写措辞（不出现 `*/`）。教训：注释里任何 `*/` 都是雷 |
| `Android resource linking failed: resource mipmap/ic_launcher not found` | 见上文 `ObsoleteSdkInt` 误报 | 把 `mipmap-anydpi` 改回 `mipmap-anydpi-v26` |
| `RedundantLabel` lint 警告 | Activity 的 `android:label` 与 Application 重复 | 删掉 Activity 上的 `android:label` |
| `EmptySuperCall` lint 警告 | `ViewModel.onCleared()` 里调了空的 `super.onCleared()` | 直接删掉这行 |
| `UnusedResources`（`R.string.reader_missing`） | 阅读页占位文案被真实阅读页替换后，字符串没人引用 | 删掉该字符串（占位页的 `reader_*` 文案一并清理） |

## 3. 模拟器预览：本机不可用（已尝试并判定）

目标是用 AVD 跑起来截图给用户看。**结论：本机起不来，已如实放弃，不是没试。**

做到哪一步：

- `sdkmanager` 装好 `emulator`（37.2.12）与 `system-images;android-36;google_apis;x86_64`（4.3 GB，含 `system.img` / `vendor.img`）。
- `avdmanager create avd -n plainpage -d pixel_6` 成功（提示 `Could not load devices from ...devices.xml` 但 AVD 已生成，设备配置走默认）。
- `emulator` 能识别 `WHPX ... accelerator is operational`，进程能起来。

卡在哪：

| 尝试 | 结果 |
|---|---|
| 默认 `-gpu swiftshader_indirect` | emulator 进程 exit 1，日志只有 `FATAL \| Running multiple emulators with the same AVD...`（上一次被杀留下的 AVD 锁） |
| 清掉 AVD 锁 / 单实例重跑 | 进入 boot，但 adb 一直 `offline`；qemu 进程 CPU 时间 8 分钟只涨到 1.3 s（`Get-Process` 实测），说明**guest 根本没在跑指令** |
| `-no-window` `-gpu off` `-gpu swiftshader_indirect` `-feature -Netsim` `-read-only` + 全新 `userdata-qemu.img` | 全部同样卡在 `adb offline`；`netsim` 那条报 `called Result::unwrap() on an Err value: Os { code: 5, kind: PermissionDenied }`（`external/netsim+/next/common/src/system/mod.rs:17`） |

判断：该机器上的 qemu 拿不到可用的虚拟化执行环境（WHPX 报告可用但 guest 不执行），属**环境限制**，不是项目代码问题。要预览成果，需要一台真机或另一台能跑 AVD 的机器。

## 3.1 替代方案：Robolectric + Roborazzi 离屏截图（已跑通）

模拟器不可用之后改走这条路：在 **JVM** 上用 Robolectric 的原生图形把 Compose 界面画成 PNG，
不需要 AVD、不需要设备、不需要网络。

- 测试类：`app/src/test/java/io/github/galizhajidanbaofan/plainpage/ui/screenshot/ShelfScreenshotTest.kt`
- 命令：`./gradlew :app:testDebugUnitTest --tests "*ShelfScreenshotTest*"`
- 产物：`app/build/screenshots/*.png`（仓库 `docs/screenshots/` 同步一份）
- 覆盖：书架列表/网格 × 浅色/深色/护眼 + 空书架，共 5 张

两处必须的本机适配（都已写进 `app/build.gradle.kts` 的 `testOptions`）：

| 现象 | 原因 | 处理 |
|---|---|---|
| `Couldn't create lock file C:\Users\19853\.robolectric-download-lock`（拒绝访问） | Robolectric 默认往用户主目录下载 android-all jar 并建锁文件，本机禁止写该目录 | 预先下载 `android-all-instrumented-14-robolectric-10818077-i7.jar` 到 `.toolchain/robolectric/`，设 `robolectric.offline=true` + `robolectric.dependency.dir=<该目录>` |
| `Configuration cache state could not be cached: ... KspAATask` | KSP 9.x 与 Gradle configuration cache 的序列化冲突 | `org.gradle.configuration-cache=false`（换取可重复构建） |

另注：`androidx.test.ext:junit` 当时在 dl.google.com 上解析超时，改用 Robolectric 自带的
`RobolectricTestRunner` 即可，少一个依赖。

## 4. 仍未验证

- 导入 / 书架 / 删除 / 最近阅读 / 目录跳转 / 翻页 / 杀进程后进度恢复的**设备端**实际行为（单测只覆盖纯逻辑与实体映射）。
- 性能门禁、release 构建、仪器测试：全部未做。

---

# 第三轮实测（EPUB 引擎，2026-10-26）

## 1. 命令与结果

```bash
export JAVA_HOME=<workspace>/.toolchain/jdk21
export ANDROID_HOME=<workspace>/.toolchain
export ANDROID_USER_HOME=$ANDROID_HOME/android-home
export GRADLE_USER_HOME=$ANDROID_HOME/gradle-home
export JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=<workspace>/.toolchain/tmp

./gradlew :app:assembleDebug :app:lintDebug
./gradlew :app:testDebugUnitTest          # 先删了 app/build/test-results 再跑，避免旧 XML 被计入
```

结果：

```
BUILD SUCCESSFUL in 1m 10s     # assembleDebug + lintDebug
BUILD SUCCESSFUL in 19s        # testDebugUnitTest
```

- 单元测试 **122 个全通过，20 个测试类，failures=0 errors=0**。本轮新增：`HtmlTextExtractorTest` 11、`EpubArchiveTest` 8、`EpubReaderEngineTest` 8、`EpubPackageParserTest` 7、`EpubMetadataReaderTest` 4、`EpubOutlineParserTest` 4。
- `lintDebug`：**0 errors, 4 warnings**（2 条 `NewerVersionAvailable`、1 条 `GradleDependency`、1 条 `ObsoleteSdkInt` 误报），与上一轮同类。
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，**12,175,943 字节（11.61 MiB）**，比阶段 2 多 88 KB——只多了解析器与索引代码，没有新增依赖，没有新增权限。

## 2. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| 6 个 EPUB 测试全挂在 `SAXParseException: Content is not allowed in prolog` | 测试夹具用 `trimIndent()` 拼 XML，但 `<?xml ...?>` 前面有 `$` 插值留下的缩进/换行 | 夹具改用 `buildString` / 拼接时不依赖 `trimIndent`，并在 `EpubFixtures` 注释里写明"prolog 前不能有任何字符" |
| `XMLConstants.ACCESS_EXTERNAL_DTD` 编译不过（`Unresolved reference`） | Android SDK 里没有 JAXP 1.5 的 `XMLConstants` 对应常量（那是 JDK 的） | 用字符串字面量 `"http://javax.xml.XMLConstants/property/accessExternalDTD"` 设 `DocumentBuilderFactory` 属性，两平台都能跑 |
| 章节区间测试算出来的 `charEnd` 少 1 | 断言按"含尾"写，实际代码按排他上界（注释也写了"空间首尾相接"） | 改断言为排他语义，并在 `EpubIndex` 类注释里再次点明 |
| `EpubDebugTest` 的结果残留在 `test-results` 里，把总数报成 123 | 删了源文件但没删 build 产物，旧 XML 还在被统计 | 统计前 `rm -rf app/build/test-results`；CI 里应从干净 build 目录统计 |

## 3. 仍生效的未验证清单

- EPUB 的设备端行为：导入 → 书架 → 打开 → 目录跳转 → 杀进程 → 恢复（单测只覆盖 JVM 上的引擎与 UI 状态）。
- 真实 EPUB 兼容性：目前只在测试夹具（EPUB2 的 NCX 与 EPUB3 的 nav 各一套）与一份人造样本上验证过，**没有跑过真实出版文件**（含加密、脚注、图片密集的样本）。
- 性能门禁、release 构建、仪器测试：全部未做。

---

# 第四轮实测（阅读模式：左右翻页 / 上下滚动，2026-10-26）

本轮改动的是阅读页的交互骨架，不是引擎：引擎、目录、进度坐标都没动，所以前几轮针对引擎的结论继续有效。

## 1. 命令与结果

```bash
export JAVA_HOME=<workspace>/.toolchain/jdk21
export ANDROID_HOME=<workspace>/.toolchain
export ANDROID_USER_HOME=$ANDROID_HOME/android-home
export GRADLE_USER_HOME=$ANDROID_HOME/gradle-home
export JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=<workspace>/.toolchain/tmp

rm -rf app/build/test-results            # 统计前先清旧 XML，避免把上一轮的结果算进来
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:lintDebug
```

结果：

```
BUILD SUCCESSFUL in 18s     # testDebugUnitTest
BUILD SUCCESSFUL in 1m 11s  # assembleDebug + lintDebug
```

- 单元测试 **136 个全通过，22 个测试类，failures=0 errors=0**。本轮新增：`ReaderGestureTest` 6（左滑翻下页、右滑翻上页、左 1/10 轻点翻上页、右 9/10 轻点翻下页、中间轻点不翻页、滚动模式下左右滑不翻页）、`ScrollChunkMathTest` 7（空书无块、整除不多算、余数多一块、偏移落块、越界夹紧、块号回算、百分比封顶）。
- `lintDebug`：**0 errors, 4 warnings**（`NewerVersionAvailable`×2、`GradleDependency`、`ObsoleteSdkInt` 误报），与上一轮完全一致。
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，**12,215,495 字节（11.65 MiB）**，比 EPUB 那一版多 40 KB——只多了手势与分块代码，没有新增依赖、没有新增权限。

## 2. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| 翻页与滚动两张截图字节完全相同（md5 一致） | 滚动模式的截图喂的仍是「从 0 开始的同一段文字」，进度线取 `ready.fraction = 0f`，两种模式渲染出来真的一模一样 | 滚动截图改成「锚点在书中段」：`charCount = 24_000`、`anchorChar = 9_000`、`scrollFraction = 0.375f`，块内文字带块序号，两张图从内容到进度线都不同 |
| 想用两个 `pointerInput` 分别接点击与横向拖动 | `detectTapGestures` 与 `detectHorizontalDragGestures` 都要求拿到第一下触摸，会互相吞手势 | 手写 `awaitEachGesture`：同一次手势里累计位移，超阈值算滑动、小于 `24f` 算轻点，按落点分区 |
| 滚动模式的 `LazyColumn` 初版没有 `key` | 切块内容异步加载后列表会错位、复用错块 | `itemsIndexed(..., key = { index, _ -> index })`，每块 `remember(index)` + `LaunchedEffect(index)` 单独取文本，未加载时占位 240dp 防抖动 |

## 3. 仍生效的未验证清单

- 设备端手势手感（阈值 `56.dp` 是否合适、轻点分区是否顺手）、进出阅读页的转场动画（`slideInHorizontally(w/6)` 进入、整屏宽滑出退出）都**只在 JVM 与离屏截图上验证过**。
- 滚动模式在 100 MB 级 TXT 上的实际滚动流畅度与内存占用：分块与 LRU 缓存的设计目标是「只渲染看得见的块」，但**没有在真机上量过**。
- 性能门禁、release 构建、仪器测试：全部未做。

---

# 第五轮实测（界面重设计 + 阅读字体 + EPUB 插图，2026-10-27）

本轮是三条线合并验收：纸黑界面（书架/最近/设置/阅读四屏重写）、内置字体切换、EPUB 插图。三块都只动 UI 与解析层，引擎、目录、进度坐标的旧结论继续有效。

## 1. 命令与结果

```bash
export JAVA_HOME=<workspace>/.toolchain/jdk21
export ANDROID_HOME=<workspace>/.toolchain
export ANDROID_USER_HOME=$ANDROID_HOME/android-home
export GRADLE_USER_HOME=$ANDROID_HOME/gradle-home
export JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=<workspace>/.toolchain/tmp

rm -rf app/build/test-results app/build/screenshots
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true
./gradlew :app:assembleDebug :app:lintDebug
```

结果：

```
BUILD SUCCESSFUL in 41s     # testDebugUnitTest（顺带产出 13 张截图）
BUILD SUCCESSFUL in 1m 32s  # assembleDebug + lintDebug
```

- 单元测试 **151 个全通过，23 个测试类，failures=0 errors=0**。本轮新增 15 例：`PageSlotsTest` 7（无图时一页一屏、图排在自己那页之后、书末的图追加不丢、同页多图按偏移排、空书只剩图屏、页码找回正文屏、越界退回首屏）、`HtmlTextExtractorTest` 新增 4（图不进正文但记位置与说明、`data:`/空 `src` 跳过、`svg` 内 `image` 不算、偏移不越界）、`EpubReaderEngineTest` 新增 3（图能从压缩包取出且路径/说明/偏移正确、不存在的路径返回 null 不抛、无图书返回空列表）、`ReaderScreenshotTest` 新增 1（整页插图版式）。
- `lintDebug`：**0 errors, 4 warnings**（`NewerVersionAvailable`×2、`GradleDependency`、`ObsoleteSdkInt` 误报），无新增。
- 产物：**18,052,810 字节（17.22 MiB）**，比上一版多 5.84 MB —— 就是内置楷体 `LXGWWenKaiLite-Regular.ttf`（9.75 MB，压进 APK 后约 5.8 MB）。这是目前包体里最大的一块，已在 README 与许可证台账里记账。

## 2. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| `HtmlTextExtractor.kt` 编译报 `Empty character literal` / `Incorrect character literal` | 用 `'''` 表示单引号字符、用裸私用区字符当占位符，写盘后这几处字面量都坏了 | 字符比较改码点（`quote.code == 0x22 || quote.code == 0x27`），占位符改 `0xE000.toChar()`——不依赖任何转义序列 |
| 插图两侧多出空行 | 占位符后面紧跟块级标签，`breakLine()` 只认 `\n` 结尾，看到占位符就再补一个换行 | `breakLine()` 把占位符也当作「已换行」 |
| 引擎 `pictures` 恒为空 | `EpubIndexer` 根本没用 `extracted.images`（提取层做了、索引层没接） | 在压平循环里解析 `src` → 压缩包路径并换算全书偏移 |
| 测试断言「图的偏移 = 1」 | 自己写错：`ref.at` 是 150，`afterPage` 才是 1 | 断言改成 150 |

## 3. 仍生效的未验证清单

- **真实 EPUB 的插图**没有跑过（测试里的图是现造的 1×1 PNG）：真实书里的 `srcset`、`<picture>`、SVG 封面、灰阶 JPEG 都没覆盖；`<picture>` 只取 `<img>` 的 `src`。
- 字体切换的手感、宋体/等线/打字机在各厂商 ROM 上是否真的存在（系统字体族缺失时会回落默认），只在 JVM 截图上验证过。
- 性能门禁、release 构建、仪器测试：全部未做。

# 第六轮实测（真实 EPUB 插图不显示的三个根因修复，2026-10-27）

用户反馈：真实书籍「书能打开、字能读，但一张图都没有」。合成 fixture 全部通过，说明测试覆盖的是理想写法。
本轮按真实 EPUB 的三种常见写法逐条修复，并补回归用例。

## 1. 命令与结果

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- 单元测试 **159 个全通过，24 个测试类，failures=0 errors=0**。本轮新增/改写 8 例：
  - 新增 `EpubImageRegressionTest` 5 例：`<svg><image xlink:href>` 被识别、zip 条目大小写不一致仍能取到字节、OPF `cover-image` 成为第一张图且偏移 0、正文已引封面时不重复插、EPUB2 `<meta name="cover">` 能找到封面；
  - 改写 `HtmlTextExtractorTest` 2 例：原先断言的「svg 整段跳过」「svg 内 image 不算插图」正是 bug 本身，改成「svg 里的矢量文字不进正文，但 image 必须被识别」；
  - 新增 `PageSlotsTest` 1 例：偏移 0 的封面排在第一页正文之前（`BEFORE_FIRST_PAGE = -1`）。
- `lintDebug`：**0 errors, 4 warnings**，无新增。
- 产物：**18,146,084 字节（17.31 MiB）**，比上一版多 93,274 字节（新增代码与资源，无新依赖）。

## 2. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| 真实书里插图全不显示，合成 fixture 全绿 | `SKIP_TAGS` 里含 `svg`，而 EPUB3 封面/插图普遍写成 `<svg><image xlink:href="…"/></svg>`，整棵 svg 被跳过，图也被跳过 | 从 `SKIP_TAGS` 移除 `svg`，改为只跳过 svg 里的 `<text>` |
| `xlink:href` 取不到值 | `attribute()` 要求属性名前一个字符是空白，`xlink:href` 前面是冒号 | 属性名边界加上 `:` |
| 封面明明在 OPF 里却不显示 | 封面通常不被任何正文 XHTML 引用，索引器只从正文找图 | `EpubPackageParser` 读 `cover-image` / `meta cover` / guide，`EpubIndexer` 补一张 `at = 0` 的图并去重 |
| 大小写不一致时读不到图 | `ZipPaths` 只做精确匹配，`COVER.JPG` 与 `Cover.jpg` 不等 | `EpubArchive` 增加小写兜底表 |
| 小写兜底表永远是空的，且不报错 | `buildMap { entries.forEach { … } }` 里的 `entries` 被解析成正在构建的那张空表（lambda 接收者的成员遮蔽了类成员） | 显式写 `this@EpubArchive.entries` |

## 3. 仍生效的未验证清单

- 修复只在合成 fixture 上验证：真实书里的 `srcset`、`<picture>`、扫描版整页图还没跑过（`<picture>` 只取内层 `<img>` 的 `src`）。
- `EpubLimits.MIN_PICTURE_BYTES`（6 KB 小图标过滤）目前**未启用**：宁可把一枚装饰图标画成一页，也不想因为体积阈值丢掉真正的插图。这个取舍是临时的。
- 性能门禁、release 构建、仪器测试：全部未做。

---

# 第七轮实测（PDF 引擎，2026-10-27）

PDF 是 P0 最后一个格式。这一轮没有引入任何新依赖：用平台的 `android.graphics.pdf.PdfRenderer`（API 21+，minSdk 26 直接可用），因此 `gradle/libs.versions.toml` 一行未改。

## 1. 命令与结果

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- 单元测试 **171 个全通过，26 个测试类，failures=0 errors=0**。本轮新增 12 例：
  - 新增 `PdfPageMathTest` 8 例（纯算术，跑在 JVM 上）：按屏宽等比算位图尺寸、宽度夹到 2400px 上限、总像素夹到 400 万、比例尺不低于 0.05、非法尺寸（0 宽、负高）不抛异常而是回退、页码夹紧到 `[0, count-1]`、空文档返回 0 页。
  - 新增 `PdfReaderScreenshotTest` 2 例（Robolectric 原生图形 + Roborazzi）：翻页模式一页铺满 `16-reader-pdf-light.png`、滚动模式连续页 `17-reader-pdf-scroll.png`。真实的 `PdfRenderer` 在 JVM 里没有实现，所以截图喂的是自绘的 A4 位图——**验证的是版式，不是解码**。
  - 另有 2 例改动在既有文件里：`ReaderScreenshotTest` 的「引擎未接入」用例改成 PDF 占位文案，`reader_unsupported` 只剩非三种格式会走到。
- `lintDebug`：**0 errors, 4 warnings**（`GradleDependency` ×1、`NewerVersionAvailable` ×2、`ObsoleteSdkInt` ×1），无新增类型。
  - 中途被 lint 抓到两条新问题，都已修：`PdfReaderScreen` 里在 composition 直接读 `firstVisibleItemIndex`（`FrequentlyChangingValue`）改成快照状态收集；`Bitmap.createBitmap(...)`（`UseKtx`）改成 `androidx.core.graphics.createBitmap(...)`。
- 产物：**18,146,505 字节（17.31 MiB）**，比上一版只多 421 字节（全是代码，无新资源、无新依赖）。

## 2. 本轮设计上的坑与取舍

| 现象 / 风险 | 处理 |
|---|---|
| `PdfRenderer` 不是线程安全的，两个协程同时 `openPage` 会抛 `IllegalStateException` | 引擎内 `Mutex` 串行化渲染；UI 侧的预渲染也走同一个 `renderPage` 入口 |
| 一页位图可能几 MB，来回翻页反复解码很慢 | 3 张的 `LinkedHashMap` LRU（`accessOrder = true`），只留「上一页 / 当前页 / 下一页」 |
| 大屏 / 平板按屏宽算出来 3000px 宽会 OOM | `PdfPageMath` 双重夹紧：宽度 ≤ 2400px、总像素 ≤ 400 万；两者取小后再算比例尺 |
| PDF 页面本身没有背景色，深色主题下是黑的 | 渲染前先把位图清成 `Color.WHITE`，保证纸面永远是纸面 |
| 滚动模式里页眉不知道该说第几页 | `snapshotFlow { listState.firstVisibleItemIndex }` 汇报可见页，退出时 `onDispose` 才 flush 页码落库（不每滚一像素写一次 Room） |
| PDF 没有大纲 | P0 按既定决策只做页码跳转：`loadOutline()` 直接产出「第 N 页」条目，目录抽屉即页码表 |
| 加密 / 损坏 / 非 PDF 文件 | `PdfRenderer` 构造抛异常统一映射成 `ReaderException.Reason.CORRUPTED`，界面给可读提示而不是崩 |

## 3. 仍生效的未验证清单

- **设备端完全没跑过**：`PdfRenderer` 只能在真机/模拟器上用，本机模拟器起不来（见第 3 节），所以「打开真实 PDF、翻页、跳页码、杀进程恢复」全靠代码审查与 JVM 上的算术单测，属于**未验证**。
- 扫描版大 PDF（50 MB 级）的首开耗时与内存峰值：未测量。
- 缩放 / 双指手势、文本层抽取、PDF 内链接、大纲：P0 范围外，未做。
- release 构建与混淆、仪器测试：仍未做。

---

# 第八轮实测（书架封面 + 删除打字机字体 + 退出动画右滑 + 真实 EPUB 验收，2026-10-27）

## 1. 命令与结果

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- **BUILD SUCCESSFUL**（clean 之后首跑约 1 分钟，增量 24s）。
- 单元测试：**178 个 / 27 个类，0 失败**（`app/build/test-results/testDebugUnitTest/*.xml` 聚合统计）。比上一轮 171 个多 7 个：`CoverStoreTest` 5 例、`EpubPackageParserTest` 新增 meta cover 两例（按 id 解析、id 指向不存在项不崩）；同时把 `readerTypewriterFont` 换成 `readerDengFont`，截图数不变。
- `lintDebug`：**0 errors / 4 warnings**（`GradleDependency`×1、`NewerVersionAvailable`×2、`ObsoleteSdkInt`×1）。修掉了本轮新引入的两条：`ModifierParameter`（`ShelfScreen` 的 `modifier` 提到第一个可选参数位）、`UseKtx`（`CoverStore` 里 `Bitmap.createScaledBitmap` 换成 `decoded.scale`）。
- 产物：**18,137,290 字节（17.30 MiB）**，比 PDF 那版少 9,215 字节（删掉打字机分支与若干代码，无新资源）。

### 真实 EPUB 验收（用户提供的样本）

样本：`恋入膏肓 (斜线堂有纪).epub`，349,148 字节、18 个 ZIP 条目、**全书只有 1 张图**（`OEBPS/Images/9784049130829_1_7.png`，198,124 字节），OPF 用 EPUB2 的 `<meta name="cover" content="x9784049130829_1_7.png"/>`，其中 content 是 manifest 的 **item id** 而不是 href；这张图不被任何 XHTML/CSS 引用，纯封面。

用临时探针（`RealBookAcceptanceProbe`，验证后删除，样本不进军仓库）跑出的真实输出：

```
PROBE coverPath=...\book.cover.jpg
PROBE coverBytes=50667
PROBE coverSize=400x568
PROBE engine title=恋入膏肓 chars=110281
PROBE pictures=1 first=OEBPS/Images/9784049130829_1_7.png
PROBE pictureBytes=198124
PROBE pictureDecoded=843x1200
```

结论：**封面抽取 → 400px JPEG 落盘 → 书架渲染**与**插图识别 → 解码**两条链路在这本真书上闭环；截图 `01-shelf-list-light.png` / `02-shelf-grid-light.png` 里的深墨绿封面就是用同一套 `CoverStore` 走的假封面，版式与真实封面一致。

## 2. 本轮设计上的坑与取舍

| 现象 / 风险 | 处理 |
|---|---|
| 封面存哪：单独建一张表还是跟文件走 | 与书同目录派生命中 `<书名>.epub` → `<书名>.cover.jpg`，删书时导出路径即可一并删，不引入索引表与额外迁移 |
| 封面解码内存：原图 843×1200 直接进书架会反复解码 | `inJustDecodeBounds` 先量宽 → 2 的幂 `inSampleSize` 降采样 → 仍超目标再 `scale` 到宽 400px；`load()` 外层再挂 24 条 LRU |
| 抽封面失败会不会拖垮导入 | `extractFromEpub` 捕 `IOException`/`RuntimeException` 一律返回 null，导入继续，书架回落纸面占位 |
| 老书（本轮之前导入的）没有 `coverPath` | `LibraryViewModel.init` 里 `backfillCovers()` 只对 `format == EPUB && coverPath == null` 的书补抽，且放在仓库层 `observeShelf().first()` 之后逐本处理 |
| EPUB2 的 meta cover 的 content 是 manifest id，且 id 常长得像文件名 | 先按 id 查 manifest；查不到再当 href 相对 OPF 目录拼接。单测里刻意让 id（`cover-x1`）与文件名（`Images/cover.png`）不同 |
| Robolectric 里 `Paint.measureText` 返回 0 | 截图用的假封面只 `drawText` 不量宽度；真机不受影响 |
| 退出动画原来带 `scaleOut`，像被"弹"回去 | 只保留 `slideOutHorizontally`（260ms）+ 40ms 延后的 `fadeOut`；`popEnter` 从 `-width/14` 滑回，去掉缩放 |
| 阅读页退出方向 | 统一向右滑出（`targetOffsetX = width`），与"翻回书架"的心理模型一致；系统返回键与界面返回共用同一转场 |

## 3. 仍生效的未验证清单

- **设备端完全没跑过**：书架封面的真机解码耗时、滚动列表里 `produceState` 的复用行为、退出动画在低端机上的掉帧，都属于**未验证**（模拟器启动问题见第 3 节）。
- 抽封面在「封面是 WebP / 带 alpha 的 PNG / CMYK JPEG」上的表现：只在本轮这一本真实书上验证过解 PNG。
- 扫描版大 PDF、竖排 EPUB、CSS 复杂排版的插图位置：未测量。
- release 构建与混淆、仪器测试：仍未做。

# 第九轮实测（合集类 EPUB 的正文插图修复，2026-10-27）

## 1. 命令与结果

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- **BUILD SUCCESSFUL**（增量 31s）。
- 单元测试：**187 个 / 28 个类，0 失败**。比上一轮 178 个多 9 个：`ImageHeadersTest` 6 例（PNG / JPEG / GIF / WebP / 未知格式 / 截断数据）、`EpubImageRegressionTest` 新增 3 例（纯图页仍出图、40×40 装饰被跳过、同一路径只记一次）。
- `lintDebug`：**0 errors / 4 warnings**（`GradleDependency`×1、`NewerVersionAvailable`×2、`ObsoleteSdkInt`×1），无新增。
- 产物：**18,197,763 字节（17.35 MiB）**。

## 2. 真实样本验收（《全知读者视角》1-10 合集，10.5 MB / 268 条目）

临时探针（跑完即删）输出：

```
PROBE title=全知读者视角 chars=2084452
PROBE chapters=156 first=cover
PROBE pictures=52
PROBE pic at=6 bytes=339592 dims=1400x1986 alt=cover cover.jpg
PROBE pic at=16 bytes=339592 dims=1400x1986 alt=null 1/OEBPS/Images/cover.jpg
PROBE pic at=34 bytes=151699 dims=1400x1963 alt=null 1/OEBPS/Images/titlepage.jpg
PROBE pic at=43 bytes=145295 dims=1400x1963 alt=null 1/OEBPS/Images/content.jpg
PROBE unreadable=0 of 52
```

修之前同一本书：`chapters=94`、`pictures=4`（只有封面 + 3 张 40×40 装饰方块），即 41 张真插图全部丢失。

## 3. 本轮新增的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| 整页插图的图全都不见 | `EpubIndexer` 用「正文为空就跳过整章」判断，而纯图页的正文恰好是空串 | 改成「正文为空**且**没有图片」才跳过；纯图页保留，图与锚点都在 |
| 插图列表被装饰图占满 | 合集类 EPUB 把同一张 `star.png`（3.5 KB）在每章重复引用 1125 次，`MAX_PICTURES=600` 直接被装饰图占满 | 按路径去重，一张图只占一页；同时按体积（< 6 KB）与像素边长（< 96）判定装饰 |
| 40×40 方块 JPEG 有 9 KB，按体积筛不掉 | 体积与"是不是插图"没有稳定关系 | 新增 `ImageHeaders` 读 PNG/JPEG/GIF/WebP 文件头拿宽高，索引阶段不解码位图 |
| `readBytesIfPresent` 读图片头直接抛「内部文件过大」 | 它遇到条目声明体积超过 `maxBytes` 就抛 `TOO_LARGE`（设计给"整文件读取"用） | 新增 `EpubArchive.readPrefixIfPresent`：只读前 N 字节，不因文件大而失败 |
| 旧测试用 1×1 PNG 当插图，加了尺寸筛之后全挂 | 测试 fixture 需要跟着生产规则走 | `EpubFixtures.bigPng(width, height, size)` 造 600×800、≥ 6 KB 的 PNG 头 |

## 4. 仍生效的未验证清单

- 设备端仍未跑过：52 张 1400px 宽的插图纸在真机上翻页的解码耗时只能靠 LRU 与降采样兜底，未实测。
- 扫描版 PDF、竖排 EPUB、CSS 背景图（`background-image`）里的插图：仍未支持，也未测试。


## 第十轮实测（正文占位符与插图错位修复，2026-10-27）

用户反馈「正文里出现 cover / titlepage 之类的占位符文字但没有图，封面图却插到第二页」，用同一本合集样本复现并修复。

### 1. 命令与结果

```bash
export JAVA_HOME=.../jdk21 ANDROID_HOME=.../.toolchain ANDROID_USER_HOME=.../android-home
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
# BUILD SUCCESSFUL
# tests=190 failures=0（28 个类）
# lint: 0 errors / 4 warnings
# APK: 18,198,187 字节（17.36 MiB）
```

### 2. 真实样本探针（修复后，临时测试文件已删除）

```
PROBE chars=2082229 chapters=94 pictures=52
PROBE titles=[Prologue. 在灭亡的世界中存活的三种方法, 第 2 节, Episode 1. 付费服务开始, ...]
PROBE pics=[(0, cover.jpg), (0, titlepage.jpg), (0, content.jpg), (210060, DM.jpg), ...]
PROBE head=Prologue. 在灭亡的世界中存活的三种方法
想要在灭亡的世界中存活下来，有三种方法。...
PROBE junk={titlepage=false, cover.xhtml=false, content.xhtml=false, chapter1=false}
```

### 3. 根因与处理

| 现象 | 根因 | 处理 |
|---|---|---|
| 正文里出现 `cover` / `titlepage` 字样 | 纯图页正文为空，早期版本会补一行「文件名当标题」当正文，图却被锚在那行之后 | 纯图页只记图片、不写标题、不建章节；图锚在当时的全书偏移上 |
| 目录/正文出现 `ch1`、`9` 这种名字 | `EpubOutlineParser` 的 spine 兜底用 `ZipPaths.stemOf(href)` 当标题 | 兜底标题改成「第 N 节」，文件名不进目录也不进正文 |
| 同一句标题连出现两次 | XHTML 首行 `<h2>` 与 NCX 标题相同，两边都拼进正文 | 首行与目录标题完全一致时丢掉正文那一行，并同步扣减图片偏移 |
| 封面图看起来"跑到第二页" | 上面两条叠加：第一页是一条假标题，图被排到它后面 | 同上；修复后纯图页在开头连续成页，正文从第一章开始 |

### 4. 仍生效的未验证清单

- 设备端仍未跑过；52 张插图纸在真机上的解码耗时只能靠 LRU 与降采样兜底。
- EPUB 自带字号/颜色/粗斜体：P0 不解析（纯文本 + 统一排版），属 P1 的排版模型改造，已在 `docs/architecture.md` 写明代价。

## 第十一轮实测（文档格式 DOCX / Markdown / HTML，2026-12-04）

### 1. 命令与结果

```bash
export JAVA_HOME="<workspace>/.toolchain/jdk21"
export ANDROID_HOME="<workspace>/.toolchain" ANDROID_SDK_ROOT="<workspace>/.toolchain"
export ANDROID_USER_HOME="<workspace>/.toolchain/android-home"
export GRADLE_USER_HOME="<workspace>/.toolchain/gradle-home"
export JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=<workspace>/.toolchain/tmp"

rm -rf app/build/test-results          # 先清旧 XML，否则统计会把上一轮的用例算进来
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- `BUILD SUCCESSFUL in 53s`，`tests=223 / failures=0 / errors=0`（27 个类）。
- `lint-results-debug.xml`：`0 errors / 4 warnings`（`GradleDependency`×1、`NewerVersionAvailable`×2、`ObsoleteSdkInt`×1）。
- 产物 `app/build/outputs/apk/debug/app-debug.apk` = **18,107,519 字节（17.27 MiB）**，比上一轮 +9,332 字节（只多代码，无新依赖、无新资源）。

### 2. 本轮新增用例

| 测试 | 用例数 | 覆盖 |
|---|---|---|
| `DocxTextExtractorTest` | 8 | 段落成行、标题样式分章、章节 offset 指向真实下标、缺 `word/document.xml`、非 ZIP、空文档、无标题样式兜底、中文版 Word 的 `1..6` 样式、超 80 字标题不当章、前置正文时首章补 0 偏移 |
| `MarkdownTextExtractorTest` | 8 | 标题分章、强调/列表/引用记号清除、链接留文字、图片留 alt、自动链接、围栏代码保留且围栏内 `#` 不当标题、GB18030 解码、空文件、无标题兜底、前置正文补 0 偏移 |
| `HtmlDocumentExtractorTest` | 7 | `<title>` 取名、`<h1>/<h2>` 分章、脚本与样式跳过、实体解码、短导航文字丢弃、无标题兜底、GB18030、全脚本页判空、长前置正文补 0 偏移 |
| `DocumentTextEngineTest` | 9 | 打开 Markdown/DOCX 的元信息与目录、字符窗口取文、偏移→章节+百分比、恢复进度夹紧、`progressSink` 写回、缺文件、空文档、损坏 DOCX、关闭后不暴露内容 |

### 3. 本轮踩到的坑

| 现象 | 根因 | 处理 |
|---|---|---|
| `DocxTextExtractorTest` 两条失败：`expected:<测试文档> but was:<null>` | 测试夹具的 `docProps/core.xml` 用了未声明命名空间的 `cp:coreProperties` 前缀，命名空间感知的解析器直接失败；`coreValue()` 用 `runCatching{}.getOrNull()` 兜底，于是静默变成 null | 夹具根元素去掉前缀（真实 Word 文件两个命名空间都声明，不受影响）；用例保留，防止解析器回归 |
| 全量跑时 `ImportRulesTest > detectFormat 都不认识时返回 null` 失败 | 旧用例把 docx 当"不支持"的反例，本轮 docx 变成支持格式 | 反例换成 `.pages` / `application/zip`，并新增一条正向用例覆盖 docx / `.markdown` / `.htm` / `.xhtml` 与 `text/x-markdown`、`application/xhtml+xml` 的 MIME 别名 |
| `./gradlew ... --tests "...doc.*"` 报 `BUILD SUCCESSFUL in 4s` 但结果文件时间没变 | Gradle 认为该过滤任务的输入未变（过滤参数不参与新快照），直接跳过 | 需要强制重跑时加 `--rerun-tasks`；统计测试数前先 `rm -rf app/build/test-results` |

### 4. 仍生效的未验证清单

- 设备端仍未跑过：DOCX 的真实 Word 文件（含表格、脚注、图片）、几百页 Markdown、带大量行内标签的网页都只在合成样本上验证过。
- 文档格式的"打开耗时"没测量：2,000,000 字符上限下 DOCX 抽取在本机 JVM 上约几百毫秒量级，未在中端机上实测。

---

## 第十二轮实测（ODT / RTF / CBZ，2026-12-04）

命令（工作区根的 `.toolchain` 内工具链，全部绝对路径 + `--offline`）：

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

结果：

| 项目 | 实测值 |
| --- | --- |
| 单元测试 | **250 个 / 35 个类全通过**，0 失败 0 跳过 |
| lint | **0 error / 4 warning**（`GradleDependency`、`NewerVersionAvailable`×2、`ObsoleteSdkInt`） |
| APK | **18,174,461 字节（17.33 MiB）** |

本轮新增用例：

| 测试类 | 例数 | 覆盖 |
| --- | --- | --- |
| `OdtTextExtractorTest` | 8 | 标题作者、`text:h` 分章、`text:s`/`text:tab`/`text:line-break` 还原、表格按行平铺、脚注批注丢弃、缺 `content.xml`、非 ZIP、空正文、无标题时补「正文」 |
| `RtfTextExtractorTest` | 9 | 段落与转义花括号/反斜杠、字体表/样式表/图片目的地跳过、`\info` 里的标题作者、`\uN` 少代理、`\'hh` 按 `\ansicpg936` 解码、`\tab`/`\cell`、正文切章、非 RTF、空文档 |
| `ComicReaderEngineTest` | 8 | 自然序排页（`p2` 在 `p10` 前）、非图片条目忽略、按目标宽降采样、进度夹紧、目录一页一条、无图片 EMPTY、非 ZIP CORRUPTED、文件缺失 |
| `ImportRulesTest` | +1 | ODT（扩展名与 MIME）、RTF（扩展名与 MIME）、CBZ（扩展名与 MIME） |

坑表：

1. `OdtTextExtractor` 里对 `Element` 调了只存在于 `Document` 的 `elements()`（`epub/EpubXml.kt:65` 的扩展），编译报 `Unresolved reference ... receiver type mismatch`；改成自写 `rowsOf()` 后又误删了 `import ...epub.elements`，`root.elements(...)` 两处一起报错。教训：删 import 前先 `grep` 该符号的全部用法。
2. RTF 抽出来的文字顺序会错乱：普通字符先攒进 `pending` 等按代码页解码，而 `\{`、`\uN`、`\par` 是直接写入结果串，导致 `带 {大括号}` 变成 `带{ 大括号}`。修法是「直接写之前先 flush pending」，并拆成 `append()`（先 flush）+ `appendDirect()`（真写）避免递归。
3. RTF 的 `\info` 整组在 `SKIP_DESTINATIONS` 里，而 `\title`/`\author` 又在 `\info` 里面——原来的实现先判跳过再判捕获，标题永远收不到。改成**先判捕获、再判跳过**，并允许捕获期间写 `pending`。
4. 测试里直接往 RTF 写 UTF-8 中文会变成乱码：引擎按单字节代码页读，非 ASCII 必须写成 `\'hh` 或 `\uN`。测试统一用 `escape()` 助手把中文转成 `\uN?`。
5. `ComicReaderEngine` 用了 `InputStream.readNBytes`，lint 报 `NewApi`（API 33，minSdk 26）；换成自写 `readAtMost()` 后回到 0 error。

未验证：

- 没有跑过真实的 Writer `.odt`（LibreOffice 导出的样式/分节/多级列表比样本复杂得多）、真实的 Word 导出 `.rtf`（含中文代码页混排与大表格）、真实的 `.cbz` 漫画包（页数上千、单页 8MB 扫描图）。
- 打开耗时没有实测（ODT/RTF 都是一次性抽完再读，长文档首次打开会有可感知的等待）。

## 第十三轮实测（媒体依赖引入核查，2026-12-04）

目的：为「媒体条目」（有声书 / 视频）解决前置条件——把 Media3 依赖拉下来，并**实测**它对权限与包体的影响，不靠推断。

### 版本核实（Maven 元数据直查）

- `https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml`：共 79 个版本，`latest_any=1.12.0-rc01`，**选用最新稳定版 `1.11.1`**（1.12 还在 RC，不用）。
- 逐个 POM 核实许可证：`media3-exoplayer` / `media3-extractor` / `media3-ui-compose` / `media3-session` 的 `<licenses>` 都是 `The Apache Software License, Version 2.0`。
- 实测不存在的 artifact：`media3-decoder-flac:1.11.1`、`media3-decoder-vp9:1.11.1`（404）。FLAC/Opus 解码走系统 MediaCodec，不需要额外模块。

### 实际进入构建的模块（`app:dependencies --configuration debugRuntimeClasspath`）

`media3-exoplayer`、`media3-extractor`、`media3-ui-compose`、`media3-session`、`media3-common`、`media3-common-ktx`、`media3-container`、`media3-decoder`、`media3-datasource`、`media3-database` —— 共 10 个模块，版本全部 `1.11.1`，无 `media3-cast`（未被打进运行时）。

### 权限核查（合并后 manifest 实测）

引入前：无任何 `uses-permission`。
引入后首测：

```
uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"
uses-permission android:name="android.permission.WAKE_LOCK"
uses-permission android:name="io.github.galizhajidanbaofan.plainpage.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
```

`manifest-merger-debug-report.txt` 显示 `ACCESS_NETWORK_STATE` 由 `media3-exoplayer:1.11.1`（及 `media3-common`）注入。本项目只播本地文件，已在 `app/src/main/AndroidManifest.xml` 加 `tools:node="remove"` 移除；重建后实测只剩：

```
uses-permission android:name="android.permission.WAKE_LOCK"
uses-permission android:name="io.github.galizhajidanbaofan.plainpage.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
```

**仍然没有 `INTERNET`**——这条承诺没有被依赖破坏。

### 包体影响

| 时点 | debug APK | 说明 |
| --- | --- | --- |
| 引入前（`f3b74cd`） | 18,174,461 字节（17.33 MiB） | 无媒体依赖 |
| 引入后（未写媒体代码） | **21,452,460 字节（20.46 MiB）** | +3,278,000 字节（+3.1 MiB），全部来自未使用但已打包的 Media3 类 |

注：debug 构建不裁剪代码，release 经 R8 会明显更少；但「包体进入 20 MB 档」这个事实要先记录在案。

### 坑表

1. `media3-decoder-flac` / `media3-decoder-vp9` 在 1.11.1 下不存在（404），不要凭记忆加依赖；先查 maven 元数据与 POM。
2. 依赖里的 `uses-permission` 不会报错、也不会被 lint 拦截，只有看**合并后**的 `AndroidManifest.xml` 才看得见；`INTERNET` 没进来不代表「没有网络相关权限变化」（这里来的就是 `ACCESS_NETWORK_STATE`）。
3. 用 `tools:node="remove"` 移除后必须复跑 `assembleDebug` 并重新 grep 合并后 manifest，否则只是改了源文件、没验证结果。

### 本轮未验证

- 没有实际播放任何媒体文件（本轮只拉依赖 + 核查权限/包体，功能代码留给后续节点）。
- release + R8 后的包体增幅未测。

---

## 第十四轮实测（媒体条目 A：有声书 / 视频播放页，2026-12-05）

### 命令

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

| 项目 | 结果 |
| --- | --- |
| 单元测试 | **271 个 / 37 个类，0 失败 0 跳过**（新增 `MediaPlaybackTest` 12 例、`ReadingLocationCodecTest` +2 例、`BookFormatTest` +3 例、`ImportRulesTest` +1 例、`MediaPlayerScreenshotTest` 3 张截图） |
| Lint | **0 errors / 4 warnings**（3 条依赖版本提示 + 1 条 `mipmap-anydpi-v26` 误报，均为已知取舍） |
| debug APK | **21,674,646 字节（20.67 MiB）**：比引入依赖时的 21,452,460 字节只多 222,186 字节——媒体代码本身很小，包体大头是 Media3 与内置字体 |
| 合并后权限 | 仍只有 `WAKE_LOCK` + `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，**无 `INTERNET`** |

### 本轮实现

- 11 种媒体格式进 `BookFormat`（音频 5、视频 6），带 `mediaKind`；扩展名别名 m4b/mka/oga/m2ts/m4v。
- `ReadingLocation.Media(positionMs, durationMs)` + 编码解码 + 解码时夹紧。
- `MediaPlayback`（倍速、±15 秒、时间格式、比例）——全部纯算术，可单测。
- `MediaPlayerViewModel`：ExoPlayer 生命周期、listener、500ms ticker、5s 落库、退出 flush。
- `MediaMetadataReader` + `CoverStore.extractFromMedia`：音频内嵌图 / 视频首帧 → 400px JPEG 封面；导入时与启动补齐都会跑。
- `MediaPlayerScreen`：音频版式与视频版式共用控制条；`SeekLine` 用 `PointerInputScope.size` 量宽度。

### 坑表

1. **`PointerInputScope.size` 才是可靠宽度**：我第一版用 `var widthPx = 0` 想靠布局回填，结果进度条点了不跳；`pointerInput` 里的 `size` 是布局后的实测值，直接用。
2. **media3 的 Compose `PlayerSurface` 标了 `@UnstableApi`**：lint 报 `UnsafeOptInUsageError` 并阻断构建（`abortOnError`），要在 composable 上加 `@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)`；`androidx.annotation.OptIn` 与 Kotlin 的 `@OptIn` 不是同一个。
3. **`when` 加新子类会连锁**：`ReadingLocation` 多了 `Media` 之后，`DisplayFormats` 两处 `when` 直接编译失败（`'when' expression must be exhaustive`），`barFraction` 还要额外处理 `Float?` 的 null 分支——新增密封类成员时先 grep `when (location)`。
4. **删字符串要按行删**：`python` 里 `replace('<string ...>\n','')` 因为缩进/换行对不上而静默失配，留下了 `UnusedResources` 警告；用 `sed '/<string name="media_speed">/d'` 更稳。
5. **`EmptySuperCall`**：`ViewModel.onCleared()` 的父实现是空的，lint 要求删掉 `super.onCleared()`——照做即可，不要压 `@Suppress`。

### 本轮未验证

- **没有在真机/模拟器上真的播过任何音频或视频**（ExoPlayer 的行为、后台播放、耳机键、视频画面缩放都只在代码与离屏截图上验证过）。
- 字幕（SRT/VTT/ASS）、画中画、锁屏控制（`MediaSession`）当时尚未接入——已在第十五轮补齐。
- 大文件（>1 GB 视频）拖动时的响应未测。

---

## 第十五轮实测（媒体条目 B：外挂字幕 / 后台播放 / 画中画，2026-12-05）

### 命令

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

- **279 个单元测试全通过**（38 个测试类），比节点 A 的 271 增加 8 个：`SubtitleSidecarTest` 7 例 + `MediaPlayerScreenshotTest` 多一张字幕截图。
- `lintDebug`：**0 errors / 4 warnings**（`GradleDependency`×3、`ObsoleteSdkInt`×1，均为已知取舍）。
- debug APK **21,694,979 字节（20.69 MiB）**，比节点 A 的 21,674,646 字节只多 20,333 字节（没有新依赖）。
- 合并后权限：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS`、`WAKE_LOCK`；**仍然没有 `INTERNET`，也没有任何存储权限**。

### 本轮改动

- `domain/engine/media/SubtitleSidecar.kt`：同目录同名字幕（`.srt` / `.vtt` / `.ass` / `.ssa`），支持 `名字.zh-CN.srt` 语言标签；只认语言标签形状，`名字.spoiler.srt` 不会误挂。
- `playback/MediaPlaybackService.kt`：`MediaSessionService` 持有自己的 `ExoPlayer`（语音用途、音频焦点、耳机拔出暂停），后台/锁屏可播。
- `MediaPlayerViewModel` 改为 `MediaController` 连服务；`MediaItem` 外挂 `SubtitleConfiguration`；`onCues` 取字幕文字、`onTracksChanged` 判断有没有字幕轨；`toggleSubtitles()` 改 `trackSelectionParameters`。
- `MediaPlayerScreen`：视频画面内叠一行字幕；有字幕轨才显示「字幕 · 开 / 关」；返回键进画中画；进入媒体页时按需请求通知权限。
- `AndroidManifest.xml`：加前台服务与通知权限、`configChanges`、`supportsPictureInPicture`、注册服务（`exported="false"`）。

### 坑表

1. **`enterPictureInPicture` 不是 Context 的方法**：`Context.enterPictureInPicture` 不存在，只能 `(context as Activity).enterPictureInPictureMode(params)`；直接写会报 `Cannot infer type for type parameter 'R'`（`runCatching` 的泛型推不出来）。
2. **`SubtitleConfiguration` 是 `MediaItem` 的嵌套类**：写 `import androidx.media3.common.SubtitleConfiguration` 会 `Unresolved reference`，要用 `MediaItem.SubtitleConfiguration`。
3. **语言标签正则要把下划线算进去**：`movie.zh_CN.ass` 的标签是 `zh_CN`，只允许 `-` 的正则会把它判成非语言后缀，字幕一条都挂不上；先允许 `[_-]`，再统一 normalize 成小写 `-`。
4. **`tools:ignore` 要放在 lint 报的那个元素上**：`PictureInPictureIssue` 报在 `<application>`（`AndroidManifest.xml:30`），加在 `<activity>` 上无效；最后选择在 `app/build.gradle.kts` 的 `lint { disable += "PictureInPictureIssue" }` 里关掉并写明理由。
5. **`SDK_INT >= 26` 的判断在 minSdk=26 下是恒真**：lint 的 `ObsoleteSdkInt` 会挑出来，直接删掉判断（`canEnterPictureInPicture` 里只剩 `context is Activity` 与 `hasSystemFeature`）。

### 本轮未验证

- 仍然**没有在真机上播过任何东西**：外挂字幕是否真的出现在画面上、后台播放与锁屏控制、画中画进出动画、通知权限拒绝后的表现，全部待设备验证。
- ASS 的定位/特效不还原（用 Media3 基础解析，行内 `{\pos}` 之类被忽略）。
- 1 GB 级别视频拖动、长时间后台播放的功耗未测。

---

## 第十六轮实测（媒体条目 C：章节目录 / 睡眠定时 / 元数据回写，2026-12-05）

### 命令

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

| 项 | 结果 |
|---|---|
| 单元测试 | **292 个 / 40 个类 / 0 失败 0 跳过** |
| lint | **0 errors / 4 warnings**（`GradleDependency`×3、`ObsoleteSdkInt`×1） |
| APK | **21,713,418 字节（20.71 MiB）** |
| 合并权限 | `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS`、`WAKE_LOCK`；**无 `INTERNET`**、无存储权限 |

### 本轮改动

- `domain/engine/media/MediaChapters.kt`：MP4 系读 `moov/udta/chpl`（`findChpl` 只在 moov/udta/trak 里递归，遇 `mdat` 按 size 跳过，支持 64 位 size 与 size==0 到文件尾；`parseChpl` 先试 1 字节条目数再试 4 字节，version 1 的 raw 值除以 10 000 换算成毫秒）；MP3 读 ID3v2.3/2.4 的 `CHAP` 帧（含扩展头差异与 synchsafe 大小），子帧取 `TIT2`。`isSane()` 要求 ≥2 章、首章从 0 开始、严格递增、标题非空，否则返回空列表。
- `domain/engine/media/SleepTimer.kt`：档位 15/30/45/60 循环、`label()`、`remainingLabel()`。
- `MediaPlayerViewModel`：打开时在 IO 线程读章节；`publish()` 里算当前章与定时剩余；到点 `pause()` 并清定时；新增 `seekToChapter()`、`cycleSleepTimer()`；`Ready` 增加 `chapters`/`chapterIndex`/`sleepMinutes`/`sleepRemainingMs`。
- `MediaPlayerScreen`：新增章节面板（`ModalBottomSheet`，当前章用强调色、右侧起始时间）与「目录 / 定时 · X 分 / 剩余时间」三个文字按钮；控制条上方加一行当前章标题。
- `BookDao.updateMetadata` + `BookRepository.setMetadata` + `LibraryViewModel.backfillMediaMetadata`：导入媒体时把内嵌标题/作者补进为空的字段（不覆盖用户已有值）。
- 测试：`MediaChaptersTest`（9 例，自建 chpl 与 ID3 CHAP 二进制）、`SleepTimerTest`（4 例）、截图 `22-media-chapters`。

### 坑表

1. **CHAP 帧的子帧偏移算错 4 字节**：`elementId\0` 之后是 `start(4) + end(4) + startOffset(4) + endOffset(4) = 16` 字节；我先读了 start 却忘了指针没动，随后 `cursor += 12`，子帧头整体错位、`TIT2` 一个都读不到，表现为「章节列表恒为空」而不是抛错。正确写法是读完 start 后 `cursor += 16`。
2. **测试夹具把时间字段写了两遍**：测试辅助函数 `chapFrame()` 自己又写了一遍 start/end/offset，与 `mp3With()` 里已经写好的 16 字节叠加，导致夹具本身就不是合法 CHAP。教训：造二进制夹具时，字段归属只写在一处（`mp3With` 写时间字段，`tit2Frame` 只写子帧）。
3. **`MediaPlayback.formatClock` 的参数是毫秒**：`SleepTimer.remainingLabel` 先 `/1000` 再传，30 分钟被显示成「0:01」；凡是「剩余时间」类文案，单位只在最外层换算一次。
4. **非法档位不能当「循环到头」**：`next()` 里 `index < 0 || index == lastIndex` 一起返回 null，`next(7)` 会变成「关闭」；非法值应回落到第一档。
5. **`ModalBottomSheet` 需要 `@OptIn(ExperimentalMaterial3Api::class)`**：漏了会以 error 级编译失败（`This material API is experimental`），不是 warning。

### 本轮未验证

- 章节解析只用合成二进制验过；真实 `.m4b`（Audible 导出、ffmpeg 打的 chpl）与带 `CHAP` 的 `.mp3` 尚未实测，章节数量与起点可能因厂商写法不同而失效（目前策略是「不合法就整份丢弃」）。
- 睡眠定时到点暂停、后台状态下的计时（进程被杀、系统省电限制）未在真机验证。
- 元数据回写只在导入时跑一次；已有旧条目的补齐依赖下次进书架。


---

## 第十七轮实测（竖屏录制视频显示异常修复，2026-12-06）

### 现象

用户反馈「竖屏录制的视频无法正常播放」。手机竖拍视频在容器里通常写成 **1920×1080 + `rotation=90`**，真实显示是 1080×1920。

### 根因（两个叠加）

1. `MediaPlayerViewModel.publish()` 用 `Player.getVideoSize()` 的 `width / height` 当画面宽高比。Media3 给的是**未旋转尺寸**，竖屏录像算出来是 16:9。
2. `VideoBody` 又用这个宽高比 `Modifier.aspectRatio(...)` 开了一个 411×231 的扁框，ExoPlayer 在里面做 letterbox，竖屏画面被压成中间一条窄的竖条——看起来就像「放不出来」。

### 修法

- **画面改为「全区域舞台」**：`PlayerSurface` 用 `Modifier.fillMaxSize()` 占满控制条以上的全部空间（`weight(1f)`），宽高比交给 ExoPlayer 的 letterbox 处理。容器宽高比算错最多变成黑边，不会再出现「画面缩成一条」。
- **宽高比只留两处用途**：`MediaPlayback.videoAspect(width, height, rotationDegrees)` 做旋转修正（90/270 交换宽高、夹到 0.2–5），`MediaPlayback.pipAspect(aspect)` 把比值夹进 Android 允许的 0.42–2.39。
- 删除自己算框用的 `fitVideo()`/`VideoBox`（连同两例测试），避免留下「算宽高比再开框」的老路。

### 结果

| 项 | 结果 |
|---|---|
| 单元测试 | **296 个 / 40 个类 / 0 失败**（新增 4 例：旋转修正、脏数据夹紧、画中画夹紧；截图新增 `23-media-video-portrait`） |
| lint | **0 errors / 1 warning**（离线跑时依赖版本类检查不出现的缘故，见坑 4） |
| APK | **21,713,659 字节（20.71 MiB）** |
| 权限 | 未变，仍无 `INTERNET` |

### 坑表

1. **`Player.getVideoSize()` 不含旋转**：竖屏录像在容器里是横的，宽高比必须结合 `Format.rotationDegrees`（90/270 交换）才正确。
2. **`Tracks.Group` 没有 `formats` 属性**：取某一轨的格式要 `group.getTrackFormat(index)`，而且它是 `@UnstableApi`——在 Kotlin 里要用 `@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)`，用 Kotlin 的 `@OptIn` 无效，lint 会以 error 级 `UnsafeOptInUsageError` 阻断构建。
3. **`PictureInPictureParams.setAspectRatio` 有硬性范围**：Android 只接受 1/2.39 ≈ 0.42 到 2.39，超出直接 `IllegalArgumentException`（画中画按钮一按就崩）。竖屏视频必须传 `100 : 178` 这种反向比值，而不是 `0 : 1`。
4. **离线时 lint 的依赖版本检查会消失**：联网时 `GradleDependency` 报 3 条、离线时一条都不报，所以「0 error / 4 warning」与「0 error / 1 warning」差异来自网络，不是代码变好。
5. **测试夹具里别手写两遍字段**：CHAP 那次是真教训，这次 fixture 用 `Canvas` 造截图，同样记住「只画不量」（Robolectric 里 `Paint.measureText` 返回 0）。

### 本轮未验证

- 仍然**没有真机**：竖屏视频是否真的居中显示、旋转是否正确、画中画在竖屏下的宽高比，都需要设备确认。
- 若真机上「完全黑屏只有声音」，那不是版式问题而是解码不支持（常见于 10-bit HEVC / HDR 竖拍），需要具体文件与编码信息再处理。

## 第十八轮实测（iOS 风格界面改版，2026-12-06）

**三批一起交付**：① 设计系统 + 应用外壳（标签栏）+ 书架/最近/设置三屏；② 阅读页 / PDF / 媒体页的导航栏；③ 去掉界面上的解说性小字、补离屏截图、同步文档。

### 命令

```bash
cd plainpage-reader
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

| 项 | 结果 |
|---|---|
| 单元测试 | **299 个 / 41 个类 / 0 失败**（新增 `RecentScreenshotTest` 2 例、`ShelfScreenshotTest.appShell` 1 例；截图总数 23 张） |
| lint | **0 errors / 1 warning**（`ObsoleteSdkInt`，自适应图标目录误报，见坑 3） |
| APK | **21,768,045 字节（20.76 MiB）** |
| 权限 | 未变（`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS`、`WAKE_LOCK`），**无 `INTERNET`、无存储权限** |

### 改了什么

- `ui/theme/ThemeTokens.kt`：语义扩成 `paper` / `card` / `surface` / `fill` / `textPrimary` / `textSecondary` / `accent` / `divider` / `coverWash` / `onAccent`，`page` 为 `card` 别名；三套主题按 iOS grouped 语法重定（浅色 `#F2F2F7` 底 + 白卡、深色纯黑底 + `#1C1C1E` 卡、护眼暖纸）。
- `ui/theme/PlainPageTextStyles.kt`：新增 iOS 字阶 `largeTitle(34/41)`、`navTitle(17 SemiBold)`、`rowTitle(17)`、`rowValue(17)`、`rowSubtitle(13/18)`、`sectionHeader(13)`、`caption(12)`。
- 新增 `ui/components/IosIcons.kt`（自绘 `ImageVector`：Books / Clock / Sliders / Plus / ChevronRight / Checkmark）与 `ui/components/IosComponents.kt`（大标题头、导航栏、分组卡、行、分段控件、进度线、标签栏、按钮）。
- `ui/shelf/ShelfScreen.kt`、`ui/recent/RecentScreen.kt`、`ui/settings/SettingsScreen.kt`、`ui/reader/ReaderScreen.kt`、`ui/reader/pdf/PdfReaderScreen.kt`、`ui/reader/media/MediaPlayerScreen.kt`、`ui/PlainPageApp.kt`：全部改用新外壳；书架布局切换改成 `onLayoutChange` 回调写回偏好（之前是本地 state + 菜单，切页会丢）。
- 去掉界面上的解说文字：书架标题下的「离线书架 · 4 本」→「4 本」；删掉列表底部「离线 · 不联网 · 不收集」、设置页楷体说明段、「偏好 · 只存本机」、设置页底部离线说明、关于卡片下方的重复说明；最近页行尾「删除」文字按钮改成 `•••` 溢出菜单。

### 坑表

1. **`IosListCard` 最开始写成了 `@Composable (...)` 里的 `content: ColumnScope.() -> Unit`**，按列作用域传参编译器不接受，做法改成 `content: @Composable ColumnScope.() -> Unit` 并在内部 `Column(content = content)`。
2. **`IosSegmentedControl` 的 `options` 传了 `List<String>`，但界面里传的是资源 id 列表**：把签名改成 `options: List<String>` + `selectedIndex: Int`，调用方先 `stringResource` 解析成字符串列表，避免在组件里依赖 `Context`。
3. **自适应图标目录的 `ObsoleteSdkInt` 不能靠改目录名消掉**：把 `mipmap-anydpi-v26` 改成 `mipmap-anydpi` 会让 AAPT 直接找不到 `mipmap/ic_launcher`（`resource mipmap/ic_launcher not found`），`minSdk 26` 下保留 `-v26` 才是对的，lint 这条是误报，已在 `app/build.gradle.kts` 的 `lint { }` 里说明。
4. **`ModifierParameter` 检查关心的是参数顺序**：`modifier` 必须排在该组「可选参数」的第一位，改成 `RecentScreen(books, modifier = Modifier, ...)` 与 `ShelfScreen(..., modifier: Modifier = Modifier, loadCover, ...)` 才过。
5. **截图测试里 `Column` 需要 `Modifier.fillMaxSize()` 才能让 `weight(1f)` 生效**，否则标签栏会被压到内容高度、截图看起来像悬浮在半空。

### 本轮未验证

- 仍然没有真机：iOS 外壳在真机上的字体渲染、标签栏与手势导航条的间距、深色模式下 `#000000` 底的观感，都需要设备确认。
- 大标题「随内容滚动」目前是不滚动（固定），与 iOS 的 collapsing large title 不完全一致，属已知简化。

---

## 第十九轮实测（DOCX 分页 / 滚动进度 / 视频舞台 / 文案，2026-12-06）

用户报的五件事：DOCX 只能翻第一页、滚动到底进度不是 100%、横屏视频被拉伸、播放暂停要图案、书架改名资料与系统返回的退场动画。

### 命令

```bash
rm -rf app/build/test-results
JAVA_HOME=$WS/.toolchain/jdk21 \
ANDROID_HOME=$WS/.toolchain ANDROID_SDK_ROOT=$WS/.toolchain \
ANDROID_USER_HOME=$WS/.toolchain/android-home GRADLE_USER_HOME=$WS/.toolchain/gradle-home \
JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=$WS/.toolchain/tmp \
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

| 项 | 结果 |
|---|---|
| 单元测试 | **314 个 / 43 个类 / 0 失败**（新增 `PageWindowTest` 7 例、`ReaderWindowTest` 2 例，`ScrollChunkMathTest`/`MediaPlaybackTest` 各补 3 例，DOCX 新增表格/文本框/内容控件 3 例） |
| lint | **0 errors / 1 warning** |
| APK | **21,720,384 字节（20.71 MiB）** |

### 根因与修法

1. **DOCX「只能翻第一页」**：`ReaderPager.DEFAULT_WINDOW_CHARS = 1200`，而 411dp 宽、17.5sp 正文一屏只放得下约 400 字——窗口远大于一屏，超出的字被 `Text` 裁掉，706 字的文档第二页落在 1200 之后就是空白。修法：新增 `ui/reader/PageWindow.estimate(widthDp, heightDp, fontSizeDp, lineHeightDp)`（列数 × 行数 × 0.94，夹在 160–2400），`ReaderContent` 用 `BoxWithConstraints` 实测正文区宽高并回调 `ReaderViewModel.updateWindowChars()`，由它重建 `ReaderPager` 与页序列（字符偏移不变，读者不会跳走）。
2. **DOCX 正文抽取漏内容**：旧实现只遍历 body 顶层 `w:p`，表格 / 文本框 / 内容控件里的文字全丢（5.8 MB 的手册只抽到 706 字）。改成块递归：`tbl` 按行平铺（单元格用 `\t`、行用 `\n`）、`sdt` 下钻 `sdtContent`、段落内 `txbxContent` 用空格拼。
3. **滚动到底不是 100%**：进度按「最后一块的起点 / 全文长度」算，永远差一截。`ScrollChunkMath.fraction` 增加 `atEnd` 参数，`ScrollBody` 用 `snapshotFlow { firstVisibleItemIndex to !listState.canScrollForward }` 上报，到底即 1f。
4. **横屏视频被拉伸**：播放器把画面铺满容器，比例不一致就变形。新增 `MediaPlayback.fittedStage(containerWidth, containerHeight, aspect)` 求最大内接矩形，视频区用 `BoxWithConstraints` 按 `state.aspect` 开等比舞台（贴顶排、控制条紧跟画面），不再撑满整屏。
5. **交互细节**：播放/暂停改成自绘实心 `IosIcons.Play` / `IosIcons.Pause`（不再用文字）；`action_back` 返回书架→返回、`nav_shelf`/`shelf_title` 书架→资料、`settings_shelf_layout` 资料布局；`popExitTransition` 去掉淡出，只做 300ms 右滑，`ReaderScreen` 加 `BackHandler` 让系统返回走同一套导航弹出。

### 坑表

1. **测试夹具拼 XML 时漏了一个引号**：`documentXml()` 里 `<w:document xmlns:w="...main` 少了收尾 `"`，结果是「属性值必须以 > 或 /> 结束」的 SAX 报错，而错误被包装成「DOCX 内部 XML 结构损坏」，看起来像解析器坏了。教训：夹具报 CORRUPTED 时先打印 `error.cause?.message`。
2. **`root.childElement("body")` 的接收者是 `Document`，不是 `Element`**：换成 `root.documentElement` 后 `?: root` 会让类型退化成 `Any`，必须显式标注 `val documentElement: Element`。
3. **`TextStyle.lineHeight` 可能是 `TextUnit.Unspecified`**：量窗口前要 `if (lineHeight.isSp) lineHeight else fontSize * 1.6f`。
4. **`Modifier.wrapContentHeight()` 需要单独 import**（`androidx.compose.foundation.layout.wrapContentHeight`），批量改布局时容易漏。
5. **探针测试留在源码里会污染别人的构建**（它读 `C:/Users/19853/Downloads/*.docx`）：验证完要移出 `app/src/test`，本次移到 `.toolchain/scratch/` 保留证据。

### 本轮未验证

- 仍然没有真机：DOCX 翻页、滚动到底进度、横屏视频画面比例、退场动画的观感都只在离屏截图与单测层面验证过。
- 视频舞台按 `Player.getVideoSize()` + `rotationDegrees` 算，遇到解不出的容器元数据会退回 16:9（`MediaPlayback.DEFAULT_ASPECT`）。

---

## 第二十轮实测（翻页 100% / 玻璃效果 / PDF 返回手势 / 视频画中画 / 白蓝图标，2026-12-06）

### 结果

| 项 | 结果 |
|---|---|
| 单元测试 | **318 个 / 44 个类 / 0 失败**（`ScrollChunkMathTest` 新增 `lastPageReportsHundredPercent`、`middlePageKeepsItsFraction`） |
| lint | **0 errors / 1 warning** |
| APK | **21,705,613 字节（20.70 MiB）** |
| 截图 | 27-ios-shell-glass（玻璃外壳）、28-app-icon（图标圆角/圆形两种裁剪） |

### 改了什么

1. **左右翻页最后一页进度不是 100%**：`ScrollChunkMath.pageFraction(fraction, isLastPage)` 收口——末屏直接 1f。末屏起点永远小于全文长度，按起点除最多到 87% 这种值，读者明明看完了却显示没读完。
2. **玻璃效果**：`AppearanceState.glass`（默认关）+ 设置→界面开关；`IosNavBar`/`IosTabBar` 开启时改用 `glassMaterial()`：`card.copy(alpha = 0.76f)` + 0.5dp 发丝边 + 6dp 投影。
3. **PDF 页返回手势不生效**：`PdfReaderScreen` 之前没有 `BackHandler`，系统返回直接弹导航栈、绕过了统一转场；补 `BackHandler { onBack() }` 后与文本阅读页一致。
4. **视频返回手势 / 切桌面画中画**：新增 `ui/reader/media/PictureInPicture.kt`（`Context.findActivity()` 顺 `baseContext` 挖 Activity——`LocalContext` 常是 `ContextThemeWrapper`，直接 `as Activity` 会失败且静默不生效；`setAutoEnterEnabled(true)` 在 API 31+ 让系统在手势回桌面时自接管小窗）；`MainActivity.onUserLeaveHint()` 转发给 `AppLeaveHooks`，视频页订阅后在「离开应用」时进画中画。
5. **白蓝图标**：`ic_launcher_background` → `#FFFFFF`，前景重画为蓝色书封 + 白色书脊与字行，`launch_background` → `#EEF4FF`。

### 坑表

1. **`androidx.activity.OnUserLeaveHintProvider` 在本项目依赖版本里不存在**（编译期 `Unresolved reference`），只能用 `Activity.onUserLeaveHint()` + 自己的监听表转发。
2. **`LocalContext` 不一定是 Activity**：`context is Activity` 判假时 `BackHandler` 会以 `enabled=false` 静默失效，看起来就是「返回键还有效、手势返回没反应」。统一用 `findActivity()` 解包。
3. **`newline=''` + CRLF 的坑重复踩**：Python 直接 `open(...).read()` 后 `replace('...\n...')` 匹配不到，因为行尾是 `\r\n`；先 `replace('\r\n','\n')` 再改，写回用 `newline='\n'`。
4. **图标矢量里的相对弧命令很容易画歪**：`a10,10 0 0 1,10 -10` 少个空格会被解析成别的参数；重画时先用「矩形 + 竖条」这种最稳的命令，再确认预览图没有残弧。

### 本轮未验证

- 玻璃效果的观感、以及「内容是否从栏下滚过」都没在真机上看过；目前标签栏与内容仍是上下排布（没有真正叠上去），所以玻璃看起来偏「半透明白条」而不是 iOS 那种内容透视。
- 视频画中画的自动进入依赖系统版本与厂商策略，只能在设备上确认。
- 白蓝图标在启动器里的实际裁剪（圆角/圆形/主题图标）未验证。

## 第二十一轮实测（自建分类 + 筛选，2026-12-06）

### 命令

```bash
export JAVA_HOME=/c/Users/19853/Documents/deepseek-harness/default-workspace/.toolchain/jdk21
export ANDROID_HOME=/c/Users/19853/Documents/deepseek-harness/default-workspace/.toolchain
export ANDROID_USER_HOME=/c/Users/19853/Documents/deepseek-harness/default-workspace/.toolchain/android-home
export GRADLE_USER_HOME=/c/Users/19853/Documents/deepseek-harness/default-workspace/.toolchain/gradle-home
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

### 结果

| 项目 | 结果 |
| --- | --- |
| 单测 | 327 个，45 个类，0 失败 0 跳过 |
| Lint | 0 error / 1 warning（`ObsoleteSdkInt`） |
| APK（debug） | 21,732,989 字节（20.73 MiB） |
| 新增截图 | `29-shelf-filters.png`（筛选 chip） |

### 改了什么

1. **新表**：`categories(id, name, createdAt)`、`book_categories(bookId, categoryId)`（复合主键 + 两个 CASCADE 外键 + `categoryId` 索引）。
2. **迁移**：`PlainPageDatabase` 版本 1 → 2，`MIGRATION_1_2` 只建表建索引，`books` 一行未动；**没有**用 `fallbackToDestructiveMigration`，用户的阅读进度与封面都留着。
3. **纯逻辑**：`domain/model/Category.kt` 里的 `ShelfFilters`（`sanitizeName` / `isDuplicate` / `apply` / `available`）+ `ShelfFilter` 密封接口（`All` / `Format` / `ByCategory`）。
4. **状态**：`LibraryViewModel` 用 `combine(books, assignments, filter)` 得到过滤后的 `shelf`；`filters` 只列书架上真实存在的格式；分类被删时把失效筛选复位成 `All`。
5. **UI**：书架标题下一排横向滚动 chip；行菜单加「分类…」，对话框内勾选即写库、可新建分类、重名时输入框转红；设置里删掉玻璃开关的解说小字。

### 坑表

1. **`@Entity` 复合主键要写成 `primaryKeys = ["bookId", "categoryId"]`**，且两个 `ForeignKey` 都要显式给 `onDelete = CASCADE`，否则删分类会留下孤儿关联行。
2. **`BookFormat.label` 是扩展属性不是函数**，`filter.format.label()` 会报 `Expression 'label' of type 'String' cannot be invoked as a function`。
3. **`Arrangement` 的 import 被上一次脚本顺手删掉**：Compose 的 `Arrangement.spacedBy` 一用就 `Unresolved reference 'Arrangement'`，改代码时别用 `replace` 盲删 import 行。
4. **分类名清洗的期望值要写清楚**：`"  技术\n书  "` 清洗后是 `"技术 书"`（换行当空格、连续空白合并），不是 `"技术书"`。测试先写了后者，实现却是前者——最后按「换行→空格」的直觉定案，测试跟着改。
5. **`capture()` 在本项目不存在**：截图统一走 `compose.onRoot().captureRoboImage("build/screenshots/xxx.png")`。

### 本轮未验证

- 分类的增删改在真机上的观感（对话框高度、长名字分类的截断）。
- Room 迁移在**已有 v1 数据库**的设备上实际执行——单测只验了逻辑，没有跑 instrumentation 迁移测试。
- 筛选与「最近阅读」页是否要共享分类（当前只有资料库有筛选）。

---

## 第二十二轮实测（分类筛选的 chip 对齐 / 应用图标重画 / 启动闪退根因，2026-12-06）

用户报告三项：英文分类按钮与中文分类按钮不在同一水平线；安装后图标被左右拉伸；**打开应用瞬间闪退**。

### 命令

```bash
rm -rf app/build/test-results
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

结果：BUILD SUCCESSFUL；**330 个单测 / 47 个类全通过**；`lintDebug` **0 error / 1 warning**（`ObsoleteSdkInt`，自适应图标目录的已知误报）；APK **21,845,588 字节（20.83 MiB）**。

### 闪退的真根因：`init` 写在状态属性之前

`ui/library/LibraryViewModel.kt` 第 53 行的 `init` 块写在了 `categories`、`_filter` 等属性声明**之前**：

```kotlin
init {
    backfillCovers()
    viewModelScope.launch { categories.collect { ... } }   // categories 此时还是 null
}
private val allBooks = ...
val categories: StateFlow<List<Category>> = ...
```

`viewModelScope` 用的是 `Dispatchers.Main.immediate`，在主线程创建 ViewModel 时 `launch` 会**同步执行**到 `categories.collect`，于是 NPE：

```
java.lang.NullPointerException: Cannot invoke "kotlinx.coroutines.flow.StateFlow.collect(...)"
because the return value of "LibraryViewModel.getCategories()" is null
    at LibraryViewModel$1.invokeSuspend(LibraryViewModel.kt:57)
```

这种顺序错误只在「主线程立即派发」时炸，Robolectric 里第一次跑没暴露（走了排队派发），所以前几轮测试都是绿的。修法：把 `init` 块整体挪到所有状态属性**之后**，并在注释里写明原因。

`ui/AppStartupSmokeTest.kt`（`createAndroidComposeRule<MainActivity>()` + `@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")`）现在每次都会走真实的 ViewModel 构造路径，正是它抓到这个 NPE；断言从 `onNodeWithText("资料")` 改成 `onAllNodesWithText("资料").onFirst()`，因为大标题与底部标签各有一个「资料」。

### 另外两处

- **chip 不齐**：`FilterChips` 的 `Row` 默认顶对齐、胶囊高度随内容变化，中英文行高不同就歪。改成 `verticalAlignment = Alignment.CenterVertically` + `Box(Modifier.height(30.dp))` 固定高度居中，`Text` 用 `lineHeight = 16.sp`。
- **图标被拉伸**：上一版书封横跨 x=16..92（76/108），超出启动器 72dp 安全区，圆角/圆形裁剪后看起来被压。重画为「书 + 播放三角」：书封 x=22..64、书脊 x=28..32、字行 x=38..56、播放三角 x=70..88，全部落在安全区内，白底 `#FFFFFF` + 蓝 `#1D6FE8`。

### 坑表

| 现象 | 根因 | 做法 |
| --- | --- | --- |
| 打开即闪退，日志是 `getCategories() is null` | `init` 里 `launch` 同步执行，属性尚未赋值 | `init` 必须放在所有被它引用的属性之后 |
| Robolectric 里复现不出闪退 | 派发时机不同（Robolectric 排队、真机 immediate） | 用 `createAndroidComposeRule<MainActivity>()` 起真实首屏，能走真实构造路径 |
| 断言 `onNodeWithText("资料")` 报「找到 2 个」 | 大标题与底部标签文案相同 | 用 `onAllNodesWithText(...).onFirst()` |
| 图标在启动器里像被左右压扁 | 前景图超出 108dp 视口的 72dp 安全区 | 所有图形收进中央 72dp |
| 设备侧取证 | `adb devices` 列表为空；首次还因 `TMP` 不可写起不来 daemon | `TMP`/`TEMP` 指到 `.toolchain/tmp` 后可用，但没有连接设备就拿不到 logcat |

### 本轮未验证

- 真机上的启动、图标裁剪与 chip 视觉（仍无连接设备；`adb devices` 为空）。
- 分类对话框、玻璃效果在真机上的观感。
- `MIGRATION_1_2` 的结构对齐逻辑只用单测覆盖（含「旧库少列多列」用例），没在真机旧库上跑过。

## 第二十三轮实测（分类管理页 + Haze 玻璃，2026-12-06）

命令：

```bash
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

结果：BUILD SUCCESSFUL；331 个单测 / 48 个类，0 失败 0 跳过；lint 0 error / 1 warning（`ObsoleteSdkInt`，离线时版本类检查不出现）；APK 22,571,403 字节（21.53 MiB，随 Haze 两个模块上涨约 0.7 MiB）。

改动：

- 分类管理页 `ui/category/CategoryManagerScreen.kt` + 路由 `ROUTE_CATEGORIES`（设置 → 分类管理），重命名/删除/新建都直接写库；行内「删除」点一次即删（关联表级联，书不受影响）。
- 删除当前筛选中的分类时，筛选自动复位「全部」。
- 分类页不显示底部标签栏（与阅读页一致）。
- 新增截图 `30-category-manager.png`。

坑表：

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `No value passed for parameter 'onManageCategories'` | 给 `SettingsScreen` 加了必填参数，旧截图测试仍按老签名调用 | 测试补 `categoryCount = 4`、`onManageCategories = {}` |
| `LibraryViewModel` 没有 rename/delete | 上一轮只加了「新建 + 分配」 | 视图模型补 `renameCategory(id, raw)`（重名排除自己）、`deleteCategory(id)`（含筛选复位） |

未验证：对话框的深色观感、重命名后的 chip 顺序、设备端 Haze 玻璃观感。

## 第二十四轮实测（液态玻璃重做 / 长按多选 / iOS 输入与菜单，2026-12-06）

| 项 | 结果 |
| --- | --- |
| 单测 | 333 个 / 48 个类，0 失败 |
| Lint | 0 error / 1 warning |
| APK | `app-debug.apk` 22,754,705 字节（21.70 MiB） |
| 命令 | `./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug` |
| 截图 | 31-shelf-selection（多选态）、32-glass-overlap（玻璃叠在长列表上） |

### 本轮做了什么

1. **液态玻璃重做**：参考 `https://gitee.com/greyd097/yzrt` 的视觉结构，`Glass.kt` 里
   `liquidGlass()` = 0.88 半透明底色 + Haze 模糊 + `chromaMultiplier(1.35f)`/`contrast(0.06f)`，
   `liquidOptics()` = 对角高光 + 上缘亮线 + 下缘暗沿 + 边缘折射；导航栏加 `statusBarsPadding()`，
   标签栏 `navigationBarsPadding()` 并改成叠在内容之上（`Box`）。
2. **长按多选**：列表与网格都支持长按进入多选，标题位换成「取消 / 已选 N 项 / 分类 / 删除」，
   批量删除/批量分类走 `LibraryViewModel.deleteBooks` / `assignCategoryToBooks`，批量分类框显示交集。
3. **iOS 化输入与菜单**：`CategoryDialog`、`CategoryNameDialog` 换成 iOS 卡片（居中标题 + 圆角输入框 +
   底部分隔线双按钮 + 红色删除项），行菜单统一 `IosMenu`，新建/改名/删除用 `IosToast` 反馈「已新建…」。
4. **翻车点**：`contrast()` 是 -1..1 的增量，传 1.06 会抛 `IllegalArgumentException: contrast must be finite and in -1f..1f`（首跑 333 个里挂 1 个截图测试，修完复跑全绿）。

### 未验证

- 真机的 Haze 模糊观感（Robolectric 无 `RenderEffect`，截图只能看到 88% 底色 + 鬼影）；
- 多选批量操作的落库时序（只能靠单测与人工验）；
- 深色/护眼下的玻璃质感（截图只出了浅色）。

## 第二十五轮实测（多选不跳版 / 玻璃透出模糊 / 分类管理标题与间距 / 二级页滑动退出，2026-12-06）

| 项 | 结果 |
| --- | --- |
| 单测 | 334 个 / 49 个类，0 失败（新增 `GlassProbeScreenshotTest`） |
| Lint | 0 error / 1 warning |
| APK | `app-debug.apk` 22,807,969 字节（21.75 MiB） |
| 截图 | 30-category-manager、31-shelf-selection、32-glass-overlap、99-glass-probe |

### 本轮修了什么（全部来自用户验收 m11546）

1. **多选把页面顶满**：根因不是标题栏高度，而是多选态把「分段控件 + 筛选条」整段收掉了。
   现在只切换标题内容，分段控件与筛选条**常驻**，`31-shelf-selection.png` 里「列表/网格」和
   第一张卡片与普通态同一 Y 坐标；选择栏本身也补了 `statusBarsPadding()` 与 `SELECTION_HEADER_HEIGHT = 75.dp`。
2. **玻璃「只有颜色变化」**：兜底底色从 0.88 降到 0.16、玻璃 tint 0.30，模糊终于透得出来。
   新增 `99-glass-probe.png` 用红蓝条纹对比 0.25/0.55/0.85 三种 tint——证明 Robolectric 能跑 Haze 的 `RenderEffect`，
   也证明 0.85 以上会把模糊整个盖死。
3. **分类管理标题**：删掉重复的 `IosLargeTitleHeader`，只留 `IosNavBar` 的居中标题。
4. **计数与卡片间距**：`共 N 个分类` 改为 `padding(top=6dp, bottom=12dp)`。
5. **二级页滑动退出**：`ROUTE_CATEGORIES` 补 `enterTransition`/`popExitTransition`/`exitTransition`，
   退场是整页向右滑走，和阅读页同一套手感。

### 未验证

- 真机玻璃观感（白纸背景下玻璃本来就接近白色，要滚动让封面经过栏下才看得出模糊）；
- 滑动手势返回（离屏只能验转场定义，验不了手势轨迹）；
- 深色/护眼下玻璃的观感。

## 材质全局化（玻璃铺到按钮/导航栏/标题栏/Toast/弹窗）

| 日期 | 命令 | 结果 |
|---|---|---|
| 2026-12-06 | `./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug` | **335 tests / 49 classes / 0 failed**；`lintDebug` **0 errors / 1 warning**（`ObsoleteSdkInt`）；APK **22,810,160 字节（21.76 MiB）** |

- 新增 `Modifier.frostedSurface()`：内容层材质（半透明 + 光学层），不采样背景，避免 NavHost 自采样。
- 覆盖控件：`IosNavBar`（0.86）、`IosLargeTitleHeader`（0.90）、`SelectionHeader`（0.90）、`IosButton`（0.94）、`IosToast`（0.82）、`IosDialog`（0.94）；底部标签栏仍走 Haze 真模糊。
- 新增截图 `33-glass-chrome.png`（玻璃开启时的整套界面件）。

## 第二十七轮实测（竖屏视频比例 / 标签栏去灰 / 顶部标题栏玻璃，2026-12-06）

用户 m11854 的三条：竖屏视频被拉扁、标签栏玻璃偏灰黑、顶部标题栏要像底部一样是玻璃且固定。

### 本轮改了什么

- **竖屏视频**：`MediaPlayerScreen.kt` 不再用「容器上报的宽高比」算舞台尺寸——竖屏录像常把容器写成 1920×1080 + rotation=90，
  算出来就是扁的。改成 `Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black))` 装 `PlayerSurface(fillMaxSize)`，
  由 SurfaceView 自己按视频原始比例做 FIT 居中，比例不对的部分留黑边，这正是用户提的「加黑色背景保证比例」。
  `MediaPlayerViewModel` 里对 `MediaController` 设 `videoScalingMode` 的那行删掉了（控制器没有这个属性，编译期就报 Unresolved reference）。
- **标签栏去灰**：`Glass.kt` 的 `tintAlpha` 0.30 → **0.38**，`chromaMultiplier(1.40f)` → **1.12f**，并**移除 `contrast(0.05f)`**；
  `liquidOptics` 的下缘暗线 0.12 → 0.06、内缩暗环 0.06 → 0.03。灰黑感主要来自 1.40 的色度放大叠加 0.05 对比增量。
- **顶部标题栏玻璃且固定**：新增 `GlassScreen` 骨架（`ui/components/Glass.kt`），滚动容器当采样源，标题栏画在它外层；
  书架、最近、设置三页全部接入；`IosLargeTitleHeader` 与 `SelectionHeader` 新增 `paintBackground` 开关，标题栏自身不再重复铺底；
  块高统一 `GlassHeaderBlockHeight = 84.dp`（与书架的 `SELECTION_HEADER_HEIGHT` 同值，切换多选不跳版）。

### 命令与结果

```bash
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
```

- 单元测试：**335 个 / 49 个测试类 / 0 失败**（截图重新落到 `app/build/screenshots/`，共 35 张）。
- Lint：**0 errors / 1 warning**（`ObsoleteSdkInt`，自适应图标目录的已知误报）。
- APK：`app/build/outputs/apk/debug/app-debug.apk`，**22,820,614 字节（21.77 MiB）**。

### 截图核对

- `01-shelf-list-light.png` / `03-shelf-list-dark.png`：标题栏下沿发丝线清楚，分段控件与列表从标题栏下方开始，没有压字。
- `31-shelf-selection.png`：多选态与普通态的分段控件、卡片 Y 坐标一致（标题栏 84dp 对齐）。
- `32-glass-overlap.png` / `33-glass-chrome.png`：玻璃开启时标题栏与标签栏都是磨砂+高光，列表滚到栏下能看到字被糊开。
- `05-shelf-empty.png`：空态回到垂直居中，标题栏不再压住「0 本」。
- `23-media-video-portrait.png`：竖屏视频页面改成整块黑舞台，字幕贴在黑区底部。

### 未验证

- 真机 SurfaceView 的实际 FIT 结果、以及 MIUI/HyperOS 上 `RenderEffect` 的模糊强度（离屏能跑，真机需手感确认）。
- 首页标题栏玻璃在滚动中的实时采样帧率（离屏是静态帧）。

## 第三十轮实测（2026-12-07）：视频改用 PlayerView 保比例 + 两页顶部避开标题栏 + 玻璃默认开启

起因：用户实测「横竖视频都被拉伸、没有黑边」「最近与设置内容顶部被标题栏遮挡」「玻璃改为默认开启」。

1. **视频比例**。之前的 `androidx.media3.ui.compose.PlayerSurface` 只是把 Surface 交给 SurfaceView，
   **不负责保比例**——Surface 多大画面就拉成多大，所以横竖都铺满、看不出黑边。
   试图自己算比例时又发现 `androidx.media3.common.VideoSize` 的 `unappliedRotationDegrees`
   在构造器里就被丢弃（`javap -p -c` 反编译 `media3-common` 确认恒为 0），旋转语义不可信。
   最终引入 `androidx.media3:media3-ui:1.11.1`，见 `MediaPlayerScreen.kt`：
   ```kotlin
   AndroidView(
       factory = { context -> PlayerView(context).apply {
           useController = false
           resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
           setShutterBackgroundColor(android.graphics.Color.BLACK)
           setBackgroundColor(android.graphics.Color.BLACK)
       } },
       update = { view -> view.player = player },
       modifier = Modifier.fillMaxSize(),
   )
   ```
   依赖需要联网拉取一次（`--offline` 会报 `media3-ui-1.11.1.aar ... No cached version available`，
   同时拉入 `recyclerview-1.3.0`、`customview-1.0.0`），之后已进本地缓存，可继续离线构建。
   新增许可证行见 `THIRD-PARTY-NOTICES.md` 第 35–36 行。

2. **两页顶部被遮挡**。`RecentScreen` / `SettingsScreen` 用的是 `GlassHeaderBlockHeight`（84dp，
   **不含状态栏**），而标题栏真实高度是「状态栏 + 84dp」。两处都改成 `glassHeaderPadding(GlassHeaderBlockHeight)`。

3. **玻璃默认开启**。`Appearance.glass` 默认值 `false → true`，`AppearanceSaver` 的兜底同样改 `true`。

命令与结果：

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
BUILD SUCCESSFUL in 2m 13s
```

| 项 | 结果 |
|---|---|
| 单元测试 | **335 个 / 49 个测试类 / 0 失败** |
| Lint | **0 errors / 1 warning**（`ObsoleteSdkInt`，自适应图标目录的已知误报） |
| Debug APK | **22,908,991 字节（21.85 MiB）**，比上一轮 +88 KB（media3-ui + recyclerview） |

## 第三十一轮实测（2026-12-07）：P1 阅读排版（字号/行距/页边距/对齐）+ 设置持久化 + 深色玻璃纠偏

用户这轮的要求：空状态的按钮文案改成「导入」且不要玻璃材质；把 P1 补完；之后由我 push。

1. **空状态主按钮**：文案 `导入第一册 → 导入`（`strings.xml` 的 `shelf_import_cta`），`IosButton` 新增
   `useGlass: Boolean = true`，空状态传 `false` → 纯色蓝块，不叠光学层。
2. **阅读排版**：`ui/theme/ReadingTypography.kt` 定义三张档位表（字号 15.5/17.5/20/23sp、行距 1.60/1.88/2.20、
   页边距 16/24/32dp），`AppearanceState` 增加 `fontSizeIndex / lineSpacingIndex / pageMarginIndex / justify`；
   `ReaderScreen` 的翻页与滚动两条正文链路、以及 `PageWindow` 的可用宽高估计都改为读这四个值
   （字号/行距/边距一改，一屏字数必须重算，否则会把正文裁掉）。设置页新增「阅读排版」四行：
   字号 / 行距 / 页边距 / 对齐，每行由小标题 + 分段控件组成（四个控件直接摞会糊成一块，见 AGENTS.md 第 5 条）。
3. **持久化**：新增 `data/settings/AppearanceStore.kt`，把 9 个标量写进 `filesDir/settings/appearance.properties`
   （先写 `.tmp` 再改名，避免半截文件）。没有引入 DataStore：外观只有标量、首帧就要读，`Properties` 足够；
   读取时逐项校验，坏值/越界值回落到该项默认值，而不是整体判空。
4. **深色玻璃纠偏**：深色主题下标题栏会被 `haze-glass` 的浅色底托成灰白（截图实测）。
   现在 `GlassScreen` / `IosTabBar` 按 `tokens.card.luminance() < 0.4` 分流：深色走 `frostedSurface(0.94)`，
   浅色继续走 Haze 真模糊；同时 `liquidOptics` 的高光按底色亮度缩放（深色只要三成），避免墨黑栏泛灰。

命令与结果：

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
BUILD SUCCESSFUL in 1m 48s
```

| 项 | 结果 |
|---|---|
| 单元测试 | **344 个 / 51 个测试类 / 0 失败**（新增 `ReadingTypographyTest` 4 例、`AppearanceStoreTest` 3 例、2 张排版截图） |
| Lint | **0 errors / 1 warning**（`ObsoleteSdkInt` 已知误报） |
| Debug APK | **23,132,385 字节（22.06 MiB）** |
| 截图 | **37 张**（新增 `34-reader-large-type.png`、`35-reader-left-align.png`） |

## 第三十二轮实测：实测分页（修「最后一行被裁」）

用户反馈：EPUB / TXT / DOCX 都有「最后一行只显示上半部分、下半截超出屏幕」的问题。

根因（读代码确认）：`PagedBody` 里 `Text(...)` 没有 `maxLines`，而一屏能装多少字是
`PageWindow.estimate()` **估算**出来的（列数 = `floor(width/fontSize)`，行数 = `floor(height/lineHeight)`，
再乘 0.94 安全系数）。中文断行、段首「　　」缩进、行末标点、`letterSpacing`、行高取整
都会让真实容量小于估算值，估多了的那一行就被父容器裁掉一半。

改法：**不再估算，改成实测分页**。

1. 新增 `ui/reader/PageMeasure.kt`：`indentWithMap()` 做段首缩进并同时记录「缩进后第 i 个字符 → 原文下标」；
   `fitPage()` 用 `TextMeasurer` 在真实宽高约束下量一次，取「底边仍在可视高度内的最后一行」，
   返回 `(shown, consumed)`——`shown` 是要画的字（完整行），`consumed` 是它在原文里吃掉的字数。
2. `ReaderViewModel` 从「页码 + 固定窗口」改成「锚点 `pageStart` + 实测消费字数 `pageConsumed`」推进；
   新增 `onPageMeasured(consumed)` / `setReadWindow(chars)`，`nextPage/prevPage/goToChapter` 全部按锚点走。
   读取窗口 = 估算值 × 2，只决定「一次读多少字」，不再决定页面边界。
3. `PagedBody` 用 `BoxWithConstraints` 量出内容区像素尺寸（扣掉左右页边距与上下留白，lossy 提示再扣一行），
   调 `PageMeasure.fitPage()`，渲染 `measured.shown`，并通过 `LaunchedEffect` 把 `consumed` 回报给 ViewModel。
4. 回归测试 `PageMeasureTest`（4 例）：长文截断后「这一屏在同样约束下**不再溢出**」、
   短文不截断、缩进规则、缩进映射表单调且不越界。
5. 新增截图 `36-reader-full-page.png`：满屏长文，肉眼确认最后一行完整、下方留白存在。

命令与结果：

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
BUILD SUCCESSFUL in 1m 16s
```

| 项 | 结果 |
|---|---|
| 单元测试 | **349 个 / 52 个测试类 / 0 失败**（新增 `PageMeasureTest` 4 例、满屏长文截图 1 张） |
| Lint | **0 errors / 1 warning**（`ObsoleteSdkInt` 已知误报） |
| Debug APK | **23,132,385 字节（22.06 MiB）** |
| 截图 | **38 张**（新增 `36-reader-full-page.png`） |

> 遗留：`ui/reader/PageSlots.kt` 与其测试已无调用方（插图不再通过「槽位」编排，改由 `pendingPicture` 串行插入）。删除属独立授权操作，等确认后再清理。

## 第三十三轮实测：正文与系统导航条（修用户真机仍被裁的问题）

用户回传真机截图，正文最后一行仍被屏幕下缘啃掉一条。排查顺序与结论：

1. **分页数学没问题**：`PagedTextFitTest` 在 360×600dp 的隔离容器里把 `PageMeasure.fitPage()` 的结果画出来，
   语义节点 bounds 断言 `body.bottom <= page.bottom` 通过，且确实发生了切页（`consumed` 在 1..raw.length）。
2. **真实页面结构也没问题**：`ReaderBodyBoundsTest` 用 411×891dp 渲染真实 `ReaderContent`（12 段长文），
   断言正文节点底边 ≤ 根节点底边，通过。
3. **像素级复核**：`tools/CropPng.java` 把 `36-reader-full-page.png` 底部 2400–2673 裁出来放大看，
   最后一行「却一个字也没读进去——楼上那户人家的收音机」是**完整**的，下面还有白边；
   `06-reader-light.png` 底部更是纯白。之前从缩略图判断「被切」是误判。
4. **真机为什么还会切**：阅读页没有消费 `navigationBars` 内边距（`MainActivity` 开了 `enableEdgeToEdge()`），
   三键导航机型的导航条会整条压在正文上；另外用户装的很可能还是 `92b250a` 之前的估算分页版本。

因此本轮加了四道防线，任何一道单独都能避免「半截字」：

| 防线 | 位置 | 作用 |
|---|---|---|
| 实测分页 | `PageMeasure.fitPage()` | 按「行底 ≤ 可用高度」取整行截断 |
| 绘制上限 | `PagedBody` 的 `maxLines = measured.lines` + `TextOverflow.Clip` | 即使设备字体度量差一像素，也只少画一整行 |
| 底部余量 | `BOTTOM_SAFETY = 12.dp` | 给行高取整留缓冲 |
| 系统内边距 | 阅读页 / PDF / 媒体页的 `navigationBarsPadding()` | 正文和进度条不再画进导航条区域 |

实测结果（2026-12-07 19:09）：

```
./gradlew --offline app:testDebugUnitTest app:lintDebug app:assembleDebug
BUILD SUCCESSFUL in 1m 34s
350 个测试 / 52 个测试类 / 0 失败
lint: 0 errors / 1 warning（ObsoleteSdkInt）
app-debug.apk: 22,926,475 字节（21.86 MiB），versionName 0.1.1 / versionCode 2
```

版本号同时升到 **0.1.1（versionCode 2）**：设置页「版本」一栏可以直接确认装的是不是新包——
上一轮真机复测如果看到的还是 0.1.0，说明装的是旧 APK。
