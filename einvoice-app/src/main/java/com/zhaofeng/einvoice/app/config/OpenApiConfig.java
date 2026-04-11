package com.zhaofeng.einvoice.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/**
 * OpenAPI 基础说明。
 * 这里只补充统一标题、版本和接口定位，详细字段说明仍以仓库内 Markdown 文档为主。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI einvoiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("电子发票解析服务 API")
                .version("v1")
                .description("""
                        统一受理 PDF / OFD / XML 三类电子发票解析与校验。
                        默认解析响应返回统一票面结构；票种差异通过 specificInfo 与少量明细扩展字段表达。
                        校验接口既支持内部 document，也支持直接复用 /parse 响应中的 invoice 结构。
                        如需字段来源、主链与校验细节，请显式打开 includeDiagnostics 或查看仓库文档。
                        """));
    }
}
