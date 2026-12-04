<h1 align="center">简记 · Jianji</h1>

<p align="center"><strong>把每一笔，记得清楚。</strong></p>
<p align="center">一款本地优先的 Android 开源记账应用，用 Kotlin 与 Jetpack Compose 构建。</p>

<p align="center">
  <a href="https://github.com/gnaiq/jianji/releases/latest"><img alt="最新正式版" src="https://img.shields.io/github/v/release/gnaiq/jianji?label=release&color=4F46E5"></a>
  <a href="https://github.com/gnaiq/jianji/actions/workflows/build-apk.yml"><img alt="构建状态" src="https://img.shields.io/github/actions/workflow/status/gnaiq/jianji/build-apk.yml?branch=main&label=build"></a>
  <a href="https://github.com/gnaiq/jianji/releases/latest"><img alt="支持 Android 7.0 及以上" src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white"></a>
  <a href="app/build.gradle.kts"><img alt="Kotlin 与 Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white"></a>
  <a href="LICENSE"><img alt="MIT 许可证" src="https://img.shields.io/github/license/gnaiq/jianji?color=blue"></a>
</p>

<p align="center">
  <a href="https://github.com/gnaiq/jianji/releases/latest">下载应用</a> ·
  <a href="#功能概览">功能概览</a> ·
  <a href="https://github.com/gnaiq/jianji/issues/2">界面截图</a> ·
  <a href="#本地开发">本地开发</a> ·
  <a href="https://github.com/gnaiq/jianji/issues">问题反馈</a>
</p>

---

简记面向日常个人收支管理：从记录一顿午餐、核对账户余额，到查看月度预算、分析年度支出，都可以在一个本地账本中完成。

- **记录顺手**：金额计算、常用分类、快捷模板和周期交易，减少重复输入。
- **收支清楚**：首页概览、账单筛选、日历明细和统计图表，既看总览，也能追溯到每笔流水。
- **数据自主**：无需注册，日常记账可离线完成；账本保存在设备本地，支持备份、恢复和导出。

## 功能概览

| 能力 | 你可以做什么 |
|---|---|
| **收支记录** | 记录支出、收入与账户转账，设置日期和时间，添加账户、标签及备注；使用内置计算器或四则运算输入金额。 |
| **快捷录入** | 直接选择常用分类，并记住最近成功记账的同类型分类；使用可折叠的快捷模板预填，再确认保存。 |
| **账户管理** | 自定义现金、银行卡等账户，设置默认账户、查看由流水计算的余额，记录账户之间的资金转移。 |
| **分类与标签** | 使用两级分类组织账本，自定义名称、图标和颜色，置顶常用分类，为一笔交易添加多个标签。 |
| **首页概览** | 集中查看本月支出、收入、净收入和今日支出，从每日流水进入对应明细。 |
| **预算管理** | 设置月度、年度的总预算或分类预算，查看已支出金额；首页提供月度总预算进度及剩余、超支提示。 |
| **历史检索** | 按日期浏览账单，搜索分类与备注，组合类型、账户、分类、标签、金额及日期筛选，并查看筛选后的收支合计。 |
| **日历查账** | 在月历中查看每日支出，点选日期核对合计与流水，也可以补记到指定日期。 |
| **统计分析** | 按周、月、年及账户查看收支，比较同期变化，查看趋势和分类排行，进入对应流水核对，并展开近五年支出。 |
| **周期交易** | 配置按日、周、月或年重复的收支项目，启动应用时自动处理到期记录，适用于房租、工资等固定项目。 |
| **备份与迁移** | 手动或自动生成 JSON 备份，使用备份口令加密，通过恢复备份迁移账本。 |
| **导出与分享** | 将数据导出为 CSV 或 Excel（XLSX），生成可隐藏金额的年度账单海报并分享。 |
| **误删恢复** | 删除流水后撤销操作，或从回收站恢复；确认不再需要的记录可永久删除。 |
| **外观与桌面** | 使用浅色、深色或跟随系统主题，通过桌面小组件查看收支概览。 |

