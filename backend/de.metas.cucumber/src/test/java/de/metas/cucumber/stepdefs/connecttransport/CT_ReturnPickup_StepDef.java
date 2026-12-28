package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupCancelService;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.i18n.AdMessageKey;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions of the return pickups ({@code M_ReturnPickup}) that Connect-Transport collects together with a delivery to the same address.
 * The pickups go into the run's files with the send steps of {@link CT_Send_StepDef}; this class creates and validates the pickup records.
 *
 * @see M_ReturnPickup_StepDefData
 */
@RequiredArgsConstructor
public class CT_ReturnPickup_StepDef
{
	private static final ImmutableSet<String> KNOWN_VALIDATE_COLUMNS = ImmutableSet.of(
			I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID,
			I_M_ReturnPickup.COLUMNNAME_ReturnPickupStatus,
			I_M_ReturnPickup.COLUMNNAME_CT_StopKey,
			I_M_ReturnPickup.COLUMNNAME_CT_RunDate,
			I_M_ReturnPickup.COLUMNNAME_CT_TourType,
			I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent,
			I_M_ReturnPickup.COLUMNNAME_CT_ResultCode,
			I_M_ReturnPickup.COLUMNNAME_CT_ReEntryFromRunDate);

	@NonNull private final M_ReturnPickup_StepDefData returnPickupTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final ReturnPickupCancelService cancelService = SpringContextHolder.instance.getBean(ReturnPickupCancelService.class);

