# 贡献说明

欢迎基于当前仓库继续改进解析、校验、文档和测试。

## 本地开发

环境要求：

- `Java 17`
- `Maven 3.9+`

常用命令：

```bash
mvn -q test
mvn -q clean install
mvn -q -f einvoice-app/pom.xml spring-boot:run
```

## 提交前建议

提交前建议至少完成：

1. 运行 `mvn -q test`
2. 检查 `README.md` 与 `docs/` 是否需要同步更新
3. 检查是否误引入本地日志、解析结果或内部工作文件

## 代码与文档边界

请保持以下约束：

- 不新增新的公开顶层返回字段，除非契约经过明确设计
- 不把 `blocked / evidence-insufficient / pending` 的能力写成“已支持”
- 不把本地工作笔记、运行日志或临时分析文件提交到仓库
- 默认以 `docs/` 中的正式文档和仓库内测试为准，不依赖外部私有材料
- 默认按当前仓库许可证提交贡献；提交代码即表示你同意贡献内容在本仓库现行许可证下发布

## 目录约定

- `einvoice-app`
  - Web 服务、REST API、调试页面
- `einvoice-core`
  - 核心模型、解析器、分析与校验
- `einvoice-spec`
  - 规范资产与支持矩阵
- `docs`
  - 对外说明文档与示例

请不要把本地临时文件、运行产物或一次性分析文件提交到公开仓库。
