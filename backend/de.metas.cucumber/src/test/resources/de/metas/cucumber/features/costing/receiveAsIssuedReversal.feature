@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
@ghActions:run_on_executor9
Feature: Receive as issued - reversing a raw material issue or an automatic co-product receipt
## F1500: Costing

  # A raw material issue and the co-product receipt it triggers (issue method "Receive as issued") are independent documents:
  # reversing one never reverses the other. The receipt is cumulative: at each processed raw issue the co-product line receives
  #   max(issued kg of the completed (not reversed) raw issues x 20 / 120 - kg already received by its completed receipts, 0)
  # so a reversal is made good by the next issue, and an over-received line receives nothing until the issues catch up.
  # Reversing a receipt whose rework HU was already used is refused by the standard HU check of the receipt reversal.
  # BOM shape: finished good in PCE (1 PCE = 0.2 KGM), raw 120 % KGM, rework co-product -20 % KGM: 60 kg raw -> 10 kg rework.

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
      | rawProduct | KGM      |
      | reworkProd | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProd     | PCE                    | KGM                  | 0.2          |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 5 CHF            |
      | reworkProd   | 8 CHF            |

    # rework only, no finished good on the BOM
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

    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU2  |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU3  |
    # 500 PCE x 0.2 kg: 120 kg raw planned, 20 kg rework
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |

    # 60 kg issued: 60 x 20 / 120 = 10 kg rework
    And the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And the issue PP_Cost_Collector on PP_Order_BOMLine rawBomLine with MovementQty 60 is identified by issueCC1
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 is identified by receipt1
    And the co-product HU received on PP_Order_BOMLine reworkBomLine by the cost collector with MovementQty -10 is identified by reworkHU1
    # 120 kg issued: 20 kg -> 20 - 10 = 10 kg rework
    And the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine rawBomLine
    And the issue PP_Cost_Collector on PP_Order_BOMLine rawBomLine with MovementQty 60 besides issueCC1 is identified by issueCC2
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides receipt1 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20
    And the PP_Order_BOMLine rawBomLine has QtyDeliveredActual 120


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_220
  Scenario: Reversing a raw issue keeps both rework receipts; the over-received line receives nothing until the issues catch up
    When the PP_Cost_Collector identified by issueCC2 is reversed as issueCC2Reversal

    Then the PP_Cost_Collector identified by issueCC2 has DocStatus RE
    And the PP_Cost_Collector identified by receipt1 has DocStatus CO
    And the PP_Cost_Collector identified by receipt2 has DocStatus CO
    And the PP_Order_BOMLine rawBomLine has QtyDeliveredActual 60
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20

    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory4     | inventoryLine4     | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | KGM          | 5         | rawHU4  |
      | inventory5     | inventoryLine5     | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | KGM          | 5         | rawHU5  |

    # 90 kg issued: 15 kg target < 20 kg received -> nothing received, never a negative receipt
    When the handling unit identified by rawHU4 is issued whole to PP_Order_BOMLine rawBomLine
    Then the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20

    # 120 kg issued: 20 kg target = 20 kg received -> nothing received
    When the handling unit identified by rawHU5 is issued whole to PP_Order_BOMLine rawBomLine
    Then the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20

    # 180 kg issued: 30 kg target - 20 kg received -> 10 kg received
    When the handling unit identified by rawHU3 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides receipt1,receipt2 is identified by receipt3
    And the PP_Order_BOMLine reworkBomLine has 3 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -30


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_230
  Scenario: Reversing a rework receipt keeps the raw issues; the next issue receives the reversed quantity again with its own share
    When the PP_Cost_Collector identified by receipt1 is reversed as receipt1Reversal

    Then the PP_Cost_Collector identified by receipt1 has DocStatus RE
    And the PP_Cost_Collector identified by issueCC1 has DocStatus CO
    And the PP_Cost_Collector identified by issueCC2 has DocStatus CO
    And M_HU are validated:
      | M_HU_ID   | HUStatus |
      | reworkHU1 | D        |
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10
    And the PP_Order_BOMLine rawBomLine has QtyDeliveredActual 120

    # 180 kg issued: 30 kg target - 10 kg received (the reversed receipt no longer counts) -> 20 kg received
    When the handling unit identified by rawHU3 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -20 is identified by receipt3
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -30


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_240
  Scenario: Reversing a raw issue and a rework receipt; the next issue receives the share of the issued total
    When the PP_Cost_Collector identified by issueCC2 is reversed as issueCC2Reversal
    And the PP_Cost_Collector identified by receipt2 is reversed as receipt2Reversal

    Then the PP_Cost_Collector identified by issueCC2 has DocStatus RE
    And the PP_Cost_Collector identified by receipt2 has DocStatus RE
    And the PP_Cost_Collector identified by receipt1 has DocStatus CO
    And the PP_Order_BOMLine rawBomLine has QtyDeliveredActual 60
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10

    # 120 kg issued: 20 kg target - 10 kg received -> 10 kg received
    When the handling unit identified by rawHU3 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides receipt1 is identified by receipt3
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_250
  Scenario: Part of the rework HU was issued to another order - reversing its receipt is refused and nothing changes
    # a second order that uses the rework as raw material: 100 PCE x 0.2 kg = 20 kg rework
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd2  | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProd2    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bom2       | mainProd2    | 2021-01-02 | bom2Version               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod |
      | reworkLine2 | bom2              | reworkProd   | 2021-01-02 | 100      | true            | CO            | KGM               | Backflush   |
    And the PP_Product_BOM identified by bom2 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlan2  | mobileWorkflow | mainProd2    | bom2Version               | false        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder2    | MOP         | mainProd2    | 100        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan2              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | reworkInputLine     | ppOrder2    | reworkProd   | 20           | true            | KGM               | CO            |
    # 4 of the 10 kg of the rework HU are used
    And 4 KGM of the handling unit identified by reworkHU1 are issued to PP_Order_BOMLine reworkInputLine
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder2    |
    And the issue PP_Cost_Collector on PP_Order_BOMLine reworkInputLine with MovementQty 4 is identified by reworkIssueCC
    # the 4 kg were split off; 6 kg stay in the rework HU, which keeps the status Issued (I) the partial issue gave it
    And M_HU are validated:
      | M_HU_ID   | HUStatus |
      | reworkHU1 | I        |
    And validate M_HU_Storage:
      | M_HU_ID   | M_Product_ID | Qty   |
      | reworkHU1 | reworkProd   | 6.000 |

    When reversing the PP_Cost_Collector identified by receipt1 fails with an error containing Quantity mismatch between sum quantity of HUs and cost collector

    Then the PP_Cost_Collector identified by receipt1 has DocStatus CO
    And M_HU are validated:
      | M_HU_ID   | HUStatus |
      | reworkHU1 | I        |
    And validate M_HU_Storage:
      | M_HU_ID   | M_Product_ID | Qty   |
      | reworkHU1 | reworkProd   | 6.000 |
    And the PP_Cost_Collector identified by reworkIssueCC has DocStatus CO
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_255
  Scenario: The rework HU was moved to another locator - reversing its receipt is refused and nothing changes
    Given metasfresh contains M_Locator:
      | Identifier   | M_Warehouse_ID | Value        | IsDefault |
      | otherLocator | 540008         | otherLocator | N         |
    And the HU identified by reworkHU1 is moved to M_Locator otherLocator

    When reversing the PP_Cost_Collector identified by receipt1 fails with an error containing M_Locator_ID mismatch between HU and cost collector

    Then the PP_Cost_Collector identified by receipt1 has DocStatus CO
    And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20
