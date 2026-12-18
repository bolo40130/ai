# AI 意大利语教学 App 1.1.1 — 完善与迭代计划

**状态：** 开发计划已冻结，按阶段实施；不是完成声明。  
**基线分支：** integration/v1.1-final  
**基线提交：** c374530dc2fe503b21210369b152a070d8294643  
**迭代分支：** feat/v1.1.1-gemini-groq-router  
**目标设备：** ASUS ROG Phone 7，Android 15，ARM64  
**目标产物：** 集成、可安装的 ARM64 Native Voice/TTS Debug APK；生产签名另列发布门槛。

## 1. 1.1.1 产品目标

在不破坏 1.1 已有课程、词汇、复习、图片学习、离线语音、加密数据和设备模型管理能力的前提下，把应用完善为一款日常可用、界面统一、云端与离线协同的中文辅助意大利语学习工具。

1.1.1 的重点不是堆叠新功能，而是：
- 修复真实使用中的缺口，确保入口、按钮、设置和状态都有效。
- 用一个运行在手机本地的 AI Router 统一管理 Gemini、Groq 和本地 Qwen3-0.6B。
- 以用户确认的聊天页面示意为全应用美术方向：浅蓝/淡蓝主色、白色圆角卡片、柔和留白、清晰分组、简洁状态和少量说明；原先绿色主题整体废弃。
- 把课程质量、词汇覆盖、OCR、ASR、TTS、数据保护和设备资源管理纳入同一套验收。
- 最终交付一个经过 CI、APK 完整性检查和 ROG Phone 7 实机验证的 ARM64 测试 APK；不把 Debug APK称为生产发布版。

## 2. 冻结的 AI 架构

**手机本地 Router + Gemini 主力 + Groq 备用 + 本地 Qwen3-0.6B 离线兜底。**

- 所有教学入口只调用本地 Router 的统一接口，不直接绑定某个供应商客户端。
- 默认优先 Gemini；Gemini 失败、限额或不可用时，在 Groq 已配置且允许使用的前提下切换 Groq。
- 云端均不可用、用户关闭云端或设备离线时，回退本地 Qwen3-0.6B。
- UI 必须显示实际执行模型、请求状态、切换原因和最终结果来源；禁止把本地结果伪装成云端结果。
- Gemini/Groq 的个人 API Key 由用户明确录入并使用 Android Keystore 加密保存；不得写入源码、BuildConfig、APK 常量、日志、崩溃报告或备份。必须向用户说明：Keystore 保护静态存储，但无法保证在已 root、被调试或被恶意注入的设备上阻止运行时密钥提取。
- 不得在用户未明确启用云端前上传消息；不得未经确认触发可能计费的调用。
- Gemini 免费层存在内容用于改进 Google 产品的条款；首次启用免费层必须单独、明确告知并征得同意。付费层虽声明内容不用于产品改进，但可能产生费用。
- Groq 推理默认不保留客户内容，但可靠性/滥用监控可能临时保留部分输入输出；必须向用户说明，可在 Groq 账户侧启用 ZDR。
- “自动托管云端”仅作为可扩展接口：只有在服务真实部署、隐私/费用/授权/可用性验收完成后才允许在 UI 中启用。当前不得显示虚构的托管在线状态，也不要求用户部署服务器。
- DeepSeek、Cloudflare Workers AI、OpenRouter、OpenAI API/Realtime 不属于 1.1.1 当前模型入口。旧代码仅可在迁移期间作为兼容性参考，不能继续成为活动调用链。

## 3. 查漏补缺清单

### A. AI 路由与云端安全
- [ ] 定义统一请求/响应/流式事件/取消/错误类型；教学页面不直接依赖 Gemini 或 Groq SDK。
- [ ] Gemini、Groq 分别实现独立适配器，统一超时、SSE/流式拼接、错误映射和请求大小限制。
- [ ] 实现有界故障转移：主力失败后最多尝试一次备用云端，再回退本地；避免无限重试和重复计费。
- [ ] 如果主模型已向用户显示部分流式内容，必须清理/明确标记并重新开始备用请求，不能把两个模型的片段无提示拼接成一条答案。
- [ ] 对 401/403、429/额度、网络超时、5xx、取消、空响应、解析失败分别处理；保留草稿和可恢复状态。
- [ ] 对每家供应商分别测试真实推理，而非只测试 Key 格式或 HTTP 可达。
- [ ] 只在供应商返回权威 usage 数据时展示 token 用量；不把本地字符数伪装成 token 或剩余额度。
- [ ] 默认不发送长期记忆、阶段总结、词库、语音样本、speaker embedding、备份文件；图片只在用户明确发起图片教学时发送。
- [ ] API Key 支持遮蔽显示、粘贴、验证、替换、删除；密钥变更后清除旧连接状态。
- [ ] 设置页说明本地 Keystore 加密的保护边界：不能抵御已 root/被调试设备上的运行时提取；需要更强密钥隔离时必须另行部署受保护的服务端代理。
- [ ] 云端模式明确告知发送内容、供应商和可能产生的费用；Gemini 免费层数据改进条款单独取得同意；Groq 默认保留策略/ZDR 状态说明；云端关闭后立即停止新请求。
- [ ] Gemini 与 Groq 的启用、付费使用许可和数据处理同意分别记录；未同意某个供应商时，不允许 Router 自动切换到该供应商。
- [ ] 迁移旧 Cloudflare/DeepSeek 设置时，明确忽略旧供应商偏好；不得悄悄把旧凭据转发到新供应商。

### B. 意大利语教学完整性
- [ ] 审查 A1–B2 课程的教学深度、顺序、语法、词汇、固定表达、练习和真实场景；现有 32 课是课程骨架，不自动等于完整课程。
- [ ] 建立课程内容到词库的动态覆盖检查，确保每课必学词和表达可查询、可收藏、可复习。
- [ ] 高频词与高频句型按 CEFR 等级、主题和使用场景组织；优先餐厅工作、购物、交通、住房、医疗沟通和日常社交等实用语境。
- [ ] 错题、已掌握、待复习和学习进度分别持久化；答题错误进入对应错题/复习流程，不重复计数。
- [ ] AI 解释遵循中文解释 + 意大利语原文/例句 + 关键词 + 可实际使用的练习；根据 A1–B2 难度控制表达。
- [ ] AI 生成的词义/例句要允许用户确认或修正；不把不确定的生成内容直接当作权威词典数据。
- [ ] 检查每日计划、课程解锁、测验掌握度、词汇复习之间的数据边界，防止互相串写。

### C. 图片/OCR 学习
- [ ] 拍照、相册选择、裁剪/旋转、OCR、AI 解释、结果复制和加入词库形成完整闭环。
- [ ] OCR 原文与 AI 推测分开显示；低置信度内容提示核对，不把错误识别包装成确定答案。
- [ ] 图片方向、压缩、大小限制、网络失败、取消和重复提交都有明确反馈。
- [ ] 权限支持完整授权、有限授权、拒绝后再次授权等 Android 实际路径。
- [ ] OCR 识别到的词汇进入词库前去重，并保留来源上下文。

