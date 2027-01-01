# 锐胖胖（安卓版）

仓库：<https://github.com/jiang520442/weight-log-android>（桌面版仓库为 `weight-log`，两者独立维护）

桌面版「锐胖胖（weight-log）」的独立安卓实现。原生 Kotlin + Jetpack Compose，单 Activity、单 `:app` 模块，**不依赖桌面版、不依赖 WebView**，构建产物是可直接安装的 APK。

除「打开数据文件夹」这类桌面专有概念外，桌面版的全部可见功能都按同一套口径实现：热量公式、建议规则、周报文案、AI 提示词与护栏、照片上限与缩略图、JSON 存档结构全部对齐（存档 JSON 可与桌面版互拷）。

---

## 一、功能对照（桌面版 → 安卓版）

| 功能 | 桌面版 | 安卓版实现 |
| --- | --- | --- |
| 体重记录（按天、保留 1 位小数、首次记录自动当起点） | `main.py / save_weight` | `WeightLogRepository.saveWeight` |
| 日期切换查看任意一天 | 顶栏 `<input type=date>` | 顶栏日期按钮 → 系统 `DatePickerDialog` |
| 近 30 天体重曲线（线色、面积、最多 5 个纵轴刻度、最多 8 个横轴标签、>20 点不画点、y 轴 0.5 对齐留白） | Chart.js `web/app.js renderChart` | 自绘 `ui/components/WeightLineChart.kt`（Canvas，无第三方图表库） |
| 汇总：摄入 / 消耗约 / 其中运动 / 运动时长 / 缺口 / 7 日均重 / 距起点 / 距目标 | `get_state.summary` + `app.js` | `SummaryCard` + `AppState.summary` |
| 食物库搜索 + 份数 + 添加（库里没有时提示改用手填） | `app.js` | `DietCard`（内置 71 条食物，来自 `assets/foods.json`） |
| 手填名称 + 热量记一笔（热量 ≤0 拦住） | `add_meal` | `DietCard.submitCustom` |
| 早/午/晚/加餐（按时间猜默认：<10 早、<15 午、<21 晚、其余加餐） | `meal_type_for_now` | `mealTypeForNow` + 四段选择条 |
| 点饮食/训练条目就地改（类型、名称、热量 / 部位、动作、组次重量或分钟速度坡度） | `editMeal / editExerciseRow` | `MealEditRow / ExerciseEditRow` |
| 删除饮食、删除训练 | `delete_meal / delete_exercise` | 同行「删除」按钮（无回收站，与桌面一致） |
| 放纵餐开关（写 `isCheatDay`） | `set_cheat` | 饮食卡片复选框 |
| 照片：选多张导入、复制到 `photos/`、挂到当天、全局最多 15 张按旧名清理、可点开看大图、可删除 | `upload_photo / photo_preview / delete_photo / _prune_photos` | 系统 Photo Picker → `importPhotos / photoPreview / deletePhoto / prunePhotos` |
| 照片缩略图 96px JPEG q70、预览 720px、按修改时间缓存 | `_thumb` | `WeightLogRepository.thumb`（同缓存键、同 JPEG 质量） |
| 训练：部位（肩/胸/背/有氧）+ 动作库 49 个 + 力量（组/次/公斤）或有氧（分钟/速度/坡度） | `exerciseLibrary` + `updateExerciseInputs` | `TrainingCard`；有氧/力量输入行按动作库 `type/metrics` 自动切换并禁用无效项 |
| 训练记录：近 14 天按天倒序、本周练了几次、部位汇总 | `_training_history(14)` | `TrainingHistoryCard` |
| 本地建议（趋势、缺口、放纵餐次数、训练中断、体重断记、没设目标；每条带依据） | `advice.py` | `domain/Advice.kt` 12 条规则逐条移植 |
| 本周小结（六行本地统计 + 结构化 facts） | `weekly.py` | `domain/Weekly.kt`（文案、facts 键名一致） |
| AI（可选）：拍照认菜、让 AI 说建议、AI 点评周报；OpenAI 兼容接口；每日次数上限；密钥单独存文件；上传照片前 ask/always/never；建议护栏 | `ai.py` + `main.py` | `ai/AiClient.kt`、`ai/AiUsage.kt`、`domain/AiGuard.kt` |
| 基础数据（年龄/身高/性别/起始体重/可选目标）；首次启动向导；取消向导不再弹 | `profileDialog` | `ProfileDialog` + `profile.firstRun` |
| AI 设置（启用开关、接口地址、模型名、密钥、每日上限、上传策略、测试连接） | `aiDialog` | `AiSettingsDialog`，测试连接走 `ping`（「回一个字：好」） |
| 顶栏状态提示（4 秒自动消失） | `setStatus` | `MainViewModel.setStatus` |
| 存档：单 JSON 文件、`.tmp` 原子替换、每日备份保留 30 天、损坏改名留证并回退最近备份 | `store.py` | `data/JsonStore.kt`（`java.nio` 原子移动 + `backups/`） |
| 阈值/配置：中文键 `config.json`，改坏退回默认值 | `config.py` | `data/Config.kt` |

