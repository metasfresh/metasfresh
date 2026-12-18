@from:cucumber
@ghActions:run_on_executor5
Feature: Product import - a UPC matches an existing product only within the row's organization
  A staging row must not be linked to a product of another organization just because both carry the same UPC.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2022-05-17T13:30:13+01:00[Europe/Berlin]
    And all I_Product staging records are deleted
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name         |
      | org_1                | ImportOrg 1  |
      | org_2                | ImportOrg 2  |
    And metasfresh contains M_Product_Category:
      | Identifier | Name           | Value          |
      | cat_upc    | IMP_Cat UPC    | IMP_CAT_UPC    |

  Scenario: A UPC of another organization's product does not match
    Given metasfresh contains M_Products:
      | Identifier | Value        | UPC           | AD_Org_ID.Identifier |
      | p_org2     | IMP_UPC_P2   | 4012345734731 | org_2                |
    And metasfresh contains I_Product:
      | Identifier | Value         | UPC           | AD_Org_ID.Identifier | ProductCategory_Value |
      | iProd_upc  | IMP_UPC_NEW1  | 4012345734731 | org_1                | IMP_CAT_UPC           |
    When the ImportProduct process is invoked
    Then validate M_Product for I_Product:
      | I_Product_Identifier | AD_Org_ID.Identifier | NotExpected_M_Product_Identifier |
      | iProd_upc            | org_1                | p_org2                           |
