package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.JsonObjectMapperHolder;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.rest.JsonCTEventsRequest;
import de.metas.connecttransport.rest.JsonCTPodRequest;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.api.APIRequest;
import de.metas.cucumber.stepdefs.api.RESTUtil;
import de.metas.cucumber.stepdefs.deliveryplanning.M_Delivery_Planning_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOut_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.inout.ShipmentScheduleId;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Delivery_Planning;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions of the Connect-Transport feedback: the result of a stop and its proof-of-delivery PDF, posted through the real REST endpoints the
 * poller of the feedback files uses, and the attachments that end up on the shipment or the delivery planning of the stop.
 * <p>
 * The stop is named by its shipment schedule: the key of the schedule's current delivery planning is the {@code ORDER_KEY} of the posted event and
 * the stop key of the PDF file name.
 *
 * @see CT_Send_StepDef
 */
@RequiredArgsConstructor
public class CT_Result_StepDef
{
	private static final Pattern STOP_PLACEHOLDER = Pattern.compile("\\{stop:([^}]+)}");
	private static final long ATTACHMENTS_MAX_WAIT_MS = 30_000;
	private static final String ENDPOINT_EVENTS = "/api/v2/connecttransport/events";
	private static final String ENDPOINT_POD = "/api/v2/connecttransport/pod";
	private static final String COLUMN_EventType = "EventType";
	private static final String COLUMN_EventTime = "EventTime";
	private static final String COLUMN_ResultCode = "ResultCode";
	private static final String COLUMN_ResultText = "OPT.ResultText";
	private static final String COLUMN_ResultSignee = "OPT.ResultSignee";
	private static final String COLUMN_NamesPdf = "OPT.NamesPdf";
	private static final String COLUMN_FileName = "FileName";
	private static final String COLUMN_Document = "Document";
	private static final String COLUMN_ContentContains = "OPT.ContentContains";

	@NonNull private final CTDeliveryPlanningRepository deliveryPlanningRepository = SpringContextHolder.instance.getBean(CTDeliveryPlanningRepository.class);
	@NonNull private final AttachmentEntryService attachmentEntryService = SpringContextHolder.instance.getBean(AttachmentEntryService.class);

	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_Delivery_Planning_StepDefData deliveryPlanningTable;
	@NonNull private final M_InOut_StepDefData shipmentTable;