### D. 语音与本地模型
- [ ] 离线 ASR：模型下载、SHA-256、断点续传、取消、校验失败恢复、中文/意大利语/混合语言识别、编辑识别结果。
- [ ] 原生 TTS：speaker embedding 解密、JNI 加载、真实意大利语 PCM 生成、PCM 校验、AudioTrack 播放、停止/取消和生命周期。
- [ ] 系统 TTS 与原生 TTS 的切换状态真实可见；不能以系统 TTS 成功代替原生 TTS 验收。
- [ ] 设备诊断使用普通用户能理解的状态：内存压力、温度/热状态、模型是否驻留、当前占用任务、单键性能测试和可执行建议。
- [ ] 模型按需加载/释放；聊天、ASR、TTS、speaker encoder 遵循统一资源闸门，禁止相互抢占导致崩溃。
- [ ] 记录模型下载和推理失败原因；不把“已下载”显示为“已加载”或“可用”。

### E. 数据、隐私与可靠性
- [ ] 设置修改后立即保存，重启后恢复；迁移旧设置有默认值和回滚策略。
- [ ] 学习数据备份/恢复可验证完整性；备份不包含 API Key、私人聊天历史、语音样本或 embedding。
- [ ] 本地聊天、长期记忆、学习数据和 API 凭据分清存储边界；删除功能说明实际删除范围。
- [ ] 网络请求支持取消、超时、生命周期销毁和重复点击保护；错误不丢失用户输入。
- [ ] 无网/限额/密钥错误时仍可使用本地学习和本地模型。
- [ ] 日志和诊断信息不得记录原始密钥、完整私人提示词、语音内容或图片内容。

### F. 美术 UI 与交互
- [ ] 将已认可的 AI 设置页示意作为全应用视觉基准，而非只美化一个页面。
- [ ] 统一背景、卡片、边框、圆角、间距、字体层级、图标线条、按钮高度、状态色和弹窗样式。
- [ ] 逐页检查聊天、学习首页、课程、词库/错题、图片学习、语音、模型管理、设备状态和设置。
- [ ] 聊天输入框必须随键盘上移；发送按钮蓝色、图标居中；复制/朗读使用简洁线条图标；消息操作触控区域充足。
- [ ] 页面必须具备加载、空状态、成功、失败、禁用、处理中和无权限状态；状态变化能被用户理解。
- [ ] 优先使用简洁图标和短标签，避免大段说明、过多 emoji、默认 Android 按钮和拥挤布局。
- [ ] 触控区域至少 44–48dp，支持 TalkBack/contentDescription、字体缩放、窄屏滚动和键盘焦点。
- [ ] 美术验收基于真实运行页面截图和交互，不以设计 token 已存在或静态 mockup 作为完成证据。

## 4. 视觉设计方向

详细规范见 docs/UI_DESIGN_SYSTEM_V1_1_1.md。全应用统一采用浅蓝/淡蓝基调：淡蓝背景、白色圆角卡片、蓝色主色和聊天发送动作、深蓝灰文字、低饱和语义状态色。原先浅绿/深绿主题不再使用。减少硬边框和厚重按钮，保留清楚的层级与足够留白。全局统一但各页面按任务组织，不强制每个页面都套同样的大卡片。

## 5. 阶段与验收门槛

### 阶段 0 — 基线与现状审计
- 核对分支、提交、工作流、已有代码、测试和设备验收证据。
- 标注旧 Cloudflare/DeepSeek 调用链、设置存储和 UI 入口。
- 对每个功能标记：已实现、静态审查、单元测试、CI 构建、模拟器验证、ROG Phone 7 实机验证。
- 不重复运行未受影响且证据完整的测试。

### 阶段 1 — 规范与设计系统同步
- 完成本计划、架构文档、UI 设计规范、开发规则和最终审计清单同步。
- 先完成可复用的视觉组件/状态组件，再按页面族实施，不进行无目标的全量重写。

### 阶段 2 — 本地 AI Router 与 Gemini/Groq
- 定义供应商无关接口和路由状态机。
- 完成 Gemini/Groq 适配器、Keystore 凭据存储、设置 UI、真实推理测试、限额与错误处理。
- 接通本地 Qwen 兜底并验证真实来源标记。
- 删除活动 UI 中旧 Cloudflare/DeepSeek 入口；保留安全的数据迁移行为。

### 阶段 3 — 教学闭环与 UI 完善
- 优先完善聊天、AI 设置、学习首页、课程、词库/错题、OCR、语音和模型状态页。
- 完成 A1–B2 课程与词库覆盖检查、错误反馈、空状态和持久化。
- 每批 UI 变更做对应页面交互检查，不为每个小样式改动触发完整 APK 构建。

### 阶段 4 — 可靠性与性能整合
- 处理模型互斥、取消、生命周期、后台恢复、网络中断、重复请求和内存/温度压力。
- 执行受影响模块测试及必要回归；保留不变模块已有通过证据。

### 阶段 5 — 集成验证与 APK
- 在功能/UI 批次完成后，按 DEVELOPMENT_RULES.md 串行运行完整 JVM、API 34 instrumentation、标准 APK 与 ARM64 native APK 门槛。
- 检查包名、ABI、JNI ELF、权限、依赖声明、SHA-256、签名和 artifact 对应提交。
- 不重复执行相同的 Gradle 构建；依赖仓库 429 视为外部基础设施问题，不误判为应用代码失败。

### 阶段 6 — ROG Phone 7 实机验收
- 安装/升级、聊天键盘避让、消息复制/朗读、Gemini 推理、Gemini→Groq 故障转移、双云失败→Qwen、云端关闭/离线。
- 设置保存和重启恢复；API Key 不进入日志/备份。
- ASR 下载/识别、TTS JNI/真实 PCM/可听播放、OCR、学习闭环、备份恢复。
- 观察 RAM、热状态、长时使用、任务取消和前后台切换。
- 只有用户或真实设备测试证据通过后，才能标记实机验收完成。

## 6. 1.1.1 不做的事

- 不增加第三个云端供应商；不加入 DeepSeek、OpenRouter、OpenAI API/Realtime。
- 不为尚未部署的托管服务伪造自动可用状态。
- 不做全双工实时语音、C1/C2 课程、社交/订阅/账号同步和与意大利语学习无关的大型功能。
- 不为美术而替换已工作的核心流程，不用静态页面代替真实功能。
- 不把 Debug APK 宣称为生产发布版。

## 7. 完成定义

1. 所有纳入范围的入口可用，所有可见设置能保存并恢复。
2. 本地 Router 的三个执行路径和实际失败转移可被测试与界面观察。
3. 云端隐私/费用提示、密钥安全和本地回退符合本计划。
4. A1–B2 学习、词库、复习、OCR、ASR、TTS 和设备状态完成各自验收。
5. UI 页面族达到统一视觉规范并完成真实交互检查。
6. 最终 ARM64 Native Voice/TTS Debug APK 与提交 SHA、artifact run、APK SHA-256 一一对应。
7. CI、模拟器、实机三种证据分开记录；没有通过的项目明确列为待验收。


## 8. 官方 API 约束（实施前复核）

- Gemini 原生 REST 使用 streamGenerateContent 的 SSE 流式接口，通过 x-goog-api-key 请求头认证；当前拟定的初始模型为 gemini-3.8-flash，实际启用前仍须以该 API Key 可访问的模型列表/真实推理结果为准。
- Groq 使用 POST /openai/v1/chat/completions，Authorization: Bearer API Key；当前拟定的备用模型为 openai/gpt-oss-20b。不要继续使用已进入弃用/关闭周期的 llama-3.3-70b-versatile。
- Gemini 与 Groq 的模型 ID、限额和定价可能变化。模型 ID 应集中管理，不散落硬编码；真实连接测试必须执行一次最小推理。
- Gemini 免费层内容可能用于改进 Google 产品；Groq 默认不保留推理数据，但可靠性/滥用调查可能临时留存。设置页必须逐供应商解释并取得同意。
- Groq Developer tier 需要付费方式并按用量计费；免费层限额与开发者层限额不同。应用不得自动升级账户、开启付费层或假定免费层永久免费。


