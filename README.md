# 国有林场木材检尺服务（timber-scaling）

检尺员在楞场逐根上报原木的**小头去皮短径、长径、材长**（以及弯曲、腐朽检量值），
服务按国家《原木材积表》(GB/T 4814-2013) 计算单根材积，按《原木检验》(GB/T 144)
完成检尺径/检尺长进级与缺陷评定，最终把**同一车里不同树种、不同等级的原木分开汇总计价**，
输出检尺码单（文本 / CSV / JSON）并提供 HTTP API。

纯 Java 17 实现，核心检尺引擎零外部框架依赖；HTTP 层使用 JDK 内置 `HttpServer`，
JSON 使用 Jackson；构建用 Gradle（附 Wrapper），测试 JUnit 5。

---

## 1. 业务规则与标准依据

所有关键口径均按现行国标原文实现，并用标准扫描表数值逐格核对（见 `data/gbt4814-verified-cells.csv`
与 `VolumeCalculatorTest`，40 个测试全部通过）。

### 1.1 检尺径（小头去皮径）

依据 GB/T 144-2003 第 4.3/4.7/4.8 条及 GB/T 144 修订征求意见稿 4.3：

1. 直径一律**扣除树皮、树腿和肥大部分**；
2. 在小头断面通过中心**先量短径 d₁**，再通过短径中心**垂直量长径 d₂**（量至毫米，不足 1mm 舍去）；
3. `d₂ − d₁ ≥ 2.0 cm`：取长短径平均值 `d₀=(d₁+d₂)/2` 再进舍；
   `d₂ − d₁ < 2.0 cm`：以短径 `d₀=d₁` 进舍；
4. 进级：
   - `d₀ < 14 cm`：按 **1 cm** 进级，小数部分**足 0.5 cm 进 1、不足舍去**（四舍五入到整厘米）。
     标准明确 **直径 13.5 cm 可进为 14 cm**；
   - `d₀ ≥ 14 cm`：按 **2 cm** 进级，2 cm 单位内尾数**足 1 cm 进一级、不足舍去**，
     即进到偶数径级（阈值在奇数厘米：`14.9→14`、`15.0→16`）。

> 边界示例：`12.4→12`、`12.5→13`、`13.4→13`、`13.5→14`、`20.3→20`、
> `短16.0/长20.4（差4.4）→ 平均18.2 → D=18`、`短18/长20（差正好2）→ 平均19 → D=20`。

### 1.2 检尺长（进级后尾数舍掉）

依据 GB/T 144「材长量至厘米，不足 1cm 舍去」与 GB/T 4814 表 1 的 **0.2 m 列距**，
并按本场确定的规则实现为**向下截断进级**：

1. 材长以米上报，先截到厘米（不足 1cm 舍去）；
2. 按 **0.2 m（20 cm）一个长级向下取整，进级后剩下的尾数一律舍掉**（只舍不进）。

例：`4.17 m → 检尺长 4.0 m`（舍 0.17）；`3.99 → 3.8`；`4.20 → 4.2`；`1.60 → 1.6`。
步长在 `LengthGrader` 构造参数中可配（如短原木段改用 0.5 m 档）。

> 注：GB/T 144 另规定产品标准长级**负公差**内可保留原检尺长（如 3.98m 对 4.0m 长级
> 在负公差内仍按 4.0 计）。本服务按题设「尾数舍掉」的本场口径做截断；若林场合同采用
> 公差保留口径，只需在 `LengthGrader` 增加公差映射策略，不影响其他模块。

### 1.3 原木材积（GB/T 4814-2013 四段公式）

入参必须是**进级后的检尺径 D（cm，整数）与检尺长 L（m）**。2013 版把短原木、
超长原木纳入标准，共四段公式（`VolumeBranch`）：

