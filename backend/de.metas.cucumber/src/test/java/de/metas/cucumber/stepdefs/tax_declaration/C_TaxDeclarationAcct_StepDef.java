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

package de.metas.cucumber.stepdefs.tax_declaration;

import de.metas.acct.tax.TaxDeclarationId;
import de.metas.acct.vatcode.VATCode;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.tax.C_VAT_Code_StepDefData;
import de.metas.cucumber.stepdefs.util.IdentifiersResolver;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_C_TaxDeclaration;
import org.compiere.model.I_C_TaxDeclarationAcct;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@RequiredArgsConstructor
public class C_TaxDeclarationAcct_StepDef
{
	@NonNull private final C_TaxDeclaration_StepDefData taxDeclarationTable;
	@NonNull private final C_VAT_Code_StepDefData vatCodeTable;
	@NonNull private final IdentifiersResolver identifiersResolver;
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IADTableDAO adTableDAO = Services.get(IADTableDAO.class);

	/** a record ID that no document has (IDs stay far below it) */
	private static final int NOT_EXISTING_RECORD_ID = 2_000_000_000;

	/**
	 * Assert that {@link I_C_TaxDeclarationAcct} contains rows for the given documents with correct fields.
	 * Other rows in the snapshot (for documents not listed in the DataTable) are ignored.
	 *
	 * <p>The build function inserts <b>one snapshot row per Fact_Acct row</b>, so a single document
	 * (AD_Table_ID + Record_ID) can produce multiple Acct rows (e.g. Net leg + Tax leg of the same
	 * invoice). Each DataTable row asserts exactly one Acct row matched by (VATCode, AmountType,
	 * Amount) on the document.
	 *
	 * <p><b>Required DataTable columns:</b>
	 * <ul>
	 *   <li>{@code Record_ID} — document identifier; resolved via
	 *       {@link IdentifiersResolver#getTableRecordReference(StepDefDataIdentifier)} to get
	 *       {@code AD_Table_ID + Record_ID}</li>
	 *   <li>{@code VATCode} — expected VATCode string (e.g. {@code sales19})</li>
	 *   <li>{@code AmountType} — expected AmountType value ({@code T} or {@code N})</li>
	 *   <li>{@code Amount} — expected Amount (AmtAcctDr - AmtAcctCr), e.g. {@code -190}</li>
	 * </ul>
	 *
	 * <p><b>Example:</b>
	 * <pre>{@code
	 * Then the C_TaxDeclarationAcct for declaration 'td1' contains entries for documents:
	 *   | Record_ID | VATCode  | AmountType | Amount |
	 *   | invoice   | sales19  | N          | -1000  |
	 *   | invoice   | sales19  | T          | -190   |
	 * }</pre>
	 */
	@Then("the C_TaxDeclarationAcct for declaration {string} contains entries for documents:")
	public void c_tax_declaration_acct_contains_entries(
			@NonNull final String declarationIdentifier,
			@NonNull final DataTable dataTable)
	{
		final I_C_TaxDeclaration decl = taxDeclarationTable.get(StepDefDataIdentifier.ofString(declarationIdentifier));
		final TaxDeclarationId declId = TaxDeclarationId.ofRepoId(decl.getC_TaxDeclaration_ID());

		final SoftAssertions softly = new SoftAssertions();

		DataTableRows.of(dataTable).forEach(row -> assertAcctRow(row, declId, softly));

		softly.assertAll();
	}