## 9. Execution log

### 2026-12-13 — baseline audit and specification synchronization

**Completed**
- Confirmed integration baseline c374530dc2fe503b21210369b152a070d8294643 and created the isolated 1.1.1 branch from that exact commit.
- Reviewed the real MainActivity implementation, AppDesignSystem, Cloudflare credential/client code, managed DeepSeek client/policy, and current product/acceptance documents.
- Confirmed the source is still on the legacy route: the Tools screen exposes DeepSeek controls; Cloudflare controls are hidden; the chat dispatcher selects managed DeepSeek or Cloudflare before local inference; image requests are currently gated to the DeepSeek route. These are implementation facts to migrate, not already-fixed behavior.
- Added this 1.1.1 plan and the shared UI design specification.
- Replaced the legacy Cloudflare architecture document with the local-router/Gemini/Groq/Qwen target.
- Synchronized DEVELOPMENT_RULES.md, docs/PROJECT_V1_1_SCOPE.md and FINAL_AUDIT_CHECKLIST.md.
- Added provider-specific privacy and billing consent gates after reviewing the current official Gemini and Groq documentation.

**Latest documentation commit:** dcccc863672ed47b1bf6e340ecc3aa28ade88330

**Not yet completed**
- No Gemini or Groq provider code has been added or connected to chat.
- No local router has been implemented in application source.
- No AI settings UI migration or app-wide visual screen changes have been implemented yet.
- No application source code was changed in this documentation batch.
- No build, unit test, instrumentation test or device test was run for this documentation-only batch. Previous passing APK workflows remain evidence only for their own recorded source commit.

**Next implementation batch**
1. Add encrypted Gemini/Groq provider settings and independent consent state.
2. Implement provider-neutral streaming clients and local router with bounded failover.
3. Replace the active DeepSeek/Cloudflare chat dispatch and remove the legacy consumer controls.
4. Add router/provider unit and fake-transport regression tests before the next integration build.
5. Apply the approved UI design to the real AI settings screen, then continue by screen family.


- **密钥保护边界：** Android Keystore 加密可保护本地静态存储，但 BYOK 客户端必须在运行时使用 API Key，因此无法对已 root、被调试或被注入的设备承诺密钥绝对不可提取。1.1.1 个人使用路径接受该边界并清楚告知；服务端代理是后续可选安全升级，不在当前版本伪装成已部署能力。


## 10. 用户确认的视觉方向变更（2026-12-13）

用户明确选定此前聊天页面示意的视觉风格，并要求废弃之前的绿色方向。1.1.1 以浅蓝、淡蓝、白色和蓝灰文字为全应用基础。AppDesignSystem.kt 的全局主题 tokens 已同步调整；所有真实页面仍需逐批迁移并进行截图/交互验收。


## 11. 用户进一步确认：示意图复刻方向与免费优先策略（2026-12-13）

### 美术执行标准
- 用户确认此前展示的聊天页面示意图作为全应用美术参照；不是只借用配色，而是整体沿用其轻盈、柔和、简洁的视觉气质：浅蓝/淡蓝页面底色、白色圆角内容卡片、蓝色主操作、蓝灰文字、克制的边框与阴影、舒适留白、简洁线性图标和清晰层级。
- 聊天页面是主视觉基准；学习首页、课程、词库/错题、OCR、语音/模型状态、AI 设置和通用设置都应迁移到同一设计语言，同时按各自任务保留合适布局。
- 不做“只把旧界面染成蓝色”的表面改版；逐页调整卡片层级、控件密度、圆角、间距、图标、状态和交互反馈。不得破坏现有功能。

### 个人应用的成本原则
- 采用免费优先（free-first）策略，不以复杂的多供应商编排或持续在线为目标。
- Gemini 免费额度优先；遇到明确的 429/RESOURCE_EXHAUSTED/配额耗尽时，不立即重复请求 Gemini，记录限额状态并暂停该供应商，等待其额度刷新或用户主动选择可用备用服务。
- 只有用户已单独启用 Groq、接受其数据处理说明并确认允许作为备用时，才可在 Gemini 配额耗尽/不可用时切换到 Groq。
- Groq 配额耗尽时同样暂停 Groq 请求，不自动升级付费层、不自动开启付费、不进行无上限重试。显示等待刷新/检查备用服务的明确状态。
- 若云端均不可用，按既定策略使用本地 Qwen（已准备就绪时）；否则保留输入并明确提示等待额度刷新或配置备用服务。
- 不得声称能精确知道免费额度刷新时间或剩余量，除非供应商提供权威数据；不得通过反复试请求探测额度。
- 所有可能产生费用的路径必须由用户明确启用并单独确认。任何故障转移都不得绕过供应商级别的同意和费用确认。


### 2026-12-13 — pale-blue native resource cleanup

**Completed**
- Inspected MainActivity.kt: no direct hexadecimal color literals were found in the main activity; the screen code references shared AppDesignSystem tokens extensively. This is a source scan only, not proof that every screen visually matches the reference.
- Found and replaced the remaining legacy green Android platform theme/dialog accents and green window background in app/src/main/res/values/styles.xml. Commit: e4e2ebcf85493c901edc7a96e47644ec60232fe0.
- Replaced legacy green/green-grey tints in the microphone, plus, copy and volume drawable resources with the approved blue/blue-grey palette. Commits: b4b120bf3a018e018dc93c2d72fd434d480f4051, e833a44e234e1e6416f1634c8fe36995cc12bec8, d27c98b9fb15d9fdf29691974b7bf52002c57b9a, 572bf45bf7504e8250808c81701ad34438155fe3.

**Not yet completed / validation**
- Other screen families still require visual review and interaction checks against the approved chat reference.
- No build, unit test, instrumentation test, screenshot review or physical-device test was run for these resource-only changes.


### 2026-12-13 — screen palette cleanup follow-up

- Added the shared `progressTrack` pale-blue token (`#668EBBE6`) and replaced all three remaining hard-coded green progress-track colors in curriculum, lesson and learning-dashboard UI. Commits: 04dcc1015c9dcf1467036f3c38dfd6986e4576a7, fd65d0a638d349b57fa6cd1155301aaddfcf28ea.
- Re-scanned `MainActivity.kt`: no remaining hexadecimal color literals. The screen code continues to use shared `AppDesignSystem` tokens for its colors; semantic success/warning/error colors remain intentionally distinct.
- Re-checked Android theme and the six shared drawable resources: the old green brand tints are gone from the audited files. The remaining green-like success color is a semantic status color, not the app brand.
- This is source-level cleanup only. It does not certify the full app visually; required emulator/ROG Phone 7 screenshot and interaction acceptance remains pending.

### 2026-12-13 — development handbook and regression policy

**Completed**
- Added Sections 11–12 to DEVELOPMENT_RULES.md as the canonical rules for integration regression, test evidence reuse, change-impact gates, periodic goal review and handbook maintenance.
- Confirmed the rule update is committed as 6546d0b7a38276e66cb2513e863f403e450e7719 on feat/v1.1.1-gemini-groq-router and verified both sections are present in the repository file.
- PR #138 remains open as Draft against integration/v1.1-final; no merge was performed.

