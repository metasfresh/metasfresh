package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.portal.json.JsonCTPortalLookupResponse;
import de.metas.connecttransport.portal.json.JsonCTPortalOrder;
import de.metas.connecttransport.portal.json.JsonCTPortalProduct;
import de.metas.connecttransport.portal.json.JsonCTPortalStop;
import de.metas.connecttransport.portal.json.JsonCTPortalStopStatus;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.api.APIResponse;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions of the portal lookup of Connect-Transport: the answers of {@code GET /api/v2/connecttransport/portal/…}, called with the generic
 * REST steps. A stop is named by its shipment schedule, as in {@link CT_Result_StepDef}.
 */
@RequiredArgsConstructor
public class CT_Portal_StepDef
{
	private static final String COLUMN_ShipmentSchedule = "ShipmentSchedule";
	private static final String COLUMN_Status = "Status";
	private static final String COLUMN_TourRef = "TourRef";
	private static final String COLUMN_StopNo = "StopNo";
	private static final String COLUMN_ResultCode = "ResultCode";
	private static final String COLUMN_DeliveryNoteContains = "DeliveryNoteContains";
	private static final String COLUMN_ProofOfDelivery = "ProofOfDelivery";
	private static final String COLUMN_ProductQty = "ProductQty";

	@NonNull private final TestContext restTestContext;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final CT_Result_StepDef resultStepDef;

	/**
	 * Puts the stop key of a shipment schedule's stop into a REST context variable, for the paths of the portal calls.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: REST context variable stopKey is the stop key of shipment schedule schedule1
	 * }</pre>
	 */
	@Given("^CT: REST context variable (\\S+) is the stop key of shipment schedule (\\S+)$")
	public void setStopKeyVariable(@NonNull final String variableName, @NonNull final String scheduleIdentifier)
	{
		restTestContext.setVariable(variableName, resultStepDef.getStopKey(scheduleIdentifier));
	}

	/**
	 * Asserts the last REST answer of the portal lookup: exactly the one order, with exactly the stops of the table in that order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>ShipmentSchedule</b> — (required) the schedule whose stop key the stop has<br>
	 *   <b>Status</b> — (required) {@code WAITING_FOR_TOUR}, {@code PLANNED}, {@code DELIVERED}, {@code FAILED}<br>
	 *   <b>TourRef</b>, <b>StopNo</b>, <b>ResultCode</b> — (optional) {@code null} for none<br>
	 *   <b>DeliveryNoteContains</b> — (optional) a text of the delivery note<br>
	 *   <b>ProofOfDelivery</b> — (optional) {@code Y} if the PDF can be downloaded<br>
	 *   <b>ProductQty</b> — (optional) the quantity of the only product of the order on the stop
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the portal answer is the order order_1 with the stops:
	 *   | ShipmentSchedule | Status    | TourRef              | StopNo | ResultCode | DeliveryNoteContains | ProofOfDelivery | ProductQty |
	 *   | schedule1        | DELIVERED | 2026_12_01_Nachttour | 5      | 202        | Unterschrift         | Y               | 4          |
	 * }</pre>
	 */
	@Then("^CT: the portal answer is the order (\\S+) with the stops:$")
	public void assertPortalAnswer(@NonNull final String orderIdentifier, @NonNull final DataTable dataTable) throws Exception
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_ShipmentSchedule, COLUMN_Status, COLUMN_TourRef, COLUMN_StopNo, COLUMN_ResultCode,
				COLUMN_DeliveryNoteContains, COLUMN_ProofOfDelivery, COLUMN_ProductQty));
		final String responseBody = restTestContext.getApiResponseBodyAsString();
		final JsonCTPortalLookupResponse response = restTestContext.getApiResponseBodyAs(JsonCTPortalLookupResponse.class);

		assertThat(response.getOrders()).as("orders of %s", responseBody).hasSize(1);
		final JsonCTPortalOrder order = response.getOrders().get(0);
		assertThat(order.getDocumentNo()).isEqualTo(orderTable.get(orderIdentifier).getDocumentNo());
		final List<DataTableRow> expectedStops = rows.toList();
		assertThat(order.getStops()).as("stops of %s", responseBody).hasSize(expectedStops.size());
		for (int index = 0; index < expectedStops.size(); index++)
		{
			final int i = index;
			final DataTableRow row = expectedStops.get(i);
			final JsonCTPortalStop stop = order.getStops().get(i);
			assertThat(stop.getOrderKey()).as("key of stop %s", i).isEqualTo(resultStepDef.getStopKey(row.getAsString(COLUMN_ShipmentSchedule)));
			assertThat(stop.getStatus()).as("status of stop %s", i).isEqualTo(JsonCTPortalStopStatus.valueOf(row.getAsString(COLUMN_Status)));
			row.getAsOptionalString(COLUMN_TourRef).ifPresent(tourRef -> assertThat(stop.getTourRef()).as("tour of stop %s", i).isEqualTo(DataTableUtil.nullToken2Null(tourRef)));
			row.getAsOptionalString(COLUMN_StopNo).ifPresent(stopNo -> assertThat(stop.getStopNo()).as("position of stop %s", i).isEqualTo(toIntegerOrNull(stopNo)));
			row.getAsOptionalString(COLUMN_ResultCode).ifPresent(code -> assertThat(stop.getResultCode()).as("result code of stop %s", i).isEqualTo(toIntegerOrNull(code)));
			row.getAsOptionalString(COLUMN_DeliveryNoteContains).ifPresent(text -> assertThat(stop.getDeliveryNote()).as("delivery note of stop %s", i).contains(text));
			row.getAsOptionalBoolean(COLUMN_ProofOfDelivery).ifPresent(pod -> assertThat(stop.isProofOfDeliveryAvailable()).as("PDF of stop %s", i).isEqualTo(pod));
			row.getAsOptionalBigDecimal(COLUMN_ProductQty).ifPresent(qty -> assertThat(stop.getProducts()).as("products of stop %s", i)
					.extracting(JsonCTPortalProduct::getQty)
					.usingElementComparator(BigDecimal::compareTo)
					.containsExactly(qty));
		}
	}

	/**
	 * Asserts that the last REST answer is a PDF.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the REST answer is a PDF
	 * }</pre>
	 */
	@Then("^CT: the REST answer is a PDF$")
	public void assertPdf()
	{
		final APIResponse response = restTestContext.getApiResponse();
		assertThat(response.getContentType()).contains("application/pdf");
		assertThat(response.getContent()).startsWith("%PDF-");
	}

	private static Integer toIntegerOrNull(final String value)
	{
		final String valueOrNull = DataTableUtil.nullToken2Null(value);
		return valueOrNull != null ? Integer.valueOf(valueOrNull) : null;
	}
}
