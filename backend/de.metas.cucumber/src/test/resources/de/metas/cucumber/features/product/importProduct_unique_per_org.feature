@from:cucumber
@ghActions:run_on_executor5
Feature: Product import - uniqueness checks are evaluated per organization
  The "not unique" checks of the product import compare the staging rows of one client.
  Rows that carry the same search key but belong to different organizations are different products
  and must not be flagged; rows of the same organization still are.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2022-05-17T13:30:13+01:00[Europe/Berlin]
    And all I_Product staging records are deleted
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name         |
      | org_1                | ImportOrg 1  |
      | org_2                | ImportOrg 2  |

  Scenario: Same Value and UPC in different orgs are not flagged as not unique
    Given metasfresh contains I_Product:
      | Identifier | Value         | UPC           | AD_Org_ID.Identifier |
      | iProd_1    | ORG_UNIQ_P1   | 4012345678901 | org_1                |
      | iProd_2    | ORG_UNIQ_P1   | 4012345678901 | org_2                |
    When the ImportProduct process is invoked
    Then validate I_Product:
      | Identifier | I_ErrorMsg_NotContains |
      | iProd_1    | Value not unique       |
      | iProd_1    | UPC not unique         |
      | iProd_2    | Value not unique       |
      | iProd_2    | UPC not unique         |

  Scenario: Same Value and UPC in the same org are flagged as not unique
    Given metasfresh contains I_Product:
      | Identifier | Value         | UPC           | AD_Org_ID.Identifier |
      | iProd_1    | ORG_UNIQ_P2   | 4012345678902 | org_1                |
      | iProd_2    | ORG_UNIQ_P2   | 4012345678902 | org_1                |
    When the ImportProduct process is invoked
    Then validate I_Product:
      | Identifier | I_ErrorMsg_Contains |
      | iProd_1    | Value not unique    |
      | iProd_1    | UPC not unique      |
      | iProd_2    | Value not unique    |
      | iProd_2    | UPC not unique      |

  Scenario: Same VendorProductNo in different orgs is not flagged, in the same org it is
    Given metasfresh contains C_BPartners:
      | Identifier | Value             |
      | bp_vendor  | OrgUniqVendorBP   |
    And metasfresh contains I_Product:
      | Identifier | Value         | BPartner_Value  | AD_Org_ID.Identifier |
      | iProd_1    | ORG_UNIQ_P3   | OrgUniqVendorBP | org_1                |
      | iProd_2    | ORG_UNIQ_P3   | OrgUniqVendorBP | org_2                |
      | iProd_3    | ORG_UNIQ_P4   | OrgUniqVendorBP | org_1                |
      | iProd_4    | ORG_UNIQ_P4   | OrgUniqVendorBP | org_1                |
    When the ImportProduct process is invoked
    Then validate I_Product:
      | Identifier | I_ErrorMsg_NotContains     |
      | iProd_1    | VendorProductNo not unique |
      | iProd_2    | VendorProductNo not unique |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains        |
      | iProd_3    | VendorProductNo not unique |
      | iProd_4    | VendorProductNo not unique |

  Scenario: An existing product with the same UPC in another (non-*) org is not matched by the import
    Given metasfresh contains M_Products:
      | Identifier     | Value              | UPC           | AD_Org_ID.Identifier |
      | p_upc_otherOrg | ORG_UPC_EXISTING_2 | 4012345678905 | org_2                |
    And metasfresh contains I_Product:
      | Identifier | Value            | UPC           | AD_Org_ID.Identifier | ProductCategory_Value |
      | iProd_1    | ORG_UPC_IMPORT_1 | 4012345678905 | org_1                | Standard              |
    When the ImportProduct process is invoked
    # p_upc_otherOrg is re-pointed to the imported product, so that the next step can load the product of org_2 again:
    # it must still have its old Value, i.e. the import must not have matched and renamed it
    Then validate M_Product for I_Product:
      | I_Product_Identifier | Value            | M_Product_Identifier |
      | iProd_1              | ORG_UPC_IMPORT_1 | p_upc_otherOrg       |
    And load product by value:
      | Value              | M_Product_ID.Identifier |
      | ORG_UPC_EXISTING_2 | p_upc_otherOrg_reloaded |

  Scenario: An existing product with the same UPC in org * is still matched by the import
    Given load AD_Org:
      | Value | AD_Org_ID.Identifier |
      | 0     | org_any              |
    And metasfresh contains M_Products:
      | Identifier   | Value                 | UPC           | AD_Org_ID.Identifier |
      | p_upc_anyOrg | ORG_UPC_EXISTING_STAR | 4012345678906 | org_any              |
    # iProd_2 has no ProductCategory_Value on purpose: the import cannot create a new product from it,
    # so it only gets a product if the existing product of org * is matched
    And metasfresh contains I_Product:
      | Identifier | Value               | UPC           | AD_Org_ID.Identifier |
      | iProd_2    | ORG_UPC_IMPORT_STAR | 4012345678906 | org_1                |
    When the ImportProduct process is invoked
    Then validate M_Product for I_Product:
      | I_Product_Identifier | Value               | M_Product_Identifier |
      | iProd_2              | ORG_UPC_IMPORT_STAR | p_upc_anyOrg         |
    # restores the Value that the import has overwritten, so that the scenario can run again on the same database after a successful run
    And update M_Product:
      | M_Product_ID.Identifier | Value                 |
      | p_upc_anyOrg            | ORG_UPC_EXISTING_STAR |
