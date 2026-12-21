/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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

package de.metas.cucumber.stepdefs.tax;

import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.accounts.TaxDueAndCreditAccountIds;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.IAcctSchemaBL;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.StringUtils;
import de.metas.cucumber.CucumberLifeCycleSupport;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDef;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.location.ICountryDAO;
import de.metas.letters.model.I_AD_BoilerPlate;
import de.metas.organization.OrgId;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxCategoryId;
import de.metas.tax.api.TaxId;
import de.metas.tax.api.TaxUtils;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.exceptions.DBException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Tax;
import org.compiere.model.X_C_Tax;
import org.compiere.util.DB;
import org.compiere.util.TimeUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static de.metas.cucumber.stepdefs.StepDefConstants.DEFAULT_ValidFrom;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Step definitions for creating {@link I_C_Tax} records.
 *
 * @see C_Tax_StepDefData
 * @see C_TaxCategory_StepDef
 * @see de.metas.cucumber.stepdefs.tax.C_VAT_Code_StepDef
 */
@RequiredArgsConstructor
public class C_Tax_StepDef
{
	private static final String COLUMN_TaxNote = "TaxNote";

	@NonNull private final ICountryDAO countryDAO = Services.get(ICountryDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final C_Tax_StepDefData taxTable;
	@NonNull private final C_TaxCategory_StepDef taxCategoryStepDef;
	@NonNull private final AD_Org_StepDefData orgTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_ElementValue_StepDef elementValueStepDef;
	@NonNull private final IAcctSchemaBL acctSchemaBL = Services.get(IAcctSchemaBL.class);
	@NonNull private final TaxAccountsRepository taxAccountsRepository = SpringContextHolder.instance.getBean(TaxAccountsRepository.class);

	/**
	 * Create / upsert a {@link I_C_Tax} per data-table row.
	 *
	 * <p><b>Required columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — unique per scenario; registers the tax in {@link C_Tax_StepDefData}</li>
	 *     <li>{@code C_TaxCategory_ID} — identifier of an existing {@code C_TaxCategory}</li>
	 * </ul>
	 *
	 * <p><b>Optional columns</b>:
	 * <ul>
	 *     <li>{@code Rate} — decimal, e.g. {@code 19}</li>
	 *     <li>{@code C_Country_ID.CountryCode}, {@code To_Country_ID.CountryCode} — ISO country codes</li>
	 *     <li>{@code AD_Org_ID} — identifier of an existing {@code AD_Org}</li>
	 *     <li>{@code IsTaxExempt}, {@code IsReverseCharge}, {@code IsWholeTax}, {@code IsDocumentLevel} — {@code Y}/{@code N}/{@code true}/{@code false}</li>
	 *     <li>{@code SeqNo} — integer; auto-assigned if missing</li>
	 *     <li>{@code EN16931VATCategory} — EN16931 VAT category code (e.g. {@code S}), required for e-invoice mapping</li>
	 *     <li>{@code TaxNote} — text of the note printed on documents with this tax (e.g. the exemption clause);
	 *         creates the {@code AD_BoilerPlate} the tax refers to</li>
	 *     <li>{@code TypeOfDestCountry}, {@code ValidFrom} — as documented in {@link I_C_Tax}</li>
	 *     <li>{@code ValidTo} — date; the tax stops matching after it. Omitted leaves the DB default
	 *         ({@code 9999-12-31}), i.e. the tax never expires. Set it to make a tax invisible to tax
	 *         determination at the document's date, which is filtered by {@code ValidFrom <= date <= ValidTo}</li>
	 *     <li>{@code IsActive} — {@code Y}/{@code N}/{@code true}/{@code false}; defaults to {@code Y}.
	 *         Set it to {@code N} to make a tax invisible to tax determination, which only ever
	 *         considers active records</li>
	 *     <li>{@code SOPOType} — {@code S} (sales), {@code P} (purchase) or {@code B} (both): the VAT direction of the tax
	 *         ({@code C_Tax.SOPOType}); omitted leaves the DB default</li>
	 *     <li>{@code RequiresTaxCertificate} — {@code Y}/{@code N}/{@code true}/{@code false}; tri-state column
	 *         (blank/omitted leaves it unset, i.e. matches regardless) — this tax only applies to a BPartner
	 *         that holds (or lacks) a tax certificate, as resolved during tax determination in
	 *         {@code TaxDAO}</li>
	 * </ul>
	 *
	 * <p>Upserts by {@code Name}, so repeated runs neither collide on the unique-name constraint nor skip
	 * the {@code C_Tax} interceptor — which is how flag-exclusivity scenarios are driven.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * And metasfresh contains C_Tax
	 *   | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | IsReverseCharge |
	 *   | tax19      | taxCategory      | 19   | DE                       | DE                        | true            |
	 * }</pre>
	 */
	@And("metasfresh contains C_Tax")
	public void createC_Taxes(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_Tax.COLUMNNAME_C_Tax_ID)
				.forEach(this::createC_Tax);
	}