**Current review notes**
- CloudProviderSettingsActivity currently enforces separate provider consent and free-tier confirmation before enablement or live inference testing; quota recovery is explicitly user-confirmed and does not send a probe request.
- MainActivity routes through the provider-neutral policy, retains image requests for Gemini only, restricts Gemini→Groq failover to zero-output text failures with independent Groq eligibility, and restores the user's message on terminal failure/cancellation.
- These are source-review observations only. They do not prove live provider availability, full cross-module integration, visual acceptance or ROG Phone 7 behavior.

**Next work**
- Continue targeted source review of router policy, credential-store persistence/crypto, provider client cancellation and quota classification, plus the relevant unit tests.
- Then complete the remaining UI screen-family review and integration impact matrix before the single planned final validation checkpoint.

### 2026-12-13 — cloud router and credential security audit follow-up

**Source review completed**
- Reviewed `CloudAiRouterPolicy.kt`, `CloudProviderCredentialStore.kt`, `CloudTutorProviderClient.kt`, `CloudProviderSettingsActivity.kt`, the cloud router/client JVM tests, and the MainActivity dispatch/failover/fallback path.
- Confirmed the router tests cover Gemini priority, independent Groq opt-in, no Groq promotion when Gemini is unconfigured, image exclusion, free-tier confirmation, quota pause, both-cloud-blocked local fallback and explicit no-provider state.
- Confirmed fake-transport tests cover Gemini/Groq authentication headers without putting keys in URLs, SSE parsing, Gemini hidden-thought filtering, HTTP 429 quota classification, no silent retry and the failover `cancelPrevious=false` edge.
- Confirmed credential storage uses an app-private AtomicFile encrypted with AES-GCM and an Android Keystore key; missing Keystore key does not silently generate a replacement while decrypting existing ciphertext. Provider consent, free-tier confirmation, enablement and quota blocks are independent.

**Coverage gap / acceptance gate**
- There is no dedicated `CloudProviderCredentialStore` JVM test in the current test source directory. Android Keystore behavior cannot be established by the existing pure policy/transport tests. Added explicit device acceptance cases to `FINAL_AUDIT_CHECKLIST.md` for save/restart, independent replace/delete, first-run consent defaults, revocation, corrupted ciphertext, missing/invalidated Keystore key and quota-pause persistence.
- Source review is not a substitute for Android Keystore device tests or a real Gemini/Groq inference test. These remain open; no new build was started because this batch changed documentation only.

**Next smallest work batch**
- Continue screen-family UI review and interaction-impact mapping; then decide whether to add an Android instrumentation test harness for credential persistence or rely on the explicit ROG Phone 7 acceptance sequence. Do not start a full regression build until the planned integration checkpoint.

### 2026-12-13 — credential recovery path hardening

**Finding and fix**
- Targeted source review found that a corrupted credential ciphertext or missing/invalidated Android Keystore alias could be swallowed by `refreshStatuses()` and displayed as “未配置”; per-provider deletion also needs to decrypt the shared credential file first, so it could fail in the same recovery scenario.
- Updated `CloudProviderSettingsActivity.kt` to surface the credential-read failure and provide a clearly destructive, confirmation-gated “重置全部云端配置” action. It invokes the existing `CloudProviderCredentialStore.clearAll()` to delete the encrypted credential file, reset provider preferences/consents/quota pauses and remove the Keystore alias, then returns the UI to disabled/unconsented defaults.
- Code commit: `adfe5a6e0c92f3449bce39de269f9b165cebaece`. The file was fetched again from the branch and the reset action, handler and credential-error branch were verified present.

**Validation status**
- This change is Kotlin UI/recovery logic only; no JNI/CMake/native inputs changed. No new ARM64 build was started.
- No new Debug build or unit test was run in this development batch. The changed code still requires the single planned integration JVM/Debug gate and on-device recovery verification. Do not treat source inspection as runtime acceptance.



### 2026-12-13 — pale-blue screen-family source audit

- Re-inspected the main navigation, learning home, tools grouping, curriculum map, lesson workspace, unit quiz, vocabulary notebook/search/review queues, course-quiz mistakes, learning dashboard, daily study plan and chat composer against `docs/UI_DESIGN_SYSTEM_V1_1_1.md`.
- Confirmed the learning and tools homes use actual card hierarchy and grouped controls rather than a background-only recolor; curriculum, vocabulary and review screens reference the shared pale-blue tokens.
- Re-scanned `MainActivity.kt`: no hard-coded hexadecimal colors or legacy green brand references remain in that source. Semantic success/warning/error colors remain intentional.
- No functional or visual defect was confirmed in this source-only pass, so no speculative UI code change was made.
- Updated the UI design document with the reviewed screen families and explicit remaining acceptance work. Documentation commit: `053ea5f33534fedc99efd91866c60550dc3bdb10`.
- Runtime screenshots, dynamic-state inspection, TalkBack and ROG Phone 7 interaction/keyboard acceptance remain pending. OCR result, voice/model runtime states and AI provider settings still need focused cross-state review.
- No APK build or test was started; this batch changed documentation only and remains within the agreed develop-first / single integration-validation workflow.


### 2026-12-13 — OCR transcription visibility fix

**Finding**
- The image path ran device-side offline OCR and included the complete recognized text in the Gemini tutor prompt, but the visible chat history only displayed the image prompt. Learners could not directly compare the OCR transcription with the source image, contrary to the OCR screen-family requirement.

**Source fix**
- Updated `MainActivity.kt` so the outgoing image message also displays a clearly separated “本地 OCR 原文（供核对，非 AI 结论）” section when OCR text is available.
- The visible preview is capped at 1,200 characters with an explicit truncation note; the complete OCR text remains unchanged in the model prompt. The fix does not change image upload authorization, Gemini-only image routing, OCR execution or retry behavior.
- Code commit: `6d41c0b518a10a9ffd782b117ec493abdd487b30`. The updated source lines were fetched back and verified.
- UI specification clarification commit: `e951ff140a4b9bb309784e40b2486687a199cfb6`.

**Validation**
- Source-level verification only. No APK build, unit test or device test was run for this Kotlin UI change; validate at the single integration JVM/Debug checkpoint.
- Device acceptance should verify: OCR success displays the separate text section; OCR-empty/failure does not show a misleading section; long OCR text shows the truncation note while full text still reaches the tutor; replacing/removing the image does not show stale OCR from a previous image.


### 2026-12-13 — live device-health snapshot refresh

**Finding**
- The device-performance panel described memory, thermal state and model residency as real-time, but its snapshot was refreshed only on initial display and when the user manually tapped Refresh. Values could become stale while the panel remained open.

**Source fix**
- Added a 3-second refresh loop while the performance dialog is visible. It reuses the existing `captureModelDeviceSnapshot()` / `renderSnapshot()` path and removes its callback when the dialog is dismissed. Dismissing the panel still requests cancellation of an active performance probe as before.
- Code commit: `1f57b2e4a90dbeeee364a191a7746041717aabbc`; fetched-back source confirms the periodic callback and dismissal cleanup are present.

**Validation**
- Source-level verification only; no APK build or tests were started. The change is Kotlin UI lifecycle logic and will be validated at the agreed integration JVM/Debug checkpoint.
- Device acceptance: leave the panel open while loading/unloading Whisper or TTS, verify model residency updates within one refresh interval; background/dismiss the panel and verify refresh stops without leaking callbacks or changing model state.


- Follow-up guard in commit `b21905e8d8474d2c75567a8b1872431c25faa204`: periodic device refresh now calls `renderSnapshot(updateReport = false)`. This prevents a live status refresh from overwriting the one-tap test's in-progress messages in the report card. The normal initial/manual refresh still restores the last saved report. Source fetched back and verified; build/test remains deferred to integration.