| 分段 | 适用 D / L | 公式（V，m³） | 修约 |
|---|---|---|---|
| 小径原木 `SMALL` | D 4~13，L 2.0~10.0 | `V = 0.7854·L·(D + 0.45L + 0.2)² / 10000` | D 4~7 保留 **4 位**小数 |
| 原木 `LARGE` | D 14~120，L 2.0~10.0 | `V = 0.7854·L·[D + 0.5L + 0.005L² + 0.000125·L·(14−L)²·(D−10)]² / 10000` | D≥8 保留 **3 位** |
| 短原木 `SHORT` | D 8~120，L 0.5~1.9 | `V = 0.8·L·(D + 0.5L)² / 10000` | 3 位 |
| 长原木 `LONG` | D 14~120，L 10.2~20.0 | `V = 0.8·L·(D + 0.5L)² / 10000` | 3 位 |

修约用 `BigDecimal HALF_UP`（国标四舍五入）。**逐根先修约成表值再汇总**，
与检尺员逐根查表、码单相加的结算口径一致（而不是先累加未修约值再修约）。

核对证据（节选，完整 50+ 格值见 CSV 与测试）：

- 速查值：`D6/L2→0.0079`、`D10/L2→0.019`、`D14/L2→0.036`、`D20/L4→0.160`、
  `D30/L6→0.549`、`D40/L1→0.131`（短）、`D30/L12→1.244`（长）；
- GB/T 4814-2013 扫描表格值：`D20/L19→1.323`、`D20/L20→1.440`、`D14/L19→0.839`、
  `D40/L20→4.000`、`D70/L19→9.607`、`D100/L20→19.360`、`D120/L18→23.963`、
  `D120/L20→27.040` 等，程序输出与表值**逐格一致**。

### 1.4 弯曲、腐朽的降等与扣尺

缺陷限度默认采用 **GB/T 143-2006《锯切用原木》表 1**（`config/defect-policy.json` 可改）：

| 缺陷 | 检量指标（分母均为检尺径 D，弯曲为内曲水平长 l） | 一等 | 二等 | 三等 | 超过 |
|---|---|---|---|---|---|
| 弯曲 | 最大拱高 h / 内曲水平长 l | ≤1.5% | ≤3% | ≤6% | 等外（次加工） |
| 心材腐朽 | 腐朽调整圆直径 / D（小头） | 不允许（=0） | ≤40% | ≤60% | 等外 |
| 边材腐朽 | 最大径向深度 / D（弧长≤半周长时深度折半） | 不允许 | ≤10% | ≤20% | 等外 |

评定原则（GB/T 144）：

- 多种缺陷并存时**以降等最低（最差）的一种为准**；
- 同一断面心腐与边腐**同属二等限度再降一等、同属三等限度降为等外（次加工）**
  （样例 L010：心腐 40% + 边腐 10% → 二等+二等 → **三等**）；
- 尺寸截位：弯曲拱高/内曲水平长量至厘米、不足 1cm 舍去；腐朽直径/深度量至毫米、不足 1mm 舍去。

**降等与扣尺两种处置都支持**，由策略开关决定：

- 默认 `applyRotAreaDeduction=false`：只按限度**降等**，码单按最终等级单价计价
  （这是国标分等计价的主口径）；
- 扣尺口径 `config/defect-policy-deduction.json`（CLI `--policy deduction`、
  API `?policy=deduction`）：在降等阶梯之外，对心腐按腐朽调整圆面积占断面比例
  `rate = (d_腐 / D)²` 扣减结算材积（封顶 80%），码单同时列示检尺材积、扣尺比例、
  结算材积。林场也可在策略 JSON 中把各档改成固定扣减比例或调整限度。

> 节子、裂纹、虫眼、扭转纹、偏枯、外伤等缺陷本版本未录入检量项（模型已留扩展位）；
> 样例与接口聚焦题设的弯曲、腐朽。实际出单时这些缺陷可按同一 `DefectPolicy` 阶梯扩展。

### 1.5 材积表里查不到的长度/径级怎么处理（本场策略决定）

行业做法与本服务的处置（`ScalingEngine.OutOfRangePolicy`，默认 `MANUAL_REVIEW`）：

1. **标准网格内的组合不存在「查不到」**：表 1 本身就是由 1.3 的四段公式生成的修约值，
   程序以官方公式为准计算，结果即表值，并在 `VolumeResult.source` 标注口径；