桌面版 `main.py` 里的 `open_data_folder()` 在桌面界面里没有入口（没有按钮调用它），属于死代码；安卓版没有「打开应用私有目录」的等价操作，因此未提供该接口，其余可见功能均已迁移。

---

## 二、模块划分

Gradle 只有 **一个 `:app` 模块**（application），按职责分包，避免多模块构建复杂度；各包边界清晰，后续要拆 `:core` / `:feature` 也容易。

```
app/src/main/java/com/ruipangpang/weightlog/
├── MainActivity.kt                 入口 Activity（ComponentActivity + setContent）
├── data/                           数据与资源（对应桌面 app/store.py、config.py 及文件布局）
│   ├── Models.kt                   AppData / Profile / DayRecord / Meal / Exercise / Food / ExerciseDef
│   ├── JsonStore.kt                weightlog.json 解析/序列化、原子写、每日备份、损坏自愈、findDay/getDay
│   ├── Config.kt                   AppConfig（中文键 config.json 容错读取）+ saveAiSection 回写
│   └── AppFiles.kt                 filesDir 目录规划、assets 首次种子复制、foods/exercises 加载
├── domain/                         纯 Kotlin 领域逻辑（无 Android 依赖，全部有单元测试）
│   ├── Calorie.kt                  MET / ACSM / 力量时长 / BMR / TDEE / 缺口 / 均重 / 当前体重
│   ├── Advice.kt                   本地建议 12 条规则
│   ├── Weekly.kt                   本周小结（六行文案 + facts）
│   ├── Labels.kt                   训练标签、日期文案、Python 风格格式化（%g / %.1f / round）
│   └── AiGuard.kt                  模型建议危险词护栏（含否定词放行）
├── ai/                             OpenAI 兼容客户端（对应 app/ai.py）
│   ├── AiClient.kt                 chat / ping / recognize / advice，HttpURLConnection，错误文案对齐
│   ├── AiUsage.kt                  每日调用次数 ai-usage.json
│   └── DishJsonParser.kt           拍照认菜 JSON 容错解析（剥思考块/围栏、多键名、截断抢救）
├── core/
│   ├── AppState.kt                 界面状态模型（对应 get_state 返回 + 各类返回体）
│   └── WeightLogRepository.kt      仓库门面，方法一一对应桌面 Api（读/写/照片/AI/周报）
└── ui/
    ├── MainViewModel.kt            状态机（对应 web/app.js 的事件与渲染编排）
    ├── AppRoot.kt                  根 Composable：加载中 → 主界面 + 弹窗叠加
    ├── HomeScreen.kt               毛玻璃底栏容器 + 四个主 Tab（首页/饮食/训练/我的）+ 日期条 + 内联编辑
    ├── theme/Theme.kt              集中色彩令牌（暖白 + 活力橙 #FF7A1A、玻璃色/高光边/柔影）与渐变配方
    ├── components/Common.kt        PageBackdrop 暖白渐变柔焦底、GlassCard/SectionCard、135° 渐变按钮、输入框、图标
    ├── components/GlassBottomBar.kt 酷安式灵动毛玻璃底栏（弹簧胶囊滑块 + 图标/标题/实时状态小字）
    ├── components/FloatingAssistant.kt 「锐胖胖」可拖拽悬浮球（松手吸边）+ compact 聊天小窗
    ├── components/WeightLineChart.kt  自绘体重折线图
    └── dialogs/AppDialogs.kt       五个弹窗（基础数据、AI 设置、上传确认、识别结果、看大图）
```

