# 焦虑症（GAD）首个病情切片 —— 制作准备清单

> 状态：已实施（首个切片验证通过） · 对应 [DESIGN.md](DESIGN.md) v0.5 的 §6（病情系统）、§5.6（行为联动）、§20（数值基线）
> 平台：NeoForge 1.21.8 · 项目：`mindstate` · 本期只做 **广泛性焦虑障碍（GAD）**

---

## 0. 本期目标与验收标准

把 GAD 从"焦虑属性偏高"变成一条**可见、可推进、可干预**的病情线：

```
四属性偏离 → GAD 负荷(0–100) → 分期(前驱/急性/重度) → 提示/诊断 → 干预(本期用命令模拟) → 缓解 → 复发
```

验收（本期切片实际完成情况）：

- [x] 焦虑偏高后，GAD 负荷在数秒内可观测地上升（HUD 徽标 + `/mindstate status`）
- [x] 负荷 ≥30 进入前驱；≥60 进入急性；≥80 标记为重度（颜色区分）
- [x] 滞回生效：升级需持续 3 治疗日，降级需低于阈值 10 点且持续 2 治疗日（日志验证）
- [x] 前驱及以上（负荷 ≥30）连续 7 个治疗日自动确诊；`/mindstate diagnose` 仅作调试覆盖
- [x] 缓解后负荷 ≥60 触发复发（规则已接，未脚本化验证）
- [x] 死亡重生、退出重进不丢病情数据（Attachment copyOnDeath + Codec）
- [x] `build` 成功；客户端脚本化验证通过（服务端冒烟见 §8 已知后续项）

---

## 1. 依赖与前置

| 依赖 | 现状 | 本期是否要动 |
|---|---|---|
| 四属性（心境/焦虑/精力/睡眠）与 HUD | ✅ 已实现（v0.5） | 否 |
| 行为/环境联动（焦虑会被夜晚、敌对、饥饿等推高） | ✅ 已实现 | 否 |
| 治疗日计数（1 游戏日 = 1 治疗日、睡眠跳过） | ❌ 还没有"按天"的概念 | **要，T1** |
| 药物系统 | ❌ 未实现（P2） | 否，本期用命令模拟"治疗有效" |
| 诊断流程（医生 NPC + 量表） | ❌ 未实现 | 视范围决定，见 §7 |
| 病历本 GUI | ❌ 未实现 | 否，先用命令 + HUD 提示 |

---

## 2. 本期范围

**做**：负荷计算、分期状态机、滞回、诊断标记、提示与同步、调试命令、验证。

**不做（留到后续切片）**：医生 NPC、量表 GUI、处方与药物、病历本 GUI、症状特效（手抖/心跳/滤镜）、共病切换。

---

## 3. 任务清单（按依赖排序）

### T1. 治疗日与日结算（基础）

- [ ] 治疗日计数：`dayIndex = gameTime / 24000`，跨日触发一次"日结算"（服务端、按玩家）
- [ ] 睡眠跳过的 7 分钟要正确并入 gameTime（不额外补，信任 gameTime）
- [ ] 日结算负责：负荷目标值、持续天数、分期判定、复发检查
- [ ] 调试命令 `/mindstate dayskip <n>`：快进 n 个治疗日（只推进天数与结算，不动世界时间）用于验证滞回

### T2. 病情数据模型

- [ ] `DiseaseId` 枚举（GAD 先行，建模留扩展位：INSOMNIA/MDD/BIPOLAR）
- [ ] `DiseaseState` record：`load`、`phase`、`phaseDays`、`loadDaysAbove`、`loadDaysBelow`、`diagnosed`、`onsetDay`、`lastDay`
- [ ] `DiseaseAttachments`：`AttachmentType<Map<DiseaseId, DiseaseState>>`（首版只放 GAD，Map 结构留扩展），`serialize(MapCodec)` + `copyOnDeath`
- [ ] 存档兼容：Codec 带版本号字段（`v:1`），为后续迁移留钩子

### T3. 负荷计算（唯一定量入口）

- [ ] `DiseaseLoads.gad(MindData)`：
      `100 × [0.1·max(0,−15−mood)/60 + 0.7·max(0,anxiety−40)/40 + 0.1·max(0,35−energy)/35 + 0.1·max(0,55−sleep)/45]`
      × 持续系数 `(1 + 0.1×持续天数，上限 2)`，限幅 0–100
- [ ] 每 5 秒计算目标值，EMA 平滑（时间常数 60 秒），避免数值跳变
- [ ] 双相振幅项只留接口（`amplitudeOf` 空实现），本期不接
- [ ] 边界用例表（写在测试注释里）：焦虑 40→0 负荷；焦虑 80→约 70；焦虑 100→约 105→夹到 100

