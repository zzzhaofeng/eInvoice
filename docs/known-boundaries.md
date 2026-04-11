# 已知边界

本文档列出当前开源解析器中故意保留的门禁项与开放边界。

这些都不是“静默缺口”，而是要求在代码、测试、报表和文档里同时可见的显式边界。

## 二维码与 CRC

- `documentInfo.qrInfo.*` 是唯一公开二维码字段组。
- 默认公开解析响应只暴露结构化二维码子集：
  `version / invoiceTypeCode / invoiceCode / invoiceNumber / amountIncludingTax / issueDate / crc`
- `rawPayload` 与 `checksum` 继续保留为内部字段，不能泄露到默认公开响应。
- `PDF` 与 `OFD layout` 可通过 `qr-code` 提取暴露二维码字段。
- `XML` 与 `OFD embedded-xml` 只暴露可由结构化字段直接证明的二维码子集。
- `OFD text-fallback` 默认不声明二维码可见。
- 内部注入值或手工补值，不能在没有当前路径 source record 的前提下扩大 `XML / OFD` 的二维码可见范围。
- 当前 `CRC` 结论保持 `pending-warn`。
- 在没有更强证据前，不允许单独替换 CRC 实现；若要调整，必须连同资产、测试、报表和文档一起更新。

## 头部门禁票种

- `civil_aviation` 仍是 header-only。
- `railway` 仍是 header-only。
- 在结构化 `XML` 与 `OFD embedded-xml` 路径上，这两个票种的 `GoodsInfos` 与 `SpecificInformation` 详情内容继续停留在公开面之外。
- 除非详情字段证据完成端到端审计，否则这两个票种不能被描述为“完整支持”。

## 识别门禁票种

- `tobacco` 与 `electronic_tobacco` 继续保留识别门禁。
- 结构化布局能力只有在 profile 识别成功后才开始生效。
- 当前允许的识别信号只有两类：
  - 显式 `templateId`
  - 明细区明显商品词
- 卖方名称、备注、标题等弱上下文不会自动把这两类票种提级。

## 容器级 SpecificInformation 根节点

以下根节点当前故意只作为容器识别：

- `agriculturalProductsSales`
- `agriculturalProductsPurchase`
- `photovoltaicPurchase`
- `rareEarth`
- `refinedOil`
- `tobacco`
- `electronicTobacco`

当前含义：

- 根节点在标准输出与诊断输出中可识别
- 字段级 typed public children 仍未对外声明
- `raw` 与 `present` 只是内部调试辅助，不构成公开支持证据
- 默认公开解析响应不会把这些 root 的调试标记直接暴露出去

## 当前范围选择

- 不引入 OCR
- 不新增 API 版本
- 不做双轨输出
- 不基于单一样本直接提升支持结论
- 不在没有配套资产与回归的情况下自动放开 `blocked / evidence-gated` 字段

## 判断顺序

当需要回答“是否已支持”时，按以下顺序判断：

1. 看 closure report
2. 看 `einvoice-spec/src/main/resources/spec` 下的规范资产
3. 看锁定该行为的回归测试

如果这三层口径不一致，就不能宣称该能力已经支持。
