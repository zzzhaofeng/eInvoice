# 接口返回样例

本文档给出几类代表性返回示例，帮助调用方理解统一结构下的票种差异。

说明：

- 所有样例都基于公开响应结构整理，不展示内部 `parseMetadata`
- 所有样例都遵循 `NON_EMPTY` 语义，空字段默认省略
- 样例只用于说明结构，不代表真实票面全量字段
- 对应的可复制 JSON 文件位于 [docs/examples](examples)

## 1. 基础普票 / 专票类

这类票通常只使用公共字段和标准 `lineItems`，没有公开的专属 `specificInfo` 分支。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000012345678",
      "issueDate": "2026-04-10",
      "title": "电子发票（普通发票）",
      "invoiceTypeCode": "82",
      "invoiceTypeName": "增值税电子普通发票",
      "eInvoiceTypeCode": "02",
      "eInvoiceTypeName": "数字化电子发票（普通发票）",
      "generalOrSpecialVatCode": "02",
      "generalOrSpecialVatName": "普通发票",
      "platformNumber": "12345678901234567890",
      "qrInfo": {
        "version": "01",
        "invoiceTypeCode": "32",
        "invoiceNumber": "24442000000012345678",
        "amountIncludingTax": 113.00,
        "issueDate": "20260410",
        "crc": "12345678"
      }
    },
    "buyer": {
      "name": "购方示例有限公司",
      "taxId": "91420100EXAMPLE01"
    },
    "seller": {
      "name": "销方示例有限公司",
      "taxId": "91420100EXAMPLE99",
      "bankName": "中国银行武汉分行",
      "bankAccount": "420000000000000001"
    },
    "totals": {
      "amountExcludingTax": 100.00,
      "taxAmount": 13.00,
      "amountIncludingTax": 113.00,
      "amountIncludingTaxUpper": "壹佰壹拾叁元整"
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "咨询服务",
        "model": "标准版",
        "unit": "次",
        "count": 1,
        "price": 100.00,
        "amount": 100.00,
        "taxRate": 0.13,
        "taxRateDisplay": "13%",
        "taxAmount": 13.00
      }
    ],
    "remarks": {
      "payee": "张三",
      "reviewer": "李四",
      "drawer": "王五"
    }
  }
}
```

## 2. 红字发票

红字能力是 overlay，不会单独替代基础票种公共结构；它主要体现在 `specificInfo.redEInvoice`。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000022334455",
      "issueDate": "2026-04-10",
      "title": "电子发票（普通发票）",
      "redBlueFlag": "RED",
      "invoiceTypeName": "增值税电子普通发票"
    },
    "buyer": {
      "name": "购方示例有限公司"
    },
    "seller": {
      "name": "销方示例有限公司"
    },
    "totals": {
      "amountIncludingTax": -113.00
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "咨询服务",
        "amount": -100.00,
        "taxAmount": -13.00,
        "correspondingBlueLineNumber": "1"
      }
    ],
    "specificInfo": {
      "redEInvoice": {
        "originalInvoiceCode": "044002000111",
        "creditNoteNumber": "HZ202604100001"
      }
    }
  }
}
```

## 3. 货物运输服务发票

这类票同时保留统一 `lineItems`，并在 `specificInfo.freightServices[]` 中提供运输要素。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000030000001",
      "issueDate": "2026-04-10",
      "label": "货物运输服务"
    },
    "buyer": {
      "name": "托运方示例有限公司"
    },
    "seller": {
      "name": "承运方示例物流有限公司"
    },
    "totals": {
      "amountIncludingTax": 5650.00
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "货物运输服务",
        "amount": 5000.00,
        "taxRateDisplay": "13%",
        "taxAmount": 650.00,
        "vehicleType": "重型货车"
      }
    ],
    "specificInfo": {
      "freightServices": [
        {
          "departure": "武汉",
          "destination": "长沙",
          "typeOfTransportationMeans": "公路运输",
          "transportationMeansNo": "鄂A12345",
          "nameOfGoodsTransported": "麦芽"
        }
      ]
    }
  }
}
```

## 4. 医疗服务住院发票

医疗类会在统一结构之外，使用 `specificInfo` 返回更细的分组明细。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000040000001",
      "issueDate": "2026-04-10",
      "label": "医疗服务（住院）"
    },
    "buyer": {
      "name": "张某某"
    },
    "seller": {
      "name": "示例医院"
    },
    "totals": {
      "amountIncludingTax": 3286.50
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "医疗服务",
        "amount": 3286.50
      }
    ],
    "specificInfo": {
      "medicalServicesInpatient": {
        "bizCode": "ZY202604100001",
        "hospitalizationNumber": "ZYH00012345",
        "departmentName": "内科",
        "inHospitalDate": "2026-04-01",
        "outHospitalDate": "2026-04-10",
        "patientName": "张某某",
        "medicalInsuranceId": "4201XXXXXXXX0001",
        "invoiceDetails": [
          {
            "serialNumber": "1",
            "itemName": "床位费",
            "amount": 800.00
          }
        ],
        "feeDetails": [
          {
            "hospitalizationChargesDetailedSerialNumber": "1",
            "costDetails": "检验费",
            "quantity": 2,
            "amount": 320.00
          }
        ]
      }
    }
  }
}
```

