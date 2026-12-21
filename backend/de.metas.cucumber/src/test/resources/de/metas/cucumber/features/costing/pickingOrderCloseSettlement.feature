@from:cucumber
@allure.label.epic:E0226_Costing
@allure.label.feature:F1500_Costing
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@allure.label.feature:F8034_Manufacturing_Workflow_Activity_Material_Receipt
@ghActions:run_on_executor9
Feature: Picking order - the cost remainders are distributed when the picking closes the picking order
## F1500: Costing

  # Picking a finished good from a picking order issues the raw material, receives the finished good and closes the order in one transaction
  # (ProcessPickingCandidatesCommand). Before the close the order is posted, then the cost difference distribution is created if the finished good or
  # a co-product has a cost remainder (an amount in CHF) that is not 0 CHF, so the order's P_WIP_Acct balance ends at 0 CHF.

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
  @Id:S34660_pickingOrder_close_distributes
  Scenario: Picking from a picking order distributes the cost remainders (CHF) before the picking order is closed
    # The finished good is received at 0 CHF and the rework is not received: cost remainders of 315 CHF (finished good) and 135 CHF (rework).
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
      | salesPLV               | mainProd     | 200      | PCE      |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsVendor | IsCustomer | M_PricingSystem_ID |
      | customer   | N        | Y          | salesPS            |
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | C_Country_ID | IsShipToDefault | IsBillToDefault |
      | customerLocation | customer      | CH           | Y               | Y               |
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And for costing, create completed order with one line
      | C_OrderLine_ID | C_BPartner_ID | DateOrdered | DocBaseType | M_Warehouse_ID | M_Product_ID | QtyEntered | Price |
      | so1_l1         | customer      | 2024-03-26  | SOO         | 540008         | mainProd   | 3          | 200    |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier |
      | sched     | so1_l1                    |
    When the following qty is picked from the picking order
      | M_ShipmentSchedule_ID | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID | QtyPicked | QtyToIssue |
      | sched                 | ppOrder     | inputBomLine        | inputHU | 3 PCE     | 90 KGM     |
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |
    And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
    And Fact_Acct records balances over the whole PP_Order ppOrder are matching
      | AccountConceptualName | AcctBalance |
      | P_WIP_Acct            | 0           |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_pickingOrder_postingError_closesWithoutDistribution
  Scenario: A posting error before the close does not undo the picking: the picking order is closed without a cost difference distribution
    # Two co-products whose M_Product.CoProductCostDistributionPercent add up to 110 % make the posting of the raw material issue fail.
    And metasfresh contains M_Products:
      | Identifier  | X12DE355 |
      | mainProdE   | PCE      |
      | rawProductE | KGM      |
      | coProdAE    | PCE      |
      | coProdBE    | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID  | M_InventoryLine_ID  | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID  |
      | inputInventoryE | inputInventoryLineE | 2024-03-20   | 540008         | rawProductE  | 0       | 30       | KGM          | 15        | inputHUE |
    And update M_Product:
      | M_Product_ID.Identifier | CoProductCostDistributionPercent |
      | coProdAE                | 60                               |
      | coProdBE                | 50                               |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomE       | mainProdE               | 2021-01-02 | bomVersionE                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier   | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | ComponentType |
      | inputLineE   | bomE                         | rawProductE             | 2021-01-02 | 10       | CO            |
      | coProdALineE | bomE                         | coProdAE                | 2021-01-02 | -1       | CP            |
      | coProdBLineE | bomE                         | coProdBE                | 2021-01-02 | -1       | CP            |
    And the PP_Product_BOM identified by bomE is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanE  | mobileWorkflow                | mainProdE               | bomVersionE                              | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrderE               | MOP         | mainProdE               | 3          | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanE                             |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLineE                  | ppOrderE               | rawProductE             | 30           | false           | KGM               | CO            |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | salesPSE    |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx |
      | salesPLE    | salesPSE            | CH           | CHF           | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | salesPLVE   | salesPLE        |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | salesPLVE               | mainProdE     | 200      | PCE      |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsVendor | IsCustomer | M_PricingSystem_ID |
      | customerE   | N        | Y          | salesPSE            |
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | C_Country_ID | IsShipToDefault | IsBillToDefault |
      | customerLocationE | customerE      | CH           | Y               | Y               |
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And for costing, create completed order with one line
      | C_OrderLine_ID | C_BPartner_ID | DateOrdered | DocBaseType | M_Warehouse_ID | M_Product_ID | QtyEntered | Price |
      | so1_l1E         | customerE      | 2024-03-26  | SOO         | 540008         | mainProdE   | 3          | 200    |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier |
      | schedE     | so1_l1E                    |
    When the following qty is picked from the picking order
      | M_ShipmentSchedule_ID | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID  | QtyPicked | QtyToIssue |
      | schedE                | ppOrderE    | inputBomLineE       | inputHUE | 3 PCE     | 30 KGM     |
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrderE   | CL        |
    And PP_Order ppOrderE has 0 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