资源与构建文件：

```
app/src/main/
├── AndroidManifest.xml             权限、Theme、MainActivity（LAUNCHER）
├── assets/                         config.json / foods.json / exercises.json（与桌面版仓库同一份）
├── java/...                        源码
└── res/
    ├── drawable-nodpi/logo.png     顶栏品牌图（28dp）
    ├── drawable-*/ic_launcher_foreground.png  自适应图标前景（108dp，5 个密度）
    ├── mipmap-*/ic_launcher.png、ic_launcher_round.png  传统图标（48–192px）
    ├── mipmap-anydpi-v26/          自适应图标 XML
    └── values/、values-v27/        strings / colors / themes（浅色状态栏、深色图标）
```

---

## 三、页面与入口

- **唯一入口**：`.MainActivity`（`android:exported="true"`，`MAIN` + `LAUNCHER`，`android:screenOrientation="portrait"` 锁定竖屏以避免厂商横屏 letterbox 缩放导致底栏错位）。`onCreate` 设置浅色状态栏/导航栏配色后 `setContent { WeightLogTheme { AppRoot(MainViewModel) } }`。
- **启动流程**：`MainViewModel.init` 在 IO 线程构造 `WeightLogRepository`（读存档、配置、食物库、动作库）并取状态 → `AppRoot` 显示加载指示器 → 进入 `HomeScreen`；若 `profile.firstRun`（未走过向导且起始体重为 0）自动弹出 `ProfileDialog`。
- **视觉风格（feature/ui 分支重构）**：白色为主 + 活力橙（`#FF7A1A`）强调的「酷安式灵动 + 清新毛玻璃」。`PageBackdrop` 用暖白五段渐变铺底并绘制三团柔焦橙金色光斑作为毛玻璃折射底；卡片统一用 `GlassCard`（半透明白 `GlassMedium`、1dp 白色高光描边 `HighlightBorder`、24dp 圆角、暖橙低透明投影）；主按钮是 135° 橙色渐变（`#FF9A3D → #FF6A00`），带按压回弹缩放（spring 0.68 / 0.96x）；图标全部为 `res/drawable/` 下单色矢量图标，运行时由 `tint` 着色。
- **顶栏与日期条**：品牌 Logo +「锐胖胖」+ 累计记录徽章 + AI 设置快捷图标；下方是共享日期切换条（前一天/后一天箭头、点日期弹系统 `DatePickerDialog`、非今天时出现「回今天」）。轻提示状态以悬浮胶囊浮在底栏上方显示，不再挤压布局。
- **底部毛玻璃导航（GlassBottomBar）**：悬浮胶囊条，半透明白玻璃（`GlassStrong`）+ 1dp 高光白边，内含 4 个 Tab；选中项背后有弹簧滑动的浅橙胶囊（spring 阻尼 0.76），每项都有图标、标题与实时状态小字：
  - 首页：显示今日体重或「未称重」；内容包含今日体重主卡（大读数、摄入/消耗/缺口三磁贴、快速记体重、7 日均/距起点/距目标、记饮食与记训练快捷入口）、近 30 天体重曲线、今日建议预览与「本周小结 / 让 AI 说说 / 问助手」。
  - 饮食：显示已摄入 kcal 或餐数；内容包含今日摄入进度条卡、记一餐（餐次、食物搜索联想、份数、添加、放纵餐、上传照片、照片缩略图、手填）、今日饮食列表（就地编辑/删除）。
  - 训练：显示今日记录数或本周次数；内容包含运动消耗/力量/有氧磁贴、训练录入（部位、动作联想、力量或有氧参数、就地编辑/删除）、近 14 天训练记录。
  - 我的：显示 AI 启用状态（启用时图标右上角带橙点）；内容包含基础数据摘要（修改）、AI 与「锐胖胖」助手配置卡（AI 设置、找锐胖胖聊聊）、周报与建议（让 AI 说说、本周小结、AI 点评、完整本地建议）、关于。