## 5. 不动产经营租赁发票

不动产类的强语义字段集中在 `specificInfo.realEstateLease`，标准明细仍留在 `lineItems`。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000050000001",
      "issueDate": "2026-04-10",
      "label": "不动产经营租赁服务"
    },
    "buyer": {
      "name": "承租方示例有限公司",
      "taxId": "91420100LEASE0001"
    },
    "seller": {
      "name": "出租方示例有限公司",
      "taxId": "91420100LEASE9999"
    },
    "totals": {
      "amountExcludingTax": 10000.00,
      "taxAmount": 900.00,
      "amountIncludingTax": 10900.00
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "房屋租赁服务",
        "unit": "月",
        "count": 1,
        "amount": 10000.00,
        "taxRateDisplay": "9%",
        "taxAmount": 900.00
      }
    ],
    "specificInfo": {
      "realEstateLease": {
        "realEstateWarrantNumber": "鄂(2026)武汉市不动产权第000001号",
        "realEstateAddress": "武汉市东湖高新区示例路88号",
        "leaseTermBeginsAndEnds": "2026-04-01至2026-04-30",
        "crossRegionIdentifier": "420100",
        "plateNumber": "鄂A12345"
      }
    }
  }
}
```

## 6. 民航 / 铁路边界样例

这两类票当前只承诺头部字段支持，不应期待详情字段或完整 `specificInfo`。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "889900112233",
      "issueDate": "2026-04-10",
      "title": "航空运输电子客票行程单",
      "eInvoiceTypeCode": "06",
      "eInvoiceTypeName": "航空运输电子客票行程单",
      "generalOrSpecialVatCode": "06",
      "generalOrSpecialVatName": "航空运输电子客票行程单"
    },
    "buyer": {
      "name": "张某某"
    },
    "seller": {
      "name": "示例航空公司"
    },
    "totals": {
      "amountIncludingTax": 1280.00
    }
  }
}
```

## 7. 诊断模式样例

当 `includeDiagnostics=true` 时，顶层会多出 `diagnostics`。这一层主要给排障和回归使用。

```json
{
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000012345678"
    }
  },
  "diagnostics": {
    "document": {
      "documentInfo": {
        "invoiceNumber": "24442000000012345678"
      }
    },
    "metadata": {
      "extractionMode": "pdf-layout",
      "layoutProfileId": "base-digital-special",
      "fieldSources": {
        "documentInfo.invoiceNumber": {
          "strategy": "layout-anchor"
        }
      }
    },
    "completeness": {
      "summary": {
        "present": 18,
        "missing": 0
      }
    },
    "validation": {
      "passed": false,
      "findings": [
        {
          "ruleId": "qr-crc-format",
          "severity": "WARN"
        }
      ]
    }
  }
}
```

## 8. 校验接口请求样例

推荐直接提交 `/parse` 返回里的 `invoice` 对象：

```json
{
  "scope": "DOCUMENT_ONLY",
  "invoice": {
    "documentInfo": {
      "invoiceNumber": "24442000000012345678",
      "invoiceTypeName": "增值税电子普通发票"
    },
    "buyer": {
      "name": "购方示例有限公司",
      "taxId": "91420100EXAMPLE01"
    },
    "seller": {
      "name": "销方示例有限公司",
      "taxId": "91420100EXAMPLE99"
    },
    "totals": {
      "amountExcludingTax": 100.00,
      "taxAmount": 13.00,
      "amountIncludingTax": 113.00
    },
    "lineItems": [
      {
        "serialNumber": "1",
        "name": "咨询服务",
        "amount": 100.00,
        "taxRateDisplay": "13%",
        "taxAmount": 13.00
      }
    ],
    "remarks": {
      "drawer": "王五"
    }
  }
}
```

如果需要更完整的上下文或内部链路校验，再使用高级 `document` 请求。

## 9. 校验接口响应样例

```json
{
  "passed": false,
  "scope": "DOCUMENT_ONLY",
  "executedRuleCount": 24,
  "skippedRuleCount": 6,
  "findings": [
    {
      "ruleId": "qr-crc-format",
      "severity": "WARN",
      "message": "二维码 CRC 当前仍处于证据门禁状态。"
    }
  ]
}
```
