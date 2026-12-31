@from:cucumber
@allure.label.epic:E0350_Warehouse_Managment
@allure.label.feature:F5010
@ghActions:run_on_executor6
Feature: A count keeps the quantity per TU and changes the number of TUs
## F5010: Inventory

  A pallet holds TUs of 10 PCE, the capacity of the packing instruction.
  After a count with a difference, the TUs still hold 10 PCE, plus at most one TU with the rest.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-04-29T08:00:00+02:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION

    # UseInASI: the inventory line then also has the weights, like on a real system, so the count must not move them a second time.
    # M_HU_PI_Attribute_StepDef's @After hook restores the original values.
    And update M_HU_PI_Attribute UseInASI:
      | M_HU_PI_Version_ID | M_Attribute.Value | UseInASI |
      | 100                | WeightNet         | Y        |
      | 100                | WeightTare        | Y        |
      | 100                | WeightGross       | Y        |

    # a seeded warehouse: the packing material of the HUs needs a warehouse in the empties network
    And load M_Warehouse:
      | M_Warehouse_ID | Value        |
      | warehouse      | StdWarehouse |
    And metasfresh contains M_Products:
      | Identifier | X12DE355 | WeightNet  | WeightGross | REST.Context.Value |
      | product    | PCE      | 0.600 KGM  | 0.615 KGM   | productValue       |
      | box        | PCE      | 0.500 KGM  |             |                    |
      | pallet     | PCE      | 20.000 KGM |             |                    |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID |
      | boxMaterial             | box          |
      | palletMaterial          | pallet       |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | LU         |
      | TU         |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | LU_version         | LU         | LU          | Y         |
      | TU_version         | TU         | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID | M_HU_PI_Version_ID | ItemType | Qty | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | LU_HU_Item      | LU_version         | HU       | 40  | TU                |                         |
      | LU_PM_Item      | LU_version         | PM       | 1   |                   | palletMaterial          |
      | TU_PI_Item      | TU_version         | MI       | 0   |                   |                         |
      | TU_PM_Item      | TU_version         | PM       | 1   |                   | boxMaterial             |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty    |
      | TUx10                   | TU_PI_Item      | product      | 10 PCE |

    And metasfresh contains M_AttributeSetInstance with identifier "asiLotAndBestBefore":
      """
      {
        "attributeInstances": [
          { "attributeCode": "Lot-Nummer", "valueStr": "L1" },
          { "attributeCode": "HU_BestBeforeDate", "valueDate": "2027-06-30" }
        ]
      }
      """

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: A pallet of 40 TUs of 10 PCE, counted 255 PCE, holds 25 TUs of 10 PCE and one TU of 5 PCE
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      | asiLotAndBestBefore       |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 400 PCE | 40     | Y           |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | Value |
      | lu,tuGroup | Lot-Nummer           | L1    |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | ValueDate  |
      | lu,tuGroup | HU_BestBeforeDate    | 2027-06-30 |
    # tare: 400 x 0.015 kg packaging per PCE + 40 boxes x 0.5 kg + 1 pallet x 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 240.000     |
      | lu      | WeightTare           | 46.000      |
      | lu      | WeightGross          | 286.000     |

    When metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | count          | warehouse      | 2026-04-29   | product      | 400 PCE | 255 PCE  | lu      |

    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | lu      | product      | 255 |
    And validate M_HUs:
      | M_HU_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | tuGroup | product      | 250 PCE | 25     | Y           |
    # the newest HU on the pallet is the TU with the rest
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty   | QtyTUs | IsAggregate |
      | lu          | restTU  | TU         | product      | 5 PCE | 1      | N           |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | Value |
      | lu,restTU  | Lot-Nummer           | L1    |
    And M_HU_Attribute is validated
      | M_HU_ID   | M_Attribute_ID.Value | ValueDate  |
      | lu,restTU | HU_BestBeforeDate    | 2027-06-30 |
    # tare: 255 x 0.015 kg + 26 boxes x 0.5 kg + 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 153.000     |
      | lu      | WeightTare           | 36.825      |
      | lu      | WeightGross          | 189.825     |

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: A pallet of 40 TUs of 10 PCE, counted 250 PCE, holds one group of 25 TUs
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      | asiLotAndBestBefore       |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 400 PCE | 40     | Y           |

    When metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | count          | warehouse      | 2026-04-29   | product      | 400 PCE | 250 PCE  | lu      |

    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | lu      | product      | 250 |
    # the group holds the whole quantity of the pallet, and it is also the newest HU on the pallet
    And validate M_HUs:
      | M_HU_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | tuGroup | product      | 250 PCE | 25     | Y           |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 250 PCE | 25     | Y           |
    # tare: 250 x 0.015 kg + 25 boxes x 0.5 kg + 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 150.000     |
      | lu      | WeightTare           | 36.250      |
      | lu      | WeightGross          | 186.250     |

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: A pallet of 8 TUs of 10 PCE, counted 400 PCE, holds one group of 40 TUs
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 80 PCE   | TUx10                   | LU            | lu      | asiLotAndBestBefore       |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 80 PCE  | 8      | Y           |

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | count          | product      | 80 PCE  | 400 PCE  | lu      |
    And the inventory identified by count is completed

    Then validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | lu      | product      | 400 |
    # the group holds the whole quantity of the pallet, and it is also the newest HU on the pallet
    And validate M_HUs:
      | M_HU_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | tuGroup | product      | 400 PCE | 40     | Y           |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 400 PCE | 40     | Y           |
    # tare: 400 x 0.015 kg + 40 boxes x 0.5 kg + 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 240.000     |
      | lu      | WeightTare           | 46.000      |
      | lu      | WeightGross          | 286.000     |

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: A pallet of 40 TUs of 10 PCE, counted 250 PCE via the REST endpoint, holds one group of 25 TUs
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      | asiLotAndBestBefore       |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 400 PCE | 40     | Y           |
    And generate QR Codes for HUs
      | M_HU_ID | REST.Context |
      | lu      | palletQRCode |

    When a 'POST' request with the below payload is sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfills with '200' status code
      """
      {
        "huQRCode": @palletQRCode/asJsonString@,
        "qty": { "qty": 250, "uomCode":"PCE" }
      }
      """

    Then the M_InventoryLines for the M_HU identified by lu other than those of the inventory identified by initial are:
      | DocStatus | QtyBook | QtyCount |
      | CO        | 400     | 250      |
    And validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | lu      | product      | 250 |
    # the group holds the whole quantity of the pallet, and it is also the newest HU on the pallet
    And validate M_HUs:
      | M_HU_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | tuGroup | product      | 250 PCE | 25     | Y           |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 250 PCE | 25     | Y           |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | Value |
      | lu,tuGroup | Lot-Nummer           | L1    |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | ValueDate  |
      | lu,tuGroup | HU_BestBeforeDate    | 2027-06-30 |
    # tare: 250 x 0.015 kg + 25 boxes x 0.5 kg + 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 150.000     |
      | lu      | WeightTare           | 36.250      |
      | lu      | WeightGross          | 186.250     |

