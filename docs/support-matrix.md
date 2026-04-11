# 支持矩阵

本文档说明当前仓库公开可承诺的支持范围。

这里的所有“已支持 / 门禁 / 边界”结论，都应能回指到以下证据：

- `einvoice-spec/src/main/resources/spec` 下的规范资产
- 解析与校验回归测试
- `einvoice-core/target/reports` 下的 closure report

## 1. 格式层摘要

| 来源路径 | 当前状态 | 对外含义 |
| --- | --- | --- |
| `PDF` | `21` 个已声明票种家族走稳定结构化主链 | 适合直接面向业务消费 |
| `OFD embedded-xml` | 结构化 XML-derived 路径 | 当 OFD 内含 XML 时，使用结构化映射 |
| `OFD layout` | 与同批 `21` 个布局家族完成 parity 审计 | 可作为结构化 OFD 主路径 |
| `OFD text-fallback` | 仅边界 fallback | 不能写成“结构化 OFD 已支持” |
| `XML` | 结构化映射主路径 | 当前最稳定的 canonical path |

## 2. PDF / OFD 结构化票种家族

下表表示：这些票种在 `PDF` 上已经进入稳定布局主链，同时具备显式 `OFD layout` parity 回归。

| 票种代码 | 中文业务含义 | PDF 主链 | OFD parity | 当前对外说明 |
| --- | --- | --- | --- | --- |
| `digital_normal` | 基础普票 | 是 | 是 | 公共字段和标准明细稳定 |
| `digital_special` | 基础专票 | 是 | 是 | 公共字段和标准明细稳定 |
| `construction_service` | 建筑服务 | 是 | 是 | 公共字段与建筑服务详情表稳定 |
| `differential_taxation` | 差额征税 | 是 | 是 | 标准明细与差额要素稳定 |
| `agricultural_sale` | 农产品销售 | 是 | 是 | 识别后布局主链稳定 |
| `agricultural_purchase` | 农产品收购 | 是 | 是 | 识别后布局主链稳定 |
| `photovoltaic_purchase` | 光伏收购 | 是 | 是 | 识别后布局主链稳定 |
| `rare_earth` | 稀土 | 是 | 是 | 识别后布局主链稳定 |
| `refined_oil` | 成品油 | 是 | 是 | 识别后布局主链稳定 |
| `tobacco` | 烟草 | 是 | 是 | 命中识别门禁后布局稳定 |
| `electronic_tobacco` | 电子烟草 | 是 | 是 | 命中识别门禁后布局稳定 |
| `freight_transport` | 货物运输服务 | 是 | 是 | 标准明细与运输要素同源输出 |
| `passenger_transport` | 旅客运输服务 | 是 | 是 | 标准明细与旅客要素同源输出 |
| `medical_outpatient` | 医疗服务门诊 | 是 | 是 | 公共字段与门诊表格稳定 |
| `medical_inpatient` | 医疗服务住院 | 是 | 是 | 公共字段、住院表格与收费清单稳定 |
| `real_estate_sale` | 不动产销售 | 是 | 是 | 标准明细与不动产特定字段稳定 |
| `real_estate_lease` | 不动产经营租赁 | 是 | 是 | 标准明细与不动产特定字段稳定 |
| `toll` | 通行费 | 是 | 是 | 续页与跨页行为已审计 |
| `tractor_harvester` | 拖拉机和联合收割机 | 是 | 是 | 识别后布局主链稳定 |
| `vehicle_vessel_tax_collection` | 代收车船税 | 是 | 是 | 公共字段与明细稳定 |
| `scrap_product_purchase` | 报废产品收购 | 是 | 是 | 当前范围内闭环，不额外承诺独立 `specificInfo` |

## 3. 显式门禁票种

| 票种代码 | 当前状态 | 对外边界 |
| --- | --- | --- |
| `civil_aviation` | `header-only` | 仅头部字段支持，详情字段仍 blocked |
| `railway` | `header-only` | 仅头部字段支持，详情字段仍 blocked |
| `tobacco` | 识别后结构化 | 仍要求显式 `templateId` 或明显商品词 |
| `electronic_tobacco` | 识别后结构化 | 仍要求显式 `templateId` 或明显商品词 |

## 4. SpecificInformation 覆盖

当前 `SpecificInformation` closure report 摘要：

- 总 roots：`18`
- typed roots：`11`
- container-only roots：`7`
- typed roots 缺 XML mapping：`0`

已公开 typed roots：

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

container-only roots：

- `agriculturalProductsSales`
- `agriculturalProductsPurchase`
- `photovoltaicPurchase`
- `rareEarth`
- `refinedOil`
- `tobacco`
- `electronicTobacco`

这里的 container-only 含义是：

- 根节点故意保留为“已识别”
- 但字段级 public child schema 仍未放开
- 不能把 `raw / present` 当成字段级已支持证据

## 5. 二维码覆盖

当前二维码 closure report 摘要：

- 审计路径总数：`5`
- `qr-code` 主路径：`2`
- `xml-derived` 子集路径：`2`
- 默认不可见路径：`1`
- `CRC` 结论：`pending-warn`

| 路径 | 主策略 | 当前对外口径 |
| --- | --- | --- |
| `PDF` | `qr-code` | 可暴露核心字段与可见 CRC |
| `OFD layout` | `qr-code` | 可暴露核心字段与可见 CRC |
| `XML` | `xml-derived` | 只暴露可直接映射的核心字段子集 |
| `OFD embedded-xml` | `xml-derived` | 只暴露可直接映射的核心字段子集 |
| `OFD text-fallback` | `not-visible` | 默认不声明二维码可见 |

## 6. 业务方如何理解这份矩阵

- “稳定结构化主链”表示适合做正式接口接入
- “识别后结构化”表示版式能力稳定，但仍有前置识别门禁
- “header-only”表示只能消费头部字段，不应期待详情明细或完整 `specificInfo`
- “container-only”表示根节点可识别，但字段级对外结构尚未放开

## 7. 对账报表

本文件中的所有口径，应与以下报表保持一致：

- `einvoice-core/target/reports/pdf-profile-closure-report.json`
- `einvoice-core/target/reports/ofd-layout-closure-report.json`
- `einvoice-core/target/reports/qr-closure-report.json`
- `einvoice-core/target/reports/specific-info-closure-report.json`
