# GitDiffPlugin

Base Diff for Android Studio / DevEco Studio

顶部两个可搜索下拉框分别选择**基准分支**和**目标分支**，持续查看两个分支之间的累计 diff。目标分支默认为当前分支，此时右侧是当前工作区（含未提交改动）并可直接编辑；选择其他分支时右侧为该分支最新提交，只读。

## 解决的痛点

内置 Compare Versions / Compare with Branch 是一次性弹窗：

1. 要反复选择提交或分支，选择状态不持久；
2. 没有“当前工作区持续对比某个分支”的常驻视图；
3. 新提交到达或代码修改后视图被重置，无法边改边看。

本插件在**复用内置 diff 能力**的前提下补齐：

- 两个分支点选即比，不必每次勾选两个提交；
- 基准分支按仓库记忆，目标分支按「仓库 + 当前分支」记忆，切 tab、重启 IDE 不丢；
- 代码保存/输入后 350ms 防抖实时同步，且保持当前文件、滚动位置和选中改动；
- 全部文件可在工具窗内连续下滑，右侧可直接编辑并用 `>>` 回退单处改动。

## 产品范围

当前版本**只做分支对比**：不做提交级基点、不做提交历史选择、不做快速预设。基点的后续方案以后再单独讨论。

## 项目文档

- [需求归档](docs/01-需求归档.md)：背景与痛点、产品路线决策、功能范围、界面设计、验收结果与后续路线
- [经验总结](docs/02-经验总结.md)：工程脚手架、核心 API 正确用法、实机 bug 复盘、无扰验证方法论

## 功能

- **工具窗 Base Diff**：基准/目标两个可搜索下拉框（固定宽度，本地/远程分支完整名称）；多仓库时在「⋯」菜单切换
- **文件树悬浮抽屉**：默认收起，diff 占满宽度；顶栏「文件」或 `Alt+B` 展开，选中文件后自动收起，可「钉住」保持展开；宽度可拖拽并记忆；按目录分组、显示 M/A/D 与 `+/-` 行数、支持路径过滤；过滤框右侧「定位」按钮可展开并选中连续滚动当前显示的文件；超过 400 个文件自动扁平化
- **编辑器 / 变更列表 / Git Log 右键**：在编辑器代码、Commit/Changes 面板或 Git Log 历史提交的文件上右键「Base Diff」，直接用已保存的基准/目标分支打开工具窗并选中该文件（含已删除文件）
- **鼠标侧键**：工具窗内使用鼠标「后退/前进」键，在已查看过的文件 diff 之间前后切换（不影响编辑器光标历史）
- **撤销/重做**：右侧 diff 编辑支持 Ctrl/Cmd+Z 与 Ctrl/Cmd+Shift+Z，撤销内容同样自动写回工作区文件
- **内嵌 diff**：平台 `DiffRequestPanel`，带代码语法高亮（DevEco 中 ArkTS `.ets` 按 `ExtendTypeScript` 语言，AS 中暂无该语言插件）；双击文件可打开标准 Diff 窗口（并排/统一、忽略空白、前后文件导航等全部可用）
- **目标为当前分支**：对比基准分支最新提交 ↔ 当前工作区（含已暂存、未暂存和未跟踪文件）；右侧可直接编辑，`>>` 可回退单处改动，编辑/回退约 1 秒后自动写回文件（也可点「保存」立即写回）
- **目标为其他分支**：对比两个分支最新提交，右侧只读
- **唯一连续滚动视图**：工具窗始终使用平台 `CombinedDiffViewer`，所有文件按块连续向下滚动、按需懒加载；文件树点击/右键打开只在连续滚动中定位，右上角「重新加载」才会回到第一个文件；首次加载后任何刷新、编辑、切分支都保留当前位置；位置写入项目状态，IDE 重启后也回到上次文件，只有「重新加载」回到第一个
- **Git Blame 作者**：左右 diff 中间的分隔栏显示每行最后修改日期与作者（只显示名字，不含邮箱），按可见块异步计算并缓存；默认关闭，在 diff 编辑区右键菜单底部通过「Annotate with Git Blame」开启、通过「Hide Git Blame」关闭，选择全局记忆
- **紧凑界面**：顶栏单行布局，快照/刷新收进「⋯」二级菜单，无横幅占位；文件抽屉浮在 diff 上，不再需要拖动分割线
- **实时同步**：工作区文件保存或编辑器内输入后 350ms 防抖，把最新内容同步到已打开的 diff；新提交到达时更新列表和「N 个提交」提示，但当前 diff 与阅读位置保持不变；点击「刷新」或勾选「快照」完全手动
- **性能**：过滤输入 150ms 防抖、已加载 diff 使用 24 项 LRU 缓存、大变更集扁平化、超大文件不创建可编辑文档
- **失效检测**：基准/目标分支被删除时显示明确提示并引导重新选择
- **多仓库**：Android 多 module 多 Git root 时在「⋯」菜单切换仓库，并分别记忆分支选择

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

