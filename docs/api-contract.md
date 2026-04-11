# 统一接口契约

本文档说明当前公开接口的统一请求与返回结构。项目对外返回采用同一套主结构，不为每一种票种拆分成完全不同的 JSON Schema。

## 1. 总体约定

- 公开接口：
  - `POST /api/v1/einvoices/parse`
  - `POST /api/v1/einvoices/validate`
- 默认解析响应只返回公开票面字段
- 只有 `includeDiagnostics=true` 时，才额外返回诊断视角数据
- `/validate` 推荐直接消费 `/parse` 返回里的 `invoice` 对象
- 所有 DTO 采用 `NON_EMPTY` 语义：
  - 字段为空
  - 当前票种不适用
  - 当前路径未提取到
  以上三种情况都会直接省略该字段

## 2. 解析接口

### 2.1 请求

`POST /api/v1/einvoices/parse`

请求类型：`multipart/form-data`

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `file` | file | 是 | 待解析的发票文件，支持 `PDF / OFD / XML` |
| `sourceFormat` | string | 否 | 来源格式，取值：`AUTO / PDF / OFD / XML`，默认 `AUTO` |
| `templateId` | string | 否 | 显式指定票种模板或保留 `AUTO` 自动识别 |
| `includeDiagnostics` | boolean | 否 | 是否返回内部诊断数据，默认 `false` |

### 2.2 顶层响应