	/**
	 * Creates open return pickups as the dispatcher enters them in the window "Rückholung" without an original shipment line;
	 * the save sets the product's stock UOM.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) identifier of the new pickup<br>
	 *   <b>C_BPartner_ID</b> — (required) identifier of the customer<br>
	 *   <b>C_BPartner_Location_ID</b> — (required) identifier of the ship-to location of that customer the tyres are collected from<br>
	 *   <b>M_Product_ID</b> — (required) identifier of the product<br>
	 *   <b>Qty</b> — (required) the quantity to collect<br>
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Given CT: metasfresh contains M_ReturnPickups:
	 *   | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
	 *   | pickup1    | customer      | location               | tyreA        | 2   |
	 * }</pre>
	 */
	@Given("^CT: metasfresh contains M_ReturnPickups:$")
	public void createReturnPickups(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createReturnPickup);
	}

	private void createReturnPickup(@NonNull final DataTableRow row)
	{
		final I_M_ReturnPickup pickup = InterfaceWrapperHelper.newInstance(I_M_ReturnPickup.class);
		pickup.setC_BPartner_ID(row.getAsIdentifier(I_M_ReturnPickup.COLUMNNAME_C_BPartner_ID).lookupNotNullIn(bpartnerTable).getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(row.getAsIdentifier(I_M_ReturnPickup.COLUMNNAME_C_BPartner_Location_ID).lookupNotNullIn(bpartnerLocationTable).getC_BPartner_Location_ID());
		pickup.setM_Product_ID(row.getAsIdentifier(I_M_ReturnPickup.COLUMNNAME_M_Product_ID).lookupNotNullIn(productTable).getM_Product_ID());
		pickup.setQty(row.getAsBigDecimal(I_M_ReturnPickup.COLUMNNAME_Qty));
		InterfaceWrapperHelper.saveRecord(pickup);
		row.getAsIdentifier().put(returnPickupTable, pickup);
	}

	/**
	 * Cancels the return pickup as the process "Stornieren" of the window "Rückholung" does.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the return pickup pickup1 is cancelled
	 * }</pre>
	 */
	@When("^CT: the return pickup (\\S+) is cancelled$")
	public void cancel(@NonNull final String pickupIdentifier)
	{
		cancelService.cancel(idOf(pickupIdentifier));
	}

	/**
	 * Asserts that cancelling the return pickup is refused with the given AD_Message key and changes nothing.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: cancelling the return pickup pickup2 is refused with de.metas.connecttransport.ReturnPickupFinallySent
	 * }</pre>
	 */
	@Then("^CT: cancelling the return pickup (\\S+) is refused with (\\S+)$")
	public void cancelRefused(@NonNull final String pickupIdentifier, @NonNull final String messageKey)
	{
		final I_M_ReturnPickup before = returnPickupTable.get(pickupIdentifier);
		InterfaceWrapperHelper.refresh(before);
		final String statusBefore = before.getReturnPickupStatus();

		StepDefUtil.assertThrowsWithAdMessage(() -> cancelService.cancel(idOf(pickupIdentifier)), AdMessageKey.of(messageKey));

		InterfaceWrapperHelper.refresh(before);
		assertThat(before.getReturnPickupStatus()).as("status of %s", pickupIdentifier).isEqualTo(statusBefore);
	}

	private ReturnPickupId idOf(@NonNull final String pickupIdentifier)
	{
		return ReturnPickupId.ofRepoId(returnPickupTable.get(pickupIdentifier).getM_ReturnPickup_ID());
	}

	/**
	 * Validates the status and the Connect-Transport columns of return pickups, read from the database. A column the step does not read fails the step;
	 * {@code null} asserts that the value is not set.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ReturnPickup_ID</b> — (required) identifier of the pickup<br>
	 *   <b>ReturnPickupStatus</b> — (optional) {@code O} open, {@code S} sent, {@code P} picked up, {@code R} received, {@code X} cancelled<br>
	 *   <b>CT_StopKey</b> — (optional) expected stop key, with the identifier of the location, see {@link CTStopKeyExpectation}<br>
	 *   <b>CT_RunDate</b> — (optional) {@code yyyy-MM-dd}<br>
	 *   <b>CT_TourType</b> — (optional) {@code N} or {@code T}<br>
	 *   <b>IsCT_FinalSent</b> — (optional) whether the final send of its run carried the pickup<br>
	 *   <b>CT_ResultCode</b> — (optional) the result code Connect-Transport reported<br>
	 *   <b>CT_ReEntryFromRunDate</b> — (optional) {@code yyyy-MM-dd}: the run CT reported it not done in<br>
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: validate M_ReturnPickup:
	 *   | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                    | IsCT_FinalSent |
	 *   | pickup1           | S                  | 20261123-N-location-P-0-55500 | N              |
	 * }</pre>
	 */
	@Then("^CT: validate M_ReturnPickup:$")
	public void validate(@NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, KNOWN_VALIDATE_COLUMNS);
		rows.setAdditionalRowIdentifierColumnName(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.forEach(row -> {
					final I_M_ReturnPickup pickup = row.getAsIdentifier().lookupNotNullIn(returnPickupTable);
					InterfaceWrapperHelper.refresh(pickup);
					validate(row, pickup);
				});
	}

	private void validate(@NonNull final DataTableRow row, @NonNull final I_M_ReturnPickup pickup)
	{
		final SoftAssertions softly = new SoftAssertions();
		assertNullableString(row, I_M_ReturnPickup.COLUMNNAME_ReturnPickupStatus, pickup.getReturnPickupStatus(), softly);
		row.getAsOptionalString(I_M_ReturnPickup.COLUMNNAME_CT_StopKey)
				.ifPresent(expected -> softly.assertThat(StringUtils.trimBlankToNull(pickup.getCT_StopKey()))
						.as(I_M_ReturnPickup.COLUMNNAME_CT_StopKey)
						.isEqualTo(CTStopKeyExpectation.resolve(expected, bpartnerLocationTable).orElse(null)));
		assertNullableDate(row, I_M_ReturnPickup.COLUMNNAME_CT_RunDate, pickup.getCT_RunDate(), softly);
		assertNullableString(row, I_M_ReturnPickup.COLUMNNAME_CT_TourType, pickup.getCT_TourType(), softly);
		row.getAsOptionalInt(I_M_ReturnPickup.COLUMNNAME_CT_ResultCode)
				.ifPresent(expected -> softly.assertThat(pickup.getCT_ResultCode()).as(I_M_ReturnPickup.COLUMNNAME_CT_ResultCode).isEqualTo(expected));
		assertNullableDate(row, I_M_ReturnPickup.COLUMNNAME_CT_ReEntryFromRunDate, pickup.getCT_ReEntryFromRunDate(), softly);
		row.getAsOptionalBoolean(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent)
				.ifPresent(expected -> softly.assertThat(pickup.isCT_FinalSent()).as(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent).isEqualTo(expected));
		softly.assertAll();
	}

	private static void assertNullableString(@NonNull final DataTableRow row, @NonNull final String columnName, @Nullable final String actual, @NonNull final SoftAssertions softly)
	{
		row.getAsOptionalString(columnName)
				.ifPresent(expected -> softly.assertThat(StringUtils.trimBlankToNull(actual)).as(columnName).isEqualTo(DataTableUtil.nullToken2Null(expected)));
	}

	/** Compares the calendar date ({@code yyyy-MM-dd}); a {@code null} cell asserts that the date is not set. */
	private static void assertNullableDate(@NonNull final DataTableRow row, @NonNull final String columnName, @Nullable final Timestamp actual, @NonNull final SoftAssertions softly)
	{
		row.getAsOptionalString(columnName)
				.ifPresent(expected -> softly.assertThat(actual != null ? actual.toLocalDateTime().toLocalDate() : null)
						.as(columnName)
						.isEqualTo(Optional.ofNullable(DataTableUtil.nullToken2Null(expected)).map(LocalDate::parse).orElse(null)));
	}
}
