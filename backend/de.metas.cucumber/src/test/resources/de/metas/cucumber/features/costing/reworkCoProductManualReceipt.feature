@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
@ghActions:run_on_executor9
Feature: Manual rework co-product receipt - cost remainder distribution per close path
## F1500: Costing

  # A rework co-product (CP, negative BOM quantity) is received by hand on its own PP_Order_BOMLine. That receipt is valued at the
  # rework product's CURRENT cost x received kg, while the cost carve (M_Product.CoProductCostDistributionPercent x total inbound
  # costs) is applied only inside a cost-difference distribution (cost collector type CostDifferenceDistribution). Post calculation,
  # Close selection (PP_Order_CloseSelection), the document action Close and the closes that end the picking and the maturing each post
  # the order and its cost collectors first and then create that collector when the finished good or the co-product has a cost remainder
  # (an amount in CHF) that is not 0 CHF, so the order's P_WIP_Acct balance ends at 0 CHF. A posting error refuses the document action Close
  # and the close selection of that order; the picking and the maturing close the order without the collector.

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

    # The Background runs per scenario and per outline example: the finished good is a new product every time.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | PCE      |
      | rawProduct | KGM      |
      | reworkProd | KGM      |

    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 90       | KGM          | 5         | inputHU |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 5 CHF            |
      | reworkProd   | 8 CHF            |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | reworkProd              | 30                               |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | rawProduct   | MovingAverageInvoice | 5 CHF            | 90 KGM     |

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
      | mainProdItem                       | packTUItem                 | mainProd                | 3   | 2022-01-01 |

    # Per finished good: 30 kg raw material in, 5.625 kg rework out; an order for 3 PCE plans 90 kg and -16.875 kg.
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLine  | bom                          | rawProduct              | 2021-01-02 | 30       | CO            |
      | reworkLine | bom                          | reworkProd              | 2021-01-02 | -5.625   | CP            |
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
    And load M_Warehouse:
      | M_Warehouse_ID | Value        | M_Locator_ID |
      | mainWarehouse  | StdWarehouse | mainLocator  |


