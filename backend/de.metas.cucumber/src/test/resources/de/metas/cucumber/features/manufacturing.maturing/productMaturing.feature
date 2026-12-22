@from:cucumber
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8031_Manufacturing_Workflows
@F8031
@ghActions:run_on_executor6
Feature: Maturing scenarios
## F8031: Maturing

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-01-01T16:00:00+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And metasfresh contains M_Products:
      | Identifier  |
      | maturedGood |
      | rawGood     |

    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | PP_Product_BOMVersions_ID |
      | bom_1      | maturedGood  | bomVersions_1             |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | QtyBatch |
      | boml_1     | bom_1             | rawGood      | 1        |
    And the PP_Product_BOM identified by bom_1 is completed
    And load M_Warehouse:
      | M_Warehouse_ID    | Value        |
      | maturingWarehouse | StdWarehouse |
    And load M_Locator:
      | M_Locator_ID      | M_Warehouse_ID    | Value      |
      | locatorHauptlager | maturingWarehouse | Hauptlager |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540006        |
    And metasfresh contains M_Maturing_Configurations
      | Identifier     | Name           |
      | maturingConfig | maturingConfig |
    And metasfresh contains M_Maturing_Configuration_Lines
      | Identifier         | M_Maturing_Configuration_ID | From_Product_ID | Matured_Product_ID | MaturityAge |
      | maturingConfigLine | maturingConfig              | rawGood         | maturedGood        | 5           |
    And metasfresh contains PP_Product_Plannings
      | Identifier   | M_Product_ID | IsCreatePlan | M_Warehouse_ID    | IsMatured | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | PP_Product_BOMVersions_ID |
      | prodPlanning | maturedGood  | false        | maturingWarehouse | true      | maturingConfig              | maturingConfigLine               | bomVersions_1             |

  @from:cucumber
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8031_Manufacturing_Workflows
@F8031
  @Id:S0382_100
  Scenario: Happy flow, raw good product HU created via inventory, maturing candidate created and processed
    When metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | DocumentNo   | M_Warehouse_ID    |
      | maturingInv    | 2024-01-01   | maturingInv1 | maturingWarehouse |

    And metasfresh contains M_AttributeSetInstance with identifier "huASI_10":
  """
  {
    "attributeInstances":[
      {
        "attributeCode":"ProductionDate",
          "valueStr":"2023-01-01"
      }
    ]
  }
  """

    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID | UOM.X12DE355 |
      | maturingInv    | maturing_inv_10    | rawGood      | 0       | 10       | huASI_10                  | PCE          |
    And complete inventory with inventoryIdentifier 'maturingInv'

    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID       |
      | maturing_inv_10    | rawgood_hu_10 |
    And validate M_HU_Storage:
      | M_HU_Storage_ID | M_HU_ID       | M_Product_ID | Qty |
      | maturing_hus_10 | rawgood_hu_10 | rawGood      | 10  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    Then after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | Issue_HU_ID   |
      | oc_1       | false     | maturedGood  | bom_1             | prodPlanning           | 540006        | 10 PCE     | 10 PCE       | 0 PCE        | 2023-05-31T22:00:00Z | 2023-05-31T22:00:00Z | false    | true       | maturingConfig              | maturingConfigLine               | rawgood_hu_10 |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    # Intentionally NOT converted to the generic "AD_Process ... is run" step (unlike
    # CreateMaturingCandidates above):
    # - A synchronous run only enqueues its selection.
    # - Its close chain needs the scheduler's own async RUN_ONCE dispatch to flip IsClosed.
    # - Run synchronously, the candidate stays unclosed. Do not convert this line.
    And AD_Scheduler for classname 'org.eevolution.productioncandidate.process.PP_Order_Candidate_AlreadyMaturedForOrdering' is ran once

    And after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | Issue_HU_ID   |
      | oc_1       | true      | maturedGood  | bom_1             | prodPlanning           | 540006        | 10 PCE     | 0 PCE        | 10 PCE       | 2023-05-31T22:00:00Z | 2023-05-31T22:00:00Z | true     | true       | maturingConfig              | maturingConfigLine               | rawgood_hu_10 |

    And after not more than 60s, load PP_Order by candidate id: oc_1
      | PP_Order_ID | QtyEntered |
      | ppOrder_1   | 10         |

    And after not more than 60s, PP_Orders are found
      | Identifier | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyOrdered | DatePromised         | DocStatus |
      | ppOrder_1  | maturedGood  | bom_1             | prodPlanning           | 540006        | 10 PCE     | 10         | 2023-05-31T22:00:00Z | CL        |

    And load manufactured HU for PP_Order:
      | PP_Order_ID | M_HU_ID           |
      | ppOrder_1   | maturedGood_hu_10 |

    And validate M_HUs:
      | M_HU_ID           | HUStatus | M_Locator_ID      |
      | maturedGood_hu_10 | A        | locatorHauptlager |
      | rawgood_hu_10     | D        | locatorHauptlager |

    And validate M_HU_Storage:
      | M_HU_Storage_ID    | M_HU_ID           | M_Product_ID | Qty |
      | maturedGood_hus_10 | maturedGood_hu_10 | maturedGood  | 10  |
      | maturing_hus_10    | rawgood_hu_10     | rawGood      | 0   |


  @from:cucumber
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8031_Manufacturing_Workflows
@F8031
  @Id:S0382_200
  Scenario: Maturing candidate created, then HU qty is adjusted. Maturing candidate is updated
    When metasfresh contains M_Inventories:
      | M_Inventory_ID.Identifier | MovementDate | DocumentNo   | M_Warehouse_ID    |
      | maturingInv2              | 2024-01-01   | maturingInv2 | maturingWarehouse |

    And metasfresh contains M_AttributeSetInstance with identifier "huASI_20":
  """
  {
    "attributeInstances":[
      {
        "attributeCode":"ProductionDate",
          "valueStr":"2023-02-01"
      }
    ]
  }
  """

    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID.Identifier | M_InventoryLine_ID.Identifier | M_Product_ID.Identifier | QtyBook | QtyCount | OPT.M_AttributeSetInstance_ID.Identifier | UOM.X12DE355 |
      | maturingInv2              | maturing_inv_20               | rawGood                 | 0       | 20       | huASI_20                                 | PCE          |
    And complete inventory with inventoryIdentifier 'maturingInv2'

    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID.Identifier | M_HU_ID.Identifier |
      | maturing_inv_20               | rawgood_hu_20      |
    And validate M_HU_Storage:
      | M_HU_Storage_ID.Identifier | M_HU_ID.Identifier | M_Product_ID.Identifier | Qty |
      | rawgood_hus_20             | rawgood_hu_20      | rawGood                 | 20  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    And after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | Issue_HU_ID   |
      | oc_2       | false     | maturedGood  | bom_1             | prodPlanning           | 540006        | 20 PCE     | 20 PCE       | 0 PCE        | 2023-06-30T22:00:00Z | 2023-06-30T22:00:00Z | false    | true       | maturingConfig              | maturingConfigLine               | rawgood_hu_20 |

    And update M_HU_Storage:
      | M_HU_Storage_ID | Qty |
      | rawgood_hus_20  | 15  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    Then after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | Issue_HU_ID   |
      | oc_2       | false     | maturedGood  | bom_1             | prodPlanning           | 540006        | 15 PCE     | 15 PCE       | 0 PCE        | 2023-06-30T22:00:00Z | 2023-06-30T22:00:00Z | false    | true       | maturingConfig              | maturingConfigLine               | rawgood_hu_20 |


  @from:cucumber
