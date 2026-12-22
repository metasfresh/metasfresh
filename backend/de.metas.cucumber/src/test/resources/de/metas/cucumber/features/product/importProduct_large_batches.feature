@from:cucumber
@ghActions:run_on_executor5
Feature: Product import - one start imports any number of rows in background batches
  A single start of the product import imports every active open row of the client, in background batches of
  Import.BatchSize rows (extended to the end of the last product of a batch), one after the other, and ends with
  one notification. Inactive rows are never touched.

  The data of the scenarios has the shape of a real large import: several organisations, one search key in two of
  them, one product with several rows (one per price list version, i.e. per country) that straddles a batch end,
  existing products (of one organisation and of all organisations) that rows update, more failing rows than the
  batch size, rows without a category value and inactive rows.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-17T10:00:00+01:00[Europe/Berlin]
    And no open I_Product staging record exists
    And REST context variable 'run' is set to a unique key
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name        |
      | org_1                | ImportOrg 1 |
      | org_2                | ImportOrg 2 |
      | org_3                | ImportOrg 3 |
    And load AD_Org:
      | AD_Org_ID.Identifier | Value |
      | org_0                | 0     |
    And temporarily set sys config int value 3 for sys config "Import.BatchSize"
    And the product category "cat_default" is the only default product category of the client
    And metasfresh contains M_Product_Category:
      | Identifier   | Name             | Value            |
      | cat_existing | IMP_Cat Existing | IMP_CAT_EXISTING |

  # Every value that an import creates or looks up is unique per run (@run@, @Date@), so that a scenario finds no record of an earlier run.
  # The comments leave these parts out, e.g. IMP_T2_01 is IMP_T2_@run@_01 and IMP_B1_T1 is IMP_B1_T1_@run@. The order of the rows of
  # a scenario does not depend on them.
  #
  # Batch derivation, shared by T1 (the other scenarios state their own):
  # The start validates every active open row once; rows that fail validation are flagged and never enter a batch.
  # Batch rows are taken in the key order AD_Org_ID, Value, I_Product_ID (the orgs are created in the order org_1,
  # org_2, org_3, so their IDs ascend; the order of the values is the same under a byte order and under the
  # collation of the database).
  # A batch holds Import.BatchSize = 3 rows, extended to the end of its last product's rows (accepted AC1 deviation).
  # One extra work package, the last one, finds no row any more and ends the run with the notification.
  Scenario: T1 reference case
    Given metasfresh contains M_Products:
      | Identifier | Value               | AD_Org_ID.Identifier | M_Product_Category_ID.Identifier |
      | p_exist_o1 | IMP_EXIST_O1_@Date@ | org_1                | cat_existing                     |
      | p_exist_o0 | IMP_EXIST_O0_@Date@ | org_0                |                                  |
    And metasfresh contains M_Products:
      | Identifier | Value             | UPC           | AD_Org_ID.Identifier |
      | p_upc_o2   | IMP_UPC_O2_@Date@ | 4012345734732 | org_2                |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | ps_t1      |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID.Identifier | OPT.C_Country.CountryCode | C_Currency.ISO_Code | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_t1_de   | ps_t1                         | DE                        | EUR                 | true  | false         | 2              |
      | pl_t1_at   | ps_t1                         | AT                        | EUR                 | true  | false         | 2              |
      | pl_t1_ch   | ps_t1                         | CH                        | CHF                 | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID.Identifier | M_PriceList_Version_Name | ValidFrom  |
      | plv_t1_de  | pl_t1_de                  | IMP_T1_PLV_DE_@run@      | 2026-01-01 |
      | plv_t1_at  | pl_t1_at                  | IMP_T1_PLV_AT_@run@      | 2026-01-01 |
      | plv_t1_ch  | pl_t1_ch                  | IMP_T1_PLV_CH_@run@      | 2026-01-01 |
    And metasfresh contains I_Product:
      | Identifier | Value            | M_Product_Identifier | Name          | AD_Org_ID.Identifier | M_PriceList_Version_Name | PriceStd | UPC           | X12DE355 | IsActive |
      | A1         |                  | p_exist_o1           | IMP_T1_A1_NEW | org_1                |                          |          |               |          |          |
      | K92        | IMP_K92_T1_@run@ |                      |               | org_1                |                          |          |               |          |          |
      | G1a        | IMP_G1_T1_@run@  |                      |               | org_1                | IMP_T1_PLV_DE_@run@      | 10       |               |          |          |
      | G1b        | IMP_G1_T1_@run@  |                      |               | org_1                | IMP_T1_PLV_AT_@run@      | 11       |               |          |          |
      | G1c        | IMP_G1_T1_@run@  |                      |               | org_1                | IMP_T1_PLV_CH_@run@      | 12       |               |          |          |
      | V0         |                  | p_exist_o0           | IMP_T1_V0_NEW | org_1                |                          |          |               |          |          |
      | U1         | IMP_U1_T1_@run@  |                      |               | org_1                |                          |          | 4012345734732 |          |          |
      | F1         | IMP_F1_T1_@run@  |                      |               | org_1                |                          |          |               | NOUOM    |          |
      | F2         | IMP_F2_T1_@run@  |                      |               | org_1                |                          |          |               | NOUOM    |          |
      | F3         | IMP_F3_T1_@run@  |                      |               | org_1                |                          |          |               | NOUOM    |          |
      | F4         | IMP_F4_T1_@run@  |                      |               | org_1                |                          |          |               | NOUOM    |          |
      | I1         | IMP_I1_T1_@run@  |                      |               | org_1                |                          |          |               |          | N        |
      | I2         | IMP_I2_T1_@run@  |                      |               | org_1                |                          |          |               |          | N        |
      | K92b       | IMP_K92_T1_@run@ |                      |               | org_2                |                          |          |               |          |          |
      | B1         | IMP_B1_T1_@run@  |                      |               | org_2                |                          |          |               |          |          |
      | B2         | IMP_B2_T1_@run@  |                      |               | org_2                |                          |          |               |          |          |
      | C1         | IMP_C1_T1_@run@  |                      |               | org_3                |                          |          |               |          |          |
    # Sorted open rows after the validation (F1-F4 are flagged, I1/I2 are inactive, so neither enters a batch):
    #   org_1: V0 (IMP_EXIST_O0), A1 (IMP_EXIST_O1), G1a, G1b, G1c (IMP_G1_T1, by I_Product_ID),
    #          K92 (IMP_K92_T1), U1 (IMP_U1_T1)
    #   org_2: B1 (IMP_B1_T1), B2 (IMP_B2_T1), K92b (IMP_K92_T1)
    #   org_3: C1 (IMP_C1_T1)
    # Batch 1: the first 3 rows are V0, A1, G1a; the cut falls inside the G1 group, so the batch extends to the
    #          product boundary: V0, A1, G1a, G1b, G1c (5 rows).
    # Batch 2: K92, U1, B1 (3 rows; B1 is the only row of its product).
    # Batch 3: B2, K92b, C1 (3 rows) - 5 + 3 + 3 = 11 rows, all of them.
    # Final work package: finds no row any more. 3 batches + 1 = 4 work packages.
    # Notification: imported 11 (V0, A1, G1a-G1c, K92, U1, B1, B2, K92b, C1); failed 4 (F1-F4).
    #   created 7: G1 (its 3 rows are one product, counted once), K92, U1, B1, B2, K92b, C1.
    #   updated 2: A1 (p_exist_o1 in org_1) and V0 (p_exist_o0 of org 0, found through AD_Org_ID IN (0, org of the row)).
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | A1         | Y            |
      | K92        | Y            |
      | G1a        | Y            |
      | G1b        | Y            |
      | G1c        | Y            |
      | V0         | Y            |
      | U1         | Y            |
      | K92b       | Y            |
      | B1         | Y            |
      | B2         | Y            |
      | C1         | Y            |
      | I1         | N            |
      | I2         | N            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains |
      | F1         | Invalid UOM         |
      | F2         | Invalid UOM         |
      | F3         | Invalid UOM         |
      | F4         | Invalid UOM         |
    And exactly 0 M_Product exist with the value of I_Product "I1"
    And exactly 0 M_Product exist with the value of I_Product "I2"
    And validate M_Product for I_Product:
      | I_Product_Identifier | M_Product_Identifier | AD_Org_ID.Identifier |
      | K92                  | p_k92                | org_1                |
      | G1a                  | p_g1                 | org_1                |
    And validate M_Product for I_Product:
      | I_Product_Identifier | NotExpected_M_Product_Identifier | AD_Org_ID.Identifier |
      | K92b                 | p_k92                            | org_2                |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Expected_M_Product_Identifier |
      | G1b                  | p_g1                          |
      | G1c                  | p_g1                          |
    And the M_ProductPrices of M_PriceList_Version plv_t1_de are:
      | M_Product_ID.Identifier | PriceStd |
      | p_g1                    | 10       |
    And the M_ProductPrices of M_PriceList_Version plv_t1_at are:
      | M_Product_ID.Identifier | PriceStd |
      | p_g1                    | 11       |
    And the M_ProductPrices of M_PriceList_Version plv_t1_ch are:
      | M_Product_ID.Identifier | PriceStd |
      | p_g1                    | 12       |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Expected_M_Product_Identifier | Name          | M_Product_Category_ID.Identifier |
      | A1                   | p_exist_o1                    | IMP_T1_A1_NEW | cat_existing                     |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Expected_M_Product_Identifier | Name          |
      | V0                   | p_exist_o0                    | IMP_T1_V0_NEW |
    And validate M_Product for I_Product:
      | I_Product_Identifier | AD_Org_ID.Identifier | NotExpected_M_Product_Identifier |
      | U1                   | org_1                | p_upc_o2                         |
    And validate M_Product for I_Product:
      | I_Product_Identifier | M_Product_Category_ID.Identifier |
      | B1                   | cat_default                      |
      | C1                   | cat_default                      |
    And the last import run sent exactly one notification with imported rows 11, failed rows 4, created 7, updated 2

  # Batch derivation: active open rows are D (active) and A1 -> 2 rows, one batch of at most 3 rows, plus the final
  # work package = 2 work packages. The three inactive rows are never selected, validated or rewritten.
  # Notification: imported 2 (D, A1), failed 0, created 2, updated 0 (both products are new in the new org).
  Scenario: T13 inactive rows untouched
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier | IsActive |
      | T13_I1     | IMP_T13_@run@_I1 | org_1                | N        |
      | T13_I2     | IMP_T13_@run@_I2 | org_1                | N        |
      | T13_Dinact | IMP_T13_@run@_D  | org_1                | N        |
      | T13_D      | IMP_T13_@run@_D  | org_1                | Y        |
      | T13_A1     | IMP_T13_@run@_A1 | org_1                | Y        |
    And update I_Product:
      | Identifier | I_IsImported | I_ErrorMsg        |
      | T13_I2     | E            | ERR=earlier run,  |
    And the state of I_Product rows is remembered:
      | Identifier |
      | T13_I1     |
      | T13_I2     |
      | T13_Dinact |
    When the ImportProduct process is invoked
    Then the last import run used 2 import work packages
    And validate I_Product:
      | Identifier | Unchanged |
      | T13_I1     | true      |
      | T13_I2     | true      |
      | T13_Dinact | true      |
    And validate I_Product:
      | Identifier | I_IsImported | I_ErrorMsg_NotContains |
      | T13_D      | Y            | Value not unique       |
      | T13_A1     | Y            |                        |
    And the last import run sent exactly one notification with imported rows 2, failed rows 0, created 2, updated 0

  # Batch derivation: the rows that are validated are V_act, W_act, A3 (the three inactive twins are not). W_act is
  # flagged at the start (its inactive twin W_inact already carries the business partner, so both have the same
  # business partner and vendor product number); V_act is not (V_inact was never validated, so it has no business
  # partner); A3 is not (B3 was never validated, so no UPC was copied into it). Open rows after the validation:
  # V_act, A3 in org_1 -> 1 batch of 2 rows, plus the final work package = 2 work packages.
  # Notification: imported 2 (V_act, A3), failed 1 (W_act), created 1 (V_act: new product), updated 1 (A3: p_t12c).
  Scenario: T12c derived duplicates
    Given metasfresh contains C_BPartners:
      | Identifier | Value              | REST.Context.Value |
      | bp_t12c    | IMP_T12C_BP_@Date@ | t12c_bp_value      |
    And metasfresh contains M_Products:
      | Identifier | Value             | UPC           | AD_Org_ID.Identifier |
      | p_t12c     | IMP_T12C_P_@Date@ | 4012345734733 | org_1                |
    And metasfresh contains I_Product:
      | Identifier | Value            | M_Product_Identifier | AD_Org_ID.Identifier | BPartner_Value  | VendorProductNo | IsActive |
      | V_act      | IMP_T12C_@run@_V |                      | org_1                | @t12c_bp_value@ | VPN-T12C        | Y        |
      | V_inact    | IMP_T12C_@run@_V |                      | org_1                | @t12c_bp_value@ | VPN-T12C        | N        |
      | W_act      | IMP_T12C_@run@_W |                      | org_1                | @t12c_bp_value@ | VPN-T12C-W      | Y        |
      | W_inact    | IMP_T12C_@run@_W |                      | org_1                | @t12c_bp_value@ | VPN-T12C-W      | N        |
      | A3         |                  | p_t12c               | org_1                |                 |                 | Y        |
      | B3         |                  | p_t12c               | org_1                |                 |                 | N        |
    And update I_Product:
      | Identifier | C_BPartner_ID.Identifier |
      | W_inact    | bp_t12c                  |
    And the state of I_Product rows is remembered:
      | Identifier |
      | V_inact    |
      | W_inact    |
      | B3         |
    When the ImportProduct process is invoked
    Then the last import run used 2 import work packages
    And validate I_Product:
      | Identifier | Unchanged |
      | V_inact    | true      |
      | W_inact    | true      |
      | B3         | true      |
    And validate I_Product:
      | Identifier | I_IsImported |
      | V_act      | Y            |
      | A3         | Y            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains        | I_ErrorMsg_NotContains |
      | W_act      | VendorProductNo not unique | Value not unique       |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Expected_M_Product_Identifier |
      | A3                   | p_t12c                        |
    And the last import run sent exactly one notification with imported rows 2, failed rows 1, created 1, updated 1

  # Batch derivation (batch size 3). Rows: 8 valid ones IMP_T2_01..IMP_T2_08 and 4 that fail the validation at the
  # start (NOUOM): IMP_T2_01F, _03F, _05F, _07F. The 4 are flagged and never enter a batch. The values are chosen so
  # that each failing row sorts between two valid ones (01 < 01F < 02), i.e. they are interleaved with them.
  # Run 1, open rows in the order of Value: 01, 02, 03, 04, 05, 06, 07, 08 (one row per product, so no extension)
  #   Batch 1: 01, 02, 03 - 02 fails the import (test double)
  #   Batch 2: 04, 05, 06
  #   Batch 3: 07, 08     - 07 fails the import (test double); 02 and 07 are in different batches
  #   Final work package: no row any more. 3 batches + 1 = 4 work packages.
  #   Notification: imported 6 (01, 03, 04, 05, 06, 08), failed 6 (4 validation + 02 + 07), created 6, updated 0.
  # Run 2 (a second start; the test double is removed, the 4 rows get a valid UOM): the rows that are not imported
  #   are 01F, 02, 03F, 05F, 07, 07F (4 repaired + the 2 that failed the import). Order of Value:
  #   01F (< 02), 02, 03F, 05F, 07, 07F (07 is a prefix of 07F).
  #   Batch 1: 01F, 02, 03F; batch 2: 05F, 07, 07F; final work package: 2 batches + 1 = 3 work packages.
  #   Notification: imported 6, failed 0, created 6, updated 0 (none of the 6 existed after run 1).
  Scenario: T2 failed rows
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier | X12DE355 |
      | R01        | IMP_T2_@run@_01  | org_1                |          |
      | R01F       | IMP_T2_@run@_01F | org_1                | NOUOM    |
      | R02        | IMP_T2_@run@_02  | org_1                |          |
      | R03        | IMP_T2_@run@_03  | org_1                |          |
      | R03F       | IMP_T2_@run@_03F | org_1                | NOUOM    |
      | R04        | IMP_T2_@run@_04  | org_1                |          |
      | R05        | IMP_T2_@run@_05  | org_1                |          |
      | R05F       | IMP_T2_@run@_05F | org_1                | NOUOM    |
      | R06        | IMP_T2_@run@_06  | org_1                |          |
      | R07        | IMP_T2_@run@_07  | org_1                |          |
      | R07F       | IMP_T2_@run@_07F | org_1                | NOUOM    |
      | R08        | IMP_T2_@run@_08  | org_1                |          |
    And the product import fails importing the rows with values:
      | Value           |
      | IMP_T2_@run@_02 |
      | IMP_T2_@run@_07 |
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R01        | Y            |
      | R03        | Y            |
      | R04        | Y            |
      | R05        | Y            |
      | R06        | Y            |
      | R08        | Y            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains |
      | R01F       | Invalid UOM         |
      | R03F       | Invalid UOM         |
      | R05F       | Invalid UOM         |
      | R07F       | Invalid UOM         |
      | R02        | Simulated import    |
      | R07        | Simulated import    |
    And exactly 1 M_Product exist with the value of I_Product "R01"
    And exactly 1 M_Product exist with the value of I_Product "R03"
    And exactly 1 M_Product exist with the value of I_Product "R04"
    And exactly 1 M_Product exist with the value of I_Product "R05"
    And exactly 1 M_Product exist with the value of I_Product "R06"
    And exactly 1 M_Product exist with the value of I_Product "R08"
    And exactly 0 M_Product exist with the value of I_Product "R02"
    And exactly 0 M_Product exist with the value of I_Product "R07"
    And the last import run sent exactly one notification with imported rows 6, failed rows 6, created 6, updated 0
    # Each error segment of an import is prefixed with "ERR=": none of the 6 imported rows carries one.
    And validate I_Product:
      | Identifier | I_ErrorMsg_NotContains |
      | R01        | ERR=                   |
      | R03        | ERR=                   |
      | R04        | ERR=                   |
      | R05        | ERR=                   |
      | R06        | ERR=                   |
      | R08        | ERR=                   |
    And validate M_Product for I_Product:
      | I_Product_Identifier | M_Product_Identifier |
      | R01                  | p_t2_01              |
      | R03                  | p_t2_03              |
      | R04                  | p_t2_04              |
      | R05                  | p_t2_05              |
      | R06                  | p_t2_06              |
      | R08                  | p_t2_08              |
    And the state of I_Product rows is remembered:
      | Identifier |
      | R01        |
      | R03        |
      | R04        |
      | R05        |
      | R06        |
      | R08        |
    And the import run marks are reset
    And the product import test double is removed
    And update I_Product:
      | Identifier | X12DE355 |
      | R01F       | PCE      |
      | R03F       | PCE      |
      | R05F       | PCE      |
      | R07F       | PCE      |
    When the ImportProduct process is invoked
    Then the last import run used 3 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R01        | Y            |
      | R01F       | Y            |
      | R02        | Y            |
      | R03        | Y            |
      | R03F       | Y            |
      | R04        | Y            |
      | R05        | Y            |
      | R05F       | Y            |
      | R06        | Y            |
      | R07        | Y            |
      | R07F       | Y            |
      | R08        | Y            |
    And validate I_Product:
      | Identifier | Unchanged |
      | R01        | true      |
      | R03        | true      |
      | R04        | true      |
      | R05        | true      |
      | R06        | true      |
      | R08        | true      |
    And validate M_Product for I_Product:
      | I_Product_Identifier | Expected_M_Product_Identifier |
      | R01                  | p_t2_01                       |
      | R03                  | p_t2_03                       |
      | R04                  | p_t2_04                       |
      | R05                  | p_t2_05                       |
      | R06                  | p_t2_06                       |
      | R08                  | p_t2_08                       |
    And exactly 1 M_Product exist with the value of I_Product "R01"
    And exactly 1 M_Product exist with the value of I_Product "R02"
    And exactly 1 M_Product exist with the value of I_Product "R07"
    And the last import run sent exactly one notification with imported rows 6, failed rows 0, created 6, updated 0

  # Batch derivation (batch size 3): 7 active open rows IMP_T5_1..IMP_T5_7 in org_1, one row per product (no
  # extension): batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; batch 3 = 7; final work package. 3 batches + 1 = 4 work packages.
  # The rows carry a PriceStd but no price list version name, so the price list version comes from the process
  # parameter M_PriceList_Version_ID, which every batch has to apply: all 7 products get a price in that version.
  # Notification: imported 7, failed 0, created 7, updated 0.
  Scenario: T5 price list version
    Given metasfresh contains M_PricingSystems
      | Identifier |
      | ps_t5      |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID.Identifier | OPT.C_Country.CountryCode | C_Currency.ISO_Code | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_t5      | ps_t5                         | DE                        | EUR                 | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID.Identifier | M_PriceList_Version_Name | ValidFrom  |
      | plv_t5     | pl_t5                     | IMP_T5_PLV_@run@         | 2026-01-01 |
    And metasfresh contains I_Product:
      | Identifier | Value          | AD_Org_ID.Identifier | PriceStd |
      | P1         | IMP_T5_@run@_1 | org_1                | 11       |
      | P2         | IMP_T5_@run@_2 | org_1                | 12       |
      | P3         | IMP_T5_@run@_3 | org_1                | 13       |
      | P4         | IMP_T5_@run@_4 | org_1                | 14       |
      | P5         | IMP_T5_@run@_5 | org_1                | 15       |
      | P6         | IMP_T5_@run@_6 | org_1                | 16       |
      | P7         | IMP_T5_@run@_7 | org_1                | 17       |
    When the ImportProduct process is invoked with parameters:
      | Name                               | Value  |
      | M_PriceList_Version_ID.Identifier  | plv_t5 |
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | P1         | Y            |
      | P2         | Y            |
      | P3         | Y            |
      | P4         | Y            |
      | P5         | Y            |
      | P6         | Y            |
      | P7         | Y            |
    And validate M_Product for I_Product:
      | I_Product_Identifier | M_Product_Identifier |
      | P1                   | p_t5_1               |
      | P2                   | p_t5_2               |
      | P3                   | p_t5_3               |
      | P4                   | p_t5_4               |
      | P5                   | p_t5_5               |
      | P6                   | p_t5_6               |
      | P7                   | p_t5_7               |
    And the M_ProductPrices of M_PriceList_Version plv_t5 are:
      | M_Product_ID.Identifier | PriceStd |
      | p_t5_1                  | 11       |
      | p_t5_2                  | 12       |
      | p_t5_3                  | 13       |
      | p_t5_4                  | 14       |
      | p_t5_5                  | 15       |
      | p_t5_6                  | 16       |
      | p_t5_7                  | 17       |
    And the last import run sent exactly one notification with imported rows 7, failed rows 0, created 7, updated 0

  # T10 batch derivation (batch size 3): 9 valid active open rows IMP_T10_1..9 in org_1, one row per product (no
  # extension) and none failing the validation: batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; batch 3 = 7, 8, 9; final
  # work package. 3 batches + 1 = 4 work packages when every batch runs.
  # Batch 2 fails as a whole (test double), so its 3 rows are flagged with the error and the run goes on with batch 3.
  # Notification: imported 6 (batches 1 and 3), failed 3 (batch 2), created 6, updated 0.
  Scenario: T10 failing batch
    Given metasfresh contains I_Product:
      | Identifier | Value           | AD_Org_ID.Identifier |
      | R1         | IMP_T10_@run@_1 | org_1                |
      | R2         | IMP_T10_@run@_2 | org_1                |
      | R3         | IMP_T10_@run@_3 | org_1                |
      | R4         | IMP_T10_@run@_4 | org_1                |
      | R5         | IMP_T10_@run@_5 | org_1                |
      | R6         | IMP_T10_@run@_6 | org_1                |
      | R7         | IMP_T10_@run@_7 | org_1                |
      | R8         | IMP_T10_@run@_8 | org_1                |
      | R9         | IMP_T10_@run@_9 | org_1                |
    And the product import fails the whole batch number 2
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
      | R7         | Y            |
      | R8         | Y            |
      | R9         | Y            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains                 |
      | R4         | Simulated database error in batch 2 |
      | R5         | Simulated database error in batch 2 |
      | R6         | Simulated database error in batch 2 |
    And exactly 1 M_Product exist with the value of I_Product "R1"
    And exactly 1 M_Product exist with the value of I_Product "R2"
    And exactly 1 M_Product exist with the value of I_Product "R3"
    And exactly 1 M_Product exist with the value of I_Product "R7"
    And exactly 1 M_Product exist with the value of I_Product "R8"
    And exactly 1 M_Product exist with the value of I_Product "R9"
    And exactly 0 M_Product exist with the value of I_Product "R4"
    And exactly 0 M_Product exist with the value of I_Product "R5"
    And exactly 0 M_Product exist with the value of I_Product "R6"
    And the last import run sent exactly one notification with imported rows 6, failed rows 3, created 6, updated 0

  # T10b: Residual case, accepted: when the selection of a batch fails on every attempt, the run stops. The test pins
  # the delivered behaviour. Batch selection of batch 2 fails on 4 attempts (1 + 3 retries), so
  # only batch 1 and the work package that fails selecting batch 2 exist = 2 work packages.
  # Run 1: batch 1 (rows 1-3) is imported, the other 6 rows stay open (I_IsImported N); the run ends with one stop
  # notification: imported rows 3, open rows 6 (4-9), error "Simulated selection error in batch 2".
  # Run 2 (a second start; the test double is removed): the 6 open rows are imported in batches 4-6 and 7-9 plus the
  # final work package. Notification: imported 6, failed 0, created 6, updated 0 (none of the 6 existed after run 1).
  Scenario: T10b failing batch selection
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier |
      | R1         | IMP_T10B_@run@_1 | org_1                |
      | R2         | IMP_T10B_@run@_2 | org_1                |
      | R3         | IMP_T10B_@run@_3 | org_1                |
      | R4         | IMP_T10B_@run@_4 | org_1                |
      | R5         | IMP_T10B_@run@_5 | org_1                |
      | R6         | IMP_T10B_@run@_6 | org_1                |
      | R7         | IMP_T10B_@run@_7 | org_1                |
      | R8         | IMP_T10B_@run@_8 | org_1                |
      | R9         | IMP_T10B_@run@_9 | org_1                |
    And the product import fails selecting batch number 2 on every attempt
    When the ImportProduct process is invoked
    Then the last import run used 2 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
    And validate I_Product:
      | Identifier | I_IsImported |
      | R4         | N            |
      | R5         | N            |
      | R6         | N            |
      | R7         | N            |
      | R8         | N            |
      | R9         | N            |
    And exactly 0 M_Product exist with the value of I_Product "R4"
    And exactly 0 M_Product exist with the value of I_Product "R5"
    And exactly 0 M_Product exist with the value of I_Product "R6"
    And exactly 0 M_Product exist with the value of I_Product "R7"
    And exactly 0 M_Product exist with the value of I_Product "R8"
    And exactly 0 M_Product exist with the value of I_Product "R9"
    And the last import run sent exactly one stop notification with imported rows 3, open rows 6 and error containing "Simulated selection error in batch 2"
    And the import run marks are reset
    And the product import test double is removed
    When the ImportProduct process is invoked
    Then the last import run used 3 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
      | R4         | Y            |
      | R5         | Y            |
      | R6         | Y            |
      | R7         | Y            |
      | R8         | Y            |
      | R9         | Y            |
    And the last import run sent exactly one notification with imported rows 6, failed rows 0, created 6, updated 0

  # T10c batch derivation (batch size 3): 9 valid active open rows IMP_T10C_1..9 in org_1, one row per product (no
  # extension) and none failing the validation: batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; batch 3 = 7, 8, 9; final
  # work package. 3 batches + 1 = 4 work packages when every batch runs.
  # The selection of batch 2 fails once; the bounded retry (AC2b) selects it again, so all 4 work packages run and
  # no stop notification is sent (asserted by the finished-notification step).
  # Notification: imported 9, failed 0, created 9, updated 0.
  Scenario: T10c batch selection retried
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier |
      | R1         | IMP_T10C_@run@_1 | org_1                |
      | R2         | IMP_T10C_@run@_2 | org_1                |
      | R3         | IMP_T10C_@run@_3 | org_1                |
      | R4         | IMP_T10C_@run@_4 | org_1                |
      | R5         | IMP_T10C_@run@_5 | org_1                |
      | R6         | IMP_T10C_@run@_6 | org_1                |
      | R7         | IMP_T10C_@run@_7 | org_1                |
      | R8         | IMP_T10C_@run@_8 | org_1                |
      | R9         | IMP_T10C_@run@_9 | org_1                |
    And the product import fails selecting batch number 2 once
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
      | R4         | Y            |
      | R5         | Y            |
      | R6         | Y            |
      | R7         | Y            |
      | R8         | Y            |
      | R9         | Y            |
    And exactly 1 M_Product exist with the value of I_Product "R1"
    And exactly 1 M_Product exist with the value of I_Product "R2"
    And exactly 1 M_Product exist with the value of I_Product "R3"
    And exactly 1 M_Product exist with the value of I_Product "R4"
    And exactly 1 M_Product exist with the value of I_Product "R5"
    And exactly 1 M_Product exist with the value of I_Product "R6"
    And exactly 1 M_Product exist with the value of I_Product "R7"
    And exactly 1 M_Product exist with the value of I_Product "R8"
    And exactly 1 M_Product exist with the value of I_Product "R9"
    And the last import run sent exactly one notification with imported rows 9, failed rows 0, created 9, updated 0

  # T10d batch derivation (batch size 3): 9 valid active open rows IMP_T10D_1..9 in org_1, one row per product (no
  # extension) and none failing the validation: batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; batch 3 = 7, 8, 9; final
  # work package. 3 batches + 1 = 4 work packages when every batch runs.
  # Batch 2 fails as a whole and the flagging of its rows with the error fails once in batch 2 (accepted deviation):
  # the fallback flags the rows with the generic text "Batch import failed, details in AD_Issue" instead.
  # Notification: imported 6 (batches 1 and 3), failed 3 (batch 2), created 6, updated 0.
  Scenario: T10d flagging fallback
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier |
      | R1         | IMP_T10D_@run@_1 | org_1                |
      | R2         | IMP_T10D_@run@_2 | org_1                |
      | R3         | IMP_T10D_@run@_3 | org_1                |
      | R4         | IMP_T10D_@run@_4 | org_1                |
      | R5         | IMP_T10D_@run@_5 | org_1                |
      | R6         | IMP_T10D_@run@_6 | org_1                |
      | R7         | IMP_T10D_@run@_7 | org_1                |
      | R8         | IMP_T10D_@run@_8 | org_1                |
      | R9         | IMP_T10D_@run@_9 | org_1                |
    And the product import fails the whole batch number 2
    And the product import fails flagging in batch number 2 once
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
      | R7         | Y            |
      | R8         | Y            |
      | R9         | Y            |
    And validate I_Product:
      | Identifier | I_ErrorMsg_Contains                      |
      | R4         | Batch import failed, details in AD_Issue |
      | R5         | Batch import failed, details in AD_Issue |
      | R6         | Batch import failed, details in AD_Issue |
    And exactly 0 M_Product exist with the value of I_Product "R4"
    And exactly 0 M_Product exist with the value of I_Product "R5"
    And exactly 0 M_Product exist with the value of I_Product "R6"
    And the last import run sent exactly one notification with imported rows 6, failed rows 3, created 6, updated 0

  # T10e batch derivation (batch size 3): 9 valid active open rows IMP_T10E_1..9 in org_1, one row per product (no
  # extension) and none failing the validation: batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; batch 3 = 7, 8, 9; final
  # work package. 3 batches + 1 = 4 work packages when every batch runs.
  # Batch 2 fails as a whole and the flagging of its rows fails twice (accepted deviation): the 3 rows stay open
  # (I_IsImported N) and the run ends with the notification that names them as unflagged.
  # Notification: imported 6 (batches 1 and 3), failed 0, unflagged 3 (batch 2).
  # Run 2 (a second start; the test double is removed): the 3 open rows are batch 1 and the final work package
  # = 2 work packages. Notification: imported 3, failed 0, created 3, updated 0.
  Scenario: T10e flagging fails twice
    Given metasfresh contains I_Product:
      | Identifier | Value            | AD_Org_ID.Identifier |
      | R1         | IMP_T10E_@run@_1 | org_1                |
      | R2         | IMP_T10E_@run@_2 | org_1                |
      | R3         | IMP_T10E_@run@_3 | org_1                |
      | R4         | IMP_T10E_@run@_4 | org_1                |
      | R5         | IMP_T10E_@run@_5 | org_1                |
      | R6         | IMP_T10E_@run@_6 | org_1                |
      | R7         | IMP_T10E_@run@_7 | org_1                |
      | R8         | IMP_T10E_@run@_8 | org_1                |
      | R9         | IMP_T10E_@run@_9 | org_1                |
    And the product import fails the whole batch number 2
    And the product import fails flagging in batch number 2 twice
    When the ImportProduct process is invoked
    Then the last import run used 4 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R1         | Y            |
      | R2         | Y            |
      | R3         | Y            |
      | R7         | Y            |
      | R8         | Y            |
      | R9         | Y            |
    And validate I_Product:
      | Identifier | I_IsImported |
      | R4         | N            |
      | R5         | N            |
      | R6         | N            |
    And exactly 0 M_Product exist with the value of I_Product "R4"
    And exactly 0 M_Product exist with the value of I_Product "R5"
    And exactly 0 M_Product exist with the value of I_Product "R6"
    And the last import run sent exactly one notification with imported rows 6, failed rows 0 and unflagged rows 3
    And the import run marks are reset
    And the product import test double is removed
    When the ImportProduct process is invoked
    Then the last import run used 2 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | R4         | Y            |
      | R5         | Y            |
      | R6         | Y            |
    And the last import run sent exactly one notification with imported rows 3, failed rows 0, created 3, updated 0

  # T8 batch derivation (batch size 3): 4 valid active open rows IMP_T8_1..4 in org_1, one row per product (no
  # extension): batch 1 = 1, 2, 3; batch 2 = 4; final work package. 2 batches + 1 = 3 work packages.
  # The default product plannings are created once per run (after the last batch), for every product of the run.
  Scenario: T8 plannings
    Given metasfresh contains M_Product_PlanningSchema:
      | Identifier | M_ProductPlanningSchema_Selector | AD_Org_ID.Identifier | IsPurchased |
      | schema_t8  | N                                | org_1                | Y           |
    And metasfresh contains I_Product:
      | Identifier | Value          | AD_Org_ID.Identifier | M_ProductPlanningSchema_Selector |
      | P1         | IMP_T8_@run@_1 | org_1                | N                                |
      | P2         | IMP_T8_@run@_2 | org_1                | N                                |
      | P3         | IMP_T8_@run@_3 | org_1                | N                                |
      | P4         | IMP_T8_@run@_4 | org_1                | N                                |
    When the ImportProduct process is invoked
    Then the last import run used 3 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | P1         | Y            |
      | P2         | Y            |
      | P3         | Y            |
      | P4         | Y            |
    And the imported products have PP_Product_Planning:
      | Identifier | M_Product_PlanningSchema_Identifier |
      | P1         | schema_t8                           |
      | P2         | schema_t8                           |
      | P3         | schema_t8                           |
      | P4         | schema_t8                           |

  # T14 batch derivation (batch size 3): the start validates the 6 active open rows IMP_T14_1..6 in org_1 (one row per
  # product, none failing): batch 1 = 1, 2, 3; batch 2 = 4, 5, 6; final work package. 2 batches + 1 = 3 work packages.
  # While the run is running, rows become open and active that the start did not validate: N1 is inserted before batch 1
  # selects its rows, X1 (inactive at the start) is re-activated before batch 2 selects its rows. Both sort after the
  # rows of the run, so a walk over the live table would reach them. The run imports only the rows it validated at the
  # start; N1 and X1 stay open for the next start, which validates them.
  # Notification: imported 6, failed 0, created 6, updated 0.
  Scenario: T14 rows that become open during the run are not imported by it
    Given metasfresh contains I_Product:
      | Identifier | Value           | AD_Org_ID.Identifier | IsActive |
      | T14_1      | IMP_T14_@run@_1 | org_1                |          |
      | T14_2      | IMP_T14_@run@_2 | org_1                |          |
      | T14_3      | IMP_T14_@run@_3 | org_1                |          |
      | T14_4      | IMP_T14_@run@_4 | org_1                |          |
      | T14_5      | IMP_T14_@run@_5 | org_1                |          |
      | T14_6      | IMP_T14_@run@_6 | org_1                |          |
      | T14_X1     | IMP_T14_@run@_7 | org_1                | N        |
    And while the product import runs, before import batch 1, metasfresh contains I_Product:
      | Identifier | Value           | AD_Org_ID.Identifier |
      | T14_N1     | IMP_T14_@run@_8 | org_1                |
    And while the product import runs, before import batch 2, update I_Product:
      | Identifier | IsActive |
      | T14_X1     | Y        |
    When the ImportProduct process is invoked
    Then the last import run used 3 import work packages
    And validate I_Product:
      | Identifier | I_IsImported |
      | T14_1      | Y            |
      | T14_2      | Y            |
      | T14_3      | Y            |
      | T14_4      | Y            |
      | T14_5      | Y            |
      | T14_6      | Y            |
      | T14_N1     | N            |
      | T14_X1     | N            |
    And exactly 0 M_Product exist with the value of I_Product "T14_N1"
    And exactly 0 M_Product exist with the value of I_Product "T14_X1"
    And the last import run sent exactly one notification with imported rows 6, failed rows 0, created 6, updated 0