### 2026-12-13 — release resident ZONOS3 weights on background

**Finding**
- Lifecycle review confirmed that `onStop()` stopped playback and cancelled queued speech, while Whisper was explicitly released after any active decode. However, an already-loaded ZONOS3 runtime could remain resident in process memory for the entire background interval. This retained the largest local voice runtime even though no background speech could run.

**Source fix**
- Added a background TTS-eviction request using the process-wide `AppWorkGate.Task.EXCLUSIVE` lease. It waits for active synthesis to release its `MANUAL_TTS` lease, rechecks foreground/busy/readiness state on the worker, and unloads the ZONOS3 runtime off the UI thread.
- A quick return to the foreground cancels an eviction that is still queued. If the unload has already begun, the worker completes the serialized native unload and updates the runtime-ready state; the model can then be loaded again on demand. Teardown also cancels a still-pending eviction request.
- `nativeTtsReady` is cleared only after the native unload call reports success; a failed unload is not presented as released.

**Validation status**
- Source patch only. No Gradle build, JVM test, APK build or device test was run. No JNI/CMake/native source changed, so no standalone ARM64 build is warranted. Validate this lifecycle boundary at the single integration checkpoint and on ROG Phone 7, including background during synthesis, quick resume, unload failure and reload-on-demand.

- Follow-up race guard in commit `91f5938969fa58916051fae21144b8d2e56ebaab`: skip scheduling when ZONOS3 is not resident, and if the user returns to the foreground after native unload has already started, update the TTS button and status after unload completes rather than leaving a stale “loaded” label. Source was fetched back and verified; runtime/build validation remains pending.

- Teardown cleanup in commit `50395b15393c87093ea2fbeccf58ba1293c567be`: explicitly cancel and clear any still-pending background TTS eviction request in `onDestroy()`. A fetched-back check confirms the cancellation is in the teardown block (separate from the normal `onStop()` scheduling/cancellation path).


## Mandatory phase-closeout rule — plan update and goal-direction review

Every completed development phase or independently completed work package must close with BOTH a development-plan update and an explicit project-goal/direction check. A code commit alone is not a phase closeout.

1. **Update the development plan in the same work batch.** Record the completed scope, concrete files/commits, behavior changed, dependencies/interfaces affected, validation evidence and exact status (source-reviewed, unit-tested, CI-built, emulator-tested, or physical-device-accepted). Record what remains open and the next bounded task. Do not mark unrun tests as passed.
2. **Reconcile against the frozen product goal and release scope.** State whether the work advances the agreed 1.1.1 deliverable, preserves existing 1.1 learning/voice/OCR capabilities, follows the pale-blue UI and free-first Gemini/Groq/local-Qwen policy, and stays within the frozen scope. Identify regressions, scope creep, new dependencies, privacy/cost implications, and any change to acceptance gates.
3. **Update the final audit checklist when acceptance criteria, risk, or test evidence changes.** Keep implementation notes in the development plan and actionable pass/fail gates in the audit checklist; do not duplicate large narratives unnecessarily.
4. **Verify the documentation commit.** Fetch the updated plan/checklist back from the target branch and confirm the new entry is present. If the code and documentation are separate commits, record both SHAs and their relationship.
5. **Report the closeout to the user.** Summarize what changed, whether the goal direction remains aligned, what evidence exists, what has not been tested, and the next step. A phase is not called complete until the plan and goal review are both recorded.

This rule applies across the user's active software projects, not only AI Italian Learning. Reuse unchanged-module test evidence under the regression policy; do not trigger redundant builds merely to create a closeout record. If the work is only a small subtask within an open phase, record it as a work-package checkpoint and do not mislabel the whole phase complete.


### 2026-12-13 — OCR completion survives background transition

**Finding**
- Source review found that OCR completion used a foreground-gated publication policy. If the Activity stopped while the single-thread OCR executor was working, the completion callback returned without clearing the active-request/in-progress state. The selected image could then remain stuck as “recognizing” after the user returned.

**Source fix**
- Split request ownership from foreground dispatch in `TutorOcrRequestPolicy`. A still-current request may safely store its OCR result while the Activity is backgrounded; replaced/removed images and destroyed Activities remain rejected.
- Added `tutorOcrSendPending`: background completion stores the result but does not automatically start a chat request. On foreground return, the pending send resumes once the OCR work is complete. If OCR finishes after the Activity has already resumed, the existing callback sends normally.
- Image replacement/removal invalidates the pending auto-send intent together with OCR state.
- Commits: policy `ee3006c0d19ac23fc2a561822367b5b0cb9e698b`; unit test `ccdc191003005b1652d3692c375694c6c11f03a6`; MainActivity integration `472c03929e99c9f8ed835ee7217b67c826b75b21`.

**Goal-direction review**
- This is a bounded reliability fix within the frozen 1.1.1 OCR/chat integration scope. It preserves local OCR, image/Gemini routing, the existing chat UI and cloud-provider policy. It introduces no provider, permission, dependency, data-sharing or billing change and does not expand product scope.
- It protects the intended user flow: select image → local OCR → inspectable OCR text → tutor analysis. It does not claim OCR accuracy or device acceptance beyond the existing tests.

**Validation status and remaining work**
- Added a JVM policy test asserting that a backgrounded Activity can still own/store the current result while foreground-gated dispatch remains blocked. Existing stale replacement/removal/destroyed Activity tests remain in place.
- Source patch only at this checkpoint. No Gradle test, APK build, emulator run or physical-device test was run for these commits. Run the targeted JVM test at the agreed integration checkpoint; on ROG Phone 7 verify background during OCR, foreground before OCR completion, foreground after OCR completion, image replacement/removal and no duplicate send.
- Next bounded task: continue the voice/OCR lifecycle boundary review, then close the work package with fetched-back source/docs and CI evidence. The overall 1.1.1 phase remains open.

- Follow-up guard in MainActivity commit `b0312683ef68aa86f89bf87362b776aee2282a3b`: if the OCR executor rejects task submission, clear the deferred-send flag before continuing with the image-only visual-analysis path. This prevents `onResume()` from replaying a send that was already continued synchronously through the rejection fallback. Source fetched back for verification; tests/build remain pending.

- Lifecycle integration correction, MainActivity commit `a885f6ba47094f5e57f5cf468403847387c3c81a`: removed the older `onStop()` invalidation of an in-flight OCR request. That legacy cleanup would have defeated the new background-result retention path. `onStop()` now leaves ownership intact and defers dispatch; `onResume()` resumes the pending send, while `onDestroy()` and image replacement/removal continue to invalidate stale ownership. This correction was identified during fetched-source lifecycle review and fetched back. No tests/build/device verification yet.

### Follow-up lifecycle review — Whisper cancellation ordering

- Reviewed `onStop()`, `OfflineAsrRecorder`, the ASR executor callback, and the Whisper runtime release queue. The Activity is marked backgrounded before microphone stop; capture completion checks foreground/cancellation before enqueueing native inference. If inference was already queued, `asrCancelled` is checked before model creation and during `transcribe()`; the engine close is queued on the same single-thread executor so it cannot race the active decode. PCM buffers are wiped on cancellation and after inference. This is source-level reasoning only; lifecycle race validation remains a device/instrumentation gate.
- Reconfirmed that TTS unload waits for the exclusive AppWorkGate lease, and Whisper teardown is serialized on its own executor. No further source change was made to the ASR/TTS path in this review.
- OCR `onStop()` correction is now included in the same checkpoint: the Activity stop does not invalidate a still-owned OCR task; only foreground dispatch is deferred. Activity destruction and image invalidation still clear ownership.