### T4. 分期状态机

- [ ] 阶段：`SUSCEPTIBLE 易感 → PRODROMAL 前驱 → ACUTE 急性 → CONSOLIDATION 巩固 → MAINTENANCE 维持 → REMISSION 缓解`
- [ ] 进入规则（按负荷 + 滞回）：
      - 前驱：负荷 ≥30（持续 1 天）
      - 急性：负荷 ≥60 且持续 ≥3 治疗日
      - 降级：负荷 < 阈值−10 且持续 ≥2 治疗日
- [ ] 急性→巩固：`diagnosed == true` 且负荷 <60 持续 2 天
- [ ] 巩固(14 天)→维持(24 天)→缓解：按治疗日计时推进
- [ ] 缓解→复发：负荷 ≥60 直接回急性（并清空疗程进度）
- [ ] 分期变化时写日志（便于冒烟检查）

### T5. 诊断标记与提示（本期"模拟医生"）

- [ ] `/mindstate status`：打印四属性 + GAD 负荷 + 分期 + 持续天数 + 是否已诊断
- [ ] `/mindstate diagnose gad`：标记已诊断（模拟找医生，权限 2）
- [ ] `/mindstate treat gad <days>`：模拟"治疗有效 N 天"（把负荷按 -1.5/天 拉低，用于验证降级/缓解/复发）
- [ ] `/mindstate reset disease gad`：清空 GAD 状态
- [x] 自动提示（聊天栏）：分期变化时发 `disease.mindstate.phase_changed`（金色）；未做独立"≥30/≥60 低频提醒"

### T6. 同步与显示

- [ ] 新 payload `SyncDiseasePayload`（GAD load + phase + diagnosed），随现有每秒同步一起发（合并或独立，优先合并进 `SyncMindPayload` 少一个包）
- [ ] HUD：四属性条上方一行状态徽标——`正常 / 前驱 / 急性 / 重度 / 缓解`，颜色区分
- [ ] 背包工具提示：新增"病情"分组：负荷 xx/100、分期、持续天数
- [ ] 无疾病/正常时不显示病名（遵循 §6.2：不贴标签）

### T7. 文档与验证

- [ ] DESIGN.md §6 补 GAD 实现细节（负荷更新频率、分期推进规则、命令）；§20 补更新频率
- [ ] 验证脚本（手工步骤写进本文档 §6）
- [ ] `mc_gradle build` 通过；`runServer` 无异常；`runClient` 快进验证

---

## 4. 数值（首版默认，均来自 §6.2 / §20）

| 项 | 值 |
|---|---|
| GAD 权重 心境/焦虑/精力/睡眠 | 0.1 / **0.7** / 0.1 / 0.1 |
| 参考幅度 心境/焦虑/精力/睡眠 | 60 / 40 / 35 / 45 |
| 分档 | <30 正常 · 30–59 前驱 · 60–79 急性 · ≥80 重度 |
| 滞回 | 升需 3 治疗日，降需低 10 点且 2 治疗日 |
| 疗程 | 急性 7 / 巩固 14 / 维持 24 治疗日（`phaseAcceleration` 1×） |
| 负荷更新 | 每 5 秒目标值 + EMA τ=60 秒；日结算跨日一次 |
| 治疗模拟 | 负荷 −1.5/治疗日（仅调试命令，正式版由药物/治疗替代） |

---

## 5. 文件与接口变更（预估）

新增：

```
com/mindstate/disease/DiseaseId.java
com/mindstate/disease/DiseaseState.java
com/mindstate/disease/DiseaseAttachments.java
com/mindstate/disease/DiseaseLoads.java
com/mindstate/disease/DiseasePhases.java        // 分期枚举 + 推进规则
com/mindstate/disease/DiseaseTicker.java        // 日结算 + 每秒结算
com/mindstate/disease/DiseaseSync.java          // 同步与提示
```

修改：

- `Mindstate.java`：注册 attachment、事件、tick
- `MindCommands.java`：status / diagnose / treat / reset / dayskip
- `MindHudRenderer.java`、`MindHudLayer.java`：状态徽标 + 工具提示"病情"组
- `lang/zh_cn.json`、`lang/en_us.json`：分期名、提示文案
- `DESIGN.md`：§6 实现细节

---

## 6. 验证步骤（做完照着走）

