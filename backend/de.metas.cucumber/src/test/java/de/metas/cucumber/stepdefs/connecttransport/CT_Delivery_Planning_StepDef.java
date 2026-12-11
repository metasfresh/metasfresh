package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.deliveryplanning.M_Delivery_Planning_StepDefData;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_M_Delivery_Planning;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Validates the Connect-Transport columns of delivery plannings: the stop a planning was sent in, its CT status and result.
 * The other columns of a planning are validated by {@code validate M_Delivery_Planning:}.
 */
@RequiredArgsConstructor
public class CT_Delivery_Planning_StepDef
{
	private static final ImmutableSet<String> KNOWN_COLUMNS = ImmutableSet.of(
			I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID,
			I_M_Delivery_Planning.COLUMNNAME_CT_StopKey,
			I_M_Delivery_Planning.COLUMNNAME_CT_TourType,
			I_M_Delivery_Planning.COLUMNNAME_CT_Status,
			I_M_Delivery_Planning.COLUMNNAME_CT_ResultText,
			I_M_Delivery_Planning.COLUMNNAME_CT_RunDate,
			I_M_Delivery_Planning.COLUMNNAME_CT_DeliveryDate,
			I_M_Delivery_Planning.COLUMNNAME_CT_ReEntryFromRunDate,
			I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo,
			I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID,
			I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent,
			I_M_Delivery_Planning.COLUMNNAME_PlannedLoadedQuantity);

	@NonNull private final M_Delivery_Planning_StepDefData deliveryPlanningTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;

	/**
	 * Asserts the Connect-Transport columns of delivery plannings known by identifier. A column the step does not read fails the step.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Delivery_Planning_ID</b> — (required, identifier-ref) the planning<br>
	 *   <b>CT_StopKey</b> — (optional, null-allowed) expected stop key, with the identifier of the delivery location, see {@link CTStopKeyExpectation}<br>
	 *   <b>CT_TourType</b>, <b>CT_Status</b>, <b>CT_ResultText</b> — (optional, null-allowed) expected tour type, status and result text<br>
	 *   <b>CT_RunDate</b>, <b>CT_DeliveryDate</b>, <b>CT_ReEntryFromRunDate</b> — (optional, null-allowed) expected dates ({@code yyyy-MM-dd})<br>
	 *   <b>CT_StopSeqNo</b> — (optional, null-allowed) expected stop sequence number; {@code null} asserts none (0)<br>
	 *   <b>CT_Tour_ID</b> — (optional) only {@code null}: asserts that the planning has no Connect-Transport tour<br>
	 *   <b>IsCT_FinalSent</b> — (optional) expected flag "sent with the final Connect-Transport send"<br>
	 *   <b>PlannedLoadedQuantity</b> — (optional) expected planned quantity, compared by value<br>
	 * @cucumber.depends StepDefData: M_Delivery_Planning_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
	 *   | M_Delivery_Planning_ID | CT_StopKey                    | CT_Status | IsCT_FinalSent |
	 *   | planning1              | 20261123-N-location-D-0-55500 | O         | N              |
	 * }</pre>
	 */
	@Then("^CT: validate the Connect-Transport columns of M_Delivery_Planning:$")
	public void validate(@NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, KNOWN_COLUMNS);
		rows.setAdditionalRowIdentifierColumnName(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.forEach(row -> validate(row, row.getAsIdentifier().lookupNotNullIn(deliveryPlanningTable)));
	}

	private void validate(@NonNull final DataTableRow row, @NonNull final I_M_Delivery_Planning planning)
	{
		final SoftAssertions softly = new SoftAssertions();
		row.getAsOptionalString(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.ifPresent(expected -> softly.assertThat(StringUtils.trimBlankToNull(planning.getCT_StopKey()))
						.as(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
						.isEqualTo(CTStopKeyExpectation.resolve(expected, bpartnerLocationTable).orElse(null)));
		assertNullableString(row, I_M_Delivery_Planning.COLUMNNAME_CT_TourType, planning.getCT_TourType(), softly);
		assertNullableString(row, I_M_Delivery_Planning.COLUMNNAME_CT_Status, planning.getCT_Status(), softly);
		assertNullableString(row, I_M_Delivery_Planning.COLUMNNAME_CT_ResultText, planning.getCT_ResultText(), softly);
		assertNullableDate(row, I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, planning.getCT_RunDate(), softly);
		assertNullableDate(row, I_M_Delivery_Planning.COLUMNNAME_CT_DeliveryDate, planning.getCT_DeliveryDate(), softly);
		assertNullableDate(row, I_M_Delivery_Planning.COLUMNNAME_CT_ReEntryFromRunDate, planning.getCT_ReEntryFromRunDate(), softly);
		row.getAsOptionalString(I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo)
				.ifPresent(expected -> softly.assertThat(planning.getCT_StopSeqNo()).as(I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo)
						.isEqualTo(Optional.ofNullable(DataTableUtil.nullToken2Null(expected)).map(Integer::parseInt).orElse(0)));
		row.getAsOptionalString(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID)
				.ifPresent(expected -> {
					softly.assertThat(DataTableUtil.nullToken2Null(expected)).as("only null is supported for " + I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID).isNull();
					softly.assertThat(planning.getCT_Tour_ID()).as(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID).isLessThanOrEqualTo(0);
				});
		row.getAsOptionalBoolean(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent)
				.ifPresent(expected -> softly.assertThat(planning.isCT_FinalSent()).as(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent).isEqualTo(expected));
		row.getAsOptionalBigDecimal(I_M_Delivery_Planning.COLUMNNAME_PlannedLoadedQuantity)
				.ifPresent(expected -> softly.assertThat(planning.getPlannedLoadedQuantity()).as(I_M_Delivery_Planning.COLUMNNAME_PlannedLoadedQuantity).isEqualByComparingTo(expected));
		softly.assertAll();
	}

	/** A {@code null} cell asserts that the value is empty. */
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