# ###############################################################################################################################################
  @from:cucumber
  @Id:S_reworkReceipt_postCalculation
  Scenario: By-hand rework receipt, order distributed by Post calculation
    # The rework TU holds exactly the received kg (the TU quantity must equal the packing instruction's).
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty    | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 16.875 | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 0 CHF            |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    # The by-hand rework receipt on the rework BOM line.
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 16.875      | reworkProdItem                     |
    When complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the manufacturing order identified by ppOrder is distributed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -16.875     | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    And PP_Order_Cost are found:
      | PP_Order_ID.Identifier | M_Product_ID.Identifier | M_CostElement_ID     | PP_Order_Cost_TrxType | CurrentCostPrice |
      | ppOrder                | rawProduct              | MovingAverageInvoice | MI                    | 5 CHF            |
      | ppOrder                | reworkProd              | MovingAverageInvoice | CO                    | 8 CHF            |
    # The receipt is valued at the rework product's current cost x received kg, not at the carve.
    And Fact_Acct records are matching
      | Record_ID                  | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty         |
      | reworkReceiptCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 135       | 0         | 16.875 KGM  |
      | reworkReceiptCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 135       | -16.875 KGM |
    # Post calculation fills PP_Order_Cost.PostCalculationAmt, which this step reads.
    And PP_Order_Cost are found:
      | PP_Order_ID.Identifier | M_Product_ID.Identifier | M_CostElement_ID     | PP_Order_Cost_TrxType | PostCalculationAmt |
      | ppOrder                | rawProduct              | MovingAverageInvoice | MI                    | 450                |
      | ppOrder                | reworkProd              | MovingAverageInvoice | CO                    | 135                |
      | ppOrder                | mainProd                | MovingAverageInvoice | MR                    | 315                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # Type 170 books the finished good 315 (315 / 3 = 105); the rework receipt 135 equals its carve 135, so reworkProd stays at 8.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 8 CHF            | 16.875 KGM |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S_reworkReceipt_closeSelection
  Scenario Outline: Close selection first distributes the cost remainder (CHF) of the finished good and of the co-product, so the order's P_WIP_Acct balance ends at 0 CHF
    # Closing first distributes the cost remainder (an amount in CHF): the order is posted, then the cost difference distribution is created if the finished good or the rework has a cost remainder that is not 0 CHF.
    # The rework TU holds exactly the received kg (the TU quantity must equal the packing instruction's).
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty  | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | <kg> | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | <fgCost> CHF     |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    # Second order so that the process runs on two identifiers (builds a selection by where-clause).
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrderDraft           | MOP         | mainProd                | 1          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | N                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    # The by-hand rework receipt on the rework BOM line.
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | <kg>        | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the AD_Process with value 'PP_Order_CloseSelection' is run on the records identified by 'ppOrder,ppOrderDraft'
    Then after not more than 60s, PP_Orders are found
      | Identifier   | DocStatus |
      | ppOrder      | CL        |
      | ppOrderDraft | DR        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -<kg>       | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    And PP_Order_Cost are found:
      | PP_Order_ID.Identifier | M_Product_ID.Identifier | M_CostElement_ID     | PP_Order_Cost_TrxType | CurrentCostPrice |
      | ppOrder                | rawProduct              | MovingAverageInvoice | MI                    | 5 CHF            |
      | ppOrder                | reworkProd              | MovingAverageInvoice | CO                    | 8 CHF            |
    # The receipt is valued at the rework product's current cost x received kg, not at the carve.
    And Fact_Acct records are matching
      | Record_ID                  | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty       |
      | reworkReceiptCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | <receipt> | 0         | <kg> KGM  |
      | reworkReceiptCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | <receipt> | -<kg> KGM |
    And PP_Order ppOrder has <count170> completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # The finished good ends at 105 CHF (its share 315 CHF / 3 PCE), whether it was received at 0 CHF or at 105 CHF.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          |

    Examples:
      | fgCost | kg     | receipt | count170 |
      | 0      | 16.875 | 135     | 1        |
      | 105    | 16.875 | 135     | 0        |
      | 0      | 15     | 120     | 1        |
      | 105    | 15     | 120     | 1        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S_reworkReceipt_docActionClose
  Scenario Outline: Document action Close first distributes the cost remainder (CHF) of the finished good and of the co-product, so the order's P_WIP_Acct balance ends at 0 CHF
    # Before the close the order's P_WIP_Acct balance is the finished good's cost remainder (315 CHF at a current cost of 0 CHF, else 0 CHF) plus the rework's share (135 CHF) minus its receipt (<receipt> CHF); the close distributes it.
    # The rework TU holds exactly the received kg (the TU quantity must equal the packing instruction's).
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty  | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | <kg> | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | <fgCost> CHF     |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    # The by-hand rework receipt on the rework BOM line.
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | <kg>        | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -<kg>       | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    And PP_Order_Cost are found:
      | PP_Order_ID.Identifier | M_Product_ID.Identifier | M_CostElement_ID     | PP_Order_Cost_TrxType | CurrentCostPrice |
      | ppOrder                | rawProduct              | MovingAverageInvoice | MI                    | 5 CHF            |
      | ppOrder                | reworkProd              | MovingAverageInvoice | CO                    | 8 CHF            |
    # The receipt is valued at the rework product's current cost x received kg, not at the carve.
    And Fact_Acct records are matching
      | Record_ID                  | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty       |
      | reworkReceiptCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | <receipt> | 0         | <kg> KGM  |
      | reworkReceiptCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | <receipt> | -<kg> KGM |
    And PP_Order ppOrder has <count170> completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # The finished good ends at 105 CHF (its share 315 CHF / 3 PCE), whether it was received at 0 CHF or at 105 CHF.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          |

    Examples:
      | fgCost | kg     | receipt | count170 |
      | 0      | 16.875 | 135     | 1        |
      | 105    | 16.875 | 135     | 0        |
      | 0      | 15     | 120     | 1        |
      | 105    | 15     | 120     | 1        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_close_unClose_close
  Scenario: A closed order is un-closed (PP_Order_UnClose), receives more of the co-product and is closed again - exactly one further distribution
    # First close: 15 kg rework (120 CHF) against its share of 135 CHF. Then 15 kg more are received at the rework product's new current cost
    # 9 CHF/kg (135 CHF), so the P_WIP_Acct balance is -135 CHF; the second close distributes it: 135 CHF / 30 kg = 4.5 CHF/kg.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 105 CHF          |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the manufacturing order identified by ppOrder is closed
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | firstDistributionCostCollector  | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents firstDistributionCostCollector are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |

    When the AD_Process with value 'PP_Order_UnClose' is run on the records identified by 'ppOrder'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CO        |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | furtherReworkHU    | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And the not yet processed receipts and issues of PP_Order ppOrder are processed
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | -135        |
    And the manufacturing order identified by ppOrder is closed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 2 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 4.5 CHF          | 30 KGM     |

