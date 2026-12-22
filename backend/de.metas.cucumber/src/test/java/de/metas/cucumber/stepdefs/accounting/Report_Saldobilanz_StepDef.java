package de.metas.cucumber.stepdefs.accounting;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.organization.OrgId;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.DB;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static de.metas.common.util.CoalesceUtil.coalesce;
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

	@Nullable private RememberedBalances rememberedBalances;

	/**
	 * Waits until the {@code Fact_Acct_Log} rows that exist now are processed, then remembers the balance ({@code SameYearSum}) of every account of the report,
	 * together with the date and the organisation. Only the last remembered state is kept.
	 *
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
		final LocalDate localDate = LocalDate.parse(date);
		final OrgId orgId = getOrgId(warehouseIdentifier);

		waitUntilSummaryIsUpToDate();
		rememberedBalances = RememberedBalances.builder()
				.date(localDate)
				.orgId(orgId)
				.balances(retrieveBalances(localDate, orgId))
				.build();
	}

	/**
	 * Waits until the {@code Fact_Acct_Log} rows that exist now are processed (not part of the given timeout),
	 * then until the balance of each listed account changed by exactly the given amount since the remembered state
	 * (the report reads {@code Fact_Acct_Summary}, which is updated asynchronously after posting).
	 * The documents must be posted before this step, else an expected change of 0 can pass too early.
	 * Fails if the date or the organisation differs from the remembered one.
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
		final RememberedBalances remembered = rememberedBalances;
		assertThat(remembered).as("Saldobilanz remembered before").isNotNull();
		assertThat(LocalDate.parse(date)).as("Date of the Saldobilanz must be the remembered one").isEqualTo(remembered.getDate());
		assertThat(getOrgId(warehouseIdentifier)).as("Organisation of warehouse %s must be the remembered one", warehouseIdentifier).isEqualTo(remembered.getOrgId());

		final ImmutableMap<String, BigDecimal> expectedChanges = extractExpectedChanges(dataTable);
		final ImmutableList<String> accounts = ImmutableList.copyOf(expectedChanges.keySet());
		final AtomicReference<Map<String, BigDecimal>> actualChangesRef = new AtomicReference<>(ImmutableMap.of());
		waitUntilSummaryIsUpToDate();
		StepDefUtil.tryAndWait(
				timeoutSec,
				1000,
				() -> pollChanges(remembered, accounts, expectedChanges, actualChangesRef),
				// on timeout: fail with the per-account detail instead of a generic timeout message
				() -> assertChanges(actualChangesRef.get(), expectedChanges));
	}

	private static ImmutableMap<String, BigDecimal> extractExpectedChanges(@NonNull final DataTable dataTable)
	{
		final Map<String, BigDecimal> expectedChanges = new HashMap<>();
		DataTableRows.of(dataTable).forEach(row -> addExpectedChange(expectedChanges, row));
		return ImmutableMap.copyOf(expectedChanges);
	}

	private static void addExpectedChange(@NonNull final Map<String, BigDecimal> expectedChanges, @NonNull final DataTableRow row)
	{
		final String account = row.getAsString("Account");
		if (expectedChanges.put(account, row.getAsBigDecimal("Change")) != null)
		{
			throw new AdempiereException("Account " + account + " is listed more than once in the table");
		}
	}

	/**
	 * Reads the report and keeps the changes since {@code remembered} in {@code actualChangesRef} for the failure message.
	 *
	 * @return whether every expected change is reached
	 */
	private boolean pollChanges(
			@NonNull final RememberedBalances remembered,
			@NonNull final List<String> accounts,
			@NonNull final Map<String, BigDecimal> expectedChanges,
			@NonNull final AtomicReference<Map<String, BigDecimal>> actualChangesRef)
	{
		final Map<String, BigDecimal> actualChanges = computeChanges(remembered.getBalances(), retrieveBalances(remembered.getDate(), remembered.getOrgId()), accounts);
		actualChangesRef.set(actualChanges);
		return isMatching(actualChanges, expectedChanges);
	}

	private static void assertChanges(@NonNull final Map<String, BigDecimal> actualChanges, @NonNull final Map<String, BigDecimal> expectedChanges)
	{
		for (final Map.Entry<String, BigDecimal> expected : expectedChanges.entrySet())
		{
			assertThat(actualChanges)
					.as("Saldobilanz contains account %s (an account missing from the report, e.g. a mistyped Account, fails)", expected.getKey())
					.containsKey(expected.getKey());
			assertThat(actualChanges.get(expected.getKey()))
					.as("Saldobilanz change of account %s (all changes: %s)", expected.getKey(), actualChanges)
					.isEqualByComparingTo(expected.getValue());
		}
	}

	/**
	 * Waits until the {@code Fact_Acct_Log} rows that exist now are processed, so the report contains them all. Log rows written later do not delay the wait.
	 */
	private static void waitUntilSummaryIsUpToDate() throws InterruptedException
	{
		final int lastLogId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(MAX(Fact_Acct_Log_ID), 0) FROM Fact_Acct_Log");
		StepDefUtil.tryAndWait(
				120,
				500,
				() -> DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COUNT(1) FROM Fact_Acct_Log WHERE Fact_Acct_Log_ID <= ?", lastLogId) == 0);
	}

	/**
	 * @return the change per account since remembered; an account that is neither remembered nor returned by the report now has no entry
	 */
	private static Map<String, BigDecimal> computeChanges(
			@NonNull final ImmutableMap<String, BigDecimal> remembered,
			@NonNull final ImmutableMap<String, BigDecimal> balances,
			@NonNull final List<String> accounts)
	{
		final Map<String, BigDecimal> changes = new HashMap<>();
		for (final String account : accounts)
		{
			final BigDecimal currentBalance = balances.get(account);
			final BigDecimal rememberedBalance = remembered.get(account);
			if (currentBalance == null && rememberedBalance == null)
			{
				continue;
			}
			changes.put(account, coalesce(currentBalance, BigDecimal.ZERO).subtract(coalesce(rememberedBalance, BigDecimal.ZERO)));
		}
		return changes;
	}

	private static boolean isMatching(@NonNull final Map<String, BigDecimal> actual, @NonNull final Map<String, BigDecimal> expected)
	{
		return expected.entrySet().stream().allMatch(expectedEntry -> isSameAmount(actual.get(expectedEntry.getKey()), expectedEntry.getValue()));
	}

	private static boolean isSameAmount(@Nullable final BigDecimal actual, @NonNull final BigDecimal expected)
	{
		return actual != null && actual.compareTo(expected) == 0;
	}

	private OrgId getOrgId(@NonNull final String warehouseIdentifier)
	{
		final I_M_Warehouse warehouse = StepDefDataIdentifier.ofString(warehouseIdentifier).lookupNotNullIn(warehouseTable);
		return OrgId.ofRepoId(warehouse.getAD_Org_ID());
	}

	private static ImmutableMap<String, BigDecimal> retrieveBalances(@NonNull final LocalDate date, @NonNull final OrgId orgId)
	{
		final Map<String, BigDecimal> balances = new HashMap<>();
		for (final AccountBalance row : DB.retrieveRowsOutOfTrx(
				SQL_SELECT,
				ImmutableList.of(Timestamp.valueOf(date.atStartOfDay()), orgId.getRepoId()),
				rs -> AccountBalance.of(rs.getString("namevalue"), coalesce(rs.getBigDecimal("sameyearsum"), BigDecimal.ZERO))))
		{
			// the report CROSS JOINs C_AcctSchema: two schemas of the org give two rows per account, which must not be mixed up
			if (balances.put(row.getAccount(), row.getBalance()) != null)
			{
				throw new AdempiereException("Saldobilanz returned more than one row for account " + row.getAccount());
			}
		}
		return ImmutableMap.copyOf(balances);
	}

	@Value
	@Builder
	private static class RememberedBalances
	{
		@NonNull LocalDate date;
		@NonNull OrgId orgId;
		@NonNull ImmutableMap<String, BigDecimal> balances;
	}

	@Value(staticConstructor = "of")
	private static class AccountBalance
	{
		@NonNull String account;
		@NonNull BigDecimal balance;
	}
}
