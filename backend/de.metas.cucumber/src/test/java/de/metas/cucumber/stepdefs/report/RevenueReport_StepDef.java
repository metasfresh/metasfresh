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

package de.metas.cucumber.stepdefs.report;

import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.bpgroup.C_BP_Group_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import com.google.common.collect.ImmutableMap;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_Invoice;
import org.compiere.util.DB;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Asserts the rows of the revenue report DB functions {@code report.umsatzreport_report_sub}, {@code report.umsatzliste_bpartner_report},
 * {@code report.umsatzreport_week_report_sub} and {@code report.umsatzliste_report_details}.
 * <p>
 * The report parameters are derived from an invoice (org, period, month, week), so no calendar data is assumed.
 * The label of a report row is compared with {@code report._merge_bp_name(billing partner name, recipient name)}.
 * Only the rows whose label starts with the first 24 characters of the name of one of the billing partners of the expected table are considered,
 * so that rows of other partners in the same period do not matter.
 * Keep the identifiers of the billing partners short (below about 10 characters): the partner names created by the test are made unique with a timestamp,
 * and a name longer than 24 characters would lose that timestamp in the prefix, so that rows of earlier runs in the same period would come into scope.
 * (The label itself truncates the billing name to 24 characters when a recipient is appended, so matching on the full name is not possible.)
 *
 * <h3>Expected DataTable (all four steps)</h3>
 * One row per expected report row; the match is one-to-one, so every returned row in scope must be listed and no row may be listed twice.
 * Column names are case-insensitive. Unknown columns, or columns that the called function does not know, fail the step up front with the list of allowed columns.
 * <ul>
 * <li>{@code C_BPartner_ID} (required): identifier of the billing partner.</li>
 * <li>{@code Recipient_BPartner_ID} (required, may be empty): identifier of the recipient partner; empty = the plain billing partner row.</li>
 * <li>Value columns, per function (all optional; a listed column is compared, an omitted one is not):
 *   <ul>
 *   <li>{@code umsatzreport_report_sub}: {@code SamePeriodSum}</li>
 *   <li>{@code umsatzliste_bpartner_report}: {@code SamePeriodSum}, {@code SamePeriodQtySum}, {@code UnionOrder}, {@code M_Product_ID}</li>
 *   <li>{@code umsatzreport_week_report_sub}: {@code base_week_sum}</li>
 *   <li>{@code umsatzliste_report_details}: {@code TotalInvoiced}, {@code delivery_bp_name}</li>
 *   </ul></li>
 * <li>{@code M_Product_ID}: identifier of a product; the row is matched by the product <b>name</b>. Empty = a category or label row (no product).</li>
 * <li>{@code UnionOrder}: the sort order of the row part (e.g. 1 = product line, 2/3 = subtotal rows); the row is selected by it.</li>
 * <li>{@code delivery_bp_name}: identifier of a partner whose name is expected; empty = expected NULL.</li>
 * <li>Numeric cells are compared as numbers, an empty cell means expected NULL.</li>
 * </ul>
 */
@RequiredArgsConstructor
public class RevenueReport_StepDef
{
	private static final String COLUMN_C_BPartner_ID = "C_BPartner_ID";
	private static final String COLUMN_Recipient_BPartner_ID = "Recipient_BPartner_ID";
	private static final String COLUMN_M_Product_ID = "M_Product_ID";
	private static final String COLUMN_UnionOrder = "UnionOrder";
	private static final String COLUMN_delivery_bp_name = "delivery_bp_name";

	private static final int LABEL_PREFIX_LENGTH = 24;

	/** Value columns (besides the identifier columns) that each function accepts, in their canonical spelling. */
	private static final Map<String, List<String>> VALUE_COLUMNS_BY_FUNCTION = ImmutableMap.of(
			"report.umsatzreport_report_sub", Arrays.asList("SamePeriodSum"),
			"report.umsatzliste_bpartner_report", Arrays.asList("SamePeriodSum", "SamePeriodQtySum", COLUMN_UnionOrder, COLUMN_M_Product_ID),
			"report.umsatzreport_week_report_sub", Arrays.asList("base_week_sum"),
			"report.umsatzliste_report_details", Arrays.asList("TotalInvoiced", COLUMN_delivery_bp_name));

