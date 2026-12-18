package de.metas.cucumber.stepdefs.accounting;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.DB;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the trial balance report (Saldobilanz, DB function {@code report.saldobilanz_Report}) as an accountant reads it:
 * the balance per account ({@code C_ElementValue.Value}) up to a date, for one organisation.
 * Other scenarios post to the same accounts, so the steps compare the change since a remembered state, not absolute balances.
 */
@RequiredArgsConstructor
public class Report_Saldobilanz_StepDef
{
	private static final String SQL_SELECT = "SELECT namevalue, sameyearsum FROM report.saldobilanz_Report("
			+ " p_Date => ?::date,"
			+ " p_defaultAcc => 'N',"
			+ " p_showCurrencyExchange => 'N',"
			+ " p_ad_org_id => ?"
			+ ")";

	@NonNull private final M_Warehouse_StepDefData warehouseTable;

	private ImmutableMap<String, BigDecimal> rememberedBalances;

	/**
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the Saldobilanz per 2025-05-05 for the organisation of warehouse warehouseStd is remembered
	 * </pre>
	 */
	@And("^the Saldobilanz per (.*) for the organisation of warehouse (.*) is remembered$")
	public void rememberBalances(@NonNull final String date, @NonNull final String warehouseIdentifier) throws InterruptedException
	{
		waitUntilSummaryIsUpToDate();
		rememberedBalances = retrieveBalances(LocalDate.parse(date), warehouseIdentifier);
	}

	/**
	 * Waits until the balance of each listed account changed by exactly the given amount since the remembered state
	 * (the report reads {@code Fact_Acct_Summary}, which is updated asynchronously after posting).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Account</b> — (required) {@code C_ElementValue.Value}, e.g. 12700<br>
	 *   <b>Change</b> — (required) expected change of the report's balance ({@code SameYearSum}) since remembered<br>
	 * @cucumber.depends StepDefData: M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then after not more than 60s, the Saldobilanz per 2025-05-05 for the organisation of warehouse warehouseStd changed since remembered by:
	 *   | Account | Change |
	 *   | 12700   | -10    |
	 *   | 4800    | 10     |
	 * </pre>
	 */
	@Then("^after not more than (.*)s, the Saldobilanz per (.*) for the organisation of warehouse (.*) changed since remembered by:$")
	public void assertBalanceChanges(
			final int timeoutSec,
			@NonNull final String date,
			@NonNull final String warehouseIdentifier,
			@NonNull final DataTable dataTable) throws InterruptedException
	{
		assertThat(rememberedBalances).as("Saldobilanz remembered before").isNotNull();

		final Map<String, BigDecimal> expectedChanges = new HashMap<>();
		DataTableRows.of(dataTable).forEach(row -> expectedChanges.put(row.getAsString("Account"), row.getAsBigDecimal("Change")));

		final long deadline = System.currentTimeMillis() + timeoutSec * 1000L;
		Map<String, BigDecimal> actualChanges;
		while (true)
		{
			actualChanges = computeChanges(retrieveBalances(LocalDate.parse(date), warehouseIdentifier), ImmutableList.copyOf(expectedChanges.keySet()));
			if (isMatching(actualChanges, expectedChanges) || System.currentTimeMillis() > deadline)
			{
				break;
			}
			Thread.sleep(1000);
		}

		for (final Map.Entry<String, BigDecimal> expected : expectedChanges.entrySet())
		{
			assertThat(actualChanges.get(expected.getKey()))
					.as("Saldobilanz change of account %s (all changes: %s)", expected.getKey(), actualChanges)
					.isEqualByComparingTo(expected.getValue());
		}
	}

	/**
	 * Postings of earlier steps reach {@code Fact_Acct_Summary} through {@code Fact_Acct_Log}; wait until the log rows that exist now are processed,
	 * so the remembered state contains them all. Log rows written later (e.g. by postings running in parallel) do not delay the wait.
	 */
	private static void waitUntilSummaryIsUpToDate() throws InterruptedException
	{
		final int lastLogId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(MAX(Fact_Acct_Log_ID), 0) FROM Fact_Acct_Log");
		final long deadline = System.currentTimeMillis() + 120_000L;
		while (DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COUNT(1) FROM Fact_Acct_Log WHERE Fact_Acct_Log_ID <= ?", lastLogId) > 0)
		{
			assertThat(System.currentTimeMillis()).as("Fact_Acct_Log rows up to Fact_Acct_Log_ID=%s processed within 120s", lastLogId).isLessThan(deadline);
			Thread.sleep(500);
		}
	}

	private Map<String, BigDecimal> computeChanges(@NonNull final ImmutableMap<String, BigDecimal> balances, @NonNull final List<String> accounts)
	{
		final Map<String, BigDecimal> changes = new HashMap<>();
		for (final String account : accounts)
		{
			final BigDecimal now = balances.getOrDefault(account, BigDecimal.ZERO);
			final BigDecimal before = rememberedBalances.getOrDefault(account, BigDecimal.ZERO);
			changes.put(account, now.subtract(before));
		}
		return changes;
	}

	private static boolean isMatching(@NonNull final Map<String, BigDecimal> actual, @NonNull final Map<String, BigDecimal> expected)
	{
		return expected.entrySet().stream().allMatch(e -> actual.get(e.getKey()) != null && actual.get(e.getKey()).compareTo(e.getValue()) == 0);
	}

	private ImmutableMap<String, BigDecimal> retrieveBalances(@NonNull final LocalDate date, @NonNull final String warehouseIdentifier)
	{
		final I_M_Warehouse warehouse = StepDefDataIdentifier.ofString(warehouseIdentifier).lookupNotNullIn(warehouseTable);

		final Map<String, BigDecimal> balances = new HashMap<>();
		DB.retrieveRowsOutOfTrx(
						SQL_SELECT,
						ImmutableList.of(Timestamp.valueOf(date.atStartOfDay()), warehouse.getAD_Org_ID()),
						rs -> new Object[] { rs.getString("namevalue"), rs.getBigDecimal("sameyearsum") })
				.forEach(row -> balances.merge((String)row[0], row[1] != null ? (BigDecimal)row[1] : BigDecimal.ZERO, BigDecimal::add));
		return ImmutableMap.copyOf(balances);
	}
}
