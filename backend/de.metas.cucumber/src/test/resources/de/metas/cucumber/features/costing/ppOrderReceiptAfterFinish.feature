@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Main product received after production was finished, then post-calculated
## F1500: Costing

  # Production finished but order not closed (stays CO); the missing main product is received later.
  # Then Nachberechnung (post calculation) settles the residual and closes the order.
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


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_RF_1A
  Scenario: Finished, not closed: missing main product received from the desktop planning
    # Order 8 PCE, 40 raw required and issued: 40 x 15 = 600. Received 4 x 15 = 60 (planning completed). Then 4 more from the planning.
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
    When receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU2            | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    Then complete planning for PP_Order:
      | PP_Order_ID.Identifier | OPT.ErrorMessage |
      | ppOrder                | Already COMPLETE |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -540           |
    And the manufacturing order identified by ppOrder is closed expecting AD_Message ManufacturingOrderUnprocessedCandidates


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_RF_1B
  Scenario: Finished, not closed: missing main product received on the mobile manufacturing job, then post-calculated
    # Order 8 PCE, 40 raw issued: 600. Received 4 x 15 = 60 (planning completed). Mobile receipt 4 x 15 = 60. Residual 480.
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    # The operator starts the mobile manufacturing job when production begins.
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And process response and extract manufacturing line and receiving target values:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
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
    When create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | QtyReceived | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | ReceiveFrom | 4           | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -480           |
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
  @Id:S33815_RF_2
  Scenario: Mobile-only job: issue and receipt keep the planning open; finish production completes it
    # Order 2 PCE, 10 raw required. Mobile issue 10 x 15 = 150; mobile receipt 2 x 15 = 30. Residual 120.
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 2          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 10           | false           | PCE               | CO            |
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And process response and extract manufacturing step and issueTo HU manufacturing candidate:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowStep.Identifier | WorkflowStepQRCode.Identifier | WorkflowStepIndex |
      | mfgJob                     | issueActivity               | issueStep               | issueStepQRCode               | 0                 |
    And process response and extract manufacturing line and receiving target values:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event   | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowStep.Identifier | WorkflowStepQRCode.Identifier |
      | IssueTo | mfgJob                     | issueActivity               | issueStep               | issueStepQRCode               |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    And create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | ReceiveFrom | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | P              | -120           |
    When store the endpoint path confirming the last activity of the workflow process from the response
    And a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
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
  @Id:S33815_RF_3
  Scenario: Reopened order: missing main product received on the mobile manufacturing job, then post-calculated again
    # Order 8 PCE, 40 raw issued: 600. Received 4 x 15 = 60; Nachberechnung 540 -> CL. Wieder öffnen; mobile receipt of the missing 4.
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 8          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 40           | false           | PCE               | CO            |
    # The operator starts the mobile manufacturing job when production begins.
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And process response and extract manufacturing line and receiving target values:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And the handling unit identified by extraHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 4           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Orders are found
      | Identifier | CostDifference |
      | ppOrder    | -540           |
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
    When create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | QtyReceived | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | ReceiveFrom | 4           | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    # Current cost of the main product after the first post-calculation: 600 / 4 = 150 -> 4 x 150 = 600 received.
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | 600            |
    And the manufacturing order identified by ppOrder is distributed
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
