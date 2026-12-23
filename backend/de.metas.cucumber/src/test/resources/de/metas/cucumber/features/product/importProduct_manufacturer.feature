@from:cucumber
@ghActions:run_on_executor5
Feature: Product import - the manufacturer is found by the beginning of its name
  The manufacturer of an imported product is the partner whose company name is the beginning of the row's manufacturer
  name, in any upper/lower case. If several partners match, the one with the shortest company name is taken.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-17T10:00:00+01:00[Europe/Berlin]
    And no open I_Product staging record exists
    And REST context variable 'run' is set to a unique key

  # The products, the partners and their company names are unique per run (@run@), so that no record of an earlier run matches.
  Scenario: CSV import finds the manufacturer by the beginning of its name
    Given metasfresh contains C_BPartners without locations:
      | Identifier     | CompanyName               |
      | bp_single      | Mfrtest @run@ Solo        |
      | bp_group_north | Mfrtest @run@ Group North |
      | bp_group       | Mfrtest @run@ Group       |
    And AD_ImpFormat "ManufacturerCSV" for table "I_Product" with columns:
      | ColumnName            | DataType |
      | Value                 | S        |
      | Name                  | S        |
      | ProductCategory_Value | S        |
      | X12DE355              | S        |
      | ProductManufacturer   | S        |
    And C_DataImport config "ManufacturerCSV" using AD_ImpFormat "ManufacturerCSV"
    When the following CSV with REST context variables is imported via data import config "ManufacturerCSV":
      """
      IMP_MF_@run@_01,Manufacturer @run@ lower case,Standard,PCE,mfrtest @run@ solo ltd
      IMP_MF_@run@_02,Manufacturer @run@ upper case,Standard,PCE,MFRTEST @run@ SOLO LTD
      IMP_MF_@run@_03,Manufacturer @run@ two partners,Standard,PCE,Mfrtest @run@ Group North Ltd
      IMP_MF_@run@_04,Manufacturer @run@ name inside,Standard,PCE,The Mfrtest @run@ Solo Ltd
      IMP_MF_@run@_05,Manufacturer @run@ missing,Standard,PCE,
      IMP_MF_@run@_06,Manufacturer @run@ same as 01,Standard,PCE,mfrtest @run@ solo ltd
      """
    Then load imported I_Product records by Value:
      | Identifier | Value           |
      | iProd_1    | IMP_MF_@run@_01 |
      | iProd_2    | IMP_MF_@run@_02 |
      | iProd_3    | IMP_MF_@run@_03 |
      | iProd_4    | IMP_MF_@run@_04 |
      | iProd_5    | IMP_MF_@run@_05 |
      | iProd_6    | IMP_MF_@run@_06 |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Value           | Name                            | Manufacturer_ID |
      | iProd_1              | IMP_MF_@run@_01 | Manufacturer @run@ lower case   | bp_single       |
      | iProd_2              | IMP_MF_@run@_02 | Manufacturer @run@ upper case   | bp_single       |
      | iProd_3              | IMP_MF_@run@_03 | Manufacturer @run@ two partners | bp_group        |
      | iProd_4              | IMP_MF_@run@_04 | Manufacturer @run@ name inside  | -               |
      | iProd_5              | IMP_MF_@run@_05 | Manufacturer @run@ missing      | -               |
      | iProd_6              | IMP_MF_@run@_06 | Manufacturer @run@ same as 01   | bp_single       |