2. **落在 GB/T 4814-2013 查定范围（D 4~120 cm、L 0.5~20.0 m）内、但不在表列网格上的组合**
   （如进级后的 1.8m、分段边界附近）：直接套用对应分段官方公式计算，正常出单；
3. **超出标准查定范围或违反分段约束的组合**——例如 `D<4`（样例 L013 的 3.4→D3）、
   `D>120`、`L<0.5`、`L>20`、短原木段 `D<8`、长度空档 `1.9<L<2.0` 或 `10.0<L<10.2`、
   长原木段 `D<14`——**不做无依据的公式外推**（常规主公式的尖削修正项在 L>10 后
   会失真，短/长公式也有明确径级约束）：
   - `MANUAL_REVIEW`（默认）：该根标记 `includedInSheet=false`，**不进入码单汇总与金额**，
     进入码单末尾「异常 / 待人工处理清单」并写明原因，由检尺技术员/检验员按行业惯例处理：
     按标准说明与木材交易惯例，这类情况由**供需双方在合同中约定计量方法**
     （实测材积、围径换算、或改用《原条材积表》LY/T 1293 等）；
   - `EXCLUDE`：直接剔除，仅留异常记录；
   - `USE_FORMULA`：仍按最接近的官方分段公式给出**外推参考值**，结果带显著告警，
     仅供内部核算，不得作为法定表内结算依据。

---

## 2. 码单与分树种、分等级计价

`ManifestService` 对一车（一个 `TruckManifest`）逐根检尺后：

- 汇总键为 **`树种代码 + 最终等级`**，每个分组输出：根数、检尺材积合计、结算材积合计、
  单价、金额、包含的单号；
- 单价解析优先级（`PriceBook`，`config/species-prices.json`）：
  **树种协议价 → 树种大类默认价（针叶/阔叶）→ 全场默认价**；查不到价的分组不中断出单，
  金额留空并在码单告警「待价格科确认」；
- 分组金额 = `组结算材积合计 × 单价`，`BigDecimal` 保留两位（HALF_UP）；
  码单合计金额为各分组金额之和；
- 输出三种形态：
  - 文本检尺码单（中文按显示宽度对齐，含表头、逐根明细、树种等级汇总、异常清单、依据声明）；
  - UTF-8 CSV 明细（含全部检尺过程量与评定轨迹，供 Excel/对账系统导入）；
  - 结构化 JSON（`ManifestSheet`，供前端/业务系统对接）。

样例车次 `samples/truck-001.json`（13 根、6 个树种）的结果：12 根计入、1 根（L013）
转人工；10 个树种×等级分组；检尺材积 6.534 m³；默认降等口径金额 **¥7,535.07**；
启用扣尺口径后结算材积 6.390 m³、金额 **¥7,429.59**。完整成品见
`samples/码单示例-truck-001.txt` 与 `samples/码单明细示例-truck-001.csv`。

---

## 3. 工程结构

```
src/main/java/com/forestfarm/timber/
├── model/            领域模型：LogReport/TruckManifest、Grade、SpeciesGroup、
│                     GradedDimensions、VolumeResult、DefectDecision、ScaledLog、
│                     SpeciesCatalog
├── scaling/          检尺核心：DiameterGrader（径级进级）、LengthGrader（长级截断）、
│                     VolumeCalculator（GB/T4814 四段公式）、VolumeBranch、ScalingEngine
├── policy/           DefectPolicy（可配置阶梯）、DefectEvaluator（弯曲/腐朽评定、并发降等、扣尺）
├── pricing/           PriceBook / PriceQuote（树种×等级价格本）
├── manifest/         ManifestService（车次→码单、分组计价）、ManifestSheet、GroupLine、ExceptionLine
├── report/           SheetFormatter（文本码单 + CSV）
├── config/           Json、ConfigLoader（外部 config/ 优先，classpath 兜底）
├── web/              ScaleHttpServer（JDK HttpServer REST API）
└── cli/              ManifestCli（sheet / scale / serve / version）
src/main/resources/config/   内置默认价格本与两套缺陷策略（随 jar 打包）
src/test/java/...           40 个 JUnit 5 测试（边界、国标格值驱动、评定、整车、HTTP）
data/gbt4814-verified-cells.csv   人工转录的国标表核对格值
config/                     可直接编辑的运行配置（与 resources 内默认一致，部署时改这里）
samples/                    样例车次、单根上报、生成的码单示例
```

