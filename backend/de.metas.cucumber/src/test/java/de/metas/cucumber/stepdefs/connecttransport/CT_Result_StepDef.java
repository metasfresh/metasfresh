package de.metas.cucumber.stepdefs.connecttransport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.common.externalsystem.connecttransport.JsonCTPodRequest;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.rest.JsonCTEventsRequest;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.cucumber.stepdefs.api.APIRequest;
import de.metas.cucumber.stepdefs.api.RESTUtil;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.deliveryplanning.M_Delivery_Planning_StepDefData;
import de.metas.cucumber.stepdefs.note.AD_Note_StepDef;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOut_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.inout.ShipmentScheduleId;
import de.metas.JsonObjectMapperHolder;
import de.metas.logging.LogManager;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.user.UserId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_AD_Role;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.SpringContextHolder;
import org.compiere.util.TimeUtil;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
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
	private static final Pattern PICKUP_NOTICE_PLACEHOLDER = Pattern.compile("\\{pickup:([^}]+)}");
	private static final Pattern STOP_PLACEHOLDER = Pattern.compile("\\{(stop|pickupStop):([^}]+)}");
	/** the notices and the shipment's attachments are written after the commit, the latter by an async work package */
	private static final int MAX_WAIT_SECONDS = 30;
	private static final long CHECKING_INTERVAL_MS = 500;
	private static final Logger logger = LogManager.getLogger(CT_Result_StepDef.class);
	private static final String ENDPOINT_EVENTS = "/api/v2/connecttransport/events";
	private static final String ENDPOINT_POD = "/api/v2/connecttransport/pod";
	private static final String COLUMN_EventType = "EventType";
	private static final String COLUMN_EventTime = "EventTime";
	private static final String COLUMN_ResultCode = "ResultCode";
	private static final String COLUMN_ResultText = "ResultText";
	private static final String COLUMN_ResultSignee = "ResultSignee";
	private static final String COLUMN_NamesPdf = "NamesPdf";
	private static final String COLUMN_FileName = "FileName";
	private static final String COLUMN_Document = "Document";
	private static final String COLUMN_ContentContains = "ContentContains";
	private static final String COLUMN_FileStop = "FileStop";
	private static final String COLUMN_ShipmentSchedule = "ShipmentSchedule";
	private static final String COLUMN_ReturnPickups = "ReturnPickups";
	private static final String COLUMN_TourRef = "TourRef";
	private static final String COLUMN_StopPosition = "StopPosition";
	private static final String COLUMN_DriverName = "DriverName";
	private static final String COLUMN_DriverEMail = "DriverEMail";
	private static final String COLUMN_IsActive = "IsActive";
	private static final String COLUMN_IsFinished = "IsFinished";
	private static final String COLUMN_TourStart = "TourStart";
	private static final String PROCESS_ApplyPendingResults = "CT_ApplyPendingResults";

	@NonNull private final CTDeliveryPlanningRepository deliveryPlanningRepository = SpringContextHolder.instance.getBean(CTDeliveryPlanningRepository.class);
	@NonNull private final AttachmentEntryService attachmentEntryService = SpringContextHolder.instance.getBean(AttachmentEntryService.class);

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_Delivery_Planning_StepDefData deliveryPlanningTable;
	@NonNull private final M_InOut_StepDefData shipmentTable;
	@NonNull private final CT_StepDefData ctSendTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final M_ReturnPickup_StepDefData returnPickupTable;
	@NonNull private final AD_Note_StepDef noteStepDef;

	/** The last key seen of the stop of a shipment schedule: a re-entered planning has no key any more, the notes it keeps are still named after it */
	private final Map<String, String> lastKnownStopKeys = new HashMap<>();
	private final Map<String, String> lastKnownPickupStopKeys = new HashMap<>();
	private boolean isNotifyRoleSet = false;
	/** The highest {@code AD_Note_ID} that existed when the users were set to be notified */
	private int noteIdBaseline = 0;

	/**
	 * Posts the result event of the stop of a shipment schedule to {@code POST /api/v2/connecttransport/events}, as the poller does with a feedback file.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>EventType</b> — (required) {@code order_finished}, {@code order_cancelled}, ...<br>
	 *   <b>EventTime</b> — (required) the time of the event as ISO offset date-time; it is the {@code EVENT_TIMESTAMP}<br>
	 *   <b>ResultCode</b> — (required) {@code ORDER_RESULT_CODE}<br>
	 *   <b>ResultText</b> — (optional) {@code ORDER_RESULT_TEXT}<br>
	 *   <b>ResultSignee</b> — (optional) the signee<br>
	 *   <b>NamesPdf</b> — (optional, default N) {@code Y}: the event names the proof-of-delivery PDF {@code Z_<stop key>.pdf}, so the result waits for it
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the result of the stop of shipment schedule schedule1 is posted:
	 *   | EventType      | EventTime                 | ResultCode | ResultText         | NamesPdf |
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
	 * Posts a feedback file of the carrier (a spec 1.9 fixture) to {@code POST /api/v2/connecttransport/events} as the poller does (the events are made by the poller's import script),
	 * with the stops of the file put on the stops of the scenario: in the events of each listed stop of the file the stop key and the PDF file name get the key of the stop of the
	 * shipment schedule. The events of the stops of the file that are not listed (orders this scenario does not have) are left out.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>FileStop</b> — (required) the key of a stop of the file, without {@code A_} / {@code Z_}<br>
	 *   <b>ShipmentSchedule</b> — (required) identifier of the shipment schedule whose current stop key replaces it<br>
	 *   <b>TourRef</b>, <b>StopPosition</b>, <b>EventTime</b> — (optional) replace {@code TOUR_REF}, {@code NR} and {@code EVENT_TIMESTAMP} (ISO offset date-time) in the events of that stop,
	 *   to make the file a later one of the carrier
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
	 *   | FileStop                      | ShipmentSchedule |
	 *   | 20261201-N-1000101-D-0-12345  | schedule1        |
	 * }</pre>
	 */
	@When("^CT: the feedback file \"([^\"]*)\" is posted for its stops:$")
	public void postFeedbackFileForStops(@NonNull final String fileName, @NonNull final DataTable dataTable) throws IOException
	{
		postFeedbackFile(fileName, DataTableRows.of(dataTable), COLUMN_ShipmentSchedule, row -> getStopKey(row.getAsString(COLUMN_ShipmentSchedule)));
	}

	/**
	 * Posts a feedback file of the carrier with return pickup stops ({@code -P-} keys, rows {@code A_} = customer, {@code Z_} = depot) as
	 * {@link #postFeedbackFileForStops} does: in the events of each listed stop of the file the stop key and the PDF file name get the key the pickups
	 * of the scenario were sent with.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>FileStop</b> — (required) the key of a pickup stop of the file, without {@code A_} / {@code Z_}<br>
	 *   <b>ReturnPickups</b> — (required) identifiers of the return pickups of that stop, comma separated; they share one stop key<br>
	 *   <b>TourRef</b>, <b>StopPosition</b>, <b>EventTime</b> — (optional) as in {@link #postFeedbackFileForStops}
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the feedback file "pickup_order_finished_A_Z.csv" is posted for its pickup stops:
	 *   | FileStop                     | ReturnPickups |
	 *   | 20261201-N-1000108-P-0-12345 | pickup1       |
	 * }</pre>
	 */
	@When("^CT: the feedback file \"([^\"]*)\" is posted for its pickup stops:$")
	public void postFeedbackFileForPickupStops(@NonNull final String fileName, @NonNull final DataTable dataTable) throws IOException
	{
		postFeedbackFile(fileName, DataTableRows.of(dataTable), COLUMN_ReturnPickups, row -> {
			final Set<String> keys = row.getAsIdentifierList(COLUMN_ReturnPickups).stream()
					.map(identifier -> getPickupStopKey(identifier.getAsString()))
					.collect(Collectors.toSet());
			assertThat(keys).as("stop keys of the pickups %s", row.getAsString(COLUMN_ReturnPickups)).hasSize(1);
			return keys.iterator().next();
		});
	}

	private void postFeedbackFile(
			@NonNull final String fileName,
			@NonNull final DataTableRows rows,
			@NonNull final String targetColumn,
			@NonNull final Function<DataTableRow, String> stopKeyOfRow) throws IOException
	{
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_FileStop, targetColumn, COLUMN_TourRef, COLUMN_StopPosition, COLUMN_EventTime));
		final Map<String, DataTableRow> rowsByFileStop = rows.toList().stream()
				.collect(Collectors.toMap(row -> row.getAsString(COLUMN_FileStop), Function.identity()));

		final ObjectNode request = CTFeedbackFile.toEventsRequest(fileName);
		final ArrayNode postedEvents = request.arrayNode();
		final Set<String> foundFileStops = new HashSet<>();
		for (final JsonNode node : request.get("events"))
		{
			final ObjectNode event = (ObjectNode)node;
			final String fileStop = event.get("orderKey").asText();
			final DataTableRow row = rowsByFileStop.get(fileStop);
			if (row == null)
			{
				continue;
			}
			foundFileStops.add(fileStop);
			final String stopKey = stopKeyOfRow.apply(row);
			event.put("orderKey", stopKey);
			event.put("pdfFileName", event.get("pdfFileName").asText().replace(fileStop, stopKey));
			row.getAsOptionalString(COLUMN_TourRef).ifPresent(tourRef -> event.put("tourRef", tourRef));
			row.getAsOptionalInt(COLUMN_StopPosition).ifPresent(position -> event.put("stopPosition", position));
			row.getAsOptionalString(COLUMN_EventTime).ifPresent(time -> event.put("eventTimestamp", OffsetDateTime.parse(time).toInstant().toEpochMilli()));
			postedEvents.add(event);
		}
		assertThat(foundFileStops).as("stops of file %s", fileName).containsAll(rowsByFileStop.keySet());

		request.set("events", postedEvents);
		post(ENDPOINT_EVENTS, request);
	}

	/**
	 * Posts the confirmation PDF of a return pickup (customer side, {@code A_<stop key>.pdf}) to {@code POST /api/v2/connecttransport/pod} as the poller does; the stop key in
	 * the fixture's name is replaced by the one the pickup was sent with.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the confirmation file "A_20261201-N-1000108-P-0-12345.pdf" is posted for the stop of return pickup pickup1
	 * }</pre>
	 */
	@When("^CT: the confirmation file \"A_([^\"]*)\\.pdf\" is posted for the stop of return pickup (\\S+)$")
	public void postPickupConfirmationFile(@NonNull final String fileStopKey, @NonNull final String pickupIdentifier) throws IOException
	{
		final byte[] content = CTFeedbackFile.readPdf("A_" + fileStopKey + ".pdf");
		post(ENDPOINT_POD, new JsonCTPodRequest("A_" + getPickupStopKey(pickupIdentifier) + ".pdf", content));
	}

	/**
	 * Posts a feedback file of the carrier (a spec 1.9 fixture) to {@code POST /api/v2/connecttransport/events} as the poller does, unchanged.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the feedback file "1796200000000_order_finished_driver.one_example.com_Z_351-70001-7700001.csv" is posted as it is
	 * }</pre>
	 */
	@When("^CT: the feedback file \"([^\"]*)\" is posted as it is$")
	public void postFeedbackFileAsItIs(@NonNull final String fileName) throws IOException
	{
		post(ENDPOINT_EVENTS, CTFeedbackFile.toEventsRequest(fileName));
	}

	/**
	 * Posts a proof-of-delivery PDF fixture to {@code POST /api/v2/connecttransport/pod} as the poller does; the stop key in its file name {@code Z_<stop key>.pdf} is the one of the stop of the shipment schedule.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the proof of delivery file "Z_20261217-N-1000104-D-0-12345.pdf" is posted for the stop of shipment schedule schedule1
	 * }</pre>
	 */
	@When("^CT: the proof of delivery file \"Z_([^\"]*)\\.pdf\" is posted for the stop of shipment schedule (\\S+)$")
	public void postPodFile(@NonNull final String fileStopKey, @NonNull final String scheduleIdentifier) throws IOException
	{
		final byte[] content = CTFeedbackFile.readPdf("Z_" + fileStopKey + ".pdf");
		post(ENDPOINT_POD, new JsonCTPodRequest(getPdfFileName(getStopKey(scheduleIdentifier)), content));
	}

	/**
	 * Runs the scheduled process {@code CT_ApplyPendingResults} at the given time: the results that waited for their PDF for the configured time are applied.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the pending results are applied at 2026-11-23T15:11
	 * }</pre>
	 */
	@When("^CT: the pending results are applied at (\\S+)$")
	public void applyPendingResults(@NonNull final String localDateTime)
	{
		SystemTime.setFixedTimeSource(LocalDateTime.parse(localDateTime).atZone(orgDAO.getTimeZone(OrgId.ANY)));
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue(PROCESS_ApplyPendingResults);
		assertThat(processId).as("AD_Process %s", PROCESS_ApplyPendingResults).isNotNull();
		ProcessInfo.builder().setAD_Process_ID(processId.getRepoId())
				.buildAndPrepareExecution().executeSync().getResult().propagateErrorIfAny();
	}

	/**
	 * Makes the dispatcher notifications of Connect-Transport reach the users of the role (sysconfig {@code de.metas.connecttransport.NotifyRoleId}); the sysconfig is emptied again after the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Given CT: the users of the role "WebUI" are notified of problems
	 * }</pre>
	 */
	@Given("^CT: the users of the role \"([^\"]*)\" are notified of problems$")
	public void notifyUsersOfRole(@NonNull final String roleName)
	{
		final I_AD_Role role = queryBL.createQueryBuilder(I_AD_Role.class).addEqualsFilter(I_AD_Role.COLUMNNAME_Name, roleName).create().firstOnly(I_AD_Role.class);
		assertThat(role).as("role %s", roleName).isNotNull();
		sysConfigBL.setValue(CTNotifier.SYSCONFIG_NotifyRoleId, String.valueOf(role.getAD_Role_ID()), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		isNotifyRoleSet = true;
		noteIdBaseline = noteStepDef.getMaxNoteId();
	}

	@After
	public void resetNotifyRole()
	{
		if (isNotifyRoleSet)
		{
			sysConfigBL.setValue(CTNotifier.SYSCONFIG_NotifyRoleId, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
			isNotifyRoleSet = false;
		}
	}

	/**
	 * Asserts how many user notices (AD_Note) with the AD_Message exist for the user, created since the scenario's users were set to be notified, and contain the text in their parameters;
	 * {@code {order:<identifier>}} in the text stands for the document number of that order, {@code {pickup:<identifier>}} for how a notice names that return
	 * pickup ({@code Rückholung R<id> (<customer no>)}). Waits up to 30 s: the notices are written after the commit.
	 * The step returns as soon as the count matches: a notice written later is not seen. So an expected count of 0 proves something only after an assertion that already
	 * waited for a notice of the same notification (e.g. the one of the other order).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the user with login "metasfresh" has 1 notice of the message "de.metas.connecttransport.OrdersNotDelivered" containing "{order:order1}: 1210"
	 * }</pre>
	 */
	@Then("^CT: the user with login \"([^\"]*)\" has (\\d+) notices? of the message \"([^\"]*)\" containing \"(.*)\"$")
	public void assertUserNotices(@NonNull final String login, final int expectedCount, @NonNull final String adMessageValue, @NonNull final String text) throws InterruptedException
	{
		final String expectedText = resolvePickupNoticePlaceholders(CTOrderPlaceholders.resolve(text, orderTable));
		final UserId userId = getUserId(login);
		final long[] lastCount = { -1 };
		StepDefUtil.tryAndWait(MAX_WAIT_SECONDS, CHECKING_INTERVAL_MS,
				() -> (lastCount[0] = noteStepDef.countNotices(userId, adMessageValue, expectedText, noteIdBaseline)) == expectedCount,
				() -> logger.error("notices of message {} for {} containing '{}': expected {}, last counted {}", adMessageValue, login, expectedText, expectedCount, lastCount[0]));
	}

	/** Replaces every {@code {pickup:<return pickup identifier>}} by how a notice names that pickup: {@code Rückholung R<id> (<customer no>)} */
	private String resolvePickupNoticePlaceholders(final String text)
	{
		final Matcher matcher = PICKUP_NOTICE_PLACEHOLDER.matcher(text);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			final I_M_ReturnPickup pickup = returnPickupTable.get(matcher.group(1));
			final I_C_BPartner customer = InterfaceWrapperHelper.load(pickup.getC_BPartner_ID(), I_C_BPartner.class);
			matcher.appendReplacement(result, Matcher.quoteReplacement("Rückholung R" + pickup.getM_ReturnPickup_ID() + " (" + customer.getValue() + ")"));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private UserId getUserId(final String login)
	{
		final I_AD_User user = queryBL.createQueryBuilder(I_AD_User.class).addEqualsFilter(I_AD_User.COLUMNNAME_Login, login).create().firstOnly(I_AD_User.class);
		assertThat(user).as("user with login %s", login).isNotNull();
		return UserId.ofRepoId(user.getAD_User_ID());
	}

	/**
	 * Asserts the Connect-Transport tours of the tour instance of the run of a send: exactly these, in any order, the deactivated ones included.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>TourRef</b> — (required) the tour reference of the carrier<br>
	 *   <b>DriverName</b>, <b>DriverEMail</b> — (optional) the driver of the tour<br>
	 *   <b>IsActive</b> — (optional, default Y)<br>
	 *   <b>IsFinished</b> — (optional, default N)<br>
	 *   <b>TourStart</b> — (optional, null-allowed) the start as local date-time of the org ({@code yyyy-MM-ddTHH:mm:ss}); {@code null} = not set
	 * @cucumber.depends StepDefData: CT_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
	 *   | TourRef              | DriverName | DriverEMail            | IsActive |
	 *   | 2026_12_01_Nachttour | driver.one | driver.one@example.com | Y        |
	 * }</pre>
	 */
	@Then("^CT: the Connect-Transport tours of the run of send \"([^\"]*)\" are, in any order:$")
	public void assertTours(@NonNull final String sendIdentifier, @NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_TourRef, COLUMN_DriverName, COLUMN_DriverEMail, COLUMN_IsActive, COLUMN_IsFinished, COLUMN_TourStart));

		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoId(ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID());
		final List<I_CT_Tour> tours = queryBL.createQueryBuilder(I_CT_Tour.class)
				.addEqualsFilter(I_CT_Tour.COLUMNNAME_M_Tour_Instance_ID, tourInstanceId)
				.create()
				.list();
		final ZoneId zone = orgDAO.getTimeZone(OrgId.ANY);

		final List<String> expected = rows.toList().stream()
				.map(row -> row.getAsString(COLUMN_TourRef) + " active=" + row.getAsOptionalBoolean(COLUMN_IsActive).orElseTrue() + " finished=" + row.getAsOptionalBoolean(COLUMN_IsFinished).orElseFalse())
				.sorted()
				.collect(Collectors.toList());
		final List<String> actual = tours.stream()
				.map(tour -> tour.getTourRef() + " active=" + tour.isActive() + " finished=" + tour.isFinished())
				.sorted()
				.collect(Collectors.toList());
		assertThat(actual).as("tours of the run of send %s", sendIdentifier).isEqualTo(expected);

		for (final DataTableRow row : rows.toList())
		{
			final I_CT_Tour tour = tours.stream().filter(candidate -> candidate.getTourRef().equals(row.getAsString(COLUMN_TourRef))).findFirst().get();
			row.getAsOptionalString(COLUMN_DriverName).ifPresent(expectedName -> assertThat(tour.getDriverName()).as("driver of tour %s", tour.getTourRef()).isEqualTo(expectedName));
			row.getAsOptionalString(COLUMN_DriverEMail).ifPresent(expectedEMail -> assertThat(tour.getDriverEMail()).as("driver e-mail of tour %s", tour.getTourRef()).isEqualTo(expectedEMail));
			row.getAsOptionalString(COLUMN_TourStart).ifPresent(expectedStart -> {
				final Timestamp start = tour.getTourStart();
				assertThat(start != null ? start.toInstant().atZone(zone).toLocalDateTime() : null)
						.as("start of tour %s", tour.getTourRef())
						.isEqualTo(DataTableUtil.nullToken2Null(expectedStart) != null ? LocalDateTime.parse(expectedStart) : null);
			});
		}
	}

	/**
	 * Asserts the attachments a shipment, a delivery planning or a return pickup has: exactly these, in any order; waits up to 30 s for them (the link to a shipment completed after the result is an async work package). The document is the {@code ct-doc} tag of the entry.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>FileName</b> — (required) the file name of the attachment; {@code {stop:schedule1}} stands for the stop key of the current planning of shipment schedule {@code schedule1},
	 *   {@code {pickupStop:pickup1}} for the stop key of return pickup {@code pickup1}<br>
	 *   <b>Document</b> — (required) {@code pod} (proof of delivery), {@code note} (delivery note) or {@code poc-depot}<br>
	 *   <b>ContentContains</b> — (optional) a text the content contains
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_Delivery_Planning_StepDefData, M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the attachments of the shipment shipment1 are exactly, in any order:
	 *   | FileName                        | Document | ContentContains    |
	 *   | Zustellhinweis-{stop:schedule1}.txt | note | Vor der Tür abgestellt |
	 * }</pre>
	 */
	@Then("^CT: the attachments of the (shipment|delivery planning|return pickup) (\\S+) are exactly, in any order:$")
	public void assertAttachments(@NonNull final String recordType, @NonNull final String identifier, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_FileName, COLUMN_Document, COLUMN_ContentContains));
		final Object record = recordType.equals("shipment") ? shipmentTable.get(identifier)
				: recordType.equals("return pickup") ? returnPickupTable.get(identifier)
				: deliveryPlanningTable.get(identifier);

		// the entries of a stop reach a shipment that is completed after the result by an async work package
		final AssertionError[] lastMismatch = { null };
		StepDefUtil.tryAndWait(MAX_WAIT_SECONDS, CHECKING_INTERVAL_MS,
				() -> {
					try
					{
						assertAttachments(recordType, identifier, rows, record);
						return true;
					}
					catch (final AssertionError ex)
					{
						lastMismatch[0] = ex;
						return false;
					}
				},
				() -> logger.error("attachments of {} {} do not match: {}", recordType, identifier, lastMismatch[0] != null ? lastMismatch[0].getMessage() : "-"));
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

	/**
	 * Replaces every {@code {stop:<shipment schedule identifier>}} by the stop key of that schedule's current planning, and every
	 * {@code {pickupStop:<return pickup identifier>}} by the stop key of that return pickup
	 */
	private String resolveStopKey(final String text)
	{
		final Matcher matcher = STOP_PLACEHOLDER.matcher(text);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			final String stopKey = matcher.group(1).equals("pickupStop") ? getPickupStopKey(matcher.group(2)) : getStopKey(matcher.group(2));
			matcher.appendReplacement(result, Matcher.quoteReplacement(stopKey));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private String getStopKey(final String scheduleIdentifier)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID());
		final I_M_Delivery_Planning planning = deliveryPlanningRepository.getCurrentPlanning(scheduleId)
				.orElseThrow(() -> new AdempiereException("No current planning of shipment schedule " + scheduleIdentifier));
		if (planning.getCT_StopKey() == null || planning.getCT_StopKey().trim().isEmpty())
		{
			// a re-entered planning has no key any more: the notes of its result are still named after the key it had
			final String lastKnown = lastKnownStopKeys.get(scheduleIdentifier);
			assertThat(lastKnown).as("stop key of the planning of %s", scheduleIdentifier).isNotBlank();
			return lastKnown;
		}
		lastKnownStopKeys.put(scheduleIdentifier, planning.getCT_StopKey());
		return planning.getCT_StopKey();
	}

	/** the key the pickup was sent with; one that went back to open has none any more: its results are still named after the key it had */
	private String getPickupStopKey(final String pickupIdentifier)
	{
		final I_M_ReturnPickup pickup = returnPickupTable.get(pickupIdentifier);
		InterfaceWrapperHelper.refresh(pickup);
		if (pickup.getCT_StopKey() == null || pickup.getCT_StopKey().trim().isEmpty())
		{
			final String lastKnown = lastKnownPickupStopKeys.get(pickupIdentifier);
			assertThat(lastKnown).as("stop key of the return pickup %s", pickupIdentifier).isNotBlank();
			return lastKnown;
		}
		lastKnownPickupStopKeys.put(pickupIdentifier, pickup.getCT_StopKey());
		return pickup.getCT_StopKey();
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
