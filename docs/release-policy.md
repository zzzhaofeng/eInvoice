# 版本与发布策略

## 1. 当前策略

当前仓库按“技术预览版”发布。

当前版本：

- `0.1.0-preview.1`

含义：

- API 路径稳定
- 公开主结构稳定
- 已声明能力以报表、测试和规范资产共同约束
- 未放开的门禁项仍可能继续审计和调整

## 2. 兼容性口径

当前默认兼容性承诺如下：

- `/api/v1/einvoices/parse` 与 `/api/v1/einvoices/validate` 路径保持不变
- 统一票面结构继续以：
  - `documentInfo`
  - `buyer`
  - `seller`
  - `totals`
  - `lineItems`
  - `specificInfo`
  - `remarks`
  - `additionalInfo`
  - `taxSupervisionInfo`
  为主
- 新增能力优先通过“稀疏字段补充”实现，不轻易拆新版本

## 3. 可能变化的部分

以下内容在预览阶段仍可能继续收紧：

- 门禁票种的放开范围
- `SpecificInformation` 的字段级提升
- 二维码 `CRC` 证据门禁结论
- 文档、报表与测试的表达方式

以下内容不属于当前仓库版本承诺：

- 仓库内建鉴权
- 仓库内建限流
- 仓库内建租户隔离

## 4. 发布前检查

每次对外发布前，至少确认：

1. `mvn -q test` 通过
2. README 与接口文档同步
3. closure report 与支持声明一致
4. `blocked / evidence gate / pending` 没有被误写成“已支持”

## 5. 变更记录

对外可见变化统一记录在：

- [CHANGELOG.md](../CHANGELOG.md)
