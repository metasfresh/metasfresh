@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Production order reopened and post-calculated again
## F1500: Costing

  # Flow: Nachberechnung (post calculation) or Close -> Wieder öffnen (PP_Order_UnClose) -> correction -> Nachberechnung -> closed.
  # After the second run the order's WIP account nets to 0 and the first distribution is not booked twice.
  # Amounts in CHF; quantities in PCE / KGM.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-03-26T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And set sys config boolean value true for sys config org.adempiere.acct.Enabled
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | M             |
    And cost elements for material costing methods MovingAverageInvoice are active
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
    And load AD_Workflow:
      | AD_Workflow_ID.Identifier | Name                   |
      | mobileWorkflow            | mobileUI_workflow_test |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |


  Rule: Raw material issued by hand, main product received

    Background:
      And metasfresh contains M_Products:
        | Identifier | X12DE355 |
        | mainProd   | PCE      |
        | rawProduct | PCE      |
      # Raw material stock: 30 PCE at 15 CHF, plus 10 PCE at 15 CHF for a correction.
      And metasfresh contains single line completed inventories
        | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
        | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | PCE          | 15        | inputHU |
      And metasfresh contains single line completed inventories
        | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
        | extraInventory | extraInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 10       | PCE          | 15        | extraHU |
      And update current costs
        | M_Product_ID | CurrentCostPrice |
        | rawProduct   | 15 CHF           |
        | mainProd     | 15 CHF           |
      And metasfresh contains M_HU_PI_Item_Product:
        | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
        | mainProdItem                       | packTUItem                 | mainProd                | 24  | 2022-01-01 |
      And metasfresh contains PP_Product_BOM
        | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
        | bom        | mainProd                | 2021-01-02 | bomVersion                           |
      And metasfresh contains PP_Product_BOMLines
        | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
        | inputLine  | bom                          | rawProduct              | 2021-01-02 | 5        | CO            |
      And the PP_Product_BOM identified by bom is completed
      And metasfresh contains PP_Product_Plannings
        | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
        | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
    @from:cucumber
    @Id:S33815_UR_A1
    Scenario: Post-calculated order reopened, more raw material issued, post-calculated again
      # Issued 30 x 15 = 450, received 24 x 15 = 360: residual 90. Correction: 10 more issued = 150.
      And create PP_Order:
        | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
        | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
      And after not more than 60s, PP_Order_BomLines are found
        | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
        | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
      And receive HUs for PP_Order with M_HU_LUTU_Configuration:
        | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
        | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
      And complete planning for PP_Order:
        | PP_Order_ID.Identifier |
        | ppOrder                |
      And after not more than 60s, PP_Orders are found
        | Identifier | CostDifference |
        | ppOrder    | -90            |
      And the manufacturing order identified by ppOrder is distributed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CL        |
      And after not more than 60s, PP_Cost_Collector are found:
        | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
        | firstDistribution               | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
      And Wait until documents firstDistribution are posted
      When the AD_Process with value 'PP_Order_UnClose' is run on the records identified by 'ppOrder'
      Then after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CO        |
      And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
      And after not more than 60s, PP_Orders are found
        | Identifier | CostDifference |
        | ppOrder    | -150           |
      And the manufacturing order identified by ppOrder is distributed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CL        |
      And Fact_Acct records balances over the whole PP_Order ppOrder are matching
        | AccountConceptualName | AcctBalance |
        | P_WIP_Acct            | 0           |
      And validate current costs
        | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
        | acctSchema      | mainProd     | MovingAverageInvoice | 25 CHF           | 24 PCE     |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
    @from:cucumber
    @Id:S33815_UR_A2
    Scenario: Post-calculated order reopened, more main product received from the planning
      # First run as A1. Correction: 24 more main product received through the order's planning.
      And create PP_Order:
        | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
        | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
      And after not more than 60s, PP_Order_BomLines are found
        | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
        | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
      And receive HUs for PP_Order with M_HU_LUTU_Configuration:
        | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
        | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
      And complete planning for PP_Order:
        | PP_Order_ID.Identifier |
        | ppOrder                |
      And after not more than 60s, PP_Orders are found
        | Identifier | CostDifference |
        | ppOrder    | -90            |
      And the manufacturing order identified by ppOrder is distributed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CL        |
      And after not more than 60s, PP_Cost_Collector are found:
        | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
        | firstDistribution               | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
      And Wait until documents firstDistribution are posted
      When the AD_Process with value 'PP_Order_UnClose' is run on the records identified by 'ppOrder'
      Then after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CO        |
      And receive HUs for PP_Order with M_HU_LUTU_Configuration:
        | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
        | ppOrder     | mainHU2            | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
      # The planning was completed before the order was closed and cannot be completed a second time: the receipt is not booked.
      And complete planning for PP_Order:
        | PP_Order_ID.Identifier | OPT.ErrorMessage |
        | ppOrder                | Already COMPLETE |
      And the manufacturing order identified by ppOrder is distributed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus | CostDifference |
        | ppOrder    | CO        | 0              |
      # The unprocessed receipt also blocks the close: the order stays Completed.
      And the manufacturing order identified by ppOrder is closed expecting AD_Message ManufacturingOrderUnprocessedCandidates
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CO        |
      And Fact_Acct records balances over the whole PP_Order ppOrder are matching
        | AccountConceptualName | AcctBalance |
        | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
    @from:cucumber
    @Id:S33815_UR_B
    Scenario: Order closed with a WIP difference, reopened and post-calculated
      # The document action Close is not refused and leaves the difference on WIP; the responsible person reopens and settles it.
      # Order of 7: 35 PCE required, 30 issued -> usage variance 5 on close.
      And create PP_Order:
        | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
        | ppOrder                | MOP         | mainProd                | 7          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
      And after not more than 60s, PP_Order_BomLines are found
        | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
        | inputBomLine                   | ppOrder                | rawProduct              | 35           | false           | PCE               | CO            |
      And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
      And receive HUs for PP_Order with M_HU_LUTU_Configuration:
        | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
        | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
      And complete planning for PP_Order:
        | PP_Order_ID.Identifier |
        | ppOrder                |
      And after not more than 60s, PP_Cost_Collector are found:
        | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
        | issueCostCollector              | ppOrder                | rawProduct              | 30          | CO        | ComponentIssue    |
        | mainReceiptCostCollector        | ppOrder                | mainProd                | 24          | CO        | MaterialReceipt   |
      And Wait until documents issueCostCollector,mainReceiptCostCollector are posted
      And the manufacturing order identified by ppOrder is closed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CL        |
      And after not more than 60s, PP_Cost_Collector are found:
        | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
        | usageVariance                   | ppOrder                | rawProduct              | 5.00000000  | CO        | UsageVariance     |
      And Wait until documents usageVariance are posted
      When the AD_Process with value 'PP_Order_UnClose' is run on the records identified by 'ppOrder'
      Then after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CO        |
      And after not more than 60s, PP_Orders are found
        | Identifier | CostDifference |
        | ppOrder    | -90            |
      And the manufacturing order identified by ppOrder is distributed
      And after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CL        |
      And Fact_Acct records balances over the whole PP_Order ppOrder are matching
        | AccountConceptualName | AcctBalance |
        | P_WIP_Acct            | 0           |


  Rule: Rework co-product received by hand

    Background:
      And metasfresh contains M_Products:
        | Identifier | X12DE355 |
        | mainProd   | PCE      |
        | rawProduct | KGM      |
        | reworkProd | KGM      |
      And metasfresh contains single line completed inventories
        | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
        | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 90       | KGM          | 5         | inputHU |
      And update current costs
        | M_Product_ID | CurrentCostPrice |
        | rawProduct   | 5 CHF            |
        | reworkProd   | 8 CHF            |
      And update M_Product:
        | M_Product_ID.Identifier | CoProductCostDistributionPercent |
        | reworkProd              | 30                               |
      And metasfresh contains M_HU_PI_Item_Product:
        | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
        | mainProdItem                       | packTUItem                 | mainProd                | 3   | 2022-01-01 |
      And metasfresh contains PP_Product_BOM
        | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
        | bom        | mainProd                | 2021-01-02 | bomVersion                           |
      And metasfresh contains PP_Product_BOMLines
        | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
        | inputLine  | bom                          | rawProduct              | 2021-01-02 | 30       | CO            |
        | reworkLine | bom                          | reworkProd              | 2021-01-02 | -5.625   | CP            |
      And the PP_Product_BOM identified by bom is completed
      And metasfresh contains PP_Product_Plannings
        | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
        | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
      And load M_Warehouse:
        | M_Warehouse_ID | Value        | M_Locator_ID |
        | mainWarehouse  | StdWarehouse | mainLocator  |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
    @from:cucumber
    @Id:S33815_UR_C
    Scenario: Main product residual 0 and rework co-product residual 15: post calculation
      # Issued 90 x 5 = 450; FG 3 x 105 = 315 = carve; rework 15 kg x 8 = 120 vs carve 135: co-product rest 15 on WIP.
      And metasfresh contains M_HU_PI_Item_Product:
        | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
        | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
      And update current costs
        | M_Product_ID | CurrentCostPrice |
        | mainProd     | 105 CHF          |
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
      And receive HUs for PP_Order with M_HU_LUTU_Configuration:
        | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
        | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
      And complete planning for PP_Order:
        | PP_Order_ID.Identifier |
        | ppOrder                |
      And after not more than 60s, PP_Cost_Collector are found:
        | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
        | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -15         | CO        | MixVariance       |
      And Wait until documents reworkReceiptCostCollector are posted
      When the manufacturing order identified by ppOrder is distributed
      Then after not more than 60s, PP_Orders are found
        | Identifier | DocStatus |
        | ppOrder    | CO        |
      And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
      And Fact_Acct records balances over the whole PP_Order ppOrder are matching
        | AccountConceptualName | AcctBalance |
        | P_WIP_Acct            | 15          |