- **「锐胖胖」AI 助手（FloatingAssistant）**：
  - 悬浮球入口：橙色渐变圆球 + 星火图标 + 右上角状态圆点（绿=模型已启用，黄=本地模式，独立绘制不被圆形裁剪）。未手动拖动时用 `BottomEnd` 锚点固定在底栏上方（不受键盘压缩窗口高度影响）；首次拖动后切换到自由坐标并持久化到 SharedPreferences（`ui_state`），重启 App 仍保持用户摆放位置，松手弹簧吸附较近一侧屏幕边缘。键盘弹起时状态文字/底栏不隐藏（兼容浮动迷你键盘 ROM）。
  - compact 小窗：锚点右下以 `scale 0.86 + 透明 + 下移` 的 spring 动画展开（小窗高度约为屏幕 56%，夹取在 330~440dp），层级在底栏之上，`imePadding()` 自动避让键盘。
  - 小窗结构：标题栏（锐胖胖头像、实时状态「AI 在线 · 今日 X/Y」或「本地模式 · 不联网」、AI 设置、收起、关闭）、横向滚动快捷问题（今天吃得怎样/热量缺口多少/体重趋势/练什么合适）、消息气泡流（用户橙渐变右对齐，助手暖白不透明气泡左对齐带头像，本地回复带「本地数据参考」标记）、输入框 + 圆形渐变发送按钮（禁用态灰底深灰图标；支持输入法发送）。小窗底部间距按 `WindowInsets.ime` 像素高度计算，键盘弹出时贴键盘上方，不用不稳定的 `isImeVisible` 布尔值。
  - 收起 vs 关闭：「收起」收回成悬浮球并保留本次对话；「关闭」结束会话并清空消息，下次打开重新欢迎。
  - DeepSeek 思考模式适配：新版 `deepseek-flash` 默认开启思考模式（`reasoning_effort=high`），思考模式下 `response_format` 的 JSON 保证不生效且思考链会占用 `max_tokens`。凡 JSON 结构化任务（拍照认菜）与短回复任务（测试连接、AI 建议、助手对话），当接口地址为 DeepSeek 时均显式传 `thinking: {"type":"disabled"}`，更快、更省 token 且保证 JSON 输出；非 DeepSeek 接口不传该参数以免部分兼容服务报未知字段。
- 拍照认菜容错（`AiClient.recognize` + `DishJsonParser`）：兼容 `<think>` 思考块、Markdown 代码围栏、前后寒暄、顶层数组、`foods/items` 等别名键、中文字段、`"180 kcal"` 字符串热量、尾逗号与 `max_tokens` 截断抢救；首次用 `jsonMode=true, maxTokens=1600`，遇到 JSON 格式/空内容错误或接口不支持 `response_format`（4xx）时自动降级为 `jsonMode=false, maxTokens=2048` 重试一次；合法空数组（未认出食物）不盲目重试，识别失败不扣当日额度，格式错误提示附模型原文片段。
- 对话数据来源：在「AI 设置」启用模型后走 `WeightLogRepository.aiChat`（OpenAI 兼容多轮对话，附最近 6 轮上下文 + 当日事实 JSON，共享每日额度 `ai-usage.json`，回复过 `AiGuard` 安全护栏）；未启用模型或模型请求失败/触发护栏时，自动用 `domain/AssistantBrain` 基于当天真实数据给出本地回答，保证助手始终可用。
- **弹窗**（均为 Compose `Dialog`，系统返回键可关闭，对应桌面 `<dialog>`）：
  - `ProfileDialog`：基础数据编辑与首次向导；「取消」或返回会写入 `onboarded=true`，避免每次启动都弹。
  - `AiSettingsDialog`：模型 API 配置 + 测试连接（「测试中…」期间按钮禁用）。
  - `UploadConfirmDialog`：`uploadPolicy=ask` 时选完照片询问「取消 / 以后都允许 / 就这一次」。
  - `DishResultDialog`：识别结果，逐条勾选 + 份量选择（半份/一份/一份半/两份，默认一份）→「全部加入」。
  - `ImagePreviewDialog`：720 长边大图预览。
- **系统交互**：日期用平台 `DatePickerDialog`；照片用 `ActivityResultContracts.PickMultipleVisualMedia(15)`（Android 13+ 系统 Photo Picker，旧系统自动回退文档选择器）；模型请求在 `Dispatchers.IO` 上执行，结果回主线程更新状态。

---

## 四、权限与安全

`AndroidManifest.xml` 只申请一个权限：

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

