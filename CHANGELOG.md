# Changelog

## 0.1.0-preview.1

首个面向 GitHub 公开发布整理的技术预览版本。

### Added

- 补充产品化文档：
  - `README.md`
  - `docs/product-overview.md`
  - `docs/service-governance.md`
  - `docs/roadmap.md`
- 补充接口契约和返回样例说明
- 调试页新增“按需附带诊断数据”开关，默认不再强制返回 diagnostics
- `/validate` 支持直接消费 `/parse` 返回的公开 `invoice` 结构
- 服务侧补充上传大小限制：`20MB`
- 补充 GitHub 公开协作文件：
  - `SECURITY.md`
  - `CODE_OF_CONDUCT.md`
  - `Issue Templates`
  - `Pull Request Template`
- 新增 GitHub Release 自动发布工作流和首发 Release 文案

### Changed

- README 从工程说明收紧为面向外部用户的产品说明
- `support-matrix` 改为更适合业务方和集成方阅读的中文口径
- OpenAPI 描述同步更新公开链路与调试边界

### Notes

- 当前版本仍是技术预览版
- `CRC` 仍保持 `pending-warn`
- `civil_aviation / railway` 仍是 `header-only`
- `tobacco / electronic_tobacco` 仍有识别门禁