# ##############################################################################################################################
# ##############################################################################################################################
# ##############################################################################################################################

  Scenario: A pallet of 40 TUs of 10 PCE, counted 250 PCE via inventory import, holds one group of 25 TUs
    Given metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_PI_Item_Product_ID | M_LU_HU_PI_ID | M_HU_ID | M_AttributeSetInstance_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 400 PCE  | TUx10                   | LU            | lu      | asiLotAndBestBefore       |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 400 PCE | 40     | Y           |
    # HUAggregationType M (Multiple HUs): the import counts the HUs which are on the locator, instead of creating a new one
    And AD_ImpFormat "countFormat" for table "I_Inventory" with columns:
      | ColumnName        | DataType | OPT.DataFormat |
      | WarehouseValue    | S        |                |
      | LocatorValue      | S        |                |
      | InventoryDate     | D        | yyyy-MM-dd     |
      | ProductValue      | S        |                |
      | QtyCount          | N        |                |
      | HUAggregationType | S        |                |
      | Lot               | S        |                |
      | HU_BestBeforeDate | D        | yyyy-MM-dd     |
    And C_DataImport config "countImport" using AD_ImpFormat "countFormat"

    When the following CSV with REST context variables is imported via data import config "countImport":
      """
      StdWarehouse,Hauptlager,2026-04-29,@productValue@,250,M,L1,2027-06-30
      """
    # the import leaves the inventory in draft, then the user completes it
    And the M_Inventory for the M_HU identified by lu other than the inventory identified by initial is identified by count
    And the M_InventoryLine_HUs of the inventory identified by count are:
      | M_Product_ID | M_HU_ID | QtyBook | QtyCount |
      | product      | lu      | 400     | 250      |
    And the inventory identified by count is completed

    Then the M_InventoryLines for the M_HU identified by lu other than those of the inventory identified by initial are:
      | DocStatus | QtyBook | QtyCount |
      | CO        | 400     | 250      |
    And validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | lu      | product      | 250 |
    # the group holds the whole quantity of the pallet, and it is also the newest HU on the pallet
    And validate M_HUs:
      | M_HU_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | tuGroup | product      | 250 PCE | 25     | Y           |
    And validate M_HUs:
      | M_HU_Parent | M_HU_ID | M_HU_PI_ID | M_Product_ID | Qty     | QtyTUs | IsAggregate |
      | lu          | tuGroup | TU         | product      | 250 PCE | 25     | Y           |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | Value |
      | lu,tuGroup | Lot-Nummer           | L1    |
    And M_HU_Attribute is validated
      | M_HU_ID    | M_Attribute_ID.Value | ValueDate  |
      | lu,tuGroup | HU_BestBeforeDate    | 2027-06-30 |
    # tare: 250 x 0.015 kg + 25 boxes x 0.5 kg + 20 kg
    And M_HU_Attribute is validated
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | lu      | WeightNet            | 150.000     |
      | lu      | WeightTare           | 36.250      |
      | lu      | WeightGross          | 186.250     |