	// ISO week and ISO week-year of the accounting date; the week report parses "<week> <fiscal year>" with 'IW IYYY',
	// so the base year is the C_Year (of the period's calendar) whose fiscal year is the ISO week-year, and the comparison year the one before
	private static final String SQL_INVOICE_PERIOD = "SELECT fa.C_Period_ID AS c_period_id, p.C_Year_ID AS c_year_id, i.AD_Org_ID AS ad_org_id,"
			+ " EXTRACT(WEEK FROM i.DateAcct)::int AS week,"
			+ " (SELECT y2.C_Year_ID FROM C_Year y1 JOIN C_Year y2 ON y2.C_Calendar_ID = y1.C_Calendar_ID AND y2.IsActive = 'Y'"
			+ "   WHERE y1.C_Year_ID = p.C_Year_ID AND y2.FiscalYear = EXTRACT(ISOYEAR FROM i.DateAcct)::int::text) AS base_year_id,"
			+ " (SELECT y2.C_Year_ID FROM C_Year y1 JOIN C_Year y2 ON y2.C_Calendar_ID = y1.C_Calendar_ID AND y2.IsActive = 'Y'"
			+ "   WHERE y1.C_Year_ID = p.C_Year_ID AND y2.FiscalYear = (EXTRACT(ISOYEAR FROM i.DateAcct)::int - 1)::text) AS comp_year_id,"
			+ " EXTRACT(ISOYEAR FROM i.DateAcct)::int AS iso_year"
			+ " FROM C_Invoice i"
			+ " LEFT JOIN LATERAL (SELECT C_Period_ID FROM Fact_Acct WHERE AD_Table_ID = get_table_id('C_Invoice') AND Record_ID = i.C_Invoice_ID LIMIT 1) fa ON TRUE"
			+ " LEFT JOIN C_Period p ON p.C_Period_ID = fa.C_Period_ID"
			+ " WHERE i.C_Invoice_ID = ?";

	// month and the same month one year earlier, all derived from the invoice's DateAcct
	private static final String SQL_MONTH_DATES = "date_trunc('month', inv.DateAcct)::date,"
			+ " (date_trunc('month', inv.DateAcct) + interval '1 month' - interval '1 day')::date,"
			+ " (date_trunc('month', inv.DateAcct) - interval '1 year')::date,"
			+ " (date_trunc('month', inv.DateAcct) - interval '1 year' + interval '1 month' - interval '1 day')::date";

	private final C_Invoice_StepDefData invoiceTable;
	private final C_BPartner_StepDefData bpartnerTable;
	private final C_BP_Group_StepDefData bpGroupTable;
	private final M_Product_StepDefData productTable;

	/**
	 * Calls {@code report.umsatzreport_report_sub} for the accounting period of the invoice and checks the rows of the listed billing partners.
	 *
	 * <p>Expected table: required columns {@code C_BPartner_ID} and {@code Recipient_BPartner_ID} (empty = plain billing partner row);
	 * allowed value column: {@code SamePeriodSum}. Any other column fails the step up front. The match is one-to-one per row (see class Javadoc).</p>
	 *
	 * @param invoiceIdentifier  {@code C_Invoice} identifier; the invoice must be posted (the period is taken from its accounting facts)
	 * @param partnerIdentifier  {@code C_BPartner} identifier, or {@code -} for all partners
	 * @param groupIdentifier    {@code C_BP_Group} identifier, or {@code -} for all groups
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, C_BPartner_StepDefData, C_BP_Group_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then report.umsatzreport_report_sub for the period of invoice "invoiceA", partner "-", partner group "-" returns:
	 *   | C_BPartner_ID | Recipient_BPartner_ID | SamePeriodSum |
	 *   | bp1           |                       | 150.00        |
	 *   | bp1           | recipient1            | 50.00         |
	 * </pre>
	 */
	@Then("report.umsatzreport_report_sub for the period of invoice {string}, partner {string}, partner group {string} returns:")
	public void umsatzreport_report_sub(
			@NonNull final String invoiceIdentifier,
			@NonNull final String partnerIdentifier,
			@NonNull final String groupIdentifier,
			@NonNull final DataTable dataTable)
	{
		final I_C_Invoice invoice = getInvoice(invoiceIdentifier);
		final InvoicePeriod period = retrieveInvoicePeriod(invoice);
		final Integer partnerId = toBPartnerIdOrNull(partnerIdentifier);
		final Integer groupId = "-".equals(groupIdentifier) ? null : bpGroupTable.get(StepDefDataIdentifier.ofString(groupIdentifier)).getC_BP_Group_ID();

		final List<Map<String, Object>> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT * FROM report.umsatzreport_report_sub(?::numeric, 'Y', NULL, ?::numeric, ?::numeric, ?::numeric, NULL)",
				Arrays.<Object>asList(period.periodId, invoice.getAD_Org_ID(), partnerId, groupId),
				RevenueReport_StepDef::toRow);

