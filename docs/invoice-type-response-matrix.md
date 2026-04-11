# 票种返回结构矩阵

本文档说明不同票种在统一返回结构中的差异。项目对外不是“每种票一套 JSON”，而是在统一主结构中按票种稀疏出现对应字段。

## 1. 阅读方式

所有票种都共享同一套顶层结构：

- `documentInfo`
- `seller`
- `buyer`
- `totals`
- `lineItems`
- `remarks`
- `specificInfo`
- `additionalInfo`
- `taxSupervisionInfo`

差异主要集中在：

- `documentInfo.label`
- `specificInfo.*`
- `lineItems[*]` 的少量扩展字段
- 当前票种的门禁与边界

## 2. 票种矩阵

| 票种代码 | 类型定位 | 公开 `specificInfo` 分支 | `lineItems` 特点 | 当前对外口径 |
| --- | --- | --- | --- | --- |
| `digital_special` | 基础专票 | 无固定专属分支 | 使用统一明细结构 | 稳定结构化主链 |
| `digital_normal` | 基础普票 | 无固定专属分支 | 使用统一明细结构 | 稳定结构化主链 |
| `red_invoice` | 红字叠加特征 | `specificInfo.redEInvoice` | 仍复用底层票种明细 | 作为 overlay 能力叠加在基础或特定票种上 |
| `differential_taxation` | 特定票种 | `specificInfo.differentialTaxation` | 使用统一明细结构 | 稳定结构化主链 |
| `construction_service` | 特定票种 | `specificInfo.constructionServices` | 主明细外还会出现建筑服务详情列表 | 稳定结构化主链 |
| `real_estate_sale` | 特定票种 | `specificInfo.realEstateSales` | 标准明细稳定，特定字段放在 `specificInfo` | 稳定结构化主链 |
| `real_estate_lease` | 特定票种 | `specificInfo.realEstateLease` | 标准明细稳定，特定字段放在 `specificInfo` | 稳定结构化主链 |
| `freight_transport` | 特定票种 | `specificInfo.freightServices[]` | `lineItems` 仍是统一数组，运输要素同时在 typed list 中出现 | 稳定结构化主链 |
| `passenger_transport` | 特定票种 | `specificInfo.passengerTransportations[]` | `lineItems` 仍是统一数组，旅客要素同时在 typed list 中出现 | 稳定结构化主链 |
| `medical_outpatient` | 特定票种 | `specificInfo.medicalServiceOutpatient` | 门诊明细、附加明细按医疗模型公开 | 稳定结构化主链 |
| `medical_inpatient` | 特定票种 | `specificInfo.medicalServicesInpatient` | 住院明细、收费清单、附加明细按医疗模型公开 | 稳定结构化主链 |
| `tractor_harvester` | 特定票种 | `specificInfo.tractorAndHarvester` | 明细仍走统一数组 | 识别后结构化主链稳定 |
| `vehicle_vessel_tax_collection` | 特定票种 | `specificInfo.taxationOfVehicleAndVesselUseTax` | 明细仍走统一数组 | 稳定结构化主链 |
| `toll` | 特定票种 | 无固定专属分支 | 使用统一明细结构，续页行为已审计 | 稳定结构化主链 |
| `scrap_product_purchase` | 特定票种 | 无独立公开子模型 | 使用统一明细结构 | 当前范围内闭环，不额外承诺独立 `specificInfo` |
| `agricultural_sale` | 容器型票种 | 无公开 child schema | 使用统一明细结构 | 票种已识别；`specificInfo` 仅容器级支持 |
| `agricultural_purchase` | 容器型票种 | 无公开 child schema | 使用统一明细结构 | 票种已识别；`specificInfo` 仅容器级支持 |
| `photovoltaic_purchase` | 容器型票种 | 无公开 child schema | 使用统一明细结构 | 票种已识别；`specificInfo` 仅容器级支持 |
| `rare_earth` | 容器型票种 | 无公开 child schema | 使用统一明细结构 | 票种已识别；`specificInfo` 仅容器级支持 |
| `refined_oil` | 容器型票种 | 无公开 child schema | 使用统一明细结构 | 票种已识别；`specificInfo` 仅容器级支持 |
| `tobacco` | 容器型票种 + 识别门禁 | 无公开 child schema | 使用统一明细结构 | 需先通过识别门禁；命中后布局主链稳定 |
| `electronic_tobacco` | 容器型票种 + 识别门禁 | 无公开 child schema | 使用统一明细结构 | 需先通过识别门禁；命中后布局主链稳定 |
| `civil_aviation` | 边界票种 | 无公开详情模型 | 不承诺详情区结构化返回 | 当前仅头部字段支持 |
| `railway` | 边界票种 | 无公开详情模型 | 不承诺详情区结构化返回 | 当前仅头部字段支持 |

## 3. `lineItems` 的统一性说明

虽然票种差异很大，但对外仍统一返回 `lineItems[]`。常见差异是：

- 货运、客运类会使用车辆、行程相关扩展字段
- 医疗类会在 `specificInfo` 中同时返回更细的分组明细
- 不动产、建筑服务等票种会把强语义字段放到 `specificInfo`
- 容器型票种不会因为 root 被识别，就自动公开字段级 child schema

## 4. 当前明确门禁

### 4.1 `civil_aviation / railway`

这两类票当前只承诺头部识别能力，不能写成“完整支持”：

- 可期待：票种识别、票头类公共字段
- 不应期待：详情字段 typed schema、完整明细闭环、完整 `specificInfo`

### 4.2 `tobacco / electronic_tobacco`

这两类票当前有识别门禁，允许的命中方式只有：

- 显式 `templateId`
- 明细区明显商品词

不会仅凭弱上下文自动落到烟草类 profile。

## 5. 建议调用方如何消费

- 把 `invoice.documentInfo`、`buyer`、`seller`、`totals`、`lineItems` 作为通用主结构消费
- 把 `specificInfo` 当作按票种稀疏出现的可选区域消费
- 对 `civil_aviation / railway` 不要假定存在详情字段
- 对容器型票种，不要把 `specificInfo` 未公开 child schema 误解成解析失败
- 需要调试主链、字段来源、完整性或校验结果时，再显式使用 `includeDiagnostics=true`