- **不申请**存储/相册权限：选图走系统 Photo Picker / SAF，返回的是临时可读的 `content://` URI，应用只读取用户选中的图片并复制到自己的私有目录。
- **不申请**相机、定位、通知、后台、开机自启权限；没有后台服务、没有定时任务。
- `android:usesCleartextTraffic="true"`：允许用户在「AI 设置」里填写局域网或自建的 `http://` OpenAI 兼容地址（默认地址是 HTTPS；不启用 AI 时应用完全不联网）。若只打算用 HTTPS 服务，可把它改成 `false`。
- `android:allowBackup="false"`：关闭系统云备份，体重记录与 `ai-key.txt` 只留在本机（与桌面版本地存储的定位一致）。
- 密钥保存在应用私有目录 `files/ai-key.txt`，不写进 `config.json`、不进日志、不进版本库；只在启用 AI 后发送到用户配置的接口地址。照片仅在上传确认后发送给模型接口。`weightlog.json`、`photos/` 全部在应用私有目录，其他应用无法访问（未设 `sharedUserId`、未开 `allowBackup`）。
- `exported` 组件只有 `MainActivity`（带 LAUNCHER intent-filter，必需）；没有 Service / Receiver / Provider。

---

## 五、资源文件

| 资源 | 说明 |
| --- | --- |
| `assets/config.json` | 与桌面仓库根目录同一份中文键配置；首次启动复制到 `files/config.json` |
| `assets/foods.json` | 71 条常见食物；首次启动复制到 `files/data/foods.json`，之后读本地那份（可改） |
| `assets/exercises.json` | 49 个动作（胸 12 / 背 14 / 肩 10 / 有氧 13）；含 `met`、`type`、`acsm`、`metrics`；首次启动复制到 `files/data/exercises.json` |
| `res/values/strings.xml` | 应用名「锐胖胖」（界面文案较多且有动态模板，统一为中文单语，直接写在 Compose 代码中） |
| `res/values/colors.xml` / `values-v27/` | 窗口启动底色与主题色（暖白 `#FFF8F2`、活力橙 `#FF7A1A` 等；组件级令牌集中在 `Theme.kt`） |
| `res/values/themes.xml`、`values-v27/themes.xml` | 平台 Material Light NoActionBar 主题、状态栏/导航栏浅色与深色图标 |
| `res/drawable-*/ic_launcher_foreground.png`、`mipmap-*/ic_launcher*.png` | 由仓库 `assets/logo-original.png` 生成（自适应图标 + 各密度传统图标） |
| `res/drawable-nodpi/logo.png` | 顶栏 28dp 品牌图标（来自 `web/logo.png`） |

---

## 六、依赖配置

版本与本机 Android Studio / 离线缓存已实际验证通过（构建产物约 9.4MB debug APK）：

| 项 | 版本 |
| --- | --- |
| Gradle | 8.7（wrapper，腾讯云镜像地址） |
| Android Gradle Plugin | 8.5.2 |
| Kotlin | 1.9.24（Compose 编译器扩展 1.5.14） |
| compileSdk / targetSdk | 34 |
| minSdk | 26（Android 8.0，可直接用 `java.time`，无需 desugaring） |
| Java 字节码 | 17 |
| Jetpack Compose | BOM 2024.06.00（ui / ui-graphics / material3 / tooling-preview；debug 下加 ui-tooling） |
| Activity Compose | 1.9.0 |
| Lifecycle | runtime-ktx 2.8.3、viewmodel-compose 2.8.3 |
| Core KTX | 1.13.1 |
| 测试 | JUnit 4.13.2、org.json 20231003（仅测试，用真实 org.json 验证存档/配置/周报 JSON） |

- 没有引入第三方图表库（折线图自绘）、没有网络库（`HttpURLConnection`）、没有图片库（`BitmapFactory` + data URL）、没有数据库/序列化库（直接用系统 `org.json` + 单 JSON 文件，和桌面版一致）。
- `app/build.gradle.kts` 里用 `resolutionStrategy.force` 把 `kotlin-stdlib-jdk7/jdk8` 固定到 1.8.22：Kotlin 1.9.24 的元数据会把这两个兼容空壳包要成 1.8.20，而本机离线缓存是 1.8.22，二者等价。

---

## 七、基础构建配置

