/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.cucumber.stepdefs.accounting;

import de.metas.acct.aggregation.FactAcctLogService;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.IAcctSchemaBL;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.trx.api.ITrx;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.util.DB;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Steps to wait for the accounting summary ({@code Fact_Acct_Summary}) and to assert the output of the
 * DB functions {@code SummaryAndBalanceReport} (Summen- und Saldenliste) and {@code AccountSheetReport} (Kontenblatt).
 *
 * <p>Both functions are called for the primary accounting schema of the standard client.
 */
@RequiredArgsConstructor
public class AccountingReports_StepDef
{
	private static final String COLUMN_C_ElementValue_ID = "C_ElementValue_ID";
	private static final String COLUMN_BeginningBalance = "BeginningBalance";
	private static final String COLUMN_EndingBalance = "EndingBalance";
	private static final String COLUMN_Debit = "Debit";
	private static final String COLUMN_Credit = "Credit";
	private static final String COLUMN_DateAcct = "DateAcct";
	private static final String COLUMN_AmtAcctDr = "AmtAcctDr";
	private static final String COLUMN_AmtAcctCr = "AmtAcctCr";
	private static final String ABSENT = "absent";

	private static final long WAIT_TIMEOUT_MILLIS = 60_000;
	private static final long WAIT_PAUSE_MILLIS = 500;
	private static final int PROCESS_LIMIT = 2000;

	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final AD_Org_StepDefData orgTable;

	@NonNull private final IAcctSchemaBL acctSchemaBL = Services.get(IAcctSchemaBL.class);
	@NonNull private final FactAcctLogService factAcctLogService = SpringContextHolder.instance.getBean(FactAcctLogService.class);

	/**
	 * Processes the {@code Fact_Acct_Log} rows of the given accounts into the accounting summary, until none is left.
	 * Safe to run concurrently with the background processor: each takes and deletes only the rows it has tagged.
	 * Fails after 60 seconds.
	 *
	 * @param elementValueIdentifiers comma-separated {@code C_ElementValue} identifiers
	 */
	@And("the accounting summary contains the postings of C_ElementValues {string}")
	public void waitUntilSummaryContainsPostings(@NonNull final String elementValueIdentifiers)
	{
		final List<Integer> accountIds = StepDefUtil.extractIdentifiers(elementValueIdentifiers).stream()
				.map(this::getElementValueId)
				.collect(Collectors.toList());
		final String sqlCount = "SELECT COUNT(1) FROM Fact_Acct_Log WHERE C_ElementValue_ID IN ("
				+ accountIds.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")";

		final long deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MILLIS;
		while (true)
		{
			factAcctLogService.processAll(QueryLimit.ofInt(PROCESS_LIMIT));

			final int remaining = DB.getSQLValueEx(ITrx.TRXNAME_None, sqlCount);
			if (remaining <= 0)
			{
				return;
			}
			if (System.currentTimeMillis() > deadline)
			{
				throw new AssertionError("Fact_Acct_Log still has " + remaining + " unprocessed rows for C_ElementValues " + elementValueIdentifiers
						+ " (C_ElementValue_IDs " + accountIds + ") after " + (WAIT_TIMEOUT_MILLIS / 1000) + "s");
			}
			sleep();
		}
	}

	/**
	 * Calls {@code SummaryAndBalanceReport} for the main organisation.
	 * <p>Columns: {@code C_ElementValue_ID} (identifier), {@code BeginningBalance}, {@code Debit}, {@code Credit}, {@code EndingBalance};
	 * {@code BeginningBalance = absent} means the account must not be in the report at all.
	 */
	@Then("SummaryAndBalanceReport from {string} to {string} returns:")
	public void summaryAndBalanceReport(@NonNull final String dateFrom, @NonNull final String dateTo, @NonNull final DataTable dataTable)
	{
		assertSummaryAndBalanceReport(dateFrom, dateTo, StepDefConstants.ORG_ID.getRepoId(), dataTable);
	}

	/**
	 * Same as {@link #summaryAndBalanceReport(String, String, DataTable)} for the given organisation identifier.
	 */
	@Then("SummaryAndBalanceReport from {string} to {string} for organisation {string} returns:")
	public void summaryAndBalanceReportForOrg(
			@NonNull final String dateFrom,
			@NonNull final String dateTo,
			@NonNull final String orgIdentifier,
			@NonNull final DataTable dataTable)
	{
		assertSummaryAndBalanceReport(dateFrom, dateTo, orgTable.getIdAsInt(StepDefDataIdentifier.ofString(orgIdentifier)), dataTable);
	}