- Additional lifecycle finding/fix, MainActivity commit `85581721c807d4da16e218cbd417daa72c0f97ac`: `onStop()` now calls `cancelModelPerformanceProbe()` when the one-tap device runtime test is active. The probe holds an exclusive device lease and can load Whisper/ZONOS3; backgrounding now sets its cancellation flag and cancels an active native TTS generation, allowing its existing `finally` path to release the lease and unload test-only TTS state. This prevents a hidden Activity from continuing the heavy diagnostic workload. Source-level fix only; no test/build/device verification yet.


### 2026-12-13 — Chat model load now respects foreground lifecycle

**Finding**
- Runtime lifecycle review found that a queued `MODEL_LOAD` request for the local chat model was not cancelled in `onStop()`, and its grant callback checked Activity destruction but not foreground state. A delayed grant could therefore start chat model preparation after the user had left the screen.
- A second race existed after the chat model had already acquired the gate: if native model initialization began just before backgrounding, it could finish and leave the large chat runtime resident while the Activity was stopped.

**Source fix**
- Added `RuntimeResidencyPolicy.mayContinueChatLoad()` as a small, testable foreground gate.
- `onStop()` cancels a still-pending chat model gate request. The grant callback also checks foreground state to close a lease if grant won immediately before the Activity stop.
- `prepareRuntimeFor(Target.CHAT)` stops before additional peer-model eviction when the Activity is no longer foregrounded; the post-preparation callback repeats the foreground check before invoking native chat initialization.
- If native chat loading was already running when the app backgrounds, its serialized `LocalModelEngine` worker now queues an unload after initialization completes. The MODEL_LOAD lease remains held until that unload callback completes, so another heavy runtime cannot enter during teardown. The UI is told whether release was confirmed.
- Commits: MainActivity `821cd1e6eb1271f748a4a6dc51168660ac89767f`; policy `3326d012e2da1e263d42cf72bf4ebb2bf4e02b39`; JVM policy test `9612269c62e5209d4bad07ae35f2451ba6abca8e`.

**Goal-direction review**
- This is a bounded reliability correction to the existing local model scheduler. It preserves the chat model, Whisper, ZONOS3, existing memory-based residency policy and user-triggered chat flow. No new feature, provider, permission, dependency, data sharing or billing path was introduced.
- It aligns with the agreed load/unload-in-rotation approach: hidden screens should not start queued heavyweight work, and already-started initialization must finish safely before its runtime is released.

**Validation status and remaining work**
- Added a JVM policy test for foreground and destroyed Activity states. Source edits are fetched from the branch but this new test and changed MainActivity have not yet been compiled or run.
- The immediately preceding source checkpoint had successful Cloud AI CI run `49144766130` (unit tests + Debug/test APK compilation and artifact publication) and Native CI run `49144766076` (ARM64 native-enabled Debug APK and native library/checksum verification). These runs predate the chat-load lifecycle commits and are not evidence for the new patch.
- At the next agreed integration checkpoint, run the targeted/full JVM suite and one Debug build. Native source/CMake was not changed by this patch, so do not repeat ARM64 solely for this Kotlin lifecycle change.
- ROG Phone 7 acceptance: background while chat model request is queued; background in the grant-to-main-thread window; background during peer-runtime eviction; background during LiteRT initialization; verify the gate is held until serialized unload completes and that foreground return can reload and send successfully.
- Overall 1.1.1 phase remains open.


### 2026-12-14 — ASR runtime preparation stops on background cancellation

**Finding**
- A lifecycle boundary review across `AppWorkGate`, Whisper, chat and ZONOS3 found that an ASR request already holding its gate could be cancelled by `onStop()`, yet `prepareRuntimeFor(Target.ASR)` could continue evicting peer runtimes before its final callback noticed the cancellation. No Whisper inference was started after cancellation, but unnecessary chat/TTS teardown could still continue in the background.

**Source fix**
- Added `RuntimeResidencyPolicy.mayContinueAsrPreparation()`, requiring the Activity to remain alive and foregrounded and the ASR request to remain uncancelled.
- `prepareRuntimeFor()` now rechecks that gate before each ASR preparation/eviction step. An already-running native unload is allowed to finish safely; no subsequent peer-runtime work is started after the background/cancellation signal.
- Added a focused JVM policy test for foreground, background, cancellation and destroyed-Activity states.
- Commits: policy `c60408934df5a9be419815a314d5a646602bba60`; test `a47d23822b76504b4b1ea370f7dcb04ac2955c0d`; MainActivity `c47f9a498c1afa7709d604d438dcb44311e57b2e`.

**Handbook and goal-direction checkpoint**
- Re-read `DEVELOPMENT_RULES.md` sections 2.1, 4, 11 and 12 before making this change. The fix follows the lifecycle/change-impact and evidence-reuse rules; it does not add a new runtime, provider, permission, dependency, data-sharing path or billing behavior.
- Reconfirmed the frozen 1.1.1 direction in `V1_1_1_DEVELOPMENT_PLAN.md` and `FINAL_AUDIT_CHECKLIST.md`: retain Whisper/ASR, serialize heavyweight runtimes, stop hidden-screen work, preserve the pale-blue UI and Gemini/Groq/local-Qwen topology. Scope remains unchanged.

**Validation status**
- Source edits and focused test source are committed; the test has not yet been run on this new source revision. The prior CI runs `49172498896` (Cloud AI unit tests/standard Debug and test APK) and `49172498891` (ARM64 native-enabled Debug APK/package verification) both passed on parent commit `8d71f6aa2a139bf6b04cbd7a0abbcbda0ed6b6d5`; they predate this ASR-only Kotlin/policy/test change and are not claimed as validation of it.
- No native/JNI/CMake input changed, so a separate ARM64 rebuild is not required solely for this patch. Apply the workflow's approved integration checkpoint for the changed Kotlin/test suite; retain ROG Phone 7 verification for background during peer eviction, cancellation, foreground return, and successful subsequent recognition.
- Overall 1.1.1 phase remains open.

**Next bounded task**
- Continue a targeted lifecycle cross-check of TTS auto-load/resume and ASR lease handoff; avoid broad refactoring unless a concrete defect is found. Before the next batch, revisit the handbook checkpoint rule and the frozen release gates.


### 2026-12-14 — TTS preparation stops after background transition

**Finding**
- The lifecycle cross-check found that prepareRuntimeFor(Target.TTS) checked foreground state only after peer-runtime eviction had completed. If the Activity backgrounded while ZONOS3 was waiting for or performing chat/Whisper eviction, the remaining eviction steps could continue unnecessarily.
- The generic failure callback also cleared the persisted auto-load intent, so treating a background pause as a preparation failure could prevent the promised foreground resume.

**Source fix**
- Added RuntimeResidencyPolicy.mayContinueTtsPreparation() and check it before every TTS preparation/eviction step.
- On background cancellation, stop subsequent peer-runtime work, release the MODEL_LOAD lease, preserve the pending auto-load intent, and let the existing foreground resume path retry. A native unload already in progress is still allowed to finish safely.

**Handbook and goal-direction review**
- Re-read the recurring handbook checkpoint, lifecycle/resource-gate rules and test-reuse policy before this bounded change.
- This remains a reliability fix to the frozen ZONOS3/Whisper/Qwen runtime rotation. No feature, model, provider, permission, dependency, data-sharing path or billing behavior was added.