1. `mc_gradle build` → BUILD SUCCESSFUL
2. `mc_gradle runServer` → 启动日志无异常，停服
3. `runClient` 进测试世界：
   - `/mindstate set 焦虑 75` → 等 10 秒 → `/mindstate status` 看负荷上升
   - `/mindstate dayskip 3` 三次 → 看"前驱→急性"是否按 3 治疗日升级
   - `/mindstate diagnose gad` → `/mindstate treat gad 5` → 看急性→巩固
   - `/mindstate treat gad 40` → 看巩固→维持→缓解，再 `/mindstate set 焦虑 85` → 看复发
   - 死亡重生、退出重进 → 数据保留
4. 恢复默认构建（删调试钩子），再 build 一次
5. 截图 HUD 状态徽标 + 工具提示"病情"组

---

## 7. 拍板结果（已定）

1. **诊断流程**：诊断由病程自动触发（负荷 ≥30 连续 7 治疗日），命令 `diagnose` 仅作调试覆盖；医生 NPC/量表 GUI 留到后续切片。
2. **缓解判定**：不走完疗程自动缓解；改为 **已诊断 + 负荷 <30 持续 7 个治疗日** 才算缓解（`REMISSION_DAYS=7`，可在 `DiseaseTicker` 调整）。
3. 状态徽标位置：属性条上方，紧跟"心境"行之前（已实现）。

---

## 8. 实施记录（首切片交付）

**改动清单**

新增：
- `com/mindstate/disease/DiseaseId.java`、`DiseasePhase.java`、`DiseaseState.java`、`DiseaseSave.java`、`DiseaseAttachments.java`、`DiseaseLoads.java`、`DiseaseTicker.java`、`SyncDiseasePayload.java`

修改：
- `MindNetwork`（注册 `sync_disease`，`sendDisease`）、`ClientMind`（疾病缓存）、`MindClient`（客户端 handler）、`Mindstate`（注册附件、每秒 tick、登录/克隆同步）、`MindCommands`（status/diagnose/treat/reset/dayskip）、`MindHudRenderer`（徽标 + 工具提示"病情"组）、`lang/zh_cn.json`、`lang/en_us.json`（50 键）

**与清单的偏差（以此为准）**
- `DiseaseState` 字段：`load / phase / phaseDays / above60Days / below60Days / below30Days / below20Days / diagnosed / lastDay / onsetDay`（清单里的 `loadDaysAbove/Below` 拆成了 60/30/20 三条计数）。
- 负荷用**每秒 EMA（τ≈60 秒）**平滑，不是清单写的"每 5 秒目标值"；日结算时按**当日属性的快照**重算负荷（EMA 只影响显示）。
- 未实现存档版本号字段（`v:1`）与双相振幅接口，留后续。
- 同步用独立的 `SyncDiseasePayload`，没有合并进 `SyncMindPayload`（两者职责分开，后续药物药物浓度也会单独包）。
- `/mindstate treat gad <days>` 语义：直接把显示负荷 −1.5×days（只影响读数）；**真正治病要靠属性回落**（药物/事件让四属性回到健康带，日结算重算后负荷才会降）。验证时先 `diagnose`，再把属性调回健康带，即可看到 急性→巩固→缓解。

**验证记录（临时钩子驱动，已删除）**
- `mc_gradle build`：BUILD SUCCESSFUL。
- 客户端 quickPlay 测试世界，脚本化跑完状态机，日志（节选）：

```
GADTEST targetLoad=100.0 day=1
GADTEST afterTick load=1.6 phase=SUSCEPTIBLE
GADTEST skip1 (expect PRODROMAL) load=100.0 phase=PRODROMAL above60=1
GADTEST skip3 more (expect ACUTE) load=100.0 phase=ACUTE above60=4
GADTEST diagnosed+treat30 (expect load 55) load=55.0 phase=ACUTE diagnosed=true
GADTEST skip2 (expect CONSOLIDATION) load=0.0 phase=CONSOLIDATION below60=2
GADTEST skip7 (expect REMISSION) load=0.0 phase=REMISSION below30=9
```

- 客户端运行期无 mod 异常（仅原版 teleport 参数歧义等无关警告）。
- 数据经 Attachment `copyOnDeath` 跨死亡复制，存档序列化随世界保存。
- 自动确诊验证（第二次钩子驱动）：焦虑 75、其他属性健康（负荷 61.25）时：

```
GADTEST day6 (expect diagnosed=false) load=91.875 phase=ACUTE diagnosed=false highLoad=6
GADTEST day7 (expect diagnosed=true)  load=98.0   phase=ACUTE diagnosed=true  highLoad=7
GADTEST healthy1 (expect highLoad reset 0, load 0) load=0.0 phase=ACUTE diagnosed=true highLoad=0
```

  即：前驱及以上连续 6 天不确诊、第 7 天自动确诊、属性回健康后连续天数归零；`load` 已含持续系数（第 6 天 61.25×1.6≈98）。