	/**
	 * Posts the result event of the stop of a shipment schedule to {@code POST /api/v2/connecttransport/events}, as the poller does with a feedback file.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>EventType</b> — (required) {@code order_finished}, {@code order_cancelled}, ...<br>
	 *   <b>EventTime</b> — (required) the time of the event as ISO offset date-time; it is the {@code EVENT_TIMESTAMP}<br>
	 *   <b>ResultCode</b> — (required) {@code ORDER_RESULT_CODE}<br>
	 *   <b>OPT.ResultText</b> — (optional) {@code ORDER_RESULT_TEXT}<br>
	 *   <b>OPT.ResultSignee</b> — (optional) the signee<br>
	 *   <b>OPT.NamesPdf</b> — (optional, default N) {@code Y}: the event names the proof-of-delivery PDF {@code Z_<stop key>.pdf}, so the result waits for it
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the result of the stop of shipment schedule schedule1 is posted:
	 *   | EventType      | EventTime                 | ResultCode | OPT.ResultText         | OPT.NamesPdf |
	 *   | order_finished | 2026-11-23T16:10:00+01:00 | 29999      | Vor der Tür abgestellt | Y            |
	 * }</pre>
	 */
	@When("^CT: the result of the stop of shipment schedule (\\S+) is posted:$")
	public void postResult(@NonNull final String scheduleIdentifier, @NonNull final DataTable dataTable) throws IOException
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_EventType, COLUMN_EventTime, COLUMN_ResultCode, COLUMN_ResultText, COLUMN_ResultSignee, COLUMN_NamesPdf));
		final String stopKey = getStopKey(scheduleIdentifier);

		final ImmutableList.Builder<JsonCTEvent> events = ImmutableList.builder();
		for (final DataTableRow row : rows.toList())
		{
			events.add(JsonCTEvent.builder()
					.eventType(row.getAsString(COLUMN_EventType))
					.eventTimestamp(OffsetDateTime.parse(row.getAsString(COLUMN_EventTime)).toInstant().toEpochMilli())
					.orderKey(stopKey)
					.side("Z")
					.resultCode(row.getAsString(COLUMN_ResultCode))
					.resultText(row.getAsOptionalString(COLUMN_ResultText).orElse(""))
					.resultSignee(row.getAsOptionalString(COLUMN_ResultSignee).orElse(""))
					.pdfFileName(row.getAsOptionalBoolean(COLUMN_NamesPdf).isTrue() ? getPdfFileName(stopKey) : "")
					.build());
		}
		post(ENDPOINT_EVENTS, new JsonCTEventsRequest(events.build()));
	}

	/**
	 * Posts the proof-of-delivery PDF of the stop of a shipment schedule to {@code POST /api/v2/connecttransport/pod}, as the poller does with a PDF file.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the proof of delivery PDF of the stop of shipment schedule schedule1 is posted with the content "%PDF-1.4 delivered"
	 * }</pre>
	 */
	@When("^CT: the proof of delivery PDF of the stop of shipment schedule (\\S+) is posted with the content \"(.*)\"$")
	public void postPod(@NonNull final String scheduleIdentifier, @NonNull final String content) throws IOException
	{
		post(ENDPOINT_POD, new JsonCTPodRequest(getPdfFileName(getStopKey(scheduleIdentifier)), content.getBytes(StandardCharsets.ISO_8859_1)));
	}

	/**
	 * Asserts the attachments a shipment or a delivery planning has: exactly these, in any order; waits up to 30 s for them (the link to a shipment completed after the result is an async work package). The document is the {@code ct-doc} tag of the entry.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>FileName</b> — (required) the file name of the attachment; {@code {stop:schedule1}} stands for the stop key of the current planning of shipment schedule {@code schedule1}<br>
	 *   <b>Document</b> — (required) {@code pod} (proof of delivery), {@code note} (delivery note) or {@code poc-depot}<br>
	 *   <b>OPT.ContentContains</b> — (optional) a text the content contains
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_Delivery_Planning_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the attachments of the shipment shipment1 are exactly, in any order:
	 *   | FileName                        | Document | OPT.ContentContains    |
	 *   | Zustellhinweis-{stop:schedule1}.txt | note | Vor der Tür abgestellt |
	 * }</pre>
	 */
	@Then("^CT: the attachments of the (shipment|delivery planning) (\\S+) are exactly, in any order:$")
	public void assertAttachments(@NonNull final String recordType, @NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_FileName, COLUMN_Document, COLUMN_ContentContains));
		final Object record = recordType.equals("shipment") ? shipmentTable.get(identifier) : deliveryPlanningTable.get(identifier);

		// the entries of a stop reach a shipment that is completed after the result by an async work package
		final long deadline = System.currentTimeMillis() + ATTACHMENTS_MAX_WAIT_MS;
		while (true)
		{
			try
			{
				assertAttachments(recordType, identifier, rows, record);
				return;
			}
			catch (final AssertionError ex)
			{
				if (System.currentTimeMillis() > deadline)
				{
					throw ex;
				}
				sleep();
			}
		}
	}

	private void assertAttachments(final String recordType, final String identifier, final DataTableRows rows, final Object record)
	{
		final List<AttachmentEntry> entries = attachmentEntryService.getByReferencedRecord(record);

		final List<String> expected = rows.toList().stream()
				.map(row -> resolveStopKey(row.getAsString(COLUMN_FileName)) + " [" + row.getAsString(COLUMN_Document) + "]")
				.sorted()
				.collect(Collectors.toList());
		final List<String> actual = entries.stream()
				.map(entry -> entry.getFilename() + " [" + entry.getTags().getTagValueOrNull("ct-doc") + "]")
				.sorted()
				.collect(Collectors.toList());
		assertThat(actual).as("attachments of %s %s", recordType, identifier).isEqualTo(expected);

		for (final DataTableRow row : rows.toList())
		{
			final String contentContains = row.getAsOptionalString(COLUMN_ContentContains).orElse(null);
			if (contentContains == null)
			{
				continue;
			}
			final String fileName = resolveStopKey(row.getAsString(COLUMN_FileName));
			final AttachmentEntry entry = entries.stream().filter(candidate -> candidate.getFilename().equals(fileName)).findFirst().get();
			assertThat(new String(attachmentEntryService.retrieveData(entry.getId()), StandardCharsets.UTF_8))
					.as("content of %s", fileName)
					.contains(contentContains);
		}
	}

	/** Replaces every {@code {stop:<shipment schedule identifier>}} by the stop key of that schedule's current planning */
	private String resolveStopKey(final String text)
	{
		final Matcher matcher = STOP_PLACEHOLDER.matcher(text);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			matcher.appendReplacement(result, Matcher.quoteReplacement(getStopKey(matcher.group(1))));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private static void sleep()
	{
		try
		{
			Thread.sleep(500);
		}
		catch (final InterruptedException ex)
		{
			Thread.currentThread().interrupt();
			throw new AdempiereException("Interrupted while waiting for the attachments", ex);
		}
	}

	private String getStopKey(final String scheduleIdentifier)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID());
		final I_M_Delivery_Planning planning = deliveryPlanningRepository.getCurrentPlanning(scheduleId)
				.orElseThrow(() -> new AdempiereException("No current planning of shipment schedule " + scheduleIdentifier));
		assertThat(planning.getCT_StopKey()).as("stop key of the planning of %s", scheduleIdentifier).isNotBlank();
		return planning.getCT_StopKey();
	}

	private static String getPdfFileName(final String stopKey)
	{
		return "Z_" + stopKey + ".pdf";
	}

	private static void post(final String endpointPath, final Object payload) throws IOException
	{
		RESTUtil.performHTTPRequest(APIRequest.builder()
				.authToken(RESTUtil.getAuthToken("metasfresh", "WebUI"))
				.endpointPath(endpointPath)
				.method("POST")
				.payload(JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(payload))
				.expectedStatusCode(200)
				.build());
	}
}
