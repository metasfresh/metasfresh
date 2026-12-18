@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Finish production on mobile without raw material issued by hand - the order is closed only when no WIP difference is left
## F1500: Costing

  # Repacking / label order: the only component is issued only for what was received (IssueMethod 9), nothing is issued by hand.
  # Nothing is settled for such an order on mobile, so finishing closes it only if its WIP difference is already 0;
  # otherwise the planning status becomes complete and the order stays CO for a responsible person.
  # Shortcut: on mobile the foil is issued with the receipt; here a desktop step issues it before the receipt.
  # The WIP is the same, and the close decision reads only quantities and costs.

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
      | foil       | PCE      |

    # Foil stock: 6 PCE at 15 CHF in one HU.
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | foilInventory  | foilInventoryLine  | 2024-03-20   | 540008         | foil         | 0       | 6        | PCE          | 15        | foilHU  |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | foil         | 15 CHF           |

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

    # The only component is issued only for what was received (IssueMethod 9): no raw material is issued by hand.
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType | IssueMethod |
      | foilLine   | bom                          | foil                    | 2021-01-02 | 1        | CO            | 9           |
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
      | foilBomLine                    | ppOrder                | foil                    | 6            | false           | PCE               | CO            |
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
  @Id:S33815_AI_1
  Scenario: Only auto-issued foil, receipt valued at what was issued: closed on mobile, nothing settled
    # Foil 6 x 15 = 90 issued, main product 6 x 15 = 90 received: no WIP difference.
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 15 CHF           |
    And the handling unit identified by foilHU is issued whole to PP_Order_BOMLine foilBomLine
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
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################
  @from:cucumber
  @Id:S33815_AI_2
  Scenario: Only auto-issued foil, receipt valued above what was issued: not closed on mobile, nothing settled
    # Foil 6 x 15 = 90 issued, main product 6 x 20 = 120 received: -30 stay on WIP for the responsible person.
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 20 CHF           |
    And the handling unit identified by foilHU is issued whole to PP_Order_BOMLine foilBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 6           | mainProdItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | PlanningStatus |
      | ppOrder    | CO        | C              |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | -30         |
    And a 'GET' request is sent to metasfresh REST-API 'api/v2/userWorkflows/launchers?applicationId=mfg' and fulfills with '200' status code
    And the mobile job list in the response does not offer the PP_Order identified by ppOrder
