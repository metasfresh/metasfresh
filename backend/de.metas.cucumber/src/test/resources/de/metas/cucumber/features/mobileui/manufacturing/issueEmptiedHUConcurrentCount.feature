@from:cucumber
@ghActions:run_on_executor7
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8030_MobileUI_Manufacturing
@allure.label.feature:F5003_Inventory
Feature: Manufacturing Mobile UI - issue with reason "emptied" while the same HU is counted

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-03-20T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION

    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | compProd   | PCE      |
      | finProd    | PCE      |

    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | PP_Product_BOMVersions_ID |
      | bom        | finProd      | bomVersion                |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch |
      | bomLine    | bom               | compProd     | 2021-01-02 | 1        |
    And the PP_Product_BOM identified by bom is completed

    And load AD_Workflow:
      | AD_Workflow_ID.Identifier | Name                   |
      | mobileWorkflow            | mobileUI_workflow_test |
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlan   | mobileWorkflow | finProd      | bomVersion                | false        |

    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |

    And metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | M_Warehouse_ID |
      | inventory      | 2026-03-20   | 540008         |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 |
      | inventory      | inventoryLine      | compProd     | 0       | 100      | PCE          |
    And complete inventory with inventoryIdentifier 'inventory'
    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID |
      | inventoryLine      | compHU  |

  Scenario: A count of an HU and a manufacturing issue of the same HU with reason "emptied" at the same moment both complete, the issue after the count
    Given create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | finProd      | 1          | testResource  | 2026-03-20T23:59:00.00Z | 2026-03-20T23:59:00.00Z | 2026-03-20T23:59:00.00Z | Y                | prodPlan               |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID |
      | ppOrder     |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And process response and extract manufacturing step and issueTo HU manufacturing candidate:
      | WorkflowProcess | WorkflowActivity | WorkflowStep | WorkflowStepQRCode |
      | mfgWorkflow     | issueActivity    | issueStep    | issueQRCode        |
    And create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event   | QtyRejected | QtyRejectedReasonCode | WorkflowProcess | WorkflowActivity | WorkflowStep | WorkflowStepQRCode |
      | IssueTo | 99          | E                     | mfgWorkflow     | issueActivity    | issueStep    | issueQRCode        |

    When a 'POST' request with the payload from context to the metasfresh REST-API 'api/v2/manufacturing/event' runs concurrently with a count of M_HU 'compHU' to 90 'PCE': the count locks the HU first and books its qty once the request waits for that lock, and the request fulfills with '200' status code

    Then the M_InventoryLines for the M_HU identified by compHU other than those of the inventory identified by inventory are:
      | DocStatus | QtyBook | QtyCount |
      | CO        | 100     | 90       |
      | CO        | 89      | 0        |
