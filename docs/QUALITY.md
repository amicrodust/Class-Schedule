# 质量验证记录

验证日期：2026-12-18（Asia/Shanghai；Round 2 增补：Debug 示例数据入口、导入预览与主题测试、
重启后提醒重排实测）。环境：Windows 11，JDK 21.0.13.1，Gradle Wrapper 9.9.4，
Android Gradle Plugin 9.5.3，Kotlin 2.2.10，Compose BOM 2025.10.01；
Android SDK Platform 36、Build-Tools 36.0.0；
`ClassSchedule_API_36` 模拟器（Android 16 / API 36，x86_64 Google APIs，1080×2400，420 dpi）。

## 1. 自动化门禁（最近一次实际运行）

```bash
./gradlew lintDebug testDebugUnitTest assembleDebug connectedDebugAndroidTest
# BUILD SUCCESSFUL
```

| 任务 | 结果 |
| --- | --- |
| `lintDebug` | 通过；0 errors、19 warnings（逐项评估见第 4 节） |
| `testDebugUnitTest` | 通过；9 个测试类、75 个测试、0 failed / 0 skipped |
| `assembleDebug` | 通过 |
| `connectedDebugAndroidTest`（API 36 模拟器） | 通过；13 个测试、0 failed / 0 skipped |
| `:app:assembleRelease`（本地临时验证密钥） | 通过；R8 与资源收缩开启 |

单元测试覆盖（JVM）：

| 测试类 | 数量 | 覆盖 |
| --- | ---: | --- |
| `WeekCalculatorTest` | 7 | 周次边界、周一锚点、单双周、按日/周筛选与排序 |
| `ConflictDetectorTest` | 5 | 同课程/跨课程冲突、周次交集、奇偶周不相交、相邻节次不冲突 |
| `ValidatorsTest` | 8 | 课程、时段、学期、节次、事件校验、单双周解析、已使用节次 |
| `ReminderTimeCalculatorTest` | 5 | 定时/全天提醒（09:00）、非法输入、过期阈值、时区计算 |
| `ImportMergePlannerTest` | 7 | 合并/替换计划、同名课程补全与去重、大小写与空白归一化 |
| `CsvImporterTest` | 13 | BOM/引号/逗号/多行字段、行号、错误、重复、空/坏/超大文件、2000 行上限 |
| `XlsxImporterTest` | 8 | 模板往返、共享字符串与数值、关系定位工作表、损坏/无工作表/Zip Bomb/DTD 拒绝 |
| `IcsImporterTest` | 17 | COUNT/UNTIL/无限截断、BYDAY、隔周、UTC 转换、UNTIL 跨时区日期、DURATION、全天/EXDATE/月重复拒绝、折叠行、重复 |
| `ImportFormatRegistryTest` | 5 | 格式识别、三种模板均可导入、模板内容与 BOM |

仪器测试（API 36 模拟器）：

- `ClassScheduleDatabaseTest`（4）：学期/节次/课程/时段/事件往返；联表课程名与颜色；外键级联删除；
  完成状态与提醒查询；事务异常回滚；schema v1 与显式迁移注册表。
- `TimetableContentTest`（5）：课程卡片信息/事件标识/点击进入课程；空白格点击带节次星期回调；
  空状态按钮；周切换回调与首周禁用的上一周；周末开关。
- `ImportContentTest`（2）：导入预览摘要、选择文件与确认导入回调；替换模式选项与破坏性说明。
- `ThemeTest`（1）：浅色/深色主题切换时 `MaterialTheme.colorScheme.background` 明暗随之切换。
- `DemoDataSeederTest`（1）：Debug 虚构示例数据仅写入空课表、可重复调用幂等、字段带示例标识。

## 2. API 36 模拟器手动走查

在实际启动的 `ClassSchedule_API_36`（Android 16）模拟器上通过 `adb` + `uiautomator` 层级验证：

1. 全新数据启动 → 首次启动向导显示默认学期、当天所在周的周一、20 周、12 节及时间、周末开关；
   「开始使用」后进入空课表。
2. 空状态 →「添加课程」→ 新增课程（名称 Math，默认周一第 1 节、1–20 周全周）→ 保存 →
   周课表卡片出现；点击卡片进入课程详情。
3. 课程详情 →「添加事件」→ 标题 HW1、默认今天 09:00–10:00、选择「提前 15 分钟」→ 保存 →
   Android 13+ 通知权限对话框出现。
