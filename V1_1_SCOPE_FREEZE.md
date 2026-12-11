# AI 意大利语学习 App 1.1 — 范围冻结与交付定义

**状态基线：** 2026-12-11  
**工作分支：** `integration/v1.1-final`  
**功能代码基线：** `d95c0d19bb7bb927ba1b4929adc4781bbbc4792a`  
**新增进度独立性回归测试：** `d5f783a98775e4cc5bf605fab291f1f567167613`  
**交付目标：** 可在 ROG Phone 7（ARM64）实机安装验收的集成 Debug APK，必须包含原生语音 JNI/TTS 能力。

本文是 1.1 的范围控制文件。它冻结的是本次交付要做的功能边界，不是停止修复、测试或 UI 完善。新增想法先进入 1.2，不得在 1.1 收尾阶段不断扩张范围。

## 1. 项目最终目标

把现有 Android 应用交付成一款真正可使用的中文辅助意大利语学习工具，而不是只有页面和按钮的演示壳：

- 学习、聊天、词汇、课程、设置、模型管理、语音和备份等入口必须有真实逻辑；用户操作必须产生可见结果，并在需要时可靠持久化。
- 意大利语教学以中文解释为辅助，覆盖 A1–B2；优先提供高频词、常用句型、真实生活和餐厅场景、温和纠错与循序练习。
- 学习进度必须可信：课程阶段开始/完成、单元测验掌握、每日计划完成、词汇复习和错题记录分别管理，不能互相冒充。
- 离线语音链路必须可验证：模型下载/校验/恢复、离线识别、原生 TTS PCM 生成与播放各有独立验收标准。
- 本地数据默认可靠保护；学习备份只包含约定的学习数据，不把私人聊天历史混入备份。
- UI 达到统一、柔和、简洁、现代的质量，同时保留可访问性、状态反馈和实际交互。

## 2. 1.1 冻结范围 — 必须交付

### A. 核心学习与教学
- 中文/意大利语 AI 聊天和意大利语教学模式。
- A1、A2、B1、B2 学习等级；每日学习计划及 10/20/30 分钟目标。
- 高频词汇库、分类/等级信息、词汇复习调度、错词本和复习状态持久化。
- 课程单元、课程阶段、阶段前置条件、阶段完成记录、单元测验、掌握度和课程解锁。
- 日常表达、语法练习、情景角色扮演；课程内容与学习等级联动。
- 图片选择/扫描入口已有的识别与讲解流程：保留并修复实际路径，不在本轮扩展成完整图像编辑器。

### B. 语音与本地模型
- 中文、意大利语及混合语言的离线 ASR 工作流；下载校验、断点续传、取消、失败回滚和结果可编辑。
- 系统 TTS 与原生 ZONOS3/JNI TTS；意大利语真实 PCM 生成、PCM 完整性校验、AudioTrack 播放和取消/生命周期处理。
- 模型资产状态、下载/验证状态、设备内存与热状态等必要诊断。
- 不把大型模型权重打包进 APK；模型按需下载并校验。

### C. 数据、设置与可靠性
- 本地加密聊天/记忆和学习数据存储。
- 学习数据加密备份/恢复；明确排除私人聊天历史。
- 设置项必须可修改、保存、重启后恢复；权限流程必须能从拒绝恢复到授权。
- 任务取消、Activity 重建、后台/前台切换和错误状态必须有可恢复行为。

### D. UI 与交互
- 统一设计语言：柔和配色、圆角、清晰层级、简洁图标、合理触控区域。
- 聊天输入栏、工具入口、课程、词汇、设置、模型管理和诊断页完成实际交互检查。
- 每个已纳入范围的控件都必须有真实回调、状态反馈和必要的持久化；不接受静态占位页。

## 3. 明确不纳入 1.1（冻结到 1.2 或以后）

- 用户账号体系、云端账号绑定、自动跨设备同步和在线学习档案。
- 新社交功能、社区、排行榜、分享广场、订阅/支付体系。
- 新增与核心学习/语音验收无关的大型功能模块。
- 训练专属基础模型或微调专属教师模型；当前 AI 教师维持现有模型/API + 教学提示词路线。
- 神经向量数据库式记忆检索；当前本地检索能力按现有实现验收。
- 音素级发音评分、专业口语考试评分；现有影子跟读/文本匹配不宣传为音素级评测。
- 将大型模型权重或语音模型权重直接内置到 APK。
- 生产发布签名和商店上架。本轮产物是可实机测试的 Debug APK，不得称为正式生产版。

## 4. 当前进度（以基线提交为准）

### 已有实现 / 已进入代码
- A1–B2 课程与词汇基础、学习等级联动、词汇复习和错题逻辑。
- 每日计划的任务完成记录、每日连续学习统计和加密存储。
- 课程阶段开始/完成记录、前置条件、课程测验掌握度与解锁记录。
- 原生 TTS JNI 调用链和 PCM 纯 Kotlin 校验规则；JNI 对非有限 PCM 输出做失败处理。
- ASR 下载恢复/回滚、模型资产管理和多项资源取消保护。
- 本地加密记忆、学习备份/恢复和设置持久化路径。
- Android 标准构建与 ARM64 原生构建工作流、构建触发冻结规则。

