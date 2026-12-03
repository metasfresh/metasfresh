@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F1514_Cost_Type_Moving_Average_Invoice
@ghActions:run_on_executor6
Feature: Manufacturing cost collector posting - substitute component issue
## F1500: Costing

  # A worker issues a HU of a substitute product (not the product of the BOM line) to the manufacturing order.
  # The system records that as a cost collector of type MethodChangeVariance, but physically it is a normal goods issue:
  # the stock of the substitute leaves the warehouse and goes into WIP. So it must
  # - post DR P_WIP_Acct / CR P_Asset_Acct of the substitute (and not touch a variance account),
  # - lower M_Cost.CurrentQty of the substitute by the issued qty,
  # - add the missing PP_Order_Cost row of the substitute (the order has a row only for the products of its BOM lines)
  #   instead of failing with "No order costs found".

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-03-26T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | A             |
    And cost elements for material costing methods AveragePO are active

    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | finProd    | PCE      |
      | compProd   | PCE      |
      | subProd    | PCE      |

    # Seed the component with a non-zero AveragePO current cost (10 CHF/PCE) and create its stock HU.
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | compInventory  | compInventoryLine  | 2024-03-20   | 540008         | compProd     | 0       | 100      | PCE          | 10        | compHU  |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID | CurrentCostPrice | CurrentQty |
      | acctSchema      | compProd     | AveragePO        | 10 CHF           | 100 PCE    |

    # The substitute: a different product than the BOM line's, with its own stock, HU and cost (20 CHF/PCE).
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | subInventory   | subInventoryLine   | 2024-03-20   | 540008         | subProd      | 0       | 5        | PCE          | 20        | subHU   |
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID | CurrentCostPrice | CurrentQty |
      | acctSchema      | subProd      | AveragePO        | 20 CHF           | 5 PCE      |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | finPackLU  |
      | finPackTU  |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | finPackLUVersion   | finPackLU  | LU          | Y         |
      | finPackTUVersion   | finPackTU  | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | finPackLUItem   | finPackLUVersion   | 1   | HU       | finPackTU         |
      | finPackTUItem   | finPackTUVersion   | 1   | MI       |                   |
    # The TU capacity has to cover the largest receipt in this feature in one go: receipt candidates are
    # aggregated per top-level HU, so a smaller capacity splits the receipt into one MaterialReceipt per TU.
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | finProdItem             | finPackTUItem   | finProd      | 100 | 2022-01-01 |

    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID | ValidFrom  | PP_Product_BOMVersions_ID |
      | bom        | finProd      | 2021-01-02 | bomVersion                |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID | M_Product_ID | ValidFrom  | QtyBatch | IsAllowIssuingAnyProduct |
      | bomLine    | bom               | compProd     | 2021-01-02 | 1        | Y                        |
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

    And load M_Warehouse:
      | M_Warehouse_ID | Value        |
      | warehouseStd   | StdWarehouse |


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  @from:cucumber
  Scenario: Issue a substitute product, then check cost, order cost and Fact_Acct
    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | finProd      | 1          | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | ppOrderBomLine      | ppOrder     | compProd     | 1            | false           | PCE               | CO            |
    When complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |

    # Issue the whole HU of the substitute product (5 PCE) to the BOM line of compProd
    And the handling unit identified by subHU is issued whole to PP_Order_BOMLine ppOrderBomLine

    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType    |
      | subIssueCostCollector           | ppOrder                | subProd                 | 5           | CO        | MethodChangeVariance |

    And Wait until documents subIssueCostCollector are posted

    # Stock of the substitute went down by the issued qty: 5 PCE - 5 PCE
    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID | CurrentCostPrice | CurrentQty |
      | acctSchema      | subProd      | AveragePO        | 20 CHF           | 0 PCE      |

    # The order had no PP_Order_Cost row for the substitute: it was added as a material issue row
    And PP_Order_Cost are found:
      | PP_Order_ID | M_Product_ID | M_CostElement_ID | PP_Order_Cost_TrxType | CurrentCostPrice |
      | ppOrder     | subProd      | AveragePO        | MI                    | 20 CHF           |

    # DR P_WIP_Acct / CR P_Asset_Acct, like a component issue: 5 PCE x 20 CHF = 100 CHF
    And Fact_Acct records are matching
      | Record_ID             | AccountConceptualName | M_Product_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | subIssueCostCollector | P_WIP_Acct            | subProd      | 100       | 0         | 5 PCE  |
      | subIssueCostCollector | P_Asset_Acct          | subProd      | 0         | 100       | -5 PCE |


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  @from:cucumber
  Scenario Outline: Issue a substitute product under costing method <method>, then check cost and Fact_Acct
    # The substitute's stock of 5 PCE is costed under this method too, so the issue takes M_Cost.CurrentQty
    # from 5 PCE to 0 PCE.
    # (LastPOPrice is no C_AcctSchema costing method, so its handler is covered by the JUnit test
    # ManufacturingComponentIssueReversalTest only.)
    And cost elements for material costing methods <method> are active
    And update C_AcctSchema:
      | C_AcctSchema_ID | CostingMethod |
      | acctSchema      | <code>        |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | subProd      | 20 CHF           |

    And create PP_Order:
      | PP_Order_ID | DocBaseType | M_Product_ID | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | PP_Product_Planning_ID |
      | ppOrder     | MOP         | finProd      | 1          | testResource  | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan               |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID | PP_Order_ID | M_Product_ID | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | ppOrderBomLine      | ppOrder     | compProd     | 1            | false           | PCE               | CO            |
    When complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |

    And the handling unit identified by subHU is issued whole to PP_Order_BOMLine ppOrderBomLine

    And after not more than 60s, PP_Cost_Collector are found:
      | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus | CostCollectorType    |
      | subIssueCostCollector           | ppOrder                | subProd                 | 5           | CO        | MethodChangeVariance |
    And Wait until documents subIssueCostCollector are posted

    And validate current costs
      | C_AcctSchema_ID | M_Product_ID | M_CostElement_ID | CurrentCostPrice | CurrentQty |
      | acctSchema      | subProd      | <method>         | 20 CHF           | 0 PCE      |

    And Fact_Acct records are matching
      | Record_ID             | AccountConceptualName | M_Product_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | subIssueCostCollector | P_WIP_Acct            | subProd      | 100       | 0         | 5 PCE  |
      | subIssueCostCollector | P_Asset_Acct          | subProd      | 0         | 100       | -5 PCE |

    Examples:
      | method               | code |
      | MovingAverageInvoice | M    |
      | StandardCosting      | S    |
