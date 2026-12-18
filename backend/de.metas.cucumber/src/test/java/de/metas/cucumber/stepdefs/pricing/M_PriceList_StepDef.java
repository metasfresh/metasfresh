/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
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

package de.metas.cucumber.stepdefs.pricing;

import de.metas.common.util.Check;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.discountschema.M_DiscountSchema_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDef;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyRepository;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.lang.SOTrx;
import de.metas.location.CountryId;
import de.metas.location.ICountryDAO;
import de.metas.material.event.commons.AttributesKey;
import de.metas.money.CurrencyId;
import de.metas.organization.OrgId;
import de.metas.pricing.InvoicableQtyBasedOn;
import de.metas.pricing.PriceListId;
import de.metas.pricing.PricingSystemId;
import de.metas.pricing.process.M_PricelistVersion_MutateCustomerPrices;
import de.metas.pricing.service.IPriceListDAO;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessInfo;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.util.Optionals;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import javax.annotation.Nullable;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.keys.AttributesKeys;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_DiscountSchema;
import org.compiere.model.I_M_PriceList;
import org.compiere.model.I_M_PriceList_Version;
import org.compiere.model.I_M_PricingSystem;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_ProductPrice;
import org.compiere.util.DB;
import org.compiere.util.Env;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Collectors;

import static de.metas.cucumber.stepdefs.StepDefConstants.DEFAULT_ValidFrom;
import static de.metas.cucumber.stepdefs.StepDefConstants.ORG_ID;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_C_Order.COLUMNNAME_M_PriceList_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_M_PricingSystem_ID;

@RequiredArgsConstructor
public class M_PriceList_StepDef
{
	@NonNull private final ICountryDAO countryDAO = Services.get(ICountryDAO.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IPriceListDAO priceListDAO = Services.get(IPriceListDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final CurrencyRepository currencyRepository;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_PricingSystem_StepDefData pricingSystemTable;
	@NonNull private final M_PriceList_StepDefData priceListTable;
	@NonNull private final M_PriceList_Version_StepDefData priceListVersionTable;
	@NonNull private final M_ProductPrice_StepDefData productPriceTable;
	@NonNull private final M_HU_PI_Item_Product_StepDefData huPiItemProductTable;
	@NonNull private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	@NonNull private final AD_Org_StepDefData orgTable;
	@NonNull private final M_DiscountSchema_StepDefData discountSchemaTable;
	@NonNull private final C_TaxCategory_StepDef taxCategoryStepDef;

	/**
	 * Summary text of the last "apply to derivative price lists" process run in this scenario
	 * ({@code null} until the process was invoked); read it via {@link #getLastDerivativeProcessSummary()}.
	 */
	@Nullable private String lastDerivativeProcessSummary;

	private static final String COLUMN_VERSION_NAME = "M_PriceList_Version_Name";

	@And("metasfresh contains M_PricingSystems")
	public void add_M_PricingSystem(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createM_PricingSystem);
	}

	@And("metasfresh contains M_PriceLists")
	public void add_M_PriceList(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createM_PriceList);
	}

