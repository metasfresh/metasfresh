package de.metas.cucumber.stepdefs.connecttransport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.JsonObjectMapperHolder;
import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTShipperGateway;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.order.OrderId;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTSendDueResult;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTSendScheduler;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.InterfaceWrapperHelperUtils;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.api.APIRequest;
import de.metas.cucumber.stepdefs.api.RESTUtil;
import de.metas.cucumber.stepdefs.deliveryplanning.M_Delivery_Planning_StepDefData;
import de.metas.cucumber.stepdefs.externalsystem.ExternalSystem_Config_ScriptedExportConversion_StepDefData;
import de.metas.cucumber.stepdefs.invoicecandidate.C_Invoice_Candidate_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.handlingunits.model.X_M_Picking_Job;
import de.metas.i18n.AdMessageId;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.notification.impl.NotificationSeverity;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.process.M_ShipmentSchedule_ChangeDeliveryDate;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.process.C_Invoice_Candidate_Close;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessInfo;
import de.metas.security.IRoleDAO;
import de.metas.security.Role;
import de.metas.security.RoleId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.user.UserId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.ICompositeQueryFilter;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_AD_Note;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Shipper;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions of the Connect-Transport (CT) send side: the scheduler of the sends, the simulated upload result,
 * the CT processes (send final now, back-office release, nightly re-entry), the sends and their outbound JSON, and the CT lock guard.
 * <p>
 * Orders, shipment schedules, shippers, warehouses, tours and delivery plannings, including their CT columns, are created, changed and
 * validated with the existing step definitions of those entities; this class only adds what is specific to Connect-Transport.
 *
 * @see CT_StepDefData
 */
