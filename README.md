# GitDiffPlugin

Base Diff for Android Studio

以任意一次提交或另一个分支为**基点**，持续查看 `基点..HEAD`（或 `基点..工作区`，含未提交改动）的累计 diff 的 Android Studio 插件。

## 解决的痛点

Android Studio 内置 Git Log 的 Compare Versions 是一次性对比：

1. 必须勾选两个提交，不能只固定一个基点；
2. 勾选状态在切换 tab 后丢失，重新选中要从头再来；
3. 有新提交后对比状态被重置，无法持续跟踪。

本插件在**复用内置能力**的前提下补齐这三块业务：

- 只选一个基点，右侧始终展示 `基点..HEAD`，也可切到 `基点..工作区`；
- 基点按「项目 + 仓库 + 分支」持久化，切 tab、重启 IDE 不丢；
- 监听 Git 仓库变化，新提交到达时自动更新，同时保护正在阅读的 diff 不被重置。

diff 渲染、标准 Diff 窗口、文件状态图标全部复用 IntelliJ 平台组件，观感与内置 Compare Versions 一致。

## 项目文档

- [需求归档](docs/01-需求归档.md)：背景与痛点、产品路线决策、功能范围、界面设计、验收结果与后续路线
- [经验总结](docs/02-经验总结.md)：工程脚手架、核心 API 正确用法、实机 bug 复盘、无扰验证方法论

## 功能

- **Git Log 右键**：选中单个提交 →「以该提交为基点并对比」
- **工具窗 Base Diff**：仓库选择、基点选择（可搜索提交 / 输入 hash、tag、分支 / 分支点预设 / 上次基点）
- **文件树**：按目录分组，显示 M/A/D 状态与 `+/-` 行数，支持路径过滤；超过 400 个文件自动切为扁平列表，避免展开卡顿
- **内嵌 diff**：平台 `DiffRequestPanel`，带代码语法高亮（ArkTS `.ets` 额外按 `ExtendTypeScript` 语言回退）；双击文件可打开标准 Diff 窗口（并排/统一、忽略空白、前后文件导航等全部可用）
- **工作区模式**：勾选「未提交」后对比基点与当前工作区，包含已暂存、未暂存和未跟踪文件；右侧可直接编辑，左侧 `>>` 可回退单处改动，编辑/回退约 1 秒后自动写回文件（也可点「保存」立即写回）
- **全部同屏 / 连续下滑**：「同屏」按钮直接在工具窗内切换为平台 `CombinedDiffViewer`，所有文件按块连续向下滚动，块内容按需懒加载；再次点击回到单文件
- **紧凑界面**：顶栏单行布局，快照/刷新收进「⋯」二级菜单，无横幅占位，diff 区默认占 73% 宽度
- **实时同步**：工作区文件保存或编辑器内输入后 350ms 防抖，把最新内容同步到已打开的 diff；新提交到达时更新列表和「N 个提交」提示，但当前 diff 与阅读位置保持不变；点击「刷新」或勾选「快照」完全手动
- **性能**：过滤输入 150ms 防抖、已加载 diff 使用 24 项 LRU 缓存、大变更集扁平化、超大文件不创建可编辑文档
- **失效检测**：基点被 rebase/amend/GC 回收时显示明确提示并引导重新选择
- **多仓库**：Android 多 module 多 Git root 时按仓库分别记忆基点

## 构建

要求：

- macOS
- Android Studio 2026.2.2（IntelliJ Platform 262，build `AI-262.10968.63`）安装于 `/Applications/Android Studio.app`
- 或 DevEco Studio 26.0.0.851（IntelliJ Platform 261，build `DS-261.23567.138.36.2600851`）安装于 `/Applications/DevEco-Studio.app`；1.2.0 起同一产物同时支持 261/262
- Gradle 9.x（随仓库的 wrapper 自带）
- JDK 25（使用 Android Studio 自带 JBR，`gradle.properties` 已配置）

```bash
./gradlew buildPlugin
```

产物：`build/distributions/ASGitDiffPlugin-1.5.0.zip`

## 安装

Android Studio → Settings → Plugins → ⚙ → Install Plugin from Disk… → 选择上述 zip。

DevEco Studio 同样在 Settings → Plugins → Install Plugin from Disk… 选择该 zip；或解压到 `~/Library/Application Support/Huawei/DevEcoStudio26.0/plugins/` 后重启。

## 使用

1. 打开使用 Git 的项目；
2. 打开 `View → Tool Windows → Base Diff`；
3. 选择基点：
   - 工具窗内点「选择基点…」，可搜索提交、输入 hash/tag/分支，或使用「与 main 的分支点」；
   - 或在 `Git` 工具窗的 Log 中右键某提交，选择「以该提交为基点并对比」。

之后所有新提交都会累加到对比中；切换分支时会自动恢复该分支上次使用的基点。

## 语义说明

- 默认使用**两点 diff** `基点..HEAD`，包含期间 merge 进来的所有改动（与 GitHub Compare 的 commits 视图一致）。
- 勾选「未提交」后使用两点 diff `基点..工作区`；未跟踪文件按新增文件展示（遵循 `.gitignore`）。
- `until-build` 当前仅声明 `262.*`（Android Studio 2026.2.x）；升级 AS 大版本后需要重新编译验证。

## 验证

- Plugin Verifier 1.411 指向本机 Android Studio 2026.2.2：**Compatible**（可动态启用/禁用）
- Plugin Verifier 1.411 指向本机 DevEco Studio 26.0.0.851（Platform 261）：**Compatible**
- 已在真实 AS 中走查：基点选择、文件树与行统计、内嵌 side-by-side diff（含语法高亮）、切换基点、持久化重启恢复、基点=HEAD 边界、工作区模式（未跟踪文件、右侧编辑、`>>` 自动写回）
- 1.4.0：ArkTS/.ets 语言回退、全部文件工具窗内连续滚动、顶栏收进二级菜单、工作区修改实时同步；1.2.0 通用产物：1.2.0 通用产物：Java 21 字节码、`since-build=261`、`until-build=262.*`，同屏工厂方法用反射兼容 261/262；已用 DevEco 自带类路径编译通过并在 DevEco 261 上通过 Plugin Verifier，但未抢占 IDE 焦点做 DevEco 视觉走查
- 验收明细见[需求归档](docs/01-需求归档.md#6-验收标准与实测结果)；踩坑与验证方法见[经验总结](docs/02-经验总结.md)

## 开发

```bash
# 无头构建（不启动 IDE）
./gradlew buildPlugin

# 启动沙箱 IDE 调试（会弹出窗口，按需手动执行）
./gradlew runIde
```

代码结构：

```
src/main/java/com/zhaojian/basediff/
├── BaseDiffService.java          # 基点解析、diff 计算、自动刷新
├── state/BaseDiffState.java      # 项目级持久化（repo + branch → base）
├── ui/BaseDiffToolWindowFactory.java
├── ui/BaseDiffPanel.java         # 工具窗 UI（复用平台 diff 组件）
├── ui/BaseCommitPickerDialog.java
└── actions/                      # Git Log 右键与 Tools 菜单入口
```