---

## 4. 构建、测试与运行

要求 **JDK 17+**（本机已用 Homebrew OpenJDK 17/21 验证；Gradle Wrapper 9.9.2）。

```bash
# 运行全部测试（含国标格值数据驱动与 HTTP 冒烟）
./gradlew test

# 构建可安装分发包（生成 build/install/timber-scaling/，含启动脚本与依赖）
./gradlew installDist

# 直接用 Gradle 跑 CLI（工作目录为项目根，自动读取 config/ 与 samples/）
./gradlew run --args='sheet samples/truck-001.json --csv build/码单.csv --json build/sheet.json'

# 或用安装好的发行版
./build/install/timber-scaling/bin/timber-scaling sheet samples/truck-001.json \
    --policy deduction --json build/sheet-deduct.json --csv build/码单-deduct.csv
./build/install/timber-scaling/bin/timber-scaling scale samples/one-log.json
./build/install/timber-scaling/bin/timber-scaling serve --host 0.0.0.0 --port 8080
```

CLI 约定：`sheet` 遇到异常/待人工原木时正常出单并以退出码 `3` 结束（便于调度系统感知），
参数错误退出 `2`。

### HTTP API

```bash
# 健康检查 / 策略版本
curl http://127.0.0.1:8080/health
curl http://127.0.0.1:8080/api/policy

# 材积查询（d/l 必须是进级后的检尺值）
curl 'http://127.0.0.1:8080/api/volume?d=20&l=4'
# → {"scalable":true,"branch":"LARGE","rawVolumeM3":0.160176...,"volumeM3":0.16,"decimals":3,...}

# 单根上报 → 完整检尺结果（含等级、参考单价/金额）
curl -X POST http://127.0.0.1:8080/api/scale/log \
  -H 'Content-Type: application/json' \
  -d '{"logId":"H1","speciesCode":"SHANMU","shortDiameterCm":13.5,"lengthM":2.4}'

# 一车上报 → 检尺码单 JSON（分组/合计/异常）；?policy=deduction 切换扣尺口径
curl -X POST 'http://127.0.0.1:8080/api/scale/manifest?policy=default' \
  -H 'Content-Type: application/json' --data-binary @samples/truck-001.json
```

### 上报 JSON 格式

```json
{
  "truckNo": "CL-20261202-07",
  "yard": "三号楞场",
  "scaler": "王建国",
  "date": "2026-12-02",
  "logs": [
    {
      "logId": "L003",
      "speciesCode": "LUOYESONG",
      "shortDiameterCm": 16.0,
      "longDiameterCm": 20.4,
      "lengthM": 6.0,
      "defects": { "archCm": 18, "innerLengthCm": 600 },
      "note": "椭圆形断面；弯曲率3.0%卡二等"
    },
    {
      "logId": "L004",
      "speciesCode": "SHANMU",
      "shortDiameterCm": 22.0,
      "lengthM": 3.85,
      "defects": { "heartRotDiameterCm": 8.8 }
    }
  ]
}
```

`defects` 四个检量值均可缺省；`edgeArcHalf=true` 表示边腐弧长不超过断面周长一半
（深度折半）。单根接口的请求体就是 `logs` 数组中的一个元素。

### 配置定制（不改代码）

- `config/species-prices.json`：树种代码、名称、针叶/阔叶大类、四个等级单价、
  大类默认价与全场默认价。**当前价格为示例占位**，上线前由林场价格科替换为真实价目。
- `config/defect-policy.json`：弯曲/心腐/边腐的限度档（`upToPercent` 含上界、升序）、
  心边腐并发是否再降等、是否启用腐朽面积扣尺、扣尺封顶比例。
