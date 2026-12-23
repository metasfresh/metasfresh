@from:cucumber
@allure.label.epic:E0292_EDI
@allure.label.feature:F00359_EDI_INVOICE_JSON
@F00359
@ghActions:run_on_executor3
Feature: EDI INVOIC JSON with allowances and charges listed in the header
## F00359: EDI INVOIC JSON
##
## - Bonus and surcharge lines of an invoice are listed in the header list AllowancesAndCharges, not in Lines.
## - A percentage bonus states its percentage and base amount; a fixed amount states neither.
## - A line discount stays on its line (price before discount and discount percentage).
## - Contract of the central partner (billed for the store partner's orders): 3 % on goods + 0,6 % on goods packed in cartons.
## - Taxes are document-level: goods 7 %, packing material and carton bonus 19 %.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And metasfresh has date and time 2026-07-01T09:00:00+02:00[Europe/Berlin]
    And temporarily set sys config boolean value true for sys config "de.metas.order.C_Order_CreatePOFromSOs.CreateDropshipPO"
    And set project type Sales/Purchase Order to inactive

    And metasfresh contains M_PricingSystems
      | Identifier    |
      | pricingSystem |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx |
      | pl_sales   | pricingSystem      | DE           | EUR           | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | plv_sales  | pl_sales       |

    And metasfresh contains C_TaxCategory
      | Identifier    |
      | tax7Category  |
      | tax19Category |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | IsDocumentLevel |
      | tax7       | tax7Category     | 7    | DE                       | DE                        | Y               |
      | tax19      | tax19Category    | 19   | DE                       | DE                        | Y               |

    And metasfresh contains C_Location:
      | C_Location_ID.Identifier | CountryCode | OPT.Address1    | OPT.Postal | OPT.City    |
      | loc_store                | DE          | storeStreet 1   | 85080      | storeCity   |
      | loc_central              | DE          | centralStreet 2 | 22297      | centralCity |
      | loc_warehouse            | DE          | depotStreet 3   | 88045      | depotCity   |
    # fixedBP has no contract and is billed itself
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer | IsVendor | M_PricingSystem_ID | InvoiceRule | REST.Context.Name | REST.Context.Value |
      | store      | Y          | N        | pricingSystem      | D           | storeName         | storeValue         |
      | central    | Y          | N        | pricingSystem      | D           | centralName       | centralValue       |
      | depotOwner | N          | N        | pricingSystem      |             | depotName         | depotValue         |
      | fixedBP    | Y          | N        | pricingSystem      | D           | fixedName         | fixedValue         |
    And metasfresh contains C_BPartner_Locations:
      | Identifier | GLN           | C_BPartner_ID | OPT.C_Location_ID.Identifier | IsShipTo | IsBillTo | IsShipToDefault | IsBillToDefault | OPT.BPartnerName |
      | storeLoc   | 4300003443314 | store         | loc_store                    | true     | true     | true            | true            | storeSiteName    |
      | centralLoc | 4300003443321 | central       | loc_central                  | true     | true     | true            | true            | centralSiteName  |
      | depotLoc   | 4300003443345 | depotOwner    | loc_warehouse                | true     | true     | true            | true            | depotSiteName    |
      | fixedLoc   | 4300000000052 | fixedBP       | loc_store                    | true     | true     | true            | true            | storeSiteName    |
    And metasfresh contains M_Warehouse:
      | Identifier    | C_BPartner_ID | C_BPartner_Location_ID |
      | mainWarehouse | depotOwner    | depotLoc               |

    And metasfresh contains M_Product_Category:
      | Identifier     | Name                 | Value              | M_Product_Category_Parent_ID |
      | goods_cat      | Goods S34433AC       | GoodsS34433AC      |                              |
      | packaging_cat  | Packaging S34433AC   | PackagingS34433AC  |                              |
      | carton_cat     | Cartons S34433AC     | CartonsS34433AC    | packaging_cat                |
      | carton_sub_cat | Cartons Sub S34433AC | CartonsSubS34433AC | carton_cat                   |
      | crate_cat      | Crates S34433AC      | CratesS34433AC     | packaging_cat                |
    # not stocked: shipments need no inventory
    And metasfresh contains M_Products:
      | Identifier      | M_Product_Category_ID | IsStocked | AllowanceChargeServiceCode | REST.Context.Value  | REST.Context.Name  |
      | goodsA          | goods_cat             | false     |                            | goodsAValue         | goodsAName         |
      | goodsB          | goods_cat             | false     |                            | goodsBValue         | goodsBName         |
      | goodsC          | goods_cat             | false     |                            | goodsCValue         | goodsCName         |
      | discountGoods   | goods_cat             | false     | DI                         | discountGoodsValue  | discountGoodsName  |
      | discountCarton  | goods_cat             | false     | DI                         | discountCartonValue | discountCartonName |
      | cartonProduct10 | carton_cat            | false     |                            | carton10Value       | carton10Name       |
      | cartonProduct12 | carton_sub_cat        | false     |                            | carton12Value       | carton12Name       |
      | crateProduct    | crate_cat             | false     |                            | crateValue          | crateName          |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID    | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_sales              | goodsA          | 1.20     | PCE      | tax7Category     |
      | plv_sales              | goodsB          | 1.10     | PCE      | tax7Category     |
      | plv_sales              | goodsC          | 1.40     | PCE      | tax7Category     |
      | plv_sales              | discountGoods   | 1.00     | PCE      | tax7Category     |
      | plv_sales              | discountCarton  | 1.00     | PCE      | tax19Category    |
      | plv_sales              | cartonProduct10 | 0.00     | PCE      | tax19Category    |
      | plv_sales              | cartonProduct12 | 0.00     | PCE      | tax19Category    |
      | plv_sales              | crateProduct    | 0.00     | PCE      | tax19Category    |

    And metasfresh contains M_HU_PackingMaterial:
      | Identifier | M_Product_ID    | IsInvoiceable |
      | pmCarton10 | cartonProduct10 | Y             |
      | pmCarton12 | cartonProduct12 | Y             |
      | pmCrate    | crateProduct    | Y             |
    And metasfresh contains M_HU_PI:
      | Identifier |
      | piCarton10 |
      | piCrate    |
      | piCarton12 |
    And metasfresh contains M_HU_PI_Version:
      | Identifier  | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | piCarton10V | piCarton10 | TU          | Y         |
      | piCrateV    | piCrate    | TU          | Y         |
      | piCarton12V | piCarton12 | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | Identifier     | M_HU_PI_Version_ID | Qty | ItemType | M_HU_PackingMaterial_ID |
      | piCarton10Item | piCarton10V        | 10  | PM       | pmCarton10              |
      | piCrateItem    | piCrateV           | 10  | PM       | pmCrate                 |
      | piCarton12Item | piCarton12V        | 10  | PM       | pmCarton12              |
    And metasfresh contains M_HU_PI_Item_Product:
      | Identifier  | M_HU_PI_Item_ID | M_Product_ID | Qty |
      | pipCarton10 | piCarton10Item  | goodsA       | 10  |
      | pipCrate    | piCrateItem     | goodsB       | 10  |
      | pipCarton12 | piCarton12Item  | goodsC       | 12  |

    And load C_DocType:
      | DocBaseType | DocSubType | C_DocType_ID      |
      | SOO         | SO         | docTypeSalesOrder |
    And metasfresh contains C_Flatrate_Transition:
      | Identifier   | TermDuration | TermDurationUnit | TermOfNotice | TermOfNoticeUnit | ExtensionType | EnsurePeriodsForYears |
      | zeroDurTrans | 0            | day              | 0            | day              | EO            | 2026,2027             |
    And metasfresh contains C_CompensationGroup_Schema:
      | Identifier  | Name                                     | IsAdditive |
      | bonusSchema | INVOIC allowances Goods 3% + Carton 0,6% | true       |
    And metasfresh contains C_CompensationGroup_SchemaLine:
      | Identifier      | SeqNo | C_CompensationGroup_Schema_ID | M_Product_ID   | CompleteOrderDiscount | M_Product_Category_ID | M_Product_Category_PackingMaterial_ID |
      | bonusLineGoods  | 10    | bonusSchema                   | discountGoods  | 3                     | goods_cat             |                                       |
      | bonusLineCarton | 20    | bonusSchema                   | discountCarton | 0.6                   | goods_cat             | carton_cat                            |
    And metasfresh contains C_CompensationGroup_ContractSettings:
      | Identifier    | Name                       | C_CompensationGroup_Schema_ID |
      | bonusSettings | INVOIC allowances settings | bonusSchema                   |
    And metasfresh contains C_CompensationGroup_ContractSettings_DocType:
      | C_CompensationGroup_ContractSettings_ID | C_DocType_ID      |
      | bonusSettings                           | docTypeSalesOrder |
    And metasfresh contains C_Flatrate_Conditions:
      | Identifier      | Type_Conditions   | OPT.C_Flatrate_Transition_ID.Identifier | OPT.C_CompensationGroup_ContractSettings_ID.Identifier |
      | bonusConditions | CompensationGroup | zeroDurTrans                            | bonusSettings                                          |
    And metasfresh contains C_Flatrate_Terms:
      | Identifier | C_Flatrate_Conditions_ID.Identifier | Bill_BPartner_ID.Identifier | StartDate  | EndDate    | OPT.DocStatus | OPT.Processed |
      | bonusTerm  | bonusConditions                     | central                     | 2026-06-15 | 2026-12-31 | DR            | false         |
    And the C_Flatrate_Term identified by bonusTerm is completed

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_FULL
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: fully shipped and invoiced order: both contract bonuses are header allowances with percentage and base
    # - Goods: A 600 x 1,20 (cartons of 10), B 400 x 1,10 (crates of 10), C 360 x 1,40 (cartons of 12).
    # - Packing material lines come from the shipment: 60 cartons, 40 crates, 30 cartons, all 0,00.
    # - Bonus: 3 % of 1664,00 = 49,92 (7 %); 0,6 % of the carton goods 1224,00 = 7,34 (19 %).
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference |
      | salesOrder | true    | store         | storeLoc               | centralLoc                      | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-FULL |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_goodsA  | salesOrder | goodsA       | 600        | pipCarton10             |
      | ol_goodsB  | salesOrder | goodsB       | 400        | pipCrate                |
      | ol_goodsC  | salesOrder | goodsC       | 360        | pipCarton12             |
    When the order identified by salesOrder is completed

    Then validate the created order lines
      | C_OrderLine_ID | C_Order_ID | M_Product_ID   | QtyOrdered | IsGroupCompensationLine | price  | C_Flatrate_Term_ID |
      | ol_goodsBonus  | salesOrder | discountGoods  | 1          | true                    | -49.92 | bonusTerm          |
      | ol_cartonBonus | salesOrder | discountCarton | 1          | true                    | -7.34  | bonusTerm          |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier     | C_OrderLine_ID | IsToRecompute |
      | ss_goodsA      | ol_goodsA      | N             |
      | ss_goodsB      | ol_goodsB      | N             |
      | ss_goodsC      | ol_goodsC      | N             |
      | ss_goodsBonus  | ol_goodsBonus  | N             |
      | ss_cartonBonus | ol_cartonBonus | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsA             |
      | ss_goodsB             |
      | ss_goodsC             |
      | ss_goodsBonus         |
      | ss_cartonBonus        |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsA             | shipment   |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton10_line  | shipment   | cartonProduct10 | 60          |
      | crate_line     | shipment   | crateProduct    | 40          |
      | carton12_line  | shipment   | cartonProduct12 | 30          |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsA      | ic_goodsA              |
      | ol_goodsB      | ic_goodsB              |
      | ol_goodsC      | ic_goodsC              |
      | ol_goodsBonus  | ic_goodsBonus          |
      | ol_cartonBonus | ic_cartonBonus         |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton10          | carton10_line  |
      | ic_pmCrate             | crate_line     |
      | ic_pmCarton12          | carton12_line  |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule |
      | ic_goodsA              | Y                     |
      | ic_goodsB              | Y                     |
      | ic_goodsC              | Y                     |
      | ic_goodsBonus          | Y                     |
      | ic_cartonBonus         | Y                     |
      | ic_pmCarton10          | Y                     |
      | ic_pmCrate             | Y                     |
      | ic_pmCarton12          | Y                     |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoice      | ic_goodsA              |
    And validate invoice lines for invoice:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il_goodsA        | goodsA          | 600         | 720        | null                        | null                     |
      | il_goodsB        | goodsB          | 400         | 440        | null                        | null                     |
      | il_goodsC        | goodsC          | 360         | 504        | null                        | null                     |
      | il_goodsBonus    | discountGoods   | 1           | -49.92     | 3                           | 1664                     |
      | il_cartonBonus   | discountCarton  | 1           | -7.34      | 0.6                         | 1224                     |
      | il_carton10      | cartonProduct10 | 60          | 0          | null                        | null                     |
      | il_crate         | crateProduct    | 40          | 0          | null                        | null                     |
      | il_carton12      | cartonProduct12 | 30          | 0          | null                        | null                     |
    And the ID and document number of invoice invoice are stored in the REST context as invoice_ID and invoiceDocNo
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoice_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first (10, 20, 30), then the bonus lines in schema line order (40, 50).
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoice_ID@,
      "Invoice_DocumentNo": "@invoiceDocNo@",
      "Invoice_TotalLines": 1664,
      "Invoice_TotalAllowancesCharges": -57.26,
      "Invoice_TotalVATBaseAmt": 1606.74,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 3,
          "AllowanceCharge_BaseAmt": 1664,
          "Invoice_Line": 40,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -3.49,
          "AllowanceCharge_Amt": -49.92
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 0.6,
          "AllowanceCharge_BaseAmt": 1224,
          "Invoice_Line": 50,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -1.39,
          "AllowanceCharge_Amt": -7.34
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": 440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsCValue@",
          "NetAmt": 504,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.4,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton12Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 1614.08,
          "TotalLinesAmt": 1664,
          "TotalAllowancesChargesAmt": -49.92
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": -7.34,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": -7.34
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_FIXED
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: fixed-amount rebate: header allowance with service code RAA and without percentage and base
    # - Partner without a contract; goods A 100 x 1,20 without packing instruction, so no packing material line.
    # - Rebate of 5,00 typed as a fixed amount on the order's compensation group.
    Given metasfresh contains M_Products:
      | Identifier | M_Product_Category_ID | IsStocked | GroupCompensationType | GroupCompensationAmtType | AllowanceChargeServiceCode | REST.Context.Value | REST.Context.Name |
      | rebate     | goods_cat             | false     | D                     | Q                        | RAA                        | rebateValue        | rebateName        |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_sales              | rebate       | 1.00     | PCE      | tax7Category     |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference  |
      | salesOrder | true    | fixedBP       | fixedLoc               | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-FIXED |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_goodsA  | salesOrder | goodsA       | 100        | null                    |
    And create compensation group from order lines:
      | C_OrderLine_ID | M_Product_ID | Name         | CompensationLine | GroupCompensationAmtType | PriceEntered |
      | ol_goodsA      | rebate       | Fixed rebate | ol_rebate        | Q                        | -5           |
    When the order identified by salesOrder is completed

    Then after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | ss_goodsA  | ol_goodsA      | N             |
      | ss_rebate  | ol_rebate      | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsA             |
      | ss_rebate             |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsA             | shipment   |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsA      | ic_goodsA              |
      | ol_rebate      | ic_rebate              |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule |
      | ic_goodsA              | Y                     |
      | ic_rebate              | Y                     |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoice      | ic_goodsA              |
    And validate invoice lines for invoice:
      | C_InvoiceLine_ID | M_Product_ID | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il_goodsA        | goodsA       | 100         | 120        | null                        | null                     |
      | il_rebate        | rebate       | 1           | -5         | null                        | null                     |
    And the ID and document number of invoice invoice are stored in the REST context as invoice_ID and invoiceDocNo
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoice_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods line first (10), then the rebate line (20).
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoice_ID@,
      "Invoice_DocumentNo": "@invoiceDocNo@",
      "Invoice_TotalLines": 120,
      "Invoice_TotalAllowancesCharges": -5,
      "Invoice_TotalVATBaseAmt": 115,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "RAA",
          "AllowanceCharge_Percent": null,
          "AllowanceCharge_BaseAmt": null,
          "Invoice_Line": 20,
          "Product_Supplier_ProductNo": "@rebateValue@",
          "Product_Name": "@rebateName@",
          "Tax_Percent": 7,
          "Tax_Amount": -0.35,
          "AllowanceCharge_Amt": -5
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 120.0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 115.0,
          "TotalLinesAmt": 120,
          "TotalAllowancesChargesAmt": -5
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_DISCOUNT
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: line discount: stays on its line with the price before discount, no header allowance
    # - Goods D 10 x 10,00, discount of 10 % set on the invoice candidate.
    Given metasfresh contains M_Products:
      | Identifier | M_Product_Category_ID | IsStocked | REST.Context.Value | REST.Context.Name |
      | goodsD     | goods_cat             | false     | goodsDValue        | goodsDName        |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_sales              | goodsD       | 10.00    | PCE      | tax7Category     |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference     |
      | salesOrder | true    | fixedBP       | fixedLoc               | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-DISCOUNT |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol_goodsD  | salesOrder | goodsD       | 10         |
    When the order identified by salesOrder is completed

    Then after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | ss_goodsD  | ol_goodsD      | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsD             |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsD             | shipment   |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsD      | ic_goodsD              |
    And update invoice candidates
      | C_Invoice_Candidate_ID | Discount_Override |
      | ic_goodsD              | 10                |
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsD              |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule |
      | ic_goodsD              | Y                     |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoice      | ic_goodsD              |
    And validate invoice lines for invoice:
      | C_InvoiceLine_ID | M_Product_ID | QtyInvoiced | PriceEntered | Discount | PriceActual |
      | il_goodsD        | goodsD       | 10          | 10           | 10       | 9           |
    And the ID and document number of invoice invoice are stored in the REST context as invoice_ID and invoiceDocNo
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoice_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoice_ID@,
      "Invoice_DocumentNo": "@invoiceDocNo@",
      "Invoice_TotalLines": 90,
      "Invoice_TotalAllowancesCharges": 0,
      "Invoice_TotalVATBaseAmt": 90,
      "AllowancesAndCharges": [],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsDValue@",
          "NetAmt": 90,
          "Line_Type": "Item",
          "PricePerUnit": 9,
          "PricePerUnit_BeforeDiscount": 10,
          "Discount_Percent": 10
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 90,
          "TotalLinesAmt": 90,
          "TotalAllowancesChargesAmt": 0
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_COPY
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: a copied product keeps the EDI service code
    Given metasfresh contains M_Products:
      | Identifier      | M_Product_Category_ID | IsStocked | AllowanceChargeServiceCode |
      | bonusCopySource | goods_cat             | false     | DI                         |
    When the M_Product identified by bonusCopySource is copied with details as bonusCopy
    Then M_Product is verified:
      | M_Product_ID | AllowanceChargeServiceCode |
      | bonusCopy    | DI                         |

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_PART
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: partial invoices: each carries both bonuses on the goods it invoices; the credit memo of the first one states no percentage and base
    # - Same order as the full invoice. First delivery: A, B and both bonus lines. Second delivery: C.
    # - First invoice: 3 % of 1160,00 = 34,80; 0,6 % of the carton goods 720,00 = 4,32.
    # - Second invoice: 3 % of 504,00 = 15,12; 0,6 % of 504,00 = 3,02.
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference |
      | salesOrder | true    | store         | storeLoc               | centralLoc                      | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-PART |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_goodsA  | salesOrder | goodsA       | 600        | pipCarton10             |
      | ol_goodsB  | salesOrder | goodsB       | 400        | pipCrate                |
      | ol_goodsC  | salesOrder | goodsC       | 360        | pipCarton12             |
    When the order identified by salesOrder is completed

    Then validate the created order lines
      | C_OrderLine_ID | C_Order_ID | M_Product_ID   | QtyOrdered | IsGroupCompensationLine | price  | C_Flatrate_Term_ID |
      | ol_goodsBonus  | salesOrder | discountGoods  | 1          | true                    | -49.92 | bonusTerm          |
      | ol_cartonBonus | salesOrder | discountCarton | 1          | true                    | -7.34  | bonusTerm          |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier     | C_OrderLine_ID | IsToRecompute |
      | ss_goodsA      | ol_goodsA      | N             |
      | ss_goodsB      | ol_goodsB      | N             |
      | ss_goodsC      | ol_goodsC      | N             |
      | ss_goodsBonus  | ol_goodsBonus  | N             |
      | ss_cartonBonus | ol_cartonBonus | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsA             |
      | ss_goodsB             |
      | ss_goodsBonus         |
      | ss_cartonBonus        |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsA             | shipment1  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton10_line  | shipment1  | cartonProduct10 | 60          |
      | crate_line     | shipment1  | crateProduct    | 40          |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsA      | ic_goodsA              |
      | ol_goodsB      | ic_goodsB              |
      | ol_goodsC      | ic_goodsC              |
      | ol_goodsBonus  | ic_goodsBonus          |
      | ol_cartonBonus | ic_cartonBonus         |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton10          | carton10_line  |
      | ic_pmCrate             | crate_line     |
    # invoicing demands all goods and bonus candidates of the group; a candidate with nothing to invoice keeps QtyInvoiced 0
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsA              |
      | ic_goodsB              |
      | ic_goodsC              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsA              | 720             |
      | ic_goodsB              | 440             |
      | ic_goodsC              | 0               |
      | ic_goodsBonus          | -34.8           |
      | ic_cartonBonus         | -4.32           |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 0           |
      | ic_goodsBonus          | Y                     | 1           |
      | ic_cartonBonus         | Y                     | 1           |
      | ic_pmCarton10          | Y                     | 60          |
      | ic_pmCrate             | Y                     | 40          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoicePart1 | ic_goodsA              |
    And validate invoice lines for invoicePart1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il1_goodsA       | goodsA          | 600         | 720        | null                        | null                     |
      | il1_goodsB       | goodsB          | 400         | 440        | null                        | null                     |
      | il1_goodsBonus   | discountGoods   | 1           | -34.8      | 3                           | 1160                     |
      | il1_cartonBonus  | discountCarton  | 1           | -4.32      | 0.6                         | 720                      |
      | il1_carton10     | cartonProduct10 | 60          | 0          | null                        | null                     |
      | il1_crate        | crateProduct    | 40          | 0          | null                        | null                     |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    And the ID and document number of invoice invoicePart1 are stored in the REST context as invoicePart1_ID and invoicePart1DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoicePart1_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoicePart1_ID@,
      "Invoice_DocumentNo": "@invoicePart1DocNo@",
      "Invoice_TotalLines": 1160,
      "Invoice_TotalAllowancesCharges": -39.12,
      "Invoice_TotalVATBaseAmt": 1120.88,
      "Invoice_TotalLinesWithSurchargeAmt": 1160,
      "Invoice_GrandTotal": 1198.82,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 3,
          "AllowanceCharge_BaseAmt": 1160,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -2.44,
          "AllowanceCharge_Amt": -34.8
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 0.6,
          "AllowanceCharge_BaseAmt": 720,
          "Invoice_Line": 40,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -0.82,
          "AllowanceCharge_Amt": -4.32
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": 440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 1125.2,
          "TotalLinesAmt": 1160,
          "TotalAllowancesChargesAmt": -34.8
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": -4.32,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": -4.32
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

    # second delivery: the remaining goods line
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsC             |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsC             | shipment2  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton12_line  | shipment2  | cartonProduct12 | 30          |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton12          | carton12_line  |
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsC              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsC              | 504             |
      | ic_goodsBonus          | -15.12          |
      | ic_cartonBonus         | -3.02           |
    # QtyInvoiced of a bonus candidate counts both invoices
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 360         |
      | ic_goodsBonus          | Y                     | 2           |
      | ic_cartonBonus         | Y                     | 2           |
      | ic_pmCarton12          | Y                     | 30          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoicePart2 | ic_goodsC              |
    And validate invoice lines for invoicePart2:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il2_goodsC       | goodsC          | 360         | 504        | null                        | null                     |
      | il2_goodsBonus   | discountGoods   | 1           | -15.12     | 3                           | 504                      |
      | il2_cartonBonus  | discountCarton  | 1           | -3.02      | 0.6                         | 504                      |
      | il2_carton12     | cartonProduct12 | 30          | 0          | null                        | null                     |
    And the ID and document number of invoice invoicePart2 are stored in the REST context as invoicePart2_ID and invoicePart2DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoicePart2_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoicePart2_ID@,
      "Invoice_DocumentNo": "@invoicePart2DocNo@",
      "Invoice_TotalLines": 504,
      "Invoice_TotalAllowancesCharges": -18.14,
      "Invoice_TotalVATBaseAmt": 485.86,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 3,
          "AllowanceCharge_BaseAmt": 504,
          "Invoice_Line": 20,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -1.06,
          "AllowanceCharge_Amt": -15.12
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 0.6,
          "AllowanceCharge_BaseAmt": 504,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -0.57,
          "AllowanceCharge_Amt": -3.02
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsCValue@",
          "NetAmt": 504.0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.4,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton12Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 488.88,
          "TotalLinesAmt": 504,
          "TotalAllowancesChargesAmt": -15.12
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": -3.02,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": -3.02
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

    # credit memo of the first invoice: prices are copied, percentage and base are not
    And create credit memo for C_Invoice
      | CreditMemo  | C_Invoice_ID | CreditMemo.IsReferenceOriginalOrder |
      | creditMemo1 | invoicePart1 | true                                |
    And the invoice identified by creditMemo1 is completed
    And validate invoice lines for creditMemo1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | cm1_goodsA       | goodsA          | 600         | 720        | null                        | null                     |
      | cm1_goodsB       | goodsB          | 400         | 440        | null                        | null                     |
      | cm1_goodsBonus   | discountGoods   | 1           | -34.8      | null                        | null                     |
      | cm1_cartonBonus  | discountCarton  | 1           | -4.32      | null                        | null                     |
      | cm1_carton10     | cartonProduct10 | 60          | 0          | null                        | null                     |
      | cm1_crate        | crateProduct    | 40          | 0          | null                        | null                     |
    And the ID and document number of invoice creditMemo1 are stored in the REST context as creditMemo1_ID and creditMemo1DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@creditMemo1_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @creditMemo1_ID@,
      "Invoice_DocumentNo": "@creditMemo1DocNo@",
      "DocType_Base": "ARC",
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": null,
          "AllowanceCharge_BaseAmt": null,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -2.44,
          "AllowanceCharge_Amt": -34.8
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": null,
          "AllowanceCharge_BaseAmt": null,
          "Invoice_Line": 40,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -0.82,
          "AllowanceCharge_Amt": -4.32
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": 440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_CATCHUP
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: catch-up: the first invoice has no bonus, the later invoice carries the bonus on all goods invoiced so far
    # - Same order as the full invoice. First delivery: A and B without the bonus lines. Second delivery: C and both bonus lines.
    # - First invoice: both bonus candidates are selected with nothing to invoice, because metasfresh refuses to invoice an incomplete bonus group.
    # - Invoicing approves every selected candidate, and an approved candidate keeps its price. So the user revokes the approval of both bonuses.
    # - Second invoice: 3 % of 1664,00 = 49,92; 0,6 % of the carton goods 1224,00 = 7,34.
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference    |
      | salesOrder | true    | store         | storeLoc               | centralLoc                      | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-CATCHUP |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_goodsA  | salesOrder | goodsA       | 600        | pipCarton10             |
      | ol_goodsB  | salesOrder | goodsB       | 400        | pipCrate                |
      | ol_goodsC  | salesOrder | goodsC       | 360        | pipCarton12             |
    When the order identified by salesOrder is completed

    Then validate the created order lines
      | C_OrderLine_ID | C_Order_ID | M_Product_ID   | QtyOrdered | IsGroupCompensationLine | price  | C_Flatrate_Term_ID |
      | ol_goodsBonus  | salesOrder | discountGoods  | 1          | true                    | -49.92 | bonusTerm          |
      | ol_cartonBonus | salesOrder | discountCarton | 1          | true                    | -7.34  | bonusTerm          |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier     | C_OrderLine_ID | IsToRecompute |
      | ss_goodsA      | ol_goodsA      | N             |
      | ss_goodsB      | ol_goodsB      | N             |
      | ss_goodsC      | ol_goodsC      | N             |
      | ss_goodsBonus  | ol_goodsBonus  | N             |
      | ss_cartonBonus | ol_cartonBonus | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsA             |
      | ss_goodsB             |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsA             | shipment1  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton10_line  | shipment1  | cartonProduct10 | 60          |
      | crate_line     | shipment1  | crateProduct    | 40          |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsA      | ic_goodsA              |
      | ol_goodsB      | ic_goodsB              |
      | ol_goodsC      | ic_goodsC              |
      | ol_goodsBonus  | ic_goodsBonus          |
      | ol_cartonBonus | ic_cartonBonus         |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton10          | carton10_line  |
      | ic_pmCrate             | crate_line     |
    # invoicing demands all goods and bonus candidates of the group; a candidate with nothing to invoice keeps QtyInvoiced 0
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsA              |
      | ic_goodsB              |
      | ic_goodsC              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsA              | 720             |
      | ic_goodsB              | 440             |
      | ic_goodsC              | 0               |
      | ic_goodsBonus          | 0               |
      | ic_cartonBonus         | 0               |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 0           |
      | ic_goodsBonus          | Y                     | 0           |
      | ic_cartonBonus         | Y                     | 0           |
      | ic_pmCarton10          | Y                     | 60          |
      | ic_pmCrate             | Y                     | 40          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID  | C_Invoice_Candidate_ID |
      | invoiceGoods1 | ic_goodsA              |
    And validate invoice lines for invoiceGoods1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il1_goodsA       | goodsA          | 600         | 720        | null                        | null                     |
      | il1_goodsB       | goodsB          | 400         | 440        | null                        | null                     |
      | il1_carton10     | cartonProduct10 | 60          | 0          | null                        | null                     |
      | il1_crate        | crateProduct    | 40          | 0          | null                        | null                     |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    And the ID and document number of invoice invoiceGoods1 are stored in the REST context as invoiceGoods1_ID and invoiceGoods1DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoiceGoods1_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoiceGoods1_ID@,
      "Invoice_DocumentNo": "@invoiceGoods1DocNo@",
      "Invoice_TotalLines": 1160,
      "Invoice_TotalAllowancesCharges": 0,
      "AllowancesAndCharges": [],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": 440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 1160.0,
          "TotalLinesAmt": 1160,
          "TotalAllowancesChargesAmt": 0
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": 0,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": 0
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

    # second delivery: the remaining goods line and both bonus lines
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsC             |
      | ss_goodsBonus         |
      | ss_cartonBonus        |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsC             | shipment2  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton12_line  | shipment2  | cartonProduct12 | 30          |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton12          | carton12_line  |
    # the user's "revoke approval for invoicing" on both bonus candidates, so that they are priced again
    And update invoice candidates
      | C_Invoice_Candidate_ID | ApprovalForInvoicing |
      | ic_goodsBonus          | false                |
      | ic_cartonBonus         | false                |
    And after not more than 60s, C_Invoice_Candidates are invalidated and recomputed:
      | C_Invoice_Candidate_ID |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsC              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsC              | 504             |
      | ic_goodsBonus          | -49.92          |
      | ic_cartonBonus         | -7.34           |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 360         |
      | ic_goodsBonus          | Y                     | 1           |
      | ic_cartonBonus         | Y                     | 1           |
      | ic_pmCarton12          | Y                     | 30          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID   | C_Invoice_Candidate_ID |
      | invoiceCatchUp | ic_goodsC              |
    And validate invoice lines for invoiceCatchUp:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il2_goodsC       | goodsC          | 360         | 504        | null                        | null                     |
      | il2_goodsBonus   | discountGoods   | 1           | -49.92     | 3                           | 1664                     |
      | il2_cartonBonus  | discountCarton  | 1           | -7.34      | 0.6                         | 1224                     |
      | il2_carton12     | cartonProduct12 | 30          | 0          | null                        | null                     |
    And the ID and document number of invoice invoiceCatchUp are stored in the REST context as invoiceCatchUp_ID and invoiceCatchUpDocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoiceCatchUp_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoiceCatchUp_ID@,
      "Invoice_DocumentNo": "@invoiceCatchUpDocNo@",
      "Invoice_TotalLines": 504,
      "Invoice_TotalAllowancesCharges": -57.26,
      "Invoice_TotalVATBaseAmt": 446.74,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 3,
          "AllowanceCharge_BaseAmt": 1664,
          "Invoice_Line": 20,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -3.49,
          "AllowanceCharge_Amt": -49.92
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 0.6,
          "AllowanceCharge_BaseAmt": 1224,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -1.39,
          "AllowanceCharge_Amt": -7.34
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsCValue@",
          "NetAmt": 504.0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.4,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton12Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 454.08,
          "TotalLinesAmt": 504,
          "TotalAllowancesChargesAmt": -49.92
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": -7.34,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": -7.34
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys

  # ################################################################################################
  # ################################################################################################
  @Id:S34433_REVERSAL
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00359_EDI_INVOICE_JSON
  @F00359
  Scenario: reversal and re-invoice: the reversal states no percentage and base, the new invoice states them again
    # - Same order as the full invoice. First delivery: A, B and both bonus lines.
    # - The first invoice is reversed and the same quantities are invoiced again.
    # - New invoice: 3 % of 1160,00 = 34,80; 0,6 % of the carton goods 720,00 = 4,32.
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | DeliveryRule | DateOrdered | PreparationDate      | M_Warehouse_ID | POReference     |
      | salesOrder | true    | store         | storeLoc               | centralLoc                      | F            | 2026-07-01  | 2026-06-30T22:00:00Z | mainWarehouse  | S34433-REVERSAL |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_goodsA  | salesOrder | goodsA       | 600        | pipCarton10             |
      | ol_goodsB  | salesOrder | goodsB       | 400        | pipCrate                |
      | ol_goodsC  | salesOrder | goodsC       | 360        | pipCarton12             |
    When the order identified by salesOrder is completed

    Then validate the created order lines
      | C_OrderLine_ID | C_Order_ID | M_Product_ID   | QtyOrdered | IsGroupCompensationLine | price  | C_Flatrate_Term_ID |
      | ol_goodsBonus  | salesOrder | discountGoods  | 1          | true                    | -49.92 | bonusTerm          |
      | ol_cartonBonus | salesOrder | discountCarton | 1          | true                    | -7.34  | bonusTerm          |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier     | C_OrderLine_ID | IsToRecompute |
      | ss_goodsA      | ol_goodsA      | N             |
      | ss_goodsB      | ol_goodsB      | N             |
      | ss_goodsC      | ol_goodsC      | N             |
      | ss_goodsBonus  | ol_goodsBonus  | N             |
      | ss_cartonBonus | ol_cartonBonus | N             |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_goodsA             |
      | ss_goodsB             |
      | ss_goodsBonus         |
      | ss_cartonBonus        |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | ss_goodsA             | shipment1  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID    | MovementQty |
      | carton10_line  | shipment1  | cartonProduct10 | 60          |
      | crate_line     | shipment1  | crateProduct    | 40          |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_goodsA      | ic_goodsA              |
      | ol_goodsB      | ic_goodsB              |
      | ol_goodsC      | ic_goodsC              |
      | ol_goodsBonus  | ic_goodsBonus          |
      | ol_cartonBonus | ic_cartonBonus         |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID | M_InOutLine_ID |
      | ic_pmCarton10          | carton10_line  |
      | ic_pmCrate             | crate_line     |
    # invoicing demands all goods and bonus candidates of the group; a candidate with nothing to invoice keeps QtyInvoiced 0
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsA              |
      | ic_goodsB              |
      | ic_goodsC              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsA              | 720             |
      | ic_goodsB              | 440             |
      | ic_goodsC              | 0               |
      | ic_goodsBonus          | -34.8           |
      | ic_cartonBonus         | -4.32           |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 0           |
      | ic_goodsBonus          | Y                     | 1           |
      | ic_cartonBonus         | Y                     | 1           |
      | ic_pmCarton10          | Y                     | 60          |
      | ic_pmCrate             | Y                     | 40          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoicePart1 | ic_goodsA              |
    And validate invoice lines for invoicePart1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | il1_goodsA       | goodsA          | 600         | 720        | null                        | null                     |
      | il1_goodsB       | goodsB          | 400         | 440        | null                        | null                     |
      | il1_goodsBonus   | discountGoods   | 1           | -34.8      | 3                           | 1160                     |
      | il1_cartonBonus  | discountCarton  | 1           | -4.32      | 0.6                         | 720                      |
      | il1_carton10     | cartonProduct10 | 60          | 0          | null                        | null                     |
      | il1_crate        | crateProduct    | 40          | 0          | null                        | null                     |

    And the invoice identified by invoicePart1 is reversed
    And the reversal of invoice invoicePart1 is identified by reversalPart1
    And validate invoice lines for reversalPart1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | rev_goodsA       | goodsA          | -600        | null                        | null                     |
      | rev_goodsB       | goodsB          | -400        | null                        | null                     |
      | rev_goodsBonus   | discountGoods   | -1          | null                        | null                     |
      | rev_cartonBonus  | discountCarton  | -1          | null                        | null                     |
      | rev_carton10     | cartonProduct10 | -60         | null                        | null                     |
      | rev_crate        | crateProduct    | -40         | null                        | null                     |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    # the reversal document: the same entries with the opposite sign, without percentage and base
    And the ID and document number of invoice reversalPart1 are stored in the REST context as reversalPart1_ID and reversalPart1DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@reversalPart1_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @reversalPart1_ID@,
      "Invoice_DocumentNo": "@reversalPart1DocNo@",
      "Invoice_TotalLines": -1160,
      "Invoice_TotalAllowancesCharges": 39.12,
      "Invoice_TotalVATBaseAmt": -1120.88,
      "Invoice_TotalLinesWithSurchargeAmt": -1160,
      "Invoice_GrandTotal": -1198.82,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": null,
          "AllowanceCharge_BaseAmt": null,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": 2.44,
          "AllowanceCharge_Amt": 34.8
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": null,
          "AllowanceCharge_BaseAmt": null,
          "Invoice_Line": 40,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": 0.82,
          "AllowanceCharge_Amt": 4.32
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": -720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": -440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": -1125.2,
          "TotalLinesAmt": -1160,
          "TotalAllowancesChargesAmt": 34.8
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": 4.32,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": 4.32
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys
    # the reversal gives the quantities back to the candidates; wait until their recompute is done
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | QtyToInvoice |
      | ic_goodsA              | 600          |
      | ic_goodsB              | 400          |
      | ic_goodsBonus          | 1            |
      | ic_cartonBonus         | 1            |
      | ic_pmCarton10          | 60           |
      | ic_pmCrate             | 40           |
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_goodsA              |
      | ic_goodsB              |
      | ic_goodsBonus          |
      | ic_cartonBonus         |
    Then validate C_Invoice_Candidate:
      | C_Invoice_Candidate_ID | NetAmtToInvoice |
      | ic_goodsA              | 720             |
      | ic_goodsB              | 440             |
      | ic_goodsBonus          | -34.8           |
      | ic_cartonBonus         | -4.32           |
    And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID | IgnoreInvoiceSchedule | QtyInvoiced |
      | ic_goodsA              | Y                     | 600         |
      | ic_goodsB              | Y                     | 400         |
      | ic_goodsC              | Y                     | 0           |
      | ic_goodsBonus          | Y                     | 1           |
      | ic_cartonBonus         | Y                     | 1           |
      | ic_pmCarton10          | Y                     | 60          |
      | ic_pmCrate             | Y                     | 40          |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID | C_Invoice_Candidate_ID |
      | invoiceRe1   | ic_goodsA              |
    And validate invoice lines for invoiceRe1:
      | C_InvoiceLine_ID | M_Product_ID    | QtyInvoiced | LineNetAmt | GroupCompensationPercentage | GroupCompensationBaseAmt |
      | ilRe_goodsA      | goodsA          | 600         | 720        | null                        | null                     |
      | ilRe_goodsB      | goodsB          | 400         | 440        | null                        | null                     |
      | ilRe_goodsBonus  | discountGoods   | 1           | -34.8      | 3                           | 1160                     |
      | ilRe_cartonBonus | discountCarton  | 1           | -4.32      | 0.6                         | 720                      |
      | ilRe_carton10    | cartonProduct10 | 60          | 0          | null                        | null                     |
      | ilRe_crate       | crateProduct    | 40          | 0          | null                        | null                     |
    And the ID and document number of invoice invoiceRe1 are stored in the REST context as invoiceRe1_ID and invoiceRe1DocNo
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/C_Invoice_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "C_Invoice_ID",
      "value": "@invoiceRe1_ID@"
    }
  ]
}
    """
    # Invoice_Line = invoice line number: the goods lines of this invoice first, then the bonus lines in schema line order.
    Then the metasfresh REST-API responds with
    """
{
  "metasfresh_INVOIC": [
    {
      "Invoice_ID": @invoiceRe1_ID@,
      "Invoice_DocumentNo": "@invoiceRe1DocNo@",
      "Invoice_TotalLines": 1160,
      "Invoice_TotalAllowancesCharges": -39.12,
      "Invoice_TotalVATBaseAmt": 1120.88,
      "Invoice_TotalLinesWithSurchargeAmt": 1160,
      "Invoice_GrandTotal": 1198.82,
      "AllowancesAndCharges": [
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 3,
          "AllowanceCharge_BaseAmt": 1160,
          "Invoice_Line": 30,
          "Product_Supplier_ProductNo": "@discountGoodsValue@",
          "Product_Name": "@discountGoodsName@",
          "Tax_Percent": 7,
          "Tax_Amount": -2.44,
          "AllowanceCharge_Amt": -34.8
        },
        {
          "AllowanceCharge_Type": "Allowance",
          "AllowanceCharge_ServiceCode": "DI",
          "AllowanceCharge_Percent": 0.6,
          "AllowanceCharge_BaseAmt": 720,
          "Invoice_Line": 40,
          "Product_Supplier_ProductNo": "@discountCartonValue@",
          "Product_Name": "@discountCartonName@",
          "Tax_Percent": 19,
          "Tax_Amount": -0.82,
          "AllowanceCharge_Amt": -4.32
        }
      ],
      "Lines": [
        {
          "Product_Supplier_ProductNo": "@goodsAValue@",
          "NetAmt": 720,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.2,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@goodsBValue@",
          "NetAmt": 440,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 1.1,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@carton10Value@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        },
        {
          "Product_Supplier_ProductNo": "@crateValue@",
          "NetAmt": 0,
          "Line_Type": "Item",
          "PricePerUnit_BeforeDiscount": 0,
          "Discount_Percent": 0
        }
      ],
      "Sums": [
        {
          "Tax_Percent": 7,
          "Tax_BaseAmt": 1125.2,
          "TotalLinesAmt": 1160,
          "TotalAllowancesChargesAmt": -34.8
        },
        {
          "Tax_Percent": 19,
          "Tax_BaseAmt": -4.32,
          "TotalLinesAmt": 0,
          "TotalAllowancesChargesAmt": -4.32
        }
      ]
    }
  ]
}
    """
    And no Lines entry of the INVOIC JSON response has the key "Discount_Amt"
    And every AllowancesAndCharges entry of the INVOIC JSON response satisfies the percentage and base rule
    And every Lines and AllowancesAndCharges entry of the INVOIC JSON response has its keys