		assertRows("report.umsatzreport_report_sub", "name", actualRows, dataTable);
	}

	/**
	 * Calls {@code report.umsatzliste_bpartner_report} for the calendar month of the invoice's accounting date (comparison: the same month one year earlier).
	 *
	 * <p>Expected table: required columns {@code C_BPartner_ID} and {@code Recipient_BPartner_ID} (empty = plain billing partner row);
	 * allowed value columns: {@code SamePeriodSum}, {@code SamePeriodQtySum}, {@code UnionOrder}, {@code M_Product_ID} (product name; empty = category/label row). Any other column fails the step up front. The match is one-to-one per row (see class Javadoc).</p>
	 *
	 * @param invoiceIdentifier {@code C_Invoice} identifier
	 * @param partnerIdentifier {@code C_BPartner} identifier, or {@code -} for all partners
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, C_BPartner_StepDefData, C_BP_Group_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then report.umsatzliste_bpartner_report for the month of invoice "invoiceA", partner "-" returns:
	 *   | C_BPartner_ID | Recipient_BPartner_ID | M_Product_ID | SamePeriodSum | UnionOrder |
	 *   | bp1           |                       | product1     | 150.00        | 1          |
	 * </pre>
	 */
	@Then("report.umsatzliste_bpartner_report for the month of invoice {string}, partner {string} returns:")
	public void umsatzliste_bpartner_report(
			@NonNull final String invoiceIdentifier,
			@NonNull final String partnerIdentifier,
			@NonNull final DataTable dataTable)
	{
		final I_C_Invoice invoice = getInvoice(invoiceIdentifier);
		final Integer partnerId = toBPartnerIdOrNull(partnerIdentifier);

		final List<Map<String, Object>> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT r.* FROM C_Invoice inv,"
						+ " LATERAL report.umsatzliste_bpartner_report(" + SQL_MONTH_DATES + ", 'Y', ?::numeric, NULL, NULL, NULL, NULL, inv.AD_Org_ID, 'de_DE', NULL, NULL) r"
						+ " WHERE inv.C_Invoice_ID = ?",
				Arrays.<Object>asList(partnerId, invoice.getC_Invoice_ID()),
				RevenueReport_StepDef::toRow);

		assertRows("report.umsatzliste_bpartner_report", "bp_name", actualRows, dataTable);
	}

	/**
	 * Calls {@code report.umsatzreport_week_report_sub} for the ISO week of the invoice's accounting date (base year = the C_Year of the ISO week-year of that date, comparison = the same ISO week of the previous ISO year).
	 *
	 * <p>Expected table: required columns {@code C_BPartner_ID} and {@code Recipient_BPartner_ID} (empty = plain billing partner row);
	 * allowed value columns: {@code base_week_sum}. Any other column fails the step up front. The match is one-to-one per row (see class Javadoc).</p>
	 *
	 * @param invoiceIdentifier {@code C_Invoice} identifier; the invoice must be posted
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, C_BPartner_StepDefData, C_BP_Group_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then report.umsatzreport_week_report_sub for the week of invoice "invoiceA" returns:
	 *   | C_BPartner_ID | Recipient_BPartner_ID | base_week_sum |
	 *   | bp1           |                       | 150.00        |
	 * </pre>
	 */
	@Then("report.umsatzreport_week_report_sub for the week of invoice {string} returns:")
	public void umsatzreport_week_report_sub(
			@NonNull final String invoiceIdentifier,
			@NonNull final DataTable dataTable)
	{
		final I_C_Invoice invoice = getInvoice(invoiceIdentifier);
		final InvoicePeriod period = retrieveInvoicePeriod(invoice);

		final List<Map<String, Object>> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT * FROM report.umsatzreport_week_report_sub(?::numeric, ?::int, ?::numeric, ?::int, 'Y', NULL, ?::numeric)",
				Arrays.<Object>asList(period.baseYearId, period.week, period.compYearId, period.week, invoice.getAD_Org_ID()),
				RevenueReport_StepDef::toRow);

		assertRows("report.umsatzreport_week_report_sub", "name", actualRows, dataTable);
	}

	/**
	 * Calls {@code report.umsatzliste_report_details} for the calendar month of the invoice's accounting date.
	 *
	 * <p>Expected table: required columns {@code C_BPartner_ID} and {@code Recipient_BPartner_ID} (empty = plain billing partner row);
	 * allowed value columns: {@code TotalInvoiced}, {@code delivery_bp_name} (partner identifier; empty = NULL). Any other column fails the step up front. The match is one-to-one per row (see class Javadoc).</p>
	 *
	 * @param invoiceIdentifier {@code C_Invoice} identifier
	 * @param partnerIdentifier {@code C_BPartner} identifier, or {@code -} for all partners
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, C_BPartner_StepDefData, C_BP_Group_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then report.umsatzliste_report_details for the month of invoice "invoiceA", partner "bp1" returns:
	 *   | C_BPartner_ID | Recipient_BPartner_ID | TotalInvoiced | delivery_bp_name |
	 *   | bp1           |                       | 150.00        |                  |
	 *   | bp1           | recipient1            | 50.00         | recipient1       |
	 * </pre>
	 */
	@Then("report.umsatzliste_report_details for the month of invoice {string}, partner {string} returns:")
	public void umsatzliste_report_details(
			@NonNull final String invoiceIdentifier,
			@NonNull final String partnerIdentifier,
			@NonNull final DataTable dataTable)
	{
		final I_C_Invoice invoice = getInvoice(invoiceIdentifier);
		final Integer partnerId = toBPartnerIdOrNull(partnerIdentifier);

		final List<Map<String, Object>> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT r.* FROM C_Invoice inv,"
						+ " LATERAL report.umsatzliste_report_details(?::numeric,"
						+ " date_trunc('month', inv.DateAcct)::date,"
						+ " (date_trunc('month', inv.DateAcct) + interval '1 month' - interval '1 day')::date,"
						+ " 'Y', inv.AD_Org_ID) r"
						+ " WHERE inv.C_Invoice_ID = ?",
				Arrays.<Object>asList(partnerId, invoice.getC_Invoice_ID()),
				RevenueReport_StepDef::toRow);

		assertRows("report.umsatzliste_report_details", "bp_name", actualRows, dataTable);
	}

	private void assertRows(
			@NonNull final String function,
			@NonNull final String labelColumn,
			@NonNull final List<Map<String, Object>> actualRows,
			@NonNull final DataTable dataTable)
	{
		final Map<String, String> canonicalByLower = new HashMap<>();
		canonicalByLower.put(COLUMN_C_BPartner_ID.toLowerCase(), COLUMN_C_BPartner_ID);
		canonicalByLower.put(COLUMN_Recipient_BPartner_ID.toLowerCase(), COLUMN_Recipient_BPartner_ID);
		final List<String> valueColumns = VALUE_COLUMNS_BY_FUNCTION.get(function);
		valueColumns.forEach(c -> canonicalByLower.put(c.toLowerCase(), c));

		final List<String> allowedColumns = new ArrayList<>(Arrays.asList(COLUMN_C_BPartner_ID, COLUMN_Recipient_BPartner_ID));
		allowedColumns.addAll(valueColumns);
		for (final String column : dataTable.row(0))
		{
			if (!canonicalByLower.containsKey(column.toLowerCase()))
			{
				throw new AssertionError(function + ": column '" + column + "' is not allowed in the expected table; allowed columns for this function: " + allowedColumns);
			}
		}
		for (final String required : Arrays.asList(COLUMN_C_BPartner_ID, COLUMN_Recipient_BPartner_ID))
		{
			if (dataTable.row(0).stream().noneMatch(required::equalsIgnoreCase))
			{
				throw new AssertionError("Expected table needs the column " + required);
			}
		}

		final List<Map<String, String>> expectedRows = new ArrayList<>();
		for (final Map<String, String> raw : dataTable.asMaps(String.class, String.class))
		{
			final Map<String, String> expected = new LinkedHashMap<>();
			raw.forEach((k, v) -> expected.put(canonicalByLower.get(k.toLowerCase()), v));
			expectedRows.add(expected);
		}

		// scope: rows of the billing partners of the table, identified by the label prefix
		final List<String> scopePrefixes = expectedRows.stream()
				.map(row -> labelPrefix(getBPartnerName(row.get(COLUMN_C_BPartner_ID))))
				.distinct()
				.collect(Collectors.toList());
		final List<Map<String, Object>> scopeRows = actualRows.stream()
				.filter(row -> {
					final Object label = row.get(labelColumn.toLowerCase());
					return label != null && scopePrefixes.stream().anyMatch(prefix -> label.toString().startsWith(prefix));
				})
				.collect(Collectors.toList());

		if (scopePrefixes.isEmpty())
		{
			throw new AssertionError(function + ": the expected table has no rows");
		}
		final List<String> failures = new ArrayList<>();
		if (scopeRows.isEmpty())
		{
			failures.add("no row of " + function + " starts with any of the label prefixes " + scopePrefixes + " (" + actualRows.size() + " row(s) returned in total)");
		}
		if (scopeRows.size() != expectedRows.size())
		{
			failures.add("expected " + expectedRows.size() + " row(s) but " + function + " returned " + scopeRows.size() + " row(s) for the partner(s) of the table");
		}

		final List<Map<String, Object>> unconsumedRows = new ArrayList<>(scopeRows);
		for (final Map<String, String> expected : expectedRows)
		{
			final String billingName = getBPartnerName(expected.get(COLUMN_C_BPartner_ID));
			final String recipientIdentifier = blankToNull(expected.get(COLUMN_Recipient_BPartner_ID));
			final String recipientName = recipientIdentifier == null ? null : getBPartnerName(recipientIdentifier);
			final String expectedLabel = expectedLabel(billingName, recipientName);
			final String rowDescription = "Row " + expected.get(COLUMN_C_BPartner_ID) + " / " + (recipientIdentifier == null ? "-" : recipientIdentifier) + " (label <" + expectedLabel + ">): ";

			final List<Map<String, Object>> candidates = unconsumedRows.stream()
					.filter(row -> expectedLabel.equals(row.get(labelColumn.toLowerCase())))
					.filter(row -> productMatches(expected, row))
					.filter(row -> unionOrderMatches(expected, row))
					.collect(Collectors.toList());
			if (candidates.isEmpty())
			{
				failures.add(rowDescription + "no (further) matching row found");
				continue;
			}

			// one-to-one: the row is consumed; prefer the candidate whose value columns all match
			final Map<String, Object> actual = candidates.stream()
					.filter(candidate -> {
						final List<String> probe = new ArrayList<>();
						compareValueCells(probe, rowDescription, expected, candidate);
						return probe.isEmpty();
					})
					.findFirst()
					.orElse(candidates.get(0));
			unconsumedRows.remove(actual);
			compareValueCells(failures, rowDescription, expected, actual);
		}

		if (!unconsumedRows.isEmpty())
		{
			failures.add(unconsumedRows.size() + " returned row(s) not matched by any expected row:"
					+ unconsumedRows.stream().map(RevenueReport_StepDef::describeRow).map(s -> "\n    " + s).collect(Collectors.joining()));
		}

		if (!failures.isEmpty())
		{
			throw new AssertionError(function + ":\n  " + String.join("\n  ", failures)
					+ "\nRows returned for the partner(s) " + scopePrefixes + " (" + scopeRows.size() + " of " + actualRows.size() + " row(s) returned in total):"
					+ scopeRows.stream().map(RevenueReport_StepDef::describeRow).map(s -> "\n  " + s).collect(Collectors.joining()));
		}
	}

	private void compareValueCells(
			@NonNull final List<String> failures,
			@NonNull final String rowDescription,
			@NonNull final Map<String, String> expected,
			@NonNull final Map<String, Object> actual)
	{
		for (final Map.Entry<String, String> e : expected.entrySet())
		{
			final String column = e.getKey();
			if (COLUMN_C_BPartner_ID.equals(column) || COLUMN_Recipient_BPartner_ID.equals(column)
					|| COLUMN_M_Product_ID.equals(column) || COLUMN_UnionOrder.equals(column))
			{
				continue;
			}
			compareCell(failures, rowDescription, column, e.getValue(), actual);
		}
	}

	private boolean productMatches(@NonNull final Map<String, String> expected, @NonNull final Map<String, Object> actual)
	{
		if (!expected.containsKey(COLUMN_M_Product_ID))
		{
			return true;
		}
		final String productIdentifier = blankToNull(expected.get(COLUMN_M_Product_ID));
		final Object actualName = actual.get("p_name");
		if (productIdentifier == null)
		{
			return actualName == null;
		}
		return productTable.get(StepDefDataIdentifier.ofString(productIdentifier)).getName().equals(actualName);
	}

	private static boolean unionOrderMatches(@NonNull final Map<String, String> expected, @NonNull final Map<String, Object> actual)
	{
		final String expectedUnionOrder = blankToNull(expected.get(COLUMN_UnionOrder));
		if (expectedUnionOrder == null)
		{
			return true;
		}
		final Object actualUnionOrder = actual.get(COLUMN_UnionOrder.toLowerCase());
		return actualUnionOrder instanceof BigDecimal && new BigDecimal(expectedUnionOrder.trim()).compareTo((BigDecimal)actualUnionOrder) == 0;
	}

	private void compareCell(
			@NonNull final List<String> failures,
			@NonNull final String rowDescription,
			@NonNull final String column,
			@Nullable final String expectedRaw,
			@NonNull final Map<String, Object> actualRow)
	{
		final String key = column.toLowerCase();
		if (!actualRow.containsKey(key))
		{
			failures.add(rowDescription + "the function does not return the column " + column);
			return;
		}
		final Object actual = actualRow.get(key);
		final String prefix = rowDescription + "column " + column + ": ";
		final String expectedValue = blankToNull(expectedRaw);

		if (COLUMN_delivery_bp_name.equals(column))
		{
			// expected = identifier of the recipient partner; its name is printed as it is
			final String expectedName = expectedValue == null ? null : getBPartnerName(expectedValue);
			if (expectedName == null ? actual != null : !expectedName.equals(actual))
			{
				failures.add(prefix + "expected <" + expectedName + "> but was <" + actual + ">");
			}
			return;
		}

		if (expectedValue == null)
		{
			if (actual != null)
			{
				failures.add(prefix + "expected NULL but was <" + actual + ">");
			}
			return;
		}
		if (actual == null)
		{
			failures.add(prefix + "expected <" + expectedValue + "> but was NULL");
			return;
		}
		final BigDecimal expectedNumber;
		try
		{
			expectedNumber = new BigDecimal(expectedValue.trim());
		}
		catch (final NumberFormatException ex)
		{
			failures.add(prefix + "expected value <" + expectedValue + "> is not a number");
			return;
		}
		if (!(actual instanceof BigDecimal) || expectedNumber.compareTo((BigDecimal)actual) != 0)
		{
			failures.add(prefix + "expected <" + expectedValue + "> but was <" + actual + ">");
		}
	}

	private static String describeRow(@NonNull final Map<String, Object> row)
	{
		final StringBuilder sb = new StringBuilder();
		for (final String column : Arrays.asList("name", "bp_name", "p_name", "unionorder", "sameperiodsum", "sameperiodqtysum", "base_week_sum", "totalinvoiced", "delivery_bp_name"))
		{
			if (row.containsKey(column))
			{
				sb.append(sb.length() == 0 ? "" : ", ").append(column).append("=<").append(row.get(column)).append(">");
			}
		}
		return sb.toString();
	}

	private static String expectedLabel(@NonNull final String billingName, @Nullable final String recipientName)
	{
		return DB.getSQLValueStringEx(
				ITrx.TRXNAME_None,
				"SELECT report._merge_bp_name(?::text, ?::text)",
				billingName, recipientName);
	}

	private static String labelPrefix(@NonNull final String billingName)
	{
		return billingName.length() <= LABEL_PREFIX_LENGTH ? billingName : billingName.substring(0, LABEL_PREFIX_LENGTH);
	}

	private String getBPartnerName(@Nullable final String bpartnerIdentifier)
	{
		if (blankToNull(bpartnerIdentifier) == null)
		{
			throw new AssertionError("The column " + COLUMN_C_BPartner_ID + " must not be empty");
		}
		final I_C_BPartner bpartner = bpartnerTable.get(StepDefDataIdentifier.ofString(bpartnerIdentifier));
		return bpartner.getName();
	}

	@Nullable
	private Integer toBPartnerIdOrNull(@NonNull final String partnerIdentifier)
	{
		return "-".equals(partnerIdentifier) ? null : bpartnerTable.get(StepDefDataIdentifier.ofString(partnerIdentifier)).getC_BPartner_ID();
	}

	private I_C_Invoice getInvoice(@NonNull final String invoiceIdentifier)
	{
		return invoiceTable.get(StepDefDataIdentifier.ofString(invoiceIdentifier));
	}

	private static InvoicePeriod retrieveInvoicePeriod(@NonNull final I_C_Invoice invoice)
	{
		final List<InvoicePeriod> periods = DB.retrieveRowsOutOfTrx(
				SQL_INVOICE_PERIOD,
				Collections.<Object>singletonList(invoice.getC_Invoice_ID()),
				rs -> {
					final int periodId = rs.getInt("c_period_id");
					final boolean hasPeriod = !rs.wasNull();
					final int baseYearId = rs.getInt("base_year_id");
					final boolean hasBaseYear = !rs.wasNull();
					final int compYearId = rs.getInt("comp_year_id");
					final boolean hasCompYear = !rs.wasNull();
					return new InvoicePeriod(hasPeriod ? periodId : -1, hasBaseYear ? baseYearId : -1, hasCompYear ? compYearId : -1, rs.getInt("week"), rs.getInt("iso_year"));
				});
		if (periods.isEmpty() || periods.get(0).periodId <= 0)
		{
			throw new AssertionError("C_Invoice_ID=" + invoice.getC_Invoice_ID() + " has no accounting facts (Fact_Acct), so its period is unknown - the invoice is not posted");
		}
		final InvoicePeriod period = periods.get(0);
		if (period.baseYearId <= 0 || period.compYearId <= 0)
		{
			throw new AssertionError("C_Invoice_ID=" + invoice.getC_Invoice_ID() + ": no C_Year with fiscal year " + period.isoYear + " (found: " + (period.baseYearId > 0)
					+ ") or " + (period.isoYear - 1) + " (found: " + (period.compYearId > 0) + ") in the calendar of its period");
		}
		return period;
	}

	@Nullable
	private static String blankToNull(@Nullable final String value)
	{
		return value == null || value.trim().isEmpty() ? null : value.trim();
	}

	/** Reads all columns; integer columns become BigDecimal too, so numeric comparison is uniform. Keys are lower-case. */
	private static Map<String, Object> toRow(final ResultSet rs) throws SQLException
	{
		final Map<String, Object> row = new TreeMap<>();
		final java.sql.ResultSetMetaData md = rs.getMetaData();
		for (int i = 1; i <= md.getColumnCount(); i++)
		{
			final Object value = rs.getObject(i);
			row.put(md.getColumnLabel(i).toLowerCase(), value instanceof Number && !(value instanceof BigDecimal) ? rs.getBigDecimal(i) : value);
		}
		return row;
	}

	@RequiredArgsConstructor
	private static final class InvoicePeriod
	{
		private final int periodId;
		private final int baseYearId;
		private final int compYearId;
		private final int week;
		private final int isoYear;
	}
}