- `config/defect-policy-deduction.json`：扣尺口径示例。
- 配置目录解析顺序：`--config-dir` → 环境变量 `TIMBER_CONFIG_DIR` → 工作目录 `config/`
  → classpath 内置默认。

---

## 5. 验证情况

- `./gradlew test`：**40 个测试、0 失败、0 错误**（JDK 17）。
  - 径级/长级边界（13.5→14、差 2cm 取平均、0.2m 截断等）；
  - `data/gbt4814-verified-cells.csv` 中 **50+ 个 GB/T 4814-2013 官方表格值**逐格断言；
  - 弯曲/腐朽阶梯、心边腐并发降等、面积扣尺；
  - 样例整车码单的分组、金额（¥7,535.07）、异常归集；
  - HTTP 接口冒烟（含 400 错误路径）。
- CLI 与 HTTP 均已用 `samples/truck-001.json` 实跑核对，结果与独立 Python 复算一致。

## 6. 生产化接入建议

当前工程是可直接运行的检尺规则服务与参考实现；接入林场真实系统时建议：

1. 用 Spring Boot 包装 `ScalingEngine`/`ManifestService`（核心类已是无框架 POJO，可直接注入），
   加 Spring MVC、参数校验、Spring Security/鉴权与操作审计；
2. 码单与上报记录落库（车、根、检尺过程量、评定轨迹、复核状态），支持检尺员 App 离线录入后上传；
3. 价格本与缺陷策略改为数据库/配置中心版本化管理，保留每次出单的策略版本号（`ManifestSheet.policyVersion` 已带）；
4. 接入地方法规/本场《木材检尺规程》时，把长级公差、节子/裂纹等缺陷阶梯补进 `DefectPolicy`；
5. 对外结算凭证建议增加检尺员、检验员双签与码单防伪（二维码/签章）。

## 7. 标准与参考资料

- [GB/T 4814-2013《原木材积表》国家标准全文信息（全国标准信息公共服务平台）](https://openstd.samr.gov.cn/bzgk/std/newGbInfo?hcno=252667B5251AE36B6ABF64BE4C2E32C1)
- [GB/T 4814-2013 标准扫描件（含表 1 续表与前言，antpedia 镜像）](https://img.antpedia.com/standard/files/pdfs_ora/CN-GB/edd/GB_T%204814-2013_6875.pdf)
- [GB/T 144-2003《原木检验》PDF（cossim 镜像）](https://www.cossim.com/site/assets/files/3053/gbt144-2003.pdf)
- [GB/T 144《原木检验》修订征求意见稿（国家标准计划 2021002351）](https://std.samr.gov.cn/dcpspTools/gbPlan/download?path=%2Fzxd%2F2021002351%2F20_%E6%A0%87%E5%87%86%E8%B5%B7%E8%8D%89%2F20_WD_2021002351_%E5%8E%9F%E6%9C%A8%E6%A3%80%E9%AA%8C.pdf)
- [GB/T 143-2006《锯切用原木》PDF（antpedia 镜像，表 1 缺陷允许限度）](https://img.antpedia.com/standard/files/pdfs_ora/CN-GB/793/GB_T%20143-2006.pdf)
- [GB/T 143-2017《锯切用原木》国家标准信息](https://openstd.samr.gov.cn/bzgk/std/newGbInfo?hcno=DFD1025022DD6B3C64CDF06BE01CD565)
- [《中国与俄罗斯、美国、日本原木检验标准比较研究》，世界林业研究 2021](https://journals.caf.ac.cn/article/doi/10.13348/j.cnki.sjlyyj.2020.0100.y?viewType=HTML)
- [原木材积表公式与检量说明（中国木业信息网）](http://www.wood168.net/timbertech/2624.html)
- [GB/T 4814-2013 四段公式实现参考（易工具木材材积计算器）](https://easy-utils.com/timber-volume-calculator.html)

> 说明：本服务实现的是标准规定的检尺计算与分等口径；正式结算以检尺员、检验员复核签字、
> 本场规程与购销合同约定为准。示例价格为占位数据。
