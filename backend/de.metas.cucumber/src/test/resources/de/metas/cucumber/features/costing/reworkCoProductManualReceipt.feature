@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@ghActions:run_on_executor9
Feature: Manual rework co-product receipt - what stays open on WIP per close path
## F1500: Costing

  # A rework co-product (CP, negative BOM quantity) is received by hand on its own PP_Order_BOMLine. That receipt is valued at the
  # rework product's CURRENT cost x received kg, while the cost carve (M_Product.CoProductCostDistributionPercent x total inbound
  # costs) is applied only inside a cost-difference distribution (cost collector type CostDifferenceDistribution). Post calculation
  # runs that distribution; Close selection (PP_Order_CloseSelection) and the document action Close do not. This feature pins the
  # resulting P_WIP_Acct balance per path. Several examples document a gap: the figures are the behaviour today, not the target.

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
  Scenario Outline: Close selection leaves the residual on WIP (documented gap)
    # Close selection does not distribute the cost difference today; this outline documents that behaviour and is changed when the distribution on every close path is built.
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
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | <wip>       |
    # No type 170, so the finished good keeps its current cost.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd     | MovingAverageInvoice | <fgCost> CHF     |

    Examples:
      | fgCost | kg     | receipt | wip |
      | 0      | 16.875 | 135     | 315 |
      | 105    | 16.875 | 135     | 0   |
      | 0      | 15     | 120     | 330 |
      | 105    | 15     | 120     | 15  |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S_reworkReceipt_docActionClose
  Scenario Outline: Document action Close leaves the residual on WIP (documented gap)
    # The document action Close does not distribute the cost difference today (wip 330 = 315 + (135 - 120): the finished good's residual plus the rework carve minus the rework receipt); this outline documents that behaviour and is changed when the distribution on every close path is built.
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
    And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | <wip>       |
    # No type 170, so the finished good keeps its current cost.
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID     | CurrentCostPrice |
      | acctSchema      | mainProd     | MovingAverageInvoice | <fgCost> CHF     |

    Examples:
      | fgCost | kg     | receipt | wip |
      | 0      | 16.875 | 135     | 315 |
      | 105    | 16.875 | 135     | 0   |
      | 0      | 15     | 120     | 330 |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S33815_RW_1
  Scenario Outline: Finish production on mobile closes only when the settlement leaves no WIP difference
    # Main product residual non-zero: the mobile finish settles it (and the rework residual) and closes. Main product balanced but
    # rework received below its carve (row 3: 120 instead of 135): nothing would be settled, so the order stays completed with WIP 15.
    # Before the finish, «Kostendifferenz» sums the main- and co-product residuals and «Kostendifferenz vorhanden» says whether any is
    # not 0: main product only (row 1), both (row 2), co-product only (row 3), main +15 and co-product -15 cancelling out (row 4: 0 / Y).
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
    # The operator starts the mobile manufacturing job when production begins.
    And create JsonWFProcessStartRequest for manufacturing and store it in context as request payload:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the metasfresh REST-API endpoint path 'api/v2/userWorkflows/wfProcess/start' receives a 'POST' request with the payload from context and responds with '200' status code
    And store the endpoint path confirming the last activity of the workflow process from the response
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
    And after not more than 60s, PP_Orders are found
      | Identifier | DocStatus | CostDifference     | HasCostDifference     |
      | ppOrder    | CO        | <costDiffBefore>   | <hasCostDiffBefore>   |
    When a 'POST' request is sent to metasfresh REST-API with endpointPath from context and fulfills with '200' status code
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus   | PlanningStatus | CostDifference | HasCostDifference |
      | ppOrder    | <docStatus> | C              | <costDiff>     | <hasCostDiff>     |
    And PP_Order ppOrder has <distributions> completed PP_Cost_Collector of type CostDifferenceDistribution with total MovementQty 0
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | <wip>       |

    Examples:
      | fgCost | kg     | costDiffBefore | hasCostDiffBefore | docStatus | distributions | wip | costDiff | hasCostDiff |
      | 0      | 16.875 | -315           | Y                 | CL        | 1             | 0   | 0        | N           |
      | 0      | 15     | -330           | Y                 | CL        | 1             | 0   | 0        | N           |
      | 105    | 15     | -15            | Y                 | CO        | 0             | 15  | -15      | Y           |
      | 110    | 15     | 0              | Y                 | CL        | 1             | 0   | 0        | N           |