- `settings.gradle.kts`：阿里云镜像优先、`google()`/`mavenCentral()` 兜底；`rootProject.name = "RuiPangPangAndroid"`，`include(":app")`。
- `build.gradle.kts`（根）：只声明 AGP 与 Kotlin 插件版本。
- `app/build.gradle.kts`：namespace / applicationId `com.ruipangpang.weightlog`，`versionCode 1` / `versionName "1.0.0"`；`buildFeatures.compose = true`；`composeOptions.kotlinCompilerExtensionVersion = "1.5.14"`；release 不混淆（`isMinifyEnabled = false`）。
- `gradle.properties`：
  - `android.overridePathCheck=true` —— 工程位于中文目录 `锐胖胖（安卓）`，AGP 默认会拒绝非 ASCII 路径，必须打开；
  - 默认**不写死本机 JDK 路径**，方便跨机器直接打开。若 Android Studio 默认 JBR 版本过新不被 Gradle 8.7 支持，可在用户级 `~/.gradle/gradle.properties`（不入库）中配置 `org.gradle.java.home=<你的 JDK17/21 路径>`，或在 Android Studio 的 Gradle JDK 设置里选择 JDK 21。
- `local.properties`：`sdk.dir=<你的 Android SDK 路径>`（本机 SDK 位置，已在 `.gitignore` 忽略，不入库；Android Studio 首次打开会自动生成）。
- `gradle/wrapper/`：从本机已验证可用的工程复制，`gradle-wrapper.properties` 指向 Gradle 8.7（`mirrors.cloud.tencent.com`，本机缓存已命中）。

### 构建（命令行）

```bat
cd 锐胖胖（安卓）
set JAVA_HOME=C://path//to//jdk-21/ngradlew.bat assembleDebug
```

产物：`app\build\outputs\apk\debug\app-debug.apk`（约 9.4MB，已用 debug 证书签名，可直接 `adb install` 或拷到手机安装）。

- 正式版：`gradlew.bat assembleRelease`，产物未签名，需要自行配置 signingConfigs 或对 APK 签名后才能安装。
- **Android Studio**：直接 `File → Open` 打开 `锐胖胖（安卓）` 文件夹，等 Gradle Sync 完成后点 Run 即可；若提示 JDK 不匹配，在 Android Studio 的 Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK 选择 JDK 21（或 17），`local.properties` 的 SDK 路径由 Studio 自动管理。

---

## 八、数据存储与存档兼容

应用私有目录（`/data/data/com.ruipangpang.weightlog/`，无需 root 即可被应用读写）：

```
files/config.json            中文键配置（首次从 assets 复制；改坏自动回默认值）
files/ai-key.txt             模型密钥（单独文件）
files/data/weightlog.json    全部记录（version/profile/days 结构，与桌面版完全一致）
files/data/backups/          每日一份 weightlog-YYYY-MM-DD.json，保留 30 天
files/data/photos/           照片（最多 15 张，命名 yyyyMMdd-HHmmss-序号.后缀）
files/data/foods.json        食物库（可改）
files/data/exercises.json    动作库（可改）
files/data/ai-usage.json     当日模型调用次数
```

- `weightlog.json` 字段与桌面版逐字段相同，**可直接互拷**（例如把桌面版 `data/weightlog.json` 推到调试包的 `files/data/weightlog.json`）。调试版导出示例：
  `adb exec-out run-as com.ruipangpang.weightlog cat files/data/weightlog.json > weightlog.json`
- 写入是「先写 `weightlog.tmp`，再原子替换」；损坏时改名为 `weightlog.broken-时间戳.json` 留证并回退最近备份，再不行重开新档。
- 首次启动会把 `assets` 里的 `config.json`、`foods.json`、`exercises.json` 复制到私有目录（与桌面版 `data/` 里那份的定位一致），之后优先读本地副本。

---

## 九、单元测试与验证

JVM 单元测试 33 项（`app/src/test/java/.../DomainLogicTest.kt`、`StorageConfigTest.kt`），覆盖：

