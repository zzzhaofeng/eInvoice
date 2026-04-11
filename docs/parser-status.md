# 解析状态

Updated: `2026-04-09`

本文档基于仓库当前生成的 closure report，总结 `einvoice-platform` 的解析状态。

## 项目范围

当前项目聚焦于：

- 数电发票 `PDF / OFD / XML` 输入解析
- 统一归一到共享 `InvoiceDocument` 模型
- 在解析后执行完整性分析与规则校验

项目当前不追求：

- 通用 OCR 能力
- 通用小票/单据识别
- 双轨输出或多版本 API

## 当前闭环概况

当前报表支持的状态如下：

- 已注册 `PDF profile`：`23`
- 稳定结构化 `PDF` 布局家族：`21`
- 结构化 `OFD layout parity` 家族：`21`
- 头部门禁家族：`2`
  - `civil_aviation`
  - `railway`
- `SpecificInformation` roots：`18`
  - typed：`11`
  - container-only：`7`
- 二维码审计路径：`5`
  - `CRC` 仍为 `pending-warn`

## 分格式状态

### XML

- 结构化 XML 仍是最强的 canonical path。
- typed `SpecificInformation` roots 已按 XML registry 做统一映射。
- container-only roots 只保留根级识别，不宣称字段级公开 children。
- `civil_aviation / railway` 在结构化 XML 路径上继续保持 header-only，`GoodsInfos` 与 `SpecificInformation` 详情输出被抑制。

### OFD

- `ofd-embedded-xml` 在存在内嵌 XML 时沿用与 XML 相同的结构化映射。
- `ofd-layout` 是结构化几何路径，并已对 `21` 个家族完成与 PDF 的 parity 审计。
- `ofd-layout-text` 继续只是边界型 fallback，不等同于结构化 OFD 支持。
- `civil_aviation / railway` 在 `ofd-embedded-xml` 路径上也继续保持 header-only。

### PDF

- 已声明的结构化票种家族统一以 `layout-anchor / remark-section / layout-table` 为主链。
- `layout-region` 与 `template-lines` 只保留为 fallback 行为。
- `civil_aviation / railway` 继续故意限制在头部支持范围内。
- `tobacco / electronic_tobacco` 的识别门禁已完成审计：
  - 允许：显式 `templateId`
  - 允许：明细区明显商品词
  - 不允许：卖方名称、备注、标题等弱上下文自动提级

## SpecificInformation 状态

Typed roots：

- `constructionServices`
- `differentialTaxation`
- `freightServices`
- `medicalServiceOutpatient`
- `medicalServicesInpatient`
- `passengerTransportations`
- `realEstateLease`
- `realEstateSales`
- `redEInvoice`
- `taxationOfVehicleAndVesselUseTax`
- `tractorAndHarvester`

Container-only roots：

- `agriculturalProductsSales`
- `agriculturalProductsPurchase`
- `photovoltaicPurchase`
- `rareEarth`
- `refinedOil`
- `tobacco`
- `electronicTobacco`

## 二维码状态

- `PDF` 与 `OFD layout` 可通过 `qr-code` 暴露二维码字段。
- `XML` 与 `OFD embedded-xml` 只暴露可直接映射的二维码字段子集。
- `OFD text-fallback` 默认不声明二维码可见。
- 二维码完整性与规则只对当前路径“可见且应有”的字段生效；内部值不会自行放大 `XML / OFD` 的公开可见范围。
- `CRC` 继续停留在显式证据门禁，不会在证据不足时自动提升。

## 金样本基线

当前金样本门禁固定为：

- `extractionMode = pdf-layout`
- `layoutProfileId = base-digital-special`
- `degradedReasons = []`
- 仅 `1` 条 `qr-crc-format` 告警

## 建议的下一步

如果在当前状态上继续推进，优先级最高的剩余事项是：

1. 二维码证据与 `CRC` 门禁收口
2. `civil_aviation / railway` 详情字段证据审计
3. `7` 个 container-only `SpecificInformation` roots 的字段级证据审计
