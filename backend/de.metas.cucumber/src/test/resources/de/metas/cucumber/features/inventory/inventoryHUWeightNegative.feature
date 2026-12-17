@from:cucumber
@allure.label.epic:E0370_Intralogistic_HUs
@allure.label.feature:F5003_Inventory
@ghActions:run_on_executor6
Feature: A count that takes an HU's weight below 0 is saved as AD_Issue
## F5003: Inventory

  WeightGenerateHUTrxListener logs an error when a booking takes more weight out of an HU than it has.
  The error is saved as AD_Issue (MetasfreshIssueAppender); the inventory is still completed.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-04-29T08:00:00+02:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the AD_Issue log appender is active like on the servers

    And metasfresh contains M_Warehouse:
      | M_Warehouse_ID |
      | warehouse      |
    And metasfresh contains M_Products:
      | Identifier | X12DE355 | WeightNet | WeightGross |
      | product    | PCE      | 0.600 KGM | 0.615 KGM   |
    And metasfresh contains M_AttributeSetInstance with identifier "asi":
      """
      {
        "attributeInstances": [
          { "attributeCode": "Lot-Nummer", "valueStr": "L1" }
        ]
      }
      """
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyBook | QtyCount | M_HU_ID |
      | initial        | warehouse      | 2026-04-29   | product      | 0 PCE   | 120 PCE  | hu      |

  Scenario: An HU of 60 kg counted from 120 PCE to 10 PCE: its weight would be -6 kg, AD_Issue is created and the inventory is completed
    Given M_HU_Attribute is changed
      | M_HU_ID | M_Attribute_ID.Value | ValueNumber |
      | hu      | WeightNet            | 60.000      |
    And the existing AD_Issue records are remembered

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 120 PCE | 10 PCE   | hu      | asi                       |
    And complete inventory with inventoryIdentifier 'count'

    Then exactly one AD_Issue with IssueSummary containing "falls from 60.000 to -6.000" was created since the existing AD_Issue records were remembered
    And validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | hu      | product      | 10  |

  Scenario: An HU of 72 kg counted from 120 PCE to 90 PCE: its weight stays above 0, no AD_Issue is created
    Given the existing AD_Issue records are remembered

    When metasfresh contains M_Inventories:
      | M_Inventory_ID | M_Warehouse_ID | MovementDate |
      | count          | warehouse      | 2026-04-29   |
    And metasfresh contains M_InventoriesLines:
      | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount | M_HU_ID | M_AttributeSetInstance_ID |
      | count          | product      | 120 PCE | 90 PCE   | hu      | asi                       |
    And complete inventory with inventoryIdentifier 'count'

    Then no AD_Issue with IssueSummary containing "WeightNet of M_HU_ID" was created since the existing AD_Issue records were remembered
    And validate M_HU_Storage:
      | M_HU_ID | M_Product_ID | Qty |
      | hu      | product      | 90  |
