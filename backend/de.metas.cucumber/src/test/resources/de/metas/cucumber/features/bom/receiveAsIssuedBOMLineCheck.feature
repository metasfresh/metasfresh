@from:cucumber
@allure.label.epic:E0380_Masterdata_Products
@allure.label.feature:F00500
@allure.label.feature:F8044_MobileUI_Manufacturing_Automatic_Receipt_of_Packaging_Items
@ghActions:run_on_executor9
Feature: Issue method "Receive as issued" on a BOM line - save check
## F00500: Product BOM

  # "Receive as issued" (ReceiveAsIssued) is allowed on co-product (CP) and by-product (BY) lines only; "Issue only for what was received"
  # (IssueOnlyForReceived) on every other line type. The check runs when a PP_Product_BOMLine is saved and judges the values AFTER the save,
  # only when IssueMethod or ComponentType changes (so the existing lines that were saved before the check stay editable). A BOM copy is not checked.
  # The refusals are asserted with the AD_Message.ErrorCode and the start of the German base text (the client runs in de_DE).
  # Lines "saved before the check existed" are prepared with OPT.BypassInterceptors = Y (a plain SQL update of IssueMethod).

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-03-26T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION

    And metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | mainProd   | KGM      |
      | rawProduct | KGM      |
      | reworkProd | KGM      |
      | byProd     | KGM      |
      | pkProd     | KGM      |

    # "create PP_Order" enters QtyEntered in the each-UOM (Stk), while the finished goods are stocked in KGM: 1 Stk = 1 KGM
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID.Identifier | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProd                | KGM                    | PCE                  | 1            |

    And load AD_Workflow:
      | AD_Workflow_ID.Identifier | Name                   |
      | mobileWorkflow            | mobileUI_workflow_test |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_10
  Scenario: Receive as issued is accepted on a co-product and a by-product line
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    When metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | cpLine     | bom                          | reworkProd              | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -5       | true            | BY            | KGM               | ReceiveAsIssued |
    Then the PP_Product_BOMLine identified by cpLine has IssueMethod ReceiveAsIssued
    And the PP_Product_BOMLine identified by byLine has IssueMethod ReceiveAsIssued

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_20
  Scenario: Receive as issued is refused on a component line
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    When metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     | OPT.ErrorCode | OPT.ErrorMessage |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 120      | true            | CO            | KGM               | ReceiveAsIssued | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_30
  Scenario: Issue only for what was received is accepted on a packing line
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    When metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod          |
      | pkLine     | bom                          | pkProd                  | 2021-01-02 | 1        | false           | PK            | KGM               | IssueOnlyForReceived |
    Then the PP_Product_BOMLine identified by pkLine has IssueMethod IssueOnlyForReceived

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_40
  Scenario: Issue only for what was received is refused when set on a co-product or by-product line
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | cpLine     | bom                          | reworkProd              | 2021-01-02 | -20      | true            | CP            | KGM               |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -5       | true            | BY            | KGM               |
    When update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.ErrorCode                         | OPT.ErrorMessage                |
      | cpLine                           | IssueOnlyForReceived | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |
      | byLine                           | IssueOnlyForReceived | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_50
  Scenario: Changing the component type of a Receive-as-issued line to component is refused
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -5       | true            | BY            | KGM               | ReceiveAsIssued |
    When update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.ComponentType | OPT.ErrorCode                         | OPT.ErrorMessage                |
      | byLine                           | CO                | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_60
  Scenario: A line that holds an unsuitable value from before the check can still be edited in other columns
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -5       | true            | BY            | KGM               |
    # A by-line holding "Issue only for what was received", as the existing rows saved before the check
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.BypassInterceptors |
      | byLine                           | IssueOnlyForReceived | Y                      |
    When update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.Description |
      | byLine                           | a new text      |
    Then the PP_Product_BOMLine identified by byLine has IssueMethod IssueOnlyForReceived

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_70
  Scenario: Changing component type and issue method together to a suitable pair is accepted
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod |
      | cpLine     | bom                          | reworkProd              | 2021-01-02 | -20      | true            | CP            | KGM               | Issue       |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -5       | true            | BY            | KGM               | Backflush   |
      | coLine     | bom                          | pkProd                  | 2021-01-02 | 120      | true            | CO            | KGM               | Issue       |
    # A cp-line holding "Issue only for what was received", as the existing rows saved before the check
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.BypassInterceptors |
      | cpLine                           | IssueOnlyForReceived | Y                      |
    When update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.ComponentType | OPT.QtyBatch | OPT.IssueMethod |
      | cpLine                           | BY                | -20          | Issue           |
      | byLine                           | CP                | -20          | ReceiveAsIssued |
      | coLine                           | CP                | -20          | ReceiveAsIssued |
    Then the PP_Product_BOMLine identified by cpLine has IssueMethod Issue
    And the PP_Product_BOMLine identified by byLine has IssueMethod ReceiveAsIssued
    And the PP_Product_BOMLine identified by coLine has IssueMethod ReceiveAsIssued

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_80
  Scenario: Cloning a BOM keeps the issue method of its lines, also an unsuitable one saved before the check
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 120      | true            | CO            | KGM               | Backflush       |
      | rwLine     | bom                          | reworkProd              | 2021-01-02 | -20      | true            | CP            | KGM               | ReceiveAsIssued |
      | oldLine    | bom                          | byProd                  | 2021-01-02 | -5       | true            | CP            | KGM               | Issue           |
    # A cp-line holding "Issue only for what was received", as the existing rows saved before the check
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.BypassInterceptors |
      | oldLine                          | IssueOnlyForReceived | Y                      |
    And the PP_Product_BOM identified by bom is completed
    When the PP_Product_BOM identified by bom is cloned as bomClone
    Then the PP_Product_BOMLine identified by rwLine_clone has IssueMethod ReceiveAsIssued
    And the PP_Product_BOMLine identified by oldLine_clone has IssueMethod IssueOnlyForReceived

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_90
  Scenario: Backflush is still accepted on a co-product line
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    When metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod |
      | cpLine     | bom                          | reworkProd              | 2021-01-02 | -20      | true            | CP            | KGM               | Backflush   |
    Then the PP_Product_BOMLine identified by cpLine has IssueMethod Backflush

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_100
  Scenario: Changing the issue method of an existing manufacturing order line to an unsuitable one is refused
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 1.2      | false           | CO            | KGM               |
    And the PP_Product_BOM identified by bom is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | N                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawOrderLine                   | ppOrder                | rawProduct              | 12           | false           | KGM               | CO            |
    When update PP_Order_BOMLine:
      | PP_Order_BOMLine_ID.Identifier | OPT.IssueMethod | OPT.ErrorCode                         | OPT.ErrorMessage                |
      | rawOrderLine                   | ReceiveAsIssued | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_110
  Scenario: An order created from a BOM with an unsuitable line saved before the check still works to the end
    And documents are accounted immediately
    And load and update C_AcctSchema:
      | C_AcctSchema_ID | Name                  | CostingMethod |
      | acctSchema      | metas fresh UN/34 CHF | M             |
    And cost elements for material costing methods MovingAverageInvoice are active
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_InventoryLine_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | inputInventory | inputInventoryLine | 2024-03-20   | 540008         | rawProduct   | 0       | 12       | KGM          | 5         | inputHU |
    And update current costs
      | M_Product_ID | CurrentCostPrice |
      | rawProduct   | 5 CHF            |
    And metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 1.2      | false           | CO            | KGM               |
      | byLine     | bom                          | byProd                  | 2021-01-02 | -0.1     | false           | BY            | KGM               |
    # A by-line holding "Issue only for what was received", as the existing rows saved before the check
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.BypassInterceptors |
      | byLine                           | IssueOnlyForReceived | Y                      |
    And the PP_Product_BOM identified by bom is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
    # The order lines are new records: they take the BOM line's value and are not checked
    When create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlan                              |
    Then after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | inputBomLine                   | ppOrder                | rawProduct              | 12           | false           | KGM               | CO            |
      | byOrderLine                    | ppOrder                | byProd                  | -1           | false           | KGM               | BY            |
    And the PP_Order_BOMLine of PP_Order ppOrder for product byProd has IssueMethod IssueOnlyForReceived
    And the handling unit identified by inputHU is issued whole to PP_Order_BOMLine inputBomLine
    When complete planning for PP_Order:
      | PP_Order_ID.Identifier |
      | ppOrder                |
    And the manufacturing order identified by ppOrder is closed
    Then after not more than 60s, PP_Orders are found
      | Identifier | DocStatus |
      | ppOrder    | CL        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_120
  Scenario: A drafted order is re-pointed to a fixed BOM version and gets the new line's issue method
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 1.2      | false           | CO            | KGM               |
      | reworkLine | bom                          | reworkProd              | 2021-01-02 | -0.1     | false           | BY            | KGM               |
    # A by-line holding "Issue only for what was received", as the existing rows saved before the check
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.IssueMethod      | OPT.BypassInterceptors |
      | reworkLine                       | IssueOnlyForReceived | Y                      |
    And the PP_Product_BOM identified by bom is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | N                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | oldOrderLine                   | ppOrder                | reworkProd              | -1           | false           | KGM               | BY            |
    And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod IssueOnlyForReceived
    # The fix: the clone's line becomes a co-product line with Receive as issued, in one save
    And the PP_Product_BOM identified by bom is cloned as bomFixed
    And update PP_Product_BOMLine:
      | PP_Product_BOMLine_ID.Identifier | OPT.ComponentType | OPT.QtyBatch | OPT.IssueMethod |
      | reworkLine_clone                 | CP                | -0.1         | ReceiveAsIssued |
    When the PP_Product_BOM identified by bomFixed is completed
    Then the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod ReceiveAsIssued