4. **拒绝通知权限**：事件仍被保存，返回课程详情可见「HW1 / 12月18日 · 09:00–10:00」；
   当时 09:00 已过，提醒未补发（符合过期不打扰规则）。
5. 修改事件日期为次日 09:00 并保存 → 再次按上下文请求通知权限，选择 Allow（`POST_NOTIFICATIONS: granted=true`）；
   `dumpsys alarm` 可见 `RTC_WAKEUP` 的 `SHOW_REMINDER` 闹钟，`origWhen` 对应次日 08:45:00 CST。
6. 通过 `adb shell date` 把系统时间调到触发前；`TIME_SET` 后重算出的闹钟仍在。
   到达触发时间后通知实际投递（标题 `HW1`，channel `course_event_reminders`，重要度 3，带提醒类别）。
   非精确闹钟约延迟 20 余秒到达，属于预期范围。
7. 在「日程」勾选完成 → 事件进入「已完成」，待处理的 `SHOW_REMINDER` 闹钟被取消（AlarmManager 历史记录
   `Reason=alarm_cancelled`，无 pending alarm）；「今日课程」显示当天无课。
8. 深色主题切换 → 截图像素亮度由约 242 降到 31；强制停止并重新启动后仍为深色（DataStore 持久化）。
   切回浅色并关闭显示周末后，周课表仅显示周一至周五；重新打开周末后周六出现（网格可横向滚动看到周日）。
9. 通过 SAF 从 `Download` 选择虚构 CSV：预览显示 2 门课程 / 3 个时段 / 3 行数据，合并模式说明保留现有课程，
   可看到课程预览与节次；确认「合并导入」→ 结果对话框 →「查看课表」→ 课表出现线性代数与数据结构，
   原有 Math 保留。整个写入未出现半截状态。
10. 系统字体放大到 200% 与横屏旋转：应用未崩溃，主要文字/课程名仍在 UI 层级中可读，课表可滚动。
11. `dumpsys package` 权限核对：仅 `POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED` 以及 Hilt/AndroidX 内部
    `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`；**没有 `INTERNET`**、没有存储权限、没有精确闹钟权限。
12. 16 KB 页大小检查：Debug 与 Release APK 中均包含 `libandroidx.graphics.path.so` 与
    `libdatastore_shared_counter.so`（arm64-v8a、armeabi-v7a、x86、x86_64 四个 ABI）。
    用 ELF 程序头检查所有 `PT_LOAD` 段的 `p_align` 均为 16384。
13. 重启提醒重排：给示例事件设置「提前 15 分钟」提醒并允许通知权限，`SHOW_REMINDER` 闹钟为
    2026-12-19 08:45:00 CST；`adb reboot` 开机后约 10 秒，`dumpsys alarm` 中再次出现同一触发时间的
    `RTC_WAKEUP` 闹钟（`BOOT_COMPLETED` → `ReminderRescheduleReceiver` 重排成功）。
14. Debug 示例数据：全新安装并完成向导后，设置页底部出现「调试（仅 Debug）」→「填充虚构示例数据」；
    点击后 Snackbar 显示「已写入虚构示例数据」，周课表出现 高等数学（示例）/大学英语（示例）/数据结构（示例），
    日程出现两条示例事件；再次点击不会重复写入。Release 构建的该入口由 `BuildConfig.DEBUG` 恒为 false 隐藏。

截图见 [docs/screenshots](screenshots/)（`onboarding-light.png`、`timetable-light.png`、`settings-light.png`），
均为虚构数据。

## 3. 签名与发布构建

- 无环境变量执行 `./gradlew :app:assembleRelease` 生成的是 **unsigned** APK，不会被误当作发布包；
  Release 构建不启用 debug 签名。
- 本地使用仓库外的临时测试 keystore 设置 `RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` /
  `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` 后，`assembleRelease` 成功；
  `apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk` 输出：
  `Verified using v2 scheme: true`、`v3 scheme: true`、`v1 scheme: false`，签名者 1 个。
  该临时测试 keystore 仅用于本地验证，已被删除，不是发布凭据；真正的发布密钥尚未配置。
- R8 (`isMinifyEnabled = true`) 与资源收缩 (`isShrinkResources = true`) 生效，构建成功。
- GitHub Actions 工作流文件已写入仓库，但**尚未在 GitHub 上实际运行**（本轮未授权 push/标签/Release，且未配置 secrets）。

## 4. Lint 警告评估（0 errors，19 warnings）