界面采用 Material Design 3 与卡片布局，首页保持紧凑，金额支持大字体下的布局调整。[查看项目界面截图](https://github.com/gnaiq/jianji/issues/2)。

## 安装与使用

### 下载应用

支持 **Android 7.0（API 24）及以上版本**。

1. 打开 [最新正式版](https://github.com/gnaiq/jianji/releases/latest)。
2. 在发布页面的 **Assets** 中下载 `.apk` 文件并安装。
3. 已安装正式版时，可通过应用内检查更新，或下载新的正式 APK 覆盖安装。

版本变化与下载记录统一维护在 [Releases](https://github.com/gnaiq/jianji/releases)。

### 开始记账

1. 打开应用，点击 **记一笔**，选择支出、收入或转账。
2. 填写金额与分类，按需调整账户、日期时间、标签和备注，然后保存；转账需选择转出与转入账户。
3. 在首页查看收支，在历史、日历或统计页核对明细；需要时设置首页预算，或到设置中管理账户、预算、模板与备份。

<details>
<summary><strong>常见问题</strong></summary>

**需要注册或保持联网吗？**

无需注册，日常记账使用设备本地数据，可离线完成。检查更新和下载安装包需要连接 GitHub。

**如何更换设备或保留账本？**

使用 JSON 备份与恢复迁移账本。自动备份可减少手动操作，已生成的备份也可自行保管；当前未提供账号式的自动跨设备同步。

**备份与表格导出有什么区别？**

JSON 用于账本备份与恢复；CSV、Excel（XLSX）用于在表格工具中查看、整理和分析数据。年度账单海报适合以图片分享收支概览。

</details>

## 技术实现

| 层次 | 技术与职责 |
|---|---|
| 语言与界面 | Kotlin、Jetpack Compose、Material 3、Navigation Compose |
| 状态与异步 | ViewModel、Kotlin Coroutines、Flow / StateFlow |
| 数据持久化 | Room、KSP；交易与预算金额以整数分存储，账户余额由流水汇总计算 |
| 后台任务与桌面 | WorkManager、Glance AppWidget |
| 依赖注入与日志 | Koin、Timber |
| 备份与导出 | JSON、备份口令加密、Apache Commons CSV、基于 ZIP / XML 的 XLSX 导出 |
| 构建与验证 | Gradle、GitHub Actions、JUnit、Compose UI Test、Room 迁移测试 |

依赖与构建配置见 [根目录构建脚本](build.gradle.kts) 和 [应用构建脚本](app/build.gradle.kts)，数据库结构基线见 [app/schemas](app/schemas)。

### 代码结构

```text
app/src/main/java/com/example/jianji/
├── data/       # Room 模型、DAO、仓库与数据库迁移
├── ui/         # 导航、页面、组件、主题与 ViewModel
├── core/       # 备份恢复、导出、应用更新与通用工具
└── widget/     # Glance 桌面小组件

app/src/test/         # JVM 单元测试
app/src/androidTest/  # Android 仪器测试
app/schemas/          # Room 数据库结构基线
docs/                 # 设计与维护文档
```

## 本地开发

### 环境准备

- **JDK 17**。
- **Android SDK 34**，以及可用的 SDK 路径配置。
- Android Studio，或可运行 Gradle 的命令行环境。
- 执行仪器测试时，需要已连接的 Android 设备或运行中的模拟器。

### 获取源码与构建

```bash
git clone https://github.com/gnaiq/jianji.git
cd jianji
chmod +x gradlew
./gradlew :app:assembleDebug
```

也可以用 Android Studio 打开项目根目录，完成 Gradle 同步后运行 `app` 模块。SDK 路径可通过 Android Studio、`local.properties` 或 `ANDROID_HOME` 配置。

调试 APK 输出到 `app/build/outputs/apk/debug/`。正式 APK 使用发布签名，由 GitHub Actions 构建并发布到 Releases。

### 测试与检查

```bash
# JVM 单元测试与静态检查
./gradlew :app:testDebugUnitTest :app:lintDebug

# Android 仪器测试：需要连接设备或启动模拟器
./gradlew :app:connectedDebugAndroidTest
```

PR 与主线执行构建、单元测试和仪器测试。正式发布还会校验版本号、上一版签名兼容性，并验证正式 APK 的覆盖升级及关键功能入口。具体规则见 [构建与发布工作流](.github/workflows/build-apk.yml)。

数据库相关改动可参考 [迁移测试说明](docs/migration-testing.md)；其他设计与维护资料见 [docs](docs)。

## 反馈与贡献

欢迎通过 [Issues](https://github.com/gnaiq/jianji/issues) 报告问题或提出功能建议，通过 [Pull Requests](https://github.com/gnaiq/jianji/pulls) 贡献代码与文档。

- **报告问题**：附上应用版本、Android 版本、复现步骤和预期行为；界面问题可补充截图或录屏。
- **提出建议**：描述使用场景与希望解决的问题，便于讨论实现范围。
- **提交改动**：Fork 仓库、创建分支，完成改动和相关检查后提交 PR。界面改动请附效果图，数据模型改动请补充迁移与回归验证。
- **改进文档**：使用说明、界面截图、示例和措辞修正同样欢迎。

项目维护者：[@gnaiq](https://github.com/gnaiq)。

## 许可证

本项目采用 [MIT License](LICENSE)。
