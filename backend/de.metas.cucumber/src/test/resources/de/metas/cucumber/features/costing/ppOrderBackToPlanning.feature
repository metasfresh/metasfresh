@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Finished order set back to planning (C -> P) without reversal, then post-calculated
## F1500: Costing

  # Production finished (planning C) but the order stays CO; «Wieder für Produktion freigeben» sets the planning status back to P (nothing is reversed),
  # the missing main product is received on the desktop and processed with «Verarbeiten», then post-calculated.
  # Raw material issued by hand at 15 CHF; main product received at its current cost. Amounts in CHF.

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
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | PCE      |
    # Raw material stock: 30 PCE + 10 PCE at 15 CHF.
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
      | mainProdItem                       | packTUItem                 | mainProd                | 4   | 2022-01-01 |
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


  # Order 8 PCE, 40 raw required and issued (30 + 10 PCE): 40 x 15 = 600. Received 4 x 15 = 60, «Verarbeiten» -> CO / C, CostDifference -540.

# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_BP_A
  Scenario: Back to planning: missing main product received on the desktop, «Verarbeiten», then Nachberechnung
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -540           |
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type ComponentIssue with total MovementQty 40
    And PP_Order ppOrder has 1 completed PP_Cost_Collector of type MaterialReceipt with total MovementQty 4
    # The «Produzieren» dialog («Status: Planung», «Status: Review») does not set a complete planning back ...
    When change planning status to PLANNING for PP_Order:
      | PP_Order_ID | ErrorMessage                  |
      | ppOrder     | Cannot change planning status |
    And change planning status to REVIEW for PP_Order:
      | PP_Order_ID | ErrorMessage                  |
      | ppOrder     | Cannot change planning status |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | C              |
    # ... the separate action «Wieder für Produktion freigeben» does
    And release PP_Order for production again:
      | PP_Order_ID |
      | ppOrder     |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | P              | -540           |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU2            | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    # Only the new receipt candidate is processed; the earlier issues are not booked again.
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -480           |
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type ComponentIssue with total MovementQty 40
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type MaterialReceipt with total MovementQty 8
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And PP_Order ppOrder has 1 completed PP_Cost_Collector of type CostDifferenceDistribution with total MovementQty 0
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type ComponentIssue with total MovementQty 40
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_BP_B
  Scenario: Back to planning after Wieder öffnen: closed with a difference, reopened, set to P, desktop receipt, «Verarbeiten», Nachberechnung
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -540           |
    # Closed with the difference: Nachberechnung discharges 540 -> CL.
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | firstDistribution               | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents firstDistribution are posted
    And the AD_Process with value 'PP_Order_UnClose' is run on the records identified by 'ppOrder'
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | C              |
    When release PP_Order for production again:
      | PP_Order_ID |
      | ppOrder     |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU2            | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    # Current cost of the main product after the first post-calculation: 600 / 4 = 150 -> 4 x 150 = 600 received.
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | 600            |
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type ComponentIssue with total MovementQty 40
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type MaterialReceipt with total MovementQty 8
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type CostDifferenceDistribution with total MovementQty 0
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_BP_C
  Scenario: Back to planning, desktop receipt without «Verarbeiten»: Nachberechnung is refused, the order stays CO
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -540           |
    And release PP_Order for production again:
      | PP_Order_ID |
      | ppOrder     |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU2            | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    # No «Verarbeiten»: the receipt candidate stays unprocessed, the close inside Nachberechnung refuses it.
    When the manufacturing order identified by ppOrder is distributed expecting AD_Message ManufacturingOrderUnprocessedCandidates
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | P              | -540           |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And PP_Order ppOrder has 1 completed PP_Cost_Collector of type MaterialReceipt with total MovementQty 4
    And PP_Order ppOrder has 2 completed PP_Cost_Collector of type ComponentIssue with total MovementQty 40
    # Recovery: «Verarbeiten», then Nachberechnung works.
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_BP_D
  Scenario: Back to planning is refused for a closed order
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    When release PP_Order for production again:
      | PP_Order_ID | ErrorCode                     |
      | ppOrder     | PPOrderReleaseAgainNotAllowed |
    # The «Produzieren» dialog («Status: Planung») does not set it back to planning either
    And change planning status to PLANNING for PP_Order:
      | PP_Order_ID | ErrorMessage                  |
      | ppOrder     | Cannot change planning status |
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |


# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_BP_E
  Scenario: Back to planning is refused while the order is still in production (planning status Planning or Review)
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | P              |
    When release PP_Order for production again:
      | PP_Order_ID | ErrorCode                     |
      | ppOrder     | PPOrderReleaseAgainNotAllowed |
    And change planning status to REVIEW for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And release PP_Order for production again:
      | PP_Order_ID | ErrorCode                     |
      | ppOrder     | PPOrderReleaseAgainNotAllowed |
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | R              |
