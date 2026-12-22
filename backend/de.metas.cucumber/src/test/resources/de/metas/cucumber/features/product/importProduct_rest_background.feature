@from:cucumber
@ghActions:run_on_executor5
Feature: Data import in background - REST upload of products in batches, inventory in one pass
  The REST upload of a file can run the import in the background. A product upload with invalid rows flags the
  invalid rows, imports the valid ones in batches of Import.BatchSize rows and ends with one notification.
  The inventory import is not batched: it runs in one work package, because one document can only be created
  from all of its lines.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-17T10:00:00+01:00[Europe/Berlin]
    And no open I_Product staging record exists
    And REST context variable 'run' is set to a unique key
    And temporarily set sys config int value 3 for sys config "Import.BatchSize"

  # The values are unique per run (@run@); the comments leave that part out, e.g. IMP_RB_01 is IMP_RB_@run@_01.
  #
  # Batch derivation:
  # The upload hands the import to one work package, as for any table. There the product import validates every row
  # once and schedules the first batch (work package 1); the row with the unknown UOM fails the validation, is flagged
  # and never enters a batch. The 7 valid rows are 7 products of their own (one row per product, so no batch is extended).
  # Batch 1: IMP_RB_01, IMP_RB_02, IMP_RB_03; batch 2: IMP_RB_04, IMP_RB_05, IMP_RB_06; batch 3: IMP_RB_07 (1 row).
  # One extra work package, the last one, finds no row any more and ends the run with the notification:
  # 1 start + 3 batches + 1 = 5 work packages.
  # Notification: imported 7; failed 1 (IMP_RB_BAD); created 7, updated 0 (none of the products existed before).
  # Today (before the batches) the upload does not report the validation error of the bad row (the product import
  # counts no validation errors), so it schedules one work package (Limit 0) for all 8 rows instead.
  Scenario: T6 REST background upload with an invalid row
    Given AD_ImpFormat "RestBgProd" for table "I_Product" with columns:
      | ColumnName            | DataType |
      | Value                 | S        |
      | Name                  | S        |
      | ProductCategory_Value | S        |
      | X12DE355              | S        |
    And C_DataImport config "RestBgProd" using AD_ImpFormat "RestBgProd"
    When the following CSV is imported in background via data import config "RestBgProd":
      """
      IMP_RB_@run@_01,IMP Rest Background 01,Standard,PCE
      IMP_RB_@run@_02,IMP Rest Background 02,Standard,PCE
      IMP_RB_@run@_BAD,IMP Rest Background Bad,Standard,NOUOM
      IMP_RB_@run@_03,IMP Rest Background 03,Standard,PCE
      IMP_RB_@run@_04,IMP Rest Background 04,Standard,PCE
      IMP_RB_@run@_05,IMP Rest Background 05,Standard,PCE
      IMP_RB_@run@_06,IMP Rest Background 06,Standard,PCE
      IMP_RB_@run@_07,IMP Rest Background 07,Standard,PCE
      """
    Then the last import run used 5 import work packages
    And the last background upload inserted all lines and scheduled the import
    And load imported I_Product records by Value:
      | Identifier | Value            |
      | RB01       | IMP_RB_@run@_01  |
      | RB02       | IMP_RB_@run@_02  |
      | RB03       | IMP_RB_@run@_03  |
      | RB04       | IMP_RB_@run@_04  |
      | RB05       | IMP_RB_@run@_05  |
      | RB06       | IMP_RB_@run@_06  |
      | RB07       | IMP_RB_@run@_07  |
      | RBBAD      | IMP_RB_@run@_BAD |
    And validate I_Product:
      | Identifier | I_IsImported |
      | RB01       | Y            |
      | RB02       | Y            |
      | RB03       | Y            |
      | RB04       | Y            |
      | RB05       | Y            |
      | RB06       | Y            |
      | RB07       | Y            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains |
      | RBBAD      | Invalid UOM         |
    And exactly 1 M_Product exist with the value of I_Product "RB01"
    And exactly 1 M_Product exist with the value of I_Product "RB07"
    And exactly 0 M_Product exist with the value of I_Product "RBBAD"
    And the last import run sent exactly one notification with imported rows 7, failed rows 1, created 7, updated 0

  # The inventory import is not split into batches (the characterisation of the behaviour that stays):
  # the 4 lines are 2 documents (one per ExternalHeaderId) of 2 lines each, imported by one work package without a
  # row limit (Limit 0), although Import.BatchSize is 3.
  Scenario: T11 inventory is imported in one pass
    Given metasfresh contains M_Warehouse:
      | Identifier | Value        |
      | wh_rb      | IMP_RB_WH    |
    And metasfresh contains M_Products:
      | Identifier | Value       |
      | p_rb_inv_1 | IMP_RB_INV1 |
      | p_rb_inv_2 | IMP_RB_INV2 |
    And AD_ImpFormat "RestBgInv" for table "I_Inventory" with columns:
      | ColumnName       | DataType |
      | ExternalHeaderId | S        |
      | WarehouseValue   | S        |
      | ProductValue     | S        |
      | QtyCount         | N        |
    And C_DataImport config "RestBgInv" using AD_ImpFormat "RestBgInv"
    When the following CSV is imported in background via data import config "RestBgInv":
      """
      IMP_RB_H1,IMP_RB_WH,IMP_RB_INV1,5
      IMP_RB_H1,IMP_RB_WH,IMP_RB_INV2,6
      IMP_RB_H2,IMP_RB_WH,IMP_RB_INV1,7
      IMP_RB_H2,IMP_RB_WH,IMP_RB_INV2,8
      """
    Then the last import run used 1 import work packages
    And the last background upload inserted all lines and scheduled the import
    And the last import run's work packages have parameter Limit 0
    And the last import run created 2 M_Inventory documents