### 最近完成的可靠性修复
- AI 课程回复和阶段开始标记改为同一次加密存储写入，避免“课程已开始但回复没有保存”。
- 新增回归用例覆盖正常持久化、过期课程草稿、乱序阶段和空回复。
- 最新分支提交：`d95c0d19bb7bb927ba1b4929adc4781bbbc4792a`。

### 尚未证明通过
- 最新提交上的完整 JVM 单元测试。
- 最新提交上的 Android API 34 instrumentation。
- 最新提交的标准 Debug APK 构建和包体检查。
- 最新提交的 ARM64 原生 Debug APK 构建、JNI/ELF 检查和 SHA-256。
- ROG Phone 7 实机安装、权限、设置持久化、ASR 下载与识别、意大利语 JNI PCM 生成及可听播放、取消/热状态/内存压力。
- OCR/图片 AI 流程、备份恢复和全屏 UI 路径的实机验收。

**重要：** 功能代码基线之后又提交了范围冻结文档和一项“每日计划与课程阶段进度互不串写、重启后分别恢复”的 instrumentation 回归测试。该新增测试目前仅提交，尚未运行；本轮提交也没有触发新的 push 构建。源码存在和测试已编写不等于测试已运行，更不等于 APK 已生成或实机通过。

## 5. 验收顺序与通过标准

1. **范围收口：** 只修复 1.1 范围内的功能缺陷、数据一致性、交互和 UI；新增需求登记到 1.2。
2. **源代码审查：** 检查核心流程、异常分支、权限、存储、取消和 UI 回调；新增缺陷必须有回归测试。
3. **课程与数据回归：** 分别验证每日任务、课程阶段、课程测验、词汇错题；退出/重建后恢复正确。
4. **标准 Android Gate：** 当前冻结提交运行完整 JVM suite、标准 APK 完整性检查和 API 34 instrumentation。
5. **ARM64 Native Gate：** 生成并检查 `personal-ai-native-tts-debug-apk`，确认 JNI/ELF ABI、APK 完整性、模型权重未内置并记录 SHA-256。
6. **ROG Phone 7 Gate：** 实机安装并逐项验证启动、权限、设置、学习流程、离线 ASR、原生意大利语 TTS 真实生成和可听播放、取消/生命周期、备份恢复、RAM/温度。
7. **交付：** 提供准确的 APK、源提交 SHA、APK SHA-256、CI 测试报告和未通过/未测项目清单。Debug APK 仅供测试。

标准构建与 ARM64 原生构建在集成验收点启动；遵守 `DEVELOPMENT_RULES.md` 的串行 Gradle 打包与原生准备并行规则。普通提交不得自动构建 APK，不为触发 CI 制造空提交。

## 6. 冻结执行规则

- 不再加入 1.2 功能；除非修复 1.1 交付阻断问题，否则不扩张功能面。
- 优先级：崩溃/数据丢失/错误进度 > 核心按钮无响应 > 语音/模型链路 > 权限和设置恢复 > UI 完整度与一致性 > 非阻断优化。
- 每个功能必须标注：已实现、源码审查、单元测试、CI 构建、模拟器验证、实机验收；不能跨级宣称通过。
- 已通过的测试只在输入文件、依赖、工具链和测试配置均未变化时复用，并记录其提交 SHA。
- 最终交付只以最新冻结提交的验证结果为准；历史提交的绿色构建不能替代最新提交验收。
- 用户提出的新想法先记录为 1.2，不在 1.1 收尾阶段插入开发。

## 2026-12-12 — current integration status reconciliation

This snapshot supersedes the older progress snapshot above; the frozen 1.1 scope and delivery definition remain unchanged.

- Audited application-source head: `d74f45d545b43366b26a2be73ef2c3dfa06e79d3` on `integration/v1.1-final`.
- This audited head is 30 commits ahead of the previously recorded functional baseline `d95c0d19bb7bb927ba1b4929adc4781bbbc4792a`. The intervening work includes UI refinements to the learning dashboard, curriculum map, vocabulary browsing/search/detail, vocabulary quizzes/results, mistake review, daily study plan and lesson workspace; learning-progress and backup consistency tests; ASR install cancellation during resource-gate handoff; DownloadManager state-preservation fixes; and TTS asset verification when a DownloadManager row is missing.
- The latest TTS recovery change calls the normal asset size/SHA verification path before discarding a persisted transfer ID when its DownloadManager row is absent. This is source-reviewed only; no latest-head runtime result is implied.
- The ASR resource-gate cancellation path now distinguishes a queued request from a request whose lease has been granted but whose main-thread handoff has not yet started. The caller closes the granted lease before allowing the install to proceed when cancellation wins. Source and unit-test definitions exist; latest-head execution remains pending.
- Visible-UI instrumentation currently covers selected Tools/Settings controls and persistence. OCR instrumentation covers bundled Italian Latin text recognition and blank-image handling. These focused tests do not establish that every screen and every control in the frozen UI scope has been exercised.
- Current-head evidence check: no `push` or `workflow_dispatch` run is associated with the audited head. Full JVM, API 34 instrumentation, standard APK, ARM64 native APK and ROG Phone 7 acceptance remain pending.
- Next work remains within 1.1: complete source/interaction review by screen family, close high-priority reliability gaps with regression coverage, then run the documented standard/native integration gates in their required order. No 1.2 feature expansion is authorized by this status update.