# ###############################################################################################################################################
# Post calculation («Nachberechnung», AD_Process PP_Order_PostCalculation) distributes the cost remainder (an amount in CHF, never a quantity)
# of a co-product also when the finished good's own cost remainder is 0 CHF: the finished good is received at its current cost 105 CHF x 3 PCE =
# 315 CHF (its share of the order's cost), so only the co-product's receipt (current cost 8 CHF x received kg) differs from its share
# (M_Product.CoProductCostDistributionPercent 30 % x 450 CHF = 135 CHF). Afterwards the P_WIP_Acct balance of the order is 0.
# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_singleRaw
  Scenario Outline: Post calculation distributes the co-product's cost remainder (CHF) when the finished good's cost remainder is 0 CHF - one raw material
    # The rework TU holds exactly the received kg (the TU quantity must equal the packing instruction's).
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty  | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | <kg> | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 105 CHF          |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    # The by-hand rework receipt on the rework BOM line.
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | <kg>        | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -<kg>       | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    # Before: P_WIP_Acct = 450 CHF (raw material issued) - 315 CHF (finished good received) - <receipt> CHF (rework received).
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | <wipBefore> |
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # Only the rework product has a leg: the finished good's cost remainder is 0 CHF. The cost difference books an amount only (Qty 0 PCE: the unit of the collector, which is the finished good's).
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | <assetDr> | <assetCr> | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | <wipDr>   | <wipCr>   | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # The rework product's current cost moves to its share 135 CHF / <kg> kg; the finished good keeps 105 CHF.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | <costAfter> CHF  | <kg> KGM   |

    Examples:
      | kg | receipt | wipBefore | assetDr | assetCr | wipDr | wipCr | costAfter |
      | 15 | 120     | 15        | 15      | 0       | 0     | 15    | 9         |
      | 18 | 144     | -9        | 0       | 9       | 9     | 0     | 7.5       |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_partShipped
  Scenario: Post calculation distributes the co-product's cost remainder (CHF) when part of the co-product is already shipped - in-stock share to P_Asset_Acct, shipped share to P_COGS_Acct
    # 15 kg rework received (120 CHF) against its share of 135 CHF: cost remainder 15 CHF. 5 of the 15 kg are shipped before the post calculation,
    # so 10/15 of the cost remainder (10 CHF) goes to the stock value and 5/15 (5 CHF) to the cost of goods sold.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 105 CHF          |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -15         | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted

    # Ship 5 KGM of the rework product, so that only 10 KGM are still in stock.
    And metasfresh contains M_PricingSystems
      | Identifier |
      | salesPS    |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx |
      | salesPL    | salesPS            | CH           | CHF           | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | salesPLV   | salesPL        |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | salesPLV               | reworkProd   | 20       | KGM      |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsVendor | IsCustomer | M_PricingSystem_ID |
      | customer   | N        | Y          | salesPS            |
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | C_Country_ID | IsShipToDefault | IsBillToDefault |
      | customerLocation | customer      | CH           | Y               | Y               |
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And for costing, create completed order with one line
      | C_OrderLine_ID | C_BPartner_ID | DateOrdered | DocBaseType | M_Warehouse_ID | M_Product_ID | QtyEntered | Price |
      | so1_l1         | customer      | 2024-03-26  | SOO         | 540008         | reworkProd   | 5          | 20    |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier |
      | sched1     | so1_l1                    |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier |
      | shipment1             | sched1                           |
    And Wait until documents shipment1 are posted
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 15          |

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 10        | 0         | 0 PCE |
      | distributionCostCollector | P_COGS_Acct           | reworkProd   | mainLocator  | 5         | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 15        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # The 10 kg still in stock: (10 kg x 8 CHF + 10 CHF) / 10 kg = 9 CHF.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 9 CHF            | 10 KGM     |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_severalRaw
  Scenario: Post calculation distributes the co-product's cost remainder (CHF) when the finished good's cost remainder is 0 CHF - two raw materials at different cost prices
    # Per finished good: 20 kg rawA (5 CHF/kg) + 10 kg rawB (6.5 CHF/kg), -5.625 kg rework. An order for 3 PCE issues 60 kg rawA (300 CHF) and 30 kg rawB (195 CHF)
    # = 495 CHF; the rework's share is 30 % x 495 = 148.5 CHF, the finished good's 346.5 CHF = 3 PCE x 115.5 CHF (its cost remainder is 0 CHF).
    # 15 kg rework received by hand = 15 x 8 = 120 CHF: cost remainder 28.5 CHF.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd2  | PCE      |
      | rawA       | KGM      |
      | rawB       | KGM      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryA     | inventoryLineA     | 2024-03-20   | 540008         | rawA         | 0       | 60       | KGM          | 5         | huA     |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inventoryB     | inventoryLineB     | 2024-03-20   | 540008         | rawB         | 0       | 30       | KGM          | 6.5       | huB     |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawA         | 5 CHF            |
      | rawB         | 6.5 CHF          |
      | mainProd2    | 115.5 CHF        |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProd2Item                      | packTUItem                 | mainProd2               | 3   | 2022-01-01 |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom2       | mainProd2               | 2021-01-02 | bomVersion2                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | rawALine    | bom2                         | rawA                    | 2021-01-02 | 20       | CO            |
      | rawBLine    | bom2                         | rawB                    | 2021-01-02 | 10       | CO            |
      | reworkLine2 | bom2                         | reworkProd              | 2021-01-02 | -5.625   | CP            |
    And the PP_Product_BOM identified by bom2 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan2  | mobileWorkflow                | mainProd2               | bomVersion2                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd2               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan2                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawABomLine                    | ppOrder                | rawA                    | 60           | false           | KGM               | CO            |
      | rawBBomLine                    | ppOrder                | rawB                    | 30           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by huA is issued whole to PP_Order_BOMLine rawABomLine
    And the handling unit identified by huB is issued whole to PP_Order_BOMLine rawBBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProd2Item                      |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -15         | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    # Before: P_WIP_Acct = 495 CHF - 346.5 CHF - 120 CHF.
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 28.5        |

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd2               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 28.5      | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 28.5      | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    # Rework: 148.5 CHF / 15 kg = 9.9 CHF; finished good unchanged.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd2    | MovingAverageInvoice | 115.5 CHF        | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 9.9 CHF          | 15 KGM     |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_coAndByProduct
  Scenario: Post calculation distributes the co-product's cost remainder (CHF) with a by-product on the BOM - the by-product has no leg and stays at 0 CHF
    # Per finished good: 30 kg raw material, -5.625 kg rework (co-product, 30 %), -1 kg waste (by-product, no M_Product.CoProductCostDistributionPercent).
    # 15 kg rework (120 CHF against its share of 135 CHF: cost remainder 15 CHF) and 3 kg waste (0 CHF) are received by hand.
    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd3  | PCE      |
      | wasteProd  | KGM      |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd3    | 105 CHF          |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProd3Item                      | packTUItem                 | mainProd3               | 3   | 2022-01-01 |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
      | wasteProdItem                      | packTUItem                 | wasteProd               | 3   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom3       | mainProd3               | 2021-01-02 | bomVersion3                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLine3  | bom3                         | rawProduct              | 2021-01-02 | 30       | CO            |
      | reworkLine3 | bom3                         | reworkProd              | 2021-01-02 | -5.625   | CP            |
      | wasteLine3  | bom3                         | wasteProd               | 2021-01-02 | -1       | BY            |
    And the PP_Product_BOM identified by bom3 is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan3  | mobileWorkflow                | mainProd3               | bomVersion3                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd3               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan3                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
      | wasteBomLine                   | ppOrder                | wasteProd               | -3           | false           | KGM               | BY            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProd3Item                      |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | wasteBomLine        | wasteHU            | N               | 0     | N               | 1     | N               | 3           | wasteProdItem                      |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceiptCostCollector      | ppOrder                | reworkProd              | -15         | CO        | MixVariance       |
    And Wait until documents reworkReceiptCostCollector are posted
    # Before: P_WIP_Acct = 450 CHF - 315 CHF - 120 CHF - 0 CHF (waste).
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 15          |

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd3               | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    # The step matches every line of the collector: with no row for wasteProd, the by-product has no leg.
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 15        | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 15        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd3    | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 9 CHF            | 15 KGM     |
      | acctSchema      | wasteProd    | MovingAverageInvoice | 0 CHF            | 3 KGM      |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_reversal
  Scenario: Post calculation distributes the co-product's cost remainder (CHF) after a rework receipt was reversed and received again with another quantity
    # 17 kg rework received (136 CHF), that receipt reversed, then 15 kg received (120 CHF): only the 15 kg count; cost remainder 135 - 120 = 15 CHF.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | reworkProdItem17                   | packTUItem                 | reworkProd              | 17  | 2022-01-01 |
      | reworkProdItem15                   | packTUItem                 | reworkProd              | 15  | 2022-01-02 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 105 CHF          |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU1          | N               | 0     | N               | 1     | N               | 17          | reworkProdItem17                   |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceipt1                  | ppOrder                | reworkProd              | -17         | CO        | MixVariance       |
    And Wait until documents reworkReceipt1 are posted
    And the PP_Cost_Collector identified by reworkReceipt1 is reversed as reworkReceipt1Reversal
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU2          | N               | 0     | N               | 1     | N               | 15          | reworkProdItem15                   |
    And the not yet processed receipts and issues of PP_Order ppOrder are processed
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType |
      | reworkReceipt2                  | ppOrder                | reworkProd              | -15         | CO        | MixVariance       |
    And Wait until documents reworkReceipt2 are posted
    # Before: P_WIP_Acct = 450 CHF - 315 CHF - 120 CHF (the reversed receipt and its reversal net to 0 CHF).
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 15          |

    When the manufacturing order identified by ppOrder is distributed

    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType          |
      | distributionCostCollector       | ppOrder                | mainProd                | 0           | CO        | CostDifferenceDistribution |
    And Wait until documents distributionCostCollector are posted
    And Fact_Acct records are matching
      | Record_ID                 | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty   |
      | distributionCostCollector | P_Asset_Acct          | reworkProd   | mainLocator  | 15        | 0         | 0 PCE |
      | distributionCostCollector | P_WIP_Acct            | reworkProd   | mainLocator  | 0         | 15        | 0 PCE |
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice | CurrentQty |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          | 3 PCE      |
      | acctSchema      | reworkProd   | MovingAverageInvoice | 9 CHF            | 15 KGM     |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_close_noDifference
  Scenario: Document action Close creates no cost difference distribution when neither the finished good nor the co-product has a cost remainder
    # The finished good is received at 105 CHF x 3 PCE = 315 CHF and the rework at the planned 16.875 kg x 8 CHF = 135 CHF: both equal their share.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty    | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 16.875 | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 105 CHF          |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 16.875      | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd     | MovingAverageInvoice | 105 CHF          |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postCalc_closes_once
  Scenario: Post calculation creates the cost difference distribution once, although the close it ends with also distributes first
    # Post calculation creates the cost difference distribution and then closes the order in the same transaction: the close must not create a second one
    # before the first is posted.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 15  | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 0 CHF            |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 15          | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the manufacturing order identified by ppOrder is distributed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_close_inOneTrx
  Scenario: Raw material issue, receipt of the finished good and close in one transaction, as the picking does - the cost remainders are distributed before the close
    # The issue and the receipt are not posted yet when the order is closed in the same transaction. The finished good is received at 0 CHF; the rework is not received at all.
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 0 CHF            |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    When the HU inputHU is issued to PP_Order_BOMLine inputBomLine, the order ppOrder receives 3 PCE and is closed in one transaction
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |

# ###############################################################################################################################################
# Posting error while a close posts first: two co-products whose M_Product.CoProductCostDistributionPercent add up to 110 % make the posting of their
# receipt cost collectors fail (as in coProductCostDistributionPercent.feature, the scenario with 60 % and 50 %).
# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postingError_docActionClose_refused
  Scenario: Document action Close is refused when the posting before the close fails
    And metasfresh contains M_Products:
      | Identifier  | X12DE355 |
      | mainProdE   | PCE      |
      | rawProductE | PCE      |
      | coProdAE    | PCE      |
      | coProdBE    | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID  | M_InventoryLine_ID  | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inputInventoryE | inputInventoryLineE | 2024-03-20   | 540008         | rawProductE  | 0       | 30       | PCE          | 15        | inputHUE |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | coProdAE                | 60                               |
      | coProdBE                | 50                               |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProdEItem                      | packTUItem                 | mainProdE               | 24  | 2022-01-01 |
      | coProdAEItem                       | packTUItem                 | coProdAE                | 6   | 2022-01-01 |
      | coProdBEItem                       | packTUItem                 | coProdBE                | 6   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomE       | mainProdE               | 2021-01-02 | bomVersionE                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier   | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLineE   | bomE                         | rawProductE             | 2021-01-02 | 5        | CO            |
      | coProdALineE | bomE                         | coProdAE                | 2021-01-02 | -1       | CP            |
      | coProdBLineE | bomE                         | coProdBE                | 2021-01-02 | -1       | CP            |
    And the PP_Product_BOM identified by bomE is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanE  | mobileWorkflow                | mainProdE               | bomVersionE                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrderE               | MOP         | mainProdE               | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanE                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLineE                  | ppOrderE               | rawProductE             | 30           | false           | PCE               | CO            |
      | coProdABomLineE                | ppOrderE               | coProdAE                | -6           | false           | PCE               | CP            |
      | coProdBBomLineE                | ppOrderE               | coProdBE                | -6           | false           | PCE               | CP            |
    And the handling unit identified by inputHUE is issued whole to PP_Order_BOMLine inputBomLineE
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | mainHUE            | N               | 0     | N               | 1     | N               | 24          | mainProdEItem                      |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | coProdABomLineE     | coHUAE             | N               | 0     | N               | 1     | N               | 6           | coProdAEItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | coProdBBomLineE     | coHUBE             | N               | 0     | N               | 1     | N               | 6           | coProdBEItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrderE               |
    When closing the manufacturing order identified by ppOrderE fails with AD_Message de.metas.manufacturing.CoProductCostDistributionPercentSum_ExceedsMax
    Then PP_Order ppOrderE has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrderE   | CO        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_postingError_bulkClose_countedFailed
  Scenario: Close selection counts an order whose posting before the close fails as failed and closes the other one
    And metasfresh contains M_Products:
      | Identifier  | X12DE355 |
      | mainProdE   | PCE      |
      | rawProductE | PCE      |
      | coProdAE    | PCE      |
      | coProdBE    | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID  | M_InventoryLine_ID  | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inputInventoryE | inputInventoryLineE | 2024-03-20   | 540008         | rawProductE  | 0       | 30       | PCE          | 15        | inputHUE |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | coProdAE                | 60                               |
      | coProdBE                | 50                               |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty | ValidFrom  |
      | mainProdEItem                      | packTUItem                 | mainProdE               | 24  | 2022-01-01 |
      | coProdAEItem                       | packTUItem                 | coProdAE                | 6   | 2022-01-01 |
      | coProdBEItem                       | packTUItem                 | coProdBE                | 6   | 2022-01-01 |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomE       | mainProdE               | 2021-01-02 | bomVersionE                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier   | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLineE   | bomE                         | rawProductE             | 2021-01-02 | 5        | CO            |
      | coProdALineE | bomE                         | coProdAE                | 2021-01-02 | -1       | CP            |
      | coProdBLineE | bomE                         | coProdBE                | 2021-01-02 | -1       | CP            |
    And the PP_Product_BOM identified by bomE is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanE  | mobileWorkflow                | mainProdE               | bomVersionE                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrderE               | MOP         | mainProdE               | 6          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanE                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLineE                  | ppOrderE               | rawProductE             | 30           | false           | PCE               | CO            |
      | coProdABomLineE                | ppOrderE               | coProdAE                | -6           | false           | PCE               | CP            |
      | coProdBBomLineE                | ppOrderE               | coProdBE                | -6           | false           | PCE               | CP            |
    And the handling unit identified by inputHUE is issued whole to PP_Order_BOMLine inputBomLineE
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | mainHUE            | N               | 0     | N               | 1     | N               | 24          | mainProdEItem                      |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | coProdABomLineE     | coHUAE             | N               | 0     | N               | 1     | N               | 6           | coProdAEItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrderE    | coProdBBomLineE     | coHUBE             | N               | 0     | N               | 1     | N               | 6           | coProdBEItem                       |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrderE               |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID.Identifier | M_HU_PI_Item_ID.Identifier | M_Product_ID.Identifier | Qty    | ValidFrom  |
      | reworkProdItem                     | packTUItem                 | reworkProd              | 16.875 | 2022-01-01 |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | mainProd     | 0 CHF            |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 90           | false           | KGM               | CO            |
      | reworkBomLine                  | ppOrder                | reworkProd              | -16.875      | false           | KGM               | CP            |
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | mainHU             | N               | 0     | N               | 1     | N               | 3           | mainProdItem                       |
    And receive HUs for PP_Order with M_HU_LUTU_Configuration:
      | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID.Identifier | IsInfiniteQtyLU | QtyLU | IsInfiniteQtyTU | QtyTU | IsInfiniteQtyCU | QtyCUsPerTU | M_HU_PI_Item_Product_ID.Identifier |
      | ppOrder     | reworkBomLine       | reworkHU           | N               | 0     | N               | 1     | N               | 16.875      | reworkProdItem                     |
    And complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    When the AD_Process with value 'PP_Order_CloseSelection' is run on the records identified by 'ppOrderE,ppOrder'
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrderE   | CO        |
      | ppOrder    | CL        |
    And PP_Order ppOrderE has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
