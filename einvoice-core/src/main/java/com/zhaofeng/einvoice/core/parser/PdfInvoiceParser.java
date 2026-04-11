package com.zhaofeng.einvoice.core.parser;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.InvoiceParseException;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.parser.layout.LayoutInterpreter;
import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;

/**
 * PDF 主解析器。
 * 当前以共享 LayoutSnapshot + LayoutInterpreter 为主链，文本链仅作为显式降级路径保留。
 */
public class PdfInvoiceParser {

    private final Map<PdfPageLayoutExtractor.PageSnapshot, List<String>> pageTextLinesCache =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final String OUTPATIENT_INVOICE_DETAILS_REGION_ID = "outpatient-invoice-details";
    private static final String OUTPATIENT_PROVINCE_CUSTOM_REGION_ID = "outpatient-province-custom-elements";
    private static final String OUTPATIENT_OTHER_DETAILS_REGION_ID = "outpatient-other-details";
    private static final String OUTPATIENT_TITLE_LINE_ANCHOR_ID = "outpatient-title-line";
    private static final String OUTPATIENT_INVOICE_NUMBER_LINE_ANCHOR_ID = "outpatient-invoice-number-line";
    private static final String OUTPATIENT_ISSUE_DATE_LINE_ANCHOR_ID = "outpatient-issue-date-line";
    private static final String OUTPATIENT_SELLER_NAME_LINE_ANCHOR_ID = "outpatient-seller-name-line";
    private static final String OUTPATIENT_SELLER_TAX_ID_LINE_ANCHOR_ID = "outpatient-seller-tax-id-line";
    private static final String OUTPATIENT_BUYER_NAME_LINE_ANCHOR_ID = "outpatient-buyer-name-line";
    private static final String OUTPATIENT_BUYER_TAX_ID_LINE_ANCHOR_ID = "outpatient-buyer-tax-id-line";
    private static final String OUTPATIENT_TOTAL_LINE_ANCHOR_ID = "outpatient-total-line";
    private static final String OUTPATIENT_TAX_LINE_ANCHOR_ID = "outpatient-tax-line";
    private static final String OUTPATIENT_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "outpatient-total-amount-upper-line";
    private static final String OUTPATIENT_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "outpatient-total-amount-lower-line";
    private static final String OUTPATIENT_DRAWER_LINE_ANCHOR_ID = "outpatient-drawer-line";
    private static final String INPATIENT_INVOICE_DETAILS_REGION_ID = "inpatient-invoice-details";
    private static final String INPATIENT_PROVINCE_CUSTOM_REGION_ID = "inpatient-province-custom-elements";
    private static final String INPATIENT_OTHER_DETAILS_REGION_ID = "inpatient-other-details";
    private static final String INPATIENT_TITLE_LINE_ANCHOR_ID = "inpatient-title-line";
    private static final String INPATIENT_INVOICE_NUMBER_LINE_ANCHOR_ID = "inpatient-invoice-number-line";
    private static final String INPATIENT_ISSUE_DATE_LINE_ANCHOR_ID = "inpatient-issue-date-line";
    private static final String INPATIENT_SELLER_NAME_LINE_ANCHOR_ID = "inpatient-seller-name-line";
    private static final String INPATIENT_SELLER_TAX_ID_LINE_ANCHOR_ID = "inpatient-seller-tax-id-line";
    private static final String INPATIENT_BUYER_NAME_LINE_ANCHOR_ID = "inpatient-buyer-name-line";
    private static final String INPATIENT_BUYER_TAX_ID_LINE_ANCHOR_ID = "inpatient-buyer-tax-id-line";
    private static final String INPATIENT_TOTAL_LINE_ANCHOR_ID = "inpatient-total-line";
    private static final String INPATIENT_TAX_LINE_ANCHOR_ID = "inpatient-tax-line";
    private static final String INPATIENT_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "inpatient-total-amount-upper-line";
    private static final String INPATIENT_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "inpatient-total-amount-lower-line";
    private static final String INPATIENT_DRAWER_LINE_ANCHOR_ID = "inpatient-drawer-line";
    private static final String TOLL_LINE_ITEMS_REGION_ID = "toll-line-items";
    private static final String TOLL_TITLE_LINE_ANCHOR_ID = "toll-title-line";
    private static final String TOLL_INVOICE_NUMBER_LINE_ANCHOR_ID = "toll-invoice-number-line";
    private static final String TOLL_ISSUE_DATE_LINE_ANCHOR_ID = "toll-issue-date-line";
    private static final String TOLL_SELLER_NAME_LINE_ANCHOR_ID = "toll-seller-name-line";
    private static final String TOLL_SELLER_TAX_ID_LINE_ANCHOR_ID = "toll-seller-tax-id-line";
    private static final String TOLL_BUYER_NAME_LINE_ANCHOR_ID = "toll-buyer-name-line";
    private static final String TOLL_BUYER_TAX_ID_LINE_ANCHOR_ID = "toll-buyer-tax-id-line";
    private static final String TOLL_TOTAL_LINE_ANCHOR_ID = "toll-line-items-footer-total";
    private static final String TOLL_TAX_LINE_ANCHOR_ID = "toll-tax-line";
    private static final String TOLL_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "toll-total-amount-upper-line";
    private static final String TOLL_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "toll-total-amount-lower-line";
    private static final String TOLL_DRAWER_LINE_ANCHOR_ID = "toll-line-items-footer-drawer";
    private static final String CONSTRUCTION_SERVICE_LINE_ITEMS_REGION_ID = "construction-service-line-items";
    private static final String CONSTRUCTION_SERVICE_TITLE_LINE_ANCHOR_ID = "construction-service-title-line";
    private static final String CONSTRUCTION_SERVICE_INVOICE_NUMBER_LINE_ANCHOR_ID = "construction-service-invoice-number-line";
    private static final String CONSTRUCTION_SERVICE_ISSUE_DATE_LINE_ANCHOR_ID = "construction-service-issue-date-line";
    private static final String CONSTRUCTION_SERVICE_SELLER_NAME_LINE_ANCHOR_ID = "construction-service-seller-name-line";
    private static final String CONSTRUCTION_SERVICE_SELLER_TAX_ID_LINE_ANCHOR_ID = "construction-service-seller-tax-id-line";
    private static final String CONSTRUCTION_SERVICE_BUYER_NAME_LINE_ANCHOR_ID = "construction-service-buyer-name-line";
    private static final String CONSTRUCTION_SERVICE_BUYER_TAX_ID_LINE_ANCHOR_ID = "construction-service-buyer-tax-id-line";
    private static final String CONSTRUCTION_SERVICE_TOTAL_LINE_ANCHOR_ID = "construction-service-line-items-footer-total";
    private static final String CONSTRUCTION_SERVICE_TAX_LINE_ANCHOR_ID = "construction-service-tax-line";
    private static final String CONSTRUCTION_SERVICE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "construction-service-total-amount-upper-line";
    private static final String CONSTRUCTION_SERVICE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "construction-service-total-amount-lower-line";
    private static final String CONSTRUCTION_SERVICE_DRAWER_LINE_ANCHOR_ID = "construction-service-line-items-footer-drawer";
    private static final String DIFFERENTIAL_TAXATION_TITLE_LINE_ANCHOR_ID = "differential-taxation-title-line";
    private static final String DIFFERENTIAL_TAXATION_INVOICE_NUMBER_LINE_ANCHOR_ID = "differential-taxation-invoice-number-line";
    private static final String DIFFERENTIAL_TAXATION_ISSUE_DATE_LINE_ANCHOR_ID = "differential-taxation-issue-date-line";
    private static final String DIFFERENTIAL_TAXATION_SELLER_NAME_LINE_ANCHOR_ID = "differential-taxation-seller-name-line";
    private static final String DIFFERENTIAL_TAXATION_SELLER_TAX_ID_LINE_ANCHOR_ID = "differential-taxation-seller-tax-id-line";
    private static final String DIFFERENTIAL_TAXATION_BUYER_NAME_LINE_ANCHOR_ID = "differential-taxation-buyer-name-line";
    private static final String DIFFERENTIAL_TAXATION_BUYER_TAX_ID_LINE_ANCHOR_ID = "differential-taxation-buyer-tax-id-line";
    private static final String DIFFERENTIAL_TAXATION_TOTAL_LINE_ANCHOR_ID = "differential-taxation-total-line";
    private static final String DIFFERENTIAL_TAXATION_TAX_LINE_ANCHOR_ID = "differential-taxation-tax-line";
    private static final String DIFFERENTIAL_TAXATION_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "differential-taxation-total-amount-upper-line";
    private static final String DIFFERENTIAL_TAXATION_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "differential-taxation-total-amount-lower-line";
    private static final String DIFFERENTIAL_TAXATION_DRAWER_LINE_ANCHOR_ID = "differential-taxation-drawer-line";
    private static final String DIFFERENTIAL_TAXATION_STANDARD_LINE_ITEMS_REGION_ID = "differential-taxation-standard-line-items";
    private static final String AGRICULTURAL_SALE_STANDARD_LINE_ITEMS_REGION_ID = "agricultural-sale-standard-line-items";
    private static final String AGRICULTURAL_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID = "agricultural-purchase-standard-line-items";
    private static final String PHOTOVOLTAIC_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID = "photovoltaic-purchase-standard-line-items";
    private static final String RARE_EARTH_STANDARD_LINE_ITEMS_REGION_ID = "rare-earth-standard-line-items";
    private static final String REFINED_OIL_STANDARD_LINE_ITEMS_REGION_ID = "refined-oil-standard-line-items";
    private static final String TOBACCO_STANDARD_LINE_ITEMS_REGION_ID = "tobacco-standard-line-items";
    private static final String ELECTRONIC_TOBACCO_STANDARD_LINE_ITEMS_REGION_ID = "electronic-tobacco-standard-line-items";
    private static final String SCRAP_PRODUCT_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID = "scrap-product-purchase-standard-line-items";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_TITLE_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-title-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_INVOICE_NUMBER_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-invoice-number-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_ISSUE_DATE_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-issue-date-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_SELLER_NAME_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-seller-name-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_SELLER_TAX_ID_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-seller-tax-id-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_BUYER_NAME_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-buyer-name-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_BUYER_TAX_ID_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-buyer-tax-id-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-total-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_TAX_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-tax-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-total-amount-upper-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-total-amount-lower-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_DRAWER_LINE_ANCHOR_ID = "vehicle-vessel-tax-collection-drawer-line";
    private static final String VEHICLE_VESSEL_TAX_COLLECTION_STANDARD_LINE_ITEMS_REGION_ID = "vehicle-vessel-tax-collection-standard-line-items";
    private static final String TRACTOR_HARVESTER_TITLE_LINE_ANCHOR_ID = "tractor-harvester-title-line";
    private static final String TRACTOR_HARVESTER_INVOICE_NUMBER_LINE_ANCHOR_ID = "tractor-harvester-invoice-number-line";
    private static final String TRACTOR_HARVESTER_ISSUE_DATE_LINE_ANCHOR_ID = "tractor-harvester-issue-date-line";
    private static final String TRACTOR_HARVESTER_SELLER_NAME_LINE_ANCHOR_ID = "tractor-harvester-seller-name-line";
    private static final String TRACTOR_HARVESTER_SELLER_TAX_ID_LINE_ANCHOR_ID = "tractor-harvester-seller-tax-id-line";
    private static final String TRACTOR_HARVESTER_BUYER_NAME_LINE_ANCHOR_ID = "tractor-harvester-buyer-name-line";
    private static final String TRACTOR_HARVESTER_BUYER_TAX_ID_LINE_ANCHOR_ID = "tractor-harvester-buyer-tax-id-line";
    private static final String TRACTOR_HARVESTER_TOTAL_LINE_ANCHOR_ID = "tractor-harvester-total-line";
    private static final String TRACTOR_HARVESTER_TAX_LINE_ANCHOR_ID = "tractor-harvester-tax-line";
    private static final String TRACTOR_HARVESTER_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "tractor-harvester-total-amount-upper-line";
    private static final String TRACTOR_HARVESTER_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "tractor-harvester-total-amount-lower-line";
    private static final String TRACTOR_HARVESTER_DRAWER_LINE_ANCHOR_ID = "tractor-harvester-drawer-line";
    private static final String TRACTOR_HARVESTER_STANDARD_LINE_ITEMS_REGION_ID = "tractor-harvester-standard-line-items";
    private static final String FREIGHT_PROJECT_LINE_ITEMS_REGION_ID = "freight-project-line-items";
    private static final String FREIGHT_SERVICE_DETAILS_REGION_ID = "freight-service-details";
    private static final String FREIGHT_TITLE_NUMBER_LINE_ANCHOR_ID = "freight-title-number-line";
    private static final String FREIGHT_ISSUE_DATE_LINE_ANCHOR_ID = "freight-issue-date-line";
    private static final String FREIGHT_PARTY_NAME_LINE_ANCHOR_ID = "freight-party-name-line";
    private static final String FREIGHT_PARTY_TAX_ID_LINE_ANCHOR_ID = "freight-party-tax-id-line";
    private static final String FREIGHT_TOTAL_LINE_ANCHOR_ID = "freight-footer-total";
    private static final String FREIGHT_TOTAL_AMOUNT_LINE_ANCHOR_ID = "freight-total-amount-line";
    private static final String FREIGHT_DRAWER_LINE_ANCHOR_ID = "freight-footer-drawer";
    private static final String PASSENGER_PROJECT_LINE_ITEMS_REGION_ID = "passenger-project-line-items";
    private static final String PASSENGER_TRANSPORT_DETAILS_REGION_ID = "passenger-transport-details";
    private static final String PASSENGER_TITLE_NUMBER_LINE_ANCHOR_ID = "passenger-title-number-line";
    private static final String PASSENGER_ISSUE_DATE_LINE_ANCHOR_ID = "passenger-issue-date-line";
    private static final String PASSENGER_PARTY_NAME_LINE_ANCHOR_ID = "passenger-party-name-line";
    private static final String PASSENGER_PARTY_TAX_ID_LINE_ANCHOR_ID = "passenger-party-tax-id-line";
    private static final String PASSENGER_TOTAL_LINE_ANCHOR_ID = "passenger-footer-total";
    private static final String PASSENGER_TOTAL_AMOUNT_LINE_ANCHOR_ID = "passenger-total-amount-line";
    private static final String PASSENGER_DRAWER_LINE_ANCHOR_ID = "passenger-footer-drawer";
    private static final String REAL_ESTATE_SALE_STANDARD_LINE_ITEMS_REGION_ID = "real-estate-sale-standard-line-items";
    private static final String REAL_ESTATE_LEASE_STANDARD_LINE_ITEMS_REGION_ID = "real-estate-lease-standard-line-items";
    private static final String REAL_ESTATE_SALE_TITLE_LINE_ANCHOR_ID = "real-estate-sale-title-line";
    private static final String REAL_ESTATE_SALE_INVOICE_NUMBER_LINE_ANCHOR_ID = "real-estate-sale-invoice-number-line";
    private static final String REAL_ESTATE_SALE_ISSUE_DATE_LINE_ANCHOR_ID = "real-estate-sale-issue-date-line";
    private static final String REAL_ESTATE_SALE_SELLER_NAME_LINE_ANCHOR_ID = "real-estate-sale-seller-name-line";
    private static final String REAL_ESTATE_SALE_SELLER_TAX_ID_LINE_ANCHOR_ID = "real-estate-sale-seller-tax-id-line";
    private static final String REAL_ESTATE_SALE_BUYER_NAME_LINE_ANCHOR_ID = "real-estate-sale-buyer-name-line";
    private static final String REAL_ESTATE_SALE_BUYER_TAX_ID_LINE_ANCHOR_ID = "real-estate-sale-buyer-tax-id-line";
    private static final String REAL_ESTATE_SALE_TOTAL_LINE_ANCHOR_ID = "real-estate-sale-total-line";
    private static final String REAL_ESTATE_SALE_TAX_LINE_ANCHOR_ID = "real-estate-sale-tax-line";
    private static final String REAL_ESTATE_SALE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "real-estate-sale-total-amount-upper-line";
    private static final String REAL_ESTATE_SALE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "real-estate-sale-total-amount-lower-line";
    private static final String REAL_ESTATE_SALE_DRAWER_LINE_ANCHOR_ID = "real-estate-sale-drawer-line";
    private static final String REAL_ESTATE_LEASE_TITLE_LINE_ANCHOR_ID = "real-estate-lease-title-line";
    private static final String REAL_ESTATE_LEASE_INVOICE_NUMBER_LINE_ANCHOR_ID = "real-estate-lease-invoice-number-line";
    private static final String REAL_ESTATE_LEASE_ISSUE_DATE_LINE_ANCHOR_ID = "real-estate-lease-issue-date-line";
    private static final String REAL_ESTATE_LEASE_SELLER_NAME_LINE_ANCHOR_ID = "real-estate-lease-seller-name-line";
    private static final String REAL_ESTATE_LEASE_SELLER_TAX_ID_LINE_ANCHOR_ID = "real-estate-lease-seller-tax-id-line";
    private static final String REAL_ESTATE_LEASE_BUYER_NAME_LINE_ANCHOR_ID = "real-estate-lease-buyer-name-line";
    private static final String REAL_ESTATE_LEASE_BUYER_TAX_ID_LINE_ANCHOR_ID = "real-estate-lease-buyer-tax-id-line";
    private static final String REAL_ESTATE_LEASE_TOTAL_LINE_ANCHOR_ID = "real-estate-lease-total-line";
    private static final String REAL_ESTATE_LEASE_TAX_LINE_ANCHOR_ID = "real-estate-lease-tax-line";
    private static final String REAL_ESTATE_LEASE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "real-estate-lease-total-amount-upper-line";
    private static final String REAL_ESTATE_LEASE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "real-estate-lease-total-amount-lower-line";
    private static final String REAL_ESTATE_LEASE_DRAWER_LINE_ANCHOR_ID = "real-estate-lease-drawer-line";
    private static final String BASE_NORMAL_STANDARD_LINE_ITEMS_REGION_ID = "base-normal-standard-line-items";
    private static final String BASE_NORMAL_REMARK_REGION_ID = "base-normal-remark-block";
    private static final String BASE_NORMAL_TITLE_NUMBER_LINE_ANCHOR_ID = "base-normal-title-number-line";
    private static final String BASE_NORMAL_TITLE_LINE_ANCHOR_ID = "base-normal-title-line";
    private static final String BASE_NORMAL_INVOICE_NUMBER_LINE_ANCHOR_ID = "base-normal-invoice-number-line";
    private static final String BASE_NORMAL_ISSUE_DATE_LINE_ANCHOR_ID = "base-normal-issue-date-line";
    private static final String BASE_NORMAL_PARTY_NAME_LINE_ANCHOR_ID = "base-normal-party-name-line";
    private static final String BASE_NORMAL_PARTY_TAX_ID_LINE_ANCHOR_ID = "base-normal-party-tax-id-line";
    private static final String BASE_NORMAL_SELLER_NAME_LINE_ANCHOR_ID = "base-normal-seller-name-line";
    private static final String BASE_NORMAL_SELLER_TAX_ID_LINE_ANCHOR_ID = "base-normal-seller-tax-id-line";
    private static final String BASE_NORMAL_BUYER_NAME_LINE_ANCHOR_ID = "base-normal-buyer-name-line";
    private static final String BASE_NORMAL_BUYER_TAX_ID_LINE_ANCHOR_ID = "base-normal-buyer-tax-id-line";
    private static final String BASE_NORMAL_TOTAL_LINE_ANCHOR_ID = "base-normal-total-line";
    private static final String BASE_NORMAL_TAX_LINE_ANCHOR_ID = "base-normal-tax-line";
    private static final String BASE_NORMAL_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID = "base-normal-total-amount-upper-line";
    private static final String BASE_NORMAL_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID = "base-normal-total-amount-lower-line";
    private static final String BASE_NORMAL_DRAWER_LINE_ANCHOR_ID = "base-normal-drawer-line";
    private static final String BASE_SPECIAL_STANDARD_LINE_ITEMS_REGION_ID = "base-special-standard-line-items";
    private static final String BASE_SPECIAL_REMARK_REGION_ID = "base-special-remark-block";
    private static final String BASE_SPECIAL_TITLE_NUMBER_LINE_ANCHOR_ID = "base-special-title-number-line";
    private static final String BASE_SPECIAL_ISSUE_DATE_LINE_ANCHOR_ID = "base-special-issue-date-line";
    private static final String BASE_SPECIAL_PARTY_NAME_LINE_ANCHOR_ID = "base-special-party-name-line";
    private static final String BASE_SPECIAL_PARTY_TAX_ID_LINE_ANCHOR_ID = "base-special-party-tax-id-line";
    private static final String BASE_SPECIAL_TOTAL_LINE_ANCHOR_ID = "base-special-line-items-total";
    private static final String BASE_SPECIAL_TOTAL_AMOUNT_LINE_ANCHOR_ID = "base-special-total-amount-line";
    private static final String BASE_SPECIAL_DRAWER_LINE_ANCHOR_ID = "base-special-drawer-line";
    private static final List<String> REAL_ESTATE_SALE_UNIT_NUMBER_ANCHOR_IDS = List.of(
            "real-estate-sale-unit-number",
            "real-estate-sale-unit-number-alt");
    private static final List<String> REAL_ESTATE_SALE_ACTUAL_TRANSACTION_ANCHOR_IDS = List.of(
            "real-estate-sale-actual-transaction-amount",
            "real-estate-sale-actual-transaction-amount-alt");
    private static final List<String> REAL_ESTATE_SALE_WARRANT_NUMBER_ANCHOR_IDS = List.of(
            "real-estate-sale-warrant-number",
            "real-estate-sale-warrant-number-alt");
    private static final List<String> REAL_ESTATE_LEASE_WARRANT_NUMBER_ANCHOR_IDS = List.of(
            "real-estate-lease-warrant-number",
            "real-estate-lease-warrant-number-alt");
    private static final List<String> OUTPATIENT_COST_DETAILS_KEYWORDS = List.of("\u8d39\u7528\u660e\u7ec6");
    private static final List<String> OUTPATIENT_UNIT_KEYWORDS = List.of("\u5355\u4f4d");
    private static final List<String> OUTPATIENT_QUANTITY_KEYWORDS = List.of("\u6570\u91cf");
    private static final List<String> OUTPATIENT_AMOUNT_KEYWORDS = List.of("\u91d1\u989d");
    private static final List<String> OUTPATIENT_TAX_KEYWORDS = List.of("\u7a0e\u989d");
    private static final List<String> OUTPATIENT_OTHER_KEYWORDS = List.of("\u5176\u4ed6");
    private static final List<String> OUTPATIENT_PROVINCE_CUSTOM_NAME_KEYWORDS = List.of("\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u540d\u79f0");
    private static final List<String> OUTPATIENT_PROVINCE_CUSTOM_CONTENT_KEYWORDS = List.of("\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u5185\u5bb9");
    private static final List<String> OUTPATIENT_OTHER_DETAILS_COST_DETAILS_KEYWORDS = List.of("\u8d39\u7528\u660e\u7ec6");
    private static final List<String> OUTPATIENT_OTHER_DETAILS_MIIS_CODE_KEYWORDS = List.of("\u8d2f\u6807\u7801");
    private static final String MEDICAL_FEE_LIST_REGION_ID = "medical-fee-list-page";
    private static final List<String> MEDICAL_FEE_LIST_QUANTITY_KEYWORDS = List.of("\u6570\u91cf", "\u5355\u4f4d");
    private static final List<String> MEDICAL_FEE_LIST_AMOUNT_KEYWORDS = List.of("\u91d1\u989d");
    private static final List<String> MEDICAL_FEE_LIST_TAX_KEYWORDS = List.of("\u7a0e\u989d");
    private static final List<String> MEDICAL_FEE_LIST_REMARK_KEYWORDS = List.of("\u5907\u6ce8");
    private static final List<String> INPATIENT_OTHER_DETAILS_REMARK_KEYWORDS = List.of("\u5907\u6ce8");
    private static final List<String> INPATIENT_INVOICE_DETAILS_ITEM_NAME_KEYWORDS = List.of("\u9879\u76ee\u540d\u79f0");
    private static final List<String> INPATIENT_INVOICE_DETAILS_AMOUNT_KEYWORDS = List.of("\u91d1\u989d");
    private static final List<String> INPATIENT_INVOICE_DETAILS_TAX_KEYWORDS = List.of("\u7a0e\u989d");
    private static final List<String> INPATIENT_INVOICE_DETAILS_REMARK_KEYWORDS = List.of("\u5907\u6ce8");

    private static final Pattern REMARK_HEADER_PATTERN = Pattern.compile("^(?:备\\s*注|Remarks?)[:：]?\\s*(?<value>.*)$");
    private static final Pattern DRAWER_PATTERN = Pattern.compile("^(?:开票人|Drawer)[:：]?\\s*(?<value>.+)$");
    private static final Pattern PAYEE_REVIEWER_PATTERN = Pattern.compile(
            "(?:收款人|Payee)[:：]?\\s*(?<payee>.+?)(?:[;；]\\s*|\\s+)(?:复核人|Reviewer)[:：]?\\s*(?<reviewer>.+?)(?:[;；]\\s*)?(?=$|\\R)");
    private static final Pattern PAYMENT_INFO_PATTERN = Pattern.compile(
            "(?:支付渠道|Payment Channel)[:：]\\s*(?<channel>.+?)(?:[;；]\\s*|\\s+)(?:交易单号|Transaction Number)[:：]\\s*(?<number>.+?)(?:[;；]\\s*)?(?=$|\\R)");
    private static final Pattern BANK_INFO_PATTERN = Pattern.compile(
            "(?<party>购方开户银行|购买方开户银行|销方开户银行|销售方开户银行|Buyer Bank|Seller Bank)[:：]?\\s*(?<bank>.+?)(?:[;；]\\s*|\\s+)(?:银行账号|账号|Bank Account|Account)[:：]\\s*(?<account>[0-9A-Za-z]{6,})(?:[;；]\\s*)?(?=$|\\R)");
    private static final Pattern RED_ORIGINAL_INVOICE_CODE_PATTERN = Pattern.compile(
            "(?:被红冲蓝字(?:数电)?发票号码(?:[（(]备注[)）])?)[:：]?\\s*(?<value>[^\\r\\n;；]+)");
    private static final Pattern RED_CREDIT_NOTE_NUMBER_PATTERN = Pattern.compile(
            "红字发票信息确认单编号[:：]?\\s*(?<value>[^\\r\\n;；]+)");
    private static final Pattern CONSTRUCTION_LINE_PATTERN = Pattern.compile(
            "^(?<name>\\*?\\S+)\\s+(?<occurredSite>\\S+)\\s+(?<itemName>.+?)\\s+(?<amount>-?\\d+(?:\\.\\d{1,2})?)\\s+(?<taxRate>-?\\d+(?:\\.\\d+)?[%％]|免税|不征税|\\*\\*\\*|0税率)\\s+(?<taxAmount>\\*\\*\\*|\\*|-?\\d+(?:\\.\\d{1,2})?)$");
    private static final Pattern BASE_SPECIAL_TITLE_NUMBER_LINE_PATTERN = Pattern.compile(
            "^(?<title>电子发票[（(][^)）]+[)）])\\s+发票号码[:：]?\\s*(?<number>\\d{20})$");
    private static final Pattern BASE_SPECIAL_PARTY_NAME_LINE_PATTERN = Pattern.compile(
            "^购\\s*名称[:：]?\\s*(?<buyer>.+?)\\s+销\\s*名称[:：]?\\s*(?<seller>.+)$");
    private static final Pattern BASE_SPECIAL_PARTY_TAX_ID_LINE_PATTERN = Pattern.compile(
            "^信\\s*统一社会信用代码/纳税人识别号[:：]?\\s*(?<buyer>[0-9A-Z]{15,20})\\s+信\\s*统一社会信用代码/纳税人识别号[:：]?\\s*(?<seller>[0-9A-Z]{15,20})$");
    private static final Pattern BASE_SPECIAL_TOTAL_LINE_PATTERN = Pattern.compile(
            "^合\\s*计\\s*[¥￥]?(?<amount>-?\\d+(?:\\.\\d{1,2})?)\\s+[¥￥]?(?<tax>-?\\d+(?:\\.\\d{1,2})?)$");
    private static final Pattern BASE_SPECIAL_TOTAL_AMOUNT_LINE_PATTERN = Pattern.compile(
            "^价税合计[（(]大写[)）]\\s*(?<upper>.+?)\\s*[（(]小写[)）]\\s*[¥￥]?(?<lower>-?\\d+(?:\\.\\d{1,2})?)$");
    private static final Pattern DIFFERENTIAL_TAX_DEDUCTION_PATTERN = Pattern.compile(
            "(?m)(?:差额征税扣除额(?:信息)?[。.;；\\s]*)?(?:扣除额)[:：]?\\s*¥?(?<value>-?\\d+(?:\\.\\d{1,2})?)");
    private static final Pattern DIFFERENTIAL_TAX_SALES_INCLUDING_TAX_PATTERN = Pattern.compile(
            "(?m)(?:含税销售额)[:：]?\\s*¥?(?<value>-?\\d+(?:\\.\\d{1,2})?)");

