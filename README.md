# 简记 Jianji

> 一款用 **Kotlin + Jetpack Compose** 打造的 Android 记账应用。账本数据保存在设备本地，日常记账可离线完成。

<p align="center">
  <a href="https://github.com/gnaiq/jianji/releases/latest"><img alt="Latest Release" src="https://img.shields.io/github/v/release/gnaiq/jianji?label=release&color=green"></a>
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android-3DDC84">
  <img alt="License" src="https://img.shields.io/github/license/gnaiq/jianji">
  <img alt="Build" src="https://img.shields.io/github/actions/workflow/status/gnaiq/jianji/build-apk.yml?branch=main">
  <img alt="Kotlin" src="https://img.shields.io/badge/kotlin-1.9.24-blueviolet">
  <img alt="Min SDK" src="https://img.shields.io/badge/minSdk-24%20%2F%20targetSdk-34-blue">
  <img alt="AGP" src="https://img.shields.io/badge/AGP-8.4.0-orange">
</p>

## 安装

当前正式版为 **v1.6.52**（`versionCode 82`），支持 Android 7.0（API 24）及以上版本。[下载 v1.6.52 APK](https://github.com/gnaiq/jianji/releases/download/v1.6.52/jianji-v1.6.52.apk) · [查看最新发布](https://github.com/gnaiq/jianji/releases/latest)

已安装正式版的用户可在应用内检查更新，或下载正式 APK 覆盖安装。

## 功能特性

### 记账与账本管理

- **首页概览**将本月支出、收入、净收入和今日支出集中在顶部紧凑卡片，用朱红、翠绿、亮蓝和紫色区分金额。预算以细栏展示，点击卡片可编辑；切换流水日期不改变今日支出的统计口径。大字体下自动调整布局，完整显示金额。
- **记一笔**提供收入、支出和转账。顶部可一起修改日期与时间，常用分类和标签可直接点选，描述可直接填写。金额输入支持计算器和四则运算。
- **默认记账分类**优先选择上次成功保存的同类型分类，并放在常用分类首位；没有支出历史时默认餐饮。分类记忆在重启后保留，编辑、取消、保存失败和转账不会覆盖它。原分类已不可用时，回退到餐饮或其他有效分类。
- **分类与标签**支持两级分类、常用分类置顶和标签多选。默认支出分为生活类、交通类、孩子类和其他类。
- **账户与预算**支持自定义账户、默认账户、转出及转入账户和余额跟踪。首页同步展示月度预算进度、剩余或超支金额。
- **快捷模板与周期交易**：首页快捷模板位于流水上方，默认收起，展开后选择模板预填并确认记账。周期交易可按日、周、月或年设置，打开应用时自动处理到期项目。

### 查账与统计

- **历史**按日期分组，支持文本搜索以及按类型、账户、分类、标签、金额和日期筛选，并显示筛选结果的收支合计。
- **月历**在日期格显示每日支出。点选日期可查看精确合计和对应流水，也可用「记在这一天」补记。
- **统计**支持周、月、年和账户切换，提供周期比较、带金额轴和峰值标记的柱形图、一级与明细分类排行。点击趋势点或分类可查看对应流水，年视图还可展开近五年支出。
- **回收站**支持删除后撤销、从回收站恢复，以及确认后永久删除。

### 数据与外观

- **本地存储与备份**使用 Room。支持 JSON 备份与恢复、备份口令加密、自动备份、CSV 和 Excel（XLSX）导出。
- **年度账单海报**可按年份生成并分享。桌面小组件展示本月收入、本月支出和今日支出。
- **外观**采用紧凑收支卡片与 Bento 风格页面，支持跟随系统、浅色和深色模式。首页、历史、统计、设置四个底栏入口各有图标和选中动效。

## 技术栈

| 组件 | 当前版本 |
|---|---|
| Kotlin / Gradle / Android Gradle Plugin | 1.9.24 / 8.9 / 8.4.0 |
| Jetpack Compose / Material 3 / Navigation Compose | 1.6.8 / 1.2.1 / 2.7.7 |
| Room / WorkManager / Glance | 2.6.1 / 2.9.1 / 1.1.0 |
| Koin / Timber | 3.5.0 / 5.0.1 |
| Gson / Apache Commons CSV | 2.10.1 / 1.10.0 |
| JDK / 编译 SDK / 目标 SDK / 最低 SDK | 17 / 34 / 34 / 24 |

当前 Room schema 为 **10**，包含交易、分类、账户、预算、周期交易、快捷模板、标签及交易标签关联共八张表。交易和预算金额以整数分存储，账户余额由关联流水计算。[Room schema 10](app/schemas/com.example.jianji.data.JianjiDatabase/10.json)

## 项目结构

应用源码位于 `app/src/main/java/com/example/jianji/`。

| 目录 | 内容 |
|---|---|
| `data/` | Room 数据模型、DAO、仓库和迁移 |
| `ui/` | 导航、页面、Bento 控件、主题和 ViewModel |
| `core/` | 备份恢复、导出、日期与金额工具、应用内更新 |
| `widget/` | Glance 桌面小组件 |
| `app/src/test/`、`app/src/androidTest/` | JVM 单元测试和 Android 仪器测试 |

## 开发与发布

开发环境使用 **JDK 17** 和 **Android SDK 34**。本地可运行 JVM 单元测试：

```bash
./gradlew :app:testDebugUnitTest
```

正式 APK 由 GitHub Actions 签名构建。PR 与主线运行 JVM 单元测试和 Android 仪器测试，通过后再创建发布标签。标签需与 `app/build.gradle.kts` 中的 `versionName` 一致，`versionCode` 必须高于上一正式版。发布流程还会校验上一版签名兼容性，并在模拟器上验证正式包覆盖升级、记账弹窗和年度账单预览，全部通过后将 APK 上传到 GitHub Releases。[构建与发布工作流](.github/workflows/build-apk.yml)

## v1.6.52 验证记录

本版通过 60 项 JVM 单元测试和 64 项 Android 仪器测试，另 1 项历史迁移测试维持原有跳过。正式 APK 与 v1.6.51 签名一致，已验证覆盖升级。

[PR 检查](https://github.com/gnaiq/jianji/actions/runs/47270087938) · [主线检查](https://github.com/gnaiq/jianji/actions/runs/47271162940) · [正式发布检查](https://github.com/gnaiq/jianji/actions/runs/47272379658) · [发布说明](https://github.com/gnaiq/jianji/releases/tag/v1.6.52)

## 贡献

欢迎提交 Issue 和 Pull Request。界面改动可附截图或录屏，便于评审。

## 许可证

[MIT License](LICENSE)
