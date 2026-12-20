# 语音模型体积、角色与实测口径（诚实边界）

分支：`perf/local-offline-voice-v1`。本文记录 ZONOS3 合成模型包的资产构成、体积口径、
必须在真机测量的指标，以及缺少原生语音库时的降级行为。所有性能结论在 ROG Phone 7
实测之前都属于待验证假设，不得作为已达标结果对外陈述。

## 1. 合成模型资产清单（来自 `TtsModelStore.kt`）

| 资产 ID | 文件 | 字节数 | 角色 | SHA-256 |
|---|---|---:|---|---|
| `backbone` | `backbone-ptq.gguf` | 663,150,624 | ZONOS3 语音合成 backbone：文本 + 说话人条件 → 声学特征 | `66fceb6d73a8c30bde80249e4112bb308380ab7f3384fa11c8e4048115e4ceec` |
| `decoder` | `zac-keep2.gguf` | 452,325,440 | Keep2 声学解码器/声码器：backbone 输出 → PCM 音频 | `834e5b70b88294afc3c702a478487e0664dcc6b574c16fc6167d72444aabeafd` |

- 合计 `TOTAL_BYTES = 1,115,476,064` 字节（约 1.04 GiB）。
- 模型来源 revision：`d78708d60375ab377501bad854bfe111b0b28d63`（Zyphra/ZONOS3-Mini）。
- `decoder` 是解码器资产，**不是**独立的说话人嵌入模型；192 维说话人特征来自
  MECT-B2 说话人编码器（`spk-encoder.gguf`）。反馈中把第二项称为 speaker/embedding，
  与仓库实际命名（decoder / Keep2）不一致，以仓库清单为准。

## 2. 体积不等于音色质量，也不等于生成速度

文件大小只反映权重存储规模，不能据此推断：

- 音色相似度（与参考音频的接近程度）；
- 发音与韵律质量（重音、停顿、语调、外语发音）；
- 稳定性（爆音、 artifacts、重复句、截断）；
- 首段合成延迟或总生成速度。

换用更小或更大的模型，必须基于 ROG Phone 7 真机实测与教学质量回退判断，不能以
体积作为选型依据。

## 3. 必须在 ROG Phone 7 上实测的指标（当前均未测量）

| 指标 | 定义 | 记录方式 |
|---|---|---|
| 首段合成延迟 | 从触发合成到第一段可播放 PCM 的时间 | 多次采样，记录中位数与最大值 |
| 总生成速度 | 生成音频时长 / 生成耗时，或每秒处理的 token 数 | 区分冷启动加载与稳态生成 |
| 音色相似度 | 合成声音与参考音频的主观/客观相似度 | 结合人工试听与可用的嵌入距离对比 |
| 发音韵律 | 中文/意大利语发音准确度、重音、停顿、语调 | 教学场景句料人工评分 |
| 稳定性 | 爆音、杂音、重复短语、截断、数值异常 | 长句与多轮对话重复样本统计 |

测试需记录设备温度、后台负载、模型是否已驻留内存；离线 2–3 秒响应仍是未测量假设。

## 4. 缺少原生语音库时的降级行为

- `NativeVoiceEngine.ensureLibraryLoaded()` 在 `System.loadLibrary("personal_ai_voice")`
  抛出 `LinkageError` 或 `SecurityException` 时捕获异常，记录错误信息并返回 `false`，
  通过 `errorMessage()` 向 UI 给出缺失依赖/ABI 说明；**不会硬崩溃**。
- 缺少原生库时：说话人编码器提取、ZONOS3 合成等原生语音路径不可用；本地聊天 LLM、
  Whisper ASR 等不依赖该 `.so` 的路径不受影响。
- 当前 Debug APK 是否包含 `libpersonal_ai_voice.so` 取决于构建工具链（NDK / CMake /
  Rust / aarch64 target）是否完整；缺工具链的构建产物不含自定义语音库，应在安装测试
  记录中如实标注，不能声称语音克隆/TTS 已在该包内可用。

## 5. 资源锁、运行时租约与 LLM worker 的区分

反馈要求区分三类资源，避免把它们混为一谈：

1. **Native 资源锁**：MECT-B2 编码器或 TTS runtime 在原生侧占用的权重/上下文；
   卸载与生命周期由 `NativeVoiceEngine` 的 native load/unload 调用管理。
2. **AppWorkGate 运行时租约**：语音准备/提取持 `EXCLUSIVE` 优先级租约；聊天请求持
   `CHAT` 租约。租约排队是设备共享资源的调度门控，不是线程复用。
3. **LLM worker**：本地聊天模型在 `LocalModelEngine` 的专用单线程 worker 上运行；
   说话人提取使用独立的 `speakerProfileExecutor`，两者不共享线程。提取任务持有租约
   的时间段内，新聊天请求可能在门控排队；释放租约后恢复，不应出现聊天 UI 永久等待。

原生 JNI 提取是同步调用，调用进行到中途无法被中断；取消标志与超时看门狗只能在阶段
边界生效，超时后会在 UI 标明限制并在任务结束后释放资源。