	/**
	 * Asserts the total number of snapshot rows of the declaration that reference the given document, so a row that must not be there fails the scenario
	 * ({@code contains entries for documents} ignores rows that are not listed).
	 *
	 * <pre>{@code
	 * Then the C_TaxDeclarationAcct for declaration 'td1' has 2 entries for document kb
	 * }</pre>
	 */
	@Then("the C_TaxDeclarationAcct for declaration {string} has {int} entries for document {word}")
	public void c_tax_declaration_acct_has_entry_count(
			@NonNull final String declarationIdentifier,
			final int expectedCount,
			@NonNull final String documentIdentifier)
	{
		final I_C_TaxDeclaration decl = taxDeclarationTable.get(StepDefDataIdentifier.ofString(declarationIdentifier));
		final TableRecordReference ref = identifiersResolver.getTableRecordReference(StepDefDataIdentifier.ofString(documentIdentifier));

		final int count = queryBL.createQueryBuilder(I_C_TaxDeclarationAcct.class)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_C_TaxDeclaration_ID, decl.getC_TaxDeclaration_ID())
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_AD_Table_ID, adTableDAO.retrieveAdTableId(ref.getTableName()).getRepoId())
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_Record_ID, ref.getRecord_ID())
				.create()
				.count();

		assertThat(count)
				.as("C_TaxDeclarationAcct rows of declaration %s for document %s", declarationIdentifier, documentIdentifier)
				.isEqualTo(expectedCount);
	}

	/**
	 * Makes the snapshot rows of the declaration that reference the given document point to a document that no longer exists.
	 *
	 * <p>Stands in for a source document that was removed after the declaration was built (e.g. data cleanup or archive).
	 * Documents that were posted cannot be deleted through the application, so there is no user path to this state;
	 * the snapshot row itself (VAT code, amount type, amount) is left untouched.
	 *
	 * <pre>{@code
	 * When the source document "invoice" of tax declaration "td1" no longer exists
	 * }</pre>
	 */
	@When("the source document {string} of tax declaration {string} no longer exists")
	public void source_document_no_longer_exists(
			@NonNull final String documentIdentifier,
			@NonNull final String declarationIdentifier)
	{
		final I_C_TaxDeclaration decl = taxDeclarationTable.get(StepDefDataIdentifier.ofString(declarationIdentifier));
		final TableRecordReference ref = identifiersResolver.getTableRecordReference(StepDefDataIdentifier.ofString(documentIdentifier));
		final int adTableId = adTableDAO.retrieveAdTableId(ref.getTableName()).getRepoId();

		final int updatedCount = queryBL.createQueryBuilder(I_C_TaxDeclarationAcct.class)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_C_TaxDeclaration_ID, decl.getC_TaxDeclaration_ID())
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_AD_Table_ID, adTableId)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_Record_ID, ref.getRecord_ID())
				.create()
				.updateDirectly()
				.addSetColumnValue(I_C_TaxDeclarationAcct.COLUMNNAME_Record_ID, NOT_EXISTING_RECORD_ID)
				.execute();
		assertThat(updatedCount)
				.as("snapshot rows of declaration %s referencing %s", declarationIdentifier, documentIdentifier)
				.isGreaterThan(0);
	}

	private void assertAcctRow(
			@NonNull final DataTableRow row,
			@NonNull final TaxDeclarationId declId,
			@NonNull final SoftAssertions softly)
	{
		final StepDefDataIdentifier docIdentifier = row.getAsIdentifier("Record_ID");
		final TableRecordReference ref = identifiersResolver.getTableRecordReference(docIdentifier);

		final int adTableId = adTableDAO.retrieveAdTableId(ref.getTableName()).getRepoId();
		final int recordId = ref.getRecord_ID();

		// VATCode column carries a step-def identifier (e.g. `sales19`) — resolve it
		// to the actual C_VAT_Code.VATCode string (a random UUID prefix generated by
		// C_VAT_Code_StepDef.createVATCode).
		final VATCode vatCode = vatCodeTable.get(row.getAsIdentifier("VATCode"));
		final String expectedVatCode = vatCode.getCode();
		final String expectedAmountType = row.getAsString("AmountType");
		final BigDecimal expectedAmount = new BigDecimal(row.getAsString("Amount"));

		// A document can produce multiple Acct rows (e.g. Net leg + Tax leg). Match by (VATCode, AmountType).
		final List<I_C_TaxDeclarationAcct> candidates = queryBL.createQueryBuilder(I_C_TaxDeclarationAcct.class)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_C_TaxDeclaration_ID, declId)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_AD_Table_ID, adTableId)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_Record_ID, recordId)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_VATCode, expectedVatCode)
				.addEqualsFilter(I_C_TaxDeclarationAcct.COLUMNNAME_AmountType, expectedAmountType)
				.create()
				.list(I_C_TaxDeclarationAcct.class);

		final String context = "C_TaxDeclarationAcct for declaration=" + declId.getRepoId()
				+ ", document=" + ref.getTableName() + "/" + recordId
				+ ", VATCode=" + expectedVatCode
				+ ", AmountType=" + expectedAmountType;

		softly.assertThat(candidates)
				.as(context + ": exactly one row must match")
				.hasSize(1);

		if (candidates.size() != 1)
		{
			return;
		}

		final I_C_TaxDeclarationAcct acctRow = candidates.get(0);

		softly.assertThat(acctRow.getAmount())
				.as(context + ": Amount")
				.isEqualByComparingTo(expectedAmount);
	}
}