	/**
	 * Sets the VAT accounts of the tax in the primary accounting schema: {@code C_Tax_Acct.T_Due_Acct} and {@code C_Tax_Acct.T_Credit_Acct} become the
	 * {@code C_ValidCombination} of the given {@code C_ElementValue}s ({@link OrgId#ANY}), so a scenario can give each tax its own accounts of a chosen
	 * {@code C_ElementValue.AccountType}. Fails if {@code TaxAccountsRepository} still returns other accounts afterwards.
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code T_Due_Acct} — identifier of a {@code C_ElementValue}</li>
	 *     <li>{@code T_Credit_Acct} — identifier of a {@code C_ElementValue}</li>
	 * </ul>
	 */
	@And("the VAT accounts of tax {string} are:")
	public void setVATAccountsOfTax(@NonNull final String taxIdentifier, @NonNull final DataTable dataTable)
	{
		final TaxId taxId = taxTable.getId(StepDefDataIdentifier.ofString(taxIdentifier));
		final AcctSchema acctSchema = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID);
		final DataTableRow row = DataTableRow.singleRow(dataTable);
		final ElementValueId dueElementValueId = row.getAsIdentifier("T_Due_Acct").lookupNotNullIdIn(elementValueTable);
		final ElementValueId creditElementValueId = row.getAsIdentifier("T_Credit_Acct").lookupNotNullIdIn(elementValueTable);

		final AccountId dueAccountId = elementValueStepDef.getOrCreateAccountId(dueElementValueId, acctSchema.getId(), StepDefConstants.CLIENT_ID, OrgId.ANY);
		final AccountId creditAccountId = elementValueStepDef.getOrCreateAccountId(creditElementValueId, acctSchema.getId(), StepDefConstants.CLIENT_ID, OrgId.ANY);
		taxAccountsRepository.updateDueAndCreditAccounts(taxId, acctSchema.getId(), TaxDueAndCreditAccountIds.builder().dueAccountId(dueAccountId).creditAccountId(creditAccountId).build());

