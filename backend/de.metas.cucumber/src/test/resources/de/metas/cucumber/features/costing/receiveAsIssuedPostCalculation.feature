@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
@ghActions:run_on_executor9
Feature: Receive as issued - post calculation after the automatic co-product receipts balances the order's P_WIP_Acct
## F1500: Costing

  # The co-product line (CP) and the by-product line (BY) of the BOM have the issue method "Receive as issued" (ReceiveAsIssued): at each processed raw material issue
  # the co-product is received automatically, valued at the co-product's CURRENT cost x received kg (reworkProd: 6.4 CHF/kg). The co-product's share of the order's
  # inbound costs (M_Product.CoProductCostDistributionPercent 30 %) is applied only inside a cost difference distribution (cost collector type CostDifferenceDistribution).
  # Post calculation (AD_Process.Value PP_Order_PostCalculation) posts the order and its cost collectors, creates that collector for the co-product's cost remainder
  # (an amount in CHF, no quantity) and closes the order, so the order's P_WIP_Acct balance ends at 0 CHF and the co-product's current cost is the share per kg.
  # Per finished good: 30 kg raw material (CO, Backflush), -5.625 kg co-product (CP, ReceiveAsIssued); an order for 3 PCE plans 90 kg and -16.875 kg.
  # 90 kg issued at 5 CHF = 450 CHF: the share of the co-product is 30 % = 135 CHF, the finished good's 315 CHF = 3 PCE x 105 CHF.
  # The automatic receipt of 16.875 kg at 6.4 CHF = 108 CHF leaves a cost remainder of 27 CHF.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-03-26T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | M             |
    And cost elements for material costing methods MovingAverageInvoice are active

    # The Background runs per scenario: the finished good is a new product every time.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | KGM      |
      | reworkProd | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 5 CHF            |
      | reworkProd   | 6.4 CHF          |
      | mainProd     | 105 CHF          |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | reworkProd              | 30                               |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID.Identifier | Name   |
      | packLU                | packLU |
      | packTU                | packTU |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID.Identifier | M_HU_PI_ID.Identifier | Name          | HU_UnitType | IsCurrent |
      | packLUVersion                 | packLU                | packLUVersion | LU          | Y         |
      | packTUVersion                 | packTU                | packTUVersion | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID.Identifier | Qty | ItemType | OPT.Included_HU_PI_ID.Identifier |
      | packLUItem                 | packLUVersion                 | 1   | HU       | packTU                           |
      | packTUItem                 | packTUVersion                 | 1   | MI       |                                  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProdItem                       | packTUItem                 | mainProd                | 3   | 2022-01-01 |

    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | inputLine  | bom                          | rawProduct              | 2021-01-02 | 30       | false           | CO            | KGM               | Backflush       |
      | reworkLine | bom                          | reworkProd              | 2021-01-02 | -5.625   | false           | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bom is completed

    And load AD_Workflow:
      | AD_Workflow_ID.Identifier | Name                   |
      | mobileWorkflow            | mobileUI_workflow_test |
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |
    And load M_Warehouse:
      | M_Warehouse_ID | Value        | M_Locator_ID |
      | mainWarehouse  | StdWarehouse | mainLocator  |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_postCalc_singleRaw
  Scenario: Post calculation after the automatic co-product receipt balances P_WIP_Acct - one raw material
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 90       | KGM          | 5         | inputHU |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    # The automatic receipt: 90 kg x 5.625 kg / 30 kg = 16.875 kg, valued 16.875 kg x 6.4 CHF = 108 CHF.
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -16.875 is identified by reworkReceipt
    And Wait until documents reworkReceipt are posted
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 27 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 27          |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # The cost difference books an amount only (Qty 0 PCE: the unit of the collector, which is the finished good's); only the co-product has a leg.
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 27        | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 27        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_postCalc_severalRaw
  Scenario: Post calculation after the automatic co-product receipts balances P_WIP_Acct - two raw materials at different cost prices
    # Per finished good: 20 kg rawA (5 CHF/kg) + 10 kg rawB (6.5 CHF/kg), -5.625 kg co-product. An order for 3 PCE issues 60 kg rawA (300 CHF) and 30 kg rawB (195 CHF) = 495 CHF;
    # the co-product's share is 30 % x 495 = 148.5 CHF, the finished good's 346.5 CHF = 3 PCE x 115.5 CHF. The receipts follow the summed issued kg:
    # 60 kg -> 11.25 kg (72 CHF at 6.4 CHF/kg), then 90 kg -> 16.875 kg, i.e. 5.625 kg more (36 CHF): 108 CHF, cost remainder 148.5 - 108 = 40.5 CHF.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd2  | PCE      |
      | rawA       | KGM      |
      | rawB       | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawA         | 5 CHF            |
      | rawB         | 6.5 CHF          |
      | mainProd2    | 115.5 CHF        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryA     | inventoryLineA     | 2024-03-20   | 540008         | rawA         | 0       | 60       | KGM          | 5         | huA     |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryB     | inventoryLineB     | 2024-03-20   | 540008         | rawB         | 0       | 30       | KGM          | 6.5       | huB     |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProd2Item                      | packTUItem                 | mainProd2               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom2       | mainProd2               | 2021-01-02 | bomVersion2                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawALine    | bom2                         | rawA                    | 2021-01-02 | 20       | false           | CO            | KGM               | Backflush       |
      | rawBLine    | bom2                         | rawB                    | 2021-01-02 | 10       | false           | CO            | KGM               | Backflush       |
      | reworkLine2 | bom2                         | reworkProd              | 2021-01-02 | -5.625   | false           | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bom2 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan2  | mobileWorkflow                | mainProd2               | bomVersion2                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd2               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan2                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawABomLine                    | ppOrder                | rawA                    | 60           | false           | KGM               | CO            |
      | rawBBomLine                    | ppOrder                | rawB                    | 30           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by huA is issued whole to PP_Order_BOMLine rawABomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProd2Item                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -11.25 is identified by reworkReceipt1
    # the order is planning-complete now: the next issue is processed right away
    And the handling unit identified by huB is issued whole to PP_Order_BOMLine rawBBomLine
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.625 besides reworkReceipt1 is identified by reworkReceipt2
    And Wait until documents reworkReceipt1,reworkReceipt2 are posted
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 40.5 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 40.5        |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd2               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # The cost difference books an amount only (Qty 0 PCE: the unit of the collector, which is the finished good's); only the co-product has a leg.
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 40.5      | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 40.5      | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd2    | MovingAverageInvoice | 115.5 CHF        | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8.8 CHF          | 16.875 KGM |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_postCalc_variantWithoutQty
  Scenario: Post calculation after issues on a raw line and on its variant line without quantity balances P_WIP_Acct
    # Per finished good: 30 kg raw material (CO), -5.625 kg co-product; the variant (VA) of the raw material has no quantity of its own. An order for 3 PCE plans 90 kg.
    # 60 kg of the raw material (300 CHF) and 30 kg of its variant (150 CHF) are issued = 450 CHF: the share of the co-product is 30 % = 135 CHF, the finished good's 315 CHF = 3 PCE x 105 CHF.
    # The receipts follow the summed issued kg: 60 kg -> 11.25 kg, then 90 kg -> 16.875 kg, i.e. 5.625 kg more: 108 CHF at 6.4 CHF/kg, cost remainder 135 - 108 = 27 CHF.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdV  | PCE      |
      | rawV       | KGM      |
      | rawVVar    | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawV         | 5 CHF            |
      | rawVVar      | 5 CHF            |
      | mainProdV    | 105 CHF          |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryV     | inventoryLineV     | 2024-03-20   | 540008         | rawV         | 0       | 60       | KGM          | 5         | huV     |
      | inventoryVVar  | inventoryLineVVar  | 2024-03-20   | 540008         | rawVVar      | 0       | 30       | KGM          | 5         | huVVar  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProdVItem                      | packTUItem                 | mainProdV               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomV       | mainProdV               | 2021-01-02 | bomVersionV                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     | VariantGroup |
      | rawVLine    | bomV                         | rawV                    | 2021-01-02 | 30       | false           | CO            | KGM               | Backflush       | 01           |
      | rawVVarLine | bomV                         | rawVVar                 | 2021-01-02 | 0        | false           | VA            | KGM               | Backflush       | 01           |
      | reworkLineV | bomV                         | reworkProd              | 2021-01-02 | -5.625   | false           | CP            | KGM               | ReceiveAsIssued |              |
    And the PP_Product_BOM identified by bomV is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanV  | mobileWorkflow                | mainProdV               | bomVersionV                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProdV               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanV                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawVBomLine                    | ppOrder                | rawV                    | 90           | false           | KGM               | CO            |
      | rawVVarBomLine                 | ppOrder                | rawVVar                 | 0            | false           | KGM               | VA            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by huV is issued whole to PP_Order_BOMLine rawVBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdVItem                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -11.25 is identified by reworkReceipt1
    # the order is planning-complete now: the next issue is processed right away
    And the handling unit identified by huVVar is issued whole to PP_Order_BOMLine rawVVarBomLine
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.625 besides reworkReceipt1 is identified by reworkReceipt2
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus |
      | componentIssue                  | ppOrder                | rawV                    | 60.000      | CO        |
      | variantIssue                    | ppOrder                | rawVVar                 | 30.000      | CO        |
    And Wait until documents componentIssue,variantIssue,reworkReceipt1,reworkReceipt2 are posted
    # The issue on the variant line books like the one on its component line.
    And Fact_Acct records are matching
      | Record_ID      | AccountConceptualName | M_Product_ID | AmtAcctDr | AmtAcctCr | Qty     |
      | componentIssue | P_WIP_Acct            | rawV         | 300       | 0         | 60 KGM  |
      | componentIssue | P_Asset_Acct          | rawV         | 0         | 300       | -60 KGM |
      | variantIssue   | P_WIP_Acct            | rawVVar      | 150       | 0         | 30 KGM  |
      | variantIssue   | P_Asset_Acct          | rawVVar      | 0         | 150       | -30 KGM |
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 450 - 315 - 108 = 27 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 27          |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProdV               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProdV    | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |
      | acctSchema      | rawVVar      | MovingAverageInvoice | 5 CHF            | 0 KGM      |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_close_onlyVariantWithoutQty
  Scenario: Document action Close after issues on the variant line without quantity only balances P_WIP_Acct
    # Per finished good: 30 kg raw material (CO), -5.625 kg co-product; the variant (VA) of the raw material has no quantity of its own. Nothing is issued on the raw material's own line.
    # 90 kg of the variant are issued at 5 CHF = 450 CHF: the share of the co-product is 30 % = 135 CHF, the finished good's 315 CHF = 3 PCE x 105 CHF.
    # The automatic receipt of 16.875 kg at 6.4 CHF = 108 CHF leaves a cost remainder of 27 CHF.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdV  | PCE      |
      | rawV       | KGM      |
      | rawVVar    | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawV         | 5 CHF            |
      | rawVVar      | 5 CHF            |
      | mainProdV    | 105 CHF          |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryVVar  | inventoryLineVVar  | 2024-03-20   | 540008         | rawVVar      | 0       | 90       | KGM          | 5         | huVVar  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProdVItem                      | packTUItem                 | mainProdV               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomV       | mainProdV               | 2021-01-02 | bomVersionV                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     | VariantGroup |
      | rawVLine    | bomV                         | rawV                    | 2021-01-02 | 30       | false           | CO            | KGM               | Backflush       | 01           |
      | rawVVarLine | bomV                         | rawVVar                 | 2021-01-02 | 0        | false           | VA            | KGM               | Backflush       | 01           |
      | reworkLineV | bomV                         | reworkProd              | 2021-01-02 | -5.625   | false           | CP            | KGM               | ReceiveAsIssued |              |
    And the PP_Product_BOM identified by bomV is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanV  | mobileWorkflow                | mainProdV               | bomVersionV                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProdV               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanV                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawVVarBomLine                 | ppOrder                | rawVVar                 | 0            | false           | KGM               | VA            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by huVVar is issued whole to PP_Order_BOMLine rawVVarBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdVItem                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus |
      | variantIssue                    | ppOrder                | rawVVar                 | 90.000      | CO        |
    And Wait until documents variantIssue are posted
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -16.875 is identified by reworkReceipt
    And Wait until documents reworkReceipt are posted
    And Fact_Acct records are matching
      | Record_ID    | AccountConceptualName | M_Product_ID | AmtAcctDr | AmtAcctCr | Qty     |
      | variantIssue | P_WIP_Acct            | rawVVar      | 450       | 0         | 90 KGM  |
      | variantIssue | P_Asset_Acct          | rawVVar      | 0         | 450       | -90 KGM |
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 450 - 315 - 108 = 27 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 27          |

    When the manufacturing order identified by ppOrder is closed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProdV               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProdV    | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_postCalc_coAndByProduct
  Scenario: Post calculation after the automatic receipts balances P_WIP_Acct - a by-product on the BOM has no leg and stays at 0 CHF
    # As the one raw material scenario plus a by-product: -1 kg waste per finished good (BY, ReceiveAsIssued): 90 kg x 1 kg / 30 kg = 3 kg, received at 0 CHF.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd3  | PCE      |
      | wasteProd  | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd3    | 105 CHF          |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 90       | KGM          | 5         | inputHU |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProd3Item                      | packTUItem                 | mainProd3               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom3       | mainProd3               | 2021-01-02 | bomVersion3                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | inputLine3  | bom3                         | rawProduct              | 2021-01-02 | 30       | false           | CO            | KGM               | Backflush       |
      | reworkLine3 | bom3                         | reworkProd              | 2021-01-02 | -5.625   | false           | CP            | KGM               | ReceiveAsIssued |
      | wasteLine3  | bom3                         | wasteProd               | 2021-01-02 | -1       | false           | BY            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bom3 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan3  | mobileWorkflow                | mainProd3               | bomVersion3                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd3               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan3                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
      | wasteBomLine                   | ppOrder                | wasteProd               | -3           | false           | KGM               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProd3Item                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -16.875 is identified by reworkReceipt
    And the receipt PP_Cost_Collector on PP_Order_BOMLine wasteBomLine with MovementQty -3 is identified by wasteReceipt
    And Wait until documents reworkReceipt,wasteReceipt are posted
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 27 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 27          |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd3               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # The cost difference books an amount only (Qty 0 PCE: the unit of the collector, which is the finished good's); only the co-product has a leg.
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 27        | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 27        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd3    | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |
      | acctSchema      | wasteProd    | MovingAverageInvoice | 0 CHF            | 3 KGM      |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_rai_postCalc_reversal
  Scenario: Post calculation after a reversed raw material issue balances P_WIP_Acct - the receipts stay, the later issue receives nothing
    # 60 kg issued (receipt 11.25 kg = 72 CHF), 30 kg issued (receipt 5.625 kg = 36 CHF), the 30 kg issue reversed (both receipts stay), a new 30 kg issued: net 90 kg issued
    # = 450 CHF, 16.875 kg already received, so the last issue receives nothing. Cost remainder 135 - 108 = 27 CHF.
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | KGM          | 5         | rawHU2  |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | KGM          | 5         | rawHU3  |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the issue PP_Cost_Collector on PP_Order_BOMLine inputBomLine with MovementQty 60 is identified by issueCC1
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -11.25 is identified by receipt1
    And the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine inputBomLine
    And the issue PP_Cost_Collector on PP_Order_BOMLine inputBomLine with MovementQty 30 besides issueCC1 is identified by issueCC2
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.625 besides receipt1 is identified by receipt2
    And the PP_Cost_Collector identified by issueCC2 is reversed as issueCC2Reversal
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the handling unit identified by rawHU3 is issued whole to PP_Order_BOMLine inputBomLine
    # the issued kg are 90 again, the 16.875 kg are received already: the last issue receives nothing
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -16.875
    And Wait until documents receipt1,receipt2,issueCC2Reversal are posted
    # Before: P_WIP_Acct = raw material issued - finished good received - co-product received = 27 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 27          |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # The cost difference books an amount only (Qty 0 PCE: the unit of the collector, which is the finished good's); only the co-product has a leg.
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 27        | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 27        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_close_onlyPackagingIssued
  Scenario: Document action Close creates no cost difference distribution when only a packing line with "Issue only for what was received" was issued
    # The packing line is issued automatically at each receipt, never by hand, so no raw material was issued by hand: the close settles nothing and no cost is changed.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd4  | PCE      |
      | packProd   | PCE      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd4    | 105 CHF          |
      | packProd     | 2 CHF            |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | packProd     | 0       | 10       | PCE          | 2         | packHU  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProd4Item                      | packTUItem                 | mainProd4               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom4       | mainProd4               | 2021-01-02 | bomVersion4                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod          |
      | packLine   | bom4                         | packProd                | 2021-01-02 | 1        | false           | PK            | PCE               | IssueOnlyForReceived |
    And the PP_Product_BOM identified by bom4 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan4  | mobileWorkflow                | mainProd4               | bomVersion4                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd4               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan4                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | packBomLine                    | ppOrder                | packProd                | 3            | false           | PCE               | PK            |
    And the handling unit identified by packHU is issued whole to PP_Order_BOMLine packBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProd4Item                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd4    | MovingAverageInvoice | 105 CHF          |
