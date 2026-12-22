@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
@ghActions:run_on_executor9
Feature: Receive as issued - the co-product is received automatically at each processed raw material issue
## F1500: Costing

  # A co-product (CP) or by-product (BY) line with the issue method "Receive as issued" (ReceiveAsIssued) is received automatically, in the
  # same step, each time a raw material issue of the order is processed:
  #   target = issued qty of the raw lines (the Component lines and the Variant lines of a Component line's VariantGroup), converted to the UOM of the co-product line, x |co-product qty per finished good|
  #            / sum of the qty per finished good of the raw Component lines, rounded to the UOM precision
  #   received now = target - already received (processed and draft receipts of that line)
  # BOM shape of the reference case: finished good in PCE (1 PCE = 0.2 KGM), raw 120 % KGM, rework co-product -20 % KGM.
  # An order of 500 PCE plans 120 kg raw and -20 kg rework; 120 kg issued gives 20 kg rework.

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
    And load M_Warehouse:
      | M_Warehouse_ID | Value        | M_Locator_ID |
      | mainWarehouse  | StdWarehouse | mainLocator  |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_130
  Scenario: Three raw issues - each one receives its share, the total follows the summed issued kg
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 35.4     | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawProduct   | 0       | 30       | KGM          | 5         | rawHU2  |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | rawProduct   | 0       | 54.6     | KGM          | 5         | rawHU3  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |

    # first issue, processed with "Verarbeiten" (complete planning): 35.4 x 20 / 120 = 5.9
    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.9 is identified by receipt1
    And the co-product HU received on PP_Order_BOMLine reworkBomLine by the cost collector with MovementQty -5.9 is identified by reworkHU1
    And validate M_HU_Storage:
      | M_HU_ID   | M_Product_ID | Qty   |
      | reworkHU1 | reworkProd   | 5.900 |
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -5.9

    # the order is planning-complete now, so each further issue is processed right away: 65.4 x 20 / 120 = 10.9 -> 10.9 - 5.9 = 5.0
    When the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.0 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10.9

    # 120 x 20 / 120 = 20 -> 20 - 10.9 = 9.1
    When the handling unit identified by rawHU3 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -9.1 is identified by receipt3
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_140
  Scenario: A draft issue receives nothing until it is processed
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 120      | KGM          | 5         | rawHU1  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    Then no PP_Cost_Collector exists for PP_Order_BOMLine reworkBomLine

    When complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -20 is identified by receipt1
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_150
  Scenario: A hand receipt on the co-product line counts as already received
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU1  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | reworkProdItem          | packTUItem      | reworkProd   | 4   | 2022-01-01 |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |

    # 4 kg rework received by hand on the co-product line (a draft receipt until "Verarbeiten")
    When receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID      | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID |
      | ppOrder     | reworkBomLine       | handReworkHU | N               | 0     | N               | 1     | N               | 4           | reworkProdItem          |
    # 60 kg issued: target 60 x 20 / 120 = 10, minus the 4 kg received by hand = 6
    And the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -4 is identified by handReceipt
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6 is identified by automaticReceipt
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_160
  Scenario: The automatic receipt is valued like a hand receipt - co-product at current cost, by-product at 0
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdV  | PCE      |
      | byProd     | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdV    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomV       | mainProdV    | 2021-01-02 | bomVVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLineV    | bomV              | rawProduct   | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineV | bomV              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
      | byLineV     | bomV              | byProd       | 2021-01-02 | -5       | true            | BY            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomV is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanV  | mobileWorkflow | mainProdV    | bomVVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 120      | KGM          | 5         | rawHU1  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdV    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanV              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
      | byBomLine           | ppOrder     | byProd       | -5           | true            | KGM               | BY            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine

    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -20 is identified by reworkReceipt
    And the receipt PP_Cost_Collector on PP_Order_BOMLine byBomLine with MovementQty -5 is identified by byReceipt
    And Wait until documents reworkReceipt,byReceipt are posted
    # 20 kg x 8 CHF
    And Fact_Acct records are matching
      | Record_ID     | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty     |
      | reworkReceipt | P_Asset_Acct          | reworkProd   | mainLocator  | 160       | 0         | 20 KGM  |
      | reworkReceipt | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 160       | -20 KGM |
    And no Fact_Acct with a non-zero amount exists for PP_Cost_Collector byReceipt


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_170
  Scenario: Closing the order books no further co-product receipt; the usage variance of the open quantity is booked as without Receive as issued
    # An order of 600 PCE plans 144 kg raw and -24 kg rework; 120 kg is issued, so 24 kg raw and -4 kg rework stay open.
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 120      | KGM          | 5         | rawHU1  |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | mainProdItem            | packTUItem      | mainProd     | 600 | 2022-01-01 |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 600        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 144          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -24          | true            | KGM               | CP            |
    And the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID |
      | ppOrder     | mainHU  | N               | 0     | N               | 1     | N               | 600         | mainProdItem            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -20 is identified by reworkReceipt
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20

    When the manufacturing order identified by ppOrder is closed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20
    # usage variance of the open quantities (booked as without Receive as issued; the step compares MovementQty with its stored scale)
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | rawUsageVariance                | ppOrder                | rawProduct              | 24.00000000 | CO        | UsageVariance     |
      | reworkUsageVariance             | ppOrder                | reworkProd              | -4.00000000 | CO        | UsageVariance     |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_180
  Scenario: Several raw lines - each issue books its share; a variant issue counts like its component line
    # shape: raw lines 60 / 30 / 30 %, a variant of the first raw line, rework -20 %
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdM  | PCE      |
      | raw1       | KGM      |
      | raw2       | KGM      |
      | raw3       | KGM      |
      | raw1Var    | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdM    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomM       | mainProdM    | 2021-01-02 | bomMVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     | VariantGroup |
      | raw1Line    | bomM              | raw1         | 2021-01-02 | 60       | true            | CO            | KGM               | Backflush       | 01           |
      | raw2Line    | bomM              | raw2         | 2021-01-02 | 30       | true            | CO            | KGM               | Backflush       |              |
      | raw3Line    | bomM              | raw3         | 2021-01-02 | 30       | true            | CO            | KGM               | Backflush       |              |
      | raw1VarLine | bomM              | raw1Var      | 2021-01-02 | 60       | true            | VA            | KGM               | Backflush       | 01           |
      | reworkLineM | bomM              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |              |
    And the PP_Product_BOM identified by bomM is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanM  | mobileWorkflow | mainProdM    | bomMVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID   |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | raw1         | 0       | 60       | KGM          | 5         | raw1HU_a  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | raw2         | 0       | 30       | KGM          | 5         | raw2HU_a  |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | raw3         | 0       | 30       | KGM          | 5         | raw3HU_a  |
      | inventory4     | inventoryLine4     | 2024-03-20   | 540008         | raw1         | 0       | 60       | KGM          | 5         | raw1HU_b  |
      | inventory5     | inventoryLine5     | 2024-03-20   | 540008         | raw1Var      | 0       | 30       | KGM          | 5         | raw1VarHU |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder1    | MOP         | mainProdM    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanM              |
      | ppOrder2    | MOP         | mainProdM    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanM              |
      | ppOrder3    | MOP         | mainProdM    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanM              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | raw1BomLine1        | ppOrder1    | raw1         | 60           | true            | KGM               | CO            |
      | raw2BomLine1        | ppOrder1    | raw2         | 30           | true            | KGM               | CO            |
      | raw3BomLine1        | ppOrder1    | raw3         | 30           | true            | KGM               | CO            |
      | reworkBomLine1      | ppOrder1    | reworkProd   | -20          | true            | KGM               | CP            |
      | raw1BomLine2        | ppOrder2    | raw1         | 60           | true            | KGM               | CO            |
      | reworkBomLine2      | ppOrder2    | reworkProd   | -20          | true            | KGM               | CP            |
      | raw1VarBomLine3     | ppOrder3    | raw1Var      | 60           | true            | KGM               | VA            |
      | reworkBomLine3      | ppOrder3    | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder1    |
      | ppOrder2    |
      | ppOrder3    |

    # order 1, issued in the BOM ratio: 60 kg -> 10, 30 kg -> 5, 30 kg -> 5; total 120 kg -> 20 kg
    When the handling unit identified by raw1HU_a is issued whole to PP_Order_BOMLine raw1BomLine1
    And the handling unit identified by raw2HU_a is issued whole to PP_Order_BOMLine raw2BomLine1
    And the handling unit identified by raw3HU_a is issued whole to PP_Order_BOMLine raw3BomLine1
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine1 with MovementQty -10 is identified by receipt1_raw1
    And the PP_Order_BOMLine reworkBomLine1 has QtyDeliveredActual -20

    # order 2, off the ratio: only the first raw line, 60 kg -> 10 kg
    When the handling unit identified by raw1HU_b is issued whole to PP_Order_BOMLine raw1BomLine2
    Then the PP_Order_BOMLine reworkBomLine2 has QtyDeliveredActual -10

    # order 3: the variant of the first raw line, 30 kg -> 5 kg
    When the handling unit identified by raw1VarHU is issued whole to PP_Order_BOMLine raw1VarBomLine3
    Then the PP_Order_BOMLine reworkBomLine3 has QtyDeliveredActual -5


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_185
  Scenario: A variant line without a quantity - its issue counts like an issue of its component line, also after a reversal
    # shape: raw line 120 %, its variant without a quantity (the quantity stands on the component line only), rework -20 %
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdV  | PCE      |
      | rawV       | KGM      |
      | rawVVar    | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdV    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomV       | mainProdV    | 2021-01-02 | bomVVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     | VariantGroup |
      | rawVLine    | bomV              | rawV         | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       | 01           |
      | rawVVarLine | bomV              | rawVVar      | 2021-01-02 | 0        | true            | VA            | KGM               | Backflush       | 01           |
      | reworkLineV | bomV              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |              |
    And the PP_Product_BOM identified by bomV is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanV  | mobileWorkflow | mainProdV    | bomVVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID    |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawV         | 0       | 6.42     | KGM          | 5         | rawVHU     |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawVVar      | 0       | 5.88     | KGM          | 5         | rawVVarHU1 |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | rawVVar      | 0       | 6.12     | KGM          | 5         | rawVVarHU2 |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdV    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanV              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawVBomLine         | ppOrder     | rawV         | 120          | true            | KGM               | CO            |
      | rawVVarBomLine      | ppOrder     | rawVVar      | 0            | true            | KGM               | VA            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # the component line: 6.42 kg x 20 / 120 = 1.07 kg
    When the handling unit identified by rawVHU is issued whole to PP_Order_BOMLine rawVBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -1.07

    # plus its variant: (6.42 + 5.88) kg x 20 / 120 = 2.05 kg
    When the handling unit identified by rawVVarHU1 is issued whole to PP_Order_BOMLine rawVVarBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -2.05
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus |
      | variantIssue1                   | ppOrder                | rawVVar                 | 5.880       | CO        |

    # the reversed variant issue no longer counts: (6.42 + 6.12) kg x 20 / 120 = 2.09 kg
    When the PP_Cost_Collector identified by variantIssue1 is reversed as variantIssue1Reversal
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -2.05
    When the handling unit identified by rawVVarHU2 is issued whole to PP_Order_BOMLine rawVVarBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -2.09
    And the PP_Order_BOMLine reworkBomLine has 3 completed receipt PP_Cost_Collectors


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_190
  Scenario: Packing and variant lines in other UOMs never count
    # finished good: 1 PCE = 4 KGM; raw 117 %; foil 0.4 per piece; tray 1 per piece and its variant; rework -17 % (= -(117 - 100))
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdS  | PCE      |
      | foil       | CM       |
      | tray       | PCE      |
      | trayVar    | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdS    | PCE                    | KGM                  | 4            |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomS       | mainProdS    | 2021-01-02 | bomSVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod          | VariantGroup |
      | rawLineS    | bomS              | rawProduct   | 2021-01-02 | 117      | true            | CO            | KGM               | Backflush            |              |
      | foilLine    | bomS              | foil         | 2021-01-02 | 0.4      | false           | PK            | CM                | IssueOnlyForReceived |              |
      | trayLine    | bomS              | tray         | 2021-01-02 | 1        | false           | PK            | PCE               | IssueOnlyForReceived | 02           |
      | trayVarLine | bomS              | trayVar      | 2021-01-02 | 1        | false           | VA            | PCE               | IssueOnlyForReceived | 02           |
      | reworkLineS | bomS              | reworkProd   | 2021-01-02 | -17      | true            | CP            | KGM               | ReceiveAsIssued      |              |
    And the PP_Product_BOM identified by bomS is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanS  | mobileWorkflow | mainProdS    | bomSVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 11.97    | KGM          | 5         | rawHU1  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdS    | 10         | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanS              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 46.8         | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -6.8         | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 11.97 x 17 / 117 = 1.7392... -> 1.739
    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -1.739 is identified by receipt1
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -1.739


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_200
  Scenario: A Receive-as-issued line without quantity receives nothing; a raw line in pieces is converted to the kg of the rework line
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdN  | PCE      |
      | mainProdU  | PCE      |
      | byProd     | KGM      |
      | cheesePce  | PCE      |
      | pkPce      | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdN    | PCE                    | KGM                  | 0.2          |
      | mainProdU    | PCE                    | KGM                  | 0.2          |
      | cheesePce    | PCE                    | KGM                  | 2            |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomN       | mainProdN    | 2021-01-02 | bomNVersion               |
      | bomU       | mainProdU    | 2021-01-02 | bomUVersion               |
    # BOM N: by-product line "Receive as issued" with quantity 0
    # BOM U: cheese in pieces (1 PCE = 2 KGM) and a packing line in pieces, co-product in KGM
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLineN    | bomN              | rawProduct   | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | byLineN     | bomN              | byProd       | 2021-01-02 | 0        | true            | BY            | KGM               | ReceiveAsIssued |
      | cheeseLineU | bomU              | cheesePce    | 2021-01-02 | 1        | false           | CO            | PCE               | Backflush       |
      | pkLineU     | bomU              | pkPce        | 2021-01-02 | 1        | false           | PK            | PCE               | Backflush       |
      | reworkLineU | bomU              | reworkProd   | 2021-01-02 | -0.04    | false           | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomN is completed
    And the PP_Product_BOM identified by bomU is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanN  | mobileWorkflow | mainProdN    | bomNVersion               | false        |
      | prodPlanU  | mobileWorkflow | mainProdU    | bomUVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 120      | KGM          | 5         | rawHU1   |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | cheesePce    | 0       | 10       | PCE          | 5         | cheeseHU |
      | inventory3     | inventoryLine3     | 2024-03-20   | 540008         | pkPce        | 0       | 10       | PCE          | 1         | pkHU     |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrderN    | MOP         | mainProdN    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanN              |
      | ppOrderU    | MOP         | mainProdU    | 10         | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanU              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLineN         | ppOrderN    | rawProduct   | 120          | true            | KGM               | CO            |
      | byBomLineN          | ppOrderN    | byProd       | 0            | true            | KGM               | BY            |
      | cheeseBomLineU      | ppOrderU    | cheesePce    | 10           | false           | PCE               | CO            |
      | pkBomLineU          | ppOrderU    | pkPce        | 10           | false           | PCE               | PK            |
      | reworkBomLineU      | ppOrderU    | reworkProd   | -0.4         | false           | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrderN    |
      | ppOrderU    |

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLineN
    And the handling unit identified by cheeseHU is issued whole to PP_Order_BOMLine cheeseBomLineU
    And the handling unit identified by pkHU is issued whole to PP_Order_BOMLine pkBomLineU

    Then the PP_Order_BOMLine rawBomLineN has QtyDeliveredActual 120
    And no PP_Cost_Collector exists for PP_Order_BOMLine byBomLineN
    And the PP_Order_BOMLine cheeseBomLineU has QtyDeliveredActual 10
    And the PP_Order_BOMLine pkBomLineU has QtyDeliveredActual 10
    # 10 PCE cheese = 20 KGM; 20 x 0.04 / (1 PCE = 2 KGM) = 0.4 KGM
    And the PP_Order_BOMLine reworkBomLineU has QtyDeliveredActual -0.4


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_205
  Scenario: A raw line in another unit without a UOM conversion - the raw issue is refused and the BOM verification fails with the same error
    # no silent skip: the raw issue is refused, and BOM verify fails for what would fail when the raw material is issued
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdW  | PCE      |
      | cheeseW    | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdW    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomW       | mainProdW    | 2021-01-02 | bomWVersion               |
    # cheese in pieces, rework in KGM, and no PCE -> KGM conversion for the cheese
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | cheeseLineW | bomW              | cheeseW      | 2021-01-02 | 1        | false           | CO            | PCE               | Backflush       |
      | reworkLineW | bomW              | reworkProd   | 2021-01-02 | -0.04    | false           | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomW is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanW  | mobileWorkflow | mainProdW    | bomWVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | cheeseW      | 0       | 10       | PCE          | 5         | cheeseHU |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrderW    | MOP         | mainProdW    | 10         | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanW              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | cheeseBomLineW      | ppOrderW    | cheeseW      | 10           | false           | PCE               | CO            |
      | reworkBomLineW      | ppOrderW    | reworkProd   | -0.4         | false           | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrderW    |

    Then issuing the handling unit identified by cheeseHU to PP_Order_BOMLine cheeseBomLineW fails with error code RECEIVE_AS_ISSUED_NO_UOM_CONVERSION
    And no PP_Cost_Collector exists for PP_Order_BOMLine reworkBomLineW

    When verify the BOM bomW
    Then the PP_Product_BOM_Check result is an error with code RECEIVE_AS_ISSUED_NO_UOM_CONVERSION
    And M_Product is verified:
      | M_Product_ID | IsVerified |
      | mainProdW    | N          |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_206
  Scenario: A Receive-as-issued line without quantity and a raw line in another unit without a UOM conversion - the BOM verification passes and the raw issue is accepted
    # the line has nothing to receive, so neither the raw issue nor the BOM verification converts anything
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdZ  | PCE      |
      | cheeseZ    | PCE      |
      | byProdZ    | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdZ    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomZ       | mainProdZ    | 2021-01-02 | bomZVersion               |
    # cheese in pieces, by-product in KGM without quantity, and no PCE -> KGM conversion for the cheese
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | cheeseLineZ | bomZ              | cheeseZ      | 2021-01-02 | 1        | false           | CO            | PCE               | Backflush       |
      | byLineZ     | bomZ              | byProdZ      | 2021-01-02 | 0        | false           | BY            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomZ is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanZ  | mobileWorkflow | mainProdZ    | bomZVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | cheeseZ      | 0       | 10       | PCE          | 5         | cheeseHU |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrderZ    | MOP         | mainProdZ    | 10         | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanZ              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | cheeseBomLineZ      | ppOrderZ    | cheeseZ      | 10           | false           | PCE               | CO            |
      | byBomLineZ          | ppOrderZ    | byProdZ      | 0            | false           | KGM               | BY            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrderZ    |

    When verify the BOM bomZ
    Then the PP_Product_BOM_Check result is OK with message key OK
    And M_Product is verified:
      | M_Product_ID | IsVerified |
      | mainProdZ    | Y          |

    When the handling unit identified by cheeseHU is issued whole to PP_Order_BOMLine cheeseBomLineZ
    Then the PP_Order_BOMLine cheeseBomLineZ has QtyDeliveredActual 10
    And no PP_Cost_Collector exists for PP_Order_BOMLine byBomLineZ


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_210
  Scenario: Catch-weight wheels - the receipt uses the real weight of each wheel, not the nominal one
    # wheel stocked in pieces, nominal 1 PCE = 35 KGM, issued on a KGM line: two wheels weigh 34.2 kg and 36.0 kg
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdC  | PCE      |
      | wheel      | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 35           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 34.2        |
      | wheelHU2 | WeightNet            | 36.0        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 34.2 x 20 / 120 = 5.7 (the nominal 35 kg would give 5.833)
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine wheelBomLine has QtyDeliveredActual 35
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.7 is identified by receipt1

    # (34.2 + 36.0) x 20 / 120 = 11.7 -> 11.7 - 5.7 = 6.0 (nominal: 5.834)
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.0 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -11.7


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_215
  Scenario: Catch-weight wheels and a rework line in grams - the real weight in kg is converted, not the nominal one
    # wheel stocked in pieces, nominal 1 PCE = 35 KGM (catch UOM kg); per finished good: wheel 0.24 KGM, rework -40 GRM; two wheels weigh 34.2 kg and 36.0 kg
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdW  | PCE      |
      | wheelW     | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdW    | PCE                    | KGM                  | 0.2          | N                    |
      | wheelW       | PCE                    | KGM                  | 35           | Y                    |
      | reworkProd   | KGM                    | GRM                  | 1000         | N                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomW       | mainProdW    | 2021-01-02 | bomWVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLineW  | bomW              | wheelW       | 2021-01-02 | 0.24     | false           | CO            | KGM               | Backflush       |
      | reworkLineW | bomW              | reworkProd   | 2021-01-02 | -40      | false           | CP            | GRM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomW is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanW  | mobileWorkflow | mainProdW    | bomWVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheelW       | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheelW       | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 34.2        |
      | wheelHU2 | WeightNet            | 36.0        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdW    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanW              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheelW       | 120          | false           | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20000       | false           | GRM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 34.2 kg x 40 GRM / 0.24 KGM = 5700 GRM (the nominal 35 kg would give 5833.333 GRM)
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5700 is identified by receipt1

    # (34.2 + 36.0) kg x 40 / 0.24 = 11700 GRM -> 11700 - 5700 = 6000 GRM (nominal: 5833.334)
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6000 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -11700


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_217
  Scenario: Catch-weight wheels - the receipt uses the real weight of each wheel, not the nominal one, for a wheel with a product weight
    # wheel stocked in pieces, nominal 1 PCE = 35 KGM, issued on a KGM line: two wheels weigh 34.2 kg and 36.0 kg
    Given metasfresh contains M_Products:
      # the wheel carries a product weight (M_Product.Weight = nominal), as a real cheese product does
      | Identifier | X12DE355 | WeightNet |
      | mainProdC  | PCE      |           |
      | wheel      | PCE      | 35 KGM    |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 35           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 34.2        |
      | wheelHU2 | WeightNet            | 36.0        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 34.2 x 20 / 120 = 5.7 (the nominal 35 kg would give 5.833)
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine wheelBomLine has QtyDeliveredActual 35
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.7 is identified by receipt1

    # (34.2 + 36.0) x 20 / 120 = 11.7 -> 11.7 - 5.7 = 6.0 (nominal: 5.834)
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.0 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -11.7


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_218
  Scenario: Catch-weight wheels and a rework line in grams - the real weight in kg is converted, not the nominal one, for a wheel with a product weight
    # wheel stocked in pieces, nominal 1 PCE = 35 KGM (catch UOM kg); per finished good: wheel 0.24 KGM, rework -40 GRM; two wheels weigh 34.2 kg and 36.0 kg
    Given metasfresh contains M_Products:
      # the wheel carries a product weight (M_Product.Weight = nominal), as a real cheese product does
      | Identifier | X12DE355 | WeightNet |
      | mainProdW  | PCE      |           |
      | wheelW     | PCE      | 35 KGM    |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdW    | PCE                    | KGM                  | 0.2          | N                    |
      | wheelW       | PCE                    | KGM                  | 35           | Y                    |
      | reworkProd   | KGM                    | GRM                  | 1000         | N                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomW       | mainProdW    | 2021-01-02 | bomWVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLineW  | bomW              | wheelW       | 2021-01-02 | 0.24     | false           | CO            | KGM               | Backflush       |
      | reworkLineW | bomW              | reworkProd   | 2021-01-02 | -40      | false           | CP            | GRM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomW is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanW  | mobileWorkflow | mainProdW    | bomWVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheelW       | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheelW       | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 34.2        |
      | wheelHU2 | WeightNet            | 36.0        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdW    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanW              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheelW       | 120          | false           | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20000       | false           | GRM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 34.2 kg x 40 GRM / 0.24 KGM = 5700 GRM (the nominal 35 kg would give 5833.333 GRM)
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5700 is identified by receipt1

    # (34.2 + 36.0) kg x 40 / 0.24 = 11700 GRM -> 11700 - 5700 = 6000 GRM (nominal: 5833.334)
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6000 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -11700


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_219
  Scenario: Catch-weight wheels split off two handling units - each issue counts with its real weight, also at the later issues
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line: two handling units of 5 wheels weigh 97.2 kg and 91.2 kg
    Given metasfresh contains M_Products:
      # the wheel carries a product weight, as a real cheese product does: M_Product.Weight = 30, GrossWeight = 30.15
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | mainProdC  | PCE      |           |             |
      | wheel      | PCE      | 30 KGM    | 30.15 KGM   |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 97.2        |
      | wheelHU2 | WeightNet            | 91.2        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 2 x 19.44 = 38.88 kg; 38.88 x 20 / 120 = 6.48
    When 2 PCE are split off the handling unit identified by wheelHU1 and issued to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.48 is identified by receipt1

    # (38.88 + 18.24) x 20 / 120 = 9.52 (13.04 if the first issue counted with its nominal weight)
    When 1 PCE are split off the handling unit identified by wheelHU2 and issued to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -9.52

    # (38.88 + 18.24 + 18.24) x 20 / 120 = 12.56
    When 1 PCE are split off the handling unit identified by wheelHU2 and issued to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -12.56


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_225
  Scenario: Catch-weight wheels split off two handling units - a wheel heavier than nominal keeps its full real weight at the next issue
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line: two handling units of 5 wheels weigh 156.0 kg (31.2 per wheel) and 147.0 kg (29.4 per wheel)
    Given metasfresh contains M_Products:
      # the wheel carries a product weight, as a real cheese product does: M_Product.Weight = 30, GrossWeight = 30.15
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | mainProdC  | PCE      |           |             |
      | wheel      | PCE      | 30 KGM    | 30.15 KGM   |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 156.0       |
      | wheelHU2 | WeightNet            | 147.0       |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 31.2 x 20 / 120 = 5.2
    When 1 PCE are split off the handling unit identified by wheelHU1 and issued to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.2 is identified by receipt1

    # (31.2 + 29.4) x 20 / 120 = 10.1
    When 1 PCE are split off the handling unit identified by wheelHU2 and issued to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10.1


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_226
  Scenario: Catch-weight wheels - a reversed and re-issued wheel keeps its real weight
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 | WeightNet |
      | mainProdC  | PCE      |           |
      | wheel      | PCE      | 30 KGM    |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 38.88       |
      | wheelHU2 | WeightNet            | 18.24       |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 38.88 x 20 / 120 = 6.48
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.48 is identified by receipt1
    And the issue PP_Cost_Collector on PP_Order_BOMLine wheelBomLine with MovementQty 30 is identified by issueCC1

    # the reversal keeps the rework receipt; the re-issue of the restored wheel reaches the same 6.48 kg again
    When the PP_Cost_Collector identified by issueCC1 is reversed as issueCC1Reversal
    And the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -6.48

    # (38.88 + 18.24) x 20 / 120 = 9.52
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -9.52


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_227
  Scenario: Catch-weight wheels - a wheel that was never weighed counts with its nominal weight, also at the next issue
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdC  | PCE      |
      | wheel      | PCE      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU2 | WeightNet            | 28.8        |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # never weighed: nominal 30 x 20 / 120 = 5.0
    When the handling unit identified by wheelHU1 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -5.0 is identified by receipt1

    # (30 + 28.8) x 20 / 120 = 9.8
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -9.8


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_228
  Scenario: Part of a handling unit issued without splitting it off first counts with the weight of the issued wheels only
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line: one handling unit of 5 wheels weighs 97.2 kg, a single wheel 19.44 kg
    Given metasfresh contains M_Products:
      # the wheel carries a product weight, as a real cheese product does: M_Product.Weight = 30, GrossWeight = 30.15
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | mainProdC  | PCE      |           |             |
      | wheel      | PCE      | 30 KGM    | 30.15 KGM   |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 97.2        |
      | wheelHU2 | WeightNet            | 19.44       |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 2 of 5 wheels: 97.2 x 2 / 5 = 38.88 kg; x 20 / 120 = 6.48
    When 2 PCE of the handling unit identified by wheelHU1 are issued to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.48 is identified by receipt1

    # (38.88 + 19.44) x 20 / 120 = 9.72
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -9.72


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_229
  Scenario: A change of the piece-to-kg rate between two issues does not change the weight of the earlier issue
    # wheel stocked in pieces, nominal 1 PCE = 30 KGM, issued on a KGM line: one handling unit of 5 wheels weighs 97.2 kg, a single wheel 19.44 kg
    Given metasfresh contains M_Products:
      # the wheel carries a product weight, as a real cheese product does: M_Product.Weight = 30, GrossWeight = 30.15
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | mainProdC  | PCE      |           |             |
      | wheel      | PCE      | 30 KGM    | 30.15 KGM   |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | mainProdC    | PCE                    | KGM                  | 0.2          | N                    |
      | wheel        | PCE                    | KGM                  | 30           | Y                    |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomC       | mainProdC    | 2021-01-02 | bomCVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | wheelLine   | bomC              | wheel        | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineC | bomC              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomC is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanC  | mobileWorkflow | mainProdC    | bomCVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | wheel        | 0       | 5        | PCE          | 175       | wheelHU1 |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | wheel        | 0       | 1        | PCE          | 175       | wheelHU2 |
    And M_HU_Attribute is changed
      | M_HU_ID  | M_Attribute_ID.Value | ValueNumber |
      | wheelHU1 | WeightNet            | 97.2        |
      | wheelHU2 | WeightNet            | 19.44       |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdC    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanC              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | wheelBomLine        | ppOrder     | wheel        | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 2 of 5 wheels: 97.2 x 2 / 5 = 38.88 kg; x 20 / 120 = 6.48
    When 2 PCE of the handling unit identified by wheelHU1 are issued to PP_Order_BOMLine wheelBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -6.48 is identified by receipt1

    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate | IsCatchUOMForProduct |
      | wheel        | PCE                    | KGM                  | 28           | Y                    |

    # the 2 wheels of the first issue still weigh 38.88 kg: (38.88 + 19.44) x 20 / 120 = 9.72
    When the handling unit identified by wheelHU2 is issued whole to PP_Order_BOMLine wheelBomLine
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -9.72


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_260
  Scenario: Raw lines in other weight units than the rework line - the issued grams are converted to the kg of the rework line
    # per finished good (1 PCE = 0.2 KGM): raw 1 in grams (48 GRM = 0.048 KGM), raw 2 in kg (0.192 KGM) = 0.24 KGM raw (120 %), rework -0.04 KGM (-20 %); the order of 10 PCE plans 480 GRM + 1.92 KGM raw and -0.4 KGM rework
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdG  | PCE      |
      | rawG       | KGM      |
      | rawK       | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdG    | PCE                    | KGM                  | 0.2          |
      | rawG         | KGM                    | GRM                  | 1000         |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomG       | mainProdG    | 2021-01-02 | bomGVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLineG    | bomG              | rawG         | 2021-01-02 | 48       | false           | CO            | GRM               | Backflush       |
      | rawLineK    | bomG              | rawK         | 2021-01-02 | 0.192    | false           | CO            | KGM               | Backflush       |
      | reworkLineG | bomG              | reworkProd   | 2021-01-02 | -0.04    | false           | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomG is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanG  | mobileWorkflow | mainProdG    | bomGVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawG         | 0       | 0.48     | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawK         | 0       | 1.92     | KGM          | 5         | rawHU2  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdG    | 10         | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanG              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLineG         | ppOrder     | rawG         | 480          | false           | GRM               | CO            |
      | rawBomLineK         | ppOrder     | rawK         | 1.92         | false           | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -0.4         | false           | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    # 0.48 kg issued on the gram line (480 GRM): 0.48 x 0.04 / 0.24 = 0.08
    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLineG
    Then the PP_Order_BOMLine rawBomLineG has QtyDeliveredActual 480
    And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -0.08 is identified by receipt1
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -0.08

    # (0.48 + 1.92) x 0.04 / 0.24 = 0.4 -> 0.4 - 0.08 = 0.32
    When the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine rawBomLineK
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -0.32 is identified by receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -0.4


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_270
  Scenario: Two co-product lines on one BOM - each raw issue receives both, each by its own ratio
    # raw 120 %, co-products -20 % and -10 %: 60 kg raw give 10 kg and 5 kg, 120 kg raw give 20 kg and 10 kg
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdT  | PCE      |
      | coProd2    | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdT    | PCE                    | KGM                  | 0.2          |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | coProd2      | 6 CHF            |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomT       | mainProdT    | 2021-01-02 | bomTVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier   | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLineT     | bomT              | rawProduct   | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | reworkLineT  | bomT              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
      | coProd2LineT | bomT              | coProd2      | 2021-01-02 | -10      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomT is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanT  | mobileWorkflow | mainProdT    | bomTVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | rawProduct   | 0       | 60       | KGM          | 5         | rawHU2  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdT    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanT              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
      | coProd2BomLine      | ppOrder     | coProd2      | -10          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 is identified by reworkReceipt1
    And the receipt PP_Cost_Collector on PP_Order_BOMLine coProd2BomLine with MovementQty -5 is identified by coProd2Receipt1
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -10
    And the PP_Order_BOMLine coProd2BomLine has QtyDeliveredActual -5

    When the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine rawBomLine
    Then the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides reworkReceipt1 is identified by reworkReceipt2
    And the receipt PP_Cost_Collector on PP_Order_BOMLine coProd2BomLine with MovementQty -5 besides coProd2Receipt1 is identified by coProd2Receipt2
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20
    And the PP_Order_BOMLine coProd2BomLine has QtyDeliveredActual -10


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_280
  Scenario: Draft issues on two raw lines processed together - the receipt follows the summed issued kg, nothing is received twice
    # BOM shape of several raw lines: raw 80 % + 40 %, rework -20 %; both issues stay drafts until "Verarbeiten" (complete planning) processes them in one go
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProdB  | PCE      |
      | raw1B      | KGM      |
      | raw2B      | KGM      |
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProdB    | PCE                    | KGM                  | 0.2          |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bomB       | mainProdB    | 2021-01-02 | bomBVersion               |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | raw1LineB   | bomB              | raw1B        | 2021-01-02 | 80       | true            | CO            | KGM               | Backflush       |
      | raw2LineB   | bomB              | raw2B        | 2021-01-02 | 40       | true            | CO            | KGM               | Backflush       |
      | reworkLineB | bomB              | reworkProd   | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
    And the PP_Product_BOM identified by bomB is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | AD_Workflow_ID | M_Product_ID | PP_Product_BOMVersions_ID | IsCreatePlan |
      | prodPlanB  | mobileWorkflow | mainProdB    | bomBVersion               | false        |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | raw1B        | 0       | 80       | KGM          | 5         | rawHU1  |
      | inventory2     | inventoryLine2     | 2024-03-20   | 540008         | raw2B        | 0       | 40       | KGM          | 5         | rawHU2  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProdB    | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanB              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | raw1BomLine         | ppOrder     | raw1B        | 80           | true            | KGM               | CO            |
      | raw2BomLine         | ppOrder     | raw2B        | 40           | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine raw1BomLine
    And the handling unit identified by rawHU2 is issued whole to PP_Order_BOMLine raw2BomLine
    Then no PP_Cost_Collector exists for PP_Order_BOMLine reworkBomLine

    # (80 + 40) x 20 / 120 = 20 in total, however the two issues are processed
    When complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20


# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_290
  Scenario: The WebUI shows the received co-product quantity of the order BOM line
    # the order BOM line column PP_Order_BOMLine.QtyDeliveredActual (laid out in a window tab, so the WebUI can show it) holds the received quantity of the co-product line; each automatic receipt moves it
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventory1     | inventoryLine1     | 2024-03-20   | 540008         | rawProduct   | 0       | 35.4     | KGM          | 5         | rawHU1  |
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | mainProd     | 500        | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawBomLine          | ppOrder     | rawProduct   | 120          | true            | KGM               | CO            |
      | reworkBomLine       | ppOrder     | reworkProd   | -20          | true            | KGM               | CP            |
    And complete planning for PP_Order:
      | PP_Order_ID |
      | ppOrder     |
    And the column PP_Order_BOMLine.QtyDeliveredActual is laid out in a window tab
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual 0

    When the handling unit identified by rawHU1 is issued whole to PP_Order_BOMLine rawBomLine

    # 35.4 x 20 / 120 = 5.9, shown as the received (negative) quantity
    Then the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -5.9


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
      | WorkflowProcess | WorkflowActivity             | M_Product_ID | WorkflowLine    | WorkflowReceivingTargetValues | ReadOnly |
      | mfgWorkflow     | workflowManufacturingReceipt | mainProd     | mainReceiveLn   |                               | false    |
      | mfgWorkflow     | workflowManufacturingReceipt | reworkProd   | reworkReceiveLn | reworkTarget                  | true     |

    When create JsonManufacturingOrderEvent and store it in context as request payload:
      | Event       | WorkflowProcess | WorkflowActivity             | WorkflowLine    | WorkflowReceivingTargetValues |
      | ReceiveFrom | mfgWorkflow     | workflowManufacturingReceipt | reworkReceiveLn | reworkTarget                  |
    Then the metasfresh REST-API endpoint path 'api/v2/manufacturing/event' receives a 'POST' request with the payload from context and responds with '422' status code
    And the metasfresh REST-API error message contains:
      | Value                                                            |
      | Cannot manually receive a BOM line configured as ReceiveAsIssued |
    And the PP_Order_BOMLine reworkBomLine has 0 completed receipt PP_Cost_Collectors
    And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual 0