    private static final List<String> PAYEE_LABELS = List.of("收款人", "Payee");
    private static final List<String> REVIEWER_LABELS = List.of("复核人", "Reviewer");
    private static final List<String> TRANSACTION_NUMBER_LABELS = List.of("交易单号", "Transaction Number");
    private static final List<String> BANK_ACCOUNT_LABELS = List.of("银行账号", "账号", "Bank Account", "Account");
    private static final List<String> MEDICAL_SECTION_TERMINATORS = List.of(
            "备注",
            "小计",
            "合计",
            "税额",
            "价税合计",
            "开票人",
            "收款人",
            "收款单位",
            "复核人",
            "支付渠道",
            "交易单号",
            "购方开户银行",
            "购买方开户银行",
            "销方开户银行",
            "销售方开户银行",
            "Buyer Bank",
            "Seller Bank");

    private static final Pattern DECIMAL_TOKEN_PATTERN = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private final SpecCatalog specCatalog;
    private final InvoiceTypeDetector invoiceTypeDetector;
    private final LayoutInterpreter layoutInterpreter;
    private final PdfPageLayoutExtractor pdfPageLayoutExtractor;

    public PdfInvoiceParser(SpecCatalog specCatalog, InvoiceTypeDetector invoiceTypeDetector) {
        this.specCatalog = specCatalog;
        this.invoiceTypeDetector = invoiceTypeDetector;
        this.layoutInterpreter = new LayoutInterpreter();
        this.pdfPageLayoutExtractor = new PdfPageLayoutExtractor();
    }