产物：`build/distributions/GitDiffPlugin-1.15.7.zip`

## 安装

Android Studio → Settings → Plugins → ⚙ → Install Plugin from Disk… → 选择上述 zip。

DevEco Studio 同样在 Settings → Plugins → Install Plugin from Disk… 选择该 zip；或解压到 `~/Library/Application Support/Huawei/DevEcoStudio26.0/plugins/` 后重启。

## 使用

1. 打开使用 Git 的项目；
2. 打开 `View → Tool Windows → Base Diff`，或在编辑器代码上右键「Base Diff（当前文件）」直接定位；
3. 选择分支：
   - 顶部「基准」下拉框选择左侧分支，默认优先建议当前分支的上游跟踪分支，否则回退到 main/develop/master；
   - 顶部「目标」下拉框默认当前分支；
   - 两个下拉框都支持输入搜索、单点选择。

目标为当前分支时，左侧是基准分支最新提交，右侧是你的当前工作区并可直接编辑；目标为其他分支时，两侧都是分支最新提交，右侧只读。

## 语义说明

- 目标为当前分支时使用 **基准分支最新提交..工作区** 的 diff；未跟踪文件按新增文件展示（遵循 `.gitignore`）。
- 目标为其他分支时使用 **基准分支最新提交..目标分支最新提交** 的 diff，右栏只读。
- 不做提交级基点，不提供双提交选择；后续版本再讨论基点能力。
- `since-build=261`、`until-build=262.*`，同一产物用于 DevEco Studio 261 与 Android Studio 262。

## 验证

- Plugin Verifier 1.411 指向本机 Android Studio 2026.2.2：**Compatible**（可动态启用/禁用）
- Plugin Verifier 1.411 指向本机 DevEco Studio 26.0.0.851（Platform 261）：**Compatible**
- 已在真实 AS 中走查：文件树与行统计、内嵌 side-by-side diff、持久化重启恢复、工作区模式（未跟踪文件、右侧编辑、`>>` 自动写回）；基点选择已在 1.6.0 移除
- 1.7.0：顶栏改为「基准分支 + 目标分支」双下拉（固定宽度、可搜索）；目标为当前分支时可编辑，其他分支只读；分支引用解析移出 EDT。Java 21 字节码、`since-build=261`、`until-build=262.*`，已用 DevEco 自带类路径编译，AS 262 实机启动加载成功
- 1.6.0：产品收敛为分支对比，移除基点/提交列表/快速预设；ArkTS 高亮、实时同步、阅读位置保持、全部文件连续滚动仍保留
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
├── BaseDiffService.java          # 分支解析、diff 计算、自动刷新
├── state/BaseDiffState.java      # 项目级持久化（基准分支 / 目标分支）
├── ui/BaseDiffToolWindowFactory.java
├── ui/BaseDiffPanel.java         # 工具窗 UI（复用平台 diff 组件）
├── ui/BranchPickerPopup.java     # 基准/目标分支可搜索下拉
└── actions/                      # Tools 菜单入口
```

---

## 文档

- [需求归档](docs/01-需求归档.md)
- [经验总结](docs/02-经验总结.md)
- [交接与当前进度（含诊断/构建/已知风险）](docs/03-交接与当前进度.md)