| 规则 | 数量 | 评估 / 处理 |
| --- | ---: | --- |
| `GradleDependency` | 13 | 有更新的 AndroidX 版本，但实测 2026.09 BOM / core 1.19 等要求 `compileSdk 37`；本项目按需求固定 `compileSdk = targetSdk = 36`，故有意固定在支持 36 的稳定版本。 |
| `NewerVersionAvailable` | 3 | 更新的 Kotlin 插件 / serialization 版本需要更高工具链或 Kotlin 版本；Kotlin 2.2.10 与 AGP 9.5.3 内置 Kotlin 对齐，serialization 1.9.0 与 Kotlin 2.2 元数据兼容。 |
| `OldTargetApi` | 1 | 按用户与项目约束保持 `targetSdk = 36`，不改为 37。 |
| `UnusedAttribute` | 1 | `android:enableOnBackInvokedCallback="true"` 是 API 33+ 属性；低版本忽略，高版本用于预测性返回，有意保留。 |
| `ObsoleteLintCustomCheck` | 1 | `lifecycle-runtime` 附带的 lint.jar 引用了旧 Kotlin PSI API，因工具链版本差异该库的 2 项自定义检查被 Lint 跳过（`UnsafeLifecycleWhenUsage`、`RepeatOnLifecycleWrongUsage`）；应用未依赖这些 API，属工具自身警告。 |

已修复的 Lint 警告：`MonochromeLauncherIcon`（为自适应图标添加 `<monochrome>`）、`ObsoleteSdkInt`
（将 `mipmap-anydpi-v26` 合并为 `mipmap-anydpi`，因 minSdk = 36 以下的 26 已是下限）。
无 Lint error；构建未禁用检查规则（未添加 baseline、未把警告提升为错误后绕过）。

## 5. Android 16 适配清单

- `compileSdk = 36`、`targetSdk = 36`；未使用 API 37 平台替代目标。
- `enableEdgeToEdge()`；Compose Scaffold / TopAppBar / NavigationBar / IME padding 使用 WindowInsets；
  `ClassScheduleTheme` 按浅/深色设置状态栏与导航栏图标明暗。
- `android:enableOnBackInvokedCallback="true"`；课程、事件、学期、节次编辑页对未保存修改使用 `BackHandler`
  并弹确认框；Dialog 自行消费返回；无废弃返回 API。
- 主题：浅/深/动态取色（Android 12+，可关闭）；切换即时生效并持久化。
- 通知：`POST_NOTIFICATIONS` 仅在保存带提醒事件时按上下文申请；拒绝不影响功能。
- 提醒：`AlarmManager.setAndAllowWhileIdle` 非精确调度；不声明精确闹钟权限；启动时创建通知渠道；
  `BOOT_COMPLETED` / `TIME_SET` / `TIMEZONE_CHANGED` / `MY_PACKAGE_REPLACED` 接收器调用 Hilt EntryPoint
  重算所有提醒；完成/删除/替换数据时取消；延迟超过 1 小时不显示；过期不补打扰。
- 无网络权限、无存储权限、无前台服务、无后台定位、无媒体投影；无 native 代码自行编译。
- 16 KB 页大小：所有打包 `PT_LOAD p_align = 16384`（见上）。
- 备份：`allowBackup=false`、`dataExtractionRules` 与 `backup_rules` 排除云备份与设备迁移。
- 自适应：不锁方向，不固定比例；周课表使用可横向滚动的自适应列宽；字体 200% 时网格尺寸随
  fontScale 放大并保持可滚动；横屏模拟器检查通过；未在折叠屏实物上验证。

## 6. 未验证 / 遗留风险

- 未在实体 Android 16 设备、平板/折叠屏实物或厂商 ROM 上验证；仅有 API 36 模拟器结果。
- 未在 GitHub Actions 上实际执行 `ci.yml` / `release.yml`；未配置真实签名密钥、未推送、未打标签、未创建 Release。
- 未做大规模性能基准（100 门课程 / 500 时段的滚动与启动测量）。
- 未建立完整的 Compose 端到端 UI 测试矩阵（现有 5 个 Compose 测试类、13 个仪器测试 + 手动走查；
  课程/事件表单、通知权限流程的自动化主要依赖领域/导入单元测试与手动验证）。
- 未验证分屏与折叠屏实物；API 36 模拟器仅覆盖竖屏、横屏与 200% 字体。
- 发布签名密钥、受保护 Environment、GitHub Release 需仓库所有者配置并授权后完成。