	/**
	 * Calls {@code AccountSheetReport} (language de_DE) per account of the table, for the main organisation.
	 * <p>Columns: {@code C_ElementValue_ID} (identifier), {@code DateAcct} ({@code yyyy-MM-dd}; empty = opening line),
	 * {@code BeginningBalance}, {@code AmtAcctDr}, {@code AmtAcctCr}, {@code EndingBalance} (empty = null).
	 * The rows returned for an account must equal the expected rows of that account, in order and count.
	 */
	@Then("AccountSheetReport from {string} to {string} returns:")
	public void accountSheetReport(@NonNull final String dateFrom, @NonNull final String dateTo, @NonNull final DataTable dataTable)
	{
		assertAccountSheetReport(dateFrom, dateTo, StepDefConstants.ORG_ID.getRepoId(), dataTable);
	}

	/**
	 * Same as {@link #accountSheetReport(String, String, DataTable)} for the given organisation identifier.
	 */
	@Then("AccountSheetReport from {string} to {string} for organisation {string} returns:")
	public void accountSheetReportForOrg(
			@NonNull final String dateFrom,
			@NonNull final String dateTo,
			@NonNull final String orgIdentifier,
			@NonNull final DataTable dataTable)
	{
		assertAccountSheetReport(dateFrom, dateTo, orgTable.getIdAsInt(StepDefDataIdentifier.ofString(orgIdentifier)), dataTable);
	}

	private void assertSummaryAndBalanceReport(final String dateFrom, final String dateTo, final int orgId, final DataTable dataTable)
	{
		final int acctSchemaId = getPrimaryAcctSchemaId();
		final SoftAssertions softly = new SoftAssertions();

		for (final DataTableRow row : DataTableRows.of(dataTable).toList())
		{
			final int accountId = getElementValueId(row.getAsIdentifier(COLUMN_C_ElementValue_ID));
			final List<ReportRow> actualRows = DB.retrieveRowsOutOfTrx(
					"SELECT * FROM SummaryAndBalanceReport(?::date, ?::date, ?::numeric, ?::numeric, ?::numeric, 'Y')",
					Arrays.<Object>asList(dateFrom, dateTo, acctSchemaId, orgId, accountId),
					rs -> ReportRow.of(rs, "accountvalue", "beginningbalance", "debit", "credit", "endingbalance"));
			final String ctx = "SummaryAndBalanceReport " + dateFrom + ".." + dateTo + " org=" + orgId + " account=" + row.getAsString(COLUMN_C_ElementValue_ID)
					+ " (C_ElementValue_ID=" + accountId + "); actual rows=" + actualRows;

			if (ABSENT.equalsIgnoreCase(row.getAsOptionalString(COLUMN_BeginningBalance).map(String::trim).orElse(null)))
			{
				softly.assertThat(actualRows).as(ctx).isEmpty();
				continue;
			}

			softly.assertThat(actualRows).as(ctx).hasSize(1);
			if (actualRows.size() == 1)
			{
				final ReportRow actual = actualRows.get(0);
				assertAmount(softly, ctx, COLUMN_BeginningBalance, row.getAsBigDecimal(COLUMN_BeginningBalance), actual.getAmount(0));
				assertAmount(softly, ctx, COLUMN_Debit, row.getAsBigDecimal(COLUMN_Debit), actual.getAmount(1));
				assertAmount(softly, ctx, COLUMN_Credit, row.getAsBigDecimal(COLUMN_Credit), actual.getAmount(2));
				assertAmount(softly, ctx, COLUMN_EndingBalance, row.getAsBigDecimal(COLUMN_EndingBalance), actual.getAmount(3));
			}
		}

		softly.assertAll();
	}