**Validation**
- Source and focused JVM policy test are committed. The new test has not yet been run; the current PR-triggered Cloud AI and Native workflows must be checked against the resulting HEAD.
- No ROG Phone 7 verification is claimed. Device acceptance remains: background during TTS peer eviction, confirm no next eviction starts, lease is released, pending intent survives, and foreground return retries without duplicate load.
- Overall 1.1.1 phase remains open.


### 2026-12-14 — Latest lifecycle checkpoint CI and APK artifacts

**Source revision**
- Branch: `feat/v1.1.1-gemini-groq-router`
- Exact HEAD: `abaf0d2f6d7759ae92366d76ef095fbe807e4431`
- PR #138 remains open and Draft; target remains `integration/v1.1-final`.

**CI evidence for this exact HEAD**
- Cloud AI PR validation run `49176826796`: success. `testDebugUnitTest`, standard Debug APK build, Android test APK build and artifact publication all succeeded.
- Native voice/TTS run `49176826794`: success. Native input preparation, ARM64 native-enabled Debug APK build, APK metadata/native-library architecture/SHA256 verification and artifact publication all succeeded.
- Standard APK artifact: `italian-ai-v1.1-debug-apks`, artifact ID `16702532886`, size 102,469,358 bytes, expires 2026-12-27T23:11:48Z.
- Native-enabled ARM64 APK artifact: `personal-ai-native-tts-debug-apk`, artifact ID `16701939780`, size 44,097,805 bytes, expires 2027-01-12T23:14Z.
- Workflow evidence: https://github.com/bolo40130/ai/actions/runs/49176826796 and https://github.com/bolo40130/ai/actions/runs/49176826794.

**Goal-direction and evidence boundary**
- This closes the CI/build checkpoint for the current source HEAD; it does not close the 1.1.1 delivery phase or integration review.
- No provider real-inference smoke test using user credentials, ROG Phone 7 runtime/JNI/ASR/TTS playback acceptance, or end-to-end UI acceptance is claimed.
- Reuse these exact successful CI results while source/build inputs remain unchanged. Do not trigger duplicate builds merely to re-confirm the same revision. If integration changes relevant inputs, run the single planned integration validation checkpoint.
- Continue with targeted source review and device acceptance planning; preserve frozen 1.1.1 scope and the handbook's phase-closeout/goal-direction review rules.

**Downloaded artifact inspection (same CI artifacts)**
- Downloaded both ZIP artifacts and inspected their contents. Standard install candidate: `outputs/apk/debug/app-debug.apk` (232,520,886 bytes). Native install candidate: `app-debug.apk` (95,087,804 bytes).
- Parsed the published JUnit XML bundle: 64 test suites, 366 tests, 0 failures, 0 errors.
- Recomputed the native APK SHA-256 and matched the workflow-provided checksum exactly: `b7fa47af86fd2d9c8b938f836a62b810e0c449fd309a627d1a204f1ed262f4ea`.
- Inspected APK ZIP entries: the ARM64 native candidate contains `libpersonal_ai_voice.so` plus the expected ARM64 GGML, ONNX Runtime and Sherpa libraries; the standard candidate does not contain `libpersonal_ai_voice.so`. For testing the integrated native voice/TTS path, use the native-enabled ARM64 candidate.
- These are downloaded build outputs and static archive/checksum inspections only. No installation, runtime/JNI load, microphone recognition, TTS PCM playback, or UI interaction has been performed on a phone.



### 2026-12-14 — Speaker embedding extraction progress visibility

**Problem observed / source finding**
- The user reported waiting about five minutes while the UI showed only a generic combined message: releasing other models and extracting speaker features.
- Source review confirmed that `extractVoiceEmbedding()` performed three peer-runtime evictions (CHAT, ZONOS3 TTS, Whisper ASR), then WAV decryption, MECT-B2 file integrity verification, native encoder load, synchronous JNI extraction, 192-float validation and encrypted profile save. The UI did not expose stage changes or elapsed time.
- The JNI method `nativeExtractSpeakerEmbedding(wavPath)` has no progress callback. Do not invent a percentage for the native inference phase; show an indeterminate bar and explicit stage label instead.

**Implementation on `feat/v1.1.1-gemini-groq-router`**
- `MainActivity.kt` now accepts an optional `prepareRuntimeFor(..., onProgress)` callback. Speaker-profile preparation reports which runtime is being released (CHAT, ZONOS3 or Whisper) and whether all peer runtimes have been released.
- The extraction flow now presents a progress dialog with stage text, a progress indicator for known local stages, total elapsed time and current-stage elapsed time. If a stage lasts at least 120 seconds, the UI explicitly warns that no completion callback has arrived; it does not falsely declare the task hung.
- Known stages are shown: peer-runtime release, WAV decrypt/preparation, MECT-B2 integrity check, encoder load, native extraction, 192-dimension validation, encrypted profile save and completion.
- Native extraction uses an indeterminate bar because JNI exposes no internal progress. The dialog can be hidden without cancelling the protected operation; tapping again is blocked by the existing in-progress guard. Success reaches 100%; errors remain visible in the status/dialog.
- Source commits: `d53b864be8974679a57d39a38455783ce9c4cc0d`, `04d5f701e5d243cc91addf9fc9af5083444cb6da`, `23ac6ce951bf5a01b1fca45b816b9dceb8d9c191`, `704042b45263cd9da481bce2cff84686ddc9a070`.

**Goal-direction review and validation boundary**
- This is a usability/diagnostics improvement to the existing local speaker-embedding workflow, within frozen 1.1.1 voice scope; it adds no cloud dependency, upload, model, or billing path.
- Source fetch-back confirms the dialog, stage callbacks, total/current-stage timer, 120-second long-stage warning, explicit indeterminate native phase and completion state.
- No Android compile/test result is yet claimed for these latest commits. The previous successful CI/APK artifacts predate this change and must not be presented as containing the progress UI. Reuse prior unchanged tests; use the PR-triggered CI for this changed MainActivity revision and do not start a duplicate build.
- ROG Phone 7 acceptance remains required: observe each actual eviction stage, long native extraction behavior, hide/reopen behavior, success/error state, and verify no duplicate extraction or lease leak.


## 2026-12-18 Gemini-to-Groq failover eligibility correction

- Bounded source review found that MainActivity attempted Groq failover after any zero-output Gemini error, including invalid API key, permission denial, missing model and malformed request. This contradicted the documented Gemini-primary / Groq-backup policy and could send user content to Groq when the Gemini failure was not an outage/quota event.
- `CloudProviderFailure` now carries an explicit `fallbackEligible` classification. Only provider quota responses, HTTP 5xx service failures and transient socket/DNS/connectivity failures qualify. Authentication/permission/client/model errors, malformed/empty responses and TLS trust failures do not.
- MainActivity consumes this eligibility flag once before starting Groq; the existing zero-output, text-only, independent Groq consent/configuration and single-fallback guards remain in force. Partial responses never fail over.
- Added bounded JVM regression cases for HTTP 400/401/403/404 (no failover), 429/500/503 (failover allowed) and provider-reported quota details.
- Source commits: `dedb0051c699ada4573e793d604aac404fd44c38` (classification), `77a4034287e153913cab0757c673743de8b13a24` (MainActivity gate), `6eeda5ab36d74157765e5c8e27d5a05f274488c8` / `a0c9fbfefa42efc64ce11fa5ff202075eb8e4d8b8` (test and fixture), `3951c74e465357eec0f034e8a310d6b6c2dbdf97` (exclude TLS trust failures).
- Validation boundary: source review and test authoring only; exact-head CI is pending. No real Gemini/Groq requests were made. Do not trigger provider smoke tests without user credentials and explicit confirmation.


