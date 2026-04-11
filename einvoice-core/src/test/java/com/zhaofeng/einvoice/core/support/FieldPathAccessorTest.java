package com.zhaofeng.einvoice.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;

class FieldPathAccessorTest {

    @Test
    void shouldReadSpecificInfoContainerFields() {
        InvoiceDocument document = new InvoiceDocument();
        document.specificInfo.agriculturalProductsSales.raw.put("flag", "Y");
        document.specificInfo.constructionServices.itemName = "建筑项目A";
        document.specificInfo.realEstateSales.realEstateAddress = "深圳市南山区科技园1号";
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";
        document.specificInfo.medicalServicesInpatient.patientName = "李四";
        document.specificInfo.differentialTaxation.deduction = BigDecimal.TEN;
        document.specificInfo.redEInvoice.originalInvoiceCode = "12345678901234567890";
        document.specificInfo.tractorAndHarvester.engineCode = "ENG-001";
        document.specificInfo.realEstateLease.realEstateAddress = "深圳市福田区深南大道100号";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo = "POLICY-001";

        for (String fieldKey : List.of(
                "specificInfo.agriculturalProductsSales",
                "specificInfo.constructionServices",
                "specificInfo.realEstateSales",
                "specificInfo.medicalServiceOutpatient",
                "specificInfo.medicalServicesInpatient",
                "specificInfo.differentialTaxation",
                "specificInfo.redEInvoice",
                "specificInfo.tractorAndHarvester",
                "specificInfo.realEstateLease",
                "specificInfo.taxationOfVehicleAndVesselUseTax")) {
            assertThat(FieldPathAccessor.hasValue(FieldPathAccessor.getValue(document, fieldKey)))
                    .as(fieldKey)
                    .isTrue();
        }
    }

    @Test
    void shouldReadAndWriteRedInvoiceCreditNoteUuid() {
        InvoiceDocument document = new InvoiceDocument();

        boolean updated = FieldPathAccessor.setValue(document, "specificInfo.redEInvoice.creditNoteUuid",
                "UUID202411270001", SourceFormat.XML, "test");

        assertThat(updated).isTrue();
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.redEInvoice.creditNoteUuid"))
                .isEqualTo("UUID202411270001");
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.redEInvoice"))
                .isEqualTo(Map.of("creditNoteUuid", "UUID202411270001"));
    }

    @Test
    void shouldReadAndWriteMedicalProvinceCustomElementCount() {
        InvoiceDocument document = new InvoiceDocument();

        boolean outpatientUpdated = FieldPathAccessor.setValue(document,
                "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                "2", SourceFormat.XML, "test");
        boolean inpatientUpdated = FieldPathAccessor.setValue(document,
                "specificInfo.medicalServicesInpatient.provinceCustomElementCount",
                "3", SourceFormat.XML, "test");

        assertThat(outpatientUpdated).isTrue();
        assertThat(inpatientUpdated).isTrue();
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.medicalServiceOutpatient.provinceCustomElementCount"))
                .isEqualTo(new BigDecimal("2"));
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.medicalServicesInpatient.provinceCustomElementCount"))
                .isEqualTo(new BigDecimal("3"));
    }

    @Test
    void shouldAggregateListLeafFieldValues() {
        InvoiceDocument document = new InvoiceDocument();

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = "建筑劳务";
        document.lineItems.add(lineItem);

        InvoiceDocument.OutpatientInvoiceDetail outpatientInvoiceDetail = new InvoiceDocument.OutpatientInvoiceDetail();
        outpatientInvoiceDetail.itemName = "门诊检查费";
        document.specificInfo.medicalServiceOutpatient.invoiceDetails.add(outpatientInvoiceDetail);

        InvoiceDocument.MedicalFeeDetail medicalFeeDetail = new InvoiceDocument.MedicalFeeDetail();
        medicalFeeDetail.costDetails = "住院治疗费";
        document.specificInfo.medicalServicesInpatient.feeDetails.add(medicalFeeDetail);

        InvoiceDocument.ConstructionServiceDetail constructionServiceDetail =
                new InvoiceDocument.ConstructionServiceDetail();
        constructionServiceDetail.occurredSite = "深圳市南山区科技园";
        constructionServiceDetail.itemName = "保障房一期";
        document.specificInfo.constructionServices.details.add(constructionServiceDetail);

        assertThat(FieldPathAccessor.getValue(document, "lineItems.name"))
                .isEqualTo(List.of("建筑劳务"));
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.medicalServiceOutpatient.invoiceDetails.itemName"))
                .isEqualTo(List.of("门诊检查费"));
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.medicalServicesInpatient.feeDetails.costDetails"))
                .isEqualTo(List.of("住院治疗费"));
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.constructionServices.details.occurredSite"))
                .isEqualTo(List.of("深圳市南山区科技园"));
        assertThat(FieldPathAccessor.getValue(document, "specificInfo.constructionServices"))
                .isEqualTo(Map.of(
                        "details", List.of(constructionServiceDetail)));
    }
}