@RequiredArgsConstructor
public class CT_Send_StepDef
{
	private static final String SYSCONFIG_ScriptedExportConfigId = "de.metas.connecttransport.ScriptedExportConfigId";
	private static final String PROCESS_SendFinalNow = "M_Tour_Instance_CT_SendFinalNow";
	private static final String PROCESS_ReUpload = "M_Tour_Instance_CT_ReUpload";
	private static final String PROCESS_ReleaseLock = "C_Order_CT_ReleaseLock";
	private static final String PROCESS_ReEntryNightly = "CT_ReEntryNightly";
	private static final String PROCESS_OutboundJSON = "CT_Send_OutboundJSON";
	private static final String COLUMNNAME_IsExportInvoked = "IsExportInvoked";
	private static final ImmutableSet<String> SEND_COLUMNS = ImmutableSet.of(
			I_CT_Send.COLUMNNAME_CT_TourType,
			I_CT_Send.COLUMNNAME_IsCT_Final,
			I_CT_Send.COLUMNNAME_CT_SendStatus,
			I_CT_Send.COLUMNNAME_CT_StopCount,
			COLUMNNAME_IsExportInvoked,
			I_CT_Send.COLUMNNAME_ErrorMsg,
			I_CT_Send.COLUMNNAME_CT_RunDate,
			I_CT_Send.COLUMNNAME_DeliveryDate);
	private static final ImmutableSet<String> STOP_COLUMNS = ImmutableSet.of("stopKey", "weightKg", "space", "itemCount", "email", I_C_Order.COLUMNNAME_C_Order_ID);
	private static final ImmutableSet<String> FILE_STOP_COLUMNS = ImmutableSet.of("stopKey", "tourType", "direction", "depotPlaceId", "dropOffPermission", "itemCount", "orderReferences", "orderNos", "latitude", "longitude", I_C_Order.COLUMNNAME_C_Order_ID, I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID);
	/** {@code {pickup:<identifier>}} in an expected {@code orderReference} stands for the reference of that return pickup, {@code R<M_ReturnPickup_ID>} */
	private static final Pattern PICKUP_PLACEHOLDER = Pattern.compile("^\\{pickup:(.+)}$");

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	@NonNull private final IMsgBL msgBL = Services.get(IMsgBL.class);
	@NonNull private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);
	@NonNull private final CTSendScheduler sendScheduler = SpringContextHolder.instance.getBean(CTSendScheduler.class);
	@NonNull private final CTDeliveryPlanningRepository deliveryPlanningRepository = SpringContextHolder.instance.getBean(CTDeliveryPlanningRepository.class);
	@NonNull private final CTTourInstanceRepository tourInstanceRepository = SpringContextHolder.instance.getBean(CTTourInstanceRepository.class);

	@NonNull private final CT_StepDefData ctSendTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_Delivery_Planning_StepDefData deliveryPlanningTable;
	@NonNull private final M_Shipper_StepDefData shipperTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final M_Tour_StepDefData tourTable;
	@NonNull private final ExternalSystem_Config_ScriptedExportConversion_StepDefData scriptedCfgTable;
	@NonNull private final C_Invoice_Candidate_StepDefData invoiceCandidateTable;
	@NonNull private final M_ReturnPickup_StepDefData returnPickupTable;

	/** The highest {@code CT_Send_ID} that a "the new sends are" step has already reported. */
	private int lastReportedSendId = 0;
	/** The highest {@code AD_Issue_ID} that existed when the scenario started. */
	private int issueIdBaseline = 0;
	/** The highest {@code AD_Note_ID} that existed when the scenario started. */
	private int noteIdBaseline = 0;
	private Timestamp rememberedFinalSentAt;

	// ------------------------------------------------------------------------------------------------------------
	// setup
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Removes the Connect-Transport state of earlier scenarios (this feature on a re-run, or a failed run), so that the selection of a run
	 * only sees the records of this scenario: every Connect-Transport shipper loses its gateway, the tours lose their tour type,
	 * the delivery plannings that carry CT data and all return pickups are deactivated and forget their {@code CT_Send}, all {@code CT_Send_Planning} and {@code CT_Send} rows are deleted and
	 * the scripted-export config and drop-off permission sysconfigs are emptied. Put it at the start of the {@code Background}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Given CT: all leftover Connect-Transport state is cleaned
	 * }</pre>
	 */
	@Given("^CT: all leftover Connect-Transport state is cleaned$")
	public void cleanLeftoverState()
	{
		queryBL.createQueryBuilder(I_M_Shipper.class)
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_ShipperGateway, CTShipperGateway.ID.toJson())
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Shipper.COLUMNNAME_ShipperGateway, null)
				.execute();

		queryBL.createQueryBuilder(I_M_Tour.class)
				.addNotNull(I_M_Tour.COLUMNNAME_TourType)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Tour.COLUMNNAME_TourType, null)
				.execute();

		final ICompositeQueryFilter<I_M_Delivery_Planning> carriesCTData = queryBL.createCompositeQueryFilter(I_M_Delivery_Planning.class)
				.setJoinOr()
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_Status)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true);
		queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.filter(carriesCTData)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Delivery_Planning.COLUMNNAME_IsActive, false)
				.execute();

		// a planning remembers the CT_Send that keyed it (FK), so it must let go before the sends are deleted
		queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_Send_ID)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Delivery_Planning.COLUMNNAME_CT_Send_ID, null)
				.execute();

		// a return pickup remembers the CT_Send that keyed it (FK) as well; a pickup of an earlier scenario is never selected again
		queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_ReturnPickup.COLUMNNAME_IsActive, false)
				.addSetColumnValue(I_M_ReturnPickup.COLUMNNAME_CT_Send_ID, null)
				.execute();

		queryBL.createQueryBuilder(I_CT_Send_Planning.class).create().deleteDirectly(); // the sends' snapshots reference the sends (FK)
		queryBL.createQueryBuilder(I_CT_Send.class).create().deleteDirectly();

		sysConfigBL.setValue(SYSCONFIG_ScriptedExportConfigId, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		sysConfigBL.setValue(CTStopJsonMapper.SYSCONFIG_DropOffPermissionText, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Night, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Day, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		issueIdBaseline = queryBL.createQueryBuilder(I_AD_Issue.class).create().maxInt(I_AD_Issue.COLUMNNAME_AD_Issue_ID);
		noteIdBaseline = queryBL.createQueryBuilder(I_AD_Note.class).create().maxInt(I_AD_Note.COLUMNNAME_AD_Note_ID);
		lastReportedSendId = 0;
	}

	/**
	 * Points Connect-Transport at the given scripted-export config (sysconfig {@value #SYSCONFIG_ScriptedExportConfigId}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: ExternalSystem_Config_ScriptedExportConversion_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * And the CT scripted-export config "scriptedCfg" is used
	 * }</pre>
	 */
	@Given("^the CT scripted-export config \"([^\"]*)\" is used$")
	public void useScriptedExportConfig(@NonNull final String configIdentifier)
	{
		final int configId = scriptedCfgTable.get(configIdentifier).getId().getRepoId();
		sysConfigBL.setValue(SYSCONFIG_ScriptedExportConfigId, String.valueOf(configId), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
	}

	/**
	 * Configures the two Connect-Transport run tours (the {@code M_Tour}s of the run's tour instances): sysconfigs
	 * {@value CTTourInstanceRepository#SYSCONFIG_RunTourId_Night} and {@value CTTourInstanceRepository#SYSCONFIG_RunTourId_Day}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_Tour_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: the run tours are nightTour (Nachttour) and dayTour (Tagtour)
	 * }</pre>
	 */
	@Given("^CT: the run tours are (\\S+) \\(Nachttour\\) and (\\S+) \\(Tagtour\\)$")
	public void configureRunTours(@NonNull final String nightTourIdentifier, @NonNull final String dayTourIdentifier)
	{
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Night, String.valueOf(tourTable.get(nightTourIdentifier).getM_Tour_ID()), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Day, String.valueOf(tourTable.get(dayTourIdentifier).getM_Tour_ID()), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
	}

	/**
	 * Loads the current (newest) delivery planning of a shipment schedule under an identifier.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: the current planning of shipment schedule schedule1 is loaded as planning1
	 * }</pre>
	 */
	@Given("^CT: the current planning of shipment schedule (\\S+) is loaded as (\\S+)$")
	public void loadCurrentPlanning(@NonNull final String scheduleIdentifier, @NonNull final String planningIdentifier)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID());
		final I_M_Delivery_Planning planning = deliveryPlanningRepository.getCurrentPlanning(scheduleId)
				.orElseThrow(() -> new AdempiereException("No current planning of shipment schedule " + scheduleIdentifier));
		deliveryPlanningTable.putOrReplace(StepDefDataIdentifier.ofString(planningIdentifier), planning);
	}

	/**
	 * Asserts how many active delivery plannings a shipment schedule has.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: shipment schedule schedule1 has 0 active delivery plannings
	 * }</pre>
	 */
	@Then("^CT: shipment schedule (\\S+) has (\\d+) active delivery plannings?$")
	public void assertPlanningCount(@NonNull final String scheduleIdentifier, final int expectedCount)
	{
		final int count = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID())
				.addOnlyActiveRecordsFilter()
				.create()
				.count();
		assertThat(count).as("active plannings of %s", scheduleIdentifier).isEqualTo(expectedCount);
	}

	/**
	 * Remembers the time the tour instance of a send was finally sent ({@code CT_FinalSentAt}), to compare it after a re-upload.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: CT_FinalSentAt of the tour instance of send finalN is remembered
	 * }</pre>
	 */
	@Given("^CT: CT_FinalSentAt of the tour instance of send (\\S+) is remembered$")
	public void rememberFinalSentAt(@NonNull final String sendIdentifier)
	{
		rememberedFinalSentAt = getFinalSentAt(sendIdentifier);
		assertThat(rememberedFinalSentAt).as("CT_FinalSentAt").isNotNull();
	}

	/**
	 * Asserts that the {@code CT_FinalSentAt} of the tour instance of a send is still the remembered one (a re-upload does not move it).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: CT_FinalSentAt of the tour instance of send finalN is still the remembered value
	 * }</pre>
	 */
	@Then("^CT: CT_FinalSentAt of the tour instance of send (\\S+) is still the remembered value$")
	public void assertFinalSentAtUnchanged(@NonNull final String sendIdentifier)
	{
		assertThat(getFinalSentAt(sendIdentifier)).as("CT_FinalSentAt").isEqualTo(rememberedFinalSentAt);
	}

	/**
	 * Asserts that the tour instance of a send has its final-sent time ({@code CT_FinalSentAt}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: CT_FinalSentAt of the tour instance of send finalN is set
	 * }</pre>
	 */
	@Then("^CT: CT_FinalSentAt of the tour instance of send (\\S+) is set$")
	public void assertFinalSentAtSet(@NonNull final String sendIdentifier)
	{
		assertThat(getFinalSentAt(sendIdentifier)).as("CT_FinalSentAt of the tour instance of send %s", sendIdentifier).isNotNull();
	}

	// ------------------------------------------------------------------------------------------------------------
	// scheduler + sends
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Runs what the CT_SendIfDue scheduler process does at the given local time (org time zone of the Connect-Transport shippers): the clock
	 * is fixed to that time, then the process's own service ({@link CTSendScheduler#sendDue}) runs with it. A failed step of the tick (it is
	 * only logged by the service) fails the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the scheduler ticks at 2026-11-23T07:35
	 * }</pre>
	 */
	@When("^CT: the scheduler ticks at (\\S+)$")
	public void schedulerTicks(@NonNull final String localDateTime)
	{
		final List<I_M_Shipper> shippers = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_ShipperGateway, CTShipperGateway.ID.toJson())
				.orderBy(I_M_Shipper.COLUMNNAME_M_Shipper_ID)
				.create()
				.list();
		assertThat(shippers).as("CT-enabled shippers").isNotEmpty();

		final ZonedDateTime now = toZonedDateTime(localDateTime, shippers.get(0));
		assertThat(shippers)
				.as("every CT-enabled shipper resolves %s to the same instant (org time zone)", localDateTime)
				.allSatisfy(shipper -> assertThat(toZonedDateTime(localDateTime, shipper).toInstant()).isEqualTo(now.toInstant()));
		SystemTime.setFixedTimeSource(now);

		final CTSendDueResult result = sendScheduler.sendDue(SystemTime.asInstant());

		assertThat(result.getFailedCount()).as("failed steps of the scheduler tick: %s (see the log)", result).isZero();
	}

	/**
	 * Asserts the sends created since the last such step (in creation order) and gives them identifiers. One row per send; the
	 * {@code Identifier} column names it, the other columns are those of {@code validate CT_Send:}. For "no send", see
	 * {@code CT: no new send exists}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias of the send<br>
	 *   other columns — see {@code validate CT_Send:}<br>
	 * @cucumber.depends StepDefData: CT_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the new sends are:
	 *   | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
	 *   | hourlyN    | N           | N          | P             | 1            |
	 * }</pre>
	 */
	@Then("^CT: the new sends are:$")
	public void assertNewSends(@NonNull final DataTable dataTable)
	{
		final List<I_CT_Send> newSends = retrieveNewSends();
		final DataTableRows dataTableRows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(dataTableRows, ImmutableSet.<String>builder().add(StepDefDataIdentifier.SUFFIX).addAll(SEND_COLUMNS).build());
		final ImmutableList<DataTableRow> rows = dataTableRows.toList();
		assertThat(newSends).as("new CT_Send rows %s", newSends).hasSize(rows.size());
		for (int i = 0; i < rows.size(); i++)
		{
			final DataTableRow row = rows.get(i);
			final I_CT_Send send = newSends.get(i);
			ctSendTable.put(row.getAsIdentifier(), send);
			assertSend(send, row);
		}
		lastReportedSendId = newSends.stream().mapToInt(I_CT_Send::getCT_Send_ID).max().orElse(lastReportedSendId);
	}

	/**
	 * Asserts that no send was created since the last "the new sends are" / "no new send exists" step.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: no new send exists
	 * }</pre>
	 */
	@Then("^CT: no new send exists$")
	public void assertNoNewSend()
	{
		assertThat(retrieveNewSends()).as("new CT_Send rows").isEmpty();
	}

	/**
	 * Asserts columns of sends known by identifier. A column the step does not read fails the step.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>CT_Send_ID</b> — (required, identifier-ref) the send<br>
	 *   <b>CT_TourType</b> — (optional) expected tour type ({@code N}, {@code T})<br>
	 *   <b>IsCT_Final</b> — (optional) expected final-send flag<br>
	 *   <b>CT_SendStatus</b> — (optional) expected status ({@code P} pending, {@code S} succeeded, {@code E} error)<br>
	 *   <b>CT_StopCount</b> — (optional) expected number of stops<br>
	 *   <b>IsExportInvoked</b> — (optional) whether the export process was invoked, i.e. the send has an {@code AD_PInstance_ID}<br>
	 *   <b>ErrorMsg</b> — (optional) text the error message contains<br>
	 *   <b>CT_RunDate</b>, <b>DeliveryDate</b> — (optional) expected run date and delivery date ({@code yyyy-MM-dd})<br>
	 * @cucumber.depends StepDefData: CT_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then validate CT_Send:
	 *   | CT_Send_ID | CT_SendStatus | ErrorMsg                |
	 *   | finalN     | E             | SFTP connection refused |
	 * }</pre>
	 */
	@Then("^validate CT_Send:$")
	public void validateSends(@NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.<String>builder().add(I_CT_Send.COLUMNNAME_CT_Send_ID).addAll(SEND_COLUMNS).build());
		rows.setAdditionalRowIdentifierColumnName(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.forEach(row -> assertSend(row.getAsIdentifier().lookupNotNullIn(ctSendTable), row));
	}

	private static void assertSend(@NonNull final I_CT_Send send, @NonNull final DataTableRow row)
	{
		final SoftAssertions softly = new SoftAssertions();
		final String what = "CT_Send " + row.getAsIdentifier().getAsString() + ".";
		row.getAsOptionalString(I_CT_Send.COLUMNNAME_CT_TourType)
				.ifPresent(expected -> softly.assertThat(send.getCT_TourType()).as(what + I_CT_Send.COLUMNNAME_CT_TourType).isEqualTo(expected));
		row.getAsOptionalBoolean(I_CT_Send.COLUMNNAME_IsCT_Final)
				.ifPresent(expected -> softly.assertThat(send.isCT_Final()).as(what + I_CT_Send.COLUMNNAME_IsCT_Final).isEqualTo(expected));
		row.getAsOptionalString(I_CT_Send.COLUMNNAME_CT_SendStatus)
				.ifPresent(expected -> softly.assertThat(send.getCT_SendStatus()).as(what + I_CT_Send.COLUMNNAME_CT_SendStatus).isEqualTo(expected));
		row.getAsOptionalInt(I_CT_Send.COLUMNNAME_CT_StopCount)
				.ifPresent(expected -> softly.assertThat(send.getCT_StopCount()).as(what + I_CT_Send.COLUMNNAME_CT_StopCount).isEqualTo(expected));
		row.getAsOptionalBoolean(COLUMNNAME_IsExportInvoked)
				.ifPresent(expected -> softly.assertThat(send.getAD_PInstance_ID() > 0).as(what + I_CT_Send.COLUMNNAME_AD_PInstance_ID + " is set").isEqualTo(expected));
		row.getAsOptionalString(I_CT_Send.COLUMNNAME_ErrorMsg)
				.ifPresent(expected -> softly.assertThat(send.getErrorMsg()).as(what + I_CT_Send.COLUMNNAME_ErrorMsg).contains(expected));
		row.getAsOptionalLocalDate(I_CT_Send.COLUMNNAME_CT_RunDate)
				.ifPresent(expected -> softly.assertThat(toLocalDate(send.getCT_RunDate())).as(what + I_CT_Send.COLUMNNAME_CT_RunDate).isEqualTo(expected));
		row.getAsOptionalLocalDate(I_CT_Send.COLUMNNAME_DeliveryDate)
				.ifPresent(expected -> softly.assertThat(toLocalDate(send.getDeliveryDate())).as(what + I_CT_Send.COLUMNNAME_DeliveryDate).isEqualTo(expected));
		softly.assertAll();
	}

	@Nullable
	private static LocalDate toLocalDate(@Nullable final Timestamp timestamp)
	{
		return timestamp != null ? timestamp.toLocalDateTime().toLocalDate() : null;
	}

	/**
	 * Reports the upload of a send as successful: posts the real callback {@code /api/v2/externalsystem/externalstatus/{AD_PInstance_ID}/ok},
	 * as Camel does after the SFTP put. Needs the synchronous {@code API_Audit_Config} of the feature's Background.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When the CT upload of send "finalN" is reported OK
	 * }</pre>
	 */
	@When("^the CT upload of send \"([^\"]*)\" is reported OK$")
	public void uploadReportedOk(@NonNull final String sendIdentifier) throws IOException
	{
		RESTUtil.performHTTPRequest(APIRequest.builder()
				.authToken(RESTUtil.getAuthToken("metasfresh", "WebUI"))
				.endpointPath("/api/v2/externalsystem/externalstatus/" + getPInstanceId(sendIdentifier) + "/ok?httpResponseCode=200")
				.method("POST")
				.expectedStatusCode(200)
				.build());
	}

	/**
	 * Reports the upload of a send as failed: posts the real callback {@code .../externalstatus/{AD_PInstance_ID}/error} with a
	 * {@code JsonError} of one item (message, error context UNKNOWN; the backend notifies the error listeners only for a non-null context).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When the CT upload of send "finalN" is reported failed with "SFTP connection refused"
	 * }</pre>
	 */
	@When("^the CT upload of send \"([^\"]*)\" is reported failed with \"([^\"]*)\"$")
	public void uploadReportedFailed(@NonNull final String sendIdentifier, @NonNull final String message) throws IOException
	{
		postErrorCallback(sendIdentifier, JsonErrorItem.builder()
				.message(message)
				.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
				.build());
	}

	private void postErrorCallback(@NonNull final String sendIdentifier, @NonNull final JsonErrorItem errorItem) throws IOException
	{
		final JsonError jsonError = JsonError.ofSingleItem(errorItem);
		final String payload;
		try
		{
			payload = JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(jsonError);
		}
		catch (final JsonProcessingException e)
		{
			throw AdempiereException.wrapIfNeeded(e);
		}

		RESTUtil.performHTTPRequest(APIRequest.builder()
				.authToken(RESTUtil.getAuthToken("metasfresh", "WebUI"))
				.endpointPath("/api/v2/externalsystem/externalstatus/" + getPInstanceId(sendIdentifier) + "/error")
				.method("POST")
				.payload(payload)
				.expectedStatusCode(200)
				.build());
	}

	/**
	 * Reports the upload of a send as answered by Connect-Transport with an HTTP status >= 400: posts the real error callback with the error item
	 * the HTTPS route builds (readable message plus the structured upload failure with status and body); the doc string is the response body.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When the CT upload of send "finalN" is answered with HTTP 500 and the body:
	 *   """
	 *   {"result":[{"order_key":"K1","returncode":1302,"error":"Unknown ORDER_KEY"}],"reason":"Import failed"}
	 *   """
	 * }</pre>
	 */
	@When("^the CT upload of send \"([^\"]*)\" is answered with HTTP (\\d+) and the body:$")
	public void uploadAnsweredWithHttpError(@NonNull final String sendIdentifier, final int httpCode, @NonNull final String responseBody) throws IOException
	{
		postErrorCallback(sendIdentifier, JsonHttpUploadFailure.ofHttpStatus(httpCode, responseBody)
				.toErrorItem()
				.message("HTTP " + httpCode + ": " + responseBody)
				.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
				.build());
	}

	/**
	 * Asserts the stops of the outbound JSON of a send (what the {@code CT_Send_OutboundJSON} process hands to the export script).
	 * One row per stop, in order. A column the step does not read fails the step.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>stopKey</b> — (optional) expected stop key, with the identifier of the delivery location, see {@link CTStopKeyExpectation}<br>
	 *   <b>weightKg</b>, <b>space</b> — (optional) expected weight in kg and space (pieces)<br>
	 *   <b>itemCount</b> — (optional) expected number of items<br>
	 *   <b>email</b> — (optional) expected e-mail of the stop<br>
	 *   <b>C_Order_ID</b> — (optional) identifiers of the orders of the stop, comma separated, in the order of their document numbers in the JSON<br>
	 * @cucumber.depends StepDefData: CT_StepDefData, C_BPartner_Location_StepDefData, C_Order_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the outbound JSON of send "hourlyN" has stops:
	 *   | stopKey                        | weightKg | space | itemCount | C_Order_ID    |
	 *   | 20261123-N-location-D-0-55500  | 132.84   | 11    | 4         | order1,order2 |
	 * }</pre>
	 */
	@Then("^CT: the outbound JSON of send \"([^\"]*)\" has stops:$")
	public void assertOutboundJson(@NonNull final String sendIdentifier, @NonNull final DataTable dataTable)
	{
		final List<JsonCTStop> stops = sendService.getStopsJson(CTSendId.ofRepoId(ctSendTable.get(sendIdentifier).getCT_Send_ID()));
		final DataTableRows dataTableRows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(dataTableRows, STOP_COLUMNS);
		final List<DataTableRow> rows = dataTableRows.toList();
		assertThat(stops).as("stops of %s", sendIdentifier).hasSize(rows.size());
		final SoftAssertions softly = new SoftAssertions();
		for (int i = 0; i < rows.size(); i++)
		{
			final DataTableRow row = rows.get(i);
			final JsonCTStop stop = stops.get(i);
			final String what = "stop " + i + " of " + sendIdentifier + ": ";
			row.getAsOptionalString("stopKey")
					.map(expected -> CTStopKeyExpectation.resolve(expected, bpartnerLocationTable).orElse(null))
					.ifPresent(expected -> softly.assertThat(stop.getStopKey().getAsString()).as(what + "stopKey").isEqualTo(expected));
			row.getAsOptionalBigDecimal("weightKg")
					.ifPresent(expected -> softly.assertThat(stop.getWeightKg()).as(what + "weightKg").isEqualByComparingTo(expected));
			row.getAsOptionalBigDecimal("space")
					.ifPresent(expected -> softly.assertThat(stop.getSpace()).as(what + "space").isEqualByComparingTo(expected));
			row.getAsOptionalInt("itemCount")
					.ifPresent(expected -> softly.assertThat(stop.getItems()).as(what + "items").hasSize(expected));
			row.getAsOptionalString("email")
					.ifPresent(expected -> softly.assertThat(stop.getEmail()).as(what + "email").isEqualTo(expected));
			if (row.getAsOptionalString(I_C_Order.COLUMNNAME_C_Order_ID).isPresent())
			{
				final List<String> expectedDocumentNos = row.getAsIdentifierList(I_C_Order.COLUMNNAME_C_Order_ID)
						.stream()
						.map(orderIdentifier -> orderIdentifier.lookupNotNullIn(orderTable).getDocumentNo())
						.collect(ImmutableList.toImmutableList());
				softly.assertThat(stop.getOrderNos()).as(what + "orderNos").containsExactlyElementsOf(expectedDocumentNos);
			}
		}
		softly.assertAll();
	}

	/**
	 * Asserts the stops of the upload file a send is part of, as the export script gets them: runs the outbound-data process
	 * {@code CT_Send_OutboundJSON} on the send and reads its JSON. One row per stop, in order. A column the step does not read fails the step.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>stopKey</b> — (optional) expected stop key, with the identifier of the delivery location, see {@link CTStopKeyExpectation}<br>
	 *   <b>tourType</b> — (optional) expected tour type of the stop ({@code N}, {@code T})<br>
	 *   <b>direction</b> — (optional) {@code D} delivery or {@code P} return pickup<br>
	 *   <b>depotPlaceId</b> — (optional) expected place id of the depot; {@code null} = none<br>
	 *   <b>dropOffPermission</b> — (optional) expected drop-off permission text ({@code Z_ASG}); {@code null} = none<br>
	 *   <b>itemCount</b> — (optional) expected number of items<br>
	 *   <b>orderReferences</b> — (optional) expected {@code orderReference} of every item, comma separated; {@code {order:<identifier>}} stands for the document number of that order,
	 *   {@code {pickup:<identifier>}} for the reference {@code R<M_ReturnPickup_ID>} of that return pickup<br>
	 *   <b>orderNos</b> — (optional) expected order numbers of the stop, comma separated, with the placeholders of {@code orderReferences}
	 *   (a pickup stop has {@code R<M_ReturnPickup_ID>})<br>
	 *   <b>M_ReturnPickup_ID</b> — (optional) identifiers of the return pickups of the items, comma separated, in order; {@code null} = no item is a pickup<br>
	 *   <b>latitude</b>, <b>longitude</b> — (optional) expected coordinates of the delivery address; {@code null} = the stop carries none<br>
	 *   <b>C_Order_ID</b> — (optional) identifiers of the orders of the stop, comma separated, in the order of their document numbers in the JSON<br>
	 * @cucumber.depends StepDefData: CT_StepDefData, C_BPartner_Location_StepDefData, C_Order_StepDefData, M_ReturnPickup_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the upload file of send "hourlyN" has stops:
	 *   | stopKey                          | tourType | C_Order_ID |
	 *   | 20261123-N-location-D-0-55500    | N        | order1     |
	 *   | 20261123-T-dayLocation-D-0-55500 | T        | dayOrder1  |
	 * }</pre>
	 */
	@Then("^CT: the upload file of send \"([^\"]*)\" has stops:$")
	public void assertUploadFile(@NonNull final String sendIdentifier, @NonNull final DataTable dataTable) throws IOException
	{
		final JsonNode stops = runOutboundProcess(sendIdentifier);
		final DataTableRows dataTableRows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(dataTableRows, FILE_STOP_COLUMNS);
		final List<DataTableRow> rows = dataTableRows.toList();
		assertThat(stops.size()).as("stops of the upload file of %s: %s", sendIdentifier, stops).isEqualTo(rows.size());
		final SoftAssertions softly = new SoftAssertions();
		for (int i = 0; i < rows.size(); i++)
		{
			final DataTableRow row = rows.get(i);
			final JsonNode stop = stops.get(i);
			final String what = "stop " + i + " of the upload file of " + sendIdentifier + ": ";
			row.getAsOptionalString("stopKey")
					.map(expected -> CTStopKeyExpectation.resolve(expected, bpartnerLocationTable).orElse(null))
					.ifPresent(expected -> softly.assertThat(stop.path("stopKey").asText(null)).as(what + "stopKey").isEqualTo(expected));
			row.getAsOptionalString("tourType")
					.ifPresent(expected -> softly.assertThat(stop.path("tourType").asText(null)).as(what + "tourType").isEqualTo(expected));
			row.getAsOptionalString("direction")
					.ifPresent(expected -> softly.assertThat(stop.path("direction").asText(null)).as(what + "direction").isEqualTo(expected));
			assertNullableText(softly, what + "depotPlaceId", stop.path("depotPlaceId"), row.getAsOptionalString("depotPlaceId"));
			assertNullableText(softly, what + "dropOffPermission", stop.path("dropOffPermission"), row.getAsOptionalString("dropOffPermission"));
			row.getAsOptionalInt("itemCount")
					.ifPresent(expected -> softly.assertThat(stop.path("items").size()).as(what + "items").isEqualTo(expected));
			row.getAsOptionalString("orderReferences")
					.ifPresent(expected -> softly.assertThat(textsOf(stop.path("items"), "orderReference")).as(what + "orderReference of the items")
							.containsExactlyElementsOf(splitAndResolveOrderReferences(expected)));
			row.getAsOptionalString("orderNos")
					.ifPresent(expected -> softly.assertThat(textsOf(stop.path("orderNos"), null)).as(what + "orderNos")
							.containsExactlyElementsOf(splitAndResolveOrderReferences(expected)));
			row.getAsOptionalString(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
					.ifPresent(expected -> softly.assertThat(textsOf(stop.path("items"), "returnPickupId")).as(what + "returnPickupId of the items")
							.containsExactlyElementsOf(resolveReturnPickupIds(expected, stop.path("items").size())));
			assertCoordinate(softly, what + "latitude", stop.path("latitude"), row.getAsOptionalString("latitude"));
			assertCoordinate(softly, what + "longitude", stop.path("longitude"), row.getAsOptionalString("longitude"));
			if (row.getAsOptionalString(I_C_Order.COLUMNNAME_C_Order_ID).isPresent())
			{
				final List<String> expectedDocumentNos = row.getAsIdentifierList(I_C_Order.COLUMNNAME_C_Order_ID)
						.stream()
						.map(orderIdentifier -> orderIdentifier.lookupNotNullIn(orderTable).getDocumentNo())
						.collect(ImmutableList.toImmutableList());
				softly.assertThat(textsOf(stop.path("orderNos"), null)).as(what + "orderNos").containsExactlyElementsOf(expectedDocumentNos);
			}
		}
		softly.assertAll();
	}

	/**
	 * Asserts that the given sends went out in one upload file: their export is one and the same process instance ({@code AD_PInstance_ID}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: CT_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the sends hourlyN,hourlyT are uploaded in one file
	 * }</pre>
	 */
	@Then("^CT: the sends (\\S+) are uploaded in one file$")
	public void assertUploadedInOneFile(@NonNull final String sendIdentifiers)
	{
		final List<StepDefDataIdentifier> identifiers = StepDefDataIdentifier.ofCommaSeparatedString(sendIdentifiers);
		assertThat(identifiers).as("sends of the file").hasSizeGreaterThan(1);
		final List<Integer> pInstanceIds = identifiers.stream()
				.map(identifier -> InterfaceWrapperHelper.load(identifier.lookupNotNullIn(ctSendTable).getCT_Send_ID(), I_CT_Send.class).getAD_PInstance_ID())
				.collect(ImmutableList.toImmutableList());
		assertThat(pInstanceIds.get(0)).as("AD_PInstance_ID of %s (the export was not invoked)", identifiers.get(0)).isPositive();
		assertThat(pInstanceIds).as("AD_PInstance_ID of the export of the sends %s", sendIdentifiers).containsOnly(pInstanceIds.get(0));
	}

	private JsonNode runOutboundProcess(final String sendIdentifier) throws IOException
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue(PROCESS_OutboundJSON);
		assertThat(processId).as("AD_Process %s", PROCESS_OutboundJSON).isNotNull();

		final ProcessExecutionResult result = ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setRecord(TableRecordReference.of(I_CT_Send.Table_Name, ctSendTable.get(sendIdentifier).getCT_Send_ID()))
				.buildAndPrepareExecution()
				.executeSync()
				.getResult();
		result.propagateErrorIfAny();

		final JsonNode stops = JsonObjectMapperHolder.sharedJsonObjectMapper().readTree(result.getSingleReportDataResource().getInputStream());
		assertThat(stops.isArray()).as("outbound JSON of %s is an array of stops: %s", sendIdentifier, stops).isTrue();
		return stops;
	}

	private static void assertCoordinate(final SoftAssertions softly, final String what, final JsonNode actual, final Optional<String> expected)
	{
		expected.ifPresent(expectedText -> {
			if (DataTableUtil.isNullPlaceholder(expectedText))
			{
				softly.assertThat(actual.isMissingNode() || actual.isNull()).as(what + " is absent: " + actual).isTrue();
				return;
			}

			final BigDecimal actualValue;
			try
			{
				actualValue = new BigDecimal(actual.asText());
			}
			catch (final NumberFormatException e)
			{
				softly.fail(what + " is not a number: " + actual);
				return;
			}
			softly.assertThat(actualValue).as(what).isEqualByComparingTo(new BigDecimal(expectedText));
		});
	}

	/** @return the text of every element of the given array; of its field {@code fieldName} if given */
	private static List<String> textsOf(final JsonNode array, @Nullable final String fieldName)
	{
		final List<String> texts = new ArrayList<>();
		array.forEach(element -> texts.add((fieldName != null ? element.path(fieldName) : element).asText(null)));
		return texts;
	}

	private List<String> splitAndResolveOrderReferences(final String commaSeparated)
	{
		final List<String> result = new ArrayList<>();
		for (final String part : commaSeparated.split(","))
		{
			final Matcher pickupPlaceholder = PICKUP_PLACEHOLDER.matcher(part.trim());
			result.add(pickupPlaceholder.matches()
					? "R" + StepDefDataIdentifier.ofString(pickupPlaceholder.group(1)).lookupNotNullIn(returnPickupTable).getM_ReturnPickup_ID()
					: CTOrderPlaceholders.resolve(part.trim(), orderTable));
		}
		return result;
	}

	/** the ids of the given pickups, in order; {@code null} = no item of the stop is a pickup ({@code itemCount} nulls) */
	private List<String> resolveReturnPickupIds(final String expected, final int itemCount)
	{
		final List<String> result = new ArrayList<>();
		if (DataTableUtil.isNullPlaceholder(expected))
		{
			for (int i = 0; i < itemCount; i++)
			{
				result.add(null);
			}
			return result;
		}
		for (final StepDefDataIdentifier identifier : StepDefDataIdentifier.ofCommaSeparatedString(expected))
		{
			result.add(String.valueOf(identifier.lookupNotNullIn(returnPickupTable).getM_ReturnPickup_ID()));
		}
		return result;
	}

	/** {@code null} in the cell asserts that the JSON has no value */
	private static void assertNullableText(final SoftAssertions softly, final String what, final JsonNode actual, final Optional<String> expected)
	{
		expected.ifPresent(expectedText -> softly.assertThat(actual.isMissingNode() || actual.isNull() ? null : actual.asText())
				.as(what)
				.isEqualTo(DataTableUtil.nullToken2Null(expectedText)));
	}

	// ------------------------------------------------------------------------------------------------------------
	// CT processes
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Runs the process "Send final now" on the tour instance of a send.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: "send final now" is run for the tour instance of send finalN
	 * }</pre>
	 */
	@When("^CT: \"send final now\" is run for the tour instance of send (\\S+)$")
	public void sendFinalNow(@NonNull final String sendIdentifier)
	{
		runProcess(PROCESS_SendFinalNow, TableRecordReference.of(I_M_Tour_Instance.Table_Name, ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID()), null);
	}

	/**
	 * Asserts that "Send final now" on the tour instance of a send is rejected with the given AD_Message key.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: "send final now" for the tour instance of send finalN is rejected with de.metas.connecttransport.RunAlreadyFinallySent
	 * }</pre>
	 */
	@Then("^CT: \"send final now\" for the tour instance of send (\\S+) is rejected with (\\S+)$")
	public void sendFinalNowRejected(@NonNull final String sendIdentifier, @NonNull final String messageKey)
	{
		StepDefUtil.assertThrowsWithAdMessage(() -> sendFinalNow(sendIdentifier), AdMessageKey.of(messageKey));
	}

	/**
	 * Runs the process "Connect-Transport re-upload" on the tour instance of a send (allowed once the run has a successful final send).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: "Connect-Transport re-upload" is run for the tour instance of send finalN
	 * }</pre>
	 */
	@When("^CT: \"Connect-Transport re-upload\" is run for the tour instance of send (\\S+)$")
	public void reUpload(@NonNull final String sendIdentifier)
	{
		runProcess(PROCESS_ReUpload, TableRecordReference.of(I_M_Tour_Instance.Table_Name, ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID()), null);
	}

	/**
	 * Asserts that "Connect-Transport re-upload" on the tour instance of a send is rejected with the given AD_Message key.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: "Connect-Transport re-upload" for the tour instance of send finalN is rejected with de.metas.connecttransport.ReUploadPickingStarted
	 * }</pre>
	 */
	@Then("^CT: \"Connect-Transport re-upload\" for the tour instance of send (\\S+) is rejected with (\\S+)$")
	public void reUploadRejected(@NonNull final String sendIdentifier, @NonNull final String messageKey)
	{
		StepDefUtil.assertThrowsWithAdMessage(() -> reUpload(sendIdentifier), AdMessageKey.of(messageKey));
	}

	/**
	 * Records that picking started for a shipment schedule: a picking job with one line on that schedule (product, quantity, order and
	 * partner taken from the schedule). Only the existence of the line matters to Connect-Transport; the job is stored completed so that it
	 * does not show up as open work in the picking of other scenarios.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: picking started for shipment schedule schedule_order1
	 * }</pre>
	 */
	@Given("^CT: picking started for shipment schedule (\\S+)$")
	public void pickingStarted(@NonNull final String scheduleIdentifier)
	{
		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID(), I_M_ShipmentSchedule.class);

		final I_M_Picking_Job job = InterfaceWrapperHelper.newInstance(I_M_Picking_Job.class);
		job.setAD_Org_ID(schedule.getAD_Org_ID());
		job.setC_Order_ID(schedule.getC_Order_ID());
		job.setC_BPartner_ID(schedule.getC_BPartner_ID());
		job.setC_BPartner_Location_ID(schedule.getC_BPartner_Location_ID());
		job.setPickingJobAggregationType(X_M_Picking_Job.PICKINGJOBAGGREGATIONTYPE_Sales_order);
		job.setIsAllowPickingAnyHU(true);
		job.setDocStatus(IDocument.STATUS_Completed);
		job.setProcessed(true);
		InterfaceWrapperHelper.saveRecord(job);

		final I_M_Picking_Job_Line line = InterfaceWrapperHelper.newInstance(I_M_Picking_Job_Line.class);
		line.setAD_Org_ID(schedule.getAD_Org_ID());
		line.setM_Picking_Job_ID(job.getM_Picking_Job_ID());
		line.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		line.setM_Product_ID(schedule.getM_Product_ID());
		line.setC_UOM_ID(InterfaceWrapperHelper.load(schedule.getC_OrderLine_ID(), I_C_OrderLine.class).getC_UOM_ID());
		line.setQtyToPick(schedule.getQtyOrdered());
		line.setC_Order_ID(schedule.getC_Order_ID());
		line.setC_OrderLine_ID(schedule.getC_OrderLine_ID());
		line.setC_BPartner_ID(schedule.getC_BPartner_ID());
		line.setC_BPartner_Location_ID(schedule.getC_BPartner_Location_ID());
		line.setProcessed(true);
		InterfaceWrapperHelper.saveRecord(line);
	}

	/**
	 * Runs the back-office process "release the CT lock" on a sales order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: back-office releases order order1 with reason "customer moved"
	 * }</pre>
	 */
	@When("^CT: back-office releases order (\\S+) with reason \"(.*)\"$")
	public void releaseOrder(@NonNull final String orderIdentifier, @NonNull final String reason)
	{
		runProcess(PROCESS_ReleaseLock, TableRecordReference.of(I_C_Order.Table_Name, orderTable.get(orderIdentifier).getC_Order_ID()), reason);
	}

	/**
	 * Asserts that the back-office release of an order is refused with the given AD_Message key (nothing is changed then).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: back-office release of order order1 is refused with de.metas.connecttransport.ReleaseDeliveredCompleteShipmentFirst
	 * }</pre>
	 */
	@Then("^CT: back-office release of order (\\S+) is refused with (\\S+)$")
	public void releaseOrderRefused(@NonNull final String orderIdentifier, @NonNull final String messageKey)
	{
		StepDefUtil.assertThrowsWithAdMessage(() -> releaseOrder(orderIdentifier, "test"), AdMessageKey.of(messageKey));
	}

	/**
	 * Runs the nightly re-entry process with the clock fixed to the given local time (org time zone).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the nightly re-entry runs at 2026-11-27T02:00
	 * }</pre>
	 */
	@When("^CT: the nightly re-entry runs at (\\S+)$")
	public void nightlyReEntry(@NonNull final String localDateTime)
	{
		SystemTime.setFixedTimeSource(LocalDateTime.parse(localDateTime).atZone(orgDAO.getTimeZone(OrgId.ANY)));
		runProcess(PROCESS_ReEntryNightly, null, null);
	}

	/**
	 * Asserts whether the sales order is Connect-Transport relevant: a planning of one of its schedules was in the file of a send, so the
	 * back-office may release it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the order order1 is Connect-Transport relevant
	 * Then CT: the order copy is not Connect-Transport relevant
	 * }</pre>
	 */
	@Then("^CT: the order (\\S+) is (not )?Connect-Transport relevant$")
	public void orderIsCTRelevant(@NonNull final String orderIdentifier, final String not)
	{
		final OrderId orderId = OrderId.ofRepoId(orderTable.get(orderIdentifier).getC_Order_ID());
		assertThat(SpringContextHolder.instance.getBean(CTLockService.class).hasCTRelevantSchedule(orderId))
				.as("order %s is Connect-Transport relevant", orderIdentifier)
				.isEqualTo(not == null);
	}

	// ------------------------------------------------------------------------------------------------------------
	// lock guard
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Asserts that a document action on a sales order is rejected because the order is locked by the CT final send.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the order order1 cannot be reactivated because it is CT-locked
	 * }</pre>
	 */
	@Then("^CT: the order (\\S+) cannot be (reactivated|voided|closed) because it is CT-locked$")
	public void orderActionRejectedByLock(@NonNull final String orderIdentifier, @NonNull final String action)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		order.setDocAction(IDocument.ACTION_Complete);
		final String docAction;
		final String expectedStatus;
		switch (action)
		{
			case "reactivated":
				docAction = IDocument.ACTION_ReActivate;
				expectedStatus = IDocument.STATUS_InProgress;
				break;
			case "voided":
				docAction = IDocument.ACTION_Void;
				expectedStatus = IDocument.STATUS_Voided;
				break;
			default:
				docAction = IDocument.ACTION_Close;
				expectedStatus = IDocument.STATUS_Closed;
				break;
		}
		StepDefUtil.assertThrowsWithAdMessage(() -> documentBL.processEx(order, docAction, expectedStatus), DELIVERY_DATA_LOCKED);
	}

	/**
	 * Asserts that a user changing a shipment schedule in a window is rejected because the schedule is locked by the CT final send.
	 * The save is marked as a manual user action, as the WebUI's save does: the lock guards user changes only.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the locked shipment schedule<br>
	 *   at least one of the changed fields:<br>
	 *   <b>QtyOrdered_Override</b>, <b>QtyToDeliver_Override</b> — quantity overrides<br>
	 *   <b>DeliveryDate_Override</b>, <b>PreparationDate_Override</b> — date overrides ({@code yyyy-MM-dd})<br>
	 *   <b>C_BPartner_Override_ID</b> (identifier-ref), <b>C_BP_Location_Override_ID</b> (identifier-ref),
	 *   <b>M_Warehouse_Override_ID</b> (identifier-ref), <b>M_Shipper_ID</b> (identifier-ref) — partner, address, warehouse and shipper<br>
	 *   <b>DeliveryRule_Override</b>, <b>DeliveryViaRule_Override</b> — delivery rule and delivery-via rule codes<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData,
	 * M_Warehouse_StepDefData, M_Shipper_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: changing the shipment schedule is rejected because it is CT-locked:
	 *   | M_ShipmentSchedule_ID | QtyOrdered_Override |
	 *   | schedule_order1       | 5                   |
	 * }</pre>
	 */
	@Then("^CT: changing the shipment schedule is rejected because it is CT-locked:$")
	public void scheduleChangeRejectedByLock(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.forEach(row -> {
					final I_M_ShipmentSchedule schedule = row.getAsIdentifier().lookupNotNullIn(shipmentScheduleTable);
					assertThat(applyUserChanges(schedule, row)).as("changed fields of the shipment schedule in %s", row).isPositive();
					assertUserSaveRejectedByLock(schedule);
				});
	}

	/** @return how many fields were changed */
	private int applyUserChanges(@NonNull final I_M_ShipmentSchedule schedule, @NonNull final DataTableRow row)
	{
		final List<Runnable> changes = new ArrayList<>();
		row.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override)
				.ifPresent(qty -> changes.add(() -> schedule.setQtyOrdered_Override(qty)));
		row.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override)
				.ifPresent(qty -> changes.add(() -> schedule.setQtyToDeliver_Override(qty)));
		row.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override)
				.ifPresent(date -> changes.add(() -> schedule.setDeliveryDate_Override(TimeUtil.asTimestamp(date))));
		row.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override)
				.ifPresent(date -> changes.add(() -> schedule.setPreparationDate_Override(TimeUtil.asTimestamp(date))));
		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID)
				.ifPresent(id -> changes.add(() -> schedule.setC_BPartner_Override_ID(id.lookupNotNullIn(bpartnerTable).getC_BPartner_ID())));
		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID)
				.ifPresent(id -> changes.add(() -> schedule.setC_BP_Location_Override_ID(id.lookupNotNullIn(bpartnerLocationTable).getC_BPartner_Location_ID())));
		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID)
				.ifPresent(id -> changes.add(() -> schedule.setM_Warehouse_Override_ID(id.lookupNotNullIn(warehouseTable).getM_Warehouse_ID())));
		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID)
				.ifPresent(id -> changes.add(() -> schedule.setM_Shipper_ID(id.lookupNotNullIn(shipperTable).getM_Shipper_ID())));
		row.getAsOptionalString(I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule_Override)
				.ifPresent(rule -> changes.add(() -> schedule.setDeliveryRule_Override(rule)));
		row.getAsOptionalString(I_M_ShipmentSchedule.COLUMNNAME_DeliveryViaRule_Override)
				.ifPresent(rule -> changes.add(() -> schedule.setDeliveryViaRule_Override(rule)));
		changes.forEach(Runnable::run);
		return changes.size();
	}

	/**
	 * Asserts that a user closing a shipment schedule in a window is rejected because the schedule is locked by the CT final send
	 * (the save is marked as a manual user action, as the WebUI's save does).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: closing shipment schedule schedule1 is rejected because it is CT-locked
	 * }</pre>
	 */
	@Then("^CT: closing shipment schedule (\\S+) is rejected because it is CT-locked$")
	public void scheduleCloseRejectedByLock(@NonNull final String scheduleIdentifier)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(scheduleIdentifier);
		schedule.setIsClosed(true);
		assertUserSaveRejectedByLock(schedule);
	}

	/**
	 * Asserts that the user process "change delivery date" ({@code M_ShipmentSchedule_ChangeDeliveryDate}), run on the given shipment
	 * schedule, is rejected because the schedule is locked by the CT final send, and that the schedule's delivery date override is unchanged.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: changing the delivery date of shipment schedule schedule1 to 2026-11-30 with the process is rejected because it is CT-locked
	 * }</pre>
	 */
	@Then("^CT: changing the delivery date of shipment schedule (\\S+) to (\\S+) with the process is rejected because it is CT-locked$")
	public void changeDeliveryDateProcessRejectedByLock(@NonNull final String scheduleIdentifier, @NonNull final String deliveryDate)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(scheduleIdentifier);
		final Timestamp deliveryDateOverrideBefore = schedule.getDeliveryDate_Override();

		StepDefUtil.assertThrowsWithAdMessage(
				() -> runProcessOnSelection(
						M_ShipmentSchedule_ChangeDeliveryDate.class,
						ClientId.ofRepoId(schedule.getAD_Client_ID()),
						I_M_ShipmentSchedule.Table_Name,
						I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "=" + schedule.getM_ShipmentSchedule_ID(),
						processInfo -> processInfo.addParameter(M_ShipmentSchedule_ChangeDeliveryDate.PARAM_DeliveryDate, TimeUtil.asTimestamp(LocalDate.parse(deliveryDate)))),
				DELIVERY_DATA_LOCKED);

		InterfaceWrapperHelper.refresh(schedule);
		assertThat(schedule.getDeliveryDate_Override()).as("DeliveryDate_Override of %s", scheduleIdentifier).isEqualTo(deliveryDateOverrideBefore);
	}

	/**
	 * Asserts that the user process "close invoice candidates" ({@code C_Invoice_Candidate_Close}), run on the given invoice candidate of a
	 * sales order line, is rejected because the line's shipment schedule is locked by the CT final send; the candidate and the shipment
	 * schedule stay open.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: closing invoice candidate ic1 with the process is rejected because it is CT-locked
	 * }</pre>
	 */
	@Then("^CT: closing invoice candidate (\\S+) with the process is rejected because it is CT-locked$")
	public void closeInvoiceCandidateProcessRejectedByLock(@NonNull final String invoiceCandidateIdentifier)
	{
		final I_C_Invoice_Candidate candidate = invoiceCandidateTable.get(invoiceCandidateIdentifier);

		StepDefUtil.assertThrowsWithAdMessage(
				() -> runProcessOnSelection(
						C_Invoice_Candidate_Close.class,
						ClientId.ofRepoId(candidate.getAD_Client_ID()),
						I_C_Invoice_Candidate.Table_Name,
						I_C_Invoice_Candidate.COLUMNNAME_C_Invoice_Candidate_ID + "=" + candidate.getC_Invoice_Candidate_ID(),
						processInfo -> {}),
				DELIVERY_DATA_LOCKED);

		InterfaceWrapperHelper.refresh(candidate);
		assertThat(candidate.getProcessed_Override()).as("Processed_Override of %s", invoiceCandidateIdentifier).isNotEqualTo("Y");
	}

	/**
	 * Runs a user process on a selection, the way the WebUI does: synchronously, under the record's client and the {@code WebUI} role.
	 */
	private void runProcessOnSelection(
			@NonNull final Class<? extends JavaProcess> processClass,
			@NonNull final ClientId clientId,
			@NonNull final String tableName,
			@NonNull final String whereClause,
			@NonNull final Consumer<ProcessInfo.ProcessInfoBuilder> parameters)
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(processClass);
		assertThat(processId).as("AD_Process of %s", processClass.getSimpleName()).isNotNull();

		final RoleId roleId = roleDAO.getUserRoles(Env.getLoggedUserId())
				.stream()
				.filter(role -> "WebUI".equals(role.getName()))
				.map(Role::getId)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("WebUI role not found for the logged-in user"));

		final ProcessInfo.ProcessInfoBuilder processInfo = ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setClientId(clientId)
				.setRoleId(roleId)
				.setCreateTemporaryCtx()
				.setTableName(tableName)
				.setWhereClause(whereClause);
		parameters.accept(processInfo);

		processInfo.buildAndPrepareExecution()
				.switchContextWhenRunning()
				.executeSync()
				.getResult()
				.propagateErrorIfAny();
	}

	private static void assertUserSaveRejectedByLock(@NonNull final I_M_ShipmentSchedule schedule)
	{
		InterfaceWrapperHelperUtils.set_ManualUserAction(schedule);
		try
		{
			StepDefUtil.assertThrowsWithAdMessage(() -> InterfaceWrapperHelper.saveRecord(schedule), DELIVERY_DATA_LOCKED);
		}
		finally
		{
			InterfaceWrapperHelperUtils.unset_ManualUserAction(schedule);
		}
	}

	// ------------------------------------------------------------------------------------------------------------
	// notifications
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Asserts how many Connect-Transport notifications (AD_Issue rows created by the CT notifier during this scenario) contain the given text.
	 * {@code {order:<identifier>}} in the text stands for the document number of that order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: 1 notification contains "orders re-entered for picking: 10001"
	 * }</pre>
	 */
	@Then("^CT: (\\d+) notifications? contains? \"(.*)\"$")
	public void assertNotificationCount(final int expectedCount, @NonNull final String text)
	{
		final int count = queryBL.createQueryBuilder(I_AD_Issue.class)
				.addCompareFilter(I_AD_Issue.COLUMNNAME_AD_Issue_ID, CompareQueryFilter.Operator.GREATER, issueIdBaseline)
				.addStringLikeFilter(I_AD_Issue.COLUMNNAME_IssueSummary, CTOrderPlaceholders.resolve(text, orderTable), false)
				.create()
				.count();
		assertThat(count).as("notifications containing '%s'", text).isEqualTo(expectedCount);
	}

	/**
	 * Waits up to 30 s until the given number of user notices of the user {@code metasfresh} ({@code AD_Note} rows created during this scenario)
	 * with the given message, severity and a parameter containing the given text exist, then asserts that exactly that many exist. Notices are
	 * sent after commit, to every user of the role in sysconfig {@code de.metas.connecttransport.NotifyRoleId} (set it with
	 * {@code temporarily set sys config int value ...} to a role of {@code metasfresh}). {@code {order:<identifier>}} in the text stands for the
	 * document number of that order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: 1 user notice de.metas.connecttransport.PostalMissing with severity Warning contains "Postfreie Strasse 7, Ortlos: {order:orderNoPc}"
	 * }</pre>
	 */
	@Then("^CT: (\\d+) user notices? (\\S+) with severity (\\w+) contains? \"(.*)\"$")
	public void assertUserNoticeCount(final int expectedCount, @NonNull final String messageValue, @NonNull final String severity, @NonNull final String text) throws InterruptedException
	{
		final AdMessageId messageId = msgBL.getIdByAdMessage(AdMessageKey.of(messageValue))
				.orElseThrow(() -> new AdempiereException("No AD_Message " + messageValue));
		final Supplier<Integer> count = () -> queryBL.createQueryBuilder(I_AD_Note.class)
				.addCompareFilter(I_AD_Note.COLUMNNAME_AD_Note_ID, CompareQueryFilter.Operator.GREATER, noteIdBaseline)
				.addEqualsFilter(I_AD_Note.COLUMNNAME_AD_Message_ID, messageId)
				.addEqualsFilter(I_AD_Note.COLUMNNAME_AD_User_ID, UserId.METASFRESH)
				.addEqualsFilter(I_AD_Note.COLUMNNAME_NotificationSeverity, NotificationSeverity.valueOf(severity))
				.addStringLikeFilter(I_AD_Note.COLUMNNAME_AD_Message_ParamsJSON, CTOrderPlaceholders.resolve(text, orderTable), false)
				.create()
				.count();

		StepDefUtil.tryAndWait(30, 500, () -> count.get() >= expectedCount);
		assertThat(count.get()).as("user notices %s containing '%s'", messageValue, text).isEqualTo(expectedCount);
	}

	// ------------------------------------------------------------------------------------------------------------
	// helpers
	// ------------------------------------------------------------------------------------------------------------

	private static final AdMessageKey DELIVERY_DATA_LOCKED = AdMessageKey.of("de.metas.inoutcandidate.DeliveryDataLocked");

	private List<I_CT_Send> retrieveNewSends()
	{
		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.GREATER, lastReportedSendId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.list();
	}

	@Nullable
	private Timestamp getFinalSentAt(final String sendIdentifier)
	{
		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoId(ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID());
		return tourInstanceRepository.getById(tourInstanceId).getCT_FinalSentAt();
	}

	private int getPInstanceId(final String sendIdentifier)
	{
		final int pInstanceId = ctSendTable.get(sendIdentifier).getAD_PInstance_ID();
		assertThat(pInstanceId).as("AD_PInstance_ID of send %s (the export was not invoked)", sendIdentifier).isPositive();
		return pInstanceId;
	}

	private ZonedDateTime toZonedDateTime(final String localDateTime, final I_M_Shipper shipper)
	{
		final ZoneId zone = orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(shipper.getAD_Org_ID()));
		return LocalDateTime.parse(localDateTime).atZone(zone);
	}

	private void runProcess(final String processValue, final TableRecordReference recordRef, final String releaseReason)
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue(processValue);
		assertThat(processId).as("AD_Process %s", processValue).isNotNull();

		final ProcessInfo.ProcessInfoBuilder processInfo = ProcessInfo.builder().setAD_Process_ID(processId.getRepoId());
		if (recordRef != null)
		{
			processInfo.setRecord(recordRef);
		}
		if (releaseReason != null)
		{
			processInfo.addParameter("CT_ReleaseReason", releaseReason);
		}
		if (PROCESS_ReUpload.equals(processValue))
		{
			// the dispatcher confirms that planning in Connect-Transport has not started
			processInfo.addParameter("IsReUploadConfirmed", true);
		}
		processInfo.buildAndPrepareExecution().executeSync().getResult().propagateErrorIfAny();
	}
}