## 2026-12-18 release-build authorization guard

- Updated `.github/workflows/cloud-ai-pr-validation.yml` so automatic PR validation runs bounded JVM tests and Kotlin source compilation only; it no longer assembles standard Debug APKs or Android test APKs and uploads only test-result XML.
- Updated `.github/workflows/android-native-jni.yml` so ARM64 native preparation and native-enabled APK packaging are reserved for an explicit `workflow_dispatch` against `integration/v1.1-final`. Feature-branch/PR events no longer authorize native APK packaging.
- Reason: the user explicitly requires 1.1.2 integration to pause for confirmation, then performance feasibility/optimization to finish before any APK build. A feature-branch validation run must not create an installable APK ahead of that approval sequence.
- One native workflow run was already started under the previous condition before this workflow guard took effect: Run `50281384529`. Its ARM64 preparation job completed and its dependent native APK job started; the latest observed state was Android SDK/NDK setup, before the Gradle APK build step. The connected GitHub controls available in this session do not expose workflow cancellation. Monitor this existing run and do not treat any resulting artifact as a release candidate or user acceptance build.
- The earlier standard APK workflow run `50281384559` was cancelled. Future workflow revisions are gated as above.
- No user API-key smoke test or device acceptance was performed.


## 2026-12-18 cloud provider test single-flight and lifecycle hardening

- Source review found the real-provider test action had no in-progress guard or Activity-owned client handle. Repeated taps or leaving the settings screen could leave multiple billable test requests running or allow a request to outlive its owner Activity.
- `CloudProviderSettingsActivity` now allows only one real-provider test at a time, disables both provider test buttons while active, restores them from the request's settled callback, and closes/cancels the owned client in `onDestroy()`.
- No automatic test request was added. Existing explicit confirmation, provider-specific data consent and free-tier acknowledgement remain required before a real test call.
- Source commit: `861fc710ddc972335292ad70a9e67bc0b79b6034`.
- Validation boundary: source review only; current-head CI pending. No Gemini/Groq smoke request was sent.


## 2026-12-18 workflow authorization outcome and current validation boundary

- The pre-guard native workflow Run `50281384529` completed successfully and did build/upload artifact `personal-ai-native-tts-debug-apk` (artifact ID `17220336016`). It ran against the earlier PR #138 checkpoint before the manual-dispatch-only guard and before the later provider-test lifecycle/sockets tests. This artifact is **not authorized as the post-performance release APK** and must not be distributed or used as the user's final acceptance candidate.
- Standard APK validation Run `50281384559` was cancelled. After the guard, native workflow Run `50282071889` completed with both `prepare-native` and `build-native-apk` skipped, confirming the new PR gate.
- Cloud AI PR validation workflow now omits APK assembly. Its follow-up Run `50282071890` was cancelled during queue/update churn; no test failure was reported.
- Latest PR #138 source checkpoint after the lifecycle-safe provider test and transient socket test is `49046a80c378392d3d7117595f80152be224f4c4`; documentation head is `35130220e1d493ed68d6b7bb12f292a99b9788cc`. No exact-current-head CI run has been returned. The added source/test changes remain pending focused CI.
- Future native APK packaging requires explicit `workflow_dispatch` on `integration/v1.1-final`, preserving the user's post-integration confirmation and post-performance authorization sequence.


## 2026-12-18 provider quota guard for manual smoke tests

- Follow-up review found the explicit real-provider test button could bypass a provider's persisted quota pause, even though normal routing correctly blocked that provider. This could spend additional quota while the app was intentionally paused.
- The settings UI now disables the affected provider's test button while its quota block is active, explains that the user must first explicitly clear the local pause via the existing recovery confirmation, and rechecks the quota state when a confirmation dialog is accepted to close the stale-dialog race.
- After a test settles, each provider button is restored according to its own current quota state; a quota failure leaves that provider's test button disabled.
- Source commit: `ed2143e1de41467289e328f35d3bfd79668fc004`.
- Validation boundary: source review only; current-head CI pending. No real provider test was sent.


## 2026-12-18 exact-head validation closeout — PR #138

- [x] Exact PR #138 HEAD `e05bd17a5b68aa243a32b791fb985f0d8d5a983c` validated by GitHub Actions Run [50282668119](https://github.com/bolo40130/ai/actions/runs/50282668119).
- [x] Job log confirms Gradle 8.9 ran exactly `testDebugUnitTest compileDebugKotlin compileDebugAndroidTestKotlin --no-daemon --stacktrace`; all tasks completed and Gradle reported `BUILD SUCCESSFUL`.
- [x] This validates MainActivity/Android Kotlin compilation, Android instrumentation Kotlin-source compilation and the JVM unit-test suite at the exact current PR head, including the typed Gemini-to-Groq failover eligibility, transient socket timeout and provider test single-flight/lifecycle/quota guard changes.
- [x] The workflow uploaded only `app/build/test-results/testDebugUnitTest/*.xml` (artifact `17220053008`). No `assembleDebug`, `assembleDebugAndroidTest`, APK, native ARM64 packaging or emulator instrumentation task ran.
- [x] Confirmed branch `feat/v1.1.1-gemini-groq-router` points to the exact validated SHA; PR #138 remains Open / Draft / unmerged.
- [ ] Real Gemini/Groq smoke tests remain opt-in and require user credentials plus explicit confirmation. No provider request was made.
- [ ] PR #139 must be synchronized to this accepted upstream base and its shared MainActivity changes reconciled serially before its own exact-head validation.
- Evidence boundary: exact-head JVM tests and Kotlin compilation passed. This is not emulator execution, native ARM64 build, APK validation or physical-device acceptance.

CI naming note: the workflow step currently labelled `Publish installable debug APK and test APK` actually uploads only JVM test XML. Its label is stale and must not be interpreted as APK publication.


## 2026-12-18 stacked-router policy compatibility

- Preserved the existing 1.1.2 transient HTTP failover policy while retaining the typed upstream `fallbackEligible` gate: HTTP 408 (request timeout) and 425 (too early/retry-later) are classified as transient and may use the separately consented Groq backup when no content has been emitted.
- HTTP 429, HTTP 5xx, provider quota details and transient socket/DNS/connectivity exceptions remain eligible. Authentication/permission/client/model errors, malformed/empty responses and TLS trust failures remain ineligible unless the provider explicitly reports quota exhaustion.
- Added deterministic HTTP 408/425 classification cases to `CloudTutorProviderClientTest`; rerun exact-head focused validation after this source/test delta.
- This preserves the pre-existing 1.1.2 `CloudProviderFailoverPolicy` intent during #138 → #139 reconciliation rather than silently narrowing transient-failure recovery.


## 2026-12-18 HTTP 408/425 follow-up CI status

- Exact source/test HEAD: `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f`.
- Run [50288184503](https://github.com/bolo40130/ai/actions/runs/50288184503) ended `cancelled`; it is not a pass.
- Later exact-head Run [50288632940](https://github.com/bolo40130/ai/actions/runs/50288632940) for `c0756cdb74b7398dd92f2cabb8979a6ef960dd92` completed successfully with `testDebugUnitTest`, `compileDebugKotlin`, and `compileDebugAndroidTestKotlin`, including the HTTP 408/425 regression cases.
- The paired native workflow Run `50288183241` skipped native preparation and APK packaging. The successful cloud validation was source-only and did not execute emulator instrumentation.
