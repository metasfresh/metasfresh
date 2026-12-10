package de.metas.cucumber.stepdefs.connecttransport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_BPartner_DeliveryDay;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTFinalSendDeadlineMonitor;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.InterfaceWrapperHelperUtils;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.api.APIRequest;
import de.metas.cucumber.stepdefs.api.RESTUtil;
import de.metas.cucumber.stepdefs.deliveryplanning.M_Delivery_Planning_StepDefData;
import de.metas.cucumber.stepdefs.externalsystem.ExternalSystem_Config_ScriptedExportConversion_StepDefData;
import de.metas.cucumber.stepdefs.invoicecandidate.C_Invoice_Candidate_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.BooleanWithReason;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.handlingunits.model.X_M_Picking_Job;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.process.M_ShipmentSchedule_ChangeDeliveryDate;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.process.C_Invoice_Candidate_Close;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessInfo;
import de.metas.security.IRoleDAO;
import de.metas.security.Role;
import de.metas.security.RoleId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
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
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.POInfo;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions of the Connect-Transport (CT) send side: the scheduler of the sends, the simulated upload result,
 * the CT processes (send final now, back-office release, nightly re-entry) and generic "set / assert columns" steps for the CT columns.
 * <p>
 * Orders, shipment schedules, shippers, warehouses etc. are created with the existing step definitions; this class only adds what is
 * specific to Connect-Transport.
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
	private static final String PSEUDO_TABLE_TourInstanceOfSend = "M_Tour_Instance";
	private static final Pattern TEMPLATE_PATTERN = Pattern.compile("\\{(loc|order):([^}]+)}");
	private static final Pattern TIME_OF_DAY_PATTERN = Pattern.compile("\\d{1,2}:\\d{2}");

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IShipmentScheduleInvalidateBL shipmentScheduleInvalidateBL = Services.get(IShipmentScheduleInvalidateBL.class);
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	@NonNull private final CTRunCalendar runCalendar = SpringContextHolder.instance.getBean(CTRunCalendar.class);
	@NonNull private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);
	@NonNull private final CTFinalSendDeadlineMonitor deadlineMonitor = SpringContextHolder.instance.getBean(CTFinalSendDeadlineMonitor.class);

	@NonNull private final CT_StepDefData ctSendTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_OrderLine_StepDefData orderLineTable;
	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_Delivery_Planning_StepDefData deliveryPlanningTable;
	@NonNull private final M_Shipper_StepDefData shipperTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_Tour_StepDefData tourTable;
	@NonNull private final ExternalSystem_Config_ScriptedExportConversion_StepDefData scriptedCfgTable;
	@NonNull private final C_Invoice_Candidate_StepDefData invoiceCandidateTable;

	/** The highest {@code CT_Send_ID} that a "the new sends are" step has already reported. */
	private int lastReportedSendId = 0;
	/** The highest {@code AD_Issue_ID} that existed when the scenario started. */
	private int issueIdBaseline = 0;
	private Timestamp rememberedFinalSentAt;

	// ------------------------------------------------------------------------------------------------------------
	// setup
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Removes the Connect-Transport state of earlier scenarios (this feature on a re-run, or a failed run), so that the selection of a run
	 * only sees the records of this scenario: every shipper is switched off for Connect-Transport, the tours lose their tour type,
	 * the delivery plannings that carry CT data are deactivated and forget their {@code CT_Send}, all {@code CT_Tour}, {@code CT_Send_Planning} and {@code CT_Send} rows are deleted and
	 * the scripted-export config sysconfig is emptied. Put it at the start of the {@code Background}.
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
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Shipper.COLUMNNAME_IsCT_Enabled, false)
				.execute();

		queryBL.createQueryBuilder(I_M_Tour.class)
				.addNotNull(I_M_Tour.COLUMNNAME_CT_TourType)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Tour.COLUMNNAME_CT_TourType, null)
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
				.addSetColumnValue(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID, null)
				.execute();

		// a planning remembers the CT_Send that keyed it (FK), so it must let go before the sends are deleted
		queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_Send_ID)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_Delivery_Planning.COLUMNNAME_CT_Send_ID, null)
				.execute();

		queryBL.createQueryBuilder(I_CT_Tour.class).create().deleteDirectly();
		queryBL.createQueryBuilder(I_CT_Send_Planning.class).create().deleteDirectly(); // the sends' snapshots reference the sends (FK)
		queryBL.createQueryBuilder(I_CT_Send.class).create().deleteDirectly();

		sysConfigBL.setValue(SYSCONFIG_ScriptedExportConfigId, "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		issueIdBaseline = queryBL.createQueryBuilder(I_AD_Issue.class).create().maxInt(I_AD_Issue.COLUMNNAME_AD_Issue_ID);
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
	@Given("the CT scripted-export config {string} is used")
	public void useScriptedExportConfig(@NonNull final String configIdentifier)
	{
		final int configId = scriptedCfgTable.get(configIdentifier).getId().getRepoId();
		sysConfigBL.setValue(SYSCONFIG_ScriptedExportConfigId, String.valueOf(configId), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
	}

	/**
	 * Creates an active {@code M_Tour} of the given Connect-Transport tour type (the send finds the tour of its tour type).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: M_Tour nightTour with CT_TourType N exists
	 * }</pre>
	 */
	@Given("^CT: M_Tour (\\S+) with CT_TourType (N|T) exists$")
	public void createTour(@NonNull final String identifier, @NonNull final String tourType)
	{
		final I_M_Tour tour = InterfaceWrapperHelper.newInstance(I_M_Tour.class);
		tour.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		tour.setName("CT " + tourType + " " + System.nanoTime());
		tour.setCT_TourType(tourType);
		InterfaceWrapperHelper.saveRecord(tour);
		tourTable.put(identifier, tour);
	}

	/**
	 * Creates the delivery-day rows ({@code CT_BPartner_DeliveryDay}) of a customer.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: the delivery days of customer customer are Monday, Wednesday, Friday
	 * }</pre>
	 */
	@Given("^CT: the delivery days of customer (\\S+) are (.+)$")
	public void createDeliveryDays(@NonNull final String customerIdentifier, @NonNull final String weekDays)
	{
		final int bpartnerId = bpartnerTable.get(customerIdentifier).getC_BPartner_ID();
		for (final String name : weekDays.split(","))
		{
			final DayOfWeek dayOfWeek = DayOfWeek.valueOf(name.trim().toUpperCase(Locale.ROOT));
			final I_CT_BPartner_DeliveryDay row = InterfaceWrapperHelper.newInstance(I_CT_BPartner_DeliveryDay.class);
			row.setC_BPartner_ID(bpartnerId);
			row.setWeekDay(String.valueOf(dayOfWeek.getValue()));
			InterfaceWrapperHelper.saveRecord(row);
		}
	}

	/**
	 * Sets columns of a record known by identifier, then saves it. One data row; each header is a column name, the cell its value.
	 * {@code null}/blank sets null; a time of day {@code HH:mm} and a date {@code yyyy-MM-dd} are accepted for timestamp columns;
	 * for an {@code _ID} column the cell may be the identifier of a business partner, location, warehouse or shipper.
	 * <p>
	 * Supported tables: M_Shipper, M_Warehouse, C_BPartner, C_BPartner_Location, M_Product, C_Order, C_OrderLine, M_ShipmentSchedule,
	 * M_Delivery_Planning, CT_Send, M_Tour.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: the following columns are set on M_Shipper shipperCT:
	 *   | IsCT_Enabled | CT_SendStartTime | CT_CutOffTime |
	 *   | Y            | 06:30            | 14:30         |
	 * }</pre>
	 */
	@Given("^CT: the following columns are set on (\\w+) (\\S+):$")
	public void setColumns(@NonNull final String tableName, @NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final Object record = loadRecord(tableName, identifier);
		final POInfo poInfo = POInfo.getPOInfo(tableName);
		DataTableRow.singleRow(dataTable).asMap().forEach((column, value) -> {
			assertThat(poInfo.getColumnIndex(column)).as("column %s of %s", column, tableName).isGreaterThanOrEqualTo(0);
			InterfaceWrapperHelper.setValue(record, column, coerce(poInfo, column, value));
		});
		InterfaceWrapperHelper.saveRecord(record);
	}

	/**
	 * Asserts columns of a record known by identifier. Cell syntax: {@code null}/blank = empty; {@code <set>} = not empty;
	 * {@code ~text} = contains; {@code {loc:identifier}} = C_BPartner_Location_ID, {@code {order:identifier}} = order document no;
	 * booleans {@code Y/N/true/false}; numbers compare numerically; timestamp columns compare as date ({@code yyyy-MM-dd}).
	 * The pseudo table {@code M_Tour_Instance} takes the identifier of a send and checks the tour instance of that send.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the following columns of M_ShipmentSchedule schedule are:
	 *   | IsCT_Locked | IsCT_ReadyForPicking |
	 *   | Y           | N                    |
	 * }</pre>
	 */
	@Then("^CT: the following columns of (\\w+) (\\S+) are:$")
	public void assertColumns(@NonNull final String tableName, @NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final Object record = loadRecord(tableName, identifier);
		assertRecordColumns(record, tableName, DataTableRow.singleRow(dataTable).asMap(), identifier);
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
		final I_M_Delivery_Planning planning = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleTable.get(scheduleIdentifier).getM_ShipmentSchedule_ID())
				.addOnlyActiveRecordsFilter()
				.orderByDescending(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.first(I_M_Delivery_Planning.class);
		assertThat(planning).as("current planning of %s", scheduleIdentifier).isNotNull();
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
	 * Loads the (single) shipment schedule of a sales order under an identifier; waits up to 30 seconds for the asynchronous creation
	 * of the schedule. Use it for orders whose order line has no identifier (e.g. a cloned order).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: the shipment schedule of order copy is loaded as copySchedule
	 * }</pre>
	 */
	@Given("^CT: the shipment schedule of order (\\S+) is loaded as (\\S+)$")
	public void loadScheduleOfOrder(@NonNull final String orderIdentifier, @NonNull final String scheduleIdentifier) throws InterruptedException
	{
		final int orderId = orderTable.get(orderIdentifier).getC_Order_ID();
		final I_M_ShipmentSchedule schedule = StepDefUtil.tryAndWaitForItem(
						queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
								.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
								.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
								.create())
				.validateUsingFunction(record -> shipmentScheduleInvalidateBL.isFlaggedForRecompute(ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID()))
						? BooleanWithReason.falseBecause("shipment schedule still flagged for recompute")
						: BooleanWithReason.TRUE)
				.maxWaitSeconds(30)
				.checkingIntervalMs(1000L)
				.execute();
		shipmentScheduleTable.putOrReplace(StepDefDataIdentifier.ofString(scheduleIdentifier), schedule);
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

	// ------------------------------------------------------------------------------------------------------------
	// scheduler + sends
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Runs what the CT_SendIfDue scheduler process does at the given local time (org time zone): the clock is fixed to that time, then, per
	 * Connect-Transport shipper, the final-send deadline is checked and every due send is executed. (The process itself reads the real clock,
	 * so its loop is replayed here.)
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
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.orderBy(I_M_Shipper.COLUMNNAME_M_Shipper_ID)
				.create()
				.list();
		assertThat(shippers).as("CT-enabled shippers").isNotEmpty();

		for (final I_M_Shipper shipper : shippers)
		{
			final ShipperId shipperId = ShipperId.ofRepoId(shipper.getM_Shipper_ID());
			final ZonedDateTime nowZoned = toZonedDateTime(localDateTime, shipper);
			SystemTime.setFixedTimeSource(nowZoned);
			final Instant now = nowZoned.toInstant();

			final List<CTDueSend> dueSends = runCalendar.getDueSends(now, shipperId);
			deadlineMonitor.notifyIfDeadlinePassed(shipperId, now);
			dueSends.forEach(sendService::send);
		}
	}

	/**
	 * Asserts the sends created since the last such step (in creation order) and gives them identifiers. One row per send; the
	 * {@code Identifier} column names it, every other column is asserted like in {@code CT: the following columns of ...}.
	 * An empty expectation is written with a single data row whose Identifier is {@code none}: see the step {@code CT: no new send exists}.
	 *
	 * @cucumber.stepdef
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
		final ImmutableList<DataTableRow> rows = DataTableRows.of(dataTable).toList();
		assertThat(newSends).as("new CT_Send rows %s", newSends).hasSize(rows.size());
		for (int i = 0; i < rows.size(); i++)
		{
			final DataTableRow row = rows.get(i);
			final I_CT_Send send = newSends.get(i);
			ctSendTable.put(row.getAsIdentifier(), send);
			final Map<String, String> expected = new LinkedHashMap<>(row.asMap());
			expected.remove(StepDefDataIdentifier.SUFFIX);
			assertRecordColumns(send, I_CT_Send.Table_Name, expected, row.getAsIdentifier().getAsString());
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
	 * Reports the upload of a send as successful: posts the real callback {@code /api/v2/externalsystem/externalstatus/{AD_PInstance_ID}/ok},
	 * as Camel does after the SFTP put. Needs the synchronous {@code API_Audit_Config} of the feature's Background.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When the CT upload of send "finalN" is reported OK
	 * }</pre>
	 */
	@When("the CT upload of send {string} is reported OK")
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
	@When("the CT upload of send {string} is reported failed with {string}")
	public void uploadReportedFailed(@NonNull final String sendIdentifier, @NonNull final String message) throws IOException
	{
		final JsonError jsonError = JsonError.builder()
				.error(JsonErrorItem.builder()
						.message(message)
						.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
						.build())
				.build();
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
	 * Asserts the stops of the outbound JSON of a send (what the {@code CT_Send_OutboundJSON} process hands to the export script).
	 * One row per stop, in order. Columns: any {@code JsonCTStop} property name (e.g. stopKey, customerNo, weightKg, space, tourType,
	 * direction, depotPlaceId, runDate, deliveryDate) plus {@code orderNos} (comma separated) and {@code itemCount}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the outbound JSON of send "hourlyN" has stops:
	 *   | stopKey                        | weightKg | space | itemCount |
	 *   | 20261123-N-{loc:loc}-D-0-55500 | 132.84   | 11    | 4         |
	 * }</pre>
	 */
	@Then("CT: the outbound JSON of send {string} has stops:")
	public void assertOutboundJson(@NonNull final String sendIdentifier, @NonNull final DataTable dataTable)
	{
		final List<JsonCTStop> stops = sendService.getStopsJson(ctSendTable.get(sendIdentifier).getCT_Send_ID());
		final List<DataTableRow> rows = DataTableRows.of(dataTable).toList();
		assertThat(stops).as("stops of %s", sendIdentifier).hasSize(rows.size());
		for (int i = 0; i < rows.size(); i++)
		{
			final Map<String, Object> actual = JsonObjectMapperHolder.sharedJsonObjectMapper()
					.convertValue(stops.get(i), new TypeReference<Map<String, Object>>() {});
			actual.put("itemCount", stops.get(i).getItems().size());
			actual.put("orderNos", String.join(",", stops.get(i).getOrderNos()));
			for (final Map.Entry<String, String> expected : rows.get(i).asMap().entrySet())
			{
				final String expectedValue = resolveTemplate(expected.getValue());
				final Object actualValue = actual.get(expected.getKey());
				assertThat(actualValue).as("%s of stop %s", expected.getKey(), i).isNotNull();
				if (isNumber(expectedValue) && isNumber(String.valueOf(actualValue)))
				{
					assertThat(new BigDecimal(String.valueOf(actualValue))).as("%s of stop %s", expected.getKey(), i).isEqualByComparingTo(new BigDecimal(expectedValue));
				}
				else
				{
					assertThat(String.valueOf(actualValue)).as("%s of stop %s", expected.getKey(), i).isEqualTo(expectedValue);
				}
			}
		}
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
	 * Creates a {@code CT_Tour} under the tour instance of a send (what Connect-Transport's tour assignment does).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And CT: a CT_Tour exists under the tour instance of send finalN
	 * }</pre>
	 */
	@Given("^CT: a CT_Tour exists under the tour instance of send (\\S+)$")
	public void createCTTour(@NonNull final String sendIdentifier)
	{
		final I_CT_Tour tour = InterfaceWrapperHelper.newInstance(I_CT_Tour.class);
		tour.setM_Tour_Instance_ID(ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID());
		tour.setCT_TourRef("2026-12-02-Tour-21");
		InterfaceWrapperHelper.saveRecord(tour);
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
		StepDefUtil.assertThrowsWithAdMessage(() -> documentBL.processEx(order, docAction, expectedStatus), CT_LOCKED);
	}

	/**
	 * Asserts that a user changing one column of a shipment schedule in a window is rejected because the schedule is locked by the
	 * CT final send. The save is marked as a manual user action, as the WebUI's save does: the lock guards user changes only.
	 * The value may be a number, a date, a text or the identifier of a business partner / location / warehouse / shipper.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: setting QtyOrdered_Override of shipment schedule schedule1 to 5 is rejected because it is CT-locked
	 * }</pre>
	 */
	@Then("^CT: setting (\\S+) of shipment schedule (\\S+) to (\\S+) is rejected because it is CT-locked$")
	public void scheduleColumnRejectedByLock(@NonNull final String column, @NonNull final String scheduleIdentifier, @NonNull final String value)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(scheduleIdentifier);
		final POInfo poInfo = POInfo.getPOInfo(I_M_ShipmentSchedule.Table_Name);
		InterfaceWrapperHelper.setValue(schedule, column, coerce(poInfo, column, value));
		assertUserSaveRejectedByLock(schedule);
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
				CT_LOCKED);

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
				CT_LOCKED);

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
			StepDefUtil.assertThrowsWithAdMessage(() -> InterfaceWrapperHelper.saveRecord(schedule), CT_LOCKED);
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
				.addStringLikeFilter(I_AD_Issue.COLUMNNAME_IssueSummary, resolveTemplate(text), false)
				.create()
				.count();
		assertThat(count).as("notifications containing '%s'", text).isEqualTo(expectedCount);
	}

	// ------------------------------------------------------------------------------------------------------------
	// helpers
	// ------------------------------------------------------------------------------------------------------------

	private static final AdMessageKey CT_LOCKED = AdMessageKey.of("de.metas.inoutcandidate.CTLockedByFinalSend");

	private List<I_CT_Send> retrieveNewSends()
	{
		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.GREATER, lastReportedSendId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.list();
	}

	private Timestamp getFinalSentAt(final String sendIdentifier)
	{
		return InterfaceWrapperHelper.load(ctSendTable.get(sendIdentifier).getM_Tour_Instance_ID(), I_M_Tour_Instance.class).getCT_FinalSentAt();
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
		processInfo.buildAndPrepareExecution().executeSync().getResult().propagateErrorIfAny();
	}

	private Object loadRecord(final String tableName, final String identifier)
	{
		switch (tableName)
		{
			case I_M_Shipper.Table_Name: return shipperTable.get(identifier);
			case I_M_Warehouse.Table_Name: return warehouseTable.get(identifier);
			case I_C_BPartner.Table_Name: return bpartnerTable.get(identifier);
			case I_C_BPartner_Location.Table_Name: return bpartnerLocationTable.get(identifier);
			case I_M_Product.Table_Name: return productTable.get(identifier);
			case I_C_Order.Table_Name: return orderTable.get(identifier);
			case I_C_OrderLine.Table_Name: return orderLineTable.get(identifier);
			case I_M_ShipmentSchedule.Table_Name: return shipmentScheduleTable.get(identifier);
			case I_M_Delivery_Planning.Table_Name: return deliveryPlanningTable.get(identifier);
			case I_CT_Send.Table_Name: return ctSendTable.get(identifier);
			case I_M_Tour.Table_Name: return tourTable.get(identifier);
			case PSEUDO_TABLE_TourInstanceOfSend:
				return InterfaceWrapperHelper.load(ctSendTable.get(identifier).getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
			default: throw new AdempiereException("Unsupported table " + tableName);
		}
	}

	private int resolveReferencedId(final String value)
	{
		if (value.matches("\\d+"))
		{
			return Integer.parseInt(value);
		}
		final StepDefDataIdentifier id = StepDefDataIdentifier.ofString(value);
		if (bpartnerLocationTable.isPresent(id))
		{
			return bpartnerLocationTable.get(id).getC_BPartner_Location_ID();
		}
		if (bpartnerTable.isPresent(id))
		{
			return bpartnerTable.get(id).getC_BPartner_ID();
		}
		if (warehouseTable.isPresent(id))
		{
			return warehouseTable.get(id).getM_Warehouse_ID();
		}
		if (shipperTable.isPresent(id))
		{
			return shipperTable.get(id).getM_Shipper_ID();
		}
		throw new AdempiereException("Unknown identifier " + value);
	}

	private Object coerce(final POInfo poInfo, final String column, final String rawValue)
	{
		assertThat(poInfo.getColumnIndex(column)).as("column %s", column).isGreaterThanOrEqualTo(0);
		final String value = DataTableUtil.nullToken2Null(rawValue);
		if (value == null)
		{
			return null;
		}
		final Class<?> clazz = poInfo.getColumnClass(column);
		if (clazz == Boolean.class || clazz == boolean.class)
		{
			return "Y".equalsIgnoreCase(value) || "true".equalsIgnoreCase(value);
		}
		if (clazz == Integer.class || clazz == int.class)
		{
			return column.endsWith("_ID") ? resolveReferencedId(value) : Integer.parseInt(value);
		}
		if (clazz == BigDecimal.class)
		{
			return new BigDecimal(value);
		}
		if (clazz == Timestamp.class)
		{
			if (TIME_OF_DAY_PATTERN.matcher(value).matches())
			{
				final String[] parts = value.split(":");
				return Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
			}
			if (value.length() == 10)
			{
				return TimeUtil.asTimestamp(LocalDate.parse(value));
			}
			return Timestamp.from(ZonedDateTime.parse(value).toInstant());
		}
		return value;
	}

	private void assertRecordColumns(final Object record, final String tableName, final Map<String, String> expectedByColumn, final String identifier)
	{
		final POInfo poInfo = POInfo.getPOInfo(PSEUDO_TABLE_TourInstanceOfSend.equals(tableName) ? I_M_Tour_Instance.Table_Name : tableName);
		for (final Map.Entry<String, String> entry : expectedByColumn.entrySet())
		{
			final String column = entry.getKey();
			assertThat(poInfo.getColumnIndex(column)).as("column %s of %s", column, tableName).isGreaterThanOrEqualTo(0);
			final Object actual = InterfaceWrapperHelper.getValueOrNull(record, column);
			final String expected = DataTableUtil.nullToken2Null(entry.getValue());
			final String what = tableName + " " + identifier + "." + column;

			if (expected == null)
			{
				assertThat(isEmpty(actual)).as("%s expected empty but was %s", what, actual).isTrue();
				continue;
			}
			if ("<set>".equals(expected))
			{
				assertThat(isEmpty(actual)).as("%s expected to be set", what).isFalse();
				continue;
			}
			final String expectedResolved = resolveTemplate(expected);
			if (expectedResolved.startsWith("~"))
			{
				assertThat(String.valueOf(actual)).as(what).contains(expectedResolved.substring(1));
				continue;
			}

			final Class<?> clazz = poInfo.getColumnClass(column);
			if (clazz == Boolean.class || clazz == boolean.class)
			{
				final boolean expectedBoolean = "Y".equalsIgnoreCase(expectedResolved) || "true".equalsIgnoreCase(expectedResolved);
				assertThat(actual).as(what).isEqualTo(expectedBoolean);
			}
			else if (clazz == Timestamp.class)
			{
				assertThat(actual).as(what).isNotNull();
				final LocalDateTime actualDateTime = ((Timestamp)actual).toLocalDateTime();
				if (expectedResolved.length() == 10)
				{
					assertThat(actualDateTime.toLocalDate()).as(what).isEqualTo(LocalDate.parse(expectedResolved));
				}
				else
				{
					assertThat(actualDateTime.toLocalTime().toString()).as(what).isEqualTo(expectedResolved);
				}
			}
			else if (Number.class.isAssignableFrom(clazz) || clazz == int.class)
			{
				assertThat(actual).as(what).isNotNull();
				assertThat(new BigDecimal(String.valueOf(actual))).as(what).isEqualByComparingTo(new BigDecimal(expectedResolved));
			}
			else
			{
				assertThat(String.valueOf(actual)).as(what).isEqualTo(expectedResolved);
			}
		}
	}

	private static boolean isEmpty(final Object value)
	{
		return value == null || value.toString().isEmpty() || (value instanceof Integer && (Integer)value <= 0);
	}

	private static boolean isNumber(final String value)
	{
		return value != null && value.matches("-?\\d+(\\.\\d+)?");
	}

	private String resolveTemplate(final String text)
	{
		final Matcher matcher = TEMPLATE_PATTERN.matcher(text);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			final String replacement;
			if ("loc".equals(matcher.group(1)))
			{
				replacement = String.valueOf(bpartnerLocationTable.get(matcher.group(2)).getC_BPartner_Location_ID());
			}
			else
			{
				replacement = orderTable.get(matcher.group(2)).getDocumentNo();
			}
			matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(result);
		return result.toString();
	}
}