**已知后续项**
- DESIGN.md §6 尚未补 GAD 实现细节（负荷更新频率、分条计数、缓解口径），下一刀补。
- 未做 `runServer` 端 GAD 回归（上一切片做过服务端冒烟；本切片靠客户端集成验证 + 纯服务端逻辑）。
- 徽标/工具提示的实机截图待补。
- 药物让属性回落 → 负荷下降 → 诊断/缓解这条链，要等 P2 药理引擎接入后才完整。

---

## 9. 症状切片实施记录（同日）

**新增**：`symptom/Symptom.java`、`symptom/SymptomManager.java`、`symptom/SyncSymptomPayload.java`、`client/ClientSymptoms.java`
**修改**：`MindNetwork`（`sendSymptoms`）、`ClientMind`（症状掩码）、`MindClient`（payload handler + 相机/FOV/tick 监听）、`Mindstate`（每秒 tick、登录/登出/克隆清理）、`MindHudRenderer`（"当前症状"组）、`MindSimulator`（清醒时焦虑缓慢自涨 0.005/s；回归只在低于基线时生效）、lang（+7 键）

**验证记录（`SymptomProbe`，已删除）**

```
SYMPTOMPROBE t=150 server=[TREMOR] client=64 MATCH
SYMPTOMPROBE t=400 server=[TREMOR, PALPITATIONS, SCREEN_SHAKE] client=81 MATCH
SYMPTOMPROBE forced movement_slow for 200 ticks
SYMPTOMPROBE t=520 server=[..., MOVEMENT_SLOW] client=83 slowMod=true MATCH
SYMPTOMPROBE t=760 server=[PALPITATIONS] client=16 slowMod=false MATCH
SYMPTOMPROBE cleared residual=slow=false break=false attack=false
```

- 掩码逐位核对：64=TREMOR、81=64+16+1、83=81+2、19=16+2+1、16=PALPITATIONS，与 `Symptom.bit()` 一致。- 修饰符用强制 MOVEMENT_SLOW 覆盖：激活时 `slowMod=true`，到期 `false`，清理后三个属性均无残留。
- 已知风险：EFFICIENCY_DOWN 的两个修饰符在随机样本里没被抽中，只靠代码同构判断（与 MOVEMENT_SLOW 同一条路径）；FOV 收窄/心跳/手抖属观感项，未逐帧核验，需实机手感确认。

**过程中修掉的 bug**：判定条件原先用 `gameTime % 160 == 0`，而 tick 调用按 `player.tickCount % 20`；两者有偏移，判定窗口可能永远不重合 → 改为 `NEXT_CHECK` 记录"下次判定时间"。

**追加：解离（DISSOCIATION，权重 80，2026-12-03）**

新增视觉症状"解离"：`Symptom.DISSOCIATION`，客户端在 `ClientSymptoms.onCamera` 做摄影机缓动——按帧时间指数平滑（`k = 3.0 + 2.5×blend`，τ≈0.2–0.33 s），把实际朝向与平滑朝向按 `blend` 混合；只做"跟随延迟"，不加任何持续漂移，不转视角时画面完全静止。`blend` 以每秒 2.0 的速率淡入淡出，避免症状起止时跳变。只改渲染朝向，不写回玩家 `yRot/xRot`。

验证（`DissociationProbe`，已删除；强制解离 → 持续转身 15 秒 → 停手 25 秒）：
```
DISSPROBE t=120 lag=-12.0   （转身中：相机落后约 12°）
DISSPROBE t=240 lag=-12.2
DISSPROBE t=360 lag=-10.3
DISSPROBE stop turning at t=400
DISSPROBE t=440 lag=0.001   （停手 2 秒内完全追平）
DISSPROBE t=840 lag=0.5 / t=880 lag=0.2   （残余 ±0.8° 来自同期触发的屏幕颤抖，非解离）
```
结论：解离只在转向时产生落后（约 7–12°），停手后迅速收敛到玩家朝向，没有持续漂移或自转；第一版曾叠加的正弦漂移已按"只要电影摄影机缓动"的要求移除。手感强度可调 `ClientSymptoms` 里的 `k`（越大越跟手）。

---

*清单只描述"要做什么"，不含实现；实现前若与 DESIGN.md 冲突，以 DESIGN.md 为准并回头改本清单。*
