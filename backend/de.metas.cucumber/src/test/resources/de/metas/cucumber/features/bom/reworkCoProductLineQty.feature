@from:cucumber
@allure.label.epic:E0380_Masterdata_Products
@allure.label.feature:F00500
@ghActions:run_on_executor3
Feature: Rework co-product BOM line with a negative quantity
## F00500: Product BOM
  # me03 33508, milestone 1: the manual rework flow. The rework quantity is typed on the co-product (CP) BOM line as a
  # NEGATIVE quantity (an output). These scenarios pin that such a line saves, is copied by "PP_Product_BOM CopyFrom"
  # and is planned onto the manufacturing order as a negative PP_Order_BOMLine.QtyRequiered.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-03-26T13:30:13+01:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION

    And metasfresh contains M_Products:
      | Identifier  | X12DE355 |
      | mainProd    | KGM      |
      | mainProdB   | KGM      |
      | copyProd    | KGM      |
      | rawProduct  | KGM      |
      | reworkProd  | KGM      |

    # "create PP_Order" enters QtyEntered in the each-UOM (Stk), while the finished goods are stocked in KGM: 1 Stk = 1 KGM, so 10 enters 10 KGM
    And metasfresh contains C_UOM_Conversions
      | M_Product_ID.Identifier | FROM_C_UOM_ID.X12DE355 | TO_C_UOM_ID.X12DE355 | MultiplyRate |
      | mainProd                | KGM                    | PCE                  | 1            |
      | mainProdB               | KGM                    | PCE                  | 1            |

    And load AD_Workflow:
      | AD_Workflow_ID.Identifier | Name                   |
      | mobileWorkflow            | mobileUI_workflow_test |
    And load S_Resource:
      | S_Resource_ID.Identifier | S_Resource_ID |
      | testResource             | 540011        |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S33508_TC2
  Scenario: A rework co-product line saves with a negative quantity and plans the rework on the order
    # BOM A: absolute quantities per finished good (raw 1.15 KGM, rework -0.375 KGM).
    # BOM B: percentage quantities (raw 115 %, rework -15 %), the shape of the real BOM 2006813.
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomA       | mainProd                | 2021-01-02 | bomAVersion                          |
      | bomB       | mainProdB               | 2021-01-02 | bomBVersion                          |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | rawLineA    | bomA                         | rawProduct              | 2021-01-02 | 1.15     | false           | CO            | KGM               |
      | reworkLineA | bomA                         | reworkProd              | 2021-01-02 | -0.375   | false           | CP            | KGM               |
      | rawLineB    | bomB                         | rawProduct              | 2021-01-02 | 115      | true            | CO            | KGM               |
      | reworkLineB | bomB                         | reworkProd              | 2021-01-02 | -15      | true            | CP            | KGM               |
    And the PP_Product_BOM identified by bomA is completed
    And the PP_Product_BOM identified by bomB is completed
    And metasfresh contains PP_Product_Plannings
      | Identifier | OPT.AD_Workflow_ID.Identifier | M_Product_ID.Identifier | OPT.PP_Product_BOMVersions_ID.Identifier | IsCreatePlan |
      | prodPlanA  | mobileWorkflow                | mainProd                | bomAVersion                              | false        |
      | prodPlanB  | mobileWorkflow                | mainProdB               | bomBVersion                              | false        |

    And verify that bomLine was created for bom
      | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | Line | Qty    | UomCode | IsQtyPercentage |
      | bomA                         | rawProduct              | 10   | 1.15   | KGM     | false           |
      | bomA                         | reworkProd              | 20   | -0.375 | KGM     | false           |
      | bomB                         | rawProduct              | 10   | 115    | KGM     | true            |
      | bomB                         | reworkProd              | 20   | -15    | KGM     | true            |

    When create PP_Order:
      | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument | OPT.PP_Product_Planning_ID.Identifier |
      | ppOrderA               | MOP         | mainProd                | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanA                             |
      | ppOrderB               | MOP         | mainProdB               | 10         | testResource             | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | 2024-03-26T23:59:00.00Z | Y                | prodPlanB                             |
    Then after not more than 60s, PP_Order_BomLines are found
      | PP_Order_BOMLine_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | QtyRequiered | IsQtyPercentage | C_UOM_ID.X12DE355 | ComponentType |
      | reworkOrderLineA               | ppOrderA               | reworkProd              | -3.75        | false           | KGM               | CP            |
      | reworkOrderLineB               | ppOrderB               | reworkProd              | -1.5         | true            | KGM               | CP            |

# ###############################################################################################################################################
  @from:cucumber
  @Id:S33508_TC3
  Scenario: Copy from BOM keeps the rework line's negative quantity
    # The target BOM belongs to a SEPARATE product with no lines: the step "metasfresh contains PP_Product_BOM" reuses an
    # existing BOM of the same product, and CopyFromBOM returns without copying when source = target or when the target has lines.
    Given metasfresh contains PP_Product_BOM
      | Identifier | M_Product_ID.Identifier | ValidFrom  | PP_Product_BOMVersions_ID.Identifier |
      | bomA       | mainProd                | 2021-01-02 | bomAVersion                          |
      | bomCopy    | copyProd                | 2021-01-02 | bomCopyVersion                       |
    And metasfresh contains PP_Product_BOMLines
      | Identifier  | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | ValidFrom  | QtyBatch | IsQtyPercentage | ComponentType | C_UOM_ID.X12DE355 |
      | rawLineA    | bomA                         | rawProduct              | 2021-01-02 | 1.15     | false           | CO            | KGM               |
      | reworkLineA | bomA                         | reworkProd              | 2021-01-02 | -0.375   | false           | CP            | KGM               |

    When the AD_Process with value 'PP_Product_BOM CopyFrom' is run on the record identified by 'bomCopy' with parameters:
      | ParameterName     | Value.Identifier |
      | PP_Product_BOM_ID | bomA             |

    Then verify that bomLine was created for bom
      | PP_Product_BOM_ID.Identifier | M_Product_ID.Identifier | Line | Qty    | UomCode | IsQtyPercentage |
      | bomCopy                      | rawProduct              | 10   | 1.15   | KGM     | false           |
      | bomCopy                      | reworkProd              | 20   | -0.375 | KGM     | false           |