# ###############################################################################################################################################
  @from:cucumber
  @Id:S34660_300
  Scenario: Changing the component type of an existing manufacturing order line so that its issue method is no longer allowed is refused
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bom        | mainProd                | 2021-01-02 | bomVersion                           |
    And metasfresh contains PP_Product_BOMLines
      | Identifier | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 | IssueMethod     |
      | rawLine    | bom                          | rawProduct              | 2021-01-02 | 1.2      | false           | CO            | KGM               | Backflush       |
      | reworkLine | bom                          | reworkProd              | 2021-01-02 | -0.1     | false           | CP            | KGM               | ReceiveAsIssued |
      | pkLine     | bom                          | pkProd                  | 2021-01-02 | 1        | false           | PK            | KGM               | IssueOnlyForReceived |
    And the PP_Product_BOM identified by bom is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlan   | mobileWorkflow                | mainProd                | bomVersion                               | false        |
    And create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrder                | MOP         | mainProd                | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | N                | prodPlan                              |
    And after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | rawOrderLine                   | ppOrder                | rawProduct              | 12           | false           | KGM               | CO            |
      | reworkOrderLine                | ppOrder                | reworkProd              | -1           | false           | KGM               | CP            |
      | pkOrderLine                    | ppOrder                | pkProd                  | 10           | false           | KGM               | PK            |
    # a co-product line holding "Receive as issued" cannot become a component line
    When update PP_Order_BOMLine:
      | PP_Order_BOMLine_ID.Identifier | OPT.ComponentType | OPT.ErrorCode                          | OPT.ErrorMessage               |
      | reworkOrderLine                | CO                | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |
    # a packing line holding "Issue only for what was received" cannot become a co-product line
    And update PP_Order_BOMLine:
      | PP_Order_BOMLine_ID.Identifier | OPT.ComponentType | OPT.ErrorCode                          | OPT.ErrorMessage               |
      | pkOrderLine                    | CP                | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE | ist bei einer Position der Art |
    # a component line may become a packing line (Backflush is allowed on every type)
    And update PP_Order_BOMLine:
      | PP_Order_BOMLine_ID.Identifier | OPT.ComponentType |
      | rawOrderLine                   | PK                |
    # the refused saves changed nothing, the accepted one did
    And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has ComponentType CP
    And the PP_Order_BOMLine of PP_Order ppOrder for product pkProd has ComponentType PK
    And the PP_Order_BOMLine of PP_Order ppOrder for product rawProduct has ComponentType PK
    And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod ReceiveAsIssued
    And the PP_Order_BOMLine of PP_Order ppOrder for product pkProd has IssueMethod IssueOnlyForReceived
