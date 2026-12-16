@from:cucumber
@allure.label.epic:E0350_Warehouse_Managment
@allure.label.feature:F5010
@ghActions:run_on_executor6
Feature: The weight of an HU follows its counted quantity
## F5010: Inventory

  An inventory that lowers or raises the quantity of an HU moves the weight of the changed quantity exactly once.
  Reversing the inventory brings the HU back to the weight it had before.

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
      | product  | 75.000      | 90       | 56.250      |
      | product  | 75.000      | 150      | 93.000      |
      | noWeight | 72.000      | 90       | 54.000      |
      | noWeight | 72.000      | 150      | 72.000      |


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

    When the inventory identified by count is reversed
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 72.000      |
      | hu      | WeightTare           | 1.800       |

    Examples:
      | NetInASI | TareInASI |
      | Y        | N         |
      | N        | N         |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: Counting a pallet lower changes its weight once
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      |
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 240.000     |

    When metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | warehouse      | 2026-04-29   | product      | 400 PCE | 300 PCE  | lu      | asi                       |
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 180.000     |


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
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber   |
      | hu1     | WeightNet            | <WeightNet1>  |
      | hu1     | WeightTare           | <WeightTare1> |
      | hu2     | WeightNet            | <WeightNet2>  |
      | hu2     | WeightTare           | <WeightTare2> |

    Examples:
      | QtyCount1 | QtyCount2 | WeightNet1 | WeightTare1 | WeightNet2 | WeightTare2 |
      | 90        | 75        | 54.000     | 1.350       | 45.000     | 1.125       |
      | 150       | 40        | 90.000     | 2.250       | 24.000     | 0.600       |
      | 90        | 40        | 54.000     | 1.350       | 24.000     | 0.600       |


# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting two HUs of a product without weight on one inventory line to <QtyCount1> PCE and <QtyCount2> PCE, an increased HU takes its share of the weight that the decreased HU gave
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
      | 90        | 75        | 54.000     | 45.000     |
      | 150       | 40        | 84.000     | 24.000     |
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
      | noWeight | 75        | 15     | 9.000     |



# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Reversing the inventory that created an HU of product <Product> takes the whole weight of the HU out of its carton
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
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | carton  | WeightNet            | 60.000      |

    Examples:
      | Product  | CartonPI       |
      | product  | cartonProduct  |
      | noWeight | cartonNoWeight |



# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario Outline: Counting a carton with two HUs of product <Product> from 10 PCE to <QtyCount> PCE, reversing the inventory restores the weight of each HU
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial1       | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 6 PCE    | hu1     |
      | initial2       | warehouse      | 2026-04-29   | <Product>    | 0 PCE   | 4 PCE    | hu2     |
    And transform CU to new TUs
      | sourceCU | cuQty | M_HU_PI_Item_Product_ID | resultedNewTUs | resultedNewCUs |
      | hu1      | 6     | <CartonPI>              | carton         | hu1InCarton    |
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
      | count          | <Product>    | 10 PCE  | <QtyCount> PCE | carton  | asi                       |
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
      | Product  | CartonPI       | QtyCount | WeightNet |
      | product  | cartonProduct  | 5        | 3.000     |
      | product  | cartonProduct  | 15       | 9.000     |
      | noWeight | cartonNoWeight | 5        | 3.000     |
      | noWeight | cartonNoWeight | 15       | 6.000     |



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

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      { "huId": "@M_HU_ID@", "huQRCode": @qrCode/asJsonString@, "qty": { "qty": 130, "uomCode": "PCE" } }
      """
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 78.000      |
      | hu      | WeightTare           | 1.950       |

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      { "huId": "@M_HU_ID@", "huQRCode": @qrCode/asJsonString@, "qty": { "qty": 60, "uomCode": "PCE" } }
      """
    Then M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 36.000      |
      | hu      | WeightTare           | 0.900       |