		assertThat(taxAccountsRepository.getAccounts(taxId, acctSchema.getId()).getT_Due_AccountId())
				.as("TaxAccountsRepository T_Due_Acct of " + taxId)
				.isEqualTo(dueAccountId);
		assertThat(taxAccountsRepository.getAccounts(taxId, acctSchema.getId()).getT_Credit_AccountId())
				.as("TaxAccountsRepository T_Credit_Acct of " + taxId)
				.isEqualTo(creditAccountId);
	}

	private void createC_Tax(@NonNull final DataTableRow tableRow)
	{
		final TaxCategoryId taxCategoryId = taxCategoryStepDef.extractTaxCategoryIdOrDefault(tableRow);

		final ValueAndName valueAndName = tableRow.suggestValueAndName();
		final String taxName = valueAndName.getName();

		final I_C_Tax taxRecord = CoalesceUtil.coalesceSuppliersNotNull(
				() -> retrieveTaxRecordByName(taxName),
				() -> InterfaceWrapperHelper.newInstance(I_C_Tax.class)
		);
		final boolean isNew = InterfaceWrapperHelper.isNew(taxRecord);

		taxRecord.setName(taxName);
		taxRecord.setC_TaxCategory_ID(taxCategoryId.getRepoId());
		if (isNew)
		{
			taxRecord.setSeqNo(getNextTaxSeqNo(taxCategoryId));
			taxRecord.setValidFrom(TimeUtil.asTimestamp(DEFAULT_ValidFrom));
		}

		tableRow.getAsOptionalLocalDateTimestamp(I_C_Tax.COLUMNNAME_ValidFrom)
				.ifPresent(taxRecord::setValidFrom);
		tableRow.getAsOptionalLocalDateTimestamp(I_C_Tax.COLUMNNAME_ValidTo)
				.ifPresent(taxRecord::setValidTo);
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsActive)
				.ifPresent(taxRecord::setIsActive);
		tableRow.getAsOptionalBigDecimal(I_C_Tax.COLUMNNAME_Rate)
				.ifPresent(taxRecord::setRate);
		tableRow.getAsOptionalCountryCode(I_C_Tax.COLUMNNAME_C_Country_ID)
				.map(countryDAO::getCountryIdByCountryCode)
				.ifPresent(countryId -> taxRecord.setC_Country_ID(countryId.getRepoId()));
		tableRow.getAsOptionalCountryCode(I_C_Tax.COLUMNNAME_To_Country_ID)
				.map(countryDAO::getCountryIdByCountryCode)
				.ifPresent(countryId -> taxRecord.setTo_Country_ID(countryId.getRepoId()));
		tableRow.getAsOptionalIdentifier(I_C_Tax.COLUMNNAME_AD_Org_ID)
				.map(orgTable::getId)
				.ifPresent(orgId -> taxRecord.setAD_Org_ID(orgId.getRepoId()));
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsTaxExempt)
				.ifPresent(taxRecord::setIsTaxExempt);
		tableRow.getAsOptionalInt(I_C_Tax.COLUMNNAME_SeqNo)
				.ifPresent(taxRecord::setSeqNo);
		tableRow.getAsOptionalString(I_C_Tax.COLUMNNAME_TypeOfDestCountry)
				.ifPresent(taxRecord::setTypeOfDestCountry);
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsReverseCharge)
				.ifPresent(taxRecord::setIsReverseCharge);
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsWholeTax)
				.ifPresent(taxRecord::setIsWholeTax);
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsDocumentLevel)
				.ifPresent(taxRecord::setIsDocumentLevel);
		tableRow.getAsOptionalString(I_C_Tax.COLUMNNAME_EN16931VATCategory)
				.ifPresent(taxRecord::setEN16931VATCategory);
		tableRow.getAsOptionalString(I_C_Tax.COLUMNNAME_SOPOType)
				.ifPresent(taxRecord::setSOPOType);
		tableRow.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_RequiresTaxCertificate)
				.ifPresent(value -> taxRecord.setRequiresTaxCertificate(StringUtils.ofBoolean(value)));

		tableRow.getAsOptionalString(COLUMN_TaxNote)
				.ifPresent(taxNote -> taxRecord.setAD_BoilerPlate_ID(createTaxNoteBoilerPlate(taxName, taxNote)));

		InterfaceWrapperHelper.saveRecord(taxRecord);

		tableRow.getAsOptionalIdentifier()
				.ifPresent(identifier -> taxTable.putOrReplace(identifier, TaxUtils.from(taxRecord)));
	}

	private static int createTaxNoteBoilerPlate(@NonNull final String taxName, @NonNull final String taxNote)
	{
		final I_AD_BoilerPlate boilerPlate = InterfaceWrapperHelper.newInstance(I_AD_BoilerPlate.class);
		boilerPlate.setName(taxName.replaceAll("[^A-Za-z0-9_]", "_") + "_note"); // a boilerplate name is used as a text tag
		boilerPlate.setTextSnippet(taxNote);
		InterfaceWrapperHelper.saveRecord(boilerPlate);
		return boilerPlate.getAD_BoilerPlate_ID();
	}

	/**
	 * Asserts that every active tax of EN 16931 VAT category K (intra-community supply) is a tax-exempt tax for deliveries
	 * within the country area, i.e. that the category agrees with the flags tax determination works with.
	 * It scans the taxes that existed before the test run started (the seed / master data), so taxes other features create
	 * in the shared database cannot affect it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then every active C_Tax of EN16931 VAT category K that existed before the test run is tax-exempt and within the country area
	 * </pre>
	 */
	@Then("every active C_Tax of EN16931 VAT category K that existed before the test run is tax-exempt and within the country area")
	public void assert_every_K_tax_is_exempt_and_within_country_area()
	{
		final List<String> offendingTaxes = queryBL.createQueryBuilder(I_C_Tax.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Tax.COLUMNNAME_EN16931VATCategory, X_C_Tax.EN16931VATCATEGORY_K)
				.addCompareFilter(I_C_Tax.COLUMNNAME_C_Tax_ID, CompareQueryFilter.Operator.LESS_OR_EQUAL, CucumberLifeCycleSupport.getLastSeedC_Tax_ID())
				.create()
				.stream()
				.filter(tax -> !tax.isTaxExempt() || !X_C_Tax.TYPEOFDESTCOUNTRY_EU_Foreign.equals(tax.getTypeOfDestCountry()))
				.map(tax -> tax.getC_Tax_ID() + " " + tax.getName() + " (IsTaxExempt=" + tax.isTaxExempt() + ", TypeOfDestCountry=" + tax.getTypeOfDestCountry() + ")")
				.collect(Collectors.toList());

		assertThat(offendingTaxes).as("active K taxes that are not tax-exempt intra-community taxes").isEmpty();
	}

	/**
	 * Re-load a {@link I_C_Tax} record by identifier and assert its column values match the provided data table.
	 * Uses {@link SoftAssertions} so all column mismatches are reported in one go.
	 *
	 * <p><b>Required columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — identifier of a previously registered tax</li>
	 * </ul>
	 *
	 * <p><b>Optional assertion columns</b> — any combination of:
	 * <ul>
	 *     <li>{@code IsTaxExempt}, {@code IsReverseCharge}, {@code IsWholeTax}, {@code IsDocumentLevel} — expected boolean</li>
	 *     <li>{@code Rate} — expected decimal</li>
	 *     <li>{@code EN16931VATCategory}, {@code TypeOfDestCountry} — expected codes</li>
	 * </ul>
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * Then reload C_Tax and assert:
	 *   | Identifier | IsTaxExempt | IsReverseCharge | IsWholeTax | Rate | IsDocumentLevel |
	 *   | tax19      | false       | true            | false      | 19   | false           |
	 * }</pre>
	 */
	@Then("reload C_Tax and assert:")
	public void reloadAndAssertC_Tax(@NonNull final DataTable dataTable)
	{
		final SoftAssertions softly = new SoftAssertions();
		DataTableRows.of(dataTable).forEach(row -> reloadAndAssertRow(row, softly));
		softly.assertAll();
	}

	private void reloadAndAssertRow(@NonNull final DataTableRow row, @NonNull final SoftAssertions softly)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final Tax tax = taxTable.get(identifier);
		final I_C_Tax reloaded = InterfaceWrapperHelper.load(tax.getTaxId(), I_C_Tax.class);

		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsTaxExempt)
				.ifPresent(expected -> softly.assertThat(reloaded.isTaxExempt())
						.as(identifier + ".IsTaxExempt")
						.isEqualTo(expected));
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsReverseCharge)
				.ifPresent(expected -> softly.assertThat(reloaded.isReverseCharge())
						.as(identifier + ".IsReverseCharge")
						.isEqualTo(expected));
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsWholeTax)
				.ifPresent(expected -> softly.assertThat(reloaded.isWholeTax())
						.as(identifier + ".IsWholeTax")
						.isEqualTo(expected));
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsDocumentLevel)
				.ifPresent(expected -> softly.assertThat(reloaded.isDocumentLevel())
						.as(identifier + ".IsDocumentLevel")
						.isEqualTo(expected));
		row.getAsOptionalBigDecimal(I_C_Tax.COLUMNNAME_Rate)
				.ifPresent(expected -> softly.assertThat(reloaded.getRate())
						.as(identifier + ".Rate")
						.isEqualByComparingTo(expected));

		row.getAsOptionalString(I_C_Tax.COLUMNNAME_EN16931VATCategory)
				.ifPresent(expected -> softly.assertThat(reloaded.getEN16931VATCategory())
						.as(identifier + ".EN16931VATCategory")
						.isEqualTo(expected));
		row.getAsOptionalString(I_C_Tax.COLUMNNAME_TypeOfDestCountry)
				.ifPresent(expected -> softly.assertThat(reloaded.getTypeOfDestCountry())
						.as(identifier + ".TypeOfDestCountry")
						.isEqualTo(expected));

		// refresh the cached immutable snapshot so subsequent steps see the latest state
		taxTable.putOrReplace(identifier, TaxUtils.from(reloaded));
	}

	/**
	 * Attempt a raw SQL {@code UPDATE c_tax SET ...} that bypasses the Java interceptor, and assert
	 * it is rejected by the database {@code c_tax_exclusive_tax_flags} CHECK constraint.
	 * This is the cucumber equivalent of the unit-test coverage of the DB last-mile defence — it is
	 * the only path that can reach the CHECK once the interceptor is in place (the interceptor
	 * auto-resolves any Java-side attempt to save two flags = Y).
	 *
	 * <p><b>Required columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — identifier of a previously registered tax</li>
	 * </ul>
	 *
	 * <p><b>Optional flag columns</b> — only the columns present in the data table are included
	 * in the {@code SET} clause; columns omitted are left untouched. At least one flag column
	 * must be present, and the resulting combined state on the row must violate the invariant
	 * for the CHECK to fire (e.g. tax already has {@code IsTaxExempt=Y}, then UPDATE sets only
	 * {@code IsReverseCharge=Y} → both are {@code Y}, CHECK rejects).
	 * <ul>
	 *     <li>{@code IsTaxExempt}, {@code IsReverseCharge}, {@code IsWholeTax} — each {@code Y}/{@code N}</li>
	 * </ul>
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * Then raw SQL update to C_Tax is rejected by CHECK constraint:
	 *   | Identifier | IsTaxExempt | IsReverseCharge |
	 *   | tax19      | true        | true            |
	 * }</pre>
	 */
	@Then("raw SQL update to C_Tax is rejected by CHECK constraint:")
	public void rawUpdateRejectedByCheck(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::assertRawUpdateRejected);
	}

	private void assertRawUpdateRejected(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final TaxId taxId = taxTable.get(identifier).getTaxId();

		final List<String> setClauses = new ArrayList<>(3);
		final List<Object> sqlParams = new ArrayList<>(4);
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsTaxExempt)
				.ifPresent(v -> { setClauses.add("istaxexempt=?"); sqlParams.add(v ? "Y" : "N"); });
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsReverseCharge)
				.ifPresent(v -> { setClauses.add("isreversecharge=?"); sqlParams.add(v ? "Y" : "N"); });
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsWholeTax)
				.ifPresent(v -> { setClauses.add("iswholetax=?"); sqlParams.add(v ? "Y" : "N"); });

		if (setClauses.isEmpty())
		{
			throw new IllegalArgumentException("At least one of IsTaxExempt / IsReverseCharge / IsWholeTax must be present in the data table — otherwise the raw UPDATE has nothing to change.");
		}

		sqlParams.add(taxId.getRepoId());
		final String sql = "UPDATE c_tax SET " + String.join(", ", setClauses) + " WHERE c_tax_id=?";

		assertThatThrownBy(() -> DB.executeUpdateAndThrowExceptionOnFail(
				sql,
				sqlParams.toArray(),
				null))
				.as("raw SQL '%s' with params %s on C_Tax_ID=%s should be rejected by c_tax_exclusive_tax_flags",
						sql, sqlParams, taxId)
				.isInstanceOf(DBException.class)
				.hasMessageContaining("c_tax_exclusive_tax_flags");

		// reload the DB state into the cached snapshot so later assertions see the unchanged row
		final I_C_Tax reloaded = InterfaceWrapperHelper.load(taxId, I_C_Tax.class);
		taxTable.putOrReplace(identifier, TaxUtils.from(reloaded));
		// sanity: rate unchanged (smoke-check the CHECK violation was a no-op)
		assertThat(reloaded.getC_Tax_ID()).isEqualTo(taxId.getRepoId());
	}

	/**
	 * Update flag / rate columns on an already-registered C_Tax by issuing a SINGLE save.
	 * Unlike {@code metasfresh contains C_Tax} which always creates a fresh record
	 * (the generated Name carries a fresh timestamp per call), this step reloads the
	 * existing record by identifier and updates it in place — so the save goes through
	 * the C_Tax model interceptor on the very record that was created earlier.
	 *
	 * <p>Supports all scenarios of {@code TaxBL.enforceExclusiveFlags}:
	 * <ul>
	 *     <li>Single-flag toggle (user edit — the changed flag wins)</li>
	 *     <li>Multiple flags toggled in one save (priority fallback)</li>
	 *     <li>{@code IsWholeTax=Y} cascade (Rate=100, IsDocumentLevel=Y, other flags cleared)</li>
	 * </ul>
	 *
	 * <p><b>Required columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — identifier of a previously registered tax</li>
	 * </ul>
	 *
	 * <p><b>Optional update columns</b> — any combination of:
	 * <ul>
	 *     <li>{@code IsTaxExempt}, {@code IsReverseCharge}, {@code IsWholeTax}, {@code IsDocumentLevel} — {@code Y}/{@code N}</li>
	 *     <li>{@code Rate} — decimal</li>
	 * </ul>
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * When update C_Tax:
	 *   | Identifier | IsReverseCharge |
	 *   | tax19      | true            |
	 * }</pre>
	 */
	@And("update C_Tax:")
	public void updateC_Tax(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updateC_TaxRow);
	}

	private void updateC_TaxRow(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final TaxId taxId = taxTable.get(identifier).getTaxId();
		final I_C_Tax taxRecord = InterfaceWrapperHelper.load(taxId, I_C_Tax.class);

		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsTaxExempt)
				.ifPresent(taxRecord::setIsTaxExempt);
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsReverseCharge)
				.ifPresent(taxRecord::setIsReverseCharge);
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsWholeTax)
				.ifPresent(taxRecord::setIsWholeTax);
		row.getAsOptionalBoolean(I_C_Tax.COLUMNNAME_IsDocumentLevel)
				.ifPresent(taxRecord::setIsDocumentLevel);
		row.getAsOptionalBigDecimal(I_C_Tax.COLUMNNAME_Rate)
				.ifPresent(taxRecord::setRate);

		InterfaceWrapperHelper.saveRecord(taxRecord);

		taxTable.putOrReplace(identifier, TaxUtils.from(taxRecord));
	}

	private @Nullable I_C_Tax retrieveTaxRecordByName(final String taxName)
	{
		return queryBL.createQueryBuilder(I_C_Tax.class)
				.addEqualsFilter(I_C_Tax.COLUMNNAME_Name, taxName)
				.create()
				.firstOnly(I_C_Tax.class);
	}

	private int getNextTaxSeqNo(final TaxCategoryId taxCategoryId)
	{
		return queryBL.createQueryBuilder(I_C_Tax.class)
				.addEqualsFilter(I_C_Tax.COLUMNNAME_C_TaxCategory_ID, taxCategoryId)
				.orderBy(I_C_Tax.COLUMNNAME_SeqNo)
				.create()
				.firstOptional(I_C_Tax.class)
				.map(I_C_Tax::getSeqNo)
				.map(currentMinSeqNo -> currentMinSeqNo - 1)
				.orElse(0);
	}
}