    // PDF 总入口：先抽取几何快照和二维码，再统一进入版式主链。
    public InvoiceDocument parse(byte[] pdfBytes, String fileName, String templateId) {
        LayoutSnapshot layoutSnapshot;
        String qrPayload;
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            layoutSnapshot = pdfPageLayoutExtractor.extractLayoutSnapshot(document);
            qrPayload = QrSupport.tryDecodePdfQr(document);
        } catch (IOException ex) {
            throw new InvoiceParseException("提取 PDF 文本内容失败", ex);
        }
        return parseLayoutSnapshot(layoutSnapshot, fileName, templateId, SourceFormat.PDF, qrPayload, "pdf-v4-1.4-layout");
    }


    InvoiceDocument parseTextPages(List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots, String fileName,
            String templateId, SourceFormat sourceFormat, String parserVersion) {
        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages = pageSnapshots.stream()
                .map(pageSnapshot -> {
                    LayoutSnapshot.Page page = new LayoutSnapshot.Page();
                    page.pageNumber = pageSnapshot.pageNumber;
                    page.text = pageSnapshot.text;
                    page.rotation = 0;
                    page.lines = pageSnapshot.lines.stream()
                            .map(line -> {
                                LayoutSnapshot.Line layoutLine = new LayoutSnapshot.Line();
                                layoutLine.text = line.text;
                                layoutLine.x = line.x;
                                layoutLine.y = line.y;
                                layoutLine.width = line.width;
                                layoutLine.height = line.height;
                                layoutLine.tokens = line.tokens.stream()
                                        .map(token -> {
                                            LayoutSnapshot.Token layoutToken = new LayoutSnapshot.Token();
                                            layoutToken.text = token.text;
                                            layoutToken.x = token.x;
                                            layoutToken.y = token.y;
                                            layoutToken.width = token.width;
                                            layoutToken.height = token.height;
                                            return layoutToken;
                                        })
                                        .toList();
                                return layoutLine;
                            })
                            .toList();
                    return page;
                })
                .toList();
        return parsePageSnapshots(
                () -> pageSnapshots,
                fileName,
                layoutSnapshot,
                templateId,
                sourceFormat,
                null,
                parserVersion);
    }

    InvoiceDocument parseLayoutSnapshot(LayoutSnapshot layoutSnapshot, String fileName,
            String templateId, SourceFormat sourceFormat, String qrPayload, String parserVersion) {
        // 无论快照来自 PDF 还是 OFD，这里都复用同一套版式解释与字段落盘逻辑。
        return parsePageSnapshots(
                () -> LayoutSnapshotAdapters.toPageSnapshots(layoutSnapshot),
                fileName,
                layoutSnapshot,
                templateId,
                sourceFormat,
                qrPayload,
                parserVersion);
    }

    private InvoiceDocument parsePageSnapshots(Supplier<List<PdfPageLayoutExtractor.PageSnapshot>> pageSnapshotsSupplier,
            String fileName,
            LayoutSnapshot layoutSnapshot,
            String templateId, SourceFormat sourceFormat, String qrPayload, String parserVersion) {
        List<String> pageTexts = layoutSnapshot.pageTexts();
        String text = layoutSnapshot.flattenText();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.resolvePdfLayoutProfile(templateId, text);

        // profile 选定之后，后续公共字段、明细区和特定要素都尽量从版式结果中生成。
        InvoiceDocument invoiceDocument = new InvoiceDocument();
        invoiceDocument.parseMetadata.fileName = fileName;
        invoiceDocument.parseMetadata.sourceFormat = sourceFormat.name();
        invoiceDocument.documentInfo.sourceFormat = sourceFormat.name();
        invoiceDocument.parseMetadata.templateId = StringUtils.defaultIfBlank(templateId, "AUTO");
        invoiceDocument.parseMetadata.matchedTemplateId = profile.id;
        invoiceDocument.parseMetadata.layoutProfileId = profile.id;
        invoiceDocument.parseMetadata.extractionMode = sourceFormat == SourceFormat.OFD
                ? "ofd-layout-text"
                : "pdf-layout";
        invoiceDocument.parseMetadata.evidenceFlags.addAll(layoutSnapshot.evidenceFlags);
        invoiceDocument.parseMetadata.degradedReasons.addAll(layoutSnapshot.degradedReasons);
        invoiceDocument.parseMetadata.evidenceFlags.addAll(specCatalog.resolveEvidenceFlags(profile.invoiceTypes, sourceFormat));
        populateHeaderInvoiceTypeInfoFromPdfProfile(invoiceDocument);
        parseProfileSpecificFieldsByLayout(invoiceDocument, layoutSnapshot, profile);
        for (SpecAssetModels.PdfFieldRuleDefinition fieldRule : profile.fieldRules) {
            if (StringUtils.isBlank(fieldRule.pattern)) {
                continue;
            }
            Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldRule.fieldKey);
            if (FieldPathAccessor.hasValue(currentValue)) {
                continue;
            }
            Pattern compiledPattern = fieldRule.compiledPattern();
            if (compiledPattern == null) {
                continue;
            }
            Matcher matcher = compiledPattern.matcher(text);
            if (matcher.find() && matcher.group("value") != null) {
                FieldPathAccessor.setValue(invoiceDocument, fieldRule.fieldKey, matcher.group("value"), sourceFormat,
                        "regex");
            }
        }

        LineItemParseOutcome lineItemParseOutcome = parseLineItems(invoiceDocument, layoutSnapshot, pageTexts, profile);
        if (!invoiceDocument.lineItems.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "lineItems", sourceFormat,
                    lineItemParseOutcome.strategy, lineItemParseOutcome.description);
        }
        parseMedicalStructuredSections(invoiceDocument, layoutSnapshot, pageSnapshotsSupplier, profile);

        QrSupport.populateFromRawPayload(invoiceDocument, qrPayload, sourceFormat, "qr-code");
        parseRemarkSection(invoiceDocument, text, layoutSnapshot, profile);
        parseRemarkActors(invoiceDocument, text);
        parseRedInvoiceFields(invoiceDocument, text);
        normalizeStructuredRemarkFields(invoiceDocument);
        parseDifferentialTaxationFields(invoiceDocument, text);
        recordSpecificInfoRootSources(invoiceDocument);
        populateSpecialTaxRateDescription(invoiceDocument);
        invoiceTypeDetector.detect(invoiceDocument, text);
        invoiceDocument.parseMetadata.parserVersion = parserVersion;
        return invoiceDocument;
    }

    private void parseProfileSpecificFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        String profileId = StringUtils.trimToEmpty(profile.id);
        if ("base-digital-special".equals(profileId)) {
            if (!parseBaseDigitalSpecialFieldsByLayout(invoiceDocument, layoutSnapshot, profile)) {
                invoiceDocument.parseMetadata.degradedReasons.add("基础专票头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("base-digital-normal".equals(profileId)) {
            if (!parseBaseDigitalNormalFieldsByLayout(invoiceDocument, layoutSnapshot, profile)) {
                invoiceDocument.parseMetadata.degradedReasons.add("基础普票头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-freight-transport".equals(profileId)) {
            if (!parseSpecialTransportPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    FREIGHT_TITLE_NUMBER_LINE_ANCHOR_ID,
                    FREIGHT_ISSUE_DATE_LINE_ANCHOR_ID,
                    FREIGHT_PARTY_NAME_LINE_ANCHOR_ID,
                    FREIGHT_PARTY_TAX_ID_LINE_ANCHOR_ID,
                    FREIGHT_TOTAL_LINE_ANCHOR_ID,
                    FREIGHT_TOTAL_AMOUNT_LINE_ANCHOR_ID,
                    FREIGHT_DRAWER_LINE_ANCHOR_ID,
                    "货物运输")) {
                invoiceDocument.parseMetadata.degradedReasons.add("货物运输头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-passenger-transport".equals(profileId)) {
            if (!parseSpecialTransportPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    PASSENGER_TITLE_NUMBER_LINE_ANCHOR_ID,
                    PASSENGER_ISSUE_DATE_LINE_ANCHOR_ID,
                    PASSENGER_PARTY_NAME_LINE_ANCHOR_ID,
                    PASSENGER_PARTY_TAX_ID_LINE_ANCHOR_ID,
                    PASSENGER_TOTAL_LINE_ANCHOR_ID,
                    PASSENGER_TOTAL_AMOUNT_LINE_ANCHOR_ID,
                    PASSENGER_DRAWER_LINE_ANCHOR_ID,
                    "旅客运输")) {
                invoiceDocument.parseMetadata.degradedReasons.add("旅客运输头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-medical-outpatient".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    OUTPATIENT_TITLE_LINE_ANCHOR_ID,
                    OUTPATIENT_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    OUTPATIENT_ISSUE_DATE_LINE_ANCHOR_ID,
                    OUTPATIENT_SELLER_NAME_LINE_ANCHOR_ID,
                    OUTPATIENT_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    OUTPATIENT_BUYER_NAME_LINE_ANCHOR_ID,
                    OUTPATIENT_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    OUTPATIENT_TOTAL_LINE_ANCHOR_ID,
                    OUTPATIENT_TAX_LINE_ANCHOR_ID,
                    OUTPATIENT_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    OUTPATIENT_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    OUTPATIENT_DRAWER_LINE_ANCHOR_ID,
                    "门诊医疗")) {
                invoiceDocument.parseMetadata.degradedReasons.add("门诊医疗头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-medical-inpatient".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    INPATIENT_TITLE_LINE_ANCHOR_ID,
                    INPATIENT_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    INPATIENT_ISSUE_DATE_LINE_ANCHOR_ID,
                    INPATIENT_SELLER_NAME_LINE_ANCHOR_ID,
                    INPATIENT_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    INPATIENT_BUYER_NAME_LINE_ANCHOR_ID,
                    INPATIENT_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    INPATIENT_TOTAL_LINE_ANCHOR_ID,
                    INPATIENT_TAX_LINE_ANCHOR_ID,
                    INPATIENT_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    INPATIENT_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    INPATIENT_DRAWER_LINE_ANCHOR_ID,
                    "住院医疗")) {
                invoiceDocument.parseMetadata.degradedReasons.add("住院医疗头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-toll".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    TOLL_TITLE_LINE_ANCHOR_ID,
                    TOLL_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    TOLL_ISSUE_DATE_LINE_ANCHOR_ID,
                    TOLL_SELLER_NAME_LINE_ANCHOR_ID,
                    TOLL_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    TOLL_BUYER_NAME_LINE_ANCHOR_ID,
                    TOLL_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    TOLL_TOTAL_LINE_ANCHOR_ID,
                    TOLL_TAX_LINE_ANCHOR_ID,
                    TOLL_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    TOLL_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    TOLL_DRAWER_LINE_ANCHOR_ID,
                    "通行费")) {
                invoiceDocument.parseMetadata.degradedReasons.add("通行费头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-construction-service".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    CONSTRUCTION_SERVICE_TITLE_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_ISSUE_DATE_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_SELLER_NAME_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_BUYER_NAME_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_TOTAL_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_TAX_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    CONSTRUCTION_SERVICE_DRAWER_LINE_ANCHOR_ID,
                    "建筑服务")) {
                invoiceDocument.parseMetadata.degradedReasons.add("建筑服务头部和金额区未完整命中布局规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-differential-taxation".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    DIFFERENTIAL_TAXATION_TITLE_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_ISSUE_DATE_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_SELLER_NAME_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_BUYER_NAME_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_TOTAL_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_TAX_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    DIFFERENTIAL_TAXATION_DRAWER_LINE_ANCHOR_ID,
                    "differential-taxation")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-differential-taxation public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-vehicle-vessel-tax-collection".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    VEHICLE_VESSEL_TAX_COLLECTION_TITLE_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_ISSUE_DATE_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_SELLER_NAME_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_BUYER_NAME_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_TAX_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    VEHICLE_VESSEL_TAX_COLLECTION_DRAWER_LINE_ANCHOR_ID,
                    "vehicle-vessel-tax-collection")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-vehicle-vessel-tax-collection public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-tractor-harvester".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    TRACTOR_HARVESTER_TITLE_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_ISSUE_DATE_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_SELLER_NAME_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_BUYER_NAME_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_TOTAL_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_TAX_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    TRACTOR_HARVESTER_DRAWER_LINE_ANCHOR_ID,
                    "tractor-harvester")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-tractor-harvester public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-agricultural-sale".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "agricultural-sale",
                    "agricultural-sale")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-agricultural-sale public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-agricultural-purchase".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "agricultural-purchase",
                    "agricultural-purchase")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-agricultural-purchase public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-photovoltaic-purchase".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "photovoltaic-purchase",
                    "photovoltaic-purchase")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-photovoltaic-purchase public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-rare-earth".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "rare-earth",
                    "rare-earth")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-rare-earth public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-refined-oil".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "refined-oil",
                    "refined-oil")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-refined-oil public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-tobacco".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "tobacco",
                    "tobacco")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-tobacco public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-electronic-tobacco".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "electronic-tobacco",
                    "electronic-tobacco")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-electronic-tobacco public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-scrap-product-purchase".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile, "scrap-product-purchase",
                    "scrap-product-purchase")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-scrap-product-purchase public header/totals layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-real-estate-sale".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    REAL_ESTATE_SALE_TITLE_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_ISSUE_DATE_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_SELLER_NAME_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_BUYER_NAME_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_TOTAL_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_TAX_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    REAL_ESTATE_SALE_DRAWER_LINE_ANCHOR_ID,
                    "real-estate-sale")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-real-estate-sale public header/totals layout anchors incomplete; downgraded to text rules");
            }
            if (parseRealEstateSaleFieldsByLayout(invoiceDocument, layoutSnapshot, profile) == 0) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "real-estate-sale specific-field layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-real-estate-lease".equals(profileId)) {
            if (!parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                    REAL_ESTATE_LEASE_TITLE_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_INVOICE_NUMBER_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_ISSUE_DATE_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_SELLER_NAME_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_SELLER_TAX_ID_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_BUYER_NAME_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_BUYER_TAX_ID_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_TOTAL_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_TAX_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID,
                    REAL_ESTATE_LEASE_DRAWER_LINE_ANCHOR_ID,
                    "real-estate-lease")) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "digital-real-estate-lease public header/totals layout anchors incomplete; downgraded to text rules");
            }
            if (parseRealEstateLeaseFieldsByLayout(invoiceDocument, layoutSnapshot, profile) == 0) {
                invoiceDocument.parseMetadata.degradedReasons.add(
                        "real-estate-lease specific-field layout anchors incomplete; downgraded to text rules");
            }
            return;
        }
        if ("digital-real-estate-sale".equals(profileId)) {
            if (parseRealEstateSaleFieldsByLayout(invoiceDocument, layoutSnapshot, profile) == 0) {
                invoiceDocument.parseMetadata.degradedReasons.add("不动产销售特定字段未命中布局锚点规则，已降级为文本规则解析");
            }
            return;
        }
        if ("digital-real-estate-lease".equals(profileId)
                && parseRealEstateLeaseFieldsByLayout(invoiceDocument, layoutSnapshot, profile) == 0) {
            invoiceDocument.parseMetadata.degradedReasons.add("不动产经营租赁特定字段未命中布局锚点规则，已降级为文本规则解析");
        }
    }

    private boolean parseBaseDigitalSpecialFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        parseBaseDigitalSpecialTitleAndNumberByLayout(invoiceDocument, layoutSnapshot, profile);
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.issueDate",
                List.of(BASE_SPECIAL_ISSUE_DATE_LINE_ANCHOR_ID));
        parseBaseDigitalSpecialPartyInfoByLayout(invoiceDocument, layoutSnapshot, profile);
        parseBaseDigitalSpecialTotalsByLayout(invoiceDocument, layoutSnapshot, profile);
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "remarks.drawer",
                List.of(BASE_SPECIAL_DRAWER_LINE_ANCHOR_ID));
        return hasBaseDigitalSpecialCoreFields(invoiceDocument);
    }

    private boolean parseBaseDigitalNormalFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        parseTitleAndNumberByLayout(invoiceDocument, layoutSnapshot, profile, BASE_NORMAL_TITLE_NUMBER_LINE_ANCHOR_ID,
                "由基础普票票头组合行解析得到");
        setFieldIfBlankByLayoutLineAnchor(invoiceDocument, layoutSnapshot, profile, "documentInfo.title",
                BASE_NORMAL_TITLE_LINE_ANCHOR_ID, "layout-anchor", "由基础普票票头布局锚点行解析得到");
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.invoiceNumber",
                List.of(BASE_NORMAL_INVOICE_NUMBER_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.issueDate",
                List.of(BASE_NORMAL_ISSUE_DATE_LINE_ANCHOR_ID));
        parseDualPartyInfoByLayout(invoiceDocument, layoutSnapshot, profile, BASE_NORMAL_PARTY_NAME_LINE_ANCHOR_ID,
                BASE_NORMAL_PARTY_TAX_ID_LINE_ANCHOR_ID, "基础普票");
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "seller.name",
                List.of(BASE_NORMAL_SELLER_NAME_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "seller.taxId",
                List.of(BASE_NORMAL_SELLER_TAX_ID_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "buyer.name",
                List.of(BASE_NORMAL_BUYER_NAME_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "buyer.taxId",
                List.of(BASE_NORMAL_BUYER_TAX_ID_LINE_ANCHOR_ID));
        parseTotalsByLayout(invoiceDocument, layoutSnapshot, profile, BASE_NORMAL_TOTAL_LINE_ANCHOR_ID,
                BASE_NORMAL_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID, "基础普票");
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountExcludingTax",
                List.of(BASE_NORMAL_TOTAL_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.taxAmount",
                List.of(BASE_NORMAL_TAX_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountIncludingTaxUpper",
                List.of(BASE_NORMAL_TOTAL_AMOUNT_UPPER_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountIncludingTax",
                List.of(BASE_NORMAL_TOTAL_AMOUNT_LOWER_LINE_ANCHOR_ID));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "remarks.drawer",
                List.of(BASE_NORMAL_DRAWER_LINE_ANCHOR_ID));
        return hasBaseDigitalSpecialCoreFields(invoiceDocument);
    }

    private boolean parseSeparatedPublicFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String titleAnchorId,
            String invoiceNumberAnchorId,
            String issueDateAnchorId,
            String sellerNameAnchorId,
            String sellerTaxIdAnchorId,
            String buyerNameAnchorId,
            String buyerTaxIdAnchorId,
            String totalLineAnchorId,
            String taxLineAnchorId,
            String totalAmountUpperLineAnchorId,
            String totalAmountLowerLineAnchorId,
            String drawerLineAnchorId,
            String invoiceFamilyName) {
        setFieldIfBlankByLayoutLineAnchor(invoiceDocument, layoutSnapshot, profile, "documentInfo.title",
                titleAnchorId, "layout-anchor", "由" + invoiceFamilyName + "票头布局锚点行解析得到");
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.invoiceNumber",
                List.of(invoiceNumberAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.issueDate",
                List.of(issueDateAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "seller.name",
                List.of(sellerNameAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "seller.taxId",
                List.of(sellerTaxIdAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "buyer.name",
                List.of(buyerNameAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "buyer.taxId",
                List.of(buyerTaxIdAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountExcludingTax",
                List.of(totalLineAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.taxAmount",
                List.of(taxLineAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountIncludingTaxUpper",
                List.of(totalAmountUpperLineAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "totals.amountIncludingTax",
                List.of(totalAmountLowerLineAnchorId));
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "remarks.drawer",
                List.of(drawerLineAnchorId));
        return hasSeparatedPublicFieldCoreCoverage(invoiceDocument, layoutSnapshot, profile, taxLineAnchorId);
    }

    private boolean parseSeparatedPublicFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String anchorPrefix,
            String invoiceFamilyName) {
        return parseSeparatedPublicFieldsByLayout(invoiceDocument, layoutSnapshot, profile,
                anchorPrefix + "-title-line",
                anchorPrefix + "-invoice-number-line",
                anchorPrefix + "-issue-date-line",
                anchorPrefix + "-seller-name-line",
                anchorPrefix + "-seller-tax-id-line",
                anchorPrefix + "-buyer-name-line",
                anchorPrefix + "-buyer-tax-id-line",
                anchorPrefix + "-total-line",
                anchorPrefix + "-tax-line",
                anchorPrefix + "-total-amount-upper-line",
                anchorPrefix + "-total-amount-lower-line",
                anchorPrefix + "-drawer-line",
                invoiceFamilyName);
    }

    private void parseBaseDigitalSpecialTitleAndNumberByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.AnchorValueResult anchorValue = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                BASE_SPECIAL_TITLE_NUMBER_LINE_ANCHOR_ID);
        if (!anchorValue.matched || StringUtils.isBlank(anchorValue.lineText)) {
            return;
        }

        Matcher matcher = BASE_SPECIAL_TITLE_NUMBER_LINE_PATTERN.matcher(anchorValue.lineText);
        if (!matcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "documentInfo.title", matcher.group("title"), "layout-anchor",
                "由基础专票票头布局锚点行解析得到");
        setFieldIfBlank(invoiceDocument, "documentInfo.invoiceNumber", matcher.group("number"), "layout-anchor",
                "由基础专票票头布局锚点行解析得到");
    }

    private void parseBaseDigitalSpecialPartyInfoByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.AnchorValueResult nameLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                BASE_SPECIAL_PARTY_NAME_LINE_ANCHOR_ID);
        if (nameLine.matched && StringUtils.isNotBlank(nameLine.lineText)) {
            Matcher matcher = BASE_SPECIAL_PARTY_NAME_LINE_PATTERN.matcher(nameLine.lineText);
            if (matcher.matches()) {
                setFieldIfBlank(invoiceDocument, "buyer.name", matcher.group("buyer"), "layout-anchor",
                        "由基础专票购销方双栏名称行解析得到");
                setFieldIfBlank(invoiceDocument, "seller.name", matcher.group("seller"), "layout-anchor",
                        "由基础专票购销方双栏名称行解析得到");
            }
        }

        LayoutInterpreter.AnchorValueResult taxIdLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                BASE_SPECIAL_PARTY_TAX_ID_LINE_ANCHOR_ID);
        if (!taxIdLine.matched || StringUtils.isBlank(taxIdLine.lineText)) {
            return;
        }
        Matcher matcher = BASE_SPECIAL_PARTY_TAX_ID_LINE_PATTERN.matcher(taxIdLine.lineText);
        if (!matcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "buyer.taxId", matcher.group("buyer"), "layout-anchor",
                "由基础专票购销方双栏税号行解析得到");
        setFieldIfBlank(invoiceDocument, "seller.taxId", matcher.group("seller"), "layout-anchor",
                "由基础专票购销方双栏税号行解析得到");
    }

    private void parseBaseDigitalSpecialTotalsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.AnchorValueResult totalLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                BASE_SPECIAL_TOTAL_LINE_ANCHOR_ID);
        if (totalLine.matched && StringUtils.isNotBlank(totalLine.lineText)) {
            Matcher totalMatcher = BASE_SPECIAL_TOTAL_LINE_PATTERN.matcher(totalLine.lineText);
            if (totalMatcher.matches()) {
                setFieldIfBlank(invoiceDocument, "totals.amountExcludingTax", totalMatcher.group("amount"),
                        "layout-anchor", "由基础专票合计布局行解析得到");
                setFieldIfBlank(invoiceDocument, "totals.taxAmount", totalMatcher.group("tax"),
                        "layout-anchor", "由基础专票合计布局行解析得到");
            }
        }

        LayoutInterpreter.AnchorValueResult totalAmountLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                BASE_SPECIAL_TOTAL_AMOUNT_LINE_ANCHOR_ID);
        if (!totalAmountLine.matched || StringUtils.isBlank(totalAmountLine.lineText)) {
            return;
        }
        Matcher totalAmountMatcher = BASE_SPECIAL_TOTAL_AMOUNT_LINE_PATTERN.matcher(totalAmountLine.lineText);
        if (!totalAmountMatcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "totals.amountIncludingTaxUpper", totalAmountMatcher.group("upper"),
                "layout-anchor", "由基础专票价税合计布局行解析得到");
        setFieldIfBlank(invoiceDocument, "totals.amountIncludingTax", totalAmountMatcher.group("lower"),
                "layout-anchor", "由基础专票价税合计布局行解析得到");
    }

    private boolean hasBaseDigitalSpecialCoreFields(InvoiceDocument invoiceDocument) {
        return StringUtils.isNotBlank(invoiceDocument.documentInfo.title)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.invoiceNumber)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.issueDate)
                && StringUtils.isNotBlank(invoiceDocument.buyer.name)
                && StringUtils.isNotBlank(invoiceDocument.buyer.taxId)
                && StringUtils.isNotBlank(invoiceDocument.seller.name)
                && StringUtils.isNotBlank(invoiceDocument.seller.taxId)
                && invoiceDocument.totals.amountExcludingTax != null
                && invoiceDocument.totals.taxAmount != null
                && invoiceDocument.totals.amountIncludingTax != null
                && StringUtils.isNotBlank(invoiceDocument.totals.amountIncludingTaxUpper);
    }

    private boolean hasSeparatedPublicFieldCoreCoverage(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String taxLineAnchorId) {
        if (StringUtils.isBlank(invoiceDocument.documentInfo.title)
                || StringUtils.isBlank(invoiceDocument.documentInfo.invoiceNumber)
                || StringUtils.isBlank(invoiceDocument.documentInfo.issueDate)
                || StringUtils.isBlank(invoiceDocument.buyer.name)
                || StringUtils.isBlank(invoiceDocument.buyer.taxId)
                || StringUtils.isBlank(invoiceDocument.seller.name)
                || StringUtils.isBlank(invoiceDocument.seller.taxId)
                || invoiceDocument.totals.amountExcludingTax == null
                || invoiceDocument.totals.amountIncludingTax == null
                || StringUtils.isBlank(invoiceDocument.totals.amountIncludingTaxUpper)) {
            return false;
        }
        if (invoiceDocument.totals.taxAmount != null) {
            return true;
        }
        LayoutInterpreter.AnchorValueResult taxLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                taxLineAnchorId);
        return taxLine.matched && StringUtils.isNotBlank(trimTrailingDelimiter(taxLine.value));
    }

    private boolean parseSpecialTransportPublicFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String titleNumberAnchorId,
            String issueDateAnchorId,
            String partyNameAnchorId,
            String partyTaxIdAnchorId,
            String totalLineAnchorId,
            String totalAmountLineAnchorId,
            String drawerAnchorId,
            String invoiceFamilyName) {
        parseTitleAndNumberByLayout(invoiceDocument, layoutSnapshot, profile, titleNumberAnchorId,
                "由" + invoiceFamilyName + "票头布局锚点行解析得到");
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "documentInfo.issueDate",
                List.of(issueDateAnchorId));
        parseDualPartyInfoByLayout(invoiceDocument, layoutSnapshot, profile, partyNameAnchorId, partyTaxIdAnchorId,
                invoiceFamilyName);
        parseTotalsByLayout(invoiceDocument, layoutSnapshot, profile, totalLineAnchorId, totalAmountLineAnchorId,
                invoiceFamilyName);
        setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile, "remarks.drawer",
                List.of(drawerAnchorId));
        return hasBaseDigitalSpecialCoreFields(invoiceDocument);
    }

    private void parseTitleAndNumberByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String anchorId,
            String note) {
        LayoutInterpreter.AnchorValueResult anchorValue = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                anchorId);
        if (!anchorValue.matched || StringUtils.isBlank(anchorValue.lineText)) {
            return;
        }

        Matcher matcher = BASE_SPECIAL_TITLE_NUMBER_LINE_PATTERN.matcher(anchorValue.lineText);
        if (!matcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "documentInfo.title", matcher.group("title"), "layout-anchor", note);
        setFieldIfBlank(invoiceDocument, "documentInfo.invoiceNumber", matcher.group("number"), "layout-anchor", note);
    }

    private void parseDualPartyInfoByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String nameAnchorId,
            String taxIdAnchorId,
            String invoiceFamilyName) {
        LayoutInterpreter.AnchorValueResult nameLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                nameAnchorId);
        if (nameLine.matched && StringUtils.isNotBlank(nameLine.lineText)) {
            Matcher matcher = BASE_SPECIAL_PARTY_NAME_LINE_PATTERN.matcher(nameLine.lineText);
            if (matcher.matches()) {
                setFieldIfBlank(invoiceDocument, "buyer.name", matcher.group("buyer"), "layout-anchor",
                        "由" + invoiceFamilyName + "购销方双栏名称行解析得到");
                setFieldIfBlank(invoiceDocument, "seller.name", matcher.group("seller"), "layout-anchor",
                        "由" + invoiceFamilyName + "购销方双栏名称行解析得到");
            }
        }

        LayoutInterpreter.AnchorValueResult taxIdLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                taxIdAnchorId);
        if (!taxIdLine.matched || StringUtils.isBlank(taxIdLine.lineText)) {
            return;
        }
        Matcher matcher = BASE_SPECIAL_PARTY_TAX_ID_LINE_PATTERN.matcher(taxIdLine.lineText);
        if (!matcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "buyer.taxId", matcher.group("buyer"), "layout-anchor",
                "由" + invoiceFamilyName + "购销方双栏税号行解析得到");
        setFieldIfBlank(invoiceDocument, "seller.taxId", matcher.group("seller"), "layout-anchor",
                "由" + invoiceFamilyName + "购销方双栏税号行解析得到");
    }

    private void parseTotalsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String totalLineAnchorId,
            String totalAmountLineAnchorId,
            String invoiceFamilyName) {
        LayoutInterpreter.AnchorValueResult totalLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                totalLineAnchorId);
        if (totalLine.matched && StringUtils.isNotBlank(totalLine.lineText)) {
            Matcher totalMatcher = BASE_SPECIAL_TOTAL_LINE_PATTERN.matcher(totalLine.lineText);
            if (totalMatcher.matches()) {
                setFieldIfBlank(invoiceDocument, "totals.amountExcludingTax", totalMatcher.group("amount"),
                        "layout-anchor", "由" + invoiceFamilyName + "合计布局行解析得到");
                setFieldIfBlank(invoiceDocument, "totals.taxAmount", totalMatcher.group("tax"),
                        "layout-anchor", "由" + invoiceFamilyName + "合计布局行解析得到");
            }
        }

        LayoutInterpreter.AnchorValueResult totalAmountLine = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                totalAmountLineAnchorId);
        if (!totalAmountLine.matched || StringUtils.isBlank(totalAmountLine.lineText)) {
            return;
        }
        Matcher totalAmountMatcher = BASE_SPECIAL_TOTAL_AMOUNT_LINE_PATTERN.matcher(totalAmountLine.lineText);
        if (!totalAmountMatcher.matches()) {
            return;
        }
        setFieldIfBlank(invoiceDocument, "totals.amountIncludingTaxUpper", totalAmountMatcher.group("upper"),
                "layout-anchor", "由" + invoiceFamilyName + "价税合计布局行解析得到");
        setFieldIfBlank(invoiceDocument, "totals.amountIncludingTax", totalAmountMatcher.group("lower"),
                "layout-anchor", "由" + invoiceFamilyName + "价税合计布局行解析得到");
    }

    private int parseRealEstateSaleFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        int matchedCount = 0;
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.realEstateUnitNumber",
                REAL_ESTATE_SALE_UNIT_NUMBER_ANCHOR_IDS)) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.realEstateAddress",
                List.of("real-estate-sale-address"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                List.of("real-estate-sale-land-project-number"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.crossRegionIdentifier",
                List.of("real-estate-sale-cross-region"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.approvedTaxPrice",
                List.of("real-estate-sale-approved-tax-price"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                REAL_ESTATE_SALE_ACTUAL_TRANSACTION_ANCHOR_IDS)) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateSales.realEstateWarrantNumber",
                REAL_ESTATE_SALE_WARRANT_NUMBER_ANCHOR_IDS)) {
            matchedCount++;
        }
        return matchedCount;
    }

    private int parseRealEstateLeaseFieldsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        int matchedCount = 0;
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateLease.realEstateAddress",
                List.of("real-estate-lease-address"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                List.of("real-estate-lease-term"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateLease.crossRegionIdentifier",
                List.of("real-estate-lease-cross-region"))) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateLease.realEstateWarrantNumber",
                REAL_ESTATE_LEASE_WARRANT_NUMBER_ANCHOR_IDS)) {
            matchedCount++;
        }
        if (setFieldIfBlankByLayoutAnchors(invoiceDocument, layoutSnapshot, profile,
                "specificInfo.realEstateLease.plateNumber",
                List.of("real-estate-lease-plate-number"))) {
            matchedCount++;
        }
        return matchedCount;
    }

    private boolean setFieldIfBlankByLayoutAnchors(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String fieldKey,
            List<String> anchorIds) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue)) {
            return false;
        }
        for (String anchorId : anchorIds) {
            LayoutInterpreter.AnchorValueResult anchorValue = layoutInterpreter.extractAnchorValue(layoutSnapshot,
                    profile, anchorId);
            if (!anchorValue.matched || StringUtils.isBlank(anchorValue.value)) {
                continue;
            }
            String value = trimTrailingDelimiter(anchorValue.value);
            if (!FieldPathAccessor.setValue(invoiceDocument, fieldKey, value,
                    resolveFieldSourceFormat(invoiceDocument), "layout-anchor")) {
                continue;
            }
            FieldPathAccessor.recordSource(invoiceDocument, fieldKey, resolveFieldSourceFormat(invoiceDocument),
                    "layout-anchor", "由布局锚点行解析得到");
            return true;
        }
        return false;
    }

    private boolean setFieldIfBlankByLayoutLineAnchor(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String fieldKey,
            String anchorId,
            String strategy,
            String note) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue)) {
            return false;
        }
        LayoutInterpreter.AnchorValueResult anchorValue = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile, anchorId);
        if (!anchorValue.matched || StringUtils.isBlank(anchorValue.lineText)) {
            return false;
        }
        if (!FieldPathAccessor.setValue(invoiceDocument, fieldKey, trimTrailingDelimiter(anchorValue.lineText),
                resolveFieldSourceFormat(invoiceDocument), strategy)) {
            return false;
        }
        FieldPathAccessor.recordSource(invoiceDocument, fieldKey, resolveFieldSourceFormat(invoiceDocument),
                strategy, note);
        return true;
    }

    private LineItemParseOutcome parseLineItems(InvoiceDocument invoiceDocument, LayoutSnapshot layoutSnapshot,
            List<String> pageTexts,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<List<String>> pageLines = pageTexts.stream()
                .map(this::splitLines)
                .filter(lines -> !lines.isEmpty())
                .toList();
        if (pageLines.isEmpty()) {
            return LineItemParseOutcome.none();
        }

        String parserType = resolveLineItemParser(profile);
        if ("freight_transport".equals(parserType)) {
            if (parseFreightLineItemsByLayout(invoiceDocument, layoutSnapshot, profile)) {
                return LineItemParseOutcome.layoutTable();
            }
            invoiceDocument.parseMetadata.degradedReasons.add("货物运输票种未完整命中布局表格规则，已降级为文本行解析");
            parseFreightLineItems(invoiceDocument, pageLines, profile);
            return LineItemParseOutcome.templateLines();
        }
        if ("passenger_transport".equals(parserType)) {
            if (parsePassengerLineItemsByLayout(invoiceDocument, layoutSnapshot, profile)) {
                return LineItemParseOutcome.layoutTable();
            }
            invoiceDocument.parseMetadata.degradedReasons.add("旅客运输票种未完整命中布局表格规则，已降级为文本行解析");
            parsePassengerLineItems(invoiceDocument, pageLines, profile);
            return LineItemParseOutcome.templateLines();
        }
        if ("construction_service".equals(parserType)) {
            if (parseConstructionServiceLineItemsByLayout(invoiceDocument, layoutSnapshot, profile)) {
                return LineItemParseOutcome.layoutTable();
            }
            invoiceDocument.parseMetadata.degradedReasons.add("建筑服务明细未命中布局表格规则，已降级为文本行解析");
            parseConstructionServiceLineItems(invoiceDocument, pageLines, profile, "construction-line");
            return LineItemParseOutcome.templateLines();
        }
        if ("toll".equals(parserType)) {
            List<InvoiceDocument.LineItem> layoutLineItems = parseTollLineItemsByLayout(layoutSnapshot, profile);
            if (!layoutLineItems.isEmpty()) {
                invoiceDocument.lineItems.addAll(layoutLineItems);
                return LineItemParseOutcome.layoutTable();
            }
            invoiceDocument.parseMetadata.degradedReasons.add("通行费明细未命中布局表格规则，已降级为文本行解析");
            invoiceDocument.lineItems.addAll(parseTollLineItems(pageLines, profile));
            return LineItemParseOutcome.templateLines();
        }
        if ("digital-differential-taxation".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    DIFFERENTIAL_TAXATION_STANDARD_LINE_ITEMS_REGION_ID,
                    "differential-taxation standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-agricultural-sale".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    AGRICULTURAL_SALE_STANDARD_LINE_ITEMS_REGION_ID,
                    "agricultural-sale standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-agricultural-purchase".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    AGRICULTURAL_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID,
                    "agricultural-purchase standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-photovoltaic-purchase".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    PHOTOVOLTAIC_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID,
                    "photovoltaic-purchase standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-rare-earth".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    RARE_EARTH_STANDARD_LINE_ITEMS_REGION_ID,
                    "rare-earth standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-refined-oil".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    REFINED_OIL_STANDARD_LINE_ITEMS_REGION_ID,
                    "refined-oil standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-tobacco".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    TOBACCO_STANDARD_LINE_ITEMS_REGION_ID,
                    "tobacco standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-electronic-tobacco".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    ELECTRONIC_TOBACCO_STANDARD_LINE_ITEMS_REGION_ID,
                    "electronic-tobacco standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-scrap-product-purchase".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    SCRAP_PRODUCT_PURCHASE_STANDARD_LINE_ITEMS_REGION_ID,
                    "scrap-product-purchase standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-vehicle-vessel-tax-collection".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    VEHICLE_VESSEL_TAX_COLLECTION_STANDARD_LINE_ITEMS_REGION_ID,
                    "vehicle-vessel-tax-collection standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-tractor-harvester".equals(StringUtils.trimToEmpty(profile.id))) {
            return parseStandardLineItemsByLayoutMainPath(invoiceDocument, layoutSnapshot, pageLines, profile,
                    TRACTOR_HARVESTER_STANDARD_LINE_ITEMS_REGION_ID,
                    "tractor-harvester standard line-items did not match layout-table; downgraded to template-lines");
        }
        if ("digital-real-estate-sale".equals(StringUtils.trimToEmpty(profile.id))) {
            List<InvoiceDocument.LineItem> layoutLineItems = parseStandardLineItemsByLayout(layoutSnapshot,
                    profile, REAL_ESTATE_SALE_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutLineItems.isEmpty()) {
                invoiceDocument.lineItems.addAll(layoutLineItems);
                return LineItemParseOutcome.layoutTable();
            }
            List<InvoiceDocument.LineItem> layoutRegionLineItems = parseStandardLineItemsByLayoutRegion(layoutSnapshot,
                    profile, REAL_ESTATE_SALE_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutRegionLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("不动产销售标准明细未命中布局表格规则，已降级为布局区域解析");
                invoiceDocument.lineItems.addAll(layoutRegionLineItems);
                return new LineItemParseOutcome("layout-region", "由布局区域解析得到");
            }
            List<InvoiceDocument.LineItem> fallbackLineItems = parseStandardLineItems(pageLines, profile);
            if (!fallbackLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("不动产销售标准明细未命中布局表格和布局区域规则，已降级为文本行解析");
            }
            invoiceDocument.lineItems.addAll(fallbackLineItems);
            return LineItemParseOutcome.templateLines();
        }
        if ("digital-real-estate-lease".equals(StringUtils.trimToEmpty(profile.id))) {
            List<InvoiceDocument.LineItem> layoutLineItems = parseStandardLineItemsByLayout(layoutSnapshot,
                    profile, REAL_ESTATE_LEASE_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutLineItems.isEmpty()) {
                invoiceDocument.lineItems.addAll(layoutLineItems);
                return LineItemParseOutcome.layoutTable();
            }
            List<InvoiceDocument.LineItem> layoutRegionLineItems = parseStandardLineItemsByLayoutRegion(layoutSnapshot,
                    profile, REAL_ESTATE_LEASE_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutRegionLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("不动产经营租赁标准明细未命中布局表格规则，已降级为布局区域解析");
                invoiceDocument.lineItems.addAll(layoutRegionLineItems);
                return new LineItemParseOutcome("layout-region", "由布局区域解析得到");
            }
            List<InvoiceDocument.LineItem> fallbackLineItems = parseStandardLineItems(pageLines, profile);
            if (!fallbackLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("不动产经营租赁标准明细未命中布局表格和布局区域规则，已降级为文本行解析");
            }
            invoiceDocument.lineItems.addAll(fallbackLineItems);
            return LineItemParseOutcome.templateLines();
        }

        if ("base-digital-special".equals(StringUtils.trimToEmpty(profile.id))) {
            List<InvoiceDocument.LineItem> layoutLineItems = parseStandardLineItemsByLayout(layoutSnapshot, profile,
                    BASE_SPECIAL_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutLineItems.isEmpty()) {
                invoiceDocument.lineItems.addAll(layoutLineItems);
                return LineItemParseOutcome.layoutTable();
            }
            List<InvoiceDocument.LineItem> layoutRegionLineItems = parseStandardLineItemsByLayoutRegion(layoutSnapshot,
                    profile, BASE_SPECIAL_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutRegionLineItems.isEmpty()) {
            }
            List<InvoiceDocument.LineItem> fallbackLineItems = parseStandardLineItems(pageLines, profile);
            if (!fallbackLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("基础专票标准明细未命中布局表格规则，已降级为文本行解析");
            }
            invoiceDocument.lineItems.addAll(fallbackLineItems);
            return LineItemParseOutcome.templateLines();
        }
        if ("base-digital-normal".equals(StringUtils.trimToEmpty(profile.id))) {
            List<InvoiceDocument.LineItem> layoutLineItems = parseStandardLineItemsByLayout(layoutSnapshot, profile,
                    BASE_NORMAL_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutLineItems.isEmpty()) {
                invoiceDocument.lineItems.addAll(layoutLineItems);
                return LineItemParseOutcome.layoutTable();
            }
            List<InvoiceDocument.LineItem> layoutRegionLineItems = parseStandardLineItemsByLayoutRegion(layoutSnapshot,
                    profile, BASE_NORMAL_STANDARD_LINE_ITEMS_REGION_ID);
            if (!layoutRegionLineItems.isEmpty()) {
            }
            List<InvoiceDocument.LineItem> fallbackLineItems = parseStandardLineItems(pageLines, profile);
            if (!fallbackLineItems.isEmpty()) {
                invoiceDocument.parseMetadata.degradedReasons.add("基础普票标准明细未命中布局表格规则，已降级为文本行解析");
            }
            invoiceDocument.lineItems.addAll(fallbackLineItems);
            return LineItemParseOutcome.templateLines();
        }

        invoiceDocument.lineItems.addAll(parseStandardLineItems(pageLines, profile));
        return LineItemParseOutcome.templateLines();
    }

    private void parseMedicalStructuredSections(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            Supplier<List<PdfPageLayoutExtractor.PageSnapshot>> pageSnapshotsSupplier,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        boolean outpatientProfile = profile.invoiceTypes.contains("medical_outpatient");
        boolean inpatientProfile = profile.invoiceTypes.contains("medical_inpatient");
        if (!outpatientProfile && !inpatientProfile) {
            return;
        }
        LazyPageSnapshotContext fallbackContext = new LazyPageSnapshotContext(pageSnapshotsSupplier);

        if (outpatientProfile) {
            List<InvoiceDocument.OutpatientInvoiceDetail> layoutInvoiceDetails =
                    parseOutpatientInvoiceDetailsByLayout(layoutSnapshot, profile);
            List<InvoiceDocument.OutpatientInvoiceDetail> invoiceDetails = new ArrayList<>(layoutInvoiceDetails);
            if (invoiceDetails.isEmpty()) {
                mergeOutpatientInvoiceDetails(invoiceDetails,
                        parseOutpatientInvoiceDetailPages(fallbackContext.pageSnapshots(), profile));
                mergeOutpatientInvoiceDetails(invoiceDetails, parseStructuredSection(fallbackContext.lines(),
                        this::isOutpatientInvoiceDetailsHeader,
                        this::parseOutpatientInvoiceDetailRow));
            }
            if (!invoiceDetails.isEmpty()) {
                boolean outpatientInvoiceDetailsDegraded = layoutInvoiceDetails.isEmpty();
                invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.addAll(invoiceDetails);
                FieldPathAccessor.recordSource(invoiceDocument,
                        "specificInfo.medicalServiceOutpatient.invoiceDetails",
                        resolveFieldSourceFormat(invoiceDocument),
                        outpatientInvoiceDetailsDegraded ? "template-lines" : "layout-table",
                        outpatientInvoiceDetailsDegraded ? "由门诊发票明细兼容降级链路解析得到" : "由门诊发票明细布局表格区域解析得到");
                if (outpatientInvoiceDetailsDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("门诊发票明细未命中共享布局表格规则，已降级为兼容解析");
                }
            }

            List<InvoiceDocument.ProvinceCustomElement> layoutProvinceCustomElements =
                    parseProvinceCustomElementsByLayout(layoutSnapshot, profile, OUTPATIENT_PROVINCE_CUSTOM_REGION_ID);
            List<InvoiceDocument.ProvinceCustomElement> provinceCustomElements = new ArrayList<>(layoutProvinceCustomElements);
            if (provinceCustomElements.isEmpty()) {
                mergeProvinceCustomElements(provinceCustomElements,
                        parseOutpatientProvinceCustomElementPages(fallbackContext.pageSnapshots(), profile));
                mergeProvinceCustomElements(provinceCustomElements, parseStructuredSection(fallbackContext.lines(),
                        this::isProvinceCustomHeader,
                        this::parseProvinceCustomElementRow));
            }
            if (!provinceCustomElements.isEmpty()) {
                boolean outpatientProvinceDegraded = layoutProvinceCustomElements.isEmpty();
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements.addAll(provinceCustomElements);
                FieldPathAccessor.recordSource(invoiceDocument,
                        "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                        resolveFieldSourceFormat(invoiceDocument),
                        outpatientProvinceDegraded ? "template-lines" : "layout-table",
                        outpatientProvinceDegraded ? "由门诊省市自定义要素兼容降级链路解析得到" : "由门诊省市自定义要素布局表格区域解析得到");
                if (outpatientProvinceDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("门诊省市自定义要素未命中共享布局表格规则，已降级为兼容解析");
                }
            }

            List<InvoiceDocument.OutpatientOtherDetail> layoutOtherDetails =
                    parseOutpatientOtherDetailsByLayout(layoutSnapshot, profile);
            List<InvoiceDocument.OutpatientOtherDetail> otherDetails = new ArrayList<>(layoutOtherDetails);
            if (otherDetails.isEmpty()) {
                mergeOutpatientOtherDetails(otherDetails,
                        parseOutpatientOtherDetailPages(fallbackContext.pageSnapshots(), profile));
                mergeOutpatientOtherDetails(otherDetails, parseStructuredSection(fallbackContext.lines(),
                        this::isOutpatientOtherDetailsHeader,
                        this::parseOutpatientOtherDetailRow));
            }
            if (!otherDetails.isEmpty()) {
                boolean outpatientOtherDegraded = layoutOtherDetails.isEmpty();
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails.addAll(otherDetails);
                FieldPathAccessor.recordSource(invoiceDocument,
                        "specificInfo.medicalServiceOutpatient.otherDetails",
                        resolveFieldSourceFormat(invoiceDocument),
                        outpatientOtherDegraded ? "template-lines" : "layout-table",
                        outpatientOtherDegraded ? "由门诊其他明细兼容降级链路解析得到" : "由门诊其他明细布局表格区域解析得到");
                if (outpatientOtherDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("门诊其他明细未命中共享布局表格规则，已降级为兼容解析");
                }
            }
        }

        if (inpatientProfile) {
            List<InvoiceDocument.InpatientInvoiceDetail> layoutInvoiceDetails =
                    parseInpatientInvoiceDetailsByLayout(layoutSnapshot, profile);
            List<InvoiceDocument.InpatientInvoiceDetail> invoiceDetails = new ArrayList<>(layoutInvoiceDetails);
            if (invoiceDetails.isEmpty()) {
                mergeInpatientInvoiceDetails(invoiceDetails,
                        parseInpatientInvoiceDetailPages(fallbackContext.pageSnapshots(), profile));
                mergeInpatientInvoiceDetails(invoiceDetails, parseInpatientInvoiceDetailsSection(fallbackContext.lines()));
            }
            if (!invoiceDetails.isEmpty()) {
                boolean inpatientInvoiceDegraded = layoutInvoiceDetails.isEmpty();
                invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.addAll(invoiceDetails);
                FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServicesInpatient.invoiceDetails",
                        resolveFieldSourceFormat(invoiceDocument),
                        inpatientInvoiceDegraded ? "template-lines" : "layout-table",
                        inpatientInvoiceDegraded ? "由住院发票明细兼容降级链路解析得到" : "由住院发票明细布局表格区域解析得到");
                if (inpatientInvoiceDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("住院发票明细未命中共享布局表格规则，已降级为兼容解析");
                }
            }

            List<InvoiceDocument.ProvinceCustomElement> layoutProvinceCustomElements =
                    parseProvinceCustomElementsByLayout(layoutSnapshot, profile, INPATIENT_PROVINCE_CUSTOM_REGION_ID);
            List<InvoiceDocument.ProvinceCustomElement> provinceCustomElements = new ArrayList<>(layoutProvinceCustomElements);
            if (provinceCustomElements.isEmpty()) {
                mergeProvinceCustomElements(provinceCustomElements,
                        parseInpatientProvinceCustomElementPages(fallbackContext.pageSnapshots(), profile));
                mergeProvinceCustomElements(provinceCustomElements, parseStructuredSection(fallbackContext.lines(),
                        this::isProvinceCustomHeader,
                        this::parseProvinceCustomElementRow));
            }
            if (!provinceCustomElements.isEmpty()) {
                boolean inpatientProvinceDegraded = layoutProvinceCustomElements.isEmpty();
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements.addAll(provinceCustomElements);
                FieldPathAccessor.recordSource(invoiceDocument,
                        "specificInfo.medicalServicesInpatient.provinceCustomElements",
                        resolveFieldSourceFormat(invoiceDocument),
                        inpatientProvinceDegraded ? "template-lines" : "layout-table",
                        inpatientProvinceDegraded ? "由住院省市自定义要素兼容降级链路解析得到" : "由住院省市自定义要素布局表格区域解析得到");
                if (inpatientProvinceDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("住院省市自定义要素未命中共享布局表格规则，已降级为兼容解析");
                }
            }

            List<InvoiceDocument.HospitalizationOtherDetail> layoutOtherDetails =
                    parseInpatientOtherDetailsByLayout(layoutSnapshot, profile);
            List<InvoiceDocument.HospitalizationOtherDetail> otherDetails = new ArrayList<>(layoutOtherDetails);
            if (otherDetails.isEmpty()) {
                mergeHospitalizationOtherDetails(otherDetails,
                        parseInpatientOtherDetailPages(fallbackContext.pageSnapshots(), profile));
                mergeHospitalizationOtherDetails(otherDetails, parseStructuredSection(fallbackContext.lines(),
                        this::isHospitalizationOtherDetailsHeader,
                        this::parseHospitalizationOtherDetailRow));
            }
            if (!otherDetails.isEmpty()) {
                boolean inpatientOtherDegraded = layoutOtherDetails.isEmpty();
                invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails.addAll(otherDetails);
                FieldPathAccessor.recordSource(invoiceDocument,
                        "specificInfo.medicalServicesInpatient.otherDetails",
                        resolveFieldSourceFormat(invoiceDocument),
                        inpatientOtherDegraded ? "template-lines" : "layout-table",
                        inpatientOtherDegraded ? "由住院其他明细兼容降级链路解析得到" : "由住院其他明细布局表格区域解析得到");
                if (inpatientOtherDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("住院其他明细未命中共享布局表格规则，已降级为兼容解析");
                }
            }

            List<InvoiceDocument.MedicalFeeDetail> layoutFeeDetails = parseMedicalFeeDetailsByLayout(layoutSnapshot, profile);
            List<InvoiceDocument.MedicalFeeDetail> feeDetails = new ArrayList<>(layoutFeeDetails);
            if (feeDetails.isEmpty()) {
                mergeMedicalFeeDetails(feeDetails, parseStructuredSection(fallbackContext.lines(),
                        this::isMedicalFeeDetailsHeader,
                        this::parseMedicalFeeDetailRow));
                mergeMedicalFeeDetails(feeDetails, parseMedicalFeeListPages(fallbackContext.pageSnapshots(), profile));
                mergeMedicalFeeDetails(feeDetails, parseStructuredSection(fallbackContext.lines(),
                        this::isMedicalFeeListPageHeader,
                        this::parseMedicalFeeListPageRow));
            }
            if (!feeDetails.isEmpty()) {
                boolean inpatientFeeDegraded = layoutFeeDetails.isEmpty();
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.addAll(feeDetails);
                FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServicesInpatient.feeDetails",
                        resolveFieldSourceFormat(invoiceDocument),
                        inpatientFeeDegraded ? "template-lines" : "layout-table",
                        inpatientFeeDegraded ? "由住院收费清单兼容降级链路解析得到" : "由住院收费清单页布局表格区域解析得到");
                if (inpatientFeeDegraded) {
                    invoiceDocument.parseMetadata.degradedReasons.add("住院收费清单页未命中共享布局表格规则，已降级为兼容解析");
                }
            }
        }
    }

    private List<InvoiceDocument.OutpatientInvoiceDetail> parseOutpatientInvoiceDetailsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                OUTPATIENT_INVOICE_DETAILS_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.OutpatientInvoiceDetail> details = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.OutpatientInvoiceDetail detail = parseOutpatientInvoiceDetailRow(row);
            if (detail != null) {
                details.add(detail);
            }
        }
        return details;
    }

    private List<InvoiceDocument.ProvinceCustomElement> parseProvinceCustomElementsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                regionId);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.ProvinceCustomElement> elements = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.ProvinceCustomElement element = parseProvinceCustomElementRow(row);
            if (element != null) {
                elements.add(element);
            }
        }
        return elements;
    }

    private List<InvoiceDocument.OutpatientOtherDetail> parseOutpatientOtherDetailsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                OUTPATIENT_OTHER_DETAILS_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.OutpatientOtherDetail> details = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.OutpatientOtherDetail detail = parseOutpatientOtherDetailRow(row);
            if (detail != null) {
                details.add(detail);
            }
        }
        return details;
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                INPATIENT_INVOICE_DETAILS_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.InpatientInvoiceDetail> details = new ArrayList<>();
        int nextSerialNumber = 1;
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            int serialNumberStart = nextSerialNumber;
            String rowSerial = compactSegment(row.leadingText);
            if (isIntegerToken(rowSerial)) {
                serialNumberStart = Integer.parseInt(rowSerial);
            }
            List<InvoiceDocument.InpatientInvoiceDetail> parsedRows = parseInpatientInvoiceDetailRow(row,
                    serialNumberStart);
            if (parsedRows.isEmpty()) {
                continue;
            }
            details.addAll(parsedRows);
            nextSerialNumber = serialNumberStart + parsedRows.size();
        }
        return details;
    }

    private List<InvoiceDocument.HospitalizationOtherDetail> parseInpatientOtherDetailsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                INPATIENT_OTHER_DETAILS_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.HospitalizationOtherDetail> details = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.HospitalizationOtherDetail detail = parseHospitalizationOtherDetailRow(row);
            if (detail != null) {
                details.add(detail);
            }
        }
        return details;
    }

    private List<InvoiceDocument.MedicalFeeDetail> parseMedicalFeeDetailsByLayout(
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                MEDICAL_FEE_LIST_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }
        List<InvoiceDocument.MedicalFeeDetail> details = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.MedicalFeeDetail detail = parseMedicalFeeListPageRow(row);
            if (detail != null) {
                details.add(detail);
            }
        }
        return details;
    }

    private InvoiceDocument.OutpatientInvoiceDetail parseOutpatientInvoiceDetailRow(LayoutInterpreter.TableRow row) {
        String itemName = StringUtils.trimToEmpty(row.leadingText).replaceFirst("^\\*", "").trim();
        String costDetails = StringUtils.trimToNull(row.get("cost_details"));
        String unit = StringUtils.trimToNull(row.get("unit"));
        String quantityDisplay = StringUtils.trimToNull(row.get("quantity"));
        String amountDisplay = StringUtils.trimToNull(row.get("amount"));
        String taxAmountDisplay = compactSegment(row.get("tax"));
        String other = StringUtils.trimToNull(row.get("other"));

        BigDecimal quantity = extractFirstDecimal(quantityDisplay);
        BigDecimal amount = extractFirstDecimal(amountDisplay);
        if (amount == null) {
            amount = FieldPathAccessor.parseDecimal(amountDisplay);
        }
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountDisplay);
        if (StringUtils.isBlank(itemName)
                || StringUtils.isBlank(costDetails)
                || StringUtils.isBlank(unit)
                || quantity == null
                || amount == null
                || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountDisplay))) {
            return null;
        }

        InvoiceDocument.OutpatientInvoiceDetail detail = new InvoiceDocument.OutpatientInvoiceDetail();
        detail.itemName = itemName;
        detail.costDetails = costDetails;
        detail.unit = unit;
        detail.quantityDisplay = quantityDisplay;
        detail.quantity = quantity;
        detail.amount = amount;
        detail.taxAmount = taxAmount;
        detail.other = other;
        return detail;
    }

    private InvoiceDocument.ProvinceCustomElement parseProvinceCustomElementRow(LayoutInterpreter.TableRow row) {
        String serialNumber = compactSegment(row.leadingText);
        if (!isIntegerToken(serialNumber)) {
            return null;
        }
        InvoiceDocument.ProvinceCustomElement element = new InvoiceDocument.ProvinceCustomElement();
        element.serialNumber = serialNumber;
        element.name = StringUtils.trimToNull(row.get("name"));
        element.content = StringUtils.trimToNull(row.get("content"));
        if (StringUtils.isBlank(element.name) || StringUtils.isBlank(element.content)) {
            return null;
        }
        return element;
    }

    private InvoiceDocument.OutpatientOtherDetail parseOutpatientOtherDetailRow(LayoutInterpreter.TableRow row) {
        String detailSerialNumber = compactSegment(row.leadingText);
        if (!isIntegerToken(detailSerialNumber)) {
            return null;
        }
        InvoiceDocument.OutpatientOtherDetail detail = new InvoiceDocument.OutpatientOtherDetail();
        detail.detailSerialNumber = detailSerialNumber;
        detail.other = StringUtils.trimToNull(row.get("other"));
        detail.costDetails = StringUtils.trimToNull(row.get("cost_details"));
        detail.miisCode = StringUtils.trimToNull(row.get("miis_code"));
        return StringUtils.isNotBlank(detail.costDetails) ? detail : null;
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailRow(LayoutInterpreter.TableRow row,
            int serialNumberStart) {
        InvoiceDocument.InpatientInvoiceDetail firstDetail = buildInpatientInvoiceDetail(
                StringUtils.trimToNull(row.get("first_item_name")),
                compactSegment(row.get("first_amount")),
                compactSegment(row.get("first_tax")),
                StringUtils.trimToNull(row.get("first_remark")),
                serialNumberStart);
        if (firstDetail == null) {
            return List.of();
        }

        List<InvoiceDocument.InpatientInvoiceDetail> details = new ArrayList<>();
        details.add(firstDetail);

        InvoiceDocument.InpatientInvoiceDetail secondDetail = buildInpatientInvoiceDetail(
                StringUtils.trimToNull(row.get("second_item_name")),
                compactSegment(row.get("second_amount")),
                compactSegment(row.get("second_tax")),
                StringUtils.trimToNull(row.get("second_remark")),
                serialNumberStart + 1);
        if (secondDetail != null) {
            details.add(secondDetail);
        }
        return details;
    }

    private InvoiceDocument.HospitalizationOtherDetail parseHospitalizationOtherDetailRow(LayoutInterpreter.TableRow row) {
        String serialNumber = compactSegment(row.leadingText);
        if (!isIntegerToken(serialNumber)) {
            return null;
        }
        String remark = StringUtils.trimToNull(row.get("remark"));
        if (StringUtils.isBlank(remark)) {
            return null;
        }
        InvoiceDocument.HospitalizationOtherDetail detail = new InvoiceDocument.HospitalizationOtherDetail();
        detail.serialNumber = serialNumber;
        detail.remark = remark;
        return detail;
    }

    private InvoiceDocument.MedicalFeeDetail parseMedicalFeeListPageRow(LayoutInterpreter.TableRow row) {
        String costDetails = StringUtils.trimToEmpty(row.leadingText).replaceFirst("^\\*", "").trim();
        if (StringUtils.isBlank(costDetails)) {
            return null;
        }

        String quantityDisplay = StringUtils.trimToNull(row.get("quantity"));
        String amountDisplay = StringUtils.trimToNull(row.get("amount"));
        String taxAmountDisplay = compactSegment(row.get("tax"));
        String remark = StringUtils.trimToNull(row.get("remark"));

        BigDecimal amount = extractFirstDecimal(amountDisplay);
        if (amount == null) {
            amount = FieldPathAccessor.parseDecimal(amountDisplay);
        }
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountDisplay);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountDisplay))) {
            return null;
        }

        QuantityAndUnit quantityAndUnit = parseQuantityAndUnitDisplay(quantityDisplay);
        InvoiceDocument.MedicalFeeDetail detail = new InvoiceDocument.MedicalFeeDetail();
        detail.costDetails = costDetails;
        detail.quantityDisplay = quantityAndUnit.display;
        detail.quantityValueDisplay = quantityAndUnit.quantityValueDisplay;
        detail.quantity = quantityAndUnit.quantity;
        detail.meaUnits = quantityAndUnit.unit;
        detail.amount = amount;
        detail.comTaxAm = taxAmount;
        detail.remark = remark;
        return detail;
    }

    private void recordSpecificInfoRootSources(InvoiceDocument invoiceDocument) {
        specCatalog.getFieldCatalog().stream()
                .map(field -> field.key)
                .filter(this::isSpecificInfoRootField)
                .distinct()
                .forEach(fieldKey -> recordSpecificInfoRootSourceIfPresent(invoiceDocument, fieldKey));
    }

    private boolean isSpecificInfoRootField(String fieldKey) {
        if (!StringUtils.startsWith(fieldKey, "specificInfo.")) {
            return false;
        }
        return fieldKey.indexOf('.', "specificInfo.".length()) < 0;
    }

    private void recordSpecificInfoRootSourceIfPresent(InvoiceDocument invoiceDocument, String fieldKey) {
        if (invoiceDocument.parseMetadata.hasFieldSource(fieldKey)) {
            return;
        }
        Object value = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (!FieldPathAccessor.hasValue(value)) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, fieldKey, resolveFieldSourceFormat(invoiceDocument), "pdf-specific-root",
                "由版式文本已解析特定要素字段归并得到");
    }

    private <T> List<T> parseStructuredSection(List<String> lines, Predicate<String> headerMatcher, Function<String, T> rowParser) {
        List<T> rows = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            if (!headerMatcher.test(lines.get(index))) {
                continue;
            }
            for (int rowIndex = index + 1; rowIndex < lines.size(); rowIndex++) {
                String line = lines.get(rowIndex);
                if (isMedicalStructuredSectionHeader(line) || isMedicalStructuredSectionTerminator(line)) {
                    break;
                }
                T row = rowParser.apply(line);
                if (row != null) {
                    rows.add(row);
                    continue;
                }
                if (looksLikeLabeledField(line)) {
                    break;
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailsSection(List<String> lines) {
        List<InvoiceDocument.InpatientInvoiceDetail> rows = new ArrayList<>();
        int serialNumber = 1;
        for (int index = 0; index < lines.size(); index++) {
            if (!isInpatientInvoiceDetailsHeader(lines.get(index))) {
                continue;
            }
            for (int rowIndex = index + 1; rowIndex < lines.size(); rowIndex++) {
                String line = lines.get(rowIndex);
                if (isMedicalStructuredSectionHeader(line) || isMedicalStructuredSectionTerminator(line)) {
                    break;
                }
                List<InvoiceDocument.InpatientInvoiceDetail> parsedRows = parseInpatientInvoiceDetailRow(line, serialNumber);
                if (!parsedRows.isEmpty()) {
                    rows.addAll(parsedRows);
                    serialNumber += parsedRows.size();
                    continue;
                }
                if (looksLikeLabeledField(line)) {
                    break;
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.InpatientInvoiceDetail> rows = new ArrayList<>();
        InpatientInvoiceDetailsRegionConfig regionConfig = resolveInpatientInvoiceDetailsRegionConfig(profile);
        int serialNumber = 1;
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isInpatientInvoiceDetailsHeader,
                    line -> isInpatientInvoiceDetailsHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            InpatientInvoiceDetailColumns columns = resolveInpatientInvoiceDetailsColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                List<InvoiceDocument.InpatientInvoiceDetail> parsedRows = parseInpatientInvoiceDetailRow(line, columns,
                        serialNumber);
                if (parsedRows.isEmpty()) {
                    parsedRows = parseInpatientInvoiceDetailRow(line.text, serialNumber);
                }
                if (!parsedRows.isEmpty()) {
                    rows.addAll(parsedRows);
                    serialNumber += parsedRows.size();
                }
            }
        }
        return rows;
    }

    private boolean isMedicalStructuredSectionHeader(String line) {
        return isOutpatientInvoiceDetailsHeader(line)
                || isInpatientInvoiceDetailsHeader(line)
                || isProvinceCustomHeader(line)
                || isOutpatientOtherDetailsHeader(line)
                || isHospitalizationOtherDetailsHeader(line)
                || isMedicalFeeDetailsHeader(line)
                || isMedicalFeeListPageHeader(line)
                || isUnsupportedMedicalInvoiceDetailsHeader(line);
    }

    private boolean isMedicalStructuredSectionTerminator(String line) {
        String normalized = collapseSpaces(line);
        return MEDICAL_SECTION_TERMINATORS.stream().anyMatch(marker -> normalized.startsWith(marker));
    }

    private boolean isProvinceCustomHeader(String line) {
        return StringUtils.contains(line, "省市自定义要素序号")
                && StringUtils.contains(line, "省市自定义要素名称")
                && StringUtils.contains(line, "省市自定义要素内容");
    }

    private boolean isOutpatientInvoiceDetailsHeader(String line) {
        return StringUtils.contains(line, "项目名称")
                && StringUtils.contains(line, "费用明细")
                && StringUtils.contains(line, "单位")
                && StringUtils.contains(line, "数量")
                && StringUtils.contains(line, "金额")
                && StringUtils.contains(line, "税额")
                && StringUtils.contains(line, "其他");
    }

    private boolean isInpatientInvoiceDetailsHeader(String line) {
        return StringUtils.countMatches(line, "项目名称") >= 2
                && StringUtils.countMatches(line, "金额") >= 2
                && StringUtils.countMatches(line, "税额") >= 2
                && StringUtils.countMatches(line, "备注") >= 2;
    }

    private boolean isOutpatientOtherDetailsHeader(String line) {
        return StringUtils.contains(line, "明细序号")
                && StringUtils.contains(line, "费用明细")
                && StringUtils.contains(line, "贯标码")
                && StringUtils.contains(line, "其他");
    }

    private boolean isHospitalizationOtherDetailsHeader(String line) {
        return StringUtils.contains(line, "明细序号")
                && StringUtils.contains(line, "备注")
                && !StringUtils.contains(line, "费用明细");
    }

    private boolean isMedicalFeeDetailsHeader(String line) {
        return StringUtils.contains(line, "住院收费明细序号")
                && StringUtils.contains(line, "住院发票明细序号")
                && StringUtils.contains(line, "费用明细")
                && StringUtils.contains(line, "税率");
    }

    private boolean isMedicalFeeListPageHeader(String line) {
        return !StringUtils.contains(line, "住院收费明细序号")
                && StringUtils.contains(line, "费用明细")
                && (StringUtils.contains(line, "数量/单位")
                        || (StringUtils.contains(line, "数量") && StringUtils.contains(line, "单位")))
                && StringUtils.contains(line, "金额")
                && StringUtils.contains(line, "税额")
                && StringUtils.contains(line, "备注");
    }

    private boolean isUnsupportedMedicalInvoiceDetailsHeader(String line) {
        if (isOutpatientInvoiceDetailsHeader(line) || isInpatientInvoiceDetailsHeader(line)) {
            return false;
        }
        return StringUtils.contains(line, "项目名称")
                && StringUtils.contains(line, "金额")
                && (StringUtils.contains(line, "规格型号") || StringUtils.contains(line, "数量"));
    }

    private boolean looksLikeLabeledField(String line) {
        return StringUtils.contains(line, "：") || StringUtils.contains(line, ":");
    }

    private InvoiceDocument.ProvinceCustomElement parseProvinceCustomElementRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 3 || !isIntegerToken(tokens[0])) {
            return null;
        }

        InvoiceDocument.ProvinceCustomElement entry = new InvoiceDocument.ProvinceCustomElement();
        entry.serialNumber = tokens[0];
        entry.name = tokens[1];
        entry.content = joinTokens(tokens, 2, tokens.length);
        return StringUtils.isNotBlank(entry.content) ? entry : null;
    }

    private InvoiceDocument.OutpatientInvoiceDetail parseOutpatientInvoiceDetailRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 6) {
            return null;
        }

        int quantityIndex = findOutpatientInvoiceDetailQuantityIndex(tokens);
        if (quantityIndex < 3) {
            return null;
        }

        int unitIndex = quantityIndex - 1;
        InvoiceDocument.OutpatientInvoiceDetail detail = new InvoiceDocument.OutpatientInvoiceDetail();
        detail.itemName = tokens[0].replaceFirst("^\\*", "").trim();
        detail.costDetails = joinTokens(tokens, 1, unitIndex);
        detail.unit = tokens[unitIndex];
        detail.quantityDisplay = StringUtils.trimToNull(tokens[quantityIndex]);
        detail.quantity = FieldPathAccessor.parseDecimal(detail.quantityDisplay);
        detail.amount = FieldPathAccessor.parseDecimal(tokens[quantityIndex + 1]);
        detail.taxAmount = parseOptionalTaxAmount(tokens[quantityIndex + 2]);
        detail.other = joinTokens(tokens, quantityIndex + 3, tokens.length);

        if (StringUtils.isBlank(detail.itemName)
                || StringUtils.isBlank(detail.costDetails)
                || StringUtils.isBlank(detail.unit)
                || detail.quantity == null
                || detail.amount == null) {
            return null;
        }
        return detail;
    }

    private List<InvoiceDocument.OutpatientInvoiceDetail> parseOutpatientInvoiceDetailPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.OutpatientInvoiceDetail> rows = new ArrayList<>();
        OutpatientInvoiceDetailsRegionConfig regionConfig = resolveOutpatientInvoiceDetailsRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isOutpatientInvoiceDetailsHeader,
                    line -> isOutpatientInvoiceDetailsHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            OutpatientInvoiceDetailColumns columns = resolveOutpatientInvoiceDetailColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.OutpatientInvoiceDetail detail = parseOutpatientInvoiceDetailRow(line, columns);
                if (detail == null) {
                    detail = parseOutpatientInvoiceDetailRow(line.text);
                }
                if (detail != null) {
                    rows.add(detail);
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.ProvinceCustomElement> parseOutpatientProvinceCustomElementPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.ProvinceCustomElement> rows = new ArrayList<>();
        OutpatientProvinceCustomRegionConfig regionConfig = resolveOutpatientProvinceCustomRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isProvinceCustomHeader,
                    line -> isOutpatientProvinceCustomHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            OutpatientProvinceCustomColumns columns = resolveOutpatientProvinceCustomColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.ProvinceCustomElement entry = parseProvinceCustomElementRow(line, columns);
                if (entry == null) {
                    entry = parseProvinceCustomElementRow(line.text);
                }
                if (entry != null) {
                    rows.add(entry);
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.OutpatientOtherDetail> parseOutpatientOtherDetailPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.OutpatientOtherDetail> rows = new ArrayList<>();
        OutpatientOtherDetailsRegionConfig regionConfig = resolveOutpatientOtherDetailsRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isOutpatientOtherDetailsHeader,
                    line -> isOutpatientOtherDetailsHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            OutpatientOtherDetailsColumns columns = resolveOutpatientOtherDetailsColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.OutpatientOtherDetail detail = parseOutpatientOtherDetailRow(line, columns);
                if (detail == null) {
                    detail = parseOutpatientOtherDetailRow(line.text);
                }
                if (detail != null) {
                    rows.add(detail);
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.ProvinceCustomElement> parseInpatientProvinceCustomElementPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.ProvinceCustomElement> rows = new ArrayList<>();
        OutpatientProvinceCustomRegionConfig regionConfig = resolveInpatientProvinceCustomRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isProvinceCustomHeader,
                    line -> isOutpatientProvinceCustomHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            OutpatientProvinceCustomColumns columns = resolveOutpatientProvinceCustomColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.ProvinceCustomElement entry = parseProvinceCustomElementRow(line, columns);
                if (entry == null) {
                    entry = parseProvinceCustomElementRow(line.text);
                }
                if (entry != null) {
                    rows.add(entry);
                }
            }
        }
        return rows;
    }

    private List<InvoiceDocument.HospitalizationOtherDetail> parseInpatientOtherDetailPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.HospitalizationOtherDetail> rows = new ArrayList<>();
        InpatientOtherDetailsRegionConfig regionConfig = resolveInpatientOtherDetailsRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isHospitalizationOtherDetailsHeader,
                    line -> isInpatientOtherDetailsHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched || pageDetection.headerLine == null) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            InpatientOtherDetailsColumns columns = resolveInpatientOtherDetailsColumns(headerLine, regionConfig);
            if (columns == null) {
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionHeader(line.text)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.HospitalizationOtherDetail detail = parseHospitalizationOtherDetailRow(line, columns);
                if (detail == null) {
                    detail = parseHospitalizationOtherDetailRow(line.text);
                }
                if (detail != null) {
                    rows.add(detail);
                }
            }
        }
        return rows;
    }

    private MedicalPageDetection detectMedicalSectionPage(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> pageAnchors,
            Predicate<String> fallbackHeaderPredicate,
            Predicate<String> preferredHeaderPredicate) {
        boolean pageMatched = pageAnchors.isEmpty();
        PdfPageLayoutExtractor.PositionedLine preferredHeaderLine = null;
        PdfPageLayoutExtractor.PositionedLine fallbackHeaderLine = null;
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (!pageMatched && matchesAnyAnchor(line.text, pageAnchors)) {
                pageMatched = true;
            }
            if (preferredHeaderLine == null && preferredHeaderPredicate.test(line.text)) {
                preferredHeaderLine = line;
                continue;
            }
            if (fallbackHeaderLine == null && fallbackHeaderPredicate.test(line.text)) {
                fallbackHeaderLine = line;
            }
        }
        return new MedicalPageDetection(pageMatched,
                preferredHeaderLine != null ? preferredHeaderLine : fallbackHeaderLine);
    }

    private boolean matchesOutpatientInvoiceDetailsPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            OutpatientInvoiceDetailsRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isOutpatientInvoiceDetailsHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private boolean matchesOutpatientProvinceCustomPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            OutpatientProvinceCustomRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isProvinceCustomHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private boolean matchesOutpatientOtherDetailsPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            OutpatientOtherDetailsRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isOutpatientOtherDetailsHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private boolean matchesInpatientInvoiceDetailsPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            InpatientInvoiceDetailsRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isInpatientInvoiceDetailsHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private boolean matchesInpatientOtherDetailsPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            InpatientOtherDetailsRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isHospitalizationOtherDetailsHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private PdfPageLayoutExtractor.PositionedLine findOutpatientInvoiceDetailsHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isOutpatientInvoiceDetailsHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isOutpatientInvoiceDetailsHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private PdfPageLayoutExtractor.PositionedLine findOutpatientProvinceCustomHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isOutpatientProvinceCustomHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isProvinceCustomHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private PdfPageLayoutExtractor.PositionedLine findOutpatientOtherDetailsHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isOutpatientOtherDetailsHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isOutpatientOtherDetailsHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private PdfPageLayoutExtractor.PositionedLine findInpatientInvoiceDetailsHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isInpatientInvoiceDetailsHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isInpatientInvoiceDetailsHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private PdfPageLayoutExtractor.PositionedLine findInpatientOtherDetailsHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isInpatientOtherDetailsHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isHospitalizationOtherDetailsHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private boolean isOutpatientInvoiceDetailsHeaderLine(String line,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isOutpatientInvoiceDetailsHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private boolean isOutpatientProvinceCustomHeaderLine(String line,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isProvinceCustomHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private boolean isOutpatientOtherDetailsHeaderLine(String line,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isOutpatientOtherDetailsHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private boolean isInpatientInvoiceDetailsHeaderLine(String line,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isInpatientInvoiceDetailsHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private boolean isInpatientOtherDetailsHeaderLine(String line,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isHospitalizationOtherDetailsHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private InvoiceDocument.OutpatientInvoiceDetail parseOutpatientInvoiceDetailRow(
            PdfPageLayoutExtractor.PositionedLine line,
            OutpatientInvoiceDetailColumns columns) {
        String itemName = joinPositionedTokens(line.tokens, token -> token.midX() < columns.costDetailsStart, false);
        String costDetails = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.costDetailsStart && token.midX() < columns.unitStart, false);
        String unit = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.unitStart && token.midX() < columns.quantityStart, false);
        String quantityDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.quantityStart && token.midX() < columns.amountStart, true);
        String amountDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.amountStart && token.midX() < columns.taxStart, true);
        String taxAmountDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.taxStart && token.midX() < columns.otherStart, true);
        String other = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.otherStart, false);

        BigDecimal quantity = extractFirstDecimal(quantityDisplay);
        BigDecimal amount = extractFirstDecimal(amountDisplay);
        if (amount == null) {
            amount = FieldPathAccessor.parseDecimal(amountDisplay);
        }
        String normalizedTaxAmountDisplay = compactSegment(taxAmountDisplay);
        BigDecimal taxAmount = parseOptionalTaxAmount(normalizedTaxAmountDisplay);
        if (StringUtils.isBlank(itemName)
                || StringUtils.isBlank(costDetails)
                || StringUtils.isBlank(unit)
                || quantity == null
                || amount == null
                || (taxAmount == null && !isSpecialTaxAmountDisplay(normalizedTaxAmountDisplay))) {
            return null;
        }

        InvoiceDocument.OutpatientInvoiceDetail detail = new InvoiceDocument.OutpatientInvoiceDetail();
        detail.itemName = StringUtils.trimToEmpty(itemName).replaceFirst("^\\*", "").trim();
        detail.costDetails = StringUtils.trimToNull(costDetails);
        detail.unit = StringUtils.trimToNull(unit);
        detail.quantityDisplay = StringUtils.trimToNull(quantityDisplay);
        detail.quantity = quantity;
        detail.amount = amount;
        detail.taxAmount = taxAmount;
        detail.other = StringUtils.trimToNull(other);
        return StringUtils.isNotBlank(detail.itemName) ? detail : null;
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailRow(
            PdfPageLayoutExtractor.PositionedLine line,
            InpatientInvoiceDetailColumns columns,
            int serialNumberStart) {
        List<InvoiceDocument.InpatientInvoiceDetail> details = new ArrayList<>();

        InvoiceDocument.InpatientInvoiceDetail firstDetail = buildInpatientInvoiceDetail(
                joinPositionedTokens(line.tokens, token -> token.midX() < columns.firstAmountStart, false),
                compactSegment(joinPositionedTokens(line.tokens,
                        token -> token.midX() >= columns.firstAmountStart && token.midX() < columns.firstTaxStart,
                        false)),
                compactSegment(joinPositionedTokens(line.tokens,
                        token -> token.midX() >= columns.firstTaxStart && token.midX() < columns.firstRemarkStart,
                        false)),
                joinPositionedTokens(line.tokens,
                        token -> token.midX() >= columns.firstRemarkStart && token.midX() < columns.secondItemStart,
                        false),
                serialNumberStart);
        if (firstDetail == null) {
            return List.of();
        }
        details.add(firstDetail);

        String secondItemName = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.secondItemStart && token.midX() < columns.secondAmountStart, false));
        String secondAmountDisplay = compactSegment(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.secondAmountStart && token.midX() < columns.secondTaxStart, false));
        String secondTaxDisplay = compactSegment(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.secondTaxStart && token.midX() < columns.secondRemarkStart, false));
        String secondRemark = joinPositionedTokens(line.tokens, token -> token.midX() >= columns.secondRemarkStart,
                false);
        if (StringUtils.isAnyBlank(secondItemName, secondAmountDisplay, secondTaxDisplay)) {
            return details;
        }

        InvoiceDocument.InpatientInvoiceDetail secondDetail = buildInpatientInvoiceDetail(secondItemName,
                secondAmountDisplay, secondTaxDisplay, secondRemark, serialNumberStart + 1);
        if (secondDetail != null) {
            details.add(secondDetail);
        }
        return details;
    }

    private InvoiceDocument.ProvinceCustomElement parseProvinceCustomElementRow(
            PdfPageLayoutExtractor.PositionedLine line,
            OutpatientProvinceCustomColumns columns) {
        String serialNumber = compactSegment(joinPositionedTokens(line.tokens,
                token -> token.midX() < columns.nameStart, true));
        if (!isIntegerToken(serialNumber)) {
            return null;
        }

        InvoiceDocument.ProvinceCustomElement entry = new InvoiceDocument.ProvinceCustomElement();
        entry.serialNumber = serialNumber;
        entry.name = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.nameStart && token.midX() < columns.contentStart, false));
        entry.content = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.contentStart, false));
        if (StringUtils.isBlank(entry.name) || StringUtils.isBlank(entry.content)) {
            return null;
        }
        return entry;
    }

    private InvoiceDocument.OutpatientOtherDetail parseOutpatientOtherDetailRow(
            PdfPageLayoutExtractor.PositionedLine line,
            OutpatientOtherDetailsColumns columns) {
        String detailSerialNumber = compactSegment(joinPositionedTokens(line.tokens,
                token -> token.midX() < columns.otherStart, true));
        if (!isIntegerToken(detailSerialNumber)) {
            return null;
        }

        InvoiceDocument.OutpatientOtherDetail detail = new InvoiceDocument.OutpatientOtherDetail();
        detail.detailSerialNumber = detailSerialNumber;
        detail.other = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.otherStart && token.midX() < columns.costDetailsStart, false));
        detail.costDetails = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.costDetailsStart && token.midX() < columns.miisCodeStart, false));
        detail.miisCode = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.miisCodeStart, true));
        return StringUtils.isNotBlank(detail.costDetails) ? detail : null;
    }

    private OutpatientInvoiceDetailColumns resolveOutpatientInvoiceDetailColumns(
            PdfPageLayoutExtractor.PositionedLine headerLine,
            OutpatientInvoiceDetailsRegionConfig regionConfig) {
        Float costDetailsStart = findColumnStart(headerLine, regionConfig.costDetailsKeywords);
        Float unitStart = findColumnStart(headerLine, regionConfig.unitKeywords);
        Float quantityStart = findColumnStart(headerLine, regionConfig.quantityKeywords);
        Float amountStart = findColumnStart(headerLine, regionConfig.amountKeywords);
        Float taxStart = findColumnStart(headerLine, regionConfig.taxKeywords);
        Float otherStart = findColumnStart(headerLine, regionConfig.otherKeywords);
        if (costDetailsStart == null || unitStart == null || quantityStart == null || amountStart == null
                || taxStart == null || otherStart == null) {
            return null;
        }
        if (!(costDetailsStart < unitStart
                && unitStart < quantityStart
                && quantityStart < amountStart
                && amountStart < taxStart
                && taxStart < otherStart)) {
            return null;
        }
        return new OutpatientInvoiceDetailColumns(costDetailsStart, unitStart, quantityStart, amountStart, taxStart,
                otherStart);
    }

    private OutpatientProvinceCustomColumns resolveOutpatientProvinceCustomColumns(
            PdfPageLayoutExtractor.PositionedLine headerLine,
            OutpatientProvinceCustomRegionConfig regionConfig) {
        Float nameStart = findColumnStart(headerLine, regionConfig.nameKeywords);
        Float contentStart = findColumnStart(headerLine, regionConfig.contentKeywords);
        if (nameStart == null || contentStart == null) {
            return null;
        }
        if (!(nameStart < contentStart)) {
            return null;
        }
        return new OutpatientProvinceCustomColumns(nameStart, contentStart);
    }

    private OutpatientOtherDetailsColumns resolveOutpatientOtherDetailsColumns(
            PdfPageLayoutExtractor.PositionedLine headerLine,
            OutpatientOtherDetailsRegionConfig regionConfig) {
        Float otherStart = findColumnStart(headerLine, regionConfig.otherKeywords);
        Float costDetailsStart = findColumnStart(headerLine, regionConfig.costDetailsKeywords);
        Float miisCodeStart = findColumnStart(headerLine, regionConfig.miisCodeKeywords);
        if (otherStart == null || costDetailsStart == null || miisCodeStart == null) {
            return null;
        }
        if (!(otherStart < costDetailsStart && costDetailsStart < miisCodeStart)) {
            return null;
        }
        return new OutpatientOtherDetailsColumns(otherStart, costDetailsStart, miisCodeStart);
    }

    private InpatientInvoiceDetailColumns resolveInpatientInvoiceDetailsColumns(
            PdfPageLayoutExtractor.PositionedLine headerLine,
            InpatientInvoiceDetailsRegionConfig regionConfig) {
        Float firstAmountStart = findNthColumnStart(headerLine, regionConfig.firstAmountKeywords, 1);
        Float firstTaxStart = findNthColumnStart(headerLine, regionConfig.firstTaxKeywords, 1);
        Float firstRemarkStart = findNthColumnStart(headerLine, regionConfig.firstRemarkKeywords, 1);
        Float secondItemStart = findNthColumnStart(headerLine, regionConfig.secondItemNameKeywords, 2);
        Float secondAmountStart = findNthColumnStart(headerLine, regionConfig.secondAmountKeywords, 2);
        Float secondTaxStart = findNthColumnStart(headerLine, regionConfig.secondTaxKeywords, 2);
        Float secondRemarkStart = findNthColumnStart(headerLine, regionConfig.secondRemarkKeywords, 2);
        if (firstAmountStart == null || firstTaxStart == null || firstRemarkStart == null || secondItemStart == null
                || secondAmountStart == null || secondTaxStart == null || secondRemarkStart == null) {
            return null;
        }
        if (!(firstAmountStart < firstTaxStart
                && firstTaxStart < firstRemarkStart
                && firstRemarkStart < secondItemStart
                && secondItemStart < secondAmountStart
                && secondAmountStart < secondTaxStart
                && secondTaxStart < secondRemarkStart)) {
            return null;
        }
        return new InpatientInvoiceDetailColumns(firstAmountStart, firstTaxStart, firstRemarkStart, secondItemStart,
                secondAmountStart, secondTaxStart, secondRemarkStart);
    }

    private OutpatientInvoiceDetailsRegionConfig resolveOutpatientInvoiceDetailsRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, OUTPATIENT_INVOICE_DETAILS_REGION_ID);
        if (region == null) {
            return new OutpatientInvoiceDetailsRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    OUTPATIENT_COST_DETAILS_KEYWORDS,
                    OUTPATIENT_UNIT_KEYWORDS,
                    OUTPATIENT_QUANTITY_KEYWORDS,
                    OUTPATIENT_AMOUNT_KEYWORDS,
                    OUTPATIENT_TAX_KEYWORDS,
                    OUTPATIENT_OTHER_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new OutpatientInvoiceDetailsRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "cost_details", OUTPATIENT_COST_DETAILS_KEYWORDS),
                resolveRegionColumnKeywords(region, "unit", OUTPATIENT_UNIT_KEYWORDS),
                resolveRegionColumnKeywords(region, "quantity", OUTPATIENT_QUANTITY_KEYWORDS),
                resolveRegionColumnKeywords(region, "amount", OUTPATIENT_AMOUNT_KEYWORDS),
                resolveRegionColumnKeywords(region, "tax", OUTPATIENT_TAX_KEYWORDS),
                resolveRegionColumnKeywords(region, "other", OUTPATIENT_OTHER_KEYWORDS));
    }

    private OutpatientProvinceCustomRegionConfig resolveOutpatientProvinceCustomRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, OUTPATIENT_PROVINCE_CUSTOM_REGION_ID);
        if (region == null) {
            return new OutpatientProvinceCustomRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    OUTPATIENT_PROVINCE_CUSTOM_NAME_KEYWORDS,
                    OUTPATIENT_PROVINCE_CUSTOM_CONTENT_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new OutpatientProvinceCustomRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "name", OUTPATIENT_PROVINCE_CUSTOM_NAME_KEYWORDS),
                resolveRegionColumnKeywords(region, "content", OUTPATIENT_PROVINCE_CUSTOM_CONTENT_KEYWORDS));
    }

    private InpatientInvoiceDetailsRegionConfig resolveInpatientInvoiceDetailsRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, INPATIENT_INVOICE_DETAILS_REGION_ID);
        if (region == null) {
            return new InpatientInvoiceDetailsRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    INPATIENT_INVOICE_DETAILS_ITEM_NAME_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_AMOUNT_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_TAX_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_REMARK_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_AMOUNT_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_TAX_KEYWORDS,
                    INPATIENT_INVOICE_DETAILS_REMARK_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new InpatientInvoiceDetailsRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "second_item_name", INPATIENT_INVOICE_DETAILS_ITEM_NAME_KEYWORDS),
                resolveRegionColumnKeywords(region, "first_amount", INPATIENT_INVOICE_DETAILS_AMOUNT_KEYWORDS),
                resolveRegionColumnKeywords(region, "first_tax", INPATIENT_INVOICE_DETAILS_TAX_KEYWORDS),
                resolveRegionColumnKeywords(region, "first_remark", INPATIENT_INVOICE_DETAILS_REMARK_KEYWORDS),
                resolveRegionColumnKeywords(region, "second_amount", INPATIENT_INVOICE_DETAILS_AMOUNT_KEYWORDS),
                resolveRegionColumnKeywords(region, "second_tax", INPATIENT_INVOICE_DETAILS_TAX_KEYWORDS),
                resolveRegionColumnKeywords(region, "second_remark", INPATIENT_INVOICE_DETAILS_REMARK_KEYWORDS));
    }

    private OutpatientProvinceCustomRegionConfig resolveInpatientProvinceCustomRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, INPATIENT_PROVINCE_CUSTOM_REGION_ID);
        if (region == null) {
            return new OutpatientProvinceCustomRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    OUTPATIENT_PROVINCE_CUSTOM_NAME_KEYWORDS,
                    OUTPATIENT_PROVINCE_CUSTOM_CONTENT_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new OutpatientProvinceCustomRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "name", OUTPATIENT_PROVINCE_CUSTOM_NAME_KEYWORDS),
                resolveRegionColumnKeywords(region, "content", OUTPATIENT_PROVINCE_CUSTOM_CONTENT_KEYWORDS));
    }

    private OutpatientOtherDetailsRegionConfig resolveOutpatientOtherDetailsRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, OUTPATIENT_OTHER_DETAILS_REGION_ID);
        if (region == null) {
            return new OutpatientOtherDetailsRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    OUTPATIENT_OTHER_KEYWORDS,
                    OUTPATIENT_OTHER_DETAILS_COST_DETAILS_KEYWORDS,
                    OUTPATIENT_OTHER_DETAILS_MIIS_CODE_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new OutpatientOtherDetailsRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "other", OUTPATIENT_OTHER_KEYWORDS),
                resolveRegionColumnKeywords(region, "cost_details", OUTPATIENT_OTHER_DETAILS_COST_DETAILS_KEYWORDS),
                resolveRegionColumnKeywords(region, "miis_code", OUTPATIENT_OTHER_DETAILS_MIIS_CODE_KEYWORDS));
    }

    private InpatientOtherDetailsColumns resolveInpatientOtherDetailsColumns(
            PdfPageLayoutExtractor.PositionedLine headerLine,
            InpatientOtherDetailsRegionConfig regionConfig) {
        Float remarkStart = findColumnStart(headerLine, regionConfig.remarkKeywords);
        if (remarkStart == null) {
            return null;
        }
        return new InpatientOtherDetailsColumns(remarkStart);
    }

    private InpatientOtherDetailsRegionConfig resolveInpatientOtherDetailsRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, INPATIENT_OTHER_DETAILS_REGION_ID);
        if (region == null) {
            return new InpatientOtherDetailsRegionConfig(
                    List.of(),
                    List.of(),
                    List.of(),
                    INPATIENT_OTHER_DETAILS_REMARK_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new InpatientOtherDetailsRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "remark", INPATIENT_OTHER_DETAILS_REMARK_KEYWORDS));
    }

    private void mergeOutpatientInvoiceDetails(List<InvoiceDocument.OutpatientInvoiceDetail> target,
            List<InvoiceDocument.OutpatientInvoiceDetail> candidates) {
        Map<String, InvoiceDocument.OutpatientInvoiceDetail> detailByKey = new LinkedHashMap<>();
        target.forEach(detail -> detailByKey.put(outpatientInvoiceDetailKey(detail), detail));
        for (InvoiceDocument.OutpatientInvoiceDetail candidate : candidates) {
            String key = outpatientInvoiceDetailKey(candidate);
            InvoiceDocument.OutpatientInvoiceDetail existing = detailByKey.get(key);
            if (existing == null) {
                target.add(candidate);
                detailByKey.put(key, candidate);
                continue;
            }
            mergeOutpatientInvoiceDetail(existing, candidate);
        }
    }

    private void mergeInpatientInvoiceDetails(List<InvoiceDocument.InpatientInvoiceDetail> target,
            List<InvoiceDocument.InpatientInvoiceDetail> candidates) {
        Set<String> seenKeys = new LinkedHashSet<>();
        target.stream()
                .map(this::inpatientInvoiceDetailKey)
                .forEach(seenKeys::add);
        for (InvoiceDocument.InpatientInvoiceDetail candidate : candidates) {
            String key = inpatientInvoiceDetailKey(candidate);
            if (seenKeys.add(key)) {
                target.add(candidate);
            }
        }
    }

    private void mergeProvinceCustomElements(List<InvoiceDocument.ProvinceCustomElement> target,
            List<InvoiceDocument.ProvinceCustomElement> candidates) {
        Set<String> seenKeys = new LinkedHashSet<>();
        target.stream()
                .map(this::provinceCustomElementKey)
                .forEach(seenKeys::add);
        for (InvoiceDocument.ProvinceCustomElement candidate : candidates) {
            String key = provinceCustomElementKey(candidate);
            if (seenKeys.add(key)) {
                target.add(candidate);
            }
        }
    }

    private void mergeOutpatientOtherDetails(List<InvoiceDocument.OutpatientOtherDetail> target,
            List<InvoiceDocument.OutpatientOtherDetail> candidates) {
        Set<String> seenKeys = new LinkedHashSet<>();
        target.stream()
                .map(this::outpatientOtherDetailKey)
                .forEach(seenKeys::add);
        for (InvoiceDocument.OutpatientOtherDetail candidate : candidates) {
            String key = outpatientOtherDetailKey(candidate);
            if (seenKeys.add(key)) {
                target.add(candidate);
            }
        }
    }

    private void mergeHospitalizationOtherDetails(List<InvoiceDocument.HospitalizationOtherDetail> target,
            List<InvoiceDocument.HospitalizationOtherDetail> candidates) {
        Set<String> seenKeys = new LinkedHashSet<>();
        target.stream()
                .map(this::hospitalizationOtherDetailKey)
                .forEach(seenKeys::add);
        for (InvoiceDocument.HospitalizationOtherDetail candidate : candidates) {
            String key = hospitalizationOtherDetailKey(candidate);
            if (seenKeys.add(key)) {
                target.add(candidate);
            }
        }
    }

    private String outpatientInvoiceDetailKey(InvoiceDocument.OutpatientInvoiceDetail detail) {
        return String.join("|",
                StringUtils.defaultString(detail.itemName),
                StringUtils.defaultString(detail.costDetails),
                StringUtils.defaultString(detail.unit),
                decimalKey(detail.quantity),
                decimalKey(detail.amount),
                decimalKey(detail.taxAmount),
                StringUtils.defaultString(detail.other));
    }

    private String inpatientInvoiceDetailKey(InvoiceDocument.InpatientInvoiceDetail detail) {
        return String.join("|",
                StringUtils.defaultString(detail.serialNumber),
                StringUtils.defaultString(detail.itemName),
                decimalKey(detail.amount),
                decimalKey(detail.taxAmount),
                StringUtils.defaultString(detail.remark));
    }

    private String provinceCustomElementKey(InvoiceDocument.ProvinceCustomElement detail) {
        return String.join("|",
                StringUtils.defaultString(detail.serialNumber),
                StringUtils.defaultString(detail.name),
                StringUtils.defaultString(detail.content));
    }

    private String outpatientOtherDetailKey(InvoiceDocument.OutpatientOtherDetail detail) {
        return String.join("|",
                StringUtils.defaultString(detail.detailSerialNumber),
                StringUtils.defaultString(detail.other),
                StringUtils.defaultString(detail.costDetails),
                StringUtils.defaultString(detail.miisCode));
    }

    private String hospitalizationOtherDetailKey(InvoiceDocument.HospitalizationOtherDetail detail) {
        return String.join("|",
                StringUtils.defaultString(detail.serialNumber),
                StringUtils.defaultString(detail.remark));
    }

    private List<InvoiceDocument.InpatientInvoiceDetail> parseInpatientInvoiceDetailRow(String line, int serialNumberStart) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return List.of();
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 4) {
            return List.of();
        }

        int secondDetailStart = findSecondInpatientInvoiceDetailStart(tokens);
        InvoiceDocument.InpatientInvoiceDetail firstDetail = buildInpatientInvoiceDetail(tokens[0], tokens[1], tokens[2],
                joinTokens(tokens, 3, secondDetailStart >= 0 ? secondDetailStart : tokens.length), serialNumberStart);
        if (firstDetail == null) {
            return List.of();
        }

        List<InvoiceDocument.InpatientInvoiceDetail> details = new ArrayList<>();
        details.add(firstDetail);

        if (secondDetailStart >= 0) {
            InvoiceDocument.InpatientInvoiceDetail secondDetail = buildInpatientInvoiceDetail(tokens[secondDetailStart],
                    tokens[secondDetailStart + 1], tokens[secondDetailStart + 2],
                    joinTokens(tokens, secondDetailStart + 3, tokens.length), serialNumberStart + 1);
            if (secondDetail == null) {
                return List.of();
            }
            details.add(secondDetail);
        }

        return details;
    }

    private InvoiceDocument.OutpatientOtherDetail parseOutpatientOtherDetailRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 3 || !isIntegerToken(tokens[0])) {
            return null;
        }

        InvoiceDocument.OutpatientOtherDetail detail = new InvoiceDocument.OutpatientOtherDetail();
        detail.detailSerialNumber = tokens[0];
        if (tokens.length == 3) {
            detail.costDetails = tokens[1];
            detail.miisCode = tokens[2];
        } else {
            detail.other = joinTokens(tokens, 1, tokens.length - 2);
            detail.costDetails = tokens[tokens.length - 2];
            detail.miisCode = tokens[tokens.length - 1];
        }
        return StringUtils.isNotBlank(detail.costDetails) ? detail : null;
    }

    private InvoiceDocument.HospitalizationOtherDetail parseHospitalizationOtherDetailRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 2 || !isIntegerToken(tokens[0])) {
            return null;
        }

        InvoiceDocument.HospitalizationOtherDetail detail = new InvoiceDocument.HospitalizationOtherDetail();
        detail.serialNumber = tokens[0];
        detail.remark = joinTokens(tokens, 1, tokens.length);
        return StringUtils.isNotBlank(detail.remark) ? detail : null;
    }

    private InvoiceDocument.HospitalizationOtherDetail parseHospitalizationOtherDetailRow(
            PdfPageLayoutExtractor.PositionedLine line,
            InpatientOtherDetailsColumns columns) {
        String serialNumber = compactSegment(joinPositionedTokens(line.tokens,
                token -> token.midX() < columns.remarkStart, true));
        if (!isIntegerToken(serialNumber)) {
            return null;
        }

        InvoiceDocument.HospitalizationOtherDetail detail = new InvoiceDocument.HospitalizationOtherDetail();
        detail.serialNumber = serialNumber;
        detail.remark = StringUtils.trimToNull(joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.remarkStart, false));
        return StringUtils.isNotBlank(detail.remark) ? detail : null;
    }

    private InvoiceDocument.MedicalFeeDetail parseMedicalFeeDetailRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 9 || !isIntegerToken(tokens[0]) || !isIntegerToken(tokens[1])) {
            return null;
        }

        int taxRateIndex = findTaxRateDisplayIndex(tokens);
        if (taxRateIndex < 6 || taxRateIndex + 1 >= tokens.length) {
            return null;
        }

        int unitIndex = taxRateIndex - 4;
        if (unitIndex < 2) {
            return null;
        }

        InvoiceDocument.MedicalFeeDetail detail = new InvoiceDocument.MedicalFeeDetail();
        detail.hospitalizationChargesDetailedSerialNumber = tokens[0];
        detail.hospitalInvoiceDetailsSerialNumber = tokens[1];
        detail.costDetails = joinTokens(tokens, 2, unitIndex);
        detail.meaUnits = tokens[unitIndex];
        detail.quantityDisplay = StringUtils.trimToNull(tokens[taxRateIndex - 3]);
        detail.quantityValueDisplay = detail.quantityDisplay;
        detail.quantity = FieldPathAccessor.parseDecimal(detail.quantityValueDisplay);
        detail.amount = FieldPathAccessor.parseDecimal(tokens[taxRateIndex - 2]);
        detail.comTaxAm = parseOptionalTaxAmount(tokens[taxRateIndex - 1]);
        detail.taxRateDisplay = tokens[taxRateIndex];
        detail.taxRate = parseTaxRate(tokens[taxRateIndex]);
        detail.miisCode = tokens[taxRateIndex + 1];
        detail.remark = joinTokens(tokens, taxRateIndex + 2, tokens.length);

        if (StringUtils.isBlank(detail.costDetails) || detail.quantity == null || detail.amount == null) {
            return null;
        }
        return detail;
    }

    private InvoiceDocument.MedicalFeeDetail parseMedicalFeeListPageRow(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 4) {
            return null;
        }

        int amountIndex = findMedicalFeeListAmountIndex(tokens);
        if (amountIndex < 2) {
            return null;
        }

        QuantityAndUnit quantityAndUnit = parseQuantityAndUnit(tokens, amountIndex);
        int costDetailsEnd = quantityAndUnit.segmentStartIndex > 0 ? quantityAndUnit.segmentStartIndex : amountIndex;
        String costDetails = joinTokens(tokens, 0, costDetailsEnd);
        if (StringUtils.isBlank(costDetails)) {
            return null;
        }

        InvoiceDocument.MedicalFeeDetail detail = new InvoiceDocument.MedicalFeeDetail();
        detail.costDetails = costDetails;
        detail.quantityDisplay = quantityAndUnit.display;
        detail.quantityValueDisplay = quantityAndUnit.quantityValueDisplay;
        detail.quantity = quantityAndUnit.quantity;
        detail.meaUnits = quantityAndUnit.unit;
        detail.amount = FieldPathAccessor.parseDecimal(tokens[amountIndex]);
        detail.comTaxAm = parseOptionalTaxAmount(tokens[amountIndex + 1]);
        detail.remark = joinTokens(tokens, amountIndex + 2, tokens.length);

        if (detail.amount == null || (detail.comTaxAm == null && !isSpecialTaxAmountDisplay(tokens[amountIndex + 1]))) {
            return null;
        }
        return detail;
    }

    private List<InvoiceDocument.MedicalFeeDetail> parseMedicalFeeListPages(
            List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.MedicalFeeDetail> rows = new ArrayList<>();
        MedicalFeeListRegionConfig regionConfig = resolveMedicalFeeListRegionConfig(profile);
        for (PdfPageLayoutExtractor.PageSnapshot pageSnapshot : pageSnapshots) {
            MedicalPageDetection pageDetection = detectMedicalSectionPage(
                    pageSnapshot,
                    regionConfig.pageAnchors,
                    this::isMedicalFeeListPageHeader,
                    line -> isMedicalFeeListHeaderLine(line, regionConfig.headerAnchors));
            if (!pageDetection.pageMatched) {
                continue;
            }

            PdfPageLayoutExtractor.PositionedLine headerLine = pageDetection.headerLine;
            if (headerLine == null) {
                rows.addAll(parseMedicalFeeListPageByText(pageSnapshot, regionConfig.headerAnchors,
                        regionConfig.footerAnchors));
                continue;
            }

            MedicalFeeListColumns columns = resolveMedicalFeeListColumns(headerLine, regionConfig);
            if (columns == null) {
                rows.addAll(parseMedicalFeeListPageByText(pageSnapshot, regionConfig.headerAnchors,
                        regionConfig.footerAnchors));
                continue;
            }

            boolean afterHeader = false;
            for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(line.text, regionConfig.footerAnchors)
                        || isMedicalStructuredSectionTerminator(line.text)) {
                    break;
                }
                InvoiceDocument.MedicalFeeDetail detail = parseMedicalFeeListPageRow(line, columns);
                if (detail == null) {
                    detail = parseMedicalFeeListPageRow(line.text);
                }
                if (detail != null) {
                    rows.add(detail);
                }
            }
        }
        return rows;
    }

    private boolean matchesMedicalFeeListPage(PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            MedicalFeeListRegionConfig regionConfig) {
        if (regionConfig.pageAnchors.isEmpty()) {
            return pageSnapshot.lines.stream().anyMatch(line -> isMedicalFeeListPageHeader(line.text));
        }
        return pageSnapshot.lines.stream().anyMatch(line -> matchesAnyAnchor(line.text, regionConfig.pageAnchors));
    }

    private List<InvoiceDocument.MedicalFeeDetail> parseMedicalFeeListPageByText(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors,
            List<SpecAssetModels.AnchorDefinition> footerAnchors) {
        List<InvoiceDocument.MedicalFeeDetail> rows = new ArrayList<>();
        boolean sectionStarted = false;
        for (String line : pageTextLines(pageSnapshot)) {
            if (!sectionStarted) {
                if (isMedicalFeeListHeaderLine(line, headerAnchors)) {
                    sectionStarted = true;
                }
                continue;
            }
            if (matchesAnyAnchor(line, footerAnchors) || isMedicalStructuredSectionTerminator(line)) {
                break;
            }
            InvoiceDocument.MedicalFeeDetail detail = parseMedicalFeeListPageRow(line);
            if (detail != null) {
                rows.add(detail);
                continue;
            }
            if (looksLikeLabeledField(line)) {
                break;
            }
        }
        return rows;
    }

    private PdfPageLayoutExtractor.PositionedLine findMedicalFeeListHeaderLine(
            PdfPageLayoutExtractor.PageSnapshot pageSnapshot,
            List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isMedicalFeeListHeaderLine(line.text, headerAnchors)) {
                return line;
            }
        }
        for (PdfPageLayoutExtractor.PositionedLine line : pageSnapshot.lines) {
            if (isMedicalFeeListPageHeader(line.text)) {
                return line;
            }
        }
        return null;
    }

    private boolean isMedicalFeeListHeaderLine(String line, List<SpecAssetModels.AnchorDefinition> headerAnchors) {
        if (!isMedicalFeeListPageHeader(line)) {
            return false;
        }
        return headerAnchors.isEmpty() || matchesAnyAnchor(line, headerAnchors);
    }

    private InvoiceDocument.MedicalFeeDetail parseMedicalFeeListPageRow(PdfPageLayoutExtractor.PositionedLine line,
            MedicalFeeListColumns columns) {
        String costDetails = joinPositionedTokens(line.tokens,
                token -> token.midX() < columns.quantityStart, false);
        if (StringUtils.isBlank(costDetails)) {
            return null;
        }

        String quantityDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.quantityStart && token.midX() < columns.amountStart, false);
        String amountDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.amountStart && token.midX() < columns.taxStart, true);
        String taxAmountDisplay = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.taxStart && token.midX() < columns.remarkStart, true);
        String remark = joinPositionedTokens(line.tokens,
                token -> token.midX() >= columns.remarkStart, false);

        BigDecimal amount = extractFirstDecimal(amountDisplay);
        if (amount == null) {
            amount = FieldPathAccessor.parseDecimal(amountDisplay);
        }
        String normalizedTaxAmountDisplay = compactSegment(taxAmountDisplay);
        BigDecimal taxAmount = parseOptionalTaxAmount(normalizedTaxAmountDisplay);
        if (amount == null
                || (taxAmount == null && !isSpecialTaxAmountDisplay(normalizedTaxAmountDisplay))) {
            return null;
        }

        QuantityAndUnit quantityAndUnit = parseQuantityAndUnitDisplay(quantityDisplay);
        InvoiceDocument.MedicalFeeDetail detail = new InvoiceDocument.MedicalFeeDetail();
        detail.costDetails = StringUtils.trimToEmpty(costDetails).replaceFirst("^\\*", "").trim();
        detail.quantityDisplay = quantityAndUnit.display;
        detail.quantityValueDisplay = quantityAndUnit.quantityValueDisplay;
        detail.quantity = quantityAndUnit.quantity;
        detail.meaUnits = quantityAndUnit.unit;
        detail.amount = amount;
        detail.comTaxAm = taxAmount;
        detail.remark = StringUtils.trimToNull(remark);
        return StringUtils.isNotBlank(detail.costDetails) ? detail : null;
    }

    private MedicalFeeListColumns resolveMedicalFeeListColumns(PdfPageLayoutExtractor.PositionedLine headerLine) {
        Float quantityStart = findColumnStart(headerLine, token -> containsAny(token.text, List.of("数量", "单位")));
        Float amountStart = findColumnStart(headerLine, token -> StringUtils.contains(token.text, "金额"));
        Float taxStart = findColumnStart(headerLine, token -> StringUtils.contains(token.text, "税额"));
        Float remarkStart = findColumnStart(headerLine, token -> StringUtils.contains(token.text, "备注"));
        if (quantityStart == null || amountStart == null || taxStart == null || remarkStart == null) {
            return null;
        }
        if (!(quantityStart < amountStart && amountStart < taxStart && taxStart < remarkStart)) {
            return null;
        }
        return new MedicalFeeListColumns(quantityStart, amountStart, taxStart, remarkStart);
    }

    private MedicalFeeListColumns resolveMedicalFeeListColumns(PdfPageLayoutExtractor.PositionedLine headerLine,
            MedicalFeeListRegionConfig regionConfig) {
        Float quantityStart = findColumnStart(headerLine, regionConfig.quantityKeywords);
        Float amountStart = findColumnStart(headerLine, regionConfig.amountKeywords);
        Float taxStart = findColumnStart(headerLine, regionConfig.taxKeywords);
        Float remarkStart = findColumnStart(headerLine, regionConfig.remarkKeywords);
        if (quantityStart == null || amountStart == null || taxStart == null || remarkStart == null) {
            return null;
        }
        if (!(quantityStart < amountStart && amountStart < taxStart && taxStart < remarkStart)) {
            return null;
        }
        return new MedicalFeeListColumns(quantityStart, amountStart, taxStart, remarkStart);
    }

    private Float findColumnStart(PdfPageLayoutExtractor.PositionedLine line, List<String> keywords) {
        return line.tokens.stream()
                .filter(token -> matchesAnyKeyword(token.text, keywords))
                .map(token -> token.x)
                .min(Float::compare)
                .orElse(null);
    }

    private Float findNthColumnStart(PdfPageLayoutExtractor.PositionedLine line, List<String> keywords, int ordinal) {
        if (ordinal <= 0) {
            return null;
        }
        return line.tokens.stream()
                .filter(token -> matchesAnyKeyword(token.text, keywords))
                .sorted(Comparator.comparing(token -> token.x))
                .skip(ordinal - 1L)
                .map(token -> token.x)
                .findFirst()
                .orElse(null);
    }

    private boolean matchesAnyKeyword(String text, List<String> keywords) {
        String compactText = compactSegment(text);
        return keywords.stream().anyMatch(keyword -> compactText.contains(compactSegment(keyword)));
    }

    private Float findColumnStart(PdfPageLayoutExtractor.PositionedLine line,
            Predicate<PdfPageLayoutExtractor.PositionedToken> matcher) {
        return line.tokens.stream()
                .filter(matcher)
                .map(token -> token.x)
                .min(Float::compare)
                .orElse(null);
    }

    private MedicalFeeListRegionConfig resolveMedicalFeeListRegionConfig(
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        SpecAssetModels.RegionDefinition region = findRegion(profile, MEDICAL_FEE_LIST_REGION_ID);
        if (region == null) {
            return new MedicalFeeListRegionConfig(
                    findAnchors(profile, "medical_fee_list", "header"),
                    findAnchors(profile, "medical_fee_list", "header"),
                    findAnchors(profile, "medical_fee_list", "footer"),
                    MEDICAL_FEE_LIST_QUANTITY_KEYWORDS,
                    MEDICAL_FEE_LIST_AMOUNT_KEYWORDS,
                    MEDICAL_FEE_LIST_TAX_KEYWORDS,
                    MEDICAL_FEE_LIST_REMARK_KEYWORDS);
        }

        List<SpecAssetModels.AnchorDefinition> pageAnchors = findAnchorsByIds(profile, region.pageAnchorIds);
        List<SpecAssetModels.AnchorDefinition> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : findAnchorsByIds(profile, region.startAnchorIds);
        return new MedicalFeeListRegionConfig(
                pageAnchors,
                headerAnchors,
                findAnchorsByIds(profile, region.endAnchorIds),
                resolveRegionColumnKeywords(region, "quantity", MEDICAL_FEE_LIST_QUANTITY_KEYWORDS),
                resolveRegionColumnKeywords(region, "amount", MEDICAL_FEE_LIST_AMOUNT_KEYWORDS),
                resolveRegionColumnKeywords(region, "tax", MEDICAL_FEE_LIST_TAX_KEYWORDS),
                resolveRegionColumnKeywords(region, "remark", MEDICAL_FEE_LIST_REMARK_KEYWORDS));
    }

    private SpecAssetModels.RegionDefinition findRegion(SpecAssetModels.PdfLayoutProfileDefinition profile, String regionId) {
        return profile.regions.stream()
                .filter(region -> StringUtils.equals(regionId, region.id))
                .findFirst()
                .orElse(null);
    }

    private List<String> resolveRegionColumnKeywords(SpecAssetModels.RegionDefinition region, String columnId,
            List<String> defaultKeywords) {
        SpecAssetModels.RegionColumnDefinition column = region.columns.stream()
                .filter(candidate -> StringUtils.equals(columnId, candidate.id))
                .findFirst()
                .orElse(null);
        if (column == null || column.keywords.isEmpty()) {
            return defaultKeywords;
        }
        return column.keywords;
    }

    private List<SpecAssetModels.AnchorDefinition> findAnchorsByIds(SpecAssetModels.PdfLayoutProfileDefinition profile,
            List<String> anchorIds) {
        return profile.anchors.stream()
                .filter(anchor -> anchorIds.contains(anchor.id))
                .toList();
    }

    private List<SpecAssetModels.AnchorDefinition> findAnchors(SpecAssetModels.PdfLayoutProfileDefinition profile,
            String section, String role) {
        return profile.anchors.stream()
                .filter(anchor -> StringUtils.equals(section, getAnchorAttribute(anchor, "section")))
                .filter(anchor -> StringUtils.equals(role, getAnchorAttribute(anchor, "role")))
                .toList();
    }

    private String getAnchorAttribute(SpecAssetModels.AnchorDefinition anchor, String key) {
        Object value = anchor.attributes.get(key);
        return value instanceof String ? (String) value : null;
    }

    private boolean matchesAnyAnchor(String line, List<SpecAssetModels.AnchorDefinition> anchors) {
        if (anchors.isEmpty()) {
            return false;
        }
        return anchors.stream().anyMatch(anchor -> matchesAnchor(line, anchor));
    }

    private boolean matchesAnchor(String line, SpecAssetModels.AnchorDefinition anchor) {
        String normalizedLine = collapseSpaces(line);
        String normalizedAnchorText = collapseSpaces(anchor.text);
        String compactLine = compactSegment(normalizedLine);
        String compactAnchorText = compactSegment(normalizedAnchorText);
        if ("text-prefix".equals(anchor.type) || "prefix".equals(anchor.type)) {
            return normalizedLine.startsWith(normalizedAnchorText) || compactLine.startsWith(compactAnchorText);
        }
        if ("text-equals".equals(anchor.type) || "equals".equals(anchor.type)) {
            return normalizedLine.equals(normalizedAnchorText) || compactLine.equals(compactAnchorText);
        }
        return normalizedLine.contains(normalizedAnchorText) || compactLine.contains(compactAnchorText);
    }

    private String joinPositionedTokens(List<PdfPageLayoutExtractor.PositionedToken> tokens,
            Predicate<PdfPageLayoutExtractor.PositionedToken> matcher,
            boolean compact) {
        String joined = tokens.stream()
                .filter(matcher)
                .map(token -> token.text)
                .reduce((left, right) -> compact ? left + right : left + " " + right)
                .orElse("");
        return compact ? compactSegment(joined) : collapseSpaces(joined);
    }

    private String compactSegment(String value) {
        return TextNormalizationSupport.removeWhitespace(value);
    }

    private QuantityAndUnit parseQuantityAndUnitDisplay(String display) {
        QuantityAndUnit quantityAndUnit = new QuantityAndUnit();
        quantityAndUnit.display = StringUtils.trimToNull(collapseSpaces(display));
        quantityAndUnit.quantityValueDisplay = extractFirstDecimalToken(quantityAndUnit.display);
        quantityAndUnit.quantity = extractFirstDecimal(quantityAndUnit.display);
        quantityAndUnit.unit = normalizeQuantityUnit(quantityAndUnit.display, quantityAndUnit.quantity);
        return quantityAndUnit;
    }

    private void mergeMedicalFeeDetails(List<InvoiceDocument.MedicalFeeDetail> target,
            List<InvoiceDocument.MedicalFeeDetail> candidates) {
        Map<String, InvoiceDocument.MedicalFeeDetail> detailByKey = new LinkedHashMap<>();
        target.forEach(detail -> detailByKey.put(medicalFeeDetailKey(detail), detail));
        for (InvoiceDocument.MedicalFeeDetail candidate : candidates) {
            String key = medicalFeeDetailKey(candidate);
            InvoiceDocument.MedicalFeeDetail existing = detailByKey.get(key);
            if (existing == null) {
                target.add(candidate);
                detailByKey.put(key, candidate);
                continue;
            }
            mergeMedicalFeeDetail(existing, candidate);
        }
    }

    private void mergeOutpatientInvoiceDetail(InvoiceDocument.OutpatientInvoiceDetail target,
            InvoiceDocument.OutpatientInvoiceDetail candidate) {
        if (StringUtils.isBlank(target.quantityDisplay)) {
            target.quantityDisplay = StringUtils.trimToNull(candidate.quantityDisplay);
        }
    }

    private void mergeMedicalFeeDetail(InvoiceDocument.MedicalFeeDetail target,
            InvoiceDocument.MedicalFeeDetail candidate) {
        if (StringUtils.isBlank(target.quantityDisplay)) {
            target.quantityDisplay = StringUtils.trimToNull(candidate.quantityDisplay);
        }
        if (StringUtils.isBlank(target.quantityValueDisplay)) {
            target.quantityValueDisplay = StringUtils.trimToNull(candidate.quantityValueDisplay);
        }
    }

    private String medicalFeeDetailKey(InvoiceDocument.MedicalFeeDetail detail) {
        return String.join("|",
                StringUtils.defaultString(detail.hospitalizationChargesDetailedSerialNumber),
                StringUtils.defaultString(detail.hospitalInvoiceDetailsSerialNumber),
                StringUtils.defaultString(detail.costDetails),
                StringUtils.defaultString(detail.meaUnits),
                decimalKey(detail.quantity),
                decimalKey(detail.amount),
                decimalKey(detail.comTaxAm),
                StringUtils.defaultString(detail.taxRateDisplay),
                StringUtils.defaultString(detail.miisCode),
                StringUtils.defaultString(detail.remark));
    }

    private String decimalKey(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private int findTaxRateDisplayIndex(String[] tokens) {
        for (int index = tokens.length - 1; index >= 0; index--) {
            if (isTaxRateDisplayToken(tokens[index])) {
                return index;
            }
        }
        return -1;
    }

    private int findOutpatientInvoiceDetailQuantityIndex(String[] tokens) {
        for (int index = 3; index + 2 < tokens.length; index++) {
            if (isDecimalToken(tokens[index - 1])) {
                continue;
            }
            if (!isDecimalToken(tokens[index]) || !isDecimalToken(tokens[index + 1])) {
                continue;
            }
            String taxAmountToken = tokens[index + 2];
            if (parseOptionalTaxAmount(taxAmountToken) == null && !isSpecialTaxAmountDisplay(taxAmountToken)) {
                continue;
            }
            return index;
        }
        return -1;
    }

    private int findSecondInpatientInvoiceDetailStart(String[] tokens) {
        for (int index = 4; index + 2 < tokens.length; index++) {
            if (isDecimalToken(tokens[index])) {
                continue;
            }
            if (!isDecimalToken(tokens[index + 1])) {
                continue;
            }
            String taxAmountToken = tokens[index + 2];
            if (parseOptionalTaxAmount(taxAmountToken) == null && !isSpecialTaxAmountDisplay(taxAmountToken)) {
                continue;
            }
            return index;
        }
        return -1;
    }

    private int findMedicalFeeListAmountIndex(String[] tokens) {
        for (int index = tokens.length - 2; index >= 1; index--) {
            if (!isDecimalToken(tokens[index])) {
                continue;
            }
            String taxAmountToken = tokens[index + 1];
            if (parseOptionalTaxAmount(taxAmountToken) == null && !isSpecialTaxAmountDisplay(taxAmountToken)) {
                continue;
            }
            return index;
        }
        return -1;
    }

    private QuantityAndUnit parseQuantityAndUnit(String[] tokens, int amountIndex) {
        QuantityAndUnit quantityAndUnit = new QuantityAndUnit();
        int segmentStart = amountIndex - 1;
        if (segmentStart <= 0) {
            quantityAndUnit.segmentStartIndex = amountIndex;
            return quantityAndUnit;
        }

        if (!containsDigit(tokens[segmentStart]) && segmentStart - 1 >= 1 && containsDigit(tokens[segmentStart - 1])) {
            segmentStart--;
        }

        quantityAndUnit.segmentStartIndex = segmentStart;
        quantityAndUnit.display = StringUtils.trimToNull(joinTokens(tokens, segmentStart, amountIndex));
        quantityAndUnit.quantityValueDisplay = extractFirstDecimalToken(quantityAndUnit.display);
        quantityAndUnit.quantity = extractFirstDecimal(quantityAndUnit.display);
        quantityAndUnit.unit = normalizeQuantityUnit(quantityAndUnit.display, quantityAndUnit.quantity);
        return quantityAndUnit;
    }

    private String extractFirstDecimalToken(String value) {
        Matcher matcher = DECIMAL_TOKEN_PATTERN.matcher(StringUtils.defaultString(value));
        if (!matcher.find()) {
            return null;
        }
        return matcher.group();
    }

    private BigDecimal extractFirstDecimal(String value) {
        String firstDecimalToken = extractFirstDecimalToken(value);
        if (firstDecimalToken == null) {
            return null;
        }
        return FieldPathAccessor.parseDecimal(firstDecimalToken);
    }

    private String normalizeQuantityUnit(String display, BigDecimal quantity) {
        String normalized = StringUtils.trimToEmpty(display);
        if (quantity != null) {
            normalized = normalized.replaceFirst("-?\\d+(?:\\.\\d+)?", "");
        }
        normalized = normalized.replace("/", "")
                .replace("／", "")
                .trim();
        return StringUtils.trimToNull(normalized);
    }

    private InvoiceDocument.InpatientInvoiceDetail buildInpatientInvoiceDetail(String itemNameToken, String amountToken,
            String taxAmountToken, String remark, int serialNumber) {
        BigDecimal amount = FieldPathAccessor.parseDecimal(amountToken);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountToken);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountToken))) {
            return null;
        }

        InvoiceDocument.InpatientInvoiceDetail detail = new InvoiceDocument.InpatientInvoiceDetail();
        detail.serialNumber = String.valueOf(serialNumber);
        detail.itemName = StringUtils.trimToEmpty(itemNameToken).replaceFirst("^\\*", "").trim();
        detail.amount = amount;
        detail.taxAmount = taxAmount;
        detail.remark = StringUtils.trimToNull(remark);

        return StringUtils.isNotBlank(detail.itemName) ? detail : null;
    }

    private boolean isTaxRateDisplayToken(String token) {
        String normalized = StringUtils.trimToEmpty(token);
        return normalized.matches("-?\\d+(?:\\.\\d+)?[%％]")
                || "免税".equals(normalized)
                || "不征税".equals(normalized)
                || "***".equals(normalized)
                || "0税率".equals(normalized);
    }

    private boolean isIntegerToken(String token) {
        return StringUtils.trimToEmpty(token).matches("\\d+");
    }

    private boolean isDecimalToken(String token) {
        return FieldPathAccessor.parseDecimal(token) != null;
    }

    private boolean containsDigit(String token) {
        return StringUtils.defaultString(token).matches(".*\\d.*");
    }

    private String joinTokens(String[] tokens, int startInclusive, int endExclusive) {
        if (startInclusive >= endExclusive || startInclusive < 0 || endExclusive > tokens.length) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(tokens, startInclusive, endExclusive)).trim();
    }

    private List<String> splitLines(String text) {
        return Arrays.stream(text.split("\\R"))
                .map(this::collapseSpaces)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    private String resolveLineItemParser(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        if (profile.invoiceTypes.contains("freight_transport")) {
            return "freight_transport";
        }
        if (profile.invoiceTypes.contains("passenger_transport")) {
            return "passenger_transport";
        }
        if (profile.invoiceTypes.contains("construction_service")) {
            return "construction_service";
        }
        if (profile.invoiceTypes.contains("toll")) {
            return "toll";
        }
        return "standard";
    }

    private List<InvoiceDocument.LineItem> parseStandardLineItems(List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
        boolean lineItemSectionStarted = false;
        int serialNumber = 1;
        for (List<String> lines : pageLines) {
            int startIndex = findLineItemStartIndex(lines, profile);
            if (startIndex >= 0) {
                lineItemSectionStarted = true;
            } else if (lineItemSectionStarted) {
                startIndex = findFirstParsableLineIndex(lines, LineItemLayout.STANDARD);
            }
            if (startIndex < 0) {
                continue;
            }

            for (int index = startIndex; index < lines.size(); index++) {
                String line = lines.get(index);
                if (containsAny(line, profile.lineItemEndKeywords)) {
                    break;
                }
                InvoiceDocument.LineItem lineItem = parseStandardLineItem(line);
                if (lineItem != null) {
                    lineItem.serialNumber = String.valueOf(serialNumber++);
                    lineItems.add(lineItem);
                }
            }
        }
        return lineItems;
    }

    private List<InvoiceDocument.LineItem> parseStandardLineItemsByLayout(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                regionId);
        if (!regionResult.matched) {
            return List.of();
        }

        List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
        int serialNumber = 1;
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.LineItem lineItem = parseStandardLayoutLineItem(row);
            if (lineItem == null) {
                continue;
            }
            lineItem.serialNumber = String.valueOf(serialNumber++);
            lineItems.add(lineItem);
        }
        return lineItems;
    }

    private LineItemParseOutcome parseStandardLineItemsByLayoutMainPath(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId,
            String degradeReason) {
        List<InvoiceDocument.LineItem> layoutLineItems = parseStandardLineItemsByLayout(layoutSnapshot, profile,
                regionId);
        if (!layoutLineItems.isEmpty()) {
            invoiceDocument.lineItems.addAll(layoutLineItems);
            return LineItemParseOutcome.layoutTable();
        }

        List<InvoiceDocument.LineItem> fallbackLineItems = parseStandardLineItems(pageLines, profile);
        if (!fallbackLineItems.isEmpty()) {
            invoiceDocument.parseMetadata.degradedReasons.add(degradeReason);
        }
        invoiceDocument.lineItems.addAll(fallbackLineItems);
        return LineItemParseOutcome.templateLines();
    }

    private List<InvoiceDocument.LineItem> parseStandardLineItemsByLayoutRegion(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId) {
        LayoutInterpreter.LineRegionResult regionResult = layoutInterpreter.extractLineRegion(layoutSnapshot, profile, regionId);
        if (!regionResult.matched) {
            return List.of();
        }

        List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
        int serialNumber = 1;
        for (LayoutInterpreter.RegionLine regionLine : regionResult.lines) {
            InvoiceDocument.LineItem lineItem = parseStandardLineItem(regionLine.text);
            if (lineItem == null) {
                continue;
            }
            lineItem.serialNumber = String.valueOf(serialNumber++);
            lineItems.add(lineItem);
        }
        return lineItems;
    }

    private List<InvoiceDocument.LineItem> parseTollLineItems(List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
        boolean lineItemSectionStarted = false;
        int serialNumber = 1;
        for (List<String> lines : pageLines) {
            int startIndex = findLineItemStartIndex(lines, profile);
            if (startIndex >= 0) {
                lineItemSectionStarted = true;
            } else if (lineItemSectionStarted) {
                startIndex = findFirstTollLineIndex(lines);
            }
            if (startIndex < 0) {
                continue;
            }

            for (int index = startIndex; index < lines.size(); index++) {
                String line = lines.get(index);
                if (containsAny(line, profile.lineItemEndKeywords)) {
                    break;
                }
                InvoiceDocument.LineItem lineItem = parseTollLineItem(line);
                if (lineItem != null) {
                    lineItem.serialNumber = String.valueOf(serialNumber++);
                    lineItems.add(lineItem);
                }
            }
        }
        return lineItems;
    }

    private List<InvoiceDocument.LineItem> parseTollLineItemsByLayout(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                TOLL_LINE_ITEMS_REGION_ID);
        if (!regionResult.matched) {
            return List.of();
        }

        List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
        int serialNumber = 1;
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            InvoiceDocument.LineItem lineItem = parseTollLineItem(row);
            if (lineItem == null) {
                lineItem = parseTollLineItem(row.text);
            }
            if (lineItem == null) {
                continue;
            }
            lineItem.serialNumber = String.valueOf(serialNumber++);
            lineItems.add(lineItem);
        }
        return lineItems;
    }

    private boolean parseConstructionServiceLineItemsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult regionResult = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                CONSTRUCTION_SERVICE_LINE_ITEMS_REGION_ID);
        if (!regionResult.matched) {
            return false;
        }

        boolean hasConstructionDetails = false;
        int serialNumber = 1;
        for (LayoutInterpreter.TableRow row : regionResult.rows) {
            ConstructionServiceLine constructionServiceLine = parseConstructionServiceLine(row);
            if (constructionServiceLine == null) {
                constructionServiceLine = parseConstructionServiceLine(row.text);
            }
            if (constructionServiceLine == null) {
                continue;
            }
            constructionServiceLine.lineItem.serialNumber = String.valueOf(serialNumber++);
            invoiceDocument.lineItems.add(constructionServiceLine.lineItem);
            invoiceDocument.specificInfo.constructionServices.details
                    .add(toConstructionServiceDetail(constructionServiceLine));
            hasConstructionDetails = true;
            setFieldIfBlank(invoiceDocument, "specificInfo.constructionServices.occurredSite",
                    constructionServiceLine.occurredSite, "layout-table");
            setFieldIfBlank(invoiceDocument, "specificInfo.constructionServices.itemName",
                    constructionServiceLine.itemName, "layout-table");
        }
        if (hasConstructionDetails) {
            recordConstructionServiceDetailSources(invoiceDocument, "layout-table", "由布局表格区域解析得到");
        }
        return hasConstructionDetails;
    }

    private void parseConstructionServiceLineItems(InvoiceDocument invoiceDocument, List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile, String strategy) {
        boolean lineItemSectionStarted = false;
        int serialNumber = 1;
        boolean hasConstructionDetails = false;
        for (List<String> lines : pageLines) {
            int startIndex = findLineItemStartIndex(lines, profile);
            if (startIndex >= 0) {
                lineItemSectionStarted = true;
            } else if (lineItemSectionStarted) {
                startIndex = findFirstConstructionServiceLineIndex(lines);
            }
            if (startIndex < 0) {
                continue;
            }

            for (int index = startIndex; index < lines.size(); index++) {
                String line = lines.get(index);
                if (containsAny(line, profile.lineItemEndKeywords)) {
                    break;
                }
                ConstructionServiceLine constructionServiceLine = parseConstructionServiceLine(line);
                if (constructionServiceLine == null) {
                    continue;
                }
                constructionServiceLine.lineItem.serialNumber = String.valueOf(serialNumber++);
                invoiceDocument.lineItems.add(constructionServiceLine.lineItem);
                invoiceDocument.specificInfo.constructionServices.details
                        .add(toConstructionServiceDetail(constructionServiceLine));
                hasConstructionDetails = true;
                setFieldIfBlank(invoiceDocument, "specificInfo.constructionServices.occurredSite",
                        constructionServiceLine.occurredSite, strategy);
                setFieldIfBlank(invoiceDocument, "specificInfo.constructionServices.itemName",
                        constructionServiceLine.itemName, strategy);
            }
        }
        if (hasConstructionDetails) {
            recordConstructionServiceDetailSources(invoiceDocument, strategy, "由建筑服务明细行解析得到");
        }
    }

    private void populateHeaderInvoiceTypeInfoFromPdfProfile(InvoiceDocument invoiceDocument) {
        String matchedTemplateId = StringUtils.trimToEmpty(invoiceDocument.parseMetadata.matchedTemplateId);
        if ("base-digital-special".equals(matchedTemplateId)) {
            setFieldIfBlank(invoiceDocument, "documentInfo.invoiceTypeCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.invoiceTypeName", "数字化电子发票（增值税专用发票）",
                    "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeName", "电子发票", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatName", "增值税专用发票",
                    "pdf-invoice-type-profile");
        } else if ("base-digital-normal".equals(matchedTemplateId)) {
            setFieldIfBlank(invoiceDocument, "documentInfo.invoiceTypeCode", "02", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.invoiceTypeName", "数字化电子发票（普通发票）",
                    "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeName", "电子发票", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatCode", "02", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatName", "普通发票",
                    "pdf-invoice-type-profile");
        } else if ("digital-railway".equals(matchedTemplateId)) {
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeName", "电子发票", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatCode", "05", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatName", "铁路电子客票", "pdf-invoice-type-profile");
        } else if ("digital-civil-aviation".equals(matchedTemplateId)) {
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeCode", "01", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.eInvoiceTypeName", "电子发票", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatCode", "06", "pdf-invoice-type-profile");
            setFieldIfBlank(invoiceDocument, "documentInfo.generalOrSpecialVatName", "航空运输客票电子行程单",
                    "pdf-invoice-type-profile");
        }
        normalizeHeaderInvoiceTypeInfo(invoiceDocument);
        if (!"base-digital-special".equals(matchedTemplateId) && !"base-digital-normal".equals(matchedTemplateId)) {
            deriveTitleFromInvoiceTypeNameIfBlank(invoiceDocument);
        }
    }

    private boolean parseFreightLineItemsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult projectRegion = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                FREIGHT_PROJECT_LINE_ITEMS_REGION_ID);
        LayoutInterpreter.TableRegionResult detailRegion = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                FREIGHT_SERVICE_DETAILS_REGION_ID);
        if (!projectRegion.matched || !detailRegion.matched) {
            return false;
        }

        List<InvoiceDocument.LineItem> layoutLineItems = new ArrayList<>();
        int serialNumber = 1;
        for (LayoutInterpreter.TableRow row : projectRegion.rows) {
            InvoiceDocument.LineItem lineItem = parseFreightProjectLineItem(row.text);
            if (lineItem == null) {
                lineItem = parseFreightProjectLineItem(row);
            }
            if (lineItem == null) {
                continue;
            }
            lineItem.serialNumber = String.valueOf(serialNumber++);
            layoutLineItems.add(lineItem);
        }

        List<InvoiceDocument.FreightService> freightServices = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : detailRegion.rows) {
            FreightDetail freightDetail = parseFreightDetail(row);
            if (freightDetail == null) {
                freightDetail = parseFreightDetail(row.text);
            }
            if (freightDetail != null) {
                freightServices.add(toFreightService(freightDetail));
            }
        }

        if (layoutLineItems.isEmpty() || freightServices.isEmpty()) {
            return false;
        }

        invoiceDocument.lineItems.addAll(layoutLineItems);
        invoiceDocument.specificInfo.freightServices.addAll(freightServices);
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.freightServices",
                resolveFieldSourceFormat(invoiceDocument), "layout-table", "由货物运输布局表格区域解析得到");
        return true;
    }

    private void parseFreightLineItems(InvoiceDocument invoiceDocument, List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        boolean lineItemSectionStarted = false;
        boolean transportSectionStarted = false;
        int serialNumber = 1;
        for (List<String> lines : pageLines) {
            int startIndex = findLineItemStartIndex(lines, profile);
            if (startIndex >= 0) {
                lineItemSectionStarted = true;
            } else if (lineItemSectionStarted) {
                startIndex = findFirstFreightStartIndex(lines, transportSectionStarted);
            }
            if (startIndex < 0) {
                continue;
            }

            for (int index = startIndex; index < lines.size(); index++) {
                String line = lines.get(index);
                if (containsAny(line, profile.lineItemEndKeywords)) {
                    break;
                }
                if (isFreightTransportHeader(line)) {
                    transportSectionStarted = true;
                    continue;
                }
                if (transportSectionStarted) {
                    FreightDetail freightDetail = parseFreightDetail(line);
                    if (freightDetail != null) {
                        invoiceDocument.specificInfo.freightServices.add(toFreightService(freightDetail));
                    }
                    continue;
                }
                InvoiceDocument.LineItem lineItem = parseFreightProjectLineItem(line);
                if (lineItem != null) {
                    lineItem.serialNumber = String.valueOf(serialNumber++);
                    invoiceDocument.lineItems.add(lineItem);
                }
            }
        }
        if (!invoiceDocument.specificInfo.freightServices.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.freightServices",
                    resolveFieldSourceFormat(invoiceDocument),
                    "template-lines", "由货物运输明细区域解析得到");
        }
    }

    private boolean parsePassengerLineItemsByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        LayoutInterpreter.TableRegionResult projectRegion = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                PASSENGER_PROJECT_LINE_ITEMS_REGION_ID);
        LayoutInterpreter.TableRegionResult detailRegion = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                PASSENGER_TRANSPORT_DETAILS_REGION_ID);
        if (!projectRegion.matched || !detailRegion.matched) {
            return false;
        }

        List<InvoiceDocument.LineItem> layoutLineItems = new ArrayList<>();
        int serialNumber = 1;
        for (LayoutInterpreter.TableRow row : projectRegion.rows) {
            InvoiceDocument.LineItem lineItem = parsePassengerProjectLineItem(row.text);
            if (lineItem == null) {
                lineItem = parsePassengerProjectLineItem(row);
            }
            if (lineItem == null) {
                continue;
            }
            lineItem.serialNumber = String.valueOf(serialNumber++);
            layoutLineItems.add(lineItem);
        }

        List<InvoiceDocument.PassengerTransportation> passengerTransportations = new ArrayList<>();
        for (LayoutInterpreter.TableRow row : detailRegion.rows) {
            InvoiceDocument.PassengerTransportation passengerTransportation = parsePassengerTransportation(row);
            if (passengerTransportation == null) {
                passengerTransportation = parsePassengerTransportation(row.text);
            }
            if (passengerTransportation != null) {
                passengerTransportations.add(passengerTransportation);
            }
        }

        if (layoutLineItems.isEmpty() || passengerTransportations.isEmpty()) {
            return false;
        }

        invoiceDocument.lineItems.addAll(layoutLineItems);
        invoiceDocument.specificInfo.passengerTransportations.addAll(passengerTransportations);
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.passengerTransportations",
                resolveFieldSourceFormat(invoiceDocument), "layout-table", "由旅客运输布局表格区域解析得到");
        return true;
    }

    private void parsePassengerLineItems(InvoiceDocument invoiceDocument, List<List<String>> pageLines,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        boolean lineItemSectionStarted = false;
        boolean passengerSectionStarted = false;
        int serialNumber = 1;
        for (List<String> lines : pageLines) {
            int startIndex = findLineItemStartIndex(lines, profile);
            if (startIndex >= 0) {
                lineItemSectionStarted = true;
            } else if (lineItemSectionStarted) {
                startIndex = findFirstPassengerStartIndex(lines, passengerSectionStarted);
            }
            if (startIndex < 0) {
                continue;
            }

            for (int index = startIndex; index < lines.size(); index++) {
                String line = lines.get(index);
                if (containsAny(line, profile.lineItemEndKeywords)) {
                    break;
                }
                if (isPassengerHeader(line)) {
                    passengerSectionStarted = true;
                    continue;
                }
                if (passengerSectionStarted) {
                    InvoiceDocument.PassengerTransportation passengerTransportation = parsePassengerTransportation(line);
                    if (passengerTransportation != null) {
                        invoiceDocument.specificInfo.passengerTransportations.add(passengerTransportation);
                    }
                    continue;
                }
                InvoiceDocument.LineItem lineItem = parsePassengerProjectLineItem(line);
                if (lineItem != null) {
                    lineItem.serialNumber = String.valueOf(serialNumber++);
                    invoiceDocument.lineItems.add(lineItem);
                }
            }
        }

        if (!invoiceDocument.specificInfo.passengerTransportations.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.passengerTransportations",
                    resolveFieldSourceFormat(invoiceDocument),
                    "template-lines", "由旅客明细区域解析得到");
        }
    }

    private int findLineItemStartIndex(List<String> lines, SpecAssetModels.PdfLayoutProfileDefinition profile) {
        for (int index = 0; index < lines.size(); index++) {
            if (containsAny(lines.get(index), profile.lineItemStartKeywords)) {
                return index + 1;
            }
        }
        return -1;
    }

    private int findFirstParsableLineIndex(List<String> lines, LineItemLayout layout) {
        for (int index = 0; index < lines.size(); index++) {
            if (parseLineItem(lines.get(index), layout) != null) {
                return index;
            }
        }
        return -1;
    }

    private int findFirstFreightStartIndex(List<String> lines, boolean transportSectionStarted) {
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (isFreightTransportHeader(line)) {
                return index;
            }
            if (transportSectionStarted) {
                if (parseFreightDetail(line) != null) {
                    return index;
                }
                continue;
            }
            if (parseFreightProjectLineItem(line) != null) {
                return index;
            }
        }
        return -1;
    }

    private int findFirstTollLineIndex(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            if (parseTollLineItem(lines.get(index)) != null) {
                return index;
            }
        }
        return -1;
    }

    private int findFirstConstructionServiceLineIndex(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            if (parseConstructionServiceLine(lines.get(index)) != null) {
                return index;
            }
        }
        return -1;
    }

    private int findFirstPassengerStartIndex(List<String> lines, boolean passengerSectionStarted) {
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (isPassengerHeader(line)) {
                return index;
            }
            if (passengerSectionStarted) {
                if (parsePassengerTransportation(line) != null) {
                    return index;
                }
                continue;
            }
            if (parsePassengerProjectLineItem(line) != null) {
                return index;
            }
        }
        return -1;
    }

    private InvoiceDocument.LineItem parseStandardLineItem(String line) {
        return parseLineItem(line, LineItemLayout.STANDARD);
    }

    private InvoiceDocument.LineItem parseFreightProjectLineItem(String line) {
        return parseLineItem(line, LineItemLayout.FREIGHT_PROJECT);
    }

    private InvoiceDocument.LineItem parsePassengerProjectLineItem(String line) {
        return parseLineItem(line, LineItemLayout.PASSENGER_PROJECT);
    }

    private ConstructionServiceLine parseConstructionServiceLine(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }
        Matcher matcher = CONSTRUCTION_LINE_PATTERN.matcher(normalizedLine);
        if (!matcher.matches()) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(matcher.group("amount"));
        BigDecimal taxAmount = parseOptionalTaxAmount(matcher.group("taxAmount"));
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(matcher.group("taxAmount")))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = normalizeInvoiceLineItemName(matcher.group("name"));
        lineItem.amount = amount;
        lineItem.taxRateDisplay = matcher.group("taxRate");
        lineItem.taxRate = parseTaxRate(matcher.group("taxRate"));
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }

        ConstructionServiceLine constructionServiceLine = new ConstructionServiceLine();
        constructionServiceLine.lineItem = lineItem;
        constructionServiceLine.occurredSite = StringUtils.trimToNull(matcher.group("occurredSite"));
        constructionServiceLine.itemName = StringUtils.trimToNull(matcher.group("itemName"));
        return constructionServiceLine;
    }

    private ConstructionServiceLine parseConstructionServiceLine(LayoutInterpreter.TableRow row) {
        String amountText = compactSegment(row.get("amount"));
        String taxRateText = compactSegment(row.get("tax_rate"));
        String taxAmountText = compactSegment(row.get("tax_amount"));
        if (StringUtils.isAnyBlank(row.leadingText, amountText, taxRateText, taxAmountText)) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(amountText);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountText);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountText))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = normalizeInvoiceLineItemName(row.leadingText);
        lineItem.amount = amount;
        lineItem.taxRateDisplay = taxRateText;
        lineItem.taxRate = parseTaxRate(taxRateText);
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }

        ConstructionServiceLine constructionServiceLine = new ConstructionServiceLine();
        constructionServiceLine.lineItem = lineItem;
        constructionServiceLine.occurredSite = StringUtils.trimToNull(row.get("occurred_site"));
        constructionServiceLine.itemName = StringUtils.trimToNull(row.get("item_name"));
        return constructionServiceLine;
    }

    private InvoiceDocument.ConstructionServiceDetail toConstructionServiceDetail(
            ConstructionServiceLine constructionServiceLine) {
        InvoiceDocument.ConstructionServiceDetail detail = new InvoiceDocument.ConstructionServiceDetail();
        detail.name = constructionServiceLine.lineItem.name;
        detail.occurredSite = constructionServiceLine.occurredSite;
        detail.itemName = constructionServiceLine.itemName;
        detail.amount = constructionServiceLine.lineItem.amount;
        detail.taxRate = constructionServiceLine.lineItem.taxRate;
        detail.taxRateDisplay = constructionServiceLine.lineItem.taxRateDisplay;
        detail.taxAmount = constructionServiceLine.lineItem.taxAmount;
        return detail;
    }

    private void recordConstructionServiceDetailSources(InvoiceDocument invoiceDocument, String strategy,
            String description) {
        SourceFormat sourceFormat = resolveFieldSourceFormat(invoiceDocument);
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.constructionServices.details",
                sourceFormat, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument, "specificInfo.constructionServices.details.name",
                detail -> detail.name, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument,
                "specificInfo.constructionServices.details.occurredSite",
                detail -> detail.occurredSite, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument, "specificInfo.constructionServices.details.itemName",
                detail -> detail.itemName, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument, "specificInfo.constructionServices.details.amount",
                detail -> detail.amount, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument, "specificInfo.constructionServices.details.taxRate",
                detail -> detail.taxRate, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument,
                "specificInfo.constructionServices.details.taxRateDisplay",
                detail -> detail.taxRateDisplay, strategy, description);
        recordFieldSourceIfAnyConstructionDetail(invoiceDocument, "specificInfo.constructionServices.details.taxAmount",
                detail -> detail.taxAmount, strategy, description);
    }

    private void recordFieldSourceIfAnyConstructionDetail(InvoiceDocument invoiceDocument, String fieldKey,
            Function<InvoiceDocument.ConstructionServiceDetail, Object> extractor,
            String strategy,
            String description) {
        boolean exists = invoiceDocument.specificInfo.constructionServices.details.stream()
                .map(extractor)
                .anyMatch(FieldPathAccessor::hasValue);
        if (!exists) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, fieldKey, resolveFieldSourceFormat(invoiceDocument),
                strategy, description);
    }

    private InvoiceDocument.LineItem parseLineItem(String line, LineItemLayout layout) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }

        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 5) {
            return null;
        }

        int index = tokens.length - 1;
        BigDecimal taxAmount = parseOptionalTaxAmount(tokens[index]);
        if (taxAmount == null && !isSpecialTaxAmountDisplay(tokens[index])) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.taxAmount = taxAmount;
        index--;

        if (index < 0) {
            return null;
        }
        lineItem.taxRateDisplay = tokens[index];
        lineItem.taxRate = parseTaxRate(tokens[index]);
        index--;

        if (index < 0) {
            return null;
        }
        lineItem.amount = FieldPathAccessor.parseDecimal(tokens[index]);
        index--;

        if (LineItemLayout.PASSENGER_PROJECT == layout && index >= 0) {
            lineItem.count = FieldPathAccessor.parseDecimal(tokens[index]);
            index--;
        }
        if (index >= 0) {
            lineItem.price = FieldPathAccessor.parseDecimal(tokens[index]);
            index--;
        }
        if (LineItemLayout.PASSENGER_PROJECT != layout && index >= 0) {
            lineItem.count = FieldPathAccessor.parseDecimal(tokens[index]);
            index--;
        }
        if (LineItemLayout.STANDARD == layout && index >= 0) {
            lineItem.unit = tokens[index];
            index--;
        }
        if (LineItemLayout.STANDARD == layout && index >= 0) {
            lineItem.model = tokens[index];
            index--;
        }
        if (LineItemLayout.FREIGHT_PROJECT == layout && index >= 0) {
            lineItem.unit = tokens[index];
            index--;
        }
        if (index >= 0) {
            lineItem.name = normalizeInvoiceLineItemName(String.join(" ", Arrays.copyOfRange(tokens, 0, index + 1)));
        }
        if (StringUtils.isBlank(lineItem.name) && lineItem.amount == null) {
            return null;
        }
        return lineItem;
    }

    private InvoiceDocument.LineItem parseStandardLayoutLineItem(LayoutInterpreter.TableRow row) {
        String amountText = compactSegment(row.get("amount"));
        String taxRateText = compactSegment(row.get("tax_rate"));
        String taxAmountText = compactSegment(row.get("tax_amount"));
        if (StringUtils.isAnyBlank(row.leadingText, amountText, taxRateText, taxAmountText)) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(amountText);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountText);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountText))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = StringUtils.trimToNull(normalizeInvoiceLineItemName(row.leadingText));
        lineItem.model = StringUtils.trimToNull(row.get("model"));
        lineItem.unit = StringUtils.trimToNull(row.get("unit"));
        lineItem.count = FieldPathAccessor.parseDecimal(compactSegment(row.get("count")));
        lineItem.price = FieldPathAccessor.parseDecimal(compactSegment(row.get("price")));
        lineItem.amount = amount;
        lineItem.taxRateDisplay = taxRateText;
        lineItem.taxRate = parseTaxRate(taxRateText);
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }
        if (lineItem.count != null && lineItem.count.stripTrailingZeros().scale() > 0) {
            InvoiceDocument.LineItem fallback = parsePassengerProjectLineItem(row.text);
            if (fallback != null) {
                return fallback;
            }
        }
        return lineItem;
    }

    private InvoiceDocument.LineItem parseFreightProjectLineItem(LayoutInterpreter.TableRow row) {
        String amountText = compactSegment(row.get("amount"));
        String taxRateText = compactSegment(row.get("tax_rate"));
        String taxAmountText = compactSegment(row.get("tax_amount"));
        if (StringUtils.isAnyBlank(row.leadingText, amountText, taxRateText, taxAmountText)) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(amountText);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountText);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountText))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = StringUtils.trimToNull(normalizeInvoiceLineItemName(row.leadingText));
        lineItem.unit = StringUtils.trimToNull(row.get("unit"));
        lineItem.count = FieldPathAccessor.parseDecimal(compactSegment(row.get("count")));
        lineItem.price = FieldPathAccessor.parseDecimal(compactSegment(row.get("price")));
        lineItem.amount = amount;
        lineItem.taxRateDisplay = taxRateText;
        lineItem.taxRate = parseTaxRate(taxRateText);
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }
        return lineItem;
    }

    private InvoiceDocument.LineItem parsePassengerProjectLineItem(LayoutInterpreter.TableRow row) {
        String amountText = compactSegment(row.get("amount"));
        String taxRateText = compactSegment(row.get("tax_rate"));
        String taxAmountText = compactSegment(row.get("tax_amount"));
        if (StringUtils.isAnyBlank(row.leadingText, amountText, taxRateText, taxAmountText)) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(amountText);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountText);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountText))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = StringUtils.trimToNull(normalizeInvoiceLineItemName(row.leadingText));
        BigDecimal price = FieldPathAccessor.parseDecimal(compactSegment(row.get("price")));
        BigDecimal count = FieldPathAccessor.parseDecimal(compactSegment(row.get("count")));
        if (price != null && count != null && price.scale() == 0 && count.scale() > 0) {
            BigDecimal swapped = price;
            price = count;
            count = swapped;
        }
        lineItem.price = price;
        lineItem.count = count;
        lineItem.amount = amount;
        lineItem.taxRateDisplay = taxRateText;
        lineItem.taxRate = parseTaxRate(taxRateText);
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }
        return lineItem;
    }

    private InvoiceDocument.LineItem parseTollLineItem(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }

        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 8) {
            return null;
        }

        int index = tokens.length - 1;
        BigDecimal taxAmount = parseOptionalTaxAmount(tokens[index]);
        if (taxAmount == null && !isSpecialTaxAmountDisplay(tokens[index])) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.taxAmount = taxAmount;
        index--;

        if (index < 0) {
            return null;
        }
        lineItem.taxRateDisplay = tokens[index];
        lineItem.taxRate = parseTaxRate(tokens[index]);
        index--;

        if (index < 0) {
            return null;
        }
        lineItem.amount = FieldPathAccessor.parseDecimal(tokens[index]);
        if (lineItem.amount == null) {
            return null;
        }
        index--;

        if (index < 3) {
            return null;
        }
        lineItem.travelDateEnd = tokens[index--];
        lineItem.travelDateStart = tokens[index--];
        lineItem.vehicleType = tokens[index--];
        lineItem.plateNumber = tokens[index--];
        lineItem.name = normalizeInvoiceLineItemName(String.join(" ", Arrays.copyOfRange(tokens, 0, index + 1)));
        if (StringUtils.isBlank(lineItem.name)) {
            return null;
        }
        return lineItem;
    }

    private InvoiceDocument.LineItem parseTollLineItem(LayoutInterpreter.TableRow row) {
        String amountText = compactSegment(row.get("amount"));
        String taxRateText = compactSegment(row.get("tax_rate"));
        String taxAmountText = compactSegment(row.get("tax_amount"));
        if (StringUtils.isAnyBlank(row.leadingText, row.get("plate_number"), row.get("vehicle_type"),
                row.get("travel_date_start"), row.get("travel_date_end"), amountText, taxRateText, taxAmountText)) {
            return null;
        }

        BigDecimal amount = FieldPathAccessor.parseDecimal(amountText);
        BigDecimal taxAmount = parseOptionalTaxAmount(taxAmountText);
        if (amount == null || (taxAmount == null && !isSpecialTaxAmountDisplay(taxAmountText))) {
            return null;
        }

        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.name = normalizeInvoiceLineItemName(row.leadingText);
        lineItem.plateNumber = StringUtils.trimToNull(row.get("plate_number"));
        lineItem.vehicleType = StringUtils.trimToNull(row.get("vehicle_type"));
        lineItem.travelDateStart = StringUtils.trimToNull(row.get("travel_date_start"));
        lineItem.travelDateEnd = StringUtils.trimToNull(row.get("travel_date_end"));
        lineItem.amount = amount;
        lineItem.taxRateDisplay = taxRateText;
        lineItem.taxRate = parseTaxRate(taxRateText);
        lineItem.taxAmount = taxAmount;
        if (StringUtils.isBlank(lineItem.name)
                || StringUtils.isAnyBlank(lineItem.plateNumber, lineItem.vehicleType,
                        lineItem.travelDateStart, lineItem.travelDateEnd)) {
            return null;
        }
        return lineItem;
    }

    private boolean isFreightTransportHeader(String line) {
        return StringUtils.contains(line, "运输工具种类") && StringUtils.contains(line, "运输工具牌号");
    }

    private FreightDetail parseFreightDetail(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }

        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 5) {
            return null;
        }

        FreightDetail freightDetail = new FreightDetail();
        freightDetail.typeOfTransportationMeans = tokens[0];
        freightDetail.transportationMeansNo = tokens[1];
        freightDetail.departure = tokens[2];
        freightDetail.destination = tokens[3];
        freightDetail.nameOfGoodsTransported = String.join(" ", Arrays.copyOfRange(tokens, 4, tokens.length));
        return freightDetail;
    }

    private FreightDetail parseFreightDetail(LayoutInterpreter.TableRow row) {
        if (StringUtils.isAnyBlank(row.leadingText, row.get("transport_no"), row.get("departure"), row.get("destination"),
                row.get("goods_name"))) {
            return null;
        }

        FreightDetail freightDetail = new FreightDetail();
        freightDetail.typeOfTransportationMeans = StringUtils.trimToNull(row.leadingText);
        freightDetail.transportationMeansNo = StringUtils.trimToNull(row.get("transport_no"));
        freightDetail.departure = StringUtils.trimToNull(row.get("departure"));
        freightDetail.destination = StringUtils.trimToNull(row.get("destination"));
        freightDetail.nameOfGoodsTransported = StringUtils.trimToNull(row.get("goods_name"));
        return StringUtils.isNotBlank(freightDetail.typeOfTransportationMeans) ? freightDetail : null;
    }

    private InvoiceDocument.FreightService toFreightService(FreightDetail freightDetail) {
        InvoiceDocument.FreightService freightService = new InvoiceDocument.FreightService();
        freightService.typeOfTransportationMeans = freightDetail.typeOfTransportationMeans;
        freightService.transportationMeansNo = freightDetail.transportationMeansNo;
        freightService.departure = freightDetail.departure;
        freightService.destination = freightDetail.destination;
        freightService.nameOfGoodsTransported = freightDetail.nameOfGoodsTransported;
        return freightService;
    }

    private boolean isPassengerHeader(String line) {
        return StringUtils.contains(line, "出行人") && StringUtils.contains(line, "有效身份证件号");
    }

    private InvoiceDocument.PassengerTransportation parsePassengerTransportation(String line) {
        String normalizedLine = collapseSpaces(line);
        if (StringUtils.isBlank(normalizedLine)) {
            return null;
        }

        String[] tokens = normalizedLine.split(" ");
        if (tokens.length < 7) {
            return null;
        }

        InvoiceDocument.PassengerTransportation passengerTransportation = new InvoiceDocument.PassengerTransportation();
        passengerTransportation.traveler = tokens[0];
        passengerTransportation.validIdNumber = tokens[1];
        passengerTransportation.travelDate = tokens[2];
        passengerTransportation.departure = tokens[3];
        passengerTransportation.destination = tokens[4];
        passengerTransportation.grade = tokens[5];
        passengerTransportation.vehicleType = String.join(" ", Arrays.copyOfRange(tokens, 6, tokens.length));
        return passengerTransportation;
    }

    private InvoiceDocument.PassengerTransportation parsePassengerTransportation(LayoutInterpreter.TableRow row) {
        if (StringUtils.isAnyBlank(row.leadingText, row.get("valid_id_number"), row.get("travel_date"),
                row.get("departure"), row.get("destination"), row.get("grade"), row.get("vehicle_type"))) {
            return null;
        }

        InvoiceDocument.PassengerTransportation passengerTransportation = new InvoiceDocument.PassengerTransportation();
        passengerTransportation.traveler = StringUtils.trimToNull(row.leadingText);
        passengerTransportation.validIdNumber = StringUtils.trimToNull(row.get("valid_id_number"));
        passengerTransportation.travelDate = StringUtils.trimToNull(row.get("travel_date"));
        passengerTransportation.departure = StringUtils.trimToNull(row.get("departure"));
        passengerTransportation.destination = StringUtils.trimToNull(row.get("destination"));
        passengerTransportation.grade = StringUtils.trimToNull(row.get("grade"));
        passengerTransportation.vehicleType = StringUtils.trimToNull(row.get("vehicle_type"));
        return StringUtils.isNotBlank(passengerTransportation.traveler) ? passengerTransportation : null;
    }

    private BigDecimal parseTaxRate(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return null;
        }
        String normalized = rawValue.trim();
        if ("免税".equals(normalized) || "不征税".equals(normalized) || "***".equals(normalized)
                || isZeroRateDisplay(normalized)) {
            return BigDecimal.ZERO;
        }
        BigDecimal value = FieldPathAccessor.parseDecimal(normalized.replace("%", ""));
        return value == null ? null : value.divide(new BigDecimal("100"));
    }

    private BigDecimal parseOptionalTaxAmount(String rawValue) {
        if (StringUtils.isBlank(rawValue) || isSpecialTaxAmountDisplay(rawValue)) {
            return null;
        }
        return FieldPathAccessor.parseDecimal(rawValue);
    }

    private boolean isSpecialTaxAmountDisplay(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "*".equals(normalized) || "***".equals(normalized);
    }

    private void populateSpecialTaxRateDescription(InvoiceDocument invoiceDocument) {
        if (StringUtils.isNotBlank(invoiceDocument.totals.specialTaxRateDescription)) {
            return;
        }

        for (InvoiceDocument.LineItem lineItem : invoiceDocument.lineItems) {
            String specialTaxRateDescription = normalizeSpecialTaxRateDescription(lineItem.taxRateDisplay);
            if (StringUtils.isNotBlank(specialTaxRateDescription)) {
                FieldPathAccessor.setValue(invoiceDocument, "totals.specialTaxRateDescription", specialTaxRateDescription,
                        resolveFieldSourceFormat(invoiceDocument), "line-item-tax-display");
                return;
            }
        }

        if (StringUtils.contains(invoiceDocument.documentInfo.label, "差额征税")) {
            FieldPathAccessor.setValue(invoiceDocument, "totals.specialTaxRateDescription",
                    invoiceDocument.documentInfo.label, resolveFieldSourceFormat(invoiceDocument), "label-derived");
        }
    }

    private String normalizeSpecialTaxRateDescription(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (isZeroRateDisplay(normalized)) {
            return "0税率";
        }
        if ("免税".equals(normalized) || "不征税".equals(normalized) || "***".equals(normalized)) {
            return normalized;
        }
        return null;
    }

    private String normalizeInvoiceLineItemName(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return normalized;
        }
        if (normalized.startsWith("*") && normalized.indexOf('*', 1) > 1) {
            return normalized;
        }
        return StringUtils.removeStart(normalized, "*").trim();
    }

    private boolean isZeroRateDisplay(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "0%".equals(normalized) || "0％".equals(normalized) || "0税率".equals(normalized);
    }

    private void parseRemarkSection(InvoiceDocument invoiceDocument, String text,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile) {
        boolean baseSpecialLayoutMissed = false;
        boolean baseNormalLayoutMissed = false;
        if ("base-digital-special".equals(StringUtils.trimToEmpty(profile.id))) {
            if (parseRemarkSectionByLayout(invoiceDocument, layoutSnapshot, profile,
                    BASE_SPECIAL_REMARK_REGION_ID, "由基础专票备注布局区域解析得到")) {
                return;
            }
            baseSpecialLayoutMissed = true;
        }
        if ("base-digital-normal".equals(StringUtils.trimToEmpty(profile.id))) {
            if (parseRemarkSectionByLayout(invoiceDocument, layoutSnapshot, profile,
                    BASE_NORMAL_REMARK_REGION_ID, "由基础普票备注布局区域解析得到")) {
                return;
            }
            baseNormalLayoutMissed = true;
        }

        List<String> lines = Arrays.stream(text.split("\\R"))
                .map(this::collapseSpaces)
                .filter(StringUtils::isNotBlank)
                .toList();

        List<String> remarkLines = new ArrayList<>();
        boolean inRemarkSection = false;
        for (String line : lines) {
            Matcher remarkHeaderMatcher = REMARK_HEADER_PATTERN.matcher(line);
            if (!inRemarkSection && remarkHeaderMatcher.matches()) {
                inRemarkSection = true;
                String inlineRemark = collapseSpaces(remarkHeaderMatcher.group("value"));
                if (StringUtils.isNotBlank(inlineRemark)) {
                    remarkLines.add(inlineRemark);
                }
                continue;
            }
            if (!inRemarkSection) {
                continue;
            }
            if (DRAWER_PATTERN.matcher(line).matches()) {
                break;
            }
            remarkLines.add(line);
        }

        if (remarkLines.isEmpty()) {
            return;
        }

        if (baseSpecialLayoutMissed) {
            invoiceDocument.parseMetadata.degradedReasons.add("基础专票备注区未命中布局区域规则，已降级为文本备注解析");
        }
        if (baseNormalLayoutMissed) {
            invoiceDocument.parseMetadata.degradedReasons.add("基础普票备注区未命中布局区域规则，已降级为文本备注解析");
        }

        String remarkText = String.join("\n", remarkLines);
        FieldPathAccessor.setValue(invoiceDocument, "remarks.remark", remarkText,
                resolveFieldSourceFormat(invoiceDocument), "remark-section");
        parseRemarkStructuredFields(invoiceDocument, remarkText);
    }

    private boolean parseRemarkSectionByLayout(InvoiceDocument invoiceDocument,
            LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId,
            String note) {
        LayoutInterpreter.LineRegionResult regionResult = layoutInterpreter.extractLineRegion(layoutSnapshot, profile,
                regionId);
        if (!regionResult.matched || regionResult.lines.isEmpty()) {
            return false;
        }

        List<String> remarkLines = new ArrayList<>();
        for (LayoutInterpreter.RegionLine regionLine : regionResult.lines) {
            String normalized = collapseSpaces(regionLine.text);
            if (StringUtils.isBlank(normalized) || "备".equals(normalized) || "注".equals(normalized)) {
                continue;
            }
            if (StringUtils.startsWith(normalized, "注 ")) {
                normalized = collapseSpaces(normalized.substring(1));
            }
            if (StringUtils.isNotBlank(normalized)) {
                remarkLines.add(normalized);
            }
        }
        if (remarkLines.isEmpty()) {
            return false;
        }

        String remarkText = String.join("\n", remarkLines);
        if (!FieldPathAccessor.hasValue(FieldPathAccessor.getValue(invoiceDocument, "remarks.remark"))
                && FieldPathAccessor.setValue(invoiceDocument, "remarks.remark", remarkText,
                        resolveFieldSourceFormat(invoiceDocument), "remark-section")) {
            FieldPathAccessor.recordSource(invoiceDocument, "remarks.remark", resolveFieldSourceFormat(invoiceDocument),
                    "remark-section", note);
        }
        parseRemarkStructuredFields(invoiceDocument, remarkText);
        return true;
    }

    private void parseRemarkActors(InvoiceDocument invoiceDocument, String text) {
        setRemarkActorIfBlank(invoiceDocument, "remarks.drawer", text, DRAWER_PATTERN);
        setRemarkPairFromTextIfBlank(invoiceDocument, text);
    }

    private void parseRemarkStructuredFields(InvoiceDocument invoiceDocument, String remarkText) {
        preferRemarkPairFromSection(invoiceDocument, remarkText);
        parsePaymentInfos(invoiceDocument, remarkText);
        parseBankInfos(invoiceDocument, remarkText);
    }

    private void parseRedInvoiceFields(InvoiceDocument invoiceDocument, String text) {
        setFieldIfBlank(invoiceDocument, "specificInfo.redEInvoice.originalInvoiceCode", text,
                RED_ORIGINAL_INVOICE_CODE_PATTERN, "regex-fallback");
        setFieldIfBlank(invoiceDocument, "specificInfo.redEInvoice.creditNoteNumber", text,
                RED_CREDIT_NOTE_NUMBER_PATTERN, "regex-fallback");
    }

    private void parseDifferentialTaxationFields(InvoiceDocument invoiceDocument, String text) {
        if (!"digital-differential-taxation".equals(invoiceDocument.parseMetadata.matchedTemplateId)
                && !StringUtils.contains(invoiceDocument.documentInfo.label, "差额征税")) {
            return;
        }

        setFieldIfBlank(invoiceDocument, "specificInfo.differentialTaxation.deduction", text,
                DIFFERENTIAL_TAX_DEDUCTION_PATTERN, "regex-fallback");
        setFieldIfBlank(invoiceDocument, "specificInfo.differentialTaxation.salesIncludingTax", text,
                DIFFERENTIAL_TAX_SALES_INCLUDING_TAX_PATTERN, "regex-fallback");

        if (invoiceDocument.specificInfo.differentialTaxation.salesIncludingTax != null) {
            return;
        }

        BigDecimal derivedSalesIncludingTax = deriveDifferentialSalesIncludingTax(invoiceDocument);
        if (derivedSalesIncludingTax == null) {
            return;
        }
        String reason = StringUtils.contains(invoiceDocument.documentInfo.label, "差额开票")
                ? "由价税合计与差额扣除额推导得到"
                : "由价税合计推导得到";
        if (FieldPathAccessor.setValue(invoiceDocument, "specificInfo.differentialTaxation.salesIncludingTax",
                derivedSalesIncludingTax.toPlainString(), resolveFieldSourceFormat(invoiceDocument), "differential-derived")) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.differentialTaxation.salesIncludingTax",
                    resolveFieldSourceFormat(invoiceDocument), "differential-derived", reason);
        }
    }

    private BigDecimal deriveDifferentialSalesIncludingTax(InvoiceDocument invoiceDocument) {
        if (invoiceDocument.totals.amountIncludingTax == null) {
            return null;
        }
        if (StringUtils.contains(invoiceDocument.documentInfo.label, "全额开票")) {
            return invoiceDocument.totals.amountIncludingTax;
        }
        if (StringUtils.contains(invoiceDocument.documentInfo.label, "差额开票")
                && invoiceDocument.specificInfo.differentialTaxation.deduction != null) {
            return invoiceDocument.totals.amountIncludingTax.add(invoiceDocument.specificInfo.differentialTaxation.deduction);
        }
        return null;
    }

    private void normalizeHeaderInvoiceTypeInfo(InvoiceDocument invoiceDocument) {
        if (StringUtils.isBlank(invoiceDocument.documentInfo.invoiceTypeName)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.generalOrSpecialVatName)) {
            FieldPathAccessor.setValue(invoiceDocument, "documentInfo.invoiceTypeName",
                    invoiceDocument.documentInfo.generalOrSpecialVatName, resolveFieldSourceFormat(invoiceDocument),
                    "derived-header-type");
        }
    }

    private void deriveTitleFromInvoiceTypeNameIfBlank(InvoiceDocument invoiceDocument) {
        if (StringUtils.isBlank(invoiceDocument.documentInfo.title)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.invoiceTypeName)) {
            invoiceDocument.documentInfo.title = deriveTitleFromInvoiceTypeName(invoiceDocument.documentInfo.invoiceTypeName);
            FieldPathAccessor.recordSource(invoiceDocument, "documentInfo.title", resolveFieldSourceFormat(invoiceDocument),
                    "derived-title", null);
        }
    }

    private String deriveTitleFromInvoiceTypeName(String invoiceTypeName) {
        String normalized = StringUtils.trimToEmpty(invoiceTypeName);
        if (normalized.startsWith("数字化电子发票（")) {
            return normalized.replaceFirst("^数字化电子发票", "电子发票");
        }
        if (normalized.contains("电子发票（")) {
            return normalized;
        }
        return "电子发票（" + normalized + "）";
    }

    private void setRemarkActorIfBlank(InvoiceDocument invoiceDocument, String fieldKey, String text, Pattern pattern) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue)) {
            return;
        }
        for (String rawLine : text.split("\\R")) {
            String line = collapseSpaces(rawLine);
            Matcher matcher = pattern.matcher(line);
            if (matcher.matches()) {
                FieldPathAccessor.setValue(invoiceDocument, fieldKey, matcher.group("value"),
                        resolveFieldSourceFormat(invoiceDocument), "regex-fallback");
                return;
            }
        }
    }

    private void setFieldIfBlank(InvoiceDocument invoiceDocument, String fieldKey, String text, Pattern pattern,
            String strategy) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue)) {
            return;
        }
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find() || matcher.group("value") == null) {
            return;
        }
        FieldPathAccessor.setValue(invoiceDocument, fieldKey, trimTrailingDelimiter(matcher.group("value")),
                resolveFieldSourceFormat(invoiceDocument), strategy);
    }

    private void setFieldIfBlank(InvoiceDocument invoiceDocument, String fieldKey, String value, String strategy) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue) || StringUtils.isBlank(value)) {
            return;
        }
        FieldPathAccessor.setValue(invoiceDocument, fieldKey, trimTrailingDelimiter(value),
                resolveFieldSourceFormat(invoiceDocument), strategy);
    }

    private void setFieldIfBlank(InvoiceDocument invoiceDocument, String fieldKey, String value, String strategy,
            String note) {
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        if (FieldPathAccessor.hasValue(currentValue) || StringUtils.isBlank(value)) {
            return;
        }
        if (FieldPathAccessor.setValue(invoiceDocument, fieldKey, trimTrailingDelimiter(value),
                resolveFieldSourceFormat(invoiceDocument), strategy)) {
            FieldPathAccessor.recordSource(invoiceDocument, fieldKey, resolveFieldSourceFormat(invoiceDocument),
                    strategy, note);
        }
    }

    private void setRemarkPairFromTextIfBlank(InvoiceDocument invoiceDocument, String text) {
        Matcher matcher = PAYEE_REVIEWER_PATTERN.matcher(text);
        if (matcher.find()) {
            setFieldIfBlank(invoiceDocument, "remarks.payee",
                    trimBeforeNextLabel(matcher.group("payee"), REVIEWER_LABELS), "regex-fallback");
            setFieldIfBlank(invoiceDocument, "remarks.reviewer",
                    trimTrailingDelimiter(matcher.group("reviewer")), "regex-fallback");
            return;
        }
        setFieldIfBlank(invoiceDocument, "remarks.payee",
                extractRemarkActorValue(text, PAYEE_LABELS, REVIEWER_LABELS), "regex-fallback");
        setFieldIfBlank(invoiceDocument, "remarks.reviewer",
                extractRemarkActorValue(text, REVIEWER_LABELS, List.of()), "regex-fallback");
    }

    private void preferRemarkPairFromSection(InvoiceDocument invoiceDocument, String text) {
        Matcher matcher = PAYEE_REVIEWER_PATTERN.matcher(text);
        String payee = "";
        String reviewer = "";
        if (matcher.find()) {
            payee = trimBeforeNextLabel(matcher.group("payee"), REVIEWER_LABELS);
            reviewer = trimTrailingDelimiter(matcher.group("reviewer"));
        }
        if (StringUtils.isBlank(payee)) {
            payee = extractRemarkActorValue(text, PAYEE_LABELS, REVIEWER_LABELS);
        }
        if (StringUtils.isBlank(reviewer)) {
            reviewer = extractRemarkActorValue(text, REVIEWER_LABELS, List.of());
        }
        preferRemarkSectionField(invoiceDocument, "remarks.payee", payee);
        preferRemarkSectionField(invoiceDocument, "remarks.reviewer", reviewer);
    }

    private String extractRemarkActorValue(String text, List<String> labels, List<String> nextLabels) {
        for (String rawLine : text.split("\\R")) {
            String line = collapseSpaces(rawLine);
            if (StringUtils.isBlank(line) || !containsAny(line, labels)) {
                continue;
            }
            String value = extractValueAfterLabel(line, labels);
            if (StringUtils.isBlank(value)) {
                continue;
            }
            if (!nextLabels.isEmpty() && containsAny(value, nextLabels)) {
                value = trimBeforeNextLabel(value, nextLabels);
            }
            value = trimTrailingDelimiter(value);
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return "";
    }

    private void preferRemarkSectionField(InvoiceDocument invoiceDocument, String fieldKey, String value) {
        String normalizedValue = trimTrailingDelimiter(value);
        if (StringUtils.isBlank(normalizedValue)) {
            return;
        }
        Object currentValue = FieldPathAccessor.getValue(invoiceDocument, fieldKey);
        InvoiceDocument.FieldSource currentSource = invoiceDocument.parseMetadata.fieldSources.get(fieldKey);
        if (!FieldPathAccessor.hasValue(currentValue)) {
            FieldPathAccessor.setValue(invoiceDocument, fieldKey, normalizedValue,
                    resolveFieldSourceFormat(invoiceDocument), "remark-section");
            return;
        }
        boolean weakerSource = currentSource != null
                && StringUtils.equalsAny(currentSource.strategy, "regex", "regex-fallback", "template-lines");
        if (weakerSource || StringUtils.equals(trimTrailingDelimiter(String.valueOf(currentValue)), normalizedValue)) {
            FieldPathAccessor.setValue(invoiceDocument, fieldKey, normalizedValue,
                    resolveFieldSourceFormat(invoiceDocument), "remark-section");
        }
    }

    private void parsePaymentInfos(InvoiceDocument invoiceDocument, String remarkText) {
        Matcher matcher = PAYMENT_INFO_PATTERN.matcher(remarkText);
        while (matcher.find()) {
            String paymentChannel = trimBeforeNextLabel(matcher.group("channel"), TRANSACTION_NUMBER_LABELS);
            String transactionNumber = trimTrailingDelimiter(matcher.group("number"));
            if (StringUtils.isBlank(invoiceDocument.remarks.paymentChannel)) {
                FieldPathAccessor.setValue(invoiceDocument, "remarks.paymentChannel", paymentChannel,
                        resolveFieldSourceFormat(invoiceDocument),
                        "remark-section");
            }
            if (StringUtils.isBlank(invoiceDocument.remarks.transactionNumber)) {
                FieldPathAccessor.setValue(invoiceDocument, "remarks.transactionNumber", transactionNumber,
                        resolveFieldSourceFormat(invoiceDocument),
                        "remark-section");
            }
            if (containsTransactionRecord(invoiceDocument, paymentChannel, transactionNumber)) {
                continue;
            }
            InvoiceDocument.TransactionRecord record = new InvoiceDocument.TransactionRecord();
            record.paymentChannel = paymentChannel;
            record.transactionNumber = transactionNumber;
            invoiceDocument.additionalInfo.transactionRecords.add(record);
        }
        if (!invoiceDocument.additionalInfo.transactionRecords.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "additionalInfo.transactionRecords",
                    resolveFieldSourceFormat(invoiceDocument),
                    "remark-section", "由备注区支付信息拆分得到");
        }
    }

    private void parseBankInfos(InvoiceDocument invoiceDocument, String remarkText) {
        Matcher matcher = BANK_INFO_PATTERN.matcher(remarkText);
        while (matcher.find()) {
            String partyMarker = matcher.group("party");
            String party = isBuyerBankMarker(partyMarker) ? "buyer" : "seller";
            String bankName = trimBeforeNextLabel(matcher.group("bank"), BANK_ACCOUNT_LABELS);
            String bankAccount = trimTrailingDelimiter(matcher.group("account"));
            if (containsBankInfo(invoiceDocument, party, bankName, bankAccount)) {
                continue;
            }

            InvoiceDocument.BankInfo bankInfo = new InvoiceDocument.BankInfo();
            bankInfo.party = party;
            bankInfo.bankName = bankName;
            bankInfo.bankAccount = bankAccount;
            invoiceDocument.remarks.bankInfos.add(bankInfo);

            if ("buyer".equals(party)) {
                if (StringUtils.isBlank(invoiceDocument.buyer.bankName)) {
                    FieldPathAccessor.setValue(invoiceDocument, "buyer.bankName", bankName,
                            resolveFieldSourceFormat(invoiceDocument),
                            "remark-section");
                }
                if (StringUtils.isBlank(invoiceDocument.buyer.bankAccount)) {
                    FieldPathAccessor.setValue(invoiceDocument, "buyer.bankAccount", bankAccount,
                            resolveFieldSourceFormat(invoiceDocument),
                            "remark-section");
                }
            } else {
                if (StringUtils.isBlank(invoiceDocument.seller.bankName)) {
                    FieldPathAccessor.setValue(invoiceDocument, "seller.bankName", bankName,
                            resolveFieldSourceFormat(invoiceDocument),
                            "remark-section");
                }
                if (StringUtils.isBlank(invoiceDocument.seller.bankAccount)) {
                    FieldPathAccessor.setValue(invoiceDocument, "seller.bankAccount", bankAccount,
                            resolveFieldSourceFormat(invoiceDocument),
                            "remark-section");
                }
            }
        }
        if (!invoiceDocument.remarks.bankInfos.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "remarks.bankInfos", resolveFieldSourceFormat(invoiceDocument),
                    "remark-section",
                    "由备注区银行信息拆分得到");
        }
    }

    private boolean containsTransactionRecord(InvoiceDocument invoiceDocument, String paymentChannel, String transactionNumber) {
        return invoiceDocument.additionalInfo.transactionRecords.stream()
                .anyMatch(record -> StringUtils.equals(record.paymentChannel, paymentChannel)
                        && StringUtils.equals(record.transactionNumber, transactionNumber));
    }

    private boolean containsBankInfo(InvoiceDocument invoiceDocument, String party, String bankName, String bankAccount) {
        return invoiceDocument.remarks.bankInfos.stream()
                .anyMatch(bankInfo -> StringUtils.equalsIgnoreCase(bankInfo.party, party)
                        && StringUtils.equals(bankInfo.bankName, bankName)
                        && StringUtils.equals(bankInfo.bankAccount, bankAccount));
    }

    private void normalizeStructuredRemarkFields(InvoiceDocument invoiceDocument) {
        invoiceDocument.remarks.payee = trimTrailingDelimiter(invoiceDocument.remarks.payee);
        invoiceDocument.remarks.reviewer = trimTrailingDelimiter(invoiceDocument.remarks.reviewer);
        invoiceDocument.remarks.paymentChannel = trimTrailingDelimiter(invoiceDocument.remarks.paymentChannel);
        invoiceDocument.remarks.transactionNumber = trimTrailingDelimiter(invoiceDocument.remarks.transactionNumber);
        if (containsAny(invoiceDocument.remarks.payee, REVIEWER_LABELS)) {
            String rawValue = invoiceDocument.remarks.payee;
            invoiceDocument.remarks.payee = trimBeforeNextLabel(rawValue, REVIEWER_LABELS);
            if (StringUtils.isBlank(invoiceDocument.remarks.reviewer)) {
                invoiceDocument.remarks.reviewer = extractValueAfterLabel(rawValue, REVIEWER_LABELS);
            }
        }
        if (containsAny(invoiceDocument.remarks.paymentChannel, TRANSACTION_NUMBER_LABELS)) {
            String rawValue = invoiceDocument.remarks.paymentChannel;
            invoiceDocument.remarks.paymentChannel = trimBeforeNextLabel(rawValue, TRANSACTION_NUMBER_LABELS);
            if (StringUtils.isBlank(invoiceDocument.remarks.transactionNumber)) {
                invoiceDocument.remarks.transactionNumber = extractValueAfterLabel(rawValue, TRANSACTION_NUMBER_LABELS);
            }
        }
        normalizePartyBankInfo(invoiceDocument, "buyer");
        normalizePartyBankInfo(invoiceDocument, "seller");
    }

    private void normalizePartyBankInfo(InvoiceDocument invoiceDocument, String party) {
        InvoiceDocument.BankInfo bankInfo = invoiceDocument.remarks.bankInfos.stream()
                .filter(item -> party.equalsIgnoreCase(item.party))
                .findFirst()
                .orElse(null);
        if (bankInfo == null || !containsAny(bankInfo.bankName, BANK_ACCOUNT_LABELS)) {
            return;
        }

        String rawValue = bankInfo.bankName;
        bankInfo.bankName = trimBeforeNextLabel(rawValue, BANK_ACCOUNT_LABELS);
        if (StringUtils.isBlank(bankInfo.bankAccount)) {
            bankInfo.bankAccount = extractValueAfterLabel(rawValue, BANK_ACCOUNT_LABELS);
        }
    }

    private boolean isBuyerBankMarker(String value) {
        return StringUtils.contains(value, "购")
                || StringUtils.contains(value, "买")
                || StringUtils.containsIgnoreCase(value, "buyer");
    }

    private String trimBeforeNextLabel(String value, List<String> labels) {
        return trimBeforeNextLabel(value, labels.toArray(String[]::new));
    }

    private String trimBeforeNextLabel(String value, String... labels) {
        String normalized = collapseSpaces(value);
        int cutIndex = normalized.length();
        for (String label : labels) {
            int index = normalized.indexOf(label);
            if (index >= 0 && index < cutIndex) {
                cutIndex = index;
            }
        }
        return trimTrailingDelimiter(normalized.substring(0, cutIndex));
    }

    private String trimTrailingDelimiter(String value) {
        return collapseSpaces(value).replaceFirst("[;；,，\\s]+$", "").trim();
    }

    private String extractValueAfterLabel(String value, List<String> labels) {
        return extractValueAfterLabel(value, labels.toArray(String[]::new));
    }

    private String extractValueAfterLabel(String value, String... labels) {
        String normalized = collapseSpaces(value);
        for (String label : labels) {
            int index = normalized.indexOf(label);
            if (index < 0) {
                continue;
            }
            String tail = normalized.substring(index + label.length()).replaceFirst("^[:：]\\s*", "");
            return trimTrailingDelimiter(tail);
        }
        return "";
    }

    private boolean containsAny(String text, List<String> keywords) {
        if (text == null) {
            return false;
        }
        return keywords.stream().anyMatch(text::contains);
    }

    private SourceFormat resolveFieldSourceFormat(InvoiceDocument invoiceDocument) {
        if (invoiceDocument == null || StringUtils.isBlank(invoiceDocument.parseMetadata.sourceFormat)) {
            return SourceFormat.PDF;
        }
        try {
            return SourceFormat.valueOf(invoiceDocument.parseMetadata.sourceFormat);
        } catch (IllegalArgumentException ex) {
            return SourceFormat.PDF;
        }
    }

    private String collapseSpaces(String value) {
        return TextNormalizationSupport.collapseWhitespace(value);
    }

    private List<String> pageTextLines(PdfPageLayoutExtractor.PageSnapshot pageSnapshot) {
        if (pageSnapshot == null) {
            return List.of();
        }
        synchronized (pageTextLinesCache) {
            return pageTextLinesCache.computeIfAbsent(pageSnapshot, snapshot -> List.copyOf(splitLines(snapshot.text)));
        }
    }

    private final class LazyPageSnapshotContext {
        private final Supplier<List<PdfPageLayoutExtractor.PageSnapshot>> pageSnapshotsSupplier;
        private List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots;
        private List<String> lines;

        private LazyPageSnapshotContext(Supplier<List<PdfPageLayoutExtractor.PageSnapshot>> pageSnapshotsSupplier) {
            this.pageSnapshotsSupplier = pageSnapshotsSupplier;
        }

        private List<PdfPageLayoutExtractor.PageSnapshot> pageSnapshots() {
            if (pageSnapshots == null) {
                List<PdfPageLayoutExtractor.PageSnapshot> snapshots =
                        pageSnapshotsSupplier == null ? List.of() : pageSnapshotsSupplier.get();
                pageSnapshots = snapshots == null ? List.of() : List.copyOf(snapshots);
            }
            return pageSnapshots;
        }

        private List<String> lines() {
            if (lines == null) {
                lines = pageSnapshots().stream()
                        .flatMap(pageSnapshot -> pageTextLines(pageSnapshot).stream())
                        .toList();
            }
            return lines;
        }
    }

    private static final class MedicalPageDetection {
        private final boolean pageMatched;
        private final PdfPageLayoutExtractor.PositionedLine headerLine;

        private MedicalPageDetection(boolean pageMatched, PdfPageLayoutExtractor.PositionedLine headerLine) {
            this.pageMatched = pageMatched;
            this.headerLine = headerLine;
        }
    }

    private static final class LineItemParseOutcome {
        private final String strategy;
        private final String description;

        private LineItemParseOutcome(String strategy, String description) {
            this.strategy = strategy;
            this.description = description;
        }

        private static LineItemParseOutcome none() {
            return new LineItemParseOutcome("template-lines", null);
        }

        private static LineItemParseOutcome templateLines() {
            return new LineItemParseOutcome("template-lines", "由票面文本行解析得到");
        }

        private static LineItemParseOutcome layoutTable() {
            return new LineItemParseOutcome("layout-table", "由布局表格区域解析得到");
        }

        private static LineItemParseOutcome layoutRegion() {
            return new LineItemParseOutcome("layout-region", "由布局区域解析得到");
        }
    }

    private enum LineItemLayout {
        STANDARD,
        FREIGHT_PROJECT,
        PASSENGER_PROJECT
    }

    private static class ConstructionServiceLine {
        private InvoiceDocument.LineItem lineItem;
        private String occurredSite;
        private String itemName;
    }

    private static class FreightDetail {
        private String departure;
        private String destination;
        private String typeOfTransportationMeans;
        private String transportationMeansNo;
        private String nameOfGoodsTransported;
    }

    private static class OutpatientInvoiceDetailsRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> costDetailsKeywords;
        private final List<String> unitKeywords;
        private final List<String> quantityKeywords;
        private final List<String> amountKeywords;
        private final List<String> taxKeywords;
        private final List<String> otherKeywords;

        private OutpatientInvoiceDetailsRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> costDetailsKeywords,
                List<String> unitKeywords,
                List<String> quantityKeywords,
                List<String> amountKeywords,
                List<String> taxKeywords,
                List<String> otherKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.costDetailsKeywords = costDetailsKeywords;
            this.unitKeywords = unitKeywords;
            this.quantityKeywords = quantityKeywords;
            this.amountKeywords = amountKeywords;
            this.taxKeywords = taxKeywords;
            this.otherKeywords = otherKeywords;
        }
    }

    private static class OutpatientInvoiceDetailColumns {
        private final float costDetailsStart;
        private final float unitStart;
        private final float quantityStart;
        private final float amountStart;
        private final float taxStart;
        private final float otherStart;

        private OutpatientInvoiceDetailColumns(float costDetailsStart, float unitStart, float quantityStart,
                float amountStart, float taxStart, float otherStart) {
            this.costDetailsStart = costDetailsStart;
            this.unitStart = unitStart;
            this.quantityStart = quantityStart;
            this.amountStart = amountStart;
            this.taxStart = taxStart;
            this.otherStart = otherStart;
        }
    }

    private static class OutpatientProvinceCustomRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> nameKeywords;
        private final List<String> contentKeywords;

        private OutpatientProvinceCustomRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> nameKeywords,
                List<String> contentKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.nameKeywords = nameKeywords;
            this.contentKeywords = contentKeywords;
        }
    }

    private static class OutpatientProvinceCustomColumns {
        private final float nameStart;
        private final float contentStart;

        private OutpatientProvinceCustomColumns(float nameStart, float contentStart) {
            this.nameStart = nameStart;
            this.contentStart = contentStart;
        }
    }

    private static class OutpatientOtherDetailsRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> otherKeywords;
        private final List<String> costDetailsKeywords;
        private final List<String> miisCodeKeywords;

        private OutpatientOtherDetailsRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> otherKeywords,
                List<String> costDetailsKeywords,
                List<String> miisCodeKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.otherKeywords = otherKeywords;
            this.costDetailsKeywords = costDetailsKeywords;
            this.miisCodeKeywords = miisCodeKeywords;
        }
    }

    private static class OutpatientOtherDetailsColumns {
        private final float otherStart;
        private final float costDetailsStart;
        private final float miisCodeStart;

        private OutpatientOtherDetailsColumns(float otherStart, float costDetailsStart, float miisCodeStart) {
            this.otherStart = otherStart;
            this.costDetailsStart = costDetailsStart;
            this.miisCodeStart = miisCodeStart;
        }
    }

    private static class InpatientInvoiceDetailsRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> secondItemNameKeywords;
        private final List<String> firstAmountKeywords;
        private final List<String> firstTaxKeywords;
        private final List<String> firstRemarkKeywords;
        private final List<String> secondAmountKeywords;
        private final List<String> secondTaxKeywords;
        private final List<String> secondRemarkKeywords;

        private InpatientInvoiceDetailsRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> secondItemNameKeywords,
                List<String> firstAmountKeywords,
                List<String> firstTaxKeywords,
                List<String> firstRemarkKeywords,
                List<String> secondAmountKeywords,
                List<String> secondTaxKeywords,
                List<String> secondRemarkKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.secondItemNameKeywords = secondItemNameKeywords;
            this.firstAmountKeywords = firstAmountKeywords;
            this.firstTaxKeywords = firstTaxKeywords;
            this.firstRemarkKeywords = firstRemarkKeywords;
            this.secondAmountKeywords = secondAmountKeywords;
            this.secondTaxKeywords = secondTaxKeywords;
            this.secondRemarkKeywords = secondRemarkKeywords;
        }
    }

    private static class InpatientInvoiceDetailColumns {
        private final float firstAmountStart;
        private final float firstTaxStart;
        private final float firstRemarkStart;
        private final float secondItemStart;
        private final float secondAmountStart;
        private final float secondTaxStart;
        private final float secondRemarkStart;

        private InpatientInvoiceDetailColumns(float firstAmountStart, float firstTaxStart, float firstRemarkStart,
                float secondItemStart, float secondAmountStart, float secondTaxStart, float secondRemarkStart) {
            this.firstAmountStart = firstAmountStart;
            this.firstTaxStart = firstTaxStart;
            this.firstRemarkStart = firstRemarkStart;
            this.secondItemStart = secondItemStart;
            this.secondAmountStart = secondAmountStart;
            this.secondTaxStart = secondTaxStart;
            this.secondRemarkStart = secondRemarkStart;
        }
    }

    private static class InpatientOtherDetailsRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> remarkKeywords;

        private InpatientOtherDetailsRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> remarkKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.remarkKeywords = remarkKeywords;
        }
    }

    private static class InpatientOtherDetailsColumns {
        private final float remarkStart;

        private InpatientOtherDetailsColumns(float remarkStart) {
            this.remarkStart = remarkStart;
        }
    }

    private static class MedicalFeeListRegionConfig {
        private final List<SpecAssetModels.AnchorDefinition> pageAnchors;
        private final List<SpecAssetModels.AnchorDefinition> headerAnchors;
        private final List<SpecAssetModels.AnchorDefinition> footerAnchors;
        private final List<String> quantityKeywords;
        private final List<String> amountKeywords;
        private final List<String> taxKeywords;
        private final List<String> remarkKeywords;

        private MedicalFeeListRegionConfig(List<SpecAssetModels.AnchorDefinition> pageAnchors,
                List<SpecAssetModels.AnchorDefinition> headerAnchors,
                List<SpecAssetModels.AnchorDefinition> footerAnchors,
                List<String> quantityKeywords,
                List<String> amountKeywords,
                List<String> taxKeywords,
                List<String> remarkKeywords) {
            this.pageAnchors = pageAnchors;
            this.headerAnchors = headerAnchors;
            this.footerAnchors = footerAnchors;
            this.quantityKeywords = quantityKeywords;
            this.amountKeywords = amountKeywords;
            this.taxKeywords = taxKeywords;
            this.remarkKeywords = remarkKeywords;
        }
    }

    private static class MedicalFeeListColumns {
        private final float quantityStart;
        private final float amountStart;
        private final float taxStart;
        private final float remarkStart;

        private MedicalFeeListColumns(float quantityStart, float amountStart, float taxStart, float remarkStart) {
            this.quantityStart = quantityStart;
            this.amountStart = amountStart;
            this.taxStart = taxStart;
            this.remarkStart = remarkStart;
        }
    }

    private static class QuantityAndUnit {
        private int segmentStartIndex;
        private String display;
        private String quantityValueDisplay;
        private BigDecimal quantity;
        private String unit;
    }
}