	private void assertAccountSheetReport(final String dateFrom, final String dateTo, final int orgId, final DataTable dataTable)
	{
		final int acctSchemaId = getPrimaryAcctSchemaId();
		final SoftAssertions softly = new SoftAssertions();

		for (final Map.Entry<String, DataTableRows> entry : DataTableRows.of(dataTable).groupBy(COLUMN_C_ElementValue_ID).entrySet())
		{
			final int accountId = getElementValueId(StepDefDataIdentifier.ofString(entry.getKey()));
			final List<DataTableRow> expectedRows = entry.getValue().toList();

			final List<ReportRow> actualRows = DB.retrieveRowsOutOfTrx(
					"SELECT * FROM AccountSheetReport(?::date, ?::date, ?::numeric, ?::numeric, ?::numeric, NULL, NULL, 'de_DE')",
					Arrays.<Object>asList(dateFrom, dateTo, acctSchemaId, orgId, accountId),
					AccountingReports_StepDef::toAccountSheetRow);
			final String ctx = "AccountSheetReport " + dateFrom + ".." + dateTo + " org=" + orgId + " account=" + entry.getKey()
					+ " (C_ElementValue_ID=" + accountId + "); actual rows (DateAcct, BeginningBalance, AmtAcctDr, AmtAcctCr, EndingBalance)=" + actualRows;

			softly.assertThat(actualRows).as(ctx + " - row count").hasSize(expectedRows.size());
			for (int i = 0; i < Math.min(actualRows.size(), expectedRows.size()); i++)
			{
				final DataTableRow expected = expectedRows.get(i);
				final ReportRow actual = actualRows.get(i);
				final String rowCtx = ctx + " - row " + (i + 1);

				final String expectedDate = expected.getAsOptionalString(COLUMN_DateAcct).map(String::trim).filter(s -> !s.isEmpty()).map(s -> LocalDate.parse(s).toString()).orElse(null);
				softly.assertThat(actual.getText()).as(rowCtx + " - " + COLUMN_DateAcct).isEqualTo(expectedDate);
				assertAmount(softly, rowCtx, COLUMN_BeginningBalance, optionalAmount(expected, COLUMN_BeginningBalance), actual.getAmount(0));
				assertAmount(softly, rowCtx, COLUMN_AmtAcctDr, optionalAmount(expected, COLUMN_AmtAcctDr), actual.getAmount(1));
				assertAmount(softly, rowCtx, COLUMN_AmtAcctCr, optionalAmount(expected, COLUMN_AmtAcctCr), actual.getAmount(2));
				assertAmount(softly, rowCtx, COLUMN_EndingBalance, optionalAmount(expected, COLUMN_EndingBalance), actual.getAmount(3));
			}
		}

		softly.assertAll();
	}

	@Nullable
	private static BigDecimal optionalAmount(final DataTableRow row, final String columnName)
	{
		return row.getAsOptionalString(columnName)
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.map(s -> row.getAsBigDecimal(columnName))
				.orElse(null);
	}

	private static void assertAmount(
			final SoftAssertions softly,
			final String ctx,
			final String columnName,
			@Nullable final BigDecimal expected,
			@Nullable final BigDecimal actual)
	{
		if (expected == null || actual == null)
		{
			softly.assertThat(actual).as(ctx + " - " + columnName).isEqualTo(expected);
		}
		else
		{
			softly.assertThat(actual).as(ctx + " - " + columnName).usingComparator(BigDecimal::compareTo).isEqualTo(expected);
		}
	}

	private static ReportRow toAccountSheetRow(final ResultSet rs) throws SQLException
	{
		final java.sql.Timestamp dateAcct = rs.getTimestamp("dateacct");
		final List<BigDecimal> amounts = new ArrayList<>();
		for (final String column : new String[] { "beginningbalance", "amtacctdr", "amtacctcr", "endingbalance" })
		{
			amounts.add(rs.getBigDecimal(column));
		}
		return new ReportRow(dateAcct != null ? dateAcct.toLocalDateTime().toLocalDate().toString() : null, amounts);
	}

	private int getPrimaryAcctSchemaId()
	{
		final AcctSchema acctSchema = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID);
		return acctSchema.getId().getRepoId();
	}

	private int getElementValueId(final StepDefDataIdentifier identifier)
	{
		return elementValueTable.getId(identifier).getRepoId();
	}

	private static void sleep()
	{
		try
		{
			Thread.sleep(WAIT_PAUSE_MILLIS);
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new AssertionError("Interrupted while waiting for the accounting summary", e);
		}
	}

	/** One report row: a text (account value or DateAcct) and the amounts in the order the caller reads them; used for assertions and dumps. */
	private static final class ReportRow
	{
		private final String text;
		private final List<BigDecimal> amounts;

		private ReportRow(@Nullable final String text, final List<BigDecimal> amounts)
		{
			this.text = text;
			this.amounts = java.util.Collections.unmodifiableList(new ArrayList<>(amounts));
		}

		static ReportRow of(final ResultSet rs, final String textColumn, final String... amountColumns) throws SQLException
		{
			final List<BigDecimal> amounts = new ArrayList<>();
			for (final String column : amountColumns)
			{
				amounts.add(rs.getBigDecimal(column));
			}
			return new ReportRow(rs.getString(textColumn), amounts);
		}

		@Nullable String getText() {return text;}

		@Nullable BigDecimal getAmount(final int index) {return amounts.get(index);}

		@Override
		public String toString() {return "(" + text + ", " + amounts + ")";}
	}
}
