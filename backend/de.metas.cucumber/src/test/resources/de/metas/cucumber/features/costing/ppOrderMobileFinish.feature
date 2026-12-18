@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Finish production on mobile - the order is closed only when no WIP difference can be left
## F1500: Costing

  # Mobile «finish production» = the user confirmation of the job's last activity.
  # It closes the order as before (settling the difference first) when
  # - nothing was received (main, co- or by-product): with raw material issued by hand the issued value goes to cost of goods sold;
  # - raw material was issued by hand and the main product received, and the settlement leaves no difference.
  # Otherwise the last activity is completed, the planning status becomes complete and the order stays CO: it is no longer
  # offered on mobile, and a responsible person resolves it in «Kostenüberwachung Fertigung». Nothing is booked for it.
  # Closing itself is never refused.
  # Quantities in PCE standing in for kg. Order of 6 finished goods: raw material 30 PCE (5 per piece) = 450 CHF at 15 CHF.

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

    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | PCE      |
      | byProd     | PCE      |
      | kgByProd   | KGM      |

    # Raw material stock: 30 PCE at 15 CHF.
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | PCE          | 15        | inputHU |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 15 CHF           |
      | mainProd     | 15 CHF           |
      | kgByProd     | 0.05 CHF         |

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
      | mainProdItem                       | packTUItem                 | mainProd                | 6   | 2022-01-01 |
      | byProdItem                         | packTUItem                 | byProd                  | 6   | 2022-01-01 |
      | kgByProdItem                       | packTUItem                 | kgByProd                | 370 | 2022-01-01 |

    # The by-product line is planned at quantity 0 (the by-product is not part of the recipe, it just turns up).
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier   | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLine    | bom                          | rawProduct              | 2021-01-02 | 5        | CO            |
      | byProdLine   | bom                          | byProd                  | 2021-01-02 | 0        | BY            |
      | kgByProdLine | bom                          | kgByProd                | 2021-01-02 | 0        | BY            |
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

    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 30           | false           | PCE               | CO            |
      | byProdBomLine                  | ppOrder                | byProd                  | 0            | false           | PCE               | BY            |
      | kgByProdBomLine                | ppOrder                | kgByProd                | 0            | false           | KGM               | BY            |
    # The operator starts the mobile manufacturing job when production begins.
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And store the endpoint path confirming the last activity of the workflow process from the response


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_1
  Scenario: Raw material issued by hand, by-product received, no main product: not closed on mobile, settled by Nachberechnung
    # Reference case: 370 kg (KGM) by-product at 0.05 CHF/kg on a by-product line planned with quantity 0, no main product.
    # Main product received 0 - issued 450 = CostDifference -450; nothing is settled on mobile.
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | kgByProdBomLine     | kgByHU             | N               | 0     | N               | 1     | N               | 370         | kgByProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -450           |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And a 'GET' request is sent to metasfresh REST-API 'api/v2/userWorkflows/launchers?applicationId=mfg' and fulfills with '200' status code
    And the mobile job list in the response does not offer the PP_Order identified by ppOrder
    # The responsible person settles it in «Kostenüberwachung Fertigung».
    When the manufacturing order identified by ppOrder is distributed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distribution                    | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distribution are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_2
  Scenario: Main product received on mobile without raw material issued by hand: not closed, hidden on mobile until set back to planning
    # «Komponenten zuteilen erzwingen» off: with it on, the finish is refused (the raw material line, a component to issue by hand, is never issued).
    And set MobileUI_MFG_Config IsEnforceComponentIssue to 'N'
    And process response and extract manufacturing line and receiving target values:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier | Coproduct |
      | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         | N         |
    And create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | QtyReceived | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | ReceiveFrom | 6           | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | P              |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    # Finishing completes the planning, as a close would.
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | C              |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And a 'GET' request is sent to metasfresh REST-API 'api/v2/userWorkflows/launchers?applicationId=mfg' and fulfills with '200' status code
    And the mobile job list in the response does not offer the PP_Order identified by ppOrder
    # «Status: Planung» offers it on mobile again.
    When change planning status to PLANNING for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | P              |
    And a 'GET' request is sent to metasfresh REST-API 'api/v2/userWorkflows/launchers?applicationId=mfg' and fulfills with '200' status code
    And the mobile job list in the response offers the PP_Order identified by ppOrder


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_3
  Scenario: Raw material issued by hand and main product received: settled and closed on mobile as before
    # Issued 450, main product 6 x 15 = 90 received at its current cost: CostDifference -360, settled by the mobile finish.
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 6           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distribution                    | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distribution are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_4
  Scenario: Raw material issued by hand and nothing received: closed on mobile as before
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distribution                    | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distribution are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_5
  Scenario: Nothing issued and nothing received: closed on mobile as before
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_6
  Scenario: By-product received without raw material issued by hand: not closed on mobile; the document action Close is not refused
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | byProdBomLine       | byHU               | N               | 0     | N               | 1     | N               | 6           | byProdItem                         |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | C              |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_MF_7
  Scenario: Not closed on mobile, set back to planning, missing main product received on mobile, finished again: settled and closed
    And process response and extract manufacturing line and receiving target values:
      | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier | Coproduct |
      | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         | N         |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | byProdBomLine       | byHU               | N               | 0     | N               | 1     | N               | 6           | byProdItem                         |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus | CostDifference |
      | ppOrder    | CO        | C              | -450           |
    When change planning status to PLANNING for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And a 'GET' request is sent to metasfresh REST-API 'api/v2/userWorkflows/launchers?applicationId=mfg' and fulfills with '200' status code
    Then the mobile job list in the response offers the PP_Order identified by ppOrder
    # Main product 6 x 15 = 90 received on mobile: CostDifference 90 - 450 = -360.
    When create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | QtyReceived | WorkflowProcess.Identifier | WorkflowActivity.Identifier | WorkflowLine.Identifier | WorkflowReceivingTargetValues.Identifier |
      | ReceiveFrom | 6           | mfgJob                     | receiveActivity             | receiveLine             | receivingTargets                         |
    And the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '200' status code
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | CostDifference |
      | ppOrder    | CO        | -360           |
    And a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CL        | C              |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distribution                    | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distribution are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
