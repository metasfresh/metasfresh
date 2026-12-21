@from:cucumber
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8030_MobileUI_Manufacturing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@ghActions:run_on_executor9
Feature: Receive as issued - the mobile manufacturing REST API shows the line read-only and refuses a manual receipt of it

  # A BOM line with the issue method "Receive as issued" is received automatically at each raw material issue.
  # The mobile receipt screen shows it read-only (JsonFinishedGoodsReceiveLine.readOnly) and the REST service refuses a manual receipt of it.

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

    # The Background runs per scenario: the products are new every time.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | KGM      |
      | reworkProd | KGM      |
    # one portion of the finished good weighs about 200 g
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProd     | PCE                    | KGM                  | 0.2          |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 5 CHF            |
      | reworkProd   | 8 CHF            |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID | Name   |
      | packLU     | packLU |
      | packTU     | packTU |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | Name          | HU_UnitType | IsCurrent |
      | packLUVersion      | packLU     | packLUVersion | LU          | Y         |
      | packTUVersion      | packTU     | packTUVersion | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | packLUItem      | packLUVersion      | 1   | HU       | packTU            |
      | packTUItem      | packTUVersion      | 1   | MI       |                   |

    # BOM 100366 shape
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bom        | mainProd     | 2021-01-02 | bomVersion                |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLine    | bom               | rawProduct   | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLine | bom               | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bom is completed

    And load AD_Workflow:
      | AD_Workflow_ID | Name                   |
      | mobileWorkflow | mobileUI_workflow_test |
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlan   | mobileWorkflow | mainProd     | bomVersion                | false        |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |
    And load M_Warehouse:
      | M_Warehouse_ID | Value        | M_Locator_ID |
      | mainWarehouse  | StdWarehouse | mainLocator  |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_310
  Scenario: The receipt line of a Receive-as-issued co-product is read-only and a manual receipt of it is refused
    Given metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | mainTUPIP               | packTUItem      | mainProd     | 1   | 2000-01-01 |
      | reworkTUPIP             | packTUItem      | reworkProd   | 1   | 2000-01-01 |
    # the mobile job plans the raw material issue, so the raw material must be in stock
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 120      | KGM          | 5         | rawHU1  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    When complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID |
      | ppOrder     |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And process response and extract manufacturing receive lines by product:
      | WorkflowProcess | WorkflowActivity             | M_Product_ID | WorkflowLine   | WorkflowReceivingTargetValues | ReadOnly |
      | mfgWorkflow     | workflowManufacturingReceipt | mainProd     | mainReceiveLn   | mainTarget                    | false    |
      | mfgWorkflow     | workflowManufacturingReceipt | reworkProd   | reworkReceiveLn | reworkTarget                  | true     |

    When create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | WorkflowProcess | WorkflowActivity             | WorkflowLine    | WorkflowReceivingTargetValues |
      | ReceiveFrom | mfgWorkflow     | workflowManufacturingReceipt | reworkReceiveLn | reworkTarget                  |
    Then the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '422' status code
    And the PP_Order_BOMLine reworkBomLine has 0 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual 0
