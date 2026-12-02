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

	/** Value columns (besides the identifier columns), in their canonical spelling. */
	private static final List<String> VALUE_COLUMNS = Arrays.asList(
			"SamePeriodSum", "SamePeriodQtySum", COLUMN_UnionOrder, COLUMN_M_Product_ID, "base_week_sum", "TotalInvoiced", COLUMN_delivery_bp_name);

	private static final String SQL_INVOICE_PERIOD = "SELECT fa.C_Period_ID AS c_period_id, p.C_Year_ID AS c_year_id, i.AD_Org_ID AS ad_org_id,"
			+ " EXTRACT(WEEK FROM i.DateAcct)::int AS week"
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
	 * Calls {@code report.umsatzreport_week_report_sub} for the ISO week of the invoice's accounting date (base year = year of the invoice's period, comparison week = week before).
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
				Arrays.<Object>asList(period.yearId, period.week, period.yearId, period.week - 1, invoice.getAD_Org_ID()),
				RevenueReport_StepDef::toRow);

		assertRows("report.umsatzreport_week_report_sub", "name", actualRows, dataTable);
	}

	/**
	 * Calls {@code report.umsatzliste_report_details} for the calendar month of the invoice's accounting date.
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
		VALUE_COLUMNS.forEach(c -> canonicalByLower.put(c.toLowerCase(), c));

		final List<String> allowedColumns = new ArrayList<>(Arrays.asList(COLUMN_C_BPartner_ID, COLUMN_Recipient_BPartner_ID));
		allowedColumns.addAll(VALUE_COLUMNS);
		for (final String column : dataTable.row(0))
		{
			if (!canonicalByLower.containsKey(column.toLowerCase()))
			{
				throw new AssertionError("Unknown column '" + column + "' in expected table; allowed: " + allowedColumns);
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

		final List<String> failures = new ArrayList<>();
		if (scopeRows.size() != expectedRows.size())
		{
			failures.add("expected " + expectedRows.size() + " row(s) but " + function + " returned " + scopeRows.size() + " row(s) for the partner(s) of the table");
		}

		for (final Map<String, String> expected : expectedRows)
		{
			final String billingName = getBPartnerName(expected.get(COLUMN_C_BPartner_ID));
			final String recipientIdentifier = blankToNull(expected.get(COLUMN_Recipient_BPartner_ID));
			final String recipientName = recipientIdentifier == null ? null : getBPartnerName(recipientIdentifier);
			final String expectedLabel = expectedLabel(billingName, recipientName);
			final String rowDescription = "Row " + expected.get(COLUMN_C_BPartner_ID) + " / " + (recipientIdentifier == null ? "-" : recipientIdentifier) + " (label <" + expectedLabel + ">): ";

			final List<Map<String, Object>> candidates = scopeRows.stream()
					.filter(row -> expectedLabel.equals(row.get(labelColumn.toLowerCase())))
					.filter(row -> productMatches(expected, row))
					.filter(row -> unionOrderMatches(expected, row))
					.collect(Collectors.toList());
			if (candidates.size() != 1)
			{
				failures.add(rowDescription + "expected exactly one matching row but found " + candidates.size());
				continue;
			}

			final Map<String, Object> actual = candidates.get(0);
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

		if (!failures.isEmpty())
		{
			throw new AssertionError(function + ":\n  " + String.join("\n  ", failures)
					+ "\nRows returned for the partner(s) " + scopePrefixes + " (" + scopeRows.size() + "):"
					+ scopeRows.stream().map(RevenueReport_StepDef::describeRow).map(s -> "\n  " + s).collect(Collectors.joining()));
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
					return new InvoicePeriod(rs.wasNull() ? -1 : periodId, rs.getInt("c_year_id"), rs.getInt("week"));
				});
		if (periods.isEmpty() || periods.get(0).periodId <= 0)
		{
			throw new AssertionError("C_Invoice_ID=" + invoice.getC_Invoice_ID() + " has no accounting facts (Fact_Acct), so its period is unknown - the invoice is not posted");
		}
		return periods.get(0);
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
		private final int yearId;
		private final int week;
	}
}
