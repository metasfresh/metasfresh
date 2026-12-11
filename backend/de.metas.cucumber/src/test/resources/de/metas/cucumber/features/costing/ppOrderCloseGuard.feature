@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Production order close guard - closes that would leave a WIP difference are refused
## F1500: Costing

  # Closing a production order must not leave a cost difference in work in progress (WIP).
  # - output (main, co- or by-product) without a manual issue: refused
  # - manual issue: refused, unless the order was settled with Nachberechnung
  # - nothing moved, or a costing method without order costs: allowed
  # A line with issue method "issue only for what was received" is not a manual issue.
  # Quantities are in PCE standing in for kg. Order of 6 finished goods: input 30 PCE (5 per piece) = 450 CHF at 15 CHF.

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

    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | PCE      |
      | byProd     | PCE      |

    # Raw material stock: 30 PCE at 15 CHF.
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | PCE          | 15        | inputHU |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 15 CHF           |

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
      | mainProdItem                       | packTUItem                 | mainProd                | 24  | 2022-01-01 |
      | byProdItem                         | packTUItem                 | byProd                  | 6   | 2022-01-01 |

    # The by-product line is planned at quantity 0 (the by-product is not part of the recipe, it just turns up).
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLine  | bom                          | rawProduct              | 2021-01-02 | 5        | CO            |
      | byProdLine | bom                          | byProd                  | 2021-01-02 | 0        | BY            |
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


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC1
  Scenario: By-product received on a zero-planned line with raw material issued by hand cannot be closed
    # Customer case: raw material issued by hand, by-product received, no main product received.
    # Close is refused; the order stays Completed. Settled by Nachberechnung it closes. CostDifference = received 0 - issued 450.
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | byProdBomLine       | byHU               | N               | 0     | N               | 1     | N               | 6           | byProdItem                         |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed expecting error containing 'nicht verrechnete Kostendifferenz'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | issueCostCollector              | ppOrder                | rawProduct              | 30          | CO        | ComponentIssue    |
    And Wait until documents issueCostCollector are posted
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | byReceiptCostCollector          | ppOrder                | byProd                  | -6          | CO        | MixVariance       |
    And Wait until documents byReceiptCostCollector are posted
    And after not more than 60s, PP_Orders are found
      | Identifier | CostDifference |
      | ppOrder    | -450           |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC2
  Scenario: By-product received without any manual issue cannot be closed
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | byProdBomLine       | byHU               | N               | 0     | N               | 1     | N               | 6           | byProdItem                         |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed expecting error containing 'Ausstoss ohne manuell zugeteiltes Material'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC3
  Scenario: Main product received with only an issue-for-received line issued cannot be closed
    # The only issued line has issue method 'issue only for what was received' (code 9): not a manual issue.
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And update PP_Order_BOMLines:
      | PP_Order_BOMLine_ID | IssueMethod |
      | inputBomLine        | 9           |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed expecting error containing 'Ausstoss ohne manuell zugeteiltes Material'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC4
  Scenario: Manual issue and main product received at a different value cannot be closed
    # Issued 30 x 15 = 450, main product 24 x 15 = 360 received at its current cost: CostDifference 360 - 450 = -90.
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 15 CHF           |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed expecting error containing 'nicht verrechnete Kostendifferenz'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | issueCostCollector              | ppOrder                | rawProduct              | 30          | CO        | ComponentIssue    |
    And Wait until documents issueCostCollector are posted
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | mainReceiptCostCollector | ppOrder                | mainProd | 24 | CO        | MaterialReceipt |
    And Wait until documents mainReceiptCostCollector are posted
    And after not more than 60s, PP_Orders are found
      | Identifier | CostDifference |
      | ppOrder    | -90            |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC5
  Scenario: Manual issue and nothing received cannot be closed
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed expecting error containing 'nicht verrechnete Kostendifferenz'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC6
  Scenario: Nothing moved: the order can be closed
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_TC7
  Scenario: Standard costing keeps no order costs: manual issue and main product received can be closed
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | S             |
    And cost elements for material costing methods StandardCosting are active
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 24          | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