- 热量：MET 折算、ACSM 走/跑公式、力量时长（含缺次数/缺组数边界）、三类运动合并拆分、BMR 男女差、TDEE、缺口、当前体重回退链、7 日均重窗口与最近记录排序；
- 建议：样本不足短路、掉太快/这周在涨/体重没动/节奏正好、缺口太大/吃超了/没记饮食/放纵餐、放纵餐周次数超标、训练中断、体重断记、目标提示；
- 周报：六行文案与 facts 全字段（含空周回退）；
- 护栏：危险词拦截、否定词放行、否定词距离过远不放行；
- 文本与格式化：`%g`、Python 风格 `%.0f/%.1f/%+.1f`（含 2074.5 银行家舍入）、训练标签、餐次时间、周起点、日期文案；
- 存档/配置：桌面格式 JSON 解析与往返、缺字段默认值、只读不建空记录、`getDay` 排序、每日备份与 30 天清理、坏文件隔离 + 备份恢复、中文键配置容错、AI 段落回写保留其他字段、非法配置回退默认值。

最近一次运行结果：**33/33 通过**。

**中文路径运行测试的注意点**：本工程目录含中文，Gradle 8.7 在 Windows 下给测试 worker 生成的类路径参数文件会因编码错位导致 `ClassNotFoundException`（只影响 `testDebugUnitTest`，`assembleDebug` 不受影响）。用仓库自带 init 脚本把测试构建目录临时放到 ASCII 临时目录即可：

```bat
gradlew.bat -I tools\ascii-build.init.gradle testDebugUnitTest
```

把工程放到纯 ASCII 路径后，直接 `gradlew.bat testDebugUnitTest` 也能跑。

已验证：

- `gradlew.bat --offline assembleDebug` 成功，APK：`app/build/outputs/apk/debug/app-debug.apk`（9,435,725 字节，约 9.4MB）。
- `aapt2 dump badging`：包名 `com.ruipangpang.weightlog`，label「锐胖胖」，`sdkVersion 26`，`targetSdkVersion 34`，仅 `android.permission.INTERNET`（另有一条系统自动生成的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，属于 androidx 的常规声明），launchable-activity 为 `com.ruipangpang.weightlog.MainActivity`。
- 单元测试 33/33 通过、0 失败。
- 在 Android 17（API 37，x86_64，1080×2400，420dpi）模拟器上安装并跑通全部主要路径（详见「十、运行时检查记录」）。

---

## 十、运行时检查记录

在 Android 17（API 37）x86_64 模拟器上以 `adb install` 安装 `app-debug.apk` 后实测（AI 相关用仓库自带 `tools/mock_ai_server.py` 模拟 OpenAI 兼容服务，通过 `http://10.0.2.2:8765` 访问）：

