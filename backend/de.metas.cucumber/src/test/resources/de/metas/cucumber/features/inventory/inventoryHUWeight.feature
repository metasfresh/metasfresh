@from:cucumber
@allure.label.epic:E0350_Warehouse_Managment
@allure.label.feature:F5010
@ghActions:run_on_executor6
Feature: The weight of an HU follows its counted quantity
## F5010: Inventory

  Product with a weight: the changed quantity times the product's weight is added to the HU or taken out of it, exactly once.
  Product without a weight: a lowered HU gives its weight away in proportion to the quantity.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-04-29T08:00:00+02:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION

    # The inventory line's attribute set carries the weights too.
    # M_HU_PI_Attribute_StepDef's @After hook restores the original values.
    And update M_HU_PI_Attribute UseInASI:
      | M_HU_PI_Version_ID | M_Attribute.Value | UseInASI |
      | 100                | WeightNet         | Y        |
      | 100                | WeightTare        | Y        |
      | 100                | WeightGross       | Y        |

    And metasfresh contains M_Warehouse:
      | M_Warehouse_ID |
      | warehouse      |
    And metasfresh contains M_Products:
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | product    | PCE      | 0.600 KGM | 0.615 KGM   |
      | noWeight   | PCE      |           |             |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | LU         |
      | TU         |
      | carton     |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | LU_version         | LU         | LU          | Y         |
      | TU_version         | TU         | TU          | Y         |
      | carton_version     | carton     | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID | M_HU_PI_Version_ID | ItemType | Qty | Included_HU_PI_ID |
      | LU_HU_Item      | LU_version         | HU       | 40  | TU                |
      | TU_PI_Item      | TU_version         | MI       | 0   |                   |
      | carton_PI_Item  | carton_version     | MI       | 0   |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty     |
      | TUx10                   | TU_PI_Item      | product      | 10 PCE  |
      | cartonProduct           | carton_PI_Item  | product      | 500 PCE |
      | cartonNoWeight          | carton_PI_Item  | noWeight     | 500 PCE |

    And metasfresh contains M_AttributeSetInstance with identifier "asi":
      """
      {
        "attributeInstances": [
          { "attributeCode": "Lot-Nummer", "valueStr": "L1" }
        ]
      }
      """
    And metasfresh contains M_AttributeSetInstance with identifier "asiWithWeight":
      """
      {
        "attributeInstances": [
          { "attributeCode": "Lot-Nummer", "valueStr": "L1" },
          { "attributeCode": "WeightNet", "valueNumber": 45 }
        ]
      }
      """

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting an HU from 120 PCE to <QtyCount> PCE changes its weight once, reversing the inventory restores it
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |
      | hu      | WeightTare           | 1.800       |
      | hu      | WeightGross          | 73.800      |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount       | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 120 PCE | <QtyCount> PCE | hu      | asi                       |
    And complete inventory with inventoryIdentifier 'count'
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber   |
      | hu      | WeightNet            | <WeightNet>   |
      | hu      | WeightTare           | <WeightTare>  |
      | hu      | WeightGross          | <WeightGross> |

    When the inventory identified by count is reversed
    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | hu      | product      | 120 |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |
      | hu      | WeightTare           | 1.800       |
      | hu      | WeightGross          | 73.800      |

    Examples:
      | QtyCount | WeightNet | WeightTare | WeightGross |
      | 0        | 0.000     | 0.000      | 0.000       |
      | 90       | 54.000    | 1.350      | 55.350      |
      | 150      | 90.000    | 2.250      | 92.250      |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting an HU of product <Product>, weighed at <WeightStart> kg, from 120 PCE to <QtyCount> PCE, reversing the inventory restores the weight
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 120 PCE  | hu      |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber   |
      | hu      | WeightNet            | <WeightStart> |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount       | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | <Product>    | 120 PCE | <QtyCount> PCE | hu      | asi                       |
    And complete inventory with inventoryIdentifier 'count'
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber   |
      | hu      | WeightNet            | <WeightAfter> |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber   |
      | hu      | WeightNet            | <WeightStart> |

    Examples:
      | Product  | WeightStart | QtyCount | WeightAfter |
      | product  | 75.000      | 0        | 3.000       |
      | product  | 75.000      | 90       | 57.000      |
      | product  | 75.000      | 150      | 93.000      |
      | product  | 60.000      | 10       | 5.000       |
      | product  | 0.000       | 0        | 0.000       |
      | product  | 0.000       | 90       | 0.000       |
      | product  | 0.000       | 150      | 0.000       |
      | noWeight | 72.000      | 0        | 0.000       |
      | noWeight | 72.000      | 90       | 54.000      |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: A weight that is already on the inventory line is not added to the HU when counting from 120 PCE to <QtyCount> PCE
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount       | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 120 PCE | <QtyCount> PCE | hu      | asiWithWeight             |
    And complete inventory with inventoryIdentifier 'count'
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | <WeightNet> |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber         |
      | hu      | WeightNet            | <WeightNetReversed> |

    # 117 = 72 + 45: known limit. The reversal of a lower count gives the weight of the line to the HU,
    # because it cannot tell whether the count moved that weight from the HU to the line, or it was there before.
    Examples:
      | QtyCount | WeightNet | WeightNetReversed |
      | 90       | 54.000    | 117.000           |
      | 150      | 90.000    | 72.000            |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: Reversing an inventory whose count moved the weight of the HU to the inventory line gives that weight back to the HU
    Given metasfresh contains M_AttributeSetInstance with identifier "asiWithWeightOfHU":
      """
      {
        "attributeInstances": [
          { "attributeCode": "Lot-Nummer", "valueStr": "L1" },
          { "attributeCode": "WeightNet", "valueNumber": 18 },
          { "attributeCode": "WeightTare", "valueNumber": 0.45 }
        ]
      }
      """
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      | asi                       |
      | count          | warehouse      | 2026-04-29   | product      | 120 PCE | 90 PCE   | hu      | asiWithWeightOfHU         |
    # The state after a count that took the weight of 30 PCE out of the HU twice, and left it on the inventory line once
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightTare           | 0.900       |
      | hu      | WeightNet            | 36.000      |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 36.000      |
      | hu      | WeightTare           | 0.900       |
      | hu      | WeightGross          | 36.900      |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |
      | hu      | WeightTare           | 1.800       |
      | hu      | WeightGross          | 73.800      |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting lowers net and tare weight once, with UseInASI <NetInASI> for WeightNet and <TareInASI> for WeightTare
    Given update M_HU_PI_Attribute UseInASI:
      | M_HU_PI_Version_ID | M_Attribute.Value | UseInASI    |
      | 100                | WeightNet         | <NetInASI>  |
      | 100                | WeightTare        | <TareInASI> |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |

    When metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | warehouse      | 2026-04-29   | product      | 120 PCE | 90 PCE   | hu      | asi                       |
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 54.000      |
      | hu      | WeightTare           | 1.350       |
      | hu      | WeightGross          | 55.350      |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |
      | hu      | WeightTare           | 1.800       |
      | hu      | WeightGross          | 73.800      |

    Examples:
      | NetInASI | TareInASI |
      | Y        | N         |
      | N        | N         |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: Counting a pallet lower changes its weight once and keeps its WeightTareAdjust
    Given metasfresh contains M_HU_PI_Attribute:
      | M_HU_PI_Version_ID | M_Attribute.Value |
      | LU_version         | WeightTareAdjust  |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightTareAdjust     | 2.000       |
      | lu      | WeightGross          | 248.000     |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 240.000     |
      | lu      | WeightTare           | 6.000       |
      | lu      | WeightTareAdjust     | 2.000       |
      | lu      | WeightGross          | 248.000     |

    When metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | warehouse      | 2026-04-29   | product      | 400 PCE | 300 PCE  | lu      | asi                       |
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 180.000     |
      | lu      | WeightTare           | 4.500       |
      | lu      | WeightTareAdjust     | 2.000       |
      | lu      | WeightGross          | 186.500     |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: An inventory in a unit that the product cannot be converted to is refused when counting <CountedHU>, and no HU changes
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |
    And metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook   | QtyCount   | M_HU_ID     |
      | count          | product      | <QtyBook> | <QtyCount> | <CountedHU> |
    Then the inventory identified by count cannot be completed because of AD_Message NoUOMConversion
    And validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | hu      | product      | 120 |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |

    Examples:
      | CountedHU | QtyBook | QtyCount |
      | newHU     | 0 LTR   | 90 LTR   |
      | hu        | 120 LTR | 90 LTR   |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting two HUs on one inventory line to <QtyCount1> PCE and <QtyCount2> PCE changes the weight of each HU by its own quantity
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial1       | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu1     |
      | initial2       | warehouse      | 2026-04-29   | product      | 0 PCE   | 60 PCE   | hu2     |
    And metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID |
      | count          | countLine          | product      | 0 PCE   | 0 PCE    | asi                       |

    When the M_HUs are counted on M_InventoryLines:
      | M_InventoryLine_ID | M_HU_ID | QtyCount        |
      | countLine          | hu1     | <QtyCount1> PCE |
      | countLine          | hu2     | <QtyCount2> PCE |
    And complete inventory with inventoryIdentifier 'count'

    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty         |
      | hu1     | product      | <QtyCount1> |
      | hu2     | product      | <QtyCount2> |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber    |
      | hu1     | WeightNet            | <WeightNet1>   |
      | hu1     | WeightTare           | <WeightTare1>  |
      | hu1     | WeightGross          | <WeightGross1> |
      | hu2     | WeightNet            | <WeightNet2>   |
      | hu2     | WeightTare           | <WeightTare2>  |
      | hu2     | WeightGross          | <WeightGross2> |

    Examples:
      | QtyCount1 | QtyCount2 | WeightNet1 | WeightTare1 | WeightGross1 | WeightNet2 | WeightTare2 | WeightGross2 |
      | 90        | 75        | 54.000     | 1.350       | 55.350       | 45.000     | 1.125       | 46.125       |
      | 150       | 40        | 90.000     | 2.250       | 92.250       | 24.000     | 0.600       | 24.600       |
      | 90        | 40        | 54.000     | 1.350       | 55.350       | 24.000     | 0.600       | 24.600       |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting two HUs of a product without weight on one inventory line to <QtyCount1> PCE and <QtyCount2> PCE, a decreased HU gives its weight away, an increased HU keeps its weight
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial1       | warehouse      | 2026-04-29   | noWeight     | 0 PCE   | 120 PCE  | hu1     |
      | initial2       | warehouse      | 2026-04-29   | noWeight     | 0 PCE   | 60 PCE   | hu2     |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu1     | WeightNet            | 72.000      |
      | hu2     | WeightNet            | 36.000      |
    And metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID |
      | count          | countLine          | noWeight     | 0 PCE   | 0 PCE    | asi                       |

    When the M_HUs are counted on M_InventoryLines:
      | M_InventoryLine_ID | M_HU_ID | QtyCount        |
      | countLine          | hu1     | <QtyCount1> PCE |
      | countLine          | hu2     | <QtyCount2> PCE |
    And complete inventory with inventoryIdentifier 'count'

    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber  |
      | hu1     | WeightNet            | <WeightNet1> |
      | hu2     | WeightNet            | <WeightNet2> |

    Examples:
      | QtyCount1 | QtyCount2 | WeightNet1 | WeightNet2 |
      | 90        | 40        | 54.000     | 24.000     |
      | 150       | 75        | 72.000     | 36.000     |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Reversing a count of two HUs of product <Product> puts <NewQty> PCE with their weight into a new HU
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial1       | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 120 PCE  | hu1     |
      | initial2       | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 60 PCE   | hu2     |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu1     | WeightNet            | 72.000      |
      | hu2     | WeightNet            | 36.000      |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | Value |
      | hu1     | Lot-Nummer           | L1    |
      | hu2     | Lot-Nummer           | L1    |
    And metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | M_AttributeSetInstance_ID |
      | count          | countLine          | <Product>    | 0 PCE   | 0 PCE    | asi                       |
    And the M_HUs are counted on M_InventoryLines:
      | M_InventoryLine_ID | M_HU_ID | QtyCount        |
      | countLine          | hu1     | 90 PCE          |
      | countLine          | hu2     | <QtyCount2> PCE |
    And complete inventory with inventoryIdentifier 'count'

    When the inventory identified by count is reversed into the new M_HU newHU
    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty      |
      | newHU   | <Product>    | <NewQty> |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | newHU   | WeightNet            | <NewWeight> |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | Value |
      | newHU   | Lot-Nummer           | L1    |

    Examples:
      | Product  | QtyCount2 | NewQty | NewWeight |
      | product  | 75        | 15     | 9.000     |
      | product  | 40        | 50     | 30.000    |
      | noWeight | 40        | 50     | 30.000    |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Reversing the inventory that created an HU of product <Product> leaves <CartonWeight> kg in its carton
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | other          | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 100 PCE  | otherHU | asi                       |
      | create         | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 120 PCE  | hu      | asi                       |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | otherHU | WeightNet            | 60.000      |
      | hu      | WeightNet            | 75.000      |
    And transform CU to new TUs
      | sourceCU | cuQty | M_HU_PI_Item_Product_ID | resultedNewTUs | resultedNewCUs  |
      | otherHU  | 100   | <CartonPI>              | carton         | otherHUInCarton |
    And move CU to existing TU
      | sourceCU | targetTU | qty |
      | hu       | carton   | 120 |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | carton  | WeightNet            | 135.000     |

    When the inventory identified by create is reversed
    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | carton  | <Product>    | 100 |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber    |
      | carton  | WeightNet            | <CartonWeight> |

    Examples:
      | Product  | CartonPI       | CartonWeight |
      | product  | cartonProduct  | 63.000       |
      | noWeight | cartonNoWeight | 60.000       |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: Counting an HU inside a carton to 0 PCE takes its own weight out of the carton, reversing the inventory gives the HU its own weight back
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | other          | warehouse      | 2026-04-29   | product      | 0 PCE   | 100 PCE  | otherHU |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 75.000      |
    And transform CU to new TUs
      | sourceCU | cuQty | M_HU_PI_Item_Product_ID | resultedNewTUs | resultedNewCUs  |
      | otherHU  | 100   | cartonProduct           | carton         | otherHUInCarton |
    And move CU to existing TU
      | sourceCU | targetTU | qty |
      | hu       | carton   | 120 |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | carton  | WeightNet            | 135.000     |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 120 PCE | 0 PCE    | hu      | asi                       |
    And complete inventory with inventoryIdentifier 'count'
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | carton  | WeightNet            | 60.000      |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 75.000      |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting a carton with two HUs from 10 PCE to <QtyCount> PCE, reversing the inventory restores the weight of each HU
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial1       | warehouse      | 2026-04-29   | product      | 0 PCE   | 6 PCE    | hu1     |
      | initial2       | warehouse      | 2026-04-29   | product      | 0 PCE   | 4 PCE    | hu2     |
    And transform CU to new TUs
      | sourceCU | cuQty | M_HU_PI_Item_Product_ID | resultedNewTUs | resultedNewCUs |
      | hu1      | 6     | cartonProduct           | carton         | hu1InCarton    |
    And move CU to existing TU
      | sourceCU | targetTU | qty |
      | hu2      | carton   | 4   |
    And M_HU_Attribute is changed
      | M_HU_ID     | M_Attribute_ID.Value | ValueNumber |
      | hu1InCarton | WeightNet            | 3.600       |
      | hu2         | WeightNet            | 2.400       |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount       | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 10 PCE  | <QtyCount> PCE | carton  | asi                       |
    And complete inventory with inventoryIdentifier 'count'
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | carton  | WeightNet            | <WeightNet> |

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID     | M_Attribute_ID.Value | ValueNumber |
      | carton      | WeightNet            | 6.000       |
      | hu1InCarton | WeightNet            | 3.600       |
      | hu2         | WeightNet            | 2.400       |

    Examples:
      | QtyCount | WeightNet |
      | 5        | 3.000     |
      | 15       | 9.000     |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: Changing the quantity of an HU in the HU Manager down, up and down again changes its weight once each time
    Given metasfresh contains M_Inventories:
      | M_Inventory_ID | MovementDate | M_Warehouse_ID |
      | initial        | 2026-04-29   | warehouse      |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_InventoryLine_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 |
      | initial        | initialLine        | product      | 0       | 120      | PCE          |
    And the inventory identified by initial is completed
    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID | REST.Context |
      | initialLine        | hu      | M_HU_ID      |
    And M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | Value |
      | hu      | Lot-Nummer           | L1    |
    And generate QR Codes for HUs
      | M_HU_ID | REST.Context |
      | hu      | qrCode       |

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      { "huId": "@M_HU_ID@", "huQRCode": @qrCode/asJsonString@, "qty": { "qty": 90, "uomCode": "PCE" } }
      """
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 54.000      |
      | hu      | WeightTare           | 1.350       |
      | hu      | WeightGross          | 55.350      |

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      { "huId": "@M_HU_ID@", "huQRCode": @qrCode/asJsonString@, "qty": { "qty": 130, "uomCode": "PCE" } }
      """
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 78.000      |
      | hu      | WeightTare           | 1.950       |
      | hu      | WeightGross          | 79.950      |

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      { "huId": "@M_HU_ID@", "huQRCode": @qrCode/asJsonString@, "qty": { "qty": 60, "uomCode": "PCE" } }
      """
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 36.000      |
      | hu      | WeightTare           | 0.900       |
      | hu      | WeightGross          | 36.900      |