	/**
	 * Like {@code metasfresh contains M_PriceLists}, but always inserts a new record: no existing price list
	 * (same pricing system / country / SOTrx) is looked up and overwritten.
	 */
	@And("metasfresh contains new M_PriceLists:")
	public void add_new_M_PriceList(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createNewM_PriceList);
	}

	private void createM_PricingSystem(@NonNull final DataTableRow row)
	{
		final ValueAndName valueAndName = row.suggestValueAndName();
		final String description = row.getAsOptionalString("Description").orElse(null);
		final boolean isActive = row.getAsOptionalBoolean("IsActive").orElseTrue();

		final PricingSystemId pricingSystemId = priceListDAO.getPricingSystemIdByValueOrNull(valueAndName.getValue());
		final I_M_PricingSystem m_pricingSystem = InterfaceWrapperHelper.loadOrNew(pricingSystemId, I_M_PricingSystem.class);

		final OrgId orgId = row.getAsOptionalIdentifier("AD_Org_ID").map(orgTable::getId).orElse(ORG_ID);

		m_pricingSystem.setName(valueAndName.getName());
		m_pricingSystem.setValue(valueAndName.getValue());
		m_pricingSystem.setIsActive(isActive);
		m_pricingSystem.setDescription(description);
		m_pricingSystem.setAD_Org_ID(orgId.getRepoId());

		saveRecord(m_pricingSystem);
		row.getAsIdentifier().putOrReplace(pricingSystemTable, m_pricingSystem);
	}

	private void createM_PriceList(@NonNull final DataTableRow row)
	{
		I_M_PriceList priceList = null;

		final I_M_PricingSystem pricingSystem = row.getAsIdentifier(COLUMNNAME_M_PricingSystem_ID).lookupNotNullIn(pricingSystemTable);
		final PricingSystemId pricingSystemId = PricingSystemId.ofRepoId(pricingSystem.getM_PricingSystem_ID());
		final I_C_Country country = extractOptionalCountry(row).orElse(null);
		final SOTrx soTrx = SOTrx.ofBoolean(row.getAsBoolean("SOTrx"));
		if (country != null)
		{
			final CountryId countryId = CountryId.ofRepoId(country.getC_Country_ID());
			priceList = getExistingPriceList(soTrx, pricingSystemId, countryId).orElse(null);
		}

		if (priceList == null)
		{
			priceList = InterfaceWrapperHelper.newInstance(I_M_PriceList.class);
		}

		final OrgId orgId = row.getAsOptionalIdentifier("AD_Org_ID").map(orgTable::getId).orElse(ORG_ID);
		final String name = row.getAsOptionalName("Name").orElseGet(() -> pricingSystem.getName() + "_" + (country != null ? country.getCountryCode() : "-") + "_" + soTrx);

		priceList.setAD_Org_ID(orgId.getRepoId());
		priceList.setM_PricingSystem_ID(pricingSystemId.getRepoId());
		priceList.setC_Currency_ID(extractCurrencyId(row).getRepoId());
		priceList.setName(name);
		priceList.setIsTaxIncluded(row.getAsOptionalBoolean("IsTaxIncluded").orElseFalse());
		priceList.setPricePrecision(row.getAsOptionalInt("PricePrecision").orElse(2));
		priceList.setIsActive(row.getAsOptionalBoolean("IsActive").orElseTrue());
		priceList.setIsSOPriceList(soTrx.toBoolean());
		priceList.setC_Country_ID(country != null ? country.getC_Country_ID() : -1);

		row.getAsOptionalString("Description").ifPresent(priceList::setDescription);

		saveRecord(priceList);
		row.getAsIdentifier().putOrReplace(priceListTable, priceList);
	}

	private void createNewM_PriceList(@NonNull final DataTableRow row)
	{
		final I_M_PricingSystem pricingSystem = row.getAsIdentifier(COLUMNNAME_M_PricingSystem_ID).lookupNotNullIn(pricingSystemTable);
		final I_C_Country country = extractOptionalCountry(row).orElse(null);
		final SOTrx soTrx = SOTrx.ofBoolean(row.getAsBoolean("SOTrx"));
		final boolean isSOPriceList = row.getAsOptionalBoolean(I_M_PriceList.COLUMNNAME_IsSOPriceList).orElse(soTrx.toBoolean());
		assertThat(isSOPriceList)
				.as("The IsSOPriceList column must not contradict the SOTrx column (SOTrx=%s)", soTrx)
				.isEqualTo(soTrx.toBoolean());

		final I_M_PriceList priceList = InterfaceWrapperHelper.newInstance(I_M_PriceList.class);

		final OrgId orgId = row.getAsOptionalIdentifier("AD_Org_ID").map(orgTable::getId).orElse(ORG_ID);
		final String name = row.getAsOptionalName("Name").orElseGet(() -> pricingSystem.getName() + "_" + (country != null ? country.getCountryCode() : "-") + "_" + soTrx + "_" + row.getAsIdentifier().getAsString());

		priceList.setAD_Org_ID(orgId.getRepoId());
		priceList.setM_PricingSystem_ID(pricingSystem.getM_PricingSystem_ID());
		priceList.setC_Currency_ID(extractCurrencyId(row).getRepoId());
		priceList.setName(name);
		priceList.setIsTaxIncluded(row.getAsOptionalBoolean("IsTaxIncluded").orElseFalse());
		priceList.setPricePrecision(row.getAsOptionalInt("PricePrecision").orElse(2));
		priceList.setIsActive(row.getAsOptionalBoolean("IsActive").orElseTrue());
		priceList.setIsSOPriceList(isSOPriceList);
		priceList.setC_Country_ID(country != null ? country.getC_Country_ID() : -1);

		row.getAsOptionalString("Description").ifPresent(priceList::setDescription);
		row.getAsOptionalIdentifier(I_M_PriceList.COLUMNNAME_BasePriceList_ID)
				.map(priceListTable::get)
				.ifPresent(basePriceList -> priceList.setBasePriceList_ID(basePriceList.getM_PriceList_ID()));

		saveRecord(priceList);
		row.getAsIdentifier().putOrReplace(priceListTable, priceList);
	}

	private Optional<I_M_PriceList> getExistingPriceList(@NonNull final SOTrx soTrx, @NonNull final PricingSystemId pricingSystemId, final CountryId countryId)
	{
		final List<I_M_PriceList> existingPriceLists = priceListDAO.retrievePriceLists(pricingSystemId, countryId, soTrx, null);
		return existingPriceLists.isEmpty()
				? Optional.empty()
				: Optional.of(existingPriceLists.get(0));
	}

	private Optional<I_C_Country> extractOptionalCountry(final DataTableRow row)
	{
		return Optionals.firstPresentOfSuppliers(
						() -> row.getAsOptionalString("C_Country_ID"),
						() -> row.getAsOptionalString("C_Country.CountryCode")
				)
				.map(countryDAO::retrieveCountryByCountryCode);
	}

	@NonNull
	private CurrencyId extractCurrencyId(final DataTableRow row)
	{
		final CurrencyCode currencyCode = extractCurrencyCode(row);
		return currencyRepository.getCurrencyIdByCurrencyCode(currencyCode);
	}

	@NonNull
	private static CurrencyCode extractCurrencyCode(final DataTableRow row)
	{
		final String currencyCodeStr = CoalesceUtil.coalesceSuppliersNotNull(
				() -> row.getAsOptionalString("C_Currency_ID").orElse(null),
				() -> row.getAsString("C_Currency.ISO_Code")
		);

		return CurrencyCode.ofThreeLetterCode(currencyCodeStr);
	}

	/**
	 * Optional column {@code M_PriceList_Version_Name} sets the version's name (the column name of {@code I_Product},
	 * which refers to it); other versions of the client with that name are deactivated, see
	 * {@link #deactivateOtherVersionsWithName}. Without it the name stays as it is (the {@code Name} column is not read).
	 */
	@And("metasfresh contains M_PriceList_Versions")
	public void add_M_PriceListVersion(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createM_PriceList_Version);
	}

	/**
	 * Like {@code metasfresh contains M_PriceList_Versions}, but always inserts a new record: no existing version
	 * of the price list valid at that date is looked up and overwritten.
	 */
	@And("metasfresh contains new M_PriceList_Versions:")
	public void add_new_M_PriceListVersion(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createNewM_PriceList_Version);
	}

	private void createNewM_PriceList_Version(@NonNull final DataTableRow row)
	{
		final I_M_PriceList priceList = row.getAsIdentifier(COLUMNNAME_M_PriceList_ID).lookupNotNullIn(priceListTable);

		final ZonedDateTime validFrom = row.getAsOptionalLocalDate(I_M_PriceList_Version.COLUMNNAME_ValidFrom)
				.orElse(DEFAULT_ValidFrom)
				.atStartOfDay(SystemTime.zoneId()); // same zone as the existing step

		final I_M_PriceList_Version priceListVersion = InterfaceWrapperHelper.newInstance(I_M_PriceList_Version.class);
		priceListVersion.setAD_Org_ID(priceList.getAD_Org_ID());
		priceListVersion.setM_PriceList_ID(priceList.getM_PriceList_ID());
		priceListVersion.setValidFrom(Timestamp.from(validFrom.toInstant()));
		priceListVersion.setIsActive(row.getAsOptionalBoolean("IsActive").orElseTrue());
		row.getAsOptionalString(I_M_PriceList_Version.COLUMNNAME_Description).ifPresent(priceListVersion::setDescription);
		row.getAsOptionalIdentifier(I_M_PriceList_Version.COLUMNNAME_M_DiscountSchema_ID)
				.map(discountSchemaTable::get)
				.map(I_M_DiscountSchema::getM_DiscountSchema_ID)
				.ifPresent(priceListVersion::setM_DiscountSchema_ID);
		row.getAsOptionalIdentifier(I_M_PriceList_Version.COLUMNNAME_M_Pricelist_Version_Base_ID)
				.map(priceListVersionTable::get)
				.map(I_M_PriceList_Version::getM_PriceList_Version_ID)
				.ifPresent(priceListVersion::setM_Pricelist_Version_Base_ID);

		saveRecord(priceListVersion);
		row.getAsIdentifier().putOrReplace(priceListVersionTable, priceListVersion);
	}

	@Nullable
	public String getLastDerivativeProcessSummary()
	{
		return lastDerivativeProcessSummary;
	}

	/**
	 * Runs the "apply to derivative price lists" process
	 * ({@code M_PricelistVersion_MutateCustomerPrices}) with the given price list version as its record, and keeps
	 * the process result summary for later assertions.
	 * A process error fails the step ({@code onErrorThrowException}); without it {@code ProcessExecutor} only
	 * records the error in the result and the scenario would continue unnoticed.
	 */
	@When("the 'apply to derivative price lists' process is invoked for M_PriceList_Version {word}")
	public void apply_to_derivative_price_lists(@NonNull final String priceListVersionIdentifier)
	{
		final I_M_PriceList_Version basePriceListVersion = StepDefDataIdentifier.ofString(priceListVersionIdentifier).lookupNotNullIn(priceListVersionTable);
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(M_PricelistVersion_MutateCustomerPrices.class);

		// the result text is asserted in English: run the process in a copy of the context with language en_US,
		// so the shared context (and other scenarios) stay untouched
		final Properties processCallerCtx = Env.copyCtx(Env.getCtx());
		Env.setContext(processCallerCtx, Env.CTXNAME_AD_Language, "en_US");

		final ProcessExecutionResult result = ProcessInfo.builder()
				.setCtx(processCallerCtx)
				.setAD_Process_ID(processId)
				.setAD_User_ID(Env.getAD_User_ID(Env.getCtx()))
				.setRecord(I_M_PriceList_Version.Table_Name, basePriceListVersion.getM_PriceList_Version_ID())
				.buildAndPrepareExecution()
				.onErrorThrowException() // else ProcessExecutor swallows errors into the result and the step would pass
				.executeSync()
				.getResult();

		lastDerivativeProcessSummary = result.getSummary();
	}

	/**
	 * Asserts that the summary text returned by the last "apply to derivative price lists" run of this scenario
	 * contains the given text (case-sensitive). Fails if the process was not run or returned no summary.
	 */
	@Then("the 'apply to derivative price lists' result text contains {string}")
	public void validate_derivative_process_result_contains(@NonNull final String expectedText)
	{
		assertThat(lastDerivativeProcessSummary).as("summary of the last 'apply to derivative price lists' run").contains(expectedText);
	}

	/**
	 * Asserts the number of M_PriceList_Versions of the price list. <b>All</b> versions are counted, inactive ones
	 * included (no {@code IsActive} filter), whatever their {@code ValidFrom}.
	 */
	@Then("M_PriceList {word} has {int} M_PriceList_Versions")
	public void validate_M_PriceList_Version_count(@NonNull final String priceListIdentifier, final int expectedCount)
	{
		final I_M_PriceList priceList = StepDefDataIdentifier.ofString(priceListIdentifier).lookupNotNullIn(priceListTable);
		final int actualCount = queryBL.createQueryBuilder(I_M_PriceList_Version.class)
				.addEqualsFilter(I_M_PriceList_Version.COLUMNNAME_M_PriceList_ID, priceList.getM_PriceList_ID())
				.create()
				.count();
		assertThat(actualCount).as("number of M_PriceList_Versions of M_PriceList %s", priceListIdentifier).isEqualTo(expectedCount);
	}

	/**
	 * Asserts the complete set of {@code M_ProductPrice} rows (active and inactive) of a price list version: it has
	 * exactly the given rows, so a product that must not get a price is asserted by leaving it out.
	 * <p>
	 * Columns: {@code M_Product_ID} (identifier), {@code PriceStd}; optional {@code M_AttributeSetInstance_ID}
	 * (identifier; the price must carry the same attribute values), {@code IsSeasonFixedPrice} (Y/N),
	 * {@code CopyOf_M_ProductPrice_ID} (identifier of a price registered earlier; asserts the price has its
	 * <b>own</b> attribute set instance, i.e. not the same ID as that earlier price's).
	 */
	@Then("the M_ProductPrices of M_PriceList_Version {word} are:")
	public void validate_M_ProductPrices_of_version(@NonNull final String priceListVersionIdentifier, @NonNull final DataTable dataTable)
	{
		final I_M_PriceList_Version plv = StepDefDataIdentifier.ofString(priceListVersionIdentifier).lookupNotNullIn(priceListVersionTable);
		final List<I_M_ProductPrice> actualPrices = queryBL.createQueryBuilder(I_M_ProductPrice.class)
				.addEqualsFilter(I_M_ProductPrice.COLUMNNAME_M_PriceList_Version_ID, plv.getM_PriceList_Version_ID())
				.create()
				.list();

		final List<DataTableRow> rows = DataTableRows.of(dataTable).stream().collect(Collectors.toList());
		assertThat(actualPrices).as("number of M_ProductPrices of M_PriceList_Version %s", priceListVersionIdentifier).hasSize(rows.size());

		for (final DataTableRow row : rows)
		{
			final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_M_ProductPrice.COLUMNNAME_M_Product_ID);
			final int productId = productIdentifier.lookupNotNullIn(productTable).getM_Product_ID();
			final BigDecimal expectedPriceStd = row.getAsBigDecimal(I_M_ProductPrice.COLUMNNAME_PriceStd);

			final I_M_ProductPrice actual = actualPrices.stream()
					.filter(price -> price.getM_Product_ID() == productId)
					.findFirst()
					.orElse(null);
			assertThat(actual).as("M_ProductPrice of product %s in M_PriceList_Version %s", productIdentifier, priceListVersionIdentifier).isNotNull();
			assertThat(actual.getPriceStd()).as("PriceStd of product %s in M_PriceList_Version %s", productIdentifier, priceListVersionIdentifier).isEqualByComparingTo(expectedPriceStd);

			row.getAsOptionalBoolean(I_M_ProductPrice.COLUMNNAME_IsSeasonFixedPrice)
					.ifPresent(expected -> assertThat(actual.isSeasonFixedPrice()).as("IsSeasonFixedPrice of product %s in M_PriceList_Version %s", productIdentifier, priceListVersionIdentifier).isEqualTo(expected));
			row.getAsOptionalIdentifier(I_M_ProductPrice.COLUMNNAME_M_AttributeSetInstance_ID)
					.map(attributeSetInstanceTable::get)
					.ifPresent(expectedAsi -> {
						assertThat(actual.getM_AttributeSetInstance_ID()).as("M_AttributeSetInstance_ID of product %s", productIdentifier).isGreaterThan(0);
						assertThat(toAttributesKey(InterfaceWrapperHelper.load(actual.getM_AttributeSetInstance_ID(), I_M_AttributeSetInstance.class)))
								.as("attribute values of the price of product %s", productIdentifier)
								.isEqualTo(toAttributesKey(expectedAsi));
					});
			row.getAsOptionalIdentifier("CopyOf_M_ProductPrice_ID")
					.map(productPriceTable::get)
					.ifPresent(source -> {
						assertThat(source.getM_AttributeSetInstance_ID()).as("source price must have an ASI").isGreaterThan(0);
						assertThat(actual.getM_AttributeSetInstance_ID()).as("the copied price must have its own ASI").isNotEqualTo(source.getM_AttributeSetInstance_ID());
					});
		}
	}

	/**
	 * Loads the version of the price list with the latest {@code ValidFrom} (highest ID on a tie), asserts the given
	 * columns and registers it under the row's {@code Identifier}.
	 * <p>
	 * Caution: "latest" means highest {@code ValidFrom}, then highest ID, with <b>no</b> {@code IsActive} filter.
	 * It is NOT "latest active" and NOT "most recently created": an inactive version can be the latest one, and when
	 * a derivative's existing version is dated after the newly created one, the new version is not the latest.
	 * <p>
	 * Columns: {@code Identifier}, optional {@code ValidFrom}, {@code Name}, {@code M_DiscountSchema_ID} (identifier),
	 * {@code M_Pricelist_Version_Base_ID} (identifier).
	 */
	@Then("the latest M_PriceList_Version of M_PriceList {word} is:")
	public void validate_latest_M_PriceList_Version(@NonNull final String priceListIdentifier, @NonNull final DataTable dataTable)
	{
		final I_M_PriceList priceList = StepDefDataIdentifier.ofString(priceListIdentifier).lookupNotNullIn(priceListTable);
		final I_M_PriceList_Version latest = queryBL.createQueryBuilder(I_M_PriceList_Version.class)
				.addEqualsFilter(I_M_PriceList_Version.COLUMNNAME_M_PriceList_ID, priceList.getM_PriceList_ID())
				.orderByDescending(I_M_PriceList_Version.COLUMNNAME_ValidFrom)
				.orderByDescending(I_M_PriceList_Version.COLUMNNAME_M_PriceList_Version_ID)
				.create()
				.first(I_M_PriceList_Version.class);
		assertThat(latest).as("latest M_PriceList_Version of M_PriceList %s", priceListIdentifier).isNotNull();

		validateAndRegisterVersion(latest, "latest version of " + priceListIdentifier, DataTableRows.of(dataTable).singleRow());
	}

	/**
	 * Loads the version of the price list that is valid from exactly the given date (highest ID if several, any
	 * {@code IsActive}), asserts the given columns and registers it under the row's {@code Identifier}. Use it to
	 * reach a version that is not the latest one.
	 * <p>
	 * Columns: {@code Identifier}, optional {@code Name}, {@code M_DiscountSchema_ID} (identifier),
	 * {@code M_Pricelist_Version_Base_ID} (identifier).
	 */
	@Then("the M_PriceList_Version of M_PriceList {word} valid from {word} is:")
	public void validate_M_PriceList_Version_valid_from(@NonNull final String priceListIdentifier, @NonNull final String validFromIsoDate, @NonNull final DataTable dataTable)
	{
		final I_M_PriceList priceList = StepDefDataIdentifier.ofString(priceListIdentifier).lookupNotNullIn(priceListTable);
		final Timestamp validFrom = Timestamp.from(java.time.LocalDate.parse(validFromIsoDate).atStartOfDay(SystemTime.zoneId()).toInstant());
		final I_M_PriceList_Version version = queryBL.createQueryBuilder(I_M_PriceList_Version.class)
				.addEqualsFilter(I_M_PriceList_Version.COLUMNNAME_M_PriceList_ID, priceList.getM_PriceList_ID())
				.addEqualsFilter(I_M_PriceList_Version.COLUMNNAME_ValidFrom, validFrom)
				.orderByDescending(I_M_PriceList_Version.COLUMNNAME_M_PriceList_Version_ID)
				.create()
				.first(I_M_PriceList_Version.class);
		assertThat(version).as("M_PriceList_Version of M_PriceList %s valid from %s", priceListIdentifier, validFromIsoDate).isNotNull();

		validateAndRegisterVersion(version, "version of " + priceListIdentifier + " valid from " + validFromIsoDate, DataTableRows.of(dataTable).singleRow());
	}

	private void validateAndRegisterVersion(@NonNull final I_M_PriceList_Version latest, @NonNull final String what, @NonNull final DataTableRow row)
	{
		row.getAsOptionalLocalDate(I_M_PriceList_Version.COLUMNNAME_ValidFrom)
				.ifPresent(validFrom -> assertThat(latest.getValidFrom())
						.as("ValidFrom of the %s", what)
						.isEqualTo(Timestamp.from(validFrom.atStartOfDay(SystemTime.zoneId()).toInstant())));
		row.getAsOptionalString(I_M_PriceList_Version.COLUMNNAME_Name)
				.ifPresent(name -> assertThat(latest.getName()).as("Name of the %s", what).isEqualTo(name));
		row.getAsOptionalIdentifier(I_M_PriceList_Version.COLUMNNAME_M_DiscountSchema_ID)
				.map(identifier -> identifier.lookupNotNullIn(discountSchemaTable))
				.ifPresent(schema -> assertThat(latest.getM_DiscountSchema_ID()).as("M_DiscountSchema_ID of the %s", what).isEqualTo(schema.getM_DiscountSchema_ID()));
		row.getAsOptionalIdentifier(I_M_PriceList_Version.COLUMNNAME_M_Pricelist_Version_Base_ID)
				.map(identifier -> identifier.lookupNotNullIn(priceListVersionTable))
				.ifPresent(base -> assertThat(latest.getM_Pricelist_Version_Base_ID()).as("M_Pricelist_Version_Base_ID of the %s", what).isEqualTo(base.getM_PriceList_Version_ID()));

		row.getAsIdentifier().putOrReplace(priceListVersionTable, latest);
	}

	@Then("the M_PriceLists exist:")
	public void validate_M_PriceLists(@NonNull final DataTable dataTable)
	{
		final List<Integer> ids = DataTableRows.of(dataTable).stream().map(this::validateM_PriceList).collect(Collectors.toList());
		assertThat(ids).as("every identifier must be its own M_PriceList record").doesNotHaveDuplicates();
	}

	private int validateM_PriceList(@NonNull final DataTableRow row)
	{
		final I_M_PriceList cached = row.getAsIdentifier().lookupNotNullIn(priceListTable);
		final I_M_PriceList actual = InterfaceWrapperHelper.load(cached.getM_PriceList_ID(), I_M_PriceList.class);

		final I_M_PricingSystem pricingSystem = row.getAsIdentifier(COLUMNNAME_M_PricingSystem_ID).lookupNotNullIn(pricingSystemTable);
		assertThat(actual.getM_PricingSystem_ID()).isEqualTo(pricingSystem.getM_PricingSystem_ID());
		assertThat(actual.getC_Currency_ID()).isEqualTo(extractCurrencyId(row).getRepoId());
		extractOptionalCountry(row).ifPresent(country -> assertThat(actual.getC_Country_ID()).isEqualTo(country.getC_Country_ID()));
		row.getAsOptionalName("Name").ifPresent(name -> assertThat(actual.getName()).isEqualTo(name));
		row.getAsOptionalBoolean("IsActive").ifPresent(isActive -> assertThat(actual.isActive()).isEqualTo(isActive));
		return actual.getM_PriceList_ID();
	}

	@Then("the M_PriceList_Versions exist:")
	public void validate_M_PriceList_Versions(@NonNull final DataTable dataTable)
	{
		final List<Integer> ids = DataTableRows.of(dataTable).stream().map(this::validateM_PriceList_Version).collect(Collectors.toList());
		assertThat(ids).as("every identifier must be its own M_PriceList_Version record").doesNotHaveDuplicates();
	}

	private int validateM_PriceList_Version(@NonNull final DataTableRow row)
	{
		final I_M_PriceList_Version cached = row.getAsIdentifier().lookupNotNullIn(priceListVersionTable);
		final I_M_PriceList_Version actual = InterfaceWrapperHelper.load(cached.getM_PriceList_Version_ID(), I_M_PriceList_Version.class);

		final I_M_PriceList priceList = row.getAsIdentifier(COLUMNNAME_M_PriceList_ID).lookupNotNullIn(priceListTable);
		assertThat(actual.getM_PriceList_ID()).isEqualTo(priceList.getM_PriceList_ID());
		final Timestamp expectedValidFrom = Timestamp.from(row.getAsLocalDate(I_M_PriceList_Version.COLUMNNAME_ValidFrom).atStartOfDay(SystemTime.zoneId()).toInstant());
		assertThat(actual.getValidFrom()).isEqualTo(expectedValidFrom);
		row.getAsOptionalString(I_M_PriceList_Version.COLUMNNAME_Description).ifPresent(description -> assertThat(actual.getDescription()).isEqualTo(description));
		return actual.getM_PriceList_Version_ID();
	}

	private void createM_PriceList_Version(@NonNull final DataTableRow row)
	{
		final @NonNull StepDefDataIdentifier priceListIdentifier2 = row.getAsIdentifier(COLUMNNAME_M_PriceList_ID);
		final I_M_PriceList priceList = priceListTable.get(priceListIdentifier2);

		final ZonedDateTime validFrom = row.getAsOptionalLocalDate(I_M_PriceList_Version.COLUMNNAME_ValidFrom)
				.orElseGet(((() -> DEFAULT_ValidFrom)))
				.atStartOfDay(SystemTime.zoneId()); // we shall use org's timezone but for now we use system zone to keep it working as before
		final String description = row.getAsOptionalString(I_M_PriceList_Version.COLUMNNAME_Description).orElse(null);

		I_M_PriceList_Version m_priceList_Version = priceListDAO.retrievePriceListVersionOrNull(PriceListId.ofRepoId(priceList.getM_PriceList_ID()), validFrom, null);
		if (m_priceList_Version == null)
		{
			m_priceList_Version = InterfaceWrapperHelper.newInstance(I_M_PriceList_Version.class);
		}

		m_priceList_Version.setAD_Org_ID(priceList.getAD_Org_ID());
		m_priceList_Version.setM_PriceList_ID(priceList.getM_PriceList_ID());
		m_priceList_Version.setDescription(description);
		m_priceList_Version.setValidFrom(Timestamp.from(validFrom.toInstant()));
		final String name = row.getAsOptionalString(COLUMN_VERSION_NAME).orElse(null);

		saveRecord(m_priceList_Version);
		if (name != null)
		{
			// a second save: the first one derives the name from the price list and the valid-from date (interceptor M_PriceList_Version.updatePLVName)
			m_priceList_Version.setName(name);
			saveRecord(m_priceList_Version);
			deactivateOtherVersionsWithName(name, m_priceList_Version.getM_PriceList_Version_ID());
		}
		row.getAsIdentifier().putOrReplace(priceListVersionTable, m_priceList_Version);
	}

	/**
	 * The product import resolves the version of a staging row by its name and takes the oldest active one,
	 * so a same-named version left behind by an earlier test run would shadow the one of this run.
	 */
	private static void deactivateOtherVersionsWithName(@NonNull final String name, final int keepPriceListVersionId)
	{
		DB.executeUpdateAndThrowExceptionOnFail(
				"UPDATE M_PriceList_Version SET IsActive='N' WHERE Name=? AND AD_Client_ID=? AND IsActive='Y' AND M_PriceList_Version_ID<>?",
				new Object[] { name, StepDefConstants.CLIENT_ID.getRepoId(), keepPriceListVersionId },
				ITrx.TRXNAME_None);
	}

	@And("metasfresh contains M_ProductPrices")
	public void add_M_ProductPrice(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createM_ProductPrice);
	}

	@And("update metasfresh masterdata M_ProductPrice")
	public void update_masterdata_M_ProductPrice(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps();
		for (final Map<String, String> tableRow : tableRows)
		{
			updateMasterDataM_ProductPrice(tableRow);
		}
	}

	private void updateMasterDataM_ProductPrice(@NonNull final Map<String, String> tableRow)
	{
		final int productPriceId = DataTableUtil.extractIntForColumnName(tableRow, I_M_ProductPrice.COLUMNNAME_M_ProductPrice_ID + "." + TABLECOLUMN_IDENTIFIER);

		final I_M_ProductPrice productPriceRecord = InterfaceWrapperHelper.load(productPriceId, I_M_ProductPrice.class);

		final String x12de355Code = DataTableUtil.extractStringForColumnName(tableRow, I_C_UOM.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
		final UomId productPriceUomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(x12de355Code));

		productPriceRecord.setC_UOM_ID(productPriceUomId.getRepoId());

		saveRecord(productPriceRecord);
	}

	@And("update M_ProductPrice:")
	public void update_M_ProductPrice(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps();
		for (final Map<String, String> tableRow : tableRows)
		{
			final String productPriceIdentifier = DataTableUtil.extractRecordIdentifier(tableRow, I_M_ProductPrice.COLUMNNAME_M_ProductPrice_ID, "M_ProductPrice");
			final Integer productPriceID = productPriceTable.getOptional(productPriceIdentifier)
					.map(I_M_ProductPrice::getM_ProductPrice_ID)
					.orElseGet(() -> Integer.parseInt(productPriceIdentifier));

			assertThat(productPriceID).isNotNull();

			final I_M_ProductPrice productPrice = InterfaceWrapperHelper.load(productPriceID, I_M_ProductPrice.class);

			final BigDecimal priceStd = DataTableUtil.extractBigDecimalOrNullForColumnName(tableRow, "OPT." + I_M_ProductPrice.COLUMNNAME_PriceStd);
			if (priceStd != null)
			{
				productPrice.setPriceStd(priceStd);
			}

			final String x12de355Code = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_UOM.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
			if (Check.isNotBlank(x12de355Code))
			{
				final UomId productPriceUomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(x12de355Code));
				productPrice.setC_UOM_ID(productPriceUomId.getRepoId());
			}

			final Boolean isActive = DataTableUtil.extractBooleanForColumnNameOr(tableRow, I_M_ProductPrice.COLUMNNAME_IsActive, true);
			productPrice.setIsActive(isActive);

			final String invoicableQtyBasedOn = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_M_ProductPrice.COLUMNNAME_InvoicableQtyBasedOn);
			if (Check.isNotBlank(invoicableQtyBasedOn))
			{
				productPrice.setInvoicableQtyBasedOn(invoicableQtyBasedOn);
			}

			saveRecord(productPrice);

			productPriceTable.putOrReplace(productPriceIdentifier, productPrice);
		}
	}

	private void createM_ProductPrice(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_M_ProductPrice.COLUMNNAME_M_Product_ID);
		final int productId = productTable.getOptional(productIdentifier)
				.map(I_M_Product::getM_Product_ID)
				.orElseGet(productIdentifier::getAsInt);

		final BigDecimal priceStd = row.getAsBigDecimal(I_M_ProductPrice.COLUMNNAME_PriceStd);

		final UomId productPriceUomId = uomDAO.getUomIdByX12DE355(row.getAsUOMCode("C_UOM_ID"));

		final @NonNull StepDefDataIdentifier plvIdentifier = row.getAsIdentifier(I_M_ProductPrice.COLUMNNAME_M_PriceList_Version_ID);
		final Optional<I_M_PriceList_Version> priceListVersionOptional = priceListVersionTable.getOptional(plvIdentifier);

		final I_M_PriceList_Version priceListVersion = priceListVersionOptional.orElseGet(() -> InterfaceWrapperHelper.load(plvIdentifier.getAsInt(), I_M_PriceList_Version.class));

		final I_M_ProductPrice existingProductPrice = lookupForProductPrice(row);

		final de.metas.handlingunits.model.I_M_ProductPrice productPrice = existingProductPrice == null
				? InterfaceWrapperHelper.newInstance(de.metas.handlingunits.model.I_M_ProductPrice.class)
				: InterfaceWrapperHelper.load(existingProductPrice.getM_ProductPrice_ID(), de.metas.handlingunits.model.I_M_ProductPrice.class);

		productPrice.setIsActive(true);
		productPrice.setM_PriceList_Version_ID(priceListVersion.getM_PriceList_Version_ID());

		productPrice.setM_Product_ID(productId);
		productPrice.setC_UOM_ID(productPriceUomId.getRepoId());
		productPrice.setPriceStd(priceStd);
		productPrice.setC_TaxCategory_ID(taxCategoryStepDef.extractTaxCategoryIdOrDefault(row).getRepoId());

		row.getAsOptionalString(I_M_ProductPrice.COLUMNNAME_UseScalePrice).ifPresent(productPrice::setUseScalePrice);
		row.getAsOptionalEnum(I_M_ProductPrice.COLUMNNAME_InvoicableQtyBasedOn, InvoicableQtyBasedOn.class).ifPresent(invoiceableQtyBasedOn -> productPrice.setInvoicableQtyBasedOn(invoiceableQtyBasedOn.getCode()));

		row.getAsOptionalIdentifier(de.metas.handlingunits.model.I_M_ProductPrice.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.map(huPiItemProductTable::get)
				.ifPresent(productPrice::setM_HU_PI_Item_Product);

		row.getAsOptionalBoolean(I_M_ProductPrice.COLUMNNAME_IsAttributeDependant).ifPresent(productPrice::setIsAttributeDependant);
		row.getAsOptionalBoolean(I_M_ProductPrice.COLUMNNAME_IsSeasonFixedPrice).ifPresent(productPrice::setIsSeasonFixedPrice);

		row.getAsOptionalIdentifier(I_M_ProductPrice.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::get)
				.ifPresent(asi -> productPrice.setM_AttributeSetInstance_ID(asi.getM_AttributeSetInstance_ID()));

		row.getAsOptionalInt(I_M_ProductPrice.COLUMNNAME_SeqNo)
				.ifPresent(productPrice::setSeqNo);

		saveRecord(productPrice);
		row.getAsOptionalIdentifier().ifPresent(id -> id.putOrReplace(productPriceTable, productPrice));
	}

	private I_M_ProductPrice lookupForProductPrice(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_M_ProductPrice.COLUMNNAME_M_Product_ID);
		final int productId = productTable.getOptional(productIdentifier)
				.map(I_M_Product::getM_Product_ID)
				.orElseGet(productIdentifier::getAsInt);

		final int plvId = row.getAsIdentifier(I_M_ProductPrice.COLUMNNAME_M_PriceList_Version_ID)
				.lookupOrLoadById(priceListVersionTable, id -> InterfaceWrapperHelper.load(id, I_M_PriceList_Version.class))
				.getM_PriceList_Version_ID();

		final BigDecimal priceStd = row.getAsBigDecimal(I_M_ProductPrice.COLUMNNAME_PriceStd);

		final IQueryBuilder<I_M_ProductPrice> queryBuilder = queryBL.createQueryBuilder(I_M_ProductPrice.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ProductPrice.COLUMNNAME_M_Product_ID, productId)
				.addEqualsFilter(I_M_ProductPrice.COLUMNNAME_M_PriceList_Version_ID, plvId)
				.addEqualsFilter(I_M_ProductPrice.COLUMNNAME_PriceStd, priceStd);

		row.getAsOptionalIdentifier(de.metas.handlingunits.model.I_M_ProductPrice.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.map(huPiItemProductTable::get)
				.map(I_M_HU_PI_Item_Product::getM_HU_PI_Item_Product_ID)
				.ifPresent(huPiItemProductId -> queryBuilder.addEqualsFilter(de.metas.handlingunits.model.I_M_ProductPrice.COLUMNNAME_M_HU_PI_Item_Product_ID, huPiItemProductId));

		row.getAsOptionalBoolean(I_M_ProductPrice.COLUMNNAME_IsAttributeDependant)
				.ifPresent(isAttributeDependant -> queryBuilder.addEqualsFilter(I_M_ProductPrice.COLUMNNAME_IsAttributeDependant, isAttributeDependant));

		return queryBuilder
				.create()
				.list()
				.stream()
				.filter(record -> filterProductPriceByASI(row, record))
				.findFirst()
				.orElse(null);
	}

	private boolean filterProductPriceByASI(@NonNull final DataTableRow row, @NonNull final I_M_ProductPrice productPrice)
	{
		final AttributesKey expectedAttributesKey = row.getAsOptionalIdentifier(I_M_ProductPrice.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::get)
				.map(this::toAttributesKey)
				.orElse(AttributesKey.NONE);

		if (AttributeSetInstanceId.ofRepoIdOrNone(productPrice.getM_AttributeSetInstance_ID()).isNone())
		{
			return true;
		}

		final I_M_AttributeSetInstance actualAsi = InterfaceWrapperHelper.load(productPrice.getM_AttributeSetInstance_ID(), I_M_AttributeSetInstance.class);
		assertThat(actualAsi).isNotNull();

		final AttributesKey actualAttributesKey = toAttributesKey(actualAsi);

		return expectedAttributesKey.equals(actualAttributesKey);
	}

	@NonNull
	private AttributesKey toAttributesKey(@NonNull final I_M_AttributeSetInstance asiRecord)
	{
		return Optional.of(asiRecord)
				.map(I_M_AttributeSetInstance::getM_AttributeSetInstance_ID)
				.map(AttributeSetInstanceId::ofRepoId)
				.map(AttributesKeys::createAttributesKeyFromASIStorageAttributes)
				.filter(Optional::isPresent)
				.map(Optional::get)
				.orElse(AttributesKey.NONE);
	}

	/**
	 * Updates price lists. Columns: {@code Identifier} (or {@code M_PriceList_ID}), optional {@code IsTaxIncluded},
	 * {@code C_Currency.ISO_Code}, {@code C_Country.CountryCode} ({@code none} clears the country).
	 */
	@And("update M_PriceLists:")
	public void updatePriceLists(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_PriceList_ID)
				.forEach(this::updatePriceList);
	}

	private void updatePriceList(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();

		final I_M_PriceList priceList = identifier.lookupNotNullIn(priceListTable);
		row.getAsOptionalBoolean("IsTaxIncluded").ifPresent(priceList::setIsTaxIncluded);
		// changing country/currency of a list that other lists are based on is not re-validated for those lists
		row.getAsOptionalString("C_Currency.ISO_Code")
				.map(CurrencyCode::ofThreeLetterCode)
				.map(currencyRepository::getCurrencyIdByCurrencyCode)
				.ifPresent(currencyId -> priceList.setC_Currency_ID(currencyId.getRepoId()));
		row.getAsOptionalString("C_Country.CountryCode")
				.ifPresent(countryCode -> priceList.setC_Country_ID("none".equalsIgnoreCase(countryCode) ? -1 : countryDAO.retrieveCountryByCountryCode(countryCode).getC_Country_ID()));

		save(priceList);
		priceListTable.putOrReplace(identifier, priceList);
	}

}