```json
{
  "invoice": {
    "...": "..."
  },
  "diagnostics": {
    "...": "..."
  }
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `invoice` | object | 默认公开返回的统一票面结构 |
| `diagnostics` | object | 仅 `includeDiagnostics=true` 时返回，供调试与排障使用 |

## 3. 统一票面结构

`invoice` 固定采用同一套主结构：

```json
{
  "validationToken": "protected-token",
  "documentInfo": {},
  "seller": {},
  "buyer": {},
  "totals": {},
  "lineItems": [],
  "remarks": {},
  "specificInfo": {},
  "additionalInfo": {},
  "taxSupervisionInfo": {}
}
```

### 3.1 顶层字段说明

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `validationToken` | string | 公开票面校验令牌。该令牌经过保护并绑定当前 `invoice` 内容；若直接把 `/parse` 返回的 `invoice` 回传给 `/validate`，请原样保留 |
| `documentInfo` | object | 票头与票种识别信息 |
| `seller` | object | 销方信息 |
| `buyer` | object | 购方信息 |
| `totals` | object | 金额汇总 |
| `lineItems` | array | 票面明细行，统一数组结构 |
| `remarks` | object | 备注、签章人与银行信息 |
| `specificInfo` | object | 票种特有信息，按票种稀疏出现 |
| `additionalInfo` | object | 附加信息与交易记录 |
| `taxSupervisionInfo` | object | 税务监管补充信息 |

## 4. 公共字段说明

### 4.1 `documentInfo`

| 字段 | 说明 |
| --- | --- |
| `invoiceNumber` | 发票号码 |
| `issueDate` | 开票日期 |
| `title` | 票面标题 |
| `invoiceTypeCode` | 发票类型代码 |
| `invoiceTypeName` | 发票类型名称 |
| `eInvoiceTypeCode` | 数电票种代码 |
| `eInvoiceTypeName` | 数电票种名称 |
| `generalOrSpecialVatCode` | 普专票分类代码 |
| `generalOrSpecialVatName` | 普专票分类名称 |
| `redBlueFlag` | 红蓝字标记 |
| `label` | 票面标签 |
| `platformNumber` | 平台编号 |
| `qrInfo` | 公开二维码子结构 |

### 4.2 `documentInfo.qrInfo`

默认公开二维码字段如下：

| 字段 | 说明 |
| --- | --- |
| `version` | 二维码版本 |
| `invoiceTypeCode` | 二维码中的票种代码 |
| `invoiceCode` | 发票代码，若当前路径不可直接证明则不返回 |
| `invoiceNumber` | 发票号码 |
| `amountIncludingTax` | 价税合计 |
| `issueDate` | 开票日期 |
| `crc` | 二维码 CRC，若当前路径不可见则不返回 |

默认公开响应不会暴露：

- `rawPayload`
- `checksum`
- `parseMetadata`

### 4.3 `seller` / `buyer`

`seller` 与 `buyer` 结构一致：

| 字段 | 说明 |
| --- | --- |
| `name` | 名称 |
| `taxId` | 纳税人识别号 |
| `address` | 地址 |
| `phone` | 电话 |
| `account` | 开户信息原文 |
| `bankName` | 开户银行 |
| `bankAccount` | 银行账号 |
| `naturalPersonFlag` | 自然人标记 |

### 4.4 `totals`

| 字段 | 说明 |
| --- | --- |
| `amountExcludingTax` | 不含税金额 |
| `taxAmount` | 税额 |
| `amountIncludingTax` | 价税合计 |
| `amountIncludingTaxUpper` | 价税合计大写 |
| `specialTaxRateDescription` | 特殊税率说明 |

### 4.5 `lineItems[]`

所有票种的明细统一放在 `lineItems` 数组中。常见字段如下：

| 字段 | 说明 |
| --- | --- |
| `serialNumber` | 行号 |
| `name` | 项目名称 |
| `model` | 规格型号 |
| `unit` | 单位 |
| `count` | 数量 |
| `price` | 单价 |
| `amount` | 金额 |
| `taxRate` | 税率数值 |
| `taxRateDisplay` | 税率展示文案 |
| `taxAmount` | 税额 |
| `amountIncludingTax` | 含税金额 |
| `taxClassificationCode` | 税收分类编码 |
| `lineNature` | 行性质 |
| `preferentialPolicyFlag` | 优惠政策标识 |
| `correspondingBlueLineNumber` | 红字对应蓝字行号 |

部分票种会额外复用这些扩展字段：

| 字段 | 说明 |
| --- | --- |
| `plateNumber` | 车牌号 |
| `vehicleType` | 车辆类型 / 交通工具类型 |
| `travelDateStart` | 行程起始日期 |
| `travelDateEnd` | 行程结束日期 |

### 4.6 `remarks`

| 字段 | 说明 |
| --- | --- |
| `remark` | 备注正文 |
| `payee` | 收款人 |
| `reviewer` | 复核人 |
| `drawer` | 开票人 |
| `paymentChannel` | 支付渠道 |
| `transactionNumber` | 交易单号 |
| `bankInfos` | 备注区提取出的银行信息列表 |

## 5. `specificInfo` 规则

`specificInfo` 不是所有票种都会出现，也不是所有票种都有字段级公开子结构。

### 5.1 当前已公开的 typed 分支

| 分支 | 说明 |
| --- | --- |
| `differentialTaxation` | 差额征税 |
| `redEInvoice` | 红字信息 |
| `constructionServices` | 建筑服务 |
| `realEstateSales` | 不动产销售 |
| `medicalServicesInpatient` | 医疗服务住院 |
| `medicalServiceOutpatient` | 医疗服务门诊 |
| `tractorAndHarvester` | 拖拉机和联合收割机 |
| `realEstateLease` | 不动产经营租赁 |
| `freightServices` | 货物运输服务列表 |
| `passengerTransportations` | 旅客运输服务列表 |
| `taxationOfVehicleAndVesselUseTax` | 代收车船税 |

### 5.2 当前不作为公开 child schema 暴露的容器节点

这些 root 在内部模型中会被识别，但默认公开响应不直接暴露其 `present/raw` 调试语义，也不宣称字段级闭环：

- `agriculturalProductsSales`
- `agriculturalProductsPurchase`
- `photovoltaicPurchase`
- `rareEarth`
- `refinedOil`
- `tobacco`
- `electronicTobacco`

## 6. 诊断模式

当 `includeDiagnostics=true` 时，响应会额外附带：

| 字段 | 说明 |
| --- | --- |
| `document` | 内部完整 `InvoiceDocument` |
| `metadata` | `parseMetadata`，包含主链、来源、降级原因等 |
| `completeness` | 完整性分析结果 |
| `validation` | 校验执行结果 |

该部分仅用于调试和排障，不建议作为默认公网契约消费。

## 7. 校验接口

### 7.1 请求

`POST /api/v1/einvoices/validate`

请求类型：`application/json`

推荐请求：

```json
{
  "invoice": {},
  "scope": "DOCUMENT_ONLY"
}
```

高级请求：

```json
{
  "document": {},
  "generationContext": {},
  "scope": "DOCUMENT_ONLY"
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `invoice` | object | 否 | 推荐。直接复用 `/parse` 返回里的公开票面结构，并原样保留其中的 `validationToken` |
| `document` | object | 否 | 高级模式。传入内部归一化对象 |
| `generationContext` | object | 否 | 生成/合规校验上下文 |
| `scope` | string | 否 | `DOCUMENT_ONLY` 或 `FULL_COMPLIANCE`，默认 `DOCUMENT_ONLY` |

补充说明：

- `invoice` 与 `document` 至少提供一个
- 普通外部调用方优先使用 `invoice`，并保持 `validationToken` 不变；缺失、过期或篡改 token 会被拒绝
- 只有在需要更完整上下文或内部诊断能力时，再使用 `document`

### 7.2 响应

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `passed` | boolean | 是否通过 |
| `scope` | string | 实际执行范围 |
| `executedRuleCount` | integer | 已执行规则数 |
| `skippedRuleCount` | integer | 跳过规则数 |
| `findings` | array | 校验结果明细 |

## 8. 调用方需要特别注意的几点

- 返回结构是统一大结构，票种差异主要体现在 `specificInfo` 和少量 `lineItems[*]` 扩展字段
- 不要把“字段未返回”直接理解成“解析失败”，它也可能代表“当前票种不适用”或“当前路径不可见”
- 默认公开响应不包含 `parseMetadata`
- 若需要排查主链、字段来源或降级原因，请显式使用 `includeDiagnostics=true`
- 普通业务链路可以直接走 `/parse -> 取 invoice -> /validate`
- 代表性 JSON 可直接参考 [接口返回样例](api-response-examples.md)
- 票种差异请结合 [票种返回结构矩阵](invoice-type-response-matrix.md) 阅读
