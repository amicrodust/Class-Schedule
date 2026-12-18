# 课程表（Class-Schedule）

原生 Android 16 课程表应用：Kotlin + Jetpack Compose + Material 3。离线优先，数据只保存在本机。

| 周课表 | 设置 |
| --- | --- |
| ![周课表](docs/screenshots/timetable-light.png) | ![设置](docs/screenshots/settings-light.png) |

> 截图使用虚构示例数据（Math、HW1、线性代数、数据结构），不是真实课程表。

## 功能

- **周课表**：上一周 / 下一周 / 回到本周、当前日高亮、节次时间轴、跨节次课程卡片；
  点击空白格直接新增课程；课程卡片显示课程名、地点、事件提醒标识；周六日可显示或隐藏；
  空课表、本周无课、今天不在学期范围均有明确状态提示。
- **课程管理**：一门课可有多个上课时段（星期、开始/结束节次、开始/结束周、全周/单周/双周）；
  支持教师、教室、颜色、备注；新增、编辑、复制、删除；保存前检测同课程内冲突与已有课程冲突，
  冲突需用户明确确认；删除课程时显示关联时段与事件数量，确认后事务化级联删除。
- **课程事件**：事件归属于课程，包含标题、日期、全天或起止时间、备注、可选提醒、完成状态；
  支持添加、编辑、完成、删除；全局「日程」页按今日课程、今日事件、即将到来、已过期未完成、已完成分组。
- **可选本地提醒**：创建或修改带提醒的事件时在上下文中申请通知权限（Android 13+），拒绝后功能仍可用；
  非精确 `AlarmManager.setAndAllowWhileIdle` 调度，不申请精确闹钟权限；完成、删除或替换数据时同步取消；
  设备重启、系统时间/时区变化、应用升级后自动重算。
- **课表导入**：CSV、XLSX、ICS；应用内提供 CSV / XLSX / ICS 模板导出与格式说明；
  「解析 → 校验 → 预览 → 用户确认 → 事务写入」；错误定位到行与字段；冲突与重复提示；
  合并或清空替换（替换需二次确认并说明影响）；失败或取消不改变现有数据。
- **设置**：主题（跟随系统 / 浅色 / 深色）、动态取色开关、显示周末、学期设置、节次时间、导入入口、
  隐私与版本信息。Debug 构建另有「填充虚构示例数据」入口（仅在空课表时可用），Release 不显示。
- **首次启动向导**：学期名称、第一周周一、总周数、每日节次与起止时间、是否显示周末。

## 环境与构建

- JDK 21（`JAVA_HOME` 指向 JDK 21 即可；项目字节码目标为 Java 17）
- Android SDK Platform **36**、Build-Tools **36.0.0**（`compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`）
- Gradle Wrapper 9.9.4、Android Gradle Plugin 9.5.3、Kotlin 2.2.10、Compose BOM 2025.10.01

```bash
export ANDROID_HOME=/path/to/Android/Sdk     # Windows 可用 set ANDROID_HOME=...
./gradlew lintDebug testDebugUnitTest assembleDebug
```

在 API 36 模拟器或真机上运行仪器测试：

```bash
./gradlew connectedDebugAndroidTest
```

为保持在 `compileSdk = 36` 约束内，部分 AndroidX / Kotlin 版本固定在仍支持 API 36 的稳定版本；
不使用 `+` 动态版本或 SNAPSHOT。Lint 的升级提醒已评估，见 [docs/QUALITY.md](docs/QUALITY.md)。

## 导入格式

字段说明、ICS 映射规则、限制与安全边界见 [docs/IMPORT_FORMATS.md](docs/IMPORT_FORMATS.md)。

- CSV：UTF-8（可带 BOM），RFC 4180 引号、逗号与换行；逐行错误报告；上限 512 KB、2000 行数据。
- XLSX：读取首个工作表；支持共享字符串、内联字符串与数值；上限 2 MB，解压限制与 DTD 拒绝。
- ICS：`VEVENT`；`RRULE:FREQ=WEEKLY`（INTERVAL 1 或 2、BYDAY、COUNT / UNTIL）；不支持全天、EXDATE、RDATE 等；
  起止时间映射到最接近的节次；上限 512 KB。

## 架构

单 Activity、Jetpack Compose、Material 3；按功能分包：

```
core/model      领域模型、问题码（纯 Kotlin）
core/data       Repository、Room 数据库、DataStore 偏好
core/reminder   非精确提醒调度、通知、重启/时间变化接收器
domain          周次/单双周、冲突检测、表单校验、导入合并计划、提醒时间计算（纯 Kotlin）
feature/        onboarding、timetable、course、events、imports、settings、navigation
ui              通用组件、日期格式、问题文案映射
```