| 检查项 | 结果 |
| --- | --- |
| 首次启动向导 | 自动弹出「基础数据」；默认值 30 岁 / 170cm / 男；点「取消」后写入 `onboarded=true`，强杀重开不再弹；填起始体重 87 点保存 → 状态「基础数据已更新」、顶栏预填 `87`、TDEE `2145 kcal`（BMR 1787.5 × 1.2，与公式一致） |
| 记体重 | 保存 → 状态「已保存 2027-01-01 的体重」，大号读数 `87.0 kg`，提示「今天的睡前体重」；只有 1 个点时曲线画单点，提示「至少两天的体重才能连线。」；「距起点 0.0 kg」「未设目标」正确 |
| 手填饮食 | 填 `apple` + `120` → 列表出现「晚餐 apple 120 kcal」（当时 15 点，`meal_type_for_now` 猜「晚餐」正确）；汇总摄入随之更新 |
| 就地编辑饮食 | 点条目 → 出现餐次下拉 + 热量 + 名称 + 存/取消；热量改 100 点「存」→ 状态「已改好这一条」，列表变 `100 kcal` |
| 训练 | 选「胸」输入库外动作 `bench` → 列表「胸 bench 4×10 @ 0kg」；训练记录标题变「训练记录（近 14 天 · 本周 1 练）」并出现记录；切到「有氧」后输入行变为「分钟 / 速度 km/h / 坡度 %」，默认 30/0/0 |
| 本周小结 | 六行文案与桌面版格式一致：`本周 12/28–1/1，体重记了 1/5 天`、`体重 87.0 → 87.0（+0.0 kg）`、`训练 1 次（胸 1），力量 6 分`（6.7 分钟按 Python `%.0f` 取 6）、`有记录的 1 天里，平均摄入 454 kcal`、`放纵餐 0 次`、`断记：12/28、12/29、12/30、12/31` |
| AI 未启用 | 点「让 AI 说说」→ 状态栏「先在「AI 设置」里启用」 |
| AI 设置 | 弹窗字段齐全；保存后重开显示「已存密钥 sk-te…7890，留空表示不改」；`config.json` 只回写「模型API」段，其余段原样保留；密钥只写 `files/ai-key.txt` |
| 测试连接 | 本地 mock 返回「好」→「连通了，模型回：好」 |
| AI 建议 / 护栏 | mock 返回含「不要依赖减肥药」的三条建议 → 正常显示「AI 生成 · 仅供参考，不构成医疗建议」，状态「今天已用 2/20 次」；`ai-usage.json` 计数逐次 +1 |
| AI 周报点评 | 点「让 AI 点评这份小结」→ 按钮消失、AI 框追加在周报下方 |
| 照片导入 | 系统 Photo Picker 显示「This app can only access the photos you select」（未申请存储权限）；选图确定后出现「这张图要发出去」确认弹窗 → 点「就这一次」→ 出现识别结果弹窗（预览缩略图 + 2 道模拟菜 + 份量下拉） |
| 识别结果加入 | 点「全部加入」→ 状态「已加入 2 条」，列表新增「晚餐 Mock 番茄炒蛋 180 kcal」「晚餐 Mock 米饭 174 kcal」 |
| 照片条 | 缩略图正常显示；点缩略图弹出大图预览，点「关掉」关闭；点 × 删除 → 状态「已删掉这张照片」，`photos/` 里对应文件同步删除 |
| 日期选择 | 点日期按钮弹出系统日期选择器（默认 2027-01-01），返回键可关闭 |
| 顶栏稳定性 | 状态条出现/消失时日期、体重输入、「保存」按钮位置不跳动（固定预留一行高度） |
| 持久化 | 强杀重开后体重、饮食、训练、照片、周报等均保留；通过 `run-as` 读到的 `weightlog.json` 与桌面版结构一致（`version/profile/days`，meal/exercise/photo 字段一致）；`backups/weightlog-2027-01-01.json`、`ai-usage.json` 均已生成 |

---

## 十一、与桌面版的差异与适配说明

| 项 | 桌面版 | 安卓版 |
| --- | --- | --- |
| 单实例 | 命名互斥锁 + 提示框 | 系统任务栈天然单任务，无需互斥锁；同一时刻只有本应用进程读写私有目录 |
| 窗口圆角/尺寸 | DWM API + 屏幕尺寸计算 | 系统窗口管理负责；内容自适应小屏（单列滚动）与平板（最大 720dp 居中） |
| 数据位置 | 便携优先：exe 旁有 `data` 就用，否则 `%LOCALAPPDATA%\锐胖胖\data` | 固定 `files/data/`（应用私有目录）；无「拷走文件夹即换机」形式，存档 JSON 可手动导出/导入 |
| 打开数据文件夹 | `open_data_folder()`（桌面界面无入口） | 不提供（私有目录无法交给文件管理器打开） |
| 选照片 | pywebview 文件对话框按扩展名过滤 | 系统 Photo Picker，MIME 限制为图片；无需存储权限 |
| 上传确认措辞 | 「离开这台电脑」 | 「离开这台设备」（同一确认逻辑，文案按设备调整） |
| 输入控件 | HTML 原生 input | 紧凑风格 Compose 输入框，数值范围校验同桌面（年龄 10–120、身高 100–230、体重 20–300 等） |
| 布局 | 桌面双列网格（1.6fr / 1fr） | 手机单列纵向滚动，卡片顺序、字段、默认值保持一致；宽屏（≥720dp）居中 |
| 睡眠/后台 | 无 | 无（无 Service、无提醒、无自启，与桌面一致） |
| 系统云备份 | 无 | 显式关闭（`allowBackup=false`），数据只留本机 |

---

## 十二、已知限制（与桌面版相同）

- 所有热量都是估算，误差 ±20~30%，不是医疗或营养建议。
- 不做到点提醒，不做开机自启，不做删除回收站。
- 照片原图直存不压缩；全局最多 15 张，超出按文件名（时间）删最旧。
- AI 生成的分析不落盘，关掉应用/切走就没了。
- 曲线只有体重一条线，没有目标线和最高最低标注。
- 没有 CSV 导出、没有多设备同步。
