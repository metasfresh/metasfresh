/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.cucumber.stepdefs;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.common.util.CoalesceUtil;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.location.CountryId;
import de.metas.location.ICountryDAO;
import de.metas.location.ILocationBL;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Region;
import org.compiere.util.DB;
import org.compiere.util.Env;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Location_ID;
import static org.adempiere.model.InterfaceWrapperHelper.newInstanceOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_C_BPartner_Location.COLUMNNAME_C_BPartner_ID;

@RequiredArgsConstructor
public class C_BPartner_Location_StepDef
{
	private final ICountryDAO countryDAO = Services.get(ICountryDAO.class);
	private final C_BPartner_StepDefData bPartnerTable;
	private final C_BPartner_Location_StepDefData bPartnerLocationTable;
	private final C_Location_StepDefData locationTable;
	private final M_Shipper_StepDefData shipperTable;

	private final TestContext restTestContext;

	private final ILocationBL locationBL = Services.get(ILocationBL.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);

	@Nullable private AdempiereException lastUpdateException = null;

	/**
	 * Creates (or, when a location with the same partner and GLN exists, updates) business partner locations.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias for cross-step reference<br>
	 *   <b>C_BPartner_ID</b> — (required, identifier-ref) the location's business partner<br>
	 *   <b>GLN</b> — (optional) the location's GLN; also the key of the upsert<br>
	 *   <b>ExternalId</b> — (optional) the location's external identifier (e.g. the ID an import file uses for it)<br>
	 *   <b>IsShipTo</b>, <b>IsShipToDefault</b>, <b>IsBillTo</b>, <b>IsBillToDefault</b>, <b>IsRemitTo</b> — (optional) location flags<br>
	 *   <b>C_Location_ID.Identifier</b> — (optional, identifier-ref) existing C_Location; when omitted, a new address is created from the columns below<br>
	 *   <b>C_Country_ID</b> — (optional) country code of the new address; defaults to the test default country<br>
	 *   <b>Address1</b>..<b>Address4</b>, <b>City</b>, <b>Postal</b>, <b>Postal_Add</b> — (optional) fields of the new address<br>
	 *   <b>C_Region_ID</b> — (optional) name of a region of the new address' country (e.g. {@code Nordrhein-Westfalen})<br>
	 *   <b>Latitude, Longitude</b> — (optional) the geo coordinates of the new address<br>
	 *   <b>VATaxID</b> — (optional) the VAT ID of the location itself, as opposed to the partner's<br>
	 *   <b>EMail</b>, <b>Name</b>, <b>BPartnerName</b>, <b>Phone</b>, <b>Attention</b>, <b>IsPreAdviceRequired</b> — (optional) further location fields<br>
	 *   <b>M_Shipper_ID</b> — (optional, identifier-ref) the location's shipper<br>
	 *   <b>C_BPartner_Location_ID</b> — (optional) explicit record ID<br>
	 *   <b>REST.Context.C_BPartner_Location_ID</b> — (optional) REST test-context variable that receives the record ID<br>
	 * @cucumber.depends StepDefData: C_BPartner_StepDefData, C_Location_StepDefData, M_Shipper_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And metasfresh contains C_BPartner_Locations:
	 *   | Identifier   | C_BPartner_ID | ExternalId | C_Country_ID | Address1      | City | Postal | C_Region_ID         |
	 *   | mainLocation | customer      | MAIN       | DE           | Hauptstr. 1   | Köln | 50667  | Nordrhein-Westfalen |
	 * </pre>
	 * <pre>
	 * Given metasfresh contains C_BPartner_Locations:
	 *   | Identifier | GLN           | C_BPartner_ID | IsShipTo | C_Country_ID | VATaxID        |
	 *   | location   | 4077777000103 | partner       | true     | NL           | NL100000010B01 |
	 * </pre>
	 */
	@Given("metasfresh contains C_BPartner_Locations:")
	public void createC_BPartner_Location(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createC_BPartner_Location);
	}

	/**
	 * Updates existing {@code C_BPartner_Location} records.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_BPartner_Location_ID.Identifier</b> — (required) step-def identifier of the C_BPartner_Location to update<br>
	 *                   <b>EMail</b> — (optional) new email address; use {@code null} token to clear<br>
	 *                   <b>GLN</b> — (optional) new GLN; use {@code null} token to clear<br>
	 *                   <b>VATaxID</b> — (optional) new VAT-ID value; use {@code null} token to clear<br>
	 *                   <b>DeliveryInfo</b> — (optional) standing delivery note of this address (e.g. for the driver)<br>
	 *                   <b>C_Location_ID</b> — (optional, identifier-ref) a {@code C_Location} to use as the new address<br>
	 * @cucumber.example
	 * <pre>
	 * And update C_BPartner_Location:
	 *   | C_BPartner_Location_ID.Identifier | OPT.GLN       |
	 *   | bpLocation                        | 1234567890123 |
	 * </pre>
	 */
	@Given("update C_BPartner_Location:")
	public void update_C_BPartner_Location(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updateCBPartnerLocation);
	}

	/**
	 * Attempts to update a C_BPartner_Location and expects an {@link AdempiereException} to be thrown.
	 * The exception is stored in {@link #lastUpdateException} for subsequent assertion steps.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_BPartner_Location_ID.Identifier</b> — (required) step-def identifier of the C_BPartner_Location to update<br>
	 *                   <b>VATaxID</b> — (optional) new VAT-ID value (expected to fail validation)<br>
	 * @cucumber.example
	 * <pre>
	 * When update C_BPartner_Location expecting error:
	 *   | C_BPartner_Location_ID.Identifier | VATaxID  |
	 *   | bpl_tc1                           | ATU1234  |
	 * </pre>
	 */
	@When("update C_BPartner_Location expecting error:")
	public void update_c_bpartner_location_expecting_error(@NonNull final DataTable dataTable)
	{
		lastUpdateException = null;
		try
		{
			DataTableRows.of(dataTable).forEach(this::updateCBPartnerLocation);
		}
		catch (final AdempiereException e)
		{
			lastUpdateException = e;
		}
	}

	/**
	 * Asserts that the most recent {@code update C_BPartner_Location expecting error:} step did throw an {@link AdempiereException}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then an AdempiereException was thrown during the last C_BPartner_Location update
	 * </pre>
	 */
	@Then("an AdempiereException was thrown during the last C_BPartner_Location update")
	public void assertLastLocationUpdateExceptionWasThrown()
	{
		assertThat(lastUpdateException)
				.as("Expected an AdempiereException to be thrown during the last C_BPartner_Location update, but none was thrown")
				.isNotNull();
	}

	/**
	 * Cucumber trims data-table cells, so a GLN with trailing whitespace cannot come from a table.
	 * This step enters the location's GLN with one trailing space (like a manual entry) and
	 * verifies that the GLN is stored trimmed.
	 */
	@Given("the GLN of C_BPartner_Location {string} is entered with a trailing space")
	public void enter_GLN_with_trailing_space(@NonNull final String bpLocationIdentifier)
	{
		final I_C_BPartner_Location bpLocation = bPartnerLocationTable.get(bpLocationIdentifier);
		assertThat(bpLocation).isNotNull();

		final String gln = bpLocation.getGLN();
		assertThat(gln).as("GLN of " + bpLocationIdentifier).isNotBlank();

		bpLocation.setGLN(gln + " ");
		saveRecord(bpLocation);

		final String storedGln = DB.getSQLValueStringEx(
				ITrx.TRXNAME_None,
				"SELECT GLN FROM C_BPartner_Location WHERE C_BPartner_Location_ID=?",
				bpLocation.getC_BPartner_Location_ID());
		assertThat(storedGln).as("stored GLN of " + bpLocationIdentifier).isEqualTo(gln);
	}

	@Given("update C_Location of the following C_BPartner_Location")
	public void update_C_Location_of_the_C_BPartner_Location(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			updateLocationOfTheBPartnerLocation(tableRow);
		}
	}

	@Given("load C_BPartner_Location:")
	public void load_bpartner_location(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::load_bpartner_location);
	}

	private void createC_BPartner_Location(@NonNull final DataTableRow tableRow)
	{
		final BPartnerId bpartnerId = tableRow.getAsIdentifier(I_C_BPartner.COLUMNNAME_C_BPartner_ID).lookupIdIn(bPartnerTable);
		final String gln = DataTableUtil.extractStringOrNullForColumnName(tableRow, I_C_BPartner_Location.COLUMNNAME_GLN);

		final I_C_BPartner_Location bPartnerLocationRecord = CoalesceUtil.coalesceSuppliers(
				() -> queryBL.createQueryBuilder(I_C_BPartner_Location.class)
						.addEqualsFilter(I_C_BPartner_Location.COLUMNNAME_C_BPartner_ID, bpartnerId)
						.addEqualsFilter(I_C_BPartner_Location.COLUMNNAME_GLN, gln)
						.create()
						.firstOnlyOrNull(I_C_BPartner_Location.class),
				() -> newInstanceOutOfTrx(I_C_BPartner_Location.class));

		assertThat(bPartnerLocationRecord).isNotNull();

		bPartnerLocationRecord.setC_BPartner_ID(bpartnerId.getRepoId());
		bPartnerLocationRecord.setGLN(gln);

		tableRow.getAsOptionalBoolean(I_C_BPartner_Location.COLUMNNAME_IsShipToDefault).ifPresent(bPartnerLocationRecord::setIsShipToDefault);

		final boolean isShipTo = tableRow.getAsOptionalBoolean(I_C_BPartner_Location.COLUMNNAME_IsShipTo).orElse(bPartnerLocationRecord.isShipToDefault());
		bPartnerLocationRecord.setIsShipTo(isShipTo);

		tableRow.getAsOptionalBoolean(I_C_BPartner_Location.COLUMNNAME_IsBillToDefault).ifPresent(bPartnerLocationRecord::setIsBillToDefault);
		tableRow.getAsOptionalBoolean(I_C_BPartner_Location.COLUMNNAME_IsRemitTo).ifPresent(bPartnerLocationRecord::setIsRemitTo);

		final boolean isBillTo = tableRow.getAsOptionalBoolean(I_C_BPartner_Location.COLUMNNAME_IsBillTo).orElse(bPartnerLocationRecord.isBillToDefault());
		bPartnerLocationRecord.setIsBillTo(isBillTo);

		final String locationIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_C_Location_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(locationIdentifier))
		{
			final I_C_Location location = locationTable.get(locationIdentifier);
			assertThat(location).isNotNull();

			bPartnerLocationRecord.setC_Location_ID(location.getC_Location_ID());
			bPartnerLocationRecord.setAddress(locationBL.mkAddress(location));
		}
		else
		{
			final CountryId countryId = tableRow.getAsOptionalString("C_Country_ID")
					.map(countryDAO::getCountryIdByCountryCode)
					.orElse(StepDefConstants.COUNTRY_ID);

			final I_C_Location locationRecord = InterfaceWrapperHelper.newInstance(I_C_Location.class);
			locationRecord.setC_Country_ID(countryId.getRepoId());

			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_City).ifPresent(locationRecord::setCity);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Postal).ifPresent(locationRecord::setPostal);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Address1).ifPresent(locationRecord::setAddress1);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Address2).ifPresent(locationRecord::setAddress2);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Address3).ifPresent(locationRecord::setAddress3);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Address4).ifPresent(locationRecord::setAddress4);
			tableRow.getAsOptionalBigDecimal(I_C_Location.COLUMNNAME_Latitude).ifPresent(locationRecord::setLatitude);
			tableRow.getAsOptionalBigDecimal(I_C_Location.COLUMNNAME_Longitude).ifPresent(locationRecord::setLongitude);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_Postal_Add).ifPresent(locationRecord::setPostal_Add);
			tableRow.getAsOptionalString(I_C_Location.COLUMNNAME_C_Region_ID)
					.map(regionName -> getRegionByName(countryId, regionName))
					.ifPresent(region -> locationRecord.setC_Region_ID(region.getC_Region_ID()));

			saveRecord(locationRecord);

			bPartnerLocationRecord.setC_Location_ID(locationRecord.getC_Location_ID());
		}

		final String emailLocation = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_EMail);
		if (Check.isNotBlank(emailLocation))
		{
			bPartnerLocationRecord.setEMail(emailLocation);
		}

		final String name = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_Name);
		if (Check.isNotBlank(name))
		{
			bPartnerLocationRecord.setName(name);
		}

		tableRow.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_VATaxID)
				.filter(Check::isNotBlank)
				.ifPresent(bPartnerLocationRecord::setVATaxID);

		final String bpLocationBPartnerName = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_BPartnerName);
		if (Check.isNotBlank(bpLocationBPartnerName))
		{
			bPartnerLocationRecord.setBPartnerName(bpLocationBPartnerName);
		}

		final String phone = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_Phone);
		if (Check.isNotBlank(phone))
		{
			bPartnerLocationRecord.setPhone(phone);
		}

		tableRow.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_ExternalId)
				.ifPresent(bPartnerLocationRecord::setExternalId);

		tableRow.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_Attention)
				.ifPresent(bPartnerLocationRecord::setAttention);

		tableRow.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_IsPreAdviceRequired)
				.ifPresent(bPartnerLocationRecord::setIsPreAdviceRequired);

		tableRow.getAsOptionalIdentifier(I_C_BPartner_Location.COLUMNNAME_M_Shipper_ID)
				.map(shipperTable::getId)
				.ifPresent(shipperId -> bPartnerLocationRecord.setM_Shipper_ID(shipperId.getRepoId()));

		final Integer bpartnerLocationId = DataTableUtil.extractIntegerOrNullForColumnName(tableRow, "OPT." + I_C_BPartner_Location.COLUMNNAME_C_BPartner_Location_ID);
		if (bpartnerLocationId != null && bpartnerLocationId > 0)
		{
			bPartnerLocationRecord.setC_BPartner_Location_ID(bpartnerLocationId);
		}

		saveRecord(bPartnerLocationRecord);

		tableRow.getAsOptionalIdentifier("REST.Context.C_BPartner_Location_ID")
				.ifPresent(id -> restTestContext.setVariable(id.getAsString(), bPartnerLocationRecord.getC_BPartner_Location_ID()));

		bPartnerLocationTable.putOrReplace(tableRow.getAsIdentifier(), bPartnerLocationRecord);
	}

	@NonNull
	private I_C_Region getRegionByName(@NonNull final CountryId countryId, @NonNull final String regionName)
	{
		return countryDAO.retrieveRegions(Env.getCtx(), countryId.getRepoId())
				.stream()
				.filter(region -> regionName.equals(region.getName()))
				.findFirst()
				.orElseThrow(() -> new AdempiereException("No C_Region found for name=" + regionName + " and " + countryId));
	}

	private void load_bpartner_location(@NonNull final DataTableRow tableRow)
	{
		final String bpartnerLocationIdentifier = tableRow.getAsIdentifier(COLUMNNAME_C_BPartner_Location_ID + "." + StepDefDataIdentifier.SUFFIX).getAsString();

		final int id = tableRow.getAsOptionalInt(COLUMNNAME_C_BPartner_Location_ID).orElse(-1);
		if (id > 0)
		{
			bPartnerLocationTable.putOrReplace(bpartnerLocationIdentifier, InterfaceWrapperHelper.load(id, I_C_BPartner_Location.class));
			return;
		}

		final String bpartnerIdentifier = tableRow.getAsIdentifier(COLUMNNAME_C_BPartner_ID).getAsString();
		final Integer bpartnerId = bPartnerTable.getOptional(bpartnerIdentifier)
				.map(I_C_BPartner::getC_BPartner_ID)
				.orElseGet(() -> Integer.parseInt(bpartnerIdentifier));

		final int bpartnerLocationRepoId = tableRow.getAsInt(COLUMNNAME_C_BPartner_Location_ID);
		final BPartnerLocationId bPartnerLocationId = BPartnerLocationId.ofRepoId(bpartnerId, bpartnerLocationRepoId);

		final I_C_BPartner_Location bpartnerLocation = bpartnerDAO.getBPartnerLocationByIdInTrx(bPartnerLocationId);
		assertThat(bpartnerLocation).isNotNull();

		bPartnerLocationTable.put(bpartnerLocationIdentifier, bpartnerLocation);
	}

	private void updateCBPartnerLocation(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier bPartnerLocationIdentifier = row.getAsIdentifier(I_C_BPartner_Location.COLUMNNAME_C_BPartner_Location_ID);

		final Integer bPartnerLocationID = bPartnerLocationTable.getOptional(bPartnerLocationIdentifier)
				.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
				.orElseGet(() -> Integer.parseInt(bPartnerLocationIdentifier.getAsString()));

		final I_C_BPartner_Location bPartnerLocation = InterfaceWrapperHelper.load(bPartnerLocationID, I_C_BPartner_Location.class);

		row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_EMail)
				.filter(Check::isNotBlank)
				.ifPresent(email -> bPartnerLocation.setEMail(DataTableUtil.nullToken2Null(email)));

		row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_GLN)
				.filter(Check::isNotBlank)
				.ifPresent(gln -> bPartnerLocation.setGLN(DataTableUtil.nullToken2Null(gln)));

		row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_VATaxID)
				.ifPresent(vataxId -> bPartnerLocation.setVATaxID(DataTableUtil.nullToken2Null(vataxId)));

		row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_DeliveryInfo).ifPresent(bPartnerLocation::setDeliveryInfo);
		row.getAsOptionalIdentifier(I_C_BPartner_Location.COLUMNNAME_C_Location_ID)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.map(locationIdentifier -> locationIdentifier.lookupNotNullIn(locationTable))
				.ifPresent(location -> {
					bPartnerLocation.setC_Location_ID(location.getC_Location_ID());
					bPartnerLocation.setAddress(locationBL.mkAddress(location));
				});

		saveRecord(bPartnerLocation);
		bPartnerLocationTable.putOrReplace(bPartnerLocationIdentifier, bPartnerLocation);
	}

	private void updateLocationOfTheBPartnerLocation(@NonNull final Map<String, String> tableRow)
	{
		final String bPartnerLocationIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_C_BPartner_Location.COLUMNNAME_C_BPartner_Location_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

		final Integer bPartnerLocationID = bPartnerLocationTable.getOptional(bPartnerLocationIdentifier)
				.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
				.orElseGet(() -> Integer.parseInt(bPartnerLocationIdentifier));

		final I_C_BPartner_Location bPartnerLocationRecord = InterfaceWrapperHelper.load(bPartnerLocationID, I_C_BPartner_Location.class);

		final I_C_Location locationRecord = InterfaceWrapperHelper.load(bPartnerLocationRecord.getC_Location_ID(), I_C_Location.class);

		final String address1 = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Location.COLUMNNAME_Address1);

		if (Check.isNotBlank(address1))
		{
			locationRecord.setAddress1(address1);
		}

		final String address2 = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Location.COLUMNNAME_Address2);

		if (Check.isNotBlank(address2))
		{
			locationRecord.setAddress2(address2);
		}

		final String address3 = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Location.COLUMNNAME_Address3);

		if (Check.isNotBlank(address3))
		{
			locationRecord.setAddress3(address3);
		}

		saveRecord(locationRecord);
	}

	@And("validate C_BPartner_Location:")
	public void validate_C_BPartner_Location(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final SoftAssertions softly = new SoftAssertions();

			final StepDefDataIdentifier bpLocationIdentifier = row.getAsIdentifier(I_C_BPartner_Location.COLUMNNAME_C_BPartner_Location_ID);
			final I_C_BPartner_Location bpLocation = bPartnerLocationTable.get(bpLocationIdentifier);

			row.getAsOptionalIdentifier(I_C_BPartner_Location.COLUMNNAME_C_BPartner_ID)
					.ifPresent(bpId -> softly.assertThat(bpLocation.getC_BPartner_ID()).as("C_BPartner_ID")
							.isEqualTo(bPartnerTable.get(bpId).getC_BPartner_ID()));

			row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_Name)
					.map(DataTableUtil::nullToken2Null)
					.ifPresent(v -> softly.assertThat(bpLocation.getName()).as("Name").isEqualTo(v));

			row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_GLN)
					.map(DataTableUtil::nullToken2Null)
					.ifPresent(v -> softly.assertThat(bpLocation.getGLN()).as("GLN").isEqualTo(v));

			row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_VATaxID)
					.map(DataTableUtil::nullToken2Null)
					.ifPresent(v -> softly.assertThat(bpLocation.getVATaxID()).as("VATaxID").isEqualTo(v));

			row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_Attention)
					.map(DataTableUtil::nullToken2Null)
					.ifPresent(v -> softly.assertThat(bpLocation.getAttention()).as("Attention").isEqualTo(v));

			row.getAsOptionalString(I_C_BPartner_Location.COLUMNNAME_IsPreAdviceRequired)
					.map(DataTableUtil::nullToken2Null)
					.ifPresent(v -> softly.assertThat(bpLocation.getIsPreAdviceRequired()).as("IsPreAdviceRequired").isEqualTo(v));

			softly.assertAll();
		});
	}
}