- MVVM + 单向数据流：ViewModel 暴露不可变 `StateFlow`，Composable 只渲染状态并回调事件。
- Room 是课表、时段、事件的单一数据源；DataStore 保存主题、动态取色与显示周末偏好。
- 导入解析器为纯 Kotlin，不依赖 Android 框架；导入写入由一个 Room 事务完成。
- Hilt 注入 Repository、Clock、ReminderScheduler 等依赖。
- 领域计算（周次、单双周、冲突、周次交集）与导入解析均有 JVM 单元测试；Room 与 Compose UI 有 API 36 仪器测试。

## 隐私与安全

- 完全离线：不声明 `INTERNET` 权限；不集成广告、分析、崩溃上报或任何第三方遥测。
- 不申请存储权限：导入使用 Storage Access Framework；不申请 `MANAGE_EXTERNAL_STORAGE`。
- 仅声明 `POST_NOTIFICATIONS`（按需在上下文中申请）与 `RECEIVE_BOOT_COMPLETED`（重算本地提醒）。
- 不申请精确闹钟权限，提醒使用非精确调度；提醒被权限拒绝或系统延迟时不影响事件管理。
- `android:allowBackup="false"`，`dataExtractionRules` 与 `backup_rules` 显式排除 cloud backup 与设备迁移。
- 导入文件只在本地解析：校验扩展名/内容、大小与结构；限制解压规模；拒绝 DTD/实体；不执行宏、不访问外链。
- 日志不记录课程、事件内容或个人信息；测试与截图仅使用虚构数据。

## CI 与发布

- [.github/workflows/ci.yml](.github/workflows/ci.yml)：`main` push / PR 执行 `lintDebug testDebugUnitTest assembleDebug`，上传 Lint 与测试报告。
- [.github/workflows/release.yml](.github/workflows/release.yml)：由附注标签 `vX.Y.Z`（或手动指定已存在标签）触发，
  必须通过受保护 `release` Environment 的人工批准；校验签名、生成 `SHA256SUMS.txt` 并创建 GitHub Release。
- GitHub 上已配置 `release` Environment：required reviewer `amicrodust`，以及四个 Environment Secrets：
  `RELEASE_KEYSTORE_BASE64`、`RELEASE_KEYSTORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`。
  签名密钥文件只保存在仓库外，禁止提交。
- 已发布 [课程表 v1.0.0](https://github.com/amicrodust/Class-Schedule/releases/tag/v1.0.0)：
  附注标签 `v1.0.0` → `main` 提交 `dbaa3c4`；APK 与 `SHA256SUMS.txt` 已上传，
  APK SHA-256 为 `f845f2dafbdc9eafe44efb754cba71fdc82855053aee39cc14acf736ec9d9290`。
  PR CI、main CI 与人工批准后的 Release 工作流均已在 GitHub Actions 成功运行。
- 仓库原先为 Private；经所有者在本轮明确授权（“如果仓库没有敏感内容，可以转为公开仓库”）并完成全历史扫描后，
  仓库转为 Public。这一可见性变更覆盖了最初的 Private 约束，特此记录。

## 已知限制

- 首版只管理一个学期；不提供账号、云同步、小组件、统计、多学期切换。
- 手动管理暂不支持拖拽排课、批量编辑、跨周复制、撤销/重做。
- 提醒为非精确本地提醒，可能被系统省电策略延迟；全天事件提醒固定为当天 09:00。
  延迟超过 1 小时的提醒不再弹出，避免过期打扰。
- ICS 仅支持文档列出的周重复子集；不支持全天事件、EXDATE/RDATE/RECURRENCE-ID、附件、VALARM。
- CSV/XLSX 导入为 UTF-8；不支持 GB18030 / ANSI 传统编码（会给出明确的解码错误）。
- 尚未在实体 Android 16 设备、折叠屏实物或所有厂商 ROM 上验证；已使用 API 36 模拟器验证。
- 数据库当前为 schema v1；未来迁移必须编写显式 Migration 与迁移测试，不使用破坏性迁移。

## 文档

- [决策冻结记录（Q1–Q7）](docs/SCOPE.md)
- [导入格式说明](docs/IMPORT_FORMATS.md)
- [质量验证与 API 36 检查记录](docs/QUALITY.md)
- [v1.0.0 发布说明模板](docs/releases/v1.0.0.md)
