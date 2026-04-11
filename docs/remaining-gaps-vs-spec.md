# 剩余缺口

Updated: `2026-04-09`

本文档记录在当前布局与 `SpecificInformation` 收口之后，仍然故意保持开放或门禁状态的事项。

## 判定顺序

支持结论固定按以下顺序判断：

1. 仓库内规范资产
   - `normative-matrix.json`
   - `field-catalog.json`
   - `xml-mapping-registry.json`
   - `validation-rule-catalog.json`
   - `invoice-type-registry.json`
   - `qr-crc-evidence-catalog.json`
2. 回归测试
3. 生成报表

如果这三层口径不一致，就不能提升支持结论。

## 当前仍开放的缺口

| 缺口 | 仍未放开的原因 | 当前仓库状态 | 何时允许提升 |
| --- | --- | --- | --- |
| 结构化 `XML` 与 `OFD embedded-xml` 路径上的 QR `invoiceCode / crc` | 这两条路径只暴露可由结构化字段直接证明的二维码字段，缺失字段不能靠推断补齐。 | `qr-closure-report.json` 将 `XML` 与 `OFD embedded-xml` 记为 `xml-derived` subset path，`CRC` 结论仍是 `pending-warn`。 | 拿到更强的直接证据，并同步更新资产、测试与报表 |
| CRC 算法提升 | 当前实现故意保留在证据门禁后面。 | `qr-crc-evidence-catalog.json` 与 `qr-closure-report.json` 均保持 `pending-warn`。 | 获得官方证据，或拿到至少两份跨两个票种代码的独立真实样本并稳定指向同一替代算法 |
| `civil_aviation` 详情字段 | 当前公开支持只覆盖头部票种识别，详情字段证据仍不足以形成公开 schema 与规则集。 | PDF closure report 仍将其记为 `blockedHeaderOnly`；结构化 `XML / OFD embedded-xml` 会抑制 `GoodsInfos` 与 `SpecificInformation` 详情输出。 | 字段级证据稳定，且 parser、规则、矩阵、回归一并补齐 |
| `railway` 详情字段 | 与 `civil_aviation` 相同，当前公开支持止于头部层。 | PDF closure report 仍将其记为 `blockedHeaderOnly`；结构化 `XML / OFD embedded-xml` 会抑制详情输出。 | 字段级证据稳定，且 parser、规则、矩阵、回归一并补齐 |
| `tobacco` 与 `electronic_tobacco` 的识别提升 | 这两类票种的识别门禁已审计并锁定，但当前仍然故意保持保守识别。 | 识别后布局主链稳定；自动识别仅允许显式 `templateId` 或明细区明显商品词。卖方名称、备注、标题等弱上下文已被门禁测试锁定为不可提级。 | 出现更强、且不依赖猜测的可见识别信号，并同步进入资产与测试 |
| `7` 个 container-only `SpecificInformation` roots | 根节点存在性已支持，但字段级 child 支持仍故意保持关闭。 | `specific-info-closure-report.json` 继续把它们记为 `container-only` 与 `evidence-insufficient`。 | 获得稳定字段级证据，并补齐 typed schema、映射、规则与回归 |

## 已完成收口的主干事项

以下内容不应再作为主解析缺口重新打开：

- `21` 个票种家族的稳定结构化 `PDF` 主链
- 同一批 `21` 个家族的结构化 `OFD layout parity`
- `SpecificInformation = 18` 个 roots，其中 `11` typed、`7` container-only
- `digital-special-gold` 的稳定金样本基线
- `tobacco / electronic_tobacco` 的识别门禁审计与边界锁定

## 当前建议执行顺序

1. 二维码证据与 CRC 门禁
2. `civil_aviation / railway` 详情字段证据审计
3. `7` 个 container-only roots 的字段级证据审计

## 提升规则

任一能力只有同时满足以下条件，才能从 `blocked / evidence-insufficient / pending` 提升为支持：

- 资产层已有稳定条目
- parser 已在声明的公开面输出
- 测试已锁定行为
- closure report 已反映提升后的状态，且无矛盾
- 仅用于实现验证的 unit/synthetic 样例不能单独充当提升证据
