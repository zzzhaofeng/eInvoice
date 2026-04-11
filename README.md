# 电子发票解析平台

[![CI](https://github.com/zzzhaofeng/eInvoice/actions/workflows/ci.yml/badge.svg)](https://github.com/zzzhaofeng/eInvoice/actions/workflows/ci.yml)
[![Release](https://github.com/zzzhaofeng/eInvoice/actions/workflows/release.yml/badge.svg)](https://github.com/zzzhaofeng/eInvoice/actions/workflows/release.yml)

一个面向 `PDF / OFD / XML` 数电发票的统一结构化解析与校验服务。

它的目标不是“每种票维护一套模板脚本”，而是把不同来源的电子发票归一到同一套票面 JSON，再按票种稀疏补充 `specificInfo` 差异字段，方便外部系统稳定接入。

当前基础包名为 `com.zhaofeng.einvoice`。

## 当前发布

- 预览版本：[`v0.1.0-preview.1`](https://github.com/zzzhaofeng/eInvoice/releases/tag/v0.1.0-preview.1)
- 发布定位：技术预览版
- 许可定位：`source-available / 非商用许可`

## 这是什么

`einvoice-platform` 基于 `Spring Boot 3` 与 `Java 17` 构建，采用多模块结构：

- `einvoice-spec`
  - 存放票种注册、字段目录、XML 映射、校验规则、版式 profile 与支持矩阵
- `einvoice-core`
  - 存放统一模型、解析器、完整性分析、规则引擎与 closure report
- `einvoice-app`
  - 存放 Web 服务、REST API、Swagger 与调试页面

## 适合谁用

- 需要把数电发票统一接入到业务系统的后端团队
- 需要批量做票面结构化、归档、核对、对账的财税或票据平台
- 需要把 `PDF / OFD / XML` 三种输入收敛成统一 JSON 的集成项目
- 需要在解析后继续做规则校验、完整性判断的服务端应用

## 典型场景

- 发票上传后自动抽取票面字段，写入业务系统或台账
- 多来源发票统一归档，减少人工录入和票种分支判断
- 外部系统先调用 `/parse` 获取票面 JSON，再调用 `/validate` 做规则校验
- 联调或排障时，按需打开 diagnostics 查看主链、字段来源和降级原因

## 不适合的场景

- 通用 OCR 场景
- 小票、收据、任意版式单据识别
- 需要多个公开 API 版本或双轨输出的项目
- 仅凭单一样本就希望自动放开边界票种或证据门禁项的场景

## 当前能力

当前仓库已经完成的主干能力：

- 统一支持 `PDF / OFD / XML` 三类输入
- 默认公开响应为统一票面结构，不暴露内部调试字段
- 对外固定提供两个接口：
  - `POST /api/v1/einvoices/parse`
  - `POST /api/v1/einvoices/validate`
- `/validate` 支持两种输入方式：
  - 推荐：直接提交 `/parse` 返回的 `invoice` 票面对象
  - 高级：提交内部 `document` 归一化对象
- 已声明的 `PDF` 结构化主链稳定票种家族为 `21`
- 同一批 `21` 个票种家族已完成结构化 `OFD layout` parity 审计
- `SpecificInformation` 当前已收口为 `18` 个 root：
  - typed roots：`11`
  - container-only roots：`7`
- `documentInfo.qrInfo` 是唯一公开二维码出口

当前稳定结构化票种家族：

- `digital_normal`
- `digital_special`
- `construction_service`
- `differential_taxation`
- `agricultural_sale`
- `agricultural_purchase`
- `photovoltaic_purchase`
- `rare_earth`
- `refined_oil`
- `tobacco`
- `electronic_tobacco`
- `freight_transport`
- `passenger_transport`
- `medical_outpatient`
- `medical_inpatient`
- `real_estate_sale`
- `real_estate_lease`
- `toll`
- `tractor_harvester`
- `vehicle_vessel_tax_collection`
- `scrap_product_purchase`

## 当前公开边界

当前仓库刻意保留的公开边界如下：

- `civil_aviation` 与 `railway`
  - 当前仅承诺头部字段支持，详情字段仍为 `blocked`
- `tobacco` 与 `electronic_tobacco`
  - 当前仍有识别门禁，只在显式 `templateId` 或明确商品词命中后进入稳定布局主链
- `7` 个 container-only `SpecificInformation` roots
  - 当前只保留容器级支持，不对外宣称字段级 child schema 已闭环
- 二维码 `CRC`
  - 当前仍处于显式证据门禁，结论保持 `pending-warn`

项目当前不做的事：

- 不引入 OCR
- 不新增 API 版本
- 不做双轨输出
- 不基于单一样本直接提升支持结论

## 对外接入链路

推荐调用顺序：

1. 调 `/api/v1/einvoices/parse` 获取统一票面 JSON
2. 业务系统消费 `invoice.documentInfo / buyer / seller / totals / lineItems / specificInfo`
3. 如需校验，直接把上一步返回的 `invoice` 对象原样提交给 `/api/v1/einvoices/validate`
4. 只有在排障时，才显式使用 `includeDiagnostics=true`

这意味着普通外部调用方不需要依赖内部 `diagnostics.document`，只要原样保留 `validationToken`，也可以完成“解析 -> 校验”的闭环。`validationToken` 已绑定当前票面内容，缺失、过期或篡改后会被 `/validate` 拒绝。

## 服务治理

当前公开仓库提供的是可运行的解析服务基线，不是带完整网关能力的托管平台。默认约定如下：

- 上传大小限制：`20MB`
- 默认解析响应不包含 diagnostics；诊断信息必须显式开启
- 服务端明确不内建鉴权、限流和租户隔离
- 对外部署前必须覆盖 `EINVOICE_PUBLIC_VALIDATION_TOKEN_SECRET`，不要使用默认开发占位值
- 默认不把上传文件持久化到仓库目录，解析按单次请求完成
- 如果要面向真实外部用户开放，应由部署方在仓库外部接入 API Gateway、反向代理或企业内网网关承担治理能力

更细的部署与治理建议见：

- [服务治理说明](docs/service-governance.md)

## 快速开始

环境要求：

- `Java 17`
- `Maven 3.9+`

本地验证：

```bash
mvn -q test
mvn -q clean install
mvn -q -f einvoice-app/pom.xml spring-boot:run
```

启动后可访问：

- 调试页面：`http://localhost:8080/debug.html`
- Swagger UI：`http://localhost:8080/swagger-ui/index.html`
- OpenAPI 文档：`http://localhost:8080/v3/api-docs`

## 接口说明

### 解析接口

`/api/v1/einvoices/parse` 使用 `multipart/form-data`：

- `file`
  - 必填，待解析发票文件
- `sourceFormat`
  - 可选，`AUTO / PDF / OFD / XML`，默认 `AUTO`
- `templateId`
  - 可选，默认 `AUTO`
- `includeDiagnostics`
  - 可选，默认 `false`

### 校验接口

`/api/v1/einvoices/validate` 使用 `application/json`。

推荐做法是直接提交 `/parse` 返回里的 `invoice` 对象，并原样保留其中的 `validationToken`，而不是重新拼内部结构。

详细字段说明见：

- [统一接口契约](docs/api-contract.md)

## 文档导航

- [产品概览](docs/product-overview.md)
- [统一接口契约](docs/api-contract.md)
- [接口返回样例](docs/api-response-examples.md)
- [票种返回结构矩阵](docs/invoice-type-response-matrix.md)
- [服务治理说明](docs/service-governance.md)
- [安全策略](SECURITY.md)
- [社区协作准则](CODE_OF_CONDUCT.md)
- [贡献说明](CONTRIBUTING.md)
- [支持矩阵](docs/support-matrix.md)
- [解析状态](docs/parser-status.md)
- [已知边界](docs/known-boundaries.md)
- [版本与发布策略](docs/release-policy.md)
- [路线图](docs/roadmap.md)

可直接复制的 JSON 样例：

- [docs/examples/parse-basic.json](docs/examples/parse-basic.json)
- [docs/examples/parse-red.json](docs/examples/parse-red.json)
- [docs/examples/parse-freight.json](docs/examples/parse-freight.json)
- [docs/examples/parse-medical-inpatient.json](docs/examples/parse-medical-inpatient.json)
- [docs/examples/parse-civil-aviation-header-only.json](docs/examples/parse-civil-aviation-header-only.json)
- [docs/examples/validate-request-from-parse.json](docs/examples/validate-request-from-parse.json)
- [docs/examples/validate-response.json](docs/examples/validate-response.json)

## 版本状态

当前仓库对外建议按“技术预览版”理解：

- 版本定位：`0.1.0-preview.1`
- API 路径稳定，但实现仍在持续收口边界与证据门禁
- 已声明能力和未放开边界会明确区分，不混写

变更记录见：

- [CHANGELOG.md](CHANGELOG.md)

## 许可说明

本项目采用 [PolyForm Noncommercial 1.0.0](LICENSE)。

这意味着：

- 代码可以公开发布在 GitHub
- 允许个人学习、研究、测试、教育和其他非商用用途
- 不允许将本项目或其衍生版本直接用于商业目的

请注意：

- 严格意义上，这不是 OSI 定义下的标准开源许可证，而是 `source-available`
- 如果未来希望做成标准开源项目，需要改用允许商业使用的许可证
- 具体许可边界以 [LICENSE](LICENSE) 和 [NOTICE](NOTICE) 为准
## `/parse -> /validate` 补充说明

- 若直接把 `/parse` 返回的 `invoice` 回传给 `/api/v1/einvoices/validate`，请原样保留其中的 `validationToken`
- `validationToken` 用于恢复最小校验上下文并绑定当前公开票面，避免公开票面对象在校验时退化为 `AUTO` 规则集或被错配到其他发票
- 只有在需要更完整的内部诊断上下文时，才改用 `diagnostics.document`
