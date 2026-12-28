@from:cucumber
@ghActions:run_on_executor5
Feature: Business partner import - one start imports every open row in background batches
  A single start of the business partner import imports every active open row of the client, in background batches
  of Import.BatchSize rows, one after the other, and ends with one notification. Each batch validates its own rows
  and imports the valid ones; a row that fails the validation is flagged and neither ends the run nor is taken again.
  A validate-only start imports nothing and ends after one work package.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-12-17T10:00:00+01:00[Europe/Berlin]
    And no open I_BPartner staging record exists
    And REST context variable 'run' is set to a unique key
    And temporarily set sys config int value 3 for sys config "Import.BatchSize"

  # The values are unique per run (@run@), so that no partner of an earlier run is found; they do not change the order of the rows.
  #
  # Failing rows: BPContactGreeting names a greeting that does not exist. The statement "Flag records with invalid
  # Greeting" of BPartnerImportTableSqlUpdater (the update with the message 'ERR=Invalid Greeting, ',
  # BPartnerImportTableSqlUpdater.java:293) sets I_IsImported='E' for a row with a greeting name and no C_Greeting_ID.
  # That single column is the only thing wrong with such a row (name, org and business partner group are valid; the
  # group is the default one of the client).
  #
  # Batch derivation (batch size 3). The business partner import validates per batch: the start only schedules the
  # first batch, and each batch takes the first 3 open rows, validates them and imports the valid ones. The rows are taken in the key order AD_Org_ID, BPValue, GlobalId, I_BPartner_ID, i.e. here the order
  # of BPValue (a value is sorted before the values it is a prefix of, and digits decide between P1F and P2). Each
  # failing row sorts between two valid ones, so they are interleaved with them:
  #   P1, P1F, P2, P3, P3F, P4, P5, P5F, P6, P6F
  #   Batch 1: P1, P1F, P2 - P1F is flagged, P1 and P2 are imported
  #   Batch 2: P3, P3F, P4 - P3F is flagged, P3 and P4 are imported
  #   Batch 3: P5, P5F, P6 - P5F is flagged, P5 and P6 are imported
  #   Batch 4: P6F         - flagged; no row imported, but the batch moved its open row to 'E', so the run goes on
  #   Final work package: finds no open row any more. 4 batches + 1 = 5 work packages.
  # Notification: imported 6 (P1-P6), failed 4 (P1F, P3F, P5F, P6F), created 6, updated 0 (no partner existed before).
  Scenario: T3 failed rows do not end the run
    Given metasfresh contains I_BPartner:
      | Identifier | BPValue          | Name               | IsCustomer | IsVendor | BPContactGreeting    |
      | P1         | IMP_T3_@run@_P1  | IMP_T3 Partner P1  | Y          | N        |                      |
      | P1F        | IMP_T3_@run@_P1F | IMP_T3 Partner P1F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P2         | IMP_T3_@run@_P2  | IMP_T3 Partner P2  | Y          | N        |                      |
      | P3         | IMP_T3_@run@_P3  | IMP_T3 Partner P3  | Y          | N        |                      |
      | P3F        | IMP_T3_@run@_P3F | IMP_T3 Partner P3F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P4         | IMP_T3_@run@_P4  | IMP_T3 Partner P4  | Y          | N        |                      |
      | P5         | IMP_T3_@run@_P5  | IMP_T3 Partner P5  | Y          | N        |                      |
      | P5F        | IMP_T3_@run@_P5F | IMP_T3 Partner P5F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P6         | IMP_T3_@run@_P6  | IMP_T3 Partner P6  | Y          | N        |                      |
      | P6F        | IMP_T3_@run@_P6F | IMP_T3 Partner P6F | Y          | N        | IMP_NO_SUCH_GREETING |
    When the ImportBPartner process is invoked and the run has finished
    Then the last import run used 5 import work packages
    And validate I_BPartner:
      | Identifier | I_IsImported | C_BPartner_Count |
      | P1         | Y            | 1                |
      | P2         | Y            | 1                |
      | P3         | Y            | 1                |
      | P4         | Y            | 1                |
      | P5         | Y            | 1                |
      | P6         | Y            | 1                |
    And validate I_BPartner:
      | Identifier | I_IsImported | I_ErrorMsg_Contains | C_BPartner_Count |
      | P1F        | E            | Invalid Greeting    | 0                |
      | P3F        | E            | Invalid Greeting    | 0                |
      | P5F        | E            | Invalid Greeting    | 0                |
      | P6F        | E            | Invalid Greeting    | 0                |
    And the last import run sent exactly one notification with imported rows 6, failed rows 4, created 6, updated 0

  # Same data as T3, started with IsValidateOnly = Y.
  # Validate-only imports nothing. It validates only the rows of its first batch: the first 3 open rows in the key
  # order of T3, P1, P1F and P2 (the rows are not yet flagged before the validation, so P1F is among them). Of these,
  # P1F is flagged 'E'; P1 and P2 stay 'N' (nothing imports them). Every row outside the first batch is not looked at
  # and stays 'N', including P3F, P5F and P6F, which would fail the validation.
  # Work packages: the validation does not import a row, so no further batch follows: 1 work package.
  # Notification: imported 0, failed 1 (P1F), created 0, updated 0.
  Scenario: T3b validate only ends after one work package
    Given metasfresh contains I_BPartner:
      | Identifier | BPValue          | Name               | IsCustomer | IsVendor | BPContactGreeting    |
      | P1         | IMP_T3_@run@_P1  | IMP_T3 Partner P1  | Y          | N        |                      |
      | P1F        | IMP_T3_@run@_P1F | IMP_T3 Partner P1F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P2         | IMP_T3_@run@_P2  | IMP_T3 Partner P2  | Y          | N        |                      |
      | P3         | IMP_T3_@run@_P3  | IMP_T3 Partner P3  | Y          | N        |                      |
      | P3F        | IMP_T3_@run@_P3F | IMP_T3 Partner P3F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P4         | IMP_T3_@run@_P4  | IMP_T3 Partner P4  | Y          | N        |                      |
      | P5         | IMP_T3_@run@_P5  | IMP_T3 Partner P5  | Y          | N        |                      |
      | P5F        | IMP_T3_@run@_P5F | IMP_T3 Partner P5F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P6         | IMP_T3_@run@_P6  | IMP_T3 Partner P6  | Y          | N        |                      |
      | P6F        | IMP_T3_@run@_P6F | IMP_T3 Partner P6F | Y          | N        | IMP_NO_SUCH_GREETING |
    When the ImportBPartner process is invoked with parameters and the run has finished:
      | Name           | Value |
      | IsValidateOnly | Y     |
    Then the last import run used 1 import work packages
    And validate I_BPartner:
      | Identifier | I_IsImported | C_BPartner_Count |
      | P1         | N            | 0                |
      | P2         | N            | 0                |
      | P3         | N            | 0                |
      | P3F        | N            | 0                |
      | P4         | N            | 0                |
      | P5         | N            | 0                |
      | P5F        | N            | 0                |
      | P6         | N            | 0                |
      | P6F        | N            | 0                |
    And validate I_BPartner:
      | Identifier | I_IsImported | I_ErrorMsg_Contains | C_BPartner_Count |
      | P1F        | E            | Invalid Greeting    | 0                |
    And the last import run sent exactly one notification with imported rows 0, failed rows 1, created 0, updated 0

  # Same data and start as T3b, but the rows are inserted in the opposite order, so the physical order of the table is
  # the reverse of the import order (AD_Org_ID, BPValue, ...). A batch takes the rows that are lowest in import order
  # (BPValue order), never the first rows of the table: the first batch is again P1, P1F and P2, so only P1F is flagged.
  # Had the batch taken the first 3 rows of the table (P6F, P6, P5F), P6F and P5F would be flagged instead and P1F
  # would stay 'N'.
  Scenario: T3c a batch follows the BPValue order, whatever the physical order of the rows is
    Given metasfresh contains I_BPartner:
      | Identifier | BPValue          | Name               | IsCustomer | IsVendor | BPContactGreeting    |
      | P6F        | IMP_T3_@run@_P6F | IMP_T3 Partner P6F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P6         | IMP_T3_@run@_P6  | IMP_T3 Partner P6  | Y          | N        |                      |
      | P5F        | IMP_T3_@run@_P5F | IMP_T3 Partner P5F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P5         | IMP_T3_@run@_P5  | IMP_T3 Partner P5  | Y          | N        |                      |
      | P4         | IMP_T3_@run@_P4  | IMP_T3 Partner P4  | Y          | N        |                      |
      | P3F        | IMP_T3_@run@_P3F | IMP_T3 Partner P3F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P3         | IMP_T3_@run@_P3  | IMP_T3 Partner P3  | Y          | N        |                      |
      | P2         | IMP_T3_@run@_P2  | IMP_T3 Partner P2  | Y          | N        |                      |
      | P1F        | IMP_T3_@run@_P1F | IMP_T3 Partner P1F | Y          | N        | IMP_NO_SUCH_GREETING |
      | P1         | IMP_T3_@run@_P1  | IMP_T3 Partner P1  | Y          | N        |                      |
    When the ImportBPartner process is invoked with parameters and the run has finished:
      | Name           | Value |
      | IsValidateOnly | Y     |
    Then the last import run used 1 import work packages
    And validate I_BPartner:
      | Identifier | I_IsImported | C_BPartner_Count |
      | P1         | N            | 0                |
      | P2         | N            | 0                |
      | P3         | N            | 0                |
      | P3F        | N            | 0                |
      | P4         | N            | 0                |
      | P5         | N            | 0                |
      | P5F        | N            | 0                |
      | P6         | N            | 0                |
      | P6F        | N            | 0                |
    And validate I_BPartner:
      | Identifier | I_IsImported | I_ErrorMsg_Contains | C_BPartner_Count |
      | P1F        | E            | Invalid Greeting    | 0                |
    And the last import run sent exactly one notification with imported rows 0, failed rows 1, created 0, updated 0