@allure.label.epic:E0160_Manufacturing_Execution
@allure.label.feature:F8031_Manufacturing_Workflows
@F8031
  @Id:S0382_300
  Scenario: Maturing candidate created, then HU is disposed. Maturing candidate is deleted.
    When metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | DocumentNo   | M_Warehouse_ID    |
      | maturingInv3   | 2024-01-01   | maturingInv3 | maturingWarehouse |

    And metasfresh contains M_AttributeSetInstance with identifier "huASI_30":
  """
  {
    "attributeInstances":[
      {
        "attributeCode":"ProductionDate",
          "valueStr":"2023-02-01"
      }
    ]
  }
  """

    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID | UOM.X12DE355 |
      | maturingInv3   | maturing_inv_30    | rawGood      | 0       | 30       | huASI_30                  | PCE          |
    And complete inventory with inventoryIdentifier 'maturingInv3'

    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID       |
      | maturing_inv_30    | rawgood_hu_30 |
    And validate M_HU_Storage:
      | M_HU_Storage_ID | M_HU_ID       | M_Product_ID | Qty |
      | rawgood_hus_30  | rawgood_hu_30 | rawGood      | 30  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    And after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | Issue_HU_ID   |
      | oc_3       | false     | maturedGood  | bom_1             | prodPlanning           | 540006        | 30 PCE     | 30 PCE       | 0 PCE        | 2023-06-30T22:00:00Z | 2023-06-30T22:00:00Z | false    | true       | maturingConfig              | maturingConfigLine               | rawgood_hu_30 |

    And M_HU are disposed:
      | M_HU_ID       | MovementDate         |
      | rawgood_hu_30 | 2024-01-01T21:00:00Z |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    Then after not more than 60s, no PP_Order_Candidates are found for Issue_HU_ID: 'rawgood_hu_30'


  @from:cucumber
  @allure.label.epic:E0160_Manufacturing_Execution
  @allure.label.feature:F8031_Manufacturing_Workflows
  @allure.label.feature:F1500_Costing
  @allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
  @allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
  @F8031
  @Id:S34660_maturing_distributes
  Scenario: Maturing distributes the cost remainder (CHF) of the matured good before the maturing order is closed - raw good at 5 CHF, matured good at 3 CHF
    # 10 PCE raw good issued at 5 CHF = 50 CHF, 10 PCE matured good received at 3 CHF = 30 CHF: cost remainder 20 CHF.
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | M             |
    And cost elements for material costing methods MovingAverageInvoice are active
    And metasfresh contains M_Products:
      | Identifier    |
      | maturedGoodS1 |
      | rawGoodS1     |

    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID  | PP_Product_BOMVersions_ID |
      | bom_S1     | maturedGoodS1 | bomVersions_S1            |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | QtyBatch | ComponentType |
      | boml_S1_1  | bom_S1            | rawGoodS1    | 1        | CO            |
    And the PP_Product_BOM identified by bom_S1 is completed
    And metasfresh contains M_Maturing_Configurations
      | Identifier       | Name             |
      | maturingConfigS1 | maturingConfigS1 |
    And metasfresh contains M_Maturing_Configuration_Lines
      | Identifier           | M_Maturing_Configuration_ID | From_Product_ID | Matured_Product_ID | MaturityAge |
      | maturingConfigLineS1 | maturingConfigS1            | rawGoodS1       | maturedGoodS1      | 5           |
    And metasfresh contains PP_Product_Plannings
      | Identifier     | M_Product_ID  | IsCreatePlan | M_Warehouse_ID    | IsMatured | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | PP_Product_BOMVersions_ID |
      | prodPlanningS1 | maturedGoodS1 | false        | maturingWarehouse | true      | maturingConfigS1            | maturingConfigLineS1             | bomVersions_S1            |
    When metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | DocumentNo    | M_Warehouse_ID    |
      | maturingInvS1  | 2024-01-01   | maturingInvS1 | maturingWarehouse |

    And metasfresh contains M_AttributeSetInstance with identifier "huASI_S1":
  """
  {
    "attributeInstances":[
      {
        "attributeCode":"ProductionDate",
          "valueStr":"2023-01-01"
      }
    ]
  }
  """

    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID | UOM.X12DE355 |
      | maturingInvS1  | maturing_inv_S1    | rawGoodS1    | 0       | 10       | huASI_S1                  | PCE          |
    And complete inventory with inventoryIdentifier 'maturingInvS1'

    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID       |
      | maturing_inv_S1    | rawgood_hu_S1 |

    And update current costs
      | M_Product_ID  | CurrentCostPrice |
      | rawGoodS1     | 5 CHF            |
      | maturedGoodS1 | 3 CHF            |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    Then after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID  | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing |
      | oc_S1      | false     | maturedGoodS1 | bom_S1            | prodPlanningS1         | 540006        | 10 PCE     | 10 PCE       | 0 PCE        | 2023-05-31T22:00:00Z | 2023-05-31T22:00:00Z | false    | true       |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And AD_Scheduler for classname 'org.eevolution.productioncandidate.process.PP_Order_Candidate_AlreadyMaturedForOrdering' is ran once

    And after not more than 60s, load PP_Order by candidate id: oc_S1
      | PP_Order_ID | QtyEntered |
      | ppOrder_mS1 | 10         |

    And after not more than 60s, PP_Orders are found
      | Identifier  | DocStatus |
      | ppOrder_mS1 | CL        |
    And PP_Order ppOrder_mS1 has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder_mS1 are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |


  @from:cucumber
  @allure.label.epic:E0160_Manufacturing_Execution
  @allure.label.feature:F8031_Manufacturing_Workflows
  @allure.label.feature:F1500_Costing
  @allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
  @allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
  @F8031
  @Id:S34660_postingError_maturing_closesWithoutDistribution
  Scenario: A posting error before the close does not undo the maturing: the maturing order is closed without a cost difference distribution
    # Two co-products whose M_Product.CoProductCostDistributionPercent add up to 110 % make the posting of the maturing order's cost collectors fail.
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | M             |
    And cost elements for material costing methods MovingAverageInvoice are active
    And metasfresh contains M_Products:
      | Identifier    |
      | maturedGoodS2 |
      | rawGoodS2     |
      | coProdAS2     |
      | coProdBS2     |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID  | PP_Product_BOMVersions_ID |
      | bom_S2     | maturedGoodS2 | bomVersions_S2            |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | QtyBatch | ComponentType |
      | boml_S2_1  | bom_S2            | rawGoodS2    | 1        | CO            |
      | boml_S2_2  | bom_S2            | coProdAS2    | -1       | CP            |
      | boml_S2_3  | bom_S2            | coProdBS2    | -1       | CP            |
    And the PP_Product_BOM identified by bom_S2 is completed
    And metasfresh contains M_Maturing_Configurations
      | Identifier       | Name             |
      | maturingConfigS2 | maturingConfigS2 |
    And metasfresh contains M_Maturing_Configuration_Lines
      | Identifier           | M_Maturing_Configuration_ID | From_Product_ID | Matured_Product_ID | MaturityAge |
      | maturingConfigLineS2 | maturingConfigS2            | rawGoodS2       | maturedGoodS2      | 5           |
    And metasfresh contains PP_Product_Plannings
      | Identifier     | M_Product_ID  | IsCreatePlan | M_Warehouse_ID    | IsMatured | M_Maturing_Configuration_ID | M_Maturing_Configuration_Line_ID | PP_Product_BOMVersions_ID |
      | prodPlanningS2 | maturedGoodS2 | false        | maturingWarehouse | true      | maturingConfigS2            | maturingConfigLineS2             | bomVersions_S2            |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | coProdAS2               | 60                               |
      | coProdBS2               | 50                               |
    When metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | DocumentNo    | M_Warehouse_ID    |
      | maturingInvS2  | 2024-01-01   | maturingInvS2 | maturingWarehouse |

    And metasfresh contains M_AttributeSetInstance with identifier "huASI_S2":
  """
  {
    "attributeInstances":[
      {
        "attributeCode":"ProductionDate",
          "valueStr":"2023-01-01"
      }
    ]
  }
  """

    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID | UOM.X12DE355 |
      | maturingInvS2  | maturing_inv_S2    | rawGoodS2    | 0       | 10       | huASI_S2                  | PCE          |
    And complete inventory with inventoryIdentifier 'maturingInvS2'

    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID       |
      | maturing_inv_S2    | rawgood_hu_S2 |

    And update current costs
      | M_Product_ID  | CurrentCostPrice |
      | rawGoodS2     | 5 CHF            |
      | maturedGoodS2 | 3 CHF            |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And the AD_Process with value 'PP_Order_Candidate_CreateMaturingCandidates' is run

    Then after not more than 60s, PP_Order_Candidates are found
      | Identifier | Processed | M_Product_ID  | PP_Product_BOM_ID | PP_Product_Planning_ID | S_Resource_ID | QtyEntered | QtyToProcess | QtyProcessed | DatePromised         | DateStartSchedule    | IsClosed | IsMaturing |
      | oc_S2      | false     | maturedGoodS2 | bom_S2            | prodPlanningS2         | 540006        | 10 PCE     | 10 PCE       | 0 PCE        | 2023-05-31T22:00:00Z | 2023-05-31T22:00:00Z | false    | true       |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes

    And AD_Scheduler for classname 'org.eevolution.productioncandidate.process.PP_Order_Candidate_AlreadyMaturedForOrdering' is ran once

    And after not more than 60s, load PP_Order by candidate id: oc_S2
      | PP_Order_ID | QtyEntered |
      | ppOrder_mS2 | 10         |

    And after not more than 60s, PP_Orders are found
      | Identifier  | DocStatus |
      | ppOrder_mS2 | CL        |
    And PP_Order ppOrder_mS2 has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
