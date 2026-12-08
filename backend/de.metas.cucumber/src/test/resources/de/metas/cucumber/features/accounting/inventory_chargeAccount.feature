@from:cucumber
@allure.label.epic:E0225_Accounting
@allure.label.feature:F01010_Automatic_Accounting
@F01010
@ghActions:run_on_executor7
Feature: Inventory lines with a charge post to the charge accounts / Inventarzeilen mit Kostenart
## F01010: Automatic Accounting
# An M_InventoryLine with a charge books its counter line on the charge account:
# - stock leaves (withdrawal, count loss): C_Charge_Acct.Ch_Expense_Acct
# - stock comes in (count gain): C_Charge_Acct.Ch_Revenue_Acct
# A reversal books on the account of the line it reverses.
# A line without a charge books on the warehouse differences account.
# Amounts are asserted with AmtAcctDr / AmtAcctCr only, without naming a currency (the amounts are in the currency of the schema "metas fresh UN/34 CHF" that the Background loads).

  Background:
    Given infrastructure and metasfresh are running
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2021-04-14T08:00:00+00:00
    And documents are accounted immediately
    And metasfresh contains M_Warehouse:
      | M_Warehouse_ID | M_Locator_ID |
      | wh             | locator      |
    And load C_AcctSchema:
      | C_AcctSchema_ID | Name                  |
      | acctSchema      | metas fresh UN/34 CHF |
    And update C_AcctSchema:
      | C_AcctSchema_ID | CostingMethod |
      | acctSchema      | M             |
    And metasfresh contains C_ElementValues:
      | Identifier |
      | chExpense  |
      | chRevenue  |
    And metasfresh contains C_Charge:
      | Identifier | Ch_Expense_Acct | Ch_Revenue_Acct |
      | charge1    | chExpense       | chRevenue       |
    And the charge charge1 is the default internal-use charge


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC1
  Scenario: a withdrawal through the disposal path books on the charge expense account
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | hu1     |
    When M_HU are disposed:
      | M_HU_ID | MovementDate | M_Inventory_ID |
      | hu1     | 2021-04-14   | wd1            |
    And Wait until documents wd1 is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | wd1       | P_Asset_Acct          |            | P1           | locator      | 0         | 10        | -1 PCE |
      | wd1       | Ch_Expense_Acct       | chExpense  | P1           | locator      | 10        | 0         | 1 PCE  |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC2
  Scenario: a count gain with a charge books on the charge revenue account
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    When metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | C_Charge_ID | M_HU_ID |
      | gain1          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | charge1     | hu1     |
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | gain1     | P_Asset_Acct          |            | P1           | locator      | 10        | 0         | 1 PCE  |
      | gain1     | Ch_Revenue_Acct       | chRevenue  | P1           | locator      | 0         | 10        | -1 PCE |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC3
  Scenario: a count gain and a count loss without a charge book on the warehouse differences account
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    When metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | hu1     |
      | loss0          | 2021-04-14   | wh             | P1           | 1       | 0        | PCE          |           | hu1     |
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | gain0     | P_Asset_Acct          | P1           | locator      | 10        | 0         | 1 PCE  |
      | gain0     | W_Differences_Acct    | P1           | locator      | 0         | 10        | -1 PCE |
      | loss0     | P_Asset_Acct          | P1           | locator      | 0         | 10        | -1 PCE |
      | loss0     | W_Differences_Acct    | P1           | locator      | 10        | 0         | 1 PCE  |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC9
  Scenario: a count loss with a charge books on the charge expense account
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | hu1     |
    When metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | C_Charge_ID | M_HU_ID |
      | loss1          | 2021-04-14   | wh             | P1           | 1       | 0        | PCE          | charge1     | hu1     |
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty    |
      | loss1     | P_Asset_Acct          |            | P1           | locator      | 0         | 10        | -1 PCE |
      | loss1     | Ch_Expense_Acct       | chExpense  | P1           | locator      | 10        | 0         | 1 PCE  |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC4
  Scenario: the reversal of a withdrawal and of a count gain lands on the account of the line it reverses
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | hu1     |
    And M_HU are disposed:
      | M_HU_ID | MovementDate | M_Inventory_ID |
      | hu1     | 2021-04-14   | wd1            |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | C_Charge_ID | M_HU_ID |
      | gain1          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | charge1     | hu2     |
    And Wait until documents wd1 is posted
    When the inventory identified by wd1 is reversed as wd1_rev
    And the inventory identified by gain1 is reversed as gain1_rev
    And Wait until documents wd1_rev, gain1_rev are posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr |
      | wd1_rev   | P_Asset_Acct          |            | P1           | locator      | 10        | 0         |
      | wd1_rev   | Ch_Expense_Acct       | chExpense  | P1           | locator      | 0         | 10        |
      | gain1_rev | P_Asset_Acct          |            | P1           | locator      | 0         | 10        |
      | gain1_rev | Ch_Revenue_Acct       | chRevenue  | P1           | locator      | 10        | 0         |
    And Fact_Acct records balances for documents wd1,wd1_rev are matching
      | AccountConceptualName | AcctBalance |
      | Ch_Expense_Acct       | 0           |
    And Fact_Acct records balances for documents gain1,gain1_rev are matching
      | AccountConceptualName | AcctBalance |
      | Ch_Revenue_Acct       | 0           |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC5
  Scenario: a withdrawal at zero value stays on the charge expense account
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P1         | PCE      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 0         | hu1     |
    When M_HU are disposed:
      | M_HU_ID | MovementDate | M_Inventory_ID |
      | hu1     | 2021-04-14   | wd0            |
    And Wait until documents wd0 is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr |
      | wd0       | P_Asset_Acct          |            | P1           | locator      | 0         | 0         |
      | wd0       | Ch_Expense_Acct       | chExpense  | P1           | locator      | 0         | 0         |


# #############################################################################################################################################
# #############################################################################################################################################
# #############################################################################################################################################

  @from:cucumber
  @Id:S34410_TC6
  Scenario: a withdrawal of 1.18 kg at 48.7612 per kg books 57.54 on the charge expense account
    # Replays a real withdrawal with the default internal-use charge; the amounts are in the currency of
    # the schema loaded in the Background, but the assertions name no currency.
    Given metasfresh contains M_Products:
      | Identifier | X12DE355 |
      | P_kg       | KGM      |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | M_HU_ID |
      | gain0          | 2021-04-14   | wh             | P_kg         | 0       | 1.18     | KGM          | 48.7612   | hu1     |
    When M_HU are disposed:
      | M_HU_ID | MovementDate | M_Inventory_ID |
      | hu1     | 2021-04-14   | wd_ref         |
    And Wait until documents wd_ref is posted
    Then Fact_Acct records are matching
      | Record_ID | AccountConceptualName | Account_ID | M_Product_ID | M_Locator_ID | AmtAcctDr | AmtAcctCr | Qty       |
      | wd_ref    | P_Asset_Acct          |            | P_kg         | locator      | 0         | 57.54     | -1.18 KGM |
      | wd_ref    | Ch_Expense_Acct       | chExpense  | P_kg         | locator      | 57.54     | 0         | 1.18 KGM  |
