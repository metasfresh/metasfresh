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

package de.metas.cucumber.stepdefs.shipmentschedule;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.async.AsyncBatchId;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.common.rest_api.v2.JsonAttributeSetInstance;
import de.metas.common.shipping.v2.JsonProduct;
import de.metas.common.shipping.v2.shipmentcandidate.JsonCustomer;
import de.metas.common.shipping.v2.shipmentcandidate.JsonResponseShipmentCandidate;
import de.metas.common.shipping.v2.shipmentcandidate.JsonResponseShipmentCandidates;
import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefDocAction;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.picking.M_Picking_Job_Schedule_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOut_StepDefData;
import de.metas.cucumber.stepdefs.shipper.Carrier_Goods_Type_StepDefData;
import de.metas.cucumber.stepdefs.shipper.Carrier_Product_StepDefData;
import de.metas.cucumber.stepdefs.shipper.Carrier_Service_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.cucumber.stepdefs.workpackage.C_Queue_WorkPackage_StepDefData;
import de.metas.cucumber.stepdefs.workpackage.WorkPackageQueueUtil;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.shipmentschedule.api.GenerateShipmentsForSchedulesRequest;
import de.metas.handlingunits.shipmentschedule.api.M_ShipmentSchedule_QuantityTypeToUse;
import de.metas.handlingunits.shipmentschedule.api.ShipmentService;
import de.metas.impex.api.IInputDataSourceDAO;
import de.metas.impex.model.I_AD_InputDataSource;
import de.metas.inout.InOutId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.CarrierAdviseStatus;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocBL;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentScheduleHandlerBL;
import de.metas.inoutcandidate.async.CreateMissingShipmentSchedulesWorkpackageProcessor;
import de.metas.inoutcandidate.async.UpdateInvalidShipmentSchedulesWorkpackageProcessor;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateRepository;
import de.metas.inoutcandidate.invalidation.segments.IShipmentScheduleSegment;
import de.metas.inoutcandidate.invalidation.segments.ShipmentScheduleSegments;
import de.metas.inoutcandidate.model.I_M_Picking_Job_Schedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_ExportAudit;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_Recompute;
import de.metas.logging.LogManager;
import de.metas.material.event.commons.AttributesKey;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.picking.api.PickingJobScheduleId;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleId;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleIdSet;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.rest_api.v2.attributes.JsonAttributeService;
import de.metas.shipping.ShipperId;
import de.metas.util.Check;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.StringUtils;

import java.time.LocalDate;
import java.time.ZoneId;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Singular;
import lombok.Value;
import org.adempiere.ad.dao.ICompositeQueryUpdater;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.mm.attributes.keys.AttributesKeys;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.IQuery;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_Project;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trx;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_C_Async_Batch_ID;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule_ExportAudit.COLUMNNAME_M_ShipmentSchedule_ExportAudit_ID;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_C_OrderLine.COLUMNNAME_M_AttributeSetInstance_ID;

@RequiredArgsConstructor
public class M_ShipmentSchedule_StepDef
{
	private final static Logger logger = LogManager.getLogger(M_ShipmentSchedule_StepDef.class);

	private static final String SHIP_BPARTNER = "shipBPartner";
	private static final String BILL_BPARTNER = "billBPartner";

	/**
	 * The two workpackage processors that can touch {@code M_ShipmentSchedule_Recompute} behind a scenario's back
	 * (see {@link #deleteAllUntaggedRecomputeMarkers()}): the recompute pass itself, and the create-missing run
	 * whose newly created schedules get invalidated — which both INSERTS markers and enqueues a recompute pass.
	 */
	private static final ImmutableList<String> RECOMPUTE_QUEUE_PROCESSOR_SHORT_NAMES = ImmutableList.of(
			UpdateInvalidShipmentSchedulesWorkpackageProcessor.class.getSimpleName(),
			CreateMissingShipmentSchedulesWorkpackageProcessor.class.getSimpleName());

	/**
	 * Timeout of the queue drain in {@link #deleteAllUntaggedRecomputeMarkers()}: this module's standard wait budget,
	 * and ~120 polls of a queue whose planner picks up work every 500ms ({@code CucumberLifeCycleSupport} sets
	 * {@code QueueProcessorPlanner.SYSCONFIG_POLLINTERVAL_MILLIS=500}), so it expires only when the queue is genuinely
	 * stuck, never when it is merely slow. When it does expire, {@link #logPendingRecomputeWorkPackages()} names the
	 * processor that is still busy and its pending count, so the failure is diagnosable rather than just a timeout.
	 */
	private static final int RECOMPUTE_QUEUE_DRAIN_TIMEOUT_SEC = 60;

	/** Poll interval of the queue drain — the planner's own poll interval; polling faster only adds queries. */
	private static final long RECOMPUTE_QUEUE_DRAIN_POLL_MS = 500;

	@NonNull private final JsonAttributeService jsonAttributeService = SpringContextHolder.instance.getBean(JsonAttributeService.class);
	@NonNull private final ShipmentService shipmentService = SpringContextHolder.instance.getBean(ShipmentService.class);
	@NonNull private final IShipmentScheduleInvalidateRepository shipmentScheduleInvalidateRepository = Services.get(IShipmentScheduleInvalidateRepository.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IShipmentScheduleHandlerBL shipmentScheduleHandlerBL = Services.get(IShipmentScheduleHandlerBL.class);
	@NonNull private final IShipmentScheduleInvalidateBL shipmentScheduleInvalidateBL = Services.get(IShipmentScheduleInvalidateBL.class);
	@NonNull private final IInputDataSourceDAO inputDataSourceDAO = Services.get(IInputDataSourceDAO.class);
	@NonNull private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final IShipmentScheduleAllocBL shipmentScheduleAllocBL = Services.get(IShipmentScheduleAllocBL.class);
	@NonNull private final IAttributeSetInstanceBL attributeSetInstanceBL = Services.get(IAttributeSetInstanceBL.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IADPInstanceDAO adPInstanceDAO = Services.get(IADPInstanceDAO.class);

	/** Recompute selection ids created by {@link #tagInvalidShipmentSchedulesForRecompute}, keyed by the scenario's selection identifier. */
	private final Map<String, PInstanceId> recomputeSelectionsByIdentifier = new HashMap<>();

	/**
	 * Regression coverage: orphaned {@code M_ShipmentSchedule_ID}s seeded by
	 * {@link #seedOrphanedUntaggedRecomputeMarker}, keyed by the scenario's identifier, so
	 * {@link #assertOrphanedRecomputeMarkerReaped} can look the id back up.
	 */
	private final Map<String, Integer> orphanedRecomputeMarkerScheduleIdsByIdentifier = new HashMap<>();

	/**
	 * M_ShipmentSchedule_IDs seeded by {@link #seedShipmentSchedulesWithUntaggedRecomputeMarker}. They carry
	 * a self-referential AD_Table_ID with no registered handler; {@link #deleteSeededRecomputeSchedules()}
	 * removes them (markers + rows) after the scenario so they cannot leak into another scenario's recompute
	 * sweep and jam the whole UpdateInvalidShipmentSchedules batch.
	 */
	private final List<Integer> seededRecomputeScheduleIds = new ArrayList<>();

	/**
	 * Schedule copies loaded by {@link #load_copy_for_later_recompute(String)}, by identifier. Step-def instances are per scenario.
	 */
	private final Map<String, I_M_ShipmentSchedule> staleShipmentScheduleCopiesByIdentifier = new HashMap<>();

	@NonNull private final AD_User_StepDefData userTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_OrderLine_StepDefData orderLineTable;
	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_Shipper_StepDefData shipperTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_ShipmentSchedule_ExportAudit_StepDefData shipmentScheduleExportAuditTable;
	@NonNull private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	@NonNull private final M_InOut_StepDefData shipmentTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final Carrier_Product_StepDefData carrierProductTable;
	@NonNull private final Carrier_Goods_Type_StepDefData carrierGoodsTypeTable;
	@NonNull private final Carrier_Service_StepDefData carrierServiceTable;
	@NonNull private final C_Project_StepDefData projectTable;
	@NonNull private final M_Picking_Job_Schedule_StepDefData pickingJobScheduleTable;
	@NonNull private final M_HU_PI_Item_Product_StepDefData huPiItemProductTable;
	@NonNull private final WorkPackageQueueUtil workPackageQueueUtil;
	@NonNull private final ShipmentScheduleRecomputeRaceHarness recomputeRaceHarness;
	@NonNull private final C_Queue_WorkPackage_StepDefData workPackageTable;

	private final TestContext testContext;

	final ObjectMapper mapper = new ObjectMapper()
			.findAndRegisterModules()
			.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
			.disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
			.enable(MapperFeature.USE_ANNOTATIONS);

	/**
	 * Match the shipment scheds and load them with their identifier into the shipmentScheduleTable.
	 */
	/**
	 * Poll for M_ShipmentSchedule records created via order completion. Waits up to N seconds.
	 * Queries by C_OrderLine_ID and optional filters, stores found schedules in M_ShipmentSchedule_StepDefData.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias to store the found schedule under<br>
	 *   <b>C_OrderLine_ID</b> — (required, identifier-ref) order line that created this schedule<br>
	 *   <b>Warehouse_ID</b> — (optional, identifier-ref) filter by warehouse<br>
	 *   <b>QtyToDeliver</b> — (optional) filter by qty to deliver<br>
	 *   <b>QtyPickList</b> — (optional) filter by qty on the pick list<br>
	 *   <b>Processed</b> — (optional) filter by processed flag<br>
	 *   <b>IsToRecompute</b> — (optional) expected recompute flag<br>
	 *   <i>A wait column must differ between the stale and the settled state; prefer the exact precondition of the next step (e.g. Processed=N for 'generate shipments').</i><br>
	 *   <b>Carrier_Product_ID</b> — (optional, identifier-ref) filter by the advised carrier product<br>
	 *   <b>Carrier_Goods_Type_ID</b> — (optional, identifier-ref) filter by carrier goods type<br>
	 *   <b>Carrier_Advising_Status</b> — (optional) filter by advising status code (e.g. CO=Completed, MAN=Manual)<br>
	 * @cucumber.depends StepDefData: C_OrderLine_StepDefData, M_ShipmentSchedule_StepDefData, M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then after not more than 60s, M_ShipmentSchedules are found:
	 *   | Identifier           | C_OrderLine_ID | IsToRecompute |
	 *   | shipmentSchedule_1   | orderLine_1    | N             |
	 * </pre>
	 */
	@Then("^after not more than (.*)s, M_ShipmentSchedules are found:$")
	public void loadShipmentSchedules(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final DataTableRows rows = DataTableRows.of(dataTable);

		loadShipmentSchedules(timeoutSec, rows);
	}

	public void loadShipmentSchedules(final int timeoutSec, final DataTableRows rows) throws InterruptedException
	{
		// create a query per table row; run the queries repeatedly until they succeed or the timeout is exceeded
		// if they succeed, put them into shipmentScheduleTable
		final ShipmentScheduleQueries shipmentScheduleQueries = createShipmentScheduleQueries(rows);

		final Supplier<Boolean> shipmentScheduleQueryExecutor = () -> {
			if (shipmentScheduleQueries.isAllDone())
			{
				return true;
			}

			shipmentScheduleTable.putAll(shipmentScheduleQueries.executeAllRemaining());
			return shipmentScheduleQueries.isAllDone();
		};

		StepDefUtil.tryAndWait(timeoutSec, 500, shipmentScheduleQueryExecutor);

		assertThat(shipmentScheduleQueries.isAllDone()).as("Not all M_ShipmentSchedules were created within the %s second timout", timeoutSec).isTrue();
	}

	@And("^the shipment schedule identified by (.*) is processed after not more than (.*) seconds$")
	public void processedShipmentScheduleByIdentifier(@NonNull final String identifier, final int timeoutSec) throws InterruptedException
	{
		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(identifier);

		final Supplier<Boolean> isShipmentScheduleProcessed = () -> {

			final I_M_ShipmentSchedule record = queryBL
					.createQueryBuilder(I_M_ShipmentSchedule.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(COLUMNNAME_M_ShipmentSchedule_ID, shipmentSchedule.getM_ShipmentSchedule_ID())
					.create()
					.firstOnlyNotNull(I_M_ShipmentSchedule.class);

			return record.isProcessed();
		};

		StepDefUtil.tryAndWait(timeoutSec, 500, isShipmentScheduleProcessed);

		assertThat(isShipmentScheduleProcessed.get())
				.as("M_ShipmentSchedules with identifier %s was not processed within the %s second timout", identifier, timeoutSec)
				.isTrue();
	}

	@Then("the shipment-schedule is closed")
	public void assertShipmentScheduleIsClosed(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			assertShipmentScheduleIsClosed(tableRow);
		}
	}

	@And("validate that there are no M_ShipmentSchedule_Recompute records after no more than {int} seconds for order {string}")
	public void validate_no_records(final int timeoutSec, final String orderIdentifier) throws InterruptedException
	{
		final OrderId orderId = orderTable.getId(orderIdentifier);
		final ImmutableList<ShipmentScheduleId> shipmentScheduleIds = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.create()
				.listIds(ShipmentScheduleId::ofRepoId);

		assertThat(shipmentScheduleIds).isNotEmpty();

		waitUntilValid(timeoutSec, shipmentScheduleIds);
	}

	private void waitUntilValid(final int timeoutSec, final ShipmentScheduleId shipmentScheduleId) throws InterruptedException
	{
		waitUntilValid(timeoutSec, ImmutableSet.of(shipmentScheduleId));
	}

	private void waitUntilValid(final int timeoutSec, final Collection<ShipmentScheduleId> shipmentScheduleIds) throws InterruptedException
	{
		if (shipmentScheduleIds.isEmpty()) {return;}

		final Supplier<Boolean> noRecords = () -> queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addInArrayFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleIds)
				.create()
				.noneMatch();

		StepDefUtil.tryAndWait(timeoutSec, 500, noRecords);

		assertThat(noRecords.get())
				.as("There are still records in M_ShipmentSchedules_Recompute after %s second timeout -- " + shipmentScheduleIds, timeoutSec)
				.isTrue();
	}

	/**
	 * Regression coverage: seeds one orphaned, untagged {@code M_ShipmentSchedule_Recompute} marker. A
	 * minimal {@code M_ShipmentSchedule} row is inserted, an untagged marker is inserted for it, then the
	 * schedule row itself is deleted directly -- leaving the marker behind with no matching schedule. This is
	 * possible only because {@code M_ShipmentSchedule_Recompute} carries NO FK to {@code M_ShipmentSchedule}
	 * (verified against the live local DB); its only FK is to {@code C_Async_Batch}.
	 * <p>
	 * Why raw SQL, not the DAO layer: every DAO insertion path for this marker (e.g.
	 * {@code IShipmentScheduleInvalidateRepository#invalidateShipmentSchedules}) INSERTs
	 * {@code FROM M_ShipmentSchedule WHERE M_ShipmentSchedule_ID IN (...)}, so it can never produce a marker
	 * whose schedule does not exist -- the DAO layer is designed to prevent exactly the state this step needs.
	 * Raw SQL is the only way to create it; this mirrors {@link #seedShipmentSchedulesWithUntaggedRecomputeMarker}'s
	 * own raw INSERT, plus one raw DELETE to orphan it.
	 * <p>
	 * The seeded id is remembered under {@code identifier} for {@link #assertOrphanedRecomputeMarkerReaped}, and
	 * tracked in {@link #seededRecomputeScheduleIds} so the existing {@link #deleteSeededRecomputeSchedules()}
	 * cleanup also removes it if it survives the scenario (a harmless no-op once the fix has reaped it).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>identifier</b> — (required) alias to remember the orphaned schedule's id under, for the later
	 *     "no untagged marker remains" assertion<br>
	 * @cucumber.example
	 * <pre>
	 * Given an orphaned untagged M_ShipmentSchedule_Recompute marker exists for "orphanSchedule"
	 * </pre>
	 */
	@Given("an orphaned untagged M_ShipmentSchedule_Recompute marker exists for {string}")
	public void seedOrphanedUntaggedRecomputeMarker(@NonNull final String identifier)
	{
		final int shipmentScheduleTableId = InterfaceWrapperHelper.getTableId(I_M_ShipmentSchedule.class);
		final int orphanScheduleId = DB.getNextID(StepDefConstants.CLIENT_ID.getRepoId(), I_M_ShipmentSchedule.Table_Name);
		final int fillerProductId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT M_Product_ID FROM M_Product ORDER BY M_Product_ID LIMIT 1");

		// Minimal M_ShipmentSchedule row -- same filler pattern as seedShipmentSchedulesWithUntaggedRecomputeMarker.
		DB.executeUpdateAndThrowExceptionOnFail(
				"INSERT INTO M_ShipmentSchedule ("
						+ " M_ShipmentSchedule_ID, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy,"
						+ " M_Product_ID, M_Warehouse_ID, C_BPartner_ID, C_BPartner_Location_ID, Bill_BPartner_ID,"
						+ " DeliveryRule, DeliveryViaRule, BPartnerAddress, AD_Table_ID, Record_ID)"
						+ " VALUES (?, ?, ?, now(), ?, now(), ?, ?, ?, ?, ?, ?, 'F', 'D', '.', ?, ?)",
				new Object[] {
						orphanScheduleId,
						StepDefConstants.CLIENT_ID.getRepoId(),
						StepDefConstants.ORG_ID.getRepoId(),
						UserId.METASFRESH.getRepoId(),
						UserId.METASFRESH.getRepoId(),
						fillerProductId,
						StepDefConstants.WAREHOUSE_ID.getRepoId(),
						StepDefConstants.METASFRESH_AG_BPARTNER_ID.getRepoId(),
						StepDefConstants.METASFRESH_AG_BPARTNER_LOCATION_ID.getRepoId(),
						StepDefConstants.METASFRESH_AG_BPARTNER_ID.getRepoId(),
						shipmentScheduleTableId,
						orphanScheduleId },
				ITrx.TRXNAME_ThreadInherited);

		// One untagged marker for it (keyless queue table -- see seedShipmentSchedulesWithUntaggedRecomputeMarker).
		DB.executeUpdateAndThrowExceptionOnFail(
				"INSERT INTO M_ShipmentSchedule_Recompute (M_ShipmentSchedule_ID) VALUES (?)",
				new Object[] { orphanScheduleId },
				ITrx.TRXNAME_ThreadInherited);

		// Orphan it: delete the schedule row, leaving the marker with no matching M_ShipmentSchedule. No FK
		// exists between the two tables, so this delete succeeds and the marker survives untouched.
		DB.executeUpdateAndThrowExceptionOnFail(
				"DELETE FROM M_ShipmentSchedule WHERE M_ShipmentSchedule_ID = ?",
				new Object[] { orphanScheduleId },
				ITrx.TRXNAME_ThreadInherited);

		orphanedRecomputeMarkerScheduleIdsByIdentifier.put(identifier, orphanScheduleId);

		// Track it so the existing @After cleanup (deleteSeededRecomputeSchedules) removes the leftover marker
		// too -- the M_ShipmentSchedule delete there is a harmless no-op (the row is already gone).
		seededRecomputeScheduleIds.add(orphanScheduleId);
	}

	/**
	 * Regression coverage: enqueues one bounded shipment-schedule recompute pass via the real
	 * production entry point, {@link UpdateInvalidShipmentSchedulesWorkpackageProcessor#schedule()} (the same
	 * static method every real invalidation calls internally). The pass is bounded exactly as in production by
	 * the {@code UpdateInvalidShipmentSchedulesWorkpackageProcessor.MaxToProcess} sysconfig (default 500 -- a
	 * real, non-zero limit; nothing in this test module overrides it to unbounded), so
	 * {@code maxToProcess.isLimited()} is {@code true} and the livelock branch in
	 * {@code ShipmentScheduleUpdater#updateShipmentSchedules} is reachable.
	 * <p>
	 * Two consequences of driving the REAL pipeline (this is the only step in this feature that does):
	 * the Background's fixture schedules are handler-less (self-referential {@code AD_Table_ID}, no registered
	 * {@code ShipmentScheduleHandler}), so {@code ShipmentSchedulePA#createOlAndScheds} skips them via its
	 * defensive report-and-skip path rather than running per-schedule business logic against minimal rows --
	 * which keeps this pass fast, but also means each run logs one {@code AD_Issue} per skipped fixture
	 * schedule. Those {@code AD_Issue} rows are an EXPECTED side effect, not a failure. And if that skip path
	 * were ever removed, this scenario would start failing for a reason unrelated to the orphan it guards --
	 * look there first before suspecting the reaper or the probe.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When a shipment-schedule recompute pass is enqueued
	 * </pre>
	 */
	@When("a shipment-schedule recompute pass is enqueued")
	public void enqueueBoundedRecomputePass()
	{
		UpdateInvalidShipmentSchedulesWorkpackageProcessor.schedule();
	}

	/**
	 * Stops the async queue processors that run the shipment schedule recompute pass, so that the scenario runs the pass itself
	 * (see {@link ShipmentScheduleRecomputeRaceHarness}).
	 * In production these processors are always on; the pause makes a race with the pass deterministic.
	 * <p>
	 * The paused processors also run the creation of missing shipment schedules and the generation of shipments, so resume them
	 * before any shipment step. They are resumed after the scenario in any case.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Given the shipment schedule recompute queues are paused
	 * </pre>
	 */
	@Given("the shipment schedule recompute queues are paused")
	public void pauseRecomputeQueues() throws InterruptedException
	{
		recomputeRaceHarness.pauseRecomputeQueueProcessors();
	}

	/**
	 * Starts the async queue processors stopped by {@code the shipment schedule recompute queues are paused} again; their queued workpackages are then processed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the shipment schedule recompute queues are resumed
	 * </pre>
	 */
	@And("the shipment schedule recompute queues are resumed")
	public void resumeRecomputeQueues()
	{
		recomputeRaceHarness.resumeRecomputeQueueProcessors();
	}

	@After
	public void resumeRecomputeQueuesAfterScenario()
	{
		recomputeRaceHarness.resumeRecomputeQueueProcessors();
	}

	/**
	 * Creates the missing shipment schedules in the step thread.
	 * In production the async {@code CreateMissingShipmentSchedules} workpackage does this after e.g. a sales order's completion;
	 * while the recompute queues are paused, that workpackage waits, so the scenario runs it itself.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the pending shipment schedule creation is processed
	 * </pre>
	 */
	@When("the pending shipment schedule creation is processed")
	public void processPendingShipmentScheduleCreation()
	{
		recomputeRaceHarness.processPendingShipmentScheduleCreation();
	}

	/**
	 * Runs one shipment schedule recompute pass in the step thread and asserts that it succeeds.
	 * In production the async {@code UpdateInvalidShipmentSchedules} workpackage runs it; while the recompute queues are paused,
	 * the scenario decides when it runs, which makes a race with it deterministic. Requires the paused queues.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the pending shipment schedule recompute pass runs
	 * </pre>
	 */
	@When("the pending shipment schedule recompute pass runs")
	public void runPendingRecomputePass()
	{
		final RuntimeException failure = recomputeRaceHarness.runPendingRecomputePass();
		if (failure != null)
		{
			throw failure;
		}
	}

	/**
	 * Arms a one-shot failure of the next recompute pass: the batch's transaction fails when it commits, after the pass computed and cleaned up.
	 * The armed failure is disarmed after the scenario in any case.
	 * <p>
	 * Stands in for a commit-time failure of the recompute batch's transaction (lost connection, serialization failure) of
	 * {@code UpdateInvalidShipmentSchedulesWorkpackageProcessor#processWorkPackage}.
	 * The failure is injected by a hook registered at {@code IShipmentScheduleUpdater#registerCandidateProcessor} (documented exemption): a real commit failure cannot be provoked deterministically.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the next shipment schedule recompute pass fails when its transaction commits
	 * </pre>
	 */
	@And("the next shipment schedule recompute pass fails when its transaction commits")
	public void armRecomputePassCommitFailure()
	{
		recomputeRaceHarness.armNextPassFailure(ShipmentScheduleRecomputeRaceHarness.PassFailureMode.COMMIT);
	}

	/**
	 * Arms a one-shot failure of the next recompute pass while it recomputes (before it cleans up its markers).
	 * The armed failure is disarmed after the scenario in any case.
	 * <p>
	 * Stands in for any exception of a handler or candidate processor while {@code ShipmentScheduleUpdater#updateSchedules} runs.
	 * The failure is injected by a hook registered at {@code IShipmentScheduleUpdater#registerCandidateProcessor} (documented exemption).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the next shipment schedule recompute pass fails while recomputing
	 * </pre>
	 */
	@And("the next shipment schedule recompute pass fails while recomputing")
	public void armRecomputePassComputeFailure()
	{
		recomputeRaceHarness.armNextPassFailure(ShipmentScheduleRecomputeRaceHarness.PassFailureMode.RECOMPUTE);
	}

	@After
	public void disarmRecomputePassFailureAfterScenario()
	{
		recomputeRaceHarness.disarmPassFailure();
	}

	/**
	 * Runs one recompute pass in the step thread and asserts that it FAILS (use after arming a failure). Requires the paused queues.
	 * In production the async {@code UpdateInvalidShipmentSchedules} workpackage runs the pass; its failure is caught by the queue processor.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the pending shipment schedule recompute pass runs and fails
	 * </pre>
	 */
	@When("the pending shipment schedule recompute pass runs and fails")
	public void runPendingRecomputePassExpectingFailure()
	{
		assertThat(recomputeRaceHarness.runPendingRecomputePass())
				.as("Failure of the recompute pass; was a failure armed?")
				.isNotNull();
	}

	/**
	 * Runs the shipment schedule updater inside a caller's transaction that catches the updater's failure and commits normally; asserts that the updater failed.
	 * Requires the paused queues and an armed failure (while recomputing).
	 * <p>
	 * Stands in for the process {@code M_ShipmentSchedule_Update} (:28), which runs the updater inside the process's transaction, and for any caller that catches the failure and goes on.
	 * The real {@code IShipmentScheduleUpdater#updateShipmentSchedules} runs, with a fresh selection.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the pending shipment schedule recompute pass runs inside a caller's transaction that catches the failure and commits
	 * </pre>
	 */
	@When("the pending shipment schedule recompute pass runs inside a caller's transaction that catches the failure and commits")
	public void runPendingRecomputePassInCallersTransaction()
	{
		assertThat(recomputeRaceHarness.runUpdaterInCallersTransactionThatCatchesFailure())
				.as("Failure the caller caught; was a failure armed?")
				.isNotNull();
	}

	/**
	 * Asserts how many untagged ({@code AD_PInstance_ID IS NULL}) {@code M_ShipmentSchedule_Recompute} markers the given shipment schedule has,
	 * i.e. whether it waits for the next recompute pass.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then 1 untagged M_ShipmentSchedule_Recompute marker exists for ss_1
	 * </pre>
	 */
	@Then("^(\\d+) untagged M_ShipmentSchedule_Recompute markers? exists? for (.*)$")
	public void assertUntaggedRecomputeMarkerCount(final int expectedCount, @NonNull final String shipmentScheduleIdentifier)
	{
		assertThat(countUntaggedRecomputeMarkers(shipmentScheduleIdentifier))
				.as("Untagged M_ShipmentSchedule_Recompute markers of shipment schedule %s", shipmentScheduleIdentifier)
				.isEqualTo(expectedCount);
	}

	/**
	 * Same as {@code N untagged M_ShipmentSchedule_Recompute marker(s) exist(s) for ...}, but polls until the count matches or the timeout is exceeded.
	 * Use it where the flag is written asynchronously (a segment change notified outside any transaction is flagged by a task executor thread).
	 * While the recompute queues are paused, the marker stays once written, so polling cannot miss it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then after not more than 30s, 1 untagged M_ShipmentSchedule_Recompute marker exists for ss_1
	 * </pre>
	 */
	@Then("^after not more than (\\d+)s, (\\d+) untagged M_ShipmentSchedule_Recompute markers? exists? for (.*)$")
	public void assertUntaggedRecomputeMarkerCountWithin(final int timeoutSec, final int expectedCount, @NonNull final String shipmentScheduleIdentifier) throws InterruptedException
	{
		try
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> countUntaggedRecomputeMarkers(shipmentScheduleIdentifier) == expectedCount);
		}
		catch (final AssertionError e)
		{
			// timed out (tryAndWait fails with an AssertionError): the one-shot assertion reports the actual count
			assertUntaggedRecomputeMarkerCount(expectedCount, shipmentScheduleIdentifier);
			throw e;
		}
	}

	private int countUntaggedRecomputeMarkers(@NonNull final String shipmentScheduleIdentifier)
	{
		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);

		return queryBL.createQueryBuilderOutOfTrx(I_M_ShipmentSchedule_Recompute.class)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_M_ShipmentSchedule_ID, shipmentSchedule.getM_ShipmentSchedule_ID())
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_AD_PInstance_ID, null)
				.create()
				.count();
	}

	/**
	 * Notifies a storage segment change (product and warehouse, any business partner) from an after-commit handler, in a transaction of its own that is
	 * then committed. Requires that no thread transaction exists yet.
	 * <p>
	 * Stands in for any code that notifies segment changes from an after-commit handler (the shape of the reservation interceptor):
	 * {@code trxManager.accumulateAndProcessAfterCommit(..., IShipmentScheduleInvalidateBL::notifySegmentsChanged)}.
	 * The BL is called directly (documented exemption): no registered production caller reaches this shape today.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params
	 *   <b>productIdentifier</b> -- the product's identifier in M_Product_StepDefData<br>
	 *   <b>warehouseIdentifier</b> -- the warehouse's identifier in M_Warehouse_StepDefData<br>
	 * @cucumber.depends StepDefData: M_Product_StepDefData, M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When a storage segment change for product "product_1" and warehouse "warehouse_1" is notified after its transaction committed
	 * </pre>
	 */
	@When("a storage segment change for product {string} and warehouse {string} is notified after its transaction committed")
	public void notifySegmentChangeAfterCommit(@NonNull final String productIdentifier, @NonNull final String warehouseIdentifier)
	{
		final IShipmentScheduleSegment segment = ShipmentScheduleSegments.builder()
				.productId(ProductId.ofRepoId(productTable.get(productIdentifier).getM_Product_ID()))
				.warehouseId(WarehouseId.ofRepoId(warehouseTable.get(warehouseIdentifier).getM_Warehouse_ID()))
				.anyBPartnerId()
				.build();

		trxManager.assertThreadInheritedTrxNotExists();
		trxManager.runInThreadInheritedTrx(() -> trxManager.accumulateAndProcessAfterCommit(
				"M_ShipmentSchedule_StepDef.notifySegmentChangeAfterCommit",
				ImmutableList.of(segment),
				shipmentScheduleInvalidateBL::notifySegmentsChanged));
	}

	/**
	 * Flags all shipment schedules of the product for recompute in a transaction that stays open (uncommitted) while the recompute pass runs;
	 * the transaction is committed after the pass. Fails if the recompute queues are not paused. While the transaction is open, asserts that its flag
	 * is not visible outside, i.e. that the untagged marker of the observed shipment schedule is still the one flagged before.
	 * <p>
	 * Stands in for {@code InOutCandidateValidator.productChange} (:143, fired on an M_Product IsDiverse/ProductType change), which calls
	 * {@code IShipmentScheduleInvalidateBL.flagForRecompute(ProductId)}; the flag commits with the changing M_Product's transaction.
	 * The BL is called directly (documented exemption): the product change itself cannot be held open at a deterministic point, and the race is only
	 * reproducible when the commit happens after the pass.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params
	 *   <b>productIdentifier</b> -- the product's identifier in M_Product_StepDefData<br>
	 *   <b>observedScheduleIdentifier</b> -- the shipment schedule whose untagged marker count (expected: 1) is asserted while the transaction is open<br>
	 * @cucumber.depends StepDefData: M_Product_StepDefData, M_ShipmentSchedule_StepDefData<br>
	 *   Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * When the shipment schedules of product "product_1" are flagged for recompute in a transaction committed only after the pending recompute ran, observed on "ss_1"
	 * </pre>
	 */
	@When("the shipment schedules of product {string} are flagged for recompute in a transaction committed only after the pending recompute ran, observed on {string}")
	public void flagShipmentSchedulesOfProductCommittedAfterRecompute(@NonNull final String productIdentifier, @NonNull final String observedScheduleIdentifier) throws InterruptedException
	{
		final ProductId productId = ProductId.ofRepoId(productTable.get(productIdentifier).getM_Product_ID());

		recomputeRaceHarness.runInTransactionCommittedAfterRecompute(
				() -> {
					shipmentScheduleInvalidateBL.flagForRecompute(productId);
					return null;
				},
				() -> assertUntaggedRecomputeMarkerCount(1, observedScheduleIdentifier));
	}

	/**
	 * Flags all shipment schedules with the header aggregation key of the given shipment schedule's current key for recompute, in a transaction that stays
	 * open (uncommitted) while the recompute pass runs; the transaction is committed after the pass. Fails if the recompute queues are not paused.
	 * While the transaction is open, asserts that its flag is not visible outside, i.e. that the untagged marker of the observed shipment schedule is still the one flagged before.
	 * <p>
	 * Stands in for {@code de.metas.inoutcandidate.modelvalidator.M_ShipmentSchedule#invalidateSchedulesWithOldAndNewHeaderAggregationKey}
	 * (swat.base, call at :276), which calls {@code IShipmentScheduleInvalidateBL.flagHeaderAggregationKeysForRecompute(Set<String>)};
	 * the flag commits with the changing shipment schedule's transaction.
	 * The BL is called directly (documented exemption): the race is only reproducible when the commit happens after the recompute pass.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params
	 *   <b>shipmentScheduleIdentifier</b> -- the identifier in M_ShipmentSchedule_StepDefData whose header aggregation key is flagged<br>
	 *   <b>observedScheduleIdentifier</b> -- the shipment schedule whose untagged marker count (expected: 1) is asserted while the transaction is open<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData<br>
	 *   Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * When the shipment schedules with the header aggregation key of "ss_1" are flagged for recompute in a transaction committed only after the pending recompute ran, observed on "ss_1"
	 * </pre>
	 */
	@When("the shipment schedules with the header aggregation key of {string} are flagged for recompute in a transaction committed only after the pending recompute ran, observed on {string}")
	public void flagShipmentSchedulesOfHeaderAggregationKeyCommittedAfterRecompute(@NonNull final String shipmentScheduleIdentifier, @NonNull final String observedScheduleIdentifier) throws InterruptedException
	{
		final String headerAggregationKey = InterfaceWrapperHelper.load(
						shipmentScheduleTable.get(shipmentScheduleIdentifier).getM_ShipmentSchedule_ID(),
						I_M_ShipmentSchedule.class)
				.getHeaderAggregationKey();
		assertThat(headerAggregationKey).as("HeaderAggregationKey of shipment schedule %s", shipmentScheduleIdentifier).isNotNull();

		recomputeRaceHarness.runInTransactionCommittedAfterRecompute(
				() -> {
					shipmentScheduleInvalidateBL.flagHeaderAggregationKeysForRecompute(ImmutableSet.of(headerAggregationKey));
					return null;
				},
				() -> assertUntaggedRecomputeMarkerCount(1, observedScheduleIdentifier));
	}

	/**
	 * Flags the shipment schedule for recompute the given number of times in ONE transaction; every second call is made inside a nested
	 * {@code trxManager.runInThreadInheritedTrx} block (i.e. in a savepoint), the others directly.
	 * <p>
	 * Stands in for repeated changes of one document within one transaction, each of which calls
	 * {@code IShipmentScheduleInvalidateBL.flagForRecompute(ShipmentScheduleId)} (also from nested transaction blocks).
	 * The BL is called directly (documented exemption): the step asserts the invariant on the number of markers, not the trigger.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params
	 *   <b>shipmentScheduleIdentifier</b> -- the identifier in M_ShipmentSchedule_StepDefData<br>
	 *   <b>times</b> -- how often the flag is set within the one transaction<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When the shipment schedule "ss_1" is flagged for recompute 5 times in one transaction, also from nested calls
	 * </pre>
	 */
	@When("the shipment schedule {string} is flagged for recompute {int} times in one transaction, also from nested calls")
	public void flagShipmentScheduleRepeatedlyInOneTransaction(@NonNull final String shipmentScheduleIdentifier, final int times)
	{
		final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(shipmentScheduleTable.get(shipmentScheduleIdentifier).getM_ShipmentSchedule_ID());

		trxManager.runInThreadInheritedTrx(() -> {
			for (int i = 0; i < times; i++)
			{
				if (i % 2 == 0)
				{
					shipmentScheduleInvalidateBL.flagForRecompute(shipmentScheduleId);
				}
				else
				{
					trxManager.runInThreadInheritedTrx(() -> shipmentScheduleInvalidateBL.flagForRecompute(shipmentScheduleId));
				}
			}
		});
	}

	/**
	 * Regression assertion: waits until no untagged ({@code AD_PInstance_ID IS NULL})
	 * {@code M_ShipmentSchedule_Recompute} marker remains for the schedule id seeded under {@code identifier}
	 * by {@link #seedOrphanedUntaggedRecomputeMarker} -- i.e. the orphan was reaped rather than left to
	 * accumulate forever in the queue table. Polls instead of checking once: the marker is removed
	 * asynchronously by the enqueued recompute pass (see the module's async-wait rule).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>identifier</b> — (required) the alias {@link #seedOrphanedUntaggedRecomputeMarker} stored the orphaned schedule's id under<br>
	 * @cucumber.example
	 * <pre>
	 * Then no untagged M_ShipmentSchedule_Recompute marker remains for "orphanSchedule"
	 * </pre>
	 */
	@Then("no untagged M_ShipmentSchedule_Recompute marker remains for {string}")
	public void assertOrphanedRecomputeMarkerReaped(@NonNull final String identifier) throws InterruptedException
	{
		final int orphanScheduleId = getOrphanedRecomputeMarkerScheduleId(identifier);

		final Supplier<Boolean> markerReaped = () -> queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_M_ShipmentSchedule_ID, orphanScheduleId)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_AD_PInstance_ID, null)
				.create()
				.noneMatch();

		StepDefUtil.tryAndWait(RECOMPUTE_QUEUE_DRAIN_TIMEOUT_SEC, RECOMPUTE_QUEUE_DRAIN_POLL_MS, markerReaped);

		assertThat(markerReaped.get())
				.as("Untagged M_ShipmentSchedule_Recompute marker for orphaned schedule %s (identifier %s) -- expected it to be reaped", orphanScheduleId, identifier)
				.isTrue();
	}

	/**
	 * Regression assertion: the strongest available livelock signal -- waits until no
	 * {@link #RECOMPUTE_QUEUE_PROCESSOR_SHORT_NAMES} workpackage remains pending, i.e. the shipment-schedule
	 * recompute queue actually drains to zero within the module's standard wait budget. Before the fix, a
	 * bounded pass that could never make progress on an untaggable (orphaned) marker kept reporting
	 * {@code limitReached=true} and re-enqueueing a follow-up workpackage forever, so this wait would time out
	 * instead of observing the queue reach zero. Delegates to {@link #waitForRecomputeWorkQueueToDrain()} -- the
	 * same signal and wait budget the Background's isolation cleanup already relies on.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the shipment-schedule recompute work queue drains to zero pending workpackages
	 * </pre>
	 */
	@And("the shipment-schedule recompute work queue drains to zero pending workpackages")
	public void assertRecomputeWorkQueueDrains() throws InterruptedException
	{
		waitForRecomputeWorkQueueToDrain();
	}

	private int getOrphanedRecomputeMarkerScheduleId(@NonNull final String identifier)
	{
		final Integer orphanScheduleId = orphanedRecomputeMarkerScheduleIdsByIdentifier.get(identifier);
		assertThat(orphanScheduleId)
				.as("No orphaned M_ShipmentSchedule_Recompute marker was seeded for identifier %s -- call the seeding step first", identifier)
				.isNotNull();
		return orphanScheduleId;
	}

	/**
	 * Isolation cleanup: deletes any leftover untagged {@code M_ShipmentSchedule_Recompute} markers
	 * ({@code AD_PInstance_ID IS NULL}), waits until the shipment-schedule work queue is drained, then deletes
	 * once more. Belongs at the start of the Background.
	 * <p>
	 * Deleting first keeps the wait independent of the untagged backlog this step removes anyway; the trailing
	 * delete catches markers a pass completing during the drain created. The wait closes a real race: a recompute
	 * pass enqueued by an earlier scenario claims markers through the same DB function this feature asserts on,
	 * and that claiming SQL is unconditionally global. Both processors are checked in ONE predicate so they are
	 * zero at the same poll: a create-missing run enqueues a recompute pass, so checking them one after the other
	 * could pass on a queue that is not quiet.
	 * <p>
	 * Do NOT widen {@link WorkPackageQueueUtil#countPendingWorkPackages(String)} to not-ready workpackages: one
	 * bound to a rolled-back transaction never becomes ready, so waiting on it would turn this intermittent flake
	 * into a deterministic timeout.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Given all untagged M_ShipmentSchedule_Recompute markers are deleted
	 * </pre>
	 */
	@And("all untagged M_ShipmentSchedule_Recompute markers are deleted")
	public void deleteAllUntaggedRecomputeMarkers() throws InterruptedException
	{
		deleteUntaggedRecomputeMarkers();

		waitForRecomputeWorkQueueToDrain();

		deleteUntaggedRecomputeMarkers();
	}

	private void deleteUntaggedRecomputeMarkers()
	{
		// deleteDirectly (bulk filter-based DELETE), NOT delete(): M_ShipmentSchedule_Recompute is a keyless
		// queue table (no single-column PK), so the PO-by-PO delete() builds an empty WHERE and fails with a
		// SQL syntax error. deleteDirectly() issues one DELETE FROM ... WHERE AD_PInstance_ID IS NULL.
		queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_AD_PInstance_ID, null)
				.create()
				.deleteDirectly();
	}

	/**
	 * Waits until no {@link #RECOMPUTE_QUEUE_PROCESSOR_SHORT_NAMES} workpackage is pending any more; see
	 * {@link #deleteAllUntaggedRecomputeMarkers()} for the race this closes.
	 */
	private void waitForRecomputeWorkQueueToDrain() throws InterruptedException
	{
		StepDefUtil.tryAndWait(
				RECOMPUTE_QUEUE_DRAIN_TIMEOUT_SEC,
				RECOMPUTE_QUEUE_DRAIN_POLL_MS,
				() -> countPendingRecomputeWorkPackages() == 0,
				this::logPendingRecomputeWorkPackages);
	}

	private int countPendingRecomputeWorkPackages()
	{
		return RECOMPUTE_QUEUE_PROCESSOR_SHORT_NAMES.stream()
				.mapToInt(workPackageQueueUtil::countPendingWorkPackages)
				.sum();
	}

	private void logPendingRecomputeWorkPackages()
	{
		final StringBuilder message = new StringBuilder();
		RECOMPUTE_QUEUE_PROCESSOR_SHORT_NAMES.forEach(processorShortName -> message
				.append(processorShortName).append(" : ").append(workPackageQueueUtil.countPendingWorkPackages(processorShortName))
				.append(" pending C_Queue_WorkPackage(s)").append("\n"));

		logger.error("*** Error while waiting for the shipment-schedule work queue to drain, see current context: \n" + message);
	}

	/**
	 * Remove the schedules seeded by {@link #seedShipmentSchedulesWithUntaggedRecomputeMarker} (and their
	 * recompute markers, any tag state) after each scenario. Those rows have a self-referential AD_Table_ID
	 * with no registered handler; if they survive into a later scenario in the same JVM/DB, the always-on
	 * UpdateInvalidShipmentSchedulesWorkpackageProcessor sweeps them and aborts the whole recompute batch, so
	 * unrelated features' schedules never get recomputed. No-op when nothing was seeded.
	 */
	@After
	public void deleteSeededRecomputeSchedules()
	{
		if (seededRecomputeScheduleIds.isEmpty())
		{
			return;
		}

		// markers first (they reference M_ShipmentSchedule), then the schedule rows; deleteDirectly issues a
		// single bulk DELETE (M_ShipmentSchedule_Recompute is a keyless queue table -- see the sibling method).
		queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addInArrayFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_M_ShipmentSchedule_ID, seededRecomputeScheduleIds)
				.create()
				.deleteDirectly();
		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, seededRecomputeScheduleIds)
				.create()
				.deleteDirectly();

		seededRecomputeScheduleIds.clear();
	}

	/**
	 * Seeds the whole-product recompute-batching fixture DIRECTLY: each DataTable row inserts one minimal
	 * {@code M_ShipmentSchedule} for the given product plus exactly one UNTAGGED
	 * {@code M_ShipmentSchedule_Recompute} marker ({@code AD_PInstance_ID IS NULL}), and stores the schedule
	 * under its identifier so the tagging assertions can reference it.
	 * <p>
	 * <b>Why a direct seed and not the real order&rarr;complete&rarr;CreateMissingShipmentSchedules&rarr;invalidate
	 * pipeline:</b> {@code IShipmentScheduleInvalidateRepository#invalidateShipmentSchedules} inserts the markers
	 * and then auto-enqueues the {@code UpdateInvalidShipmentSchedulesWorkpackageProcessor} (which is NOT gated by
	 * {@code SKIP_WP_PROCESSOR_FOR_AUTOMATION}). That processor tag-claims and drains markers CONCURRENTLY with the
	 * assertions, so any scenario that counts untagged markers after driving the real pipeline is inherently racy
	 * (the earlier version of this feature flaked "expected 6 but was 4"). The DB function under test
	 * ({@code M_ShipmentSchedule_TagToRecompute}) operates purely on the marker rows and their schedules'
	 * {@code M_Product_ID}, so seeding that exact state directly is the deterministic, faithful way to exercise the
	 * whole-product batching -- mirroring the removed {@code ShipmentScheduleTagToRecomputeDbFunctionTest} JUnit that
	 * set the markers up directly and proved the function. Creating a NEW schedule does not itself enqueue a recompute
	 * (the invalidating {@code M_ShipmentSchedule} interceptors are all {@code TYPE_AFTER_CHANGE}, not on new), and
	 * this step deliberately never enqueues one.
	 * <p>
	 * The raw INSERT (rather than the model layer) is intentional and scoped to this DB-function fixture: it fabricates
	 * the minimal row without firing any before-save {@code M_ShipmentSchedule} interceptor, and keeps the keyless
	 * {@code M_ShipmentSchedule_Recompute} insert (the table has no single-column PK) trivial. FK / NOT-NULL filler
	 * columns that the function ignores use standard seed records from {@link StepDefConstants}; {@code AD_Table_ID} +
	 * {@code Record_ID} are self-referential (the schedule's own table id + id) to satisfy the unique constraint.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias to store the seeded schedule under<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) the schedule's product; batching orders products ascending by M_Product_ID<br>
	 * @cucumber.depends StepDefData: M_Product_StepDefData, M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the following M_ShipmentSchedules are seeded, each with one untagged recompute marker:
	 *   | Identifier | M_Product_ID |
	 *   | schedA1    | productA     |
	 * </pre>
	 */
	@And("the following M_ShipmentSchedules are seeded, each with one untagged recompute marker:")
	public void seedShipmentSchedulesWithUntaggedRecomputeMarker(@NonNull final DataTable dataTable)
	{
		final int shipmentScheduleTableId = InterfaceWrapperHelper.getTableId(I_M_ShipmentSchedule.class);

		DataTableRows.of(dataTable).forEach(row -> {
			final int productId = row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID)
					.lookupNotNullIn(productTable)
					.getM_Product_ID();

			final int shipmentScheduleId = DB.getNextID(StepDefConstants.CLIENT_ID.getRepoId(), I_M_ShipmentSchedule.Table_Name);

			// Minimal schedule row: only the columns the tag DB function reads (M_ShipmentSchedule_ID, M_Product_ID)
			// carry meaning; the rest are NOT-NULL/FK fillers pointed at standard seed records. Raw INSERT bypasses
			// the before-save interceptors and never enqueues a recompute (see method javadoc).
			DB.executeUpdateAndThrowExceptionOnFail(
					"INSERT INTO M_ShipmentSchedule ("
							+ " M_ShipmentSchedule_ID, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy,"
							+ " M_Product_ID, M_Warehouse_ID, C_BPartner_ID, C_BPartner_Location_ID, Bill_BPartner_ID,"
							+ " DeliveryRule, DeliveryViaRule, BPartnerAddress, AD_Table_ID, Record_ID)"
							+ " VALUES (?, ?, ?, now(), ?, now(), ?, ?, ?, ?, ?, ?, 'F', 'D', '.', ?, ?)",
					new Object[] {
							shipmentScheduleId,
							StepDefConstants.CLIENT_ID.getRepoId(),
							StepDefConstants.ORG_ID.getRepoId(),
							UserId.METASFRESH.getRepoId(),
							UserId.METASFRESH.getRepoId(),
							productId,
							StepDefConstants.WAREHOUSE_ID.getRepoId(),
							StepDefConstants.METASFRESH_AG_BPARTNER_ID.getRepoId(),
							StepDefConstants.METASFRESH_AG_BPARTNER_LOCATION_ID.getRepoId(),
							StepDefConstants.METASFRESH_AG_BPARTNER_ID.getRepoId(),
							shipmentScheduleTableId,
							shipmentScheduleId },
					ITrx.TRXNAME_ThreadInherited);

			// Keyless queue table: one untagged marker (AD_PInstance_ID stays NULL) for this schedule.
			DB.executeUpdateAndThrowExceptionOnFail(
					"INSERT INTO M_ShipmentSchedule_Recompute (M_ShipmentSchedule_ID) VALUES (?)",
					new Object[] { shipmentScheduleId },
					ITrx.TRXNAME_ThreadInherited);

			final I_M_ShipmentSchedule schedule = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
					.addEqualsFilter(COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId)
					.create()
					.firstOnlyNotNull(I_M_ShipmentSchedule.class);

			shipmentScheduleTable.put(row.getAsIdentifier(), schedule);
			seededRecomputeScheduleIds.add(shipmentScheduleId);
		});
	}

	/**
	 * Runs the tagging step that begins every shipment-schedule recompute pass:
	 * {@link IShipmentScheduleInvalidateRepository#markAllToRecomputeOutOfTrx(PInstanceId, QueryLimit)}. In
	 * production the {@code UpdateInvalidShipmentSchedulesWorkpackageProcessor} (via {@code ShipmentSchedulePA#retrieveInvalid})
	 * generates a fresh selection id and calls exactly this method to claim one bounded batch of untagged
	 * {@code M_ShipmentSchedule_Recompute} markers — bounded to whole products by the DB function
	 * {@code M_ShipmentSchedule_TagToRecompute} — before recomputing them. This step invokes that same repository
	 * method directly (generating the selection id the same way, {@link IADPInstanceDAO#createSelectionId()}) and
	 * stores the selection under the given identifier, so a scenario can observe which markers the whole-product
	 * batching claimed and how many, without the subsequent recompute deleting them.
	 * <p>
	 * A batch size {@code <= 0} maps to {@link QueryLimit#NO_LIMIT} — the DB function's unbounded ({@code p_batchsize <= 0})
	 * branch that tags every untagged marker.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the invalid shipment schedules are tagged for recompute selection recomputePass and batch size 1
	 * </pre>
	 */
	@When("^the invalid shipment schedules are tagged for recompute selection (.*) and batch size (.*)$")
	public void tagInvalidShipmentSchedulesForRecompute(@NonNull final String selectionIdentifier, final int batchSize)
	{
		final PInstanceId selectionId = adPInstanceDAO.createSelectionId();
		recomputeSelectionsByIdentifier.put(selectionIdentifier, selectionId);

		shipmentScheduleInvalidateRepository.markAllToRecomputeOutOfTrx(selectionId, QueryLimit.ofInt(batchSize));
	}

	/**
	 * Verifies which {@code M_ShipmentSchedule_Recompute} markers the given recompute selection claimed: the
	 * DataTable lists the shipment schedules expected to be tagged (whole products, never split across the batch
	 * boundary), and the leading count is the total number of marker rows tagged — the value the DB function
	 * {@code M_ShipmentSchedule_TagToRecompute} returns.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) a shipment schedule expected to be tagged for the selection<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then 2 M_ShipmentSchedule_Recompute markers are tagged for recompute selection recomputePass:
	 *   | M_ShipmentSchedule_ID |
	 *   | schedProductA_1       |
	 *   | schedProductA_2       |
	 * </pre>
	 */
	@Then("^(\\d+) M_ShipmentSchedule_Recompute markers are tagged for recompute selection (.*):$")
	public void validateTaggedRecomputeMarkers(final int expectedCount, @NonNull final String selectionIdentifier, @NonNull final DataTable dataTable)
	{
		final PInstanceId selectionId = getRecomputeSelection(selectionIdentifier);

		final List<I_M_ShipmentSchedule_Recompute> taggedMarkers = queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_AD_PInstance_ID, selectionId)
				.create()
				.list(I_M_ShipmentSchedule_Recompute.class);

		assertThat(taggedMarkers)
				.as("Number of M_ShipmentSchedule_Recompute markers tagged for selection %s (the count the DB function returns)", selectionIdentifier)
				.hasSize(expectedCount);

		final Set<Integer> actualTaggedScheduleIds = taggedMarkers.stream()
				.map(I_M_ShipmentSchedule_Recompute::getM_ShipmentSchedule_ID)
				.collect(ImmutableSet.toImmutableSet());

		final Set<Integer> expectedTaggedScheduleIds = DataTableRows.of(dataTable).stream()
				.map(row -> row.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID).lookupNotNullIn(shipmentScheduleTable).getM_ShipmentSchedule_ID())
				.collect(ImmutableSet.toImmutableSet());

		assertThat(actualTaggedScheduleIds)
				.as("Distinct shipment schedules tagged for selection %s (whole products, never split)", selectionIdentifier)
				.isEqualTo(expectedTaggedScheduleIds);
	}

	/**
	 * Asserts how many {@code M_ShipmentSchedule_Recompute} markers are still untagged ({@code AD_PInstance_ID IS NULL})
	 * — i.e. the backlog a bounded batch left behind for the next recompute pass.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then 4 M_ShipmentSchedule_Recompute markers remain untagged
	 * </pre>
	 */
	@Then("^(\\d+) M_ShipmentSchedule_Recompute markers remain untagged$")
	public void validateUntaggedRecomputeMarkerCount(final int expectedCount)
	{
		final int actualCount = queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
				.addEqualsFilter(I_M_ShipmentSchedule_Recompute.COLUMNNAME_AD_PInstance_ID, null)
				.create()
				.count();

		assertThat(actualCount)
				.as("Number of untagged M_ShipmentSchedule_Recompute markers remaining")
				.isEqualTo(expectedCount);
	}

	@NonNull
	private PInstanceId getRecomputeSelection(@NonNull final String selectionIdentifier)
	{
		final PInstanceId selectionId = recomputeSelectionsByIdentifier.get(selectionIdentifier);
		assertThat(selectionId)
				.as("No recompute selection was created for identifier %s -- call the tagging step first", selectionIdentifier)
				.isNotNull();
		return selectionId;
	}

	/**
	 * Generate shipment(s) synchronously for the given shipment schedule. Waits until the schedule is valid, then generates.
	 * Stores the generated M_InOut under the M_InOut_ID identifier (if provided).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) schedule alias; comma-separated to combine multiple schedules into one shipment call<br>
	 *   <b>M_Picking_Job_Schedule_ID</b> — (optional, identifier-ref) workstation assignment to ship via; when set, the shipment is
	 *     generated for the (shipment-schedule, job-schedule) pair and the job schedule is closed out ({@code Processed=Y}),
	 *     mirroring the production close-out where shipment generation closes the workstation assignment<br>
	 *   <b>quantityTypeToUse</b> — (optional) D (delivery) or O (ordered); default: BOTH<br>
	 *   <b>isCompleteShipment</b> — (optional) true/false; default: true<br>
	 *   <b>M_InOut_ID</b> — (optional) alias to store the generated shipment; comma-separated for multiple<br>
	 *   <b>IsOnTheFlyPickToPackingInstructions</b> — (optional) true/false; default: false; when true, the on-the-fly-picked
	 *     CUs are packed into TUs per the order line's M_HU_PI_Item_Product, mirroring the real shipper-transportation flow
	 *     ({@code ShipmentService#generateShipmentOlCands} sets it true); default false keeps loose-CU generation<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_Picking_Job_Schedule_StepDefData, M_InOut_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And shipment is generated for the following shipment schedule
	 *   | M_ShipmentSchedule_ID   | M_InOut_ID | IsOnTheFlyPickToPackingInstructions |
	 *   | ss_product, ss_product2 | shipment_1 | true                                |
	 * </pre>
	 */
	@And("shipment is generated for the following shipment schedule")
	public void generateShipmentForSchedule(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_InOut.COLUMNNAME_M_InOut_ID)
				.forEach(row -> {
					try
					{
						generateShipmentForSchedule(row);
					}
					catch (final Throwable e)
					{
						logWorkPackageProgressForShipmentSchedule(row);
						throw e;
					}
				});
	}

	/**
	 * Changes fields of shipment schedules, as a user does in the shipment schedule window.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule to change<br>
	 *   <b>QtyOrdered_Override</b>, <b>QtyToDeliver_Override</b>, <b>QtyToDeliverCatch_Override</b> — (optional) quantity overrides<br>
	 *   <b>PreparationDate_Override</b>, <b>DeliveryDate_Override</b> — (optional) date overrides, as instant<br>
	 *   <b>M_Shipper_ID</b> — (optional, identifier-ref) shipper<br>
	 *   <b>M_HU_PI_Item_Product_Override_ID</b> — (optional, identifier-ref) packing instruction override<br>
	 *   <b>C_BPartner_Override_ID</b> — (optional, identifier-ref) business partner override<br>
	 *   <b>C_BP_Location_Override_ID</b> — (optional, identifier-ref) delivery address override<br>
	 *   <b>IsDeliveryStop</b> — (optional) delivery stop flag<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_Shipper_StepDefData, M_HU_PI_Item_Product_StepDefData,
	 * C_BPartner_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update shipment schedules
	 *   | M_ShipmentSchedule_ID | QtyToDeliver_Override |
	 *   | schedule_order1       | 2                     |
	 * </pre>
	 */
	@And("update shipment schedules")
	public void update_shipment_schedule(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.forEach(this::alterShipmentSchedule);
	}

	/**
	 * Validate shipment schedule quantities after async recompute. Waits for the schedule to become valid (not in recompute queue).
	 * Polls and re-reads the record, then validates quantities using SoftAssertions.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) alias from M_ShipmentSchedule_StepDefData<br>
	 *   <b>QtyOrdered</b> — (optional) expected ordered quantity<br>
	 *   <b>QtyReserved</b> — (optional) expected reserved quantity<br>
	 *   <b>QtyToDeliver</b> — (optional) expected qty to deliver<br>
	 *   <b>QtyToDeliver_Override</b> — (optional) expected override qty<br>
	 *   <b>M_HU_PI_Item_Product_Override_ID</b> — (optional, identifier-ref) expected packing instruction override<br>
	 *   <b>QtyPickList</b> — (optional) expected picked quantity<br>
	 *   <b>QtyDelivered</b> — (optional) expected delivered quantity<br>
	 *   <b>QtyOnHand</b> — (optional) expected on-hand quantity<br>
	 *   <b>Processed</b> — (optional) true/false<br>
	 *   <b>IsClosed</b> — (optional) true/false<br>
	 *   <b>IsScheduledForPicking</b> — (optional) true/false; also gates the readiness poll, so the step waits
	 *     for the async picking-job-schedule reconcile to write this value before asserting<br>
	 *   <b>QtyScheduledForPicking</b> — (optional) expected qty scheduled for picking; also gates the readiness
	 *     poll (see IsScheduledForPicking)<br>
	 *   <b>PreparationDate</b> — (optional) expected per-line base preparation date, as a plain calendar date
	 *     (e.g. {@code 2022-08-10}) compared in the order's time zone<br>
	 *   <b>DeliveryDate</b> — (optional) expected per-line delivery date (the line's promised delivery date),
	 *     as a plain calendar date compared in the order's time zone<br>
	 *   <b>Carrier_Advising_Status</b> — (optional) expected carrier advising status; polled for, like QtyToDeliver<br>
	 *   <b>PriorityRule</b> — (optional) expected priority rule code (1=Urgent, 3=High, 5=Medium, 7=Low, 9=Minor)<br>
	 *   <b>IsDeliveryDataLocked</b> — (optional) expected flag: the delivery data of the schedule is locked (a carrier has received it finally)<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, validate shipment schedules:
	 *   | M_ShipmentSchedule_ID | QtyOrdered | QtyDelivered | QtyToDeliver |
	 *   | shipmentSchedule_1    | 100        | 0            | 100          |
	 * </pre>
	 */
	@And("^after not more than (.*)s, validate shipment schedules:$")
	public void validateShipmentSchedules(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.forEach(row -> validateShipmentSchedule(timeoutSec, row));
	}

	/**
	 * Like {@code after not more than Ns, validate shipment schedules:}, but reads the schedules as they are now, without waiting for a
	 * pending recompute or for the expected values: use it to assert a state that must already hold when the previous step returned.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns the columns of {@code after not more than Ns, validate shipment schedules:}
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then validate shipment schedules:
	 *   | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
	 *   | schedule_order1       | Y                    |
	 * </pre>
	 */
	@And("^validate shipment schedules:$")
	public void validateShipmentSchedulesNow(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.forEach(row -> validateShipmentSchedule(null, row));
	}

	/**
	 * @cucumber.stepdef Asserts that no {@code M_AttributeInstance} row exists for the given attribute on the
	 *                   {@code M_ShipmentSchedule}'s CURRENT ASI (as opposed to a row that exists but carries a
	 *                   null value). The ASI is resolved fresh from the shipment-schedule record — never from a
	 *                   setup-time ASI identifier — because the schedule is given its own private ASI copied
	 *                   from the order line via {@code AttributeSetInstanceBL.syncAttributesToASIAware}
	 *                   (called from {@code OrderLineShipmentScheduleHandler}), so a captured identifier would
	 *                   not follow it. Twin of {@code M_AttributeSetInstance_StepDef.validate_M_AttributeInstance_absent}
	 *                   for the {@code C_OrderLine} case.
	 * @cucumber.columns
	 *   <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule whose current ASI is checked.<br>
	 *   <b>AttributeCode</b> — (required) the {@code M_Attribute.Value} that must be absent.<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then validate M_ShipmentSchedule M_AttributeInstance is absent:
	 *   | M_ShipmentSchedule_ID | AttributeCode |
	 *   | shipmentSchedule      | ProjectValue  |
	 * </pre>
	 */
	@And("validate M_ShipmentSchedule M_AttributeInstance is absent:")
	public void validate_M_ShipmentSchedule_AttributeInstance_absent(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach((row) -> {
			final AttributeCode attributeCode = AttributeCode.ofString(row.getAsString("AttributeCode"));

			final I_M_ShipmentSchedule shipmentSchedule = row.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID).lookupNotNullIn(shipmentScheduleTable);
			InterfaceWrapperHelper.refresh(shipmentSchedule);
			final AttributeSetInstanceId asiId = AttributeSetInstanceId.ofRepoIdOrNone(shipmentSchedule.getM_AttributeSetInstance_ID());

			final ImmutableAttributeSet asi = attributeSetInstanceBL.getImmutableAttributeSetById(asiId);

			assertThat(asi.hasAttribute(attributeCode))
					.as("M_AttributeInstance for %s must NOT exist on M_ShipmentSchedule %s's current ASI %s", attributeCode, shipmentSchedule.getM_ShipmentSchedule_ID(), asiId)
					.isFalse();
		});
	}

	/**
	 * Invalidates all listed shipment schedules in a single batch call so that the background processor
	 * picks them all up in the same recompute run. This is important when scenarios depend on FIFO
	 * allocation across multiple schedules competing for the same stock: if each schedule were
	 * invalidated in a separate call the processor might recompute them in independent batches,
	 * each refreshing available-stock from the DB and thus both seeing the full on-hand quantity.
	 */
	@And("recompute shipment schedules")
	public void recompute_shipment_schedules(@NonNull final DataTable dataTable)
	{
		final ImmutableSet.Builder<ShipmentScheduleId> ids = ImmutableSet.builder();
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> row : tableRows)
		{
			final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_M_ShipmentSchedule shipmentScheduleRecord = shipmentScheduleTable.get(shipmentScheduleIdentifier);
			ids.add(ShipmentScheduleId.ofRepoId(shipmentScheduleRecord.getM_ShipmentSchedule_ID()));
		}
		shipmentScheduleInvalidateRepository.invalidateShipmentSchedules(ids.build());
	}

	@And("^after not more than (.*)s, shipment schedule is recomputed$")
	public void wait_for_recompute_to_finish(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final ShipmentScheduleId shipmentScheduleId = row.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID).lookupNotNullIdIn(shipmentScheduleTable);
					waitUntilValid(timeoutSec, shipmentScheduleId);
				});
	}

	@And("validate JsonResponseShipmentCandidates.JsonCustomer")
	public void validate_JsonCustomer(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final JsonResponseShipmentCandidates jsonResponseShipmentCandidates = mapper.readValue(testContext.getApiResponse().getContent(), JsonResponseShipmentCandidates.class);
		assertThat(jsonResponseShipmentCandidates).isNotNull();

		final List<JsonResponseShipmentCandidate> items = jsonResponseShipmentCandidates.getItems();
		assertThat(items).hasSize(1);

		final JsonResponseShipmentCandidate item = items.get(0);

		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String qualifier = DataTableUtil.extractStringForColumnName(row, "qualifier");

			if (qualifier.equals(SHIP_BPARTNER))
			{
				validateJsonCustomer(item.getShipBPartner(), row);
			}
			else if (qualifier.equals(BILL_BPARTNER))
			{
				validateJsonCustomer(item.getBillBPartner(), row);
			}
		}
	}

	@And("validate JsonResponseShipmentCandidates")
	public void validate_JsonResponseShipmentCandidates(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final JsonResponseShipmentCandidates jsonResponseShipmentCandidates = mapper.readValue(testContext.getApiResponse().getContent(), JsonResponseShipmentCandidates.class);
		assertThat(jsonResponseShipmentCandidates).isNotNull();

		final List<JsonResponseShipmentCandidate> items = jsonResponseShipmentCandidates.getItems();
		assertThat(items).hasSize(1);

		final JsonResponseShipmentCandidate item = items.get(0);
		final Map<String, String> row = dataTable.asMaps().get(0);

		final I_M_ShipmentSchedule_ExportAudit scheduleExportAudit = queryBL.createQueryBuilder(I_M_ShipmentSchedule_ExportAudit.class)
				.addEqualsFilter(I_M_ShipmentSchedule_ExportAudit.COLUMNNAME_TransactionIdAPI, jsonResponseShipmentCandidates.getTransactionKey())
				.create()
				.firstOnlyNotNull(I_M_ShipmentSchedule_ExportAudit.class);

		final String scheduleExportAuditIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_ShipmentSchedule_ExportAudit_ID + "." + TABLECOLUMN_IDENTIFIER);
		shipmentScheduleExportAuditTable.put(scheduleExportAuditIdentifier, scheduleExportAudit);

		final String scheduleIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_ShipmentSchedule_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(scheduleIdentifier);
		assertThat(item.getId().getValue()).isEqualTo(schedule.getM_ShipmentSchedule_ID());

		//product
		final String productIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_Product.Table_Name + "." + TABLECOLUMN_IDENTIFIER);
		final I_M_Product product = productTable.get(productIdentifier);

		final JsonProduct jsonProduct = item.getProduct();

		assertThat(jsonProduct.getProductNo()).isEqualTo(product.getValue());
		assertThat(jsonProduct.getName()).isEqualTo(product.getName());
		assertThat(jsonProduct.getDescription()).isEqualTo(product.getDescription());
		assertThat(jsonProduct.isStocked()).isEqualTo(product.isStocked());

		final String shipperIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_Shipper.Table_Name + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(shipperIdentifier))
		{
			final I_M_Shipper shipper = shipperTable.get(shipperIdentifier);
			assertThat(item.getShipperInternalSearchKey()).isEqualTo(shipper.getInternalName());
		}

		final String poReference = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_ShipmentSchedule.COLUMNNAME_POReference);
		if (Check.isNotBlank(poReference))
		{
			assertThat(item.getPoReference()).isEqualTo(poReference);
		}

		final BigDecimal orderedQty = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered);
		final String uomCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_UOM.COLUMNNAME_X12DE355);
		if (orderedQty != null)
		{
			assertThat(item.getOrderedQty()).isNotEmpty();
			assertThat(item.getOrderedQty().get(0).getQty()).isEqualTo(orderedQty);
			assertThat(item.getOrderedQty().get(0).getUomCode()).isEqualTo(uomCode);
		}

		final int numberOfItemsForSameShipment = DataTableUtil.extractIntOrMinusOneForColumnName(row, "OPT." + I_M_ShipmentSchedule.COLUMNNAME_NrOfOLCandsWithSamePOReference);
		if (numberOfItemsForSameShipment > 0)
		{
			assertThat(item.getNumberOfItemsForSameShipment()).isEqualTo(numberOfItemsForSameShipment);
		}

		final String asiIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_ShipmentSchedule.COLUMN_M_AttributeSetInstance_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(asiIdentifier))
		{
			final JsonAttributeSetInstance jsonAttributeSetInstance = item.getAttributeSetInstance();

			final AttributeSetInstanceId actualASI = jsonAttributeService.computeAttributeSetInstanceFromJson(jsonAttributeSetInstance)
					.orElse(null);
			assertThat(actualASI).isNotNull();

			final I_M_AttributeSetInstance expectedASI = attributeSetInstanceTable.get(asiIdentifier);
			assertThat(expectedASI).isNotNull();

			final AttributesKey actualAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(actualASI).orElse(AttributesKey.NONE);
			final AttributesKey expectedAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(expectedASI.getM_AttributeSetInstance_ID()))
					.orElse(AttributesKey.NONE);

			assertThat(actualAttributesKeys).isEqualTo(expectedAttributesKeys);
		}

		final BigDecimal orderedQtyNetPrice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT.OrderedQtyNetPrice");
		if (orderedQtyNetPrice != null)
		{
			assertThat(item.getOrderedQtyNetPrice()).isEqualByComparingTo(orderedQtyNetPrice);
		}

		final BigDecimal qtyToDeliverNetPrice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT.QtyToDeliverNetPrice");
		if (qtyToDeliverNetPrice != null)
		{
			assertThat(item.getQtyToDeliverNetPrice()).isEqualByComparingTo(qtyToDeliverNetPrice);
		}

		final BigDecimal deliveredQtyNetPrice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT.DeliveredQtyNetPrice");
		if (deliveredQtyNetPrice != null)
		{
			assertThat(item.getDeliveredQtyNetPrice()).isEqualByComparingTo(deliveredQtyNetPrice);
		}
	}

	@And("deactivate all M_ShipmentSchedule records")
	public void deactivate_M_ShipmentSchedule()
	{
		final ICompositeQueryUpdater<I_M_ShipmentSchedule> updater = queryBL
				.createCompositeQueryUpdater(I_M_ShipmentSchedule.class)
				.addSetColumnValue(I_M_ShipmentSchedule.COLUMNNAME_IsActive, false);

		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.update(updater);
	}

	@And("^there is no M_ShipmentSchedule for C_Order (.*)$")
	public void validate_no_M_ShipmentSchedule_created(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final OrderId orderId = OrderId.ofRepoId(order.getC_Order_ID());

		validateNoShipmentScheduleCreatedForOrder(orderId);

		shipmentScheduleHandlerBL.createMissingCandidates(Env.getCtx());

		validateNoShipmentScheduleCreatedForOrder(orderId);
	}

	/**
	 * Asserts that the given order line has no shipment schedule, also after the missing shipment schedules were created
	 * (e.g. a service line, which is never shipped).
	 * <p>
	 * Wait for the shipment schedules of the order's other lines first (e.g. {@code M_ShipmentSchedules are found} with {@code IsToRecompute=N}):
	 * creating the missing schedules here while their asynchronous creation is still running would create them twice.
	 *
	 * @param orderLineIdentifier (required, identifier-ref) the C_OrderLine to check
	 * @cucumber.stepdef <pre>{@code
	 * And there is no M_ShipmentSchedule for C_OrderLine ol_discount
	 * }</pre>
	 */
	@And("^there is no M_ShipmentSchedule for C_OrderLine (.*)$")
	public void validate_no_M_ShipmentSchedule_created_for_orderLine(@NonNull final String orderLineIdentifier)
	{
		final OrderLineId orderLineId = orderLineTable.getId(StepDefDataIdentifier.ofString(orderLineIdentifier));

		validateNoShipmentScheduleCreatedForOrderLine(orderLineId);

		shipmentScheduleHandlerBL.createMissingCandidates(Env.getCtx());

		validateNoShipmentScheduleCreatedForOrderLine(orderLineId);
	}

	@And("^the M_ShipmentSchedule identified by (.*) is (closed|reactivated)$")
	public void M_ShipmentSchedule_action(@NonNull final String shipmentScheduleIdentifier, @NonNull final String action)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);

		switch (StepDefDocAction.valueOf(action))
		{
			case closed:
				shipmentScheduleBL.closeShipmentSchedule(schedule);
				break;
			case reactivated:
				shipmentScheduleBL.openShipmentSchedule(schedule);
				break;
			default:
				throw new AdempiereException("Unhandled M_ShipmentSchedule action")
						.appendParametersToMessage()
						.setParameter("action:", action);
		}
	}

	@When("^the M_ShipmentSchedule identified by (.*) is deactivated$")
	public void deactivate_M_ShipmentSchedule(@NonNull final String shipmentScheduleIdentifier)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);
		schedule.setIsActive(false);
		saveRecord(schedule);
	}

	/**
	 * Loads a separate, uncached copy of the schedule and keeps it for
	 * {@link #recompute_earlier_loaded_copy(String)}. Together they stage a schedule recompute that loaded the schedule
	 * at this point and saves it later, after other transactions changed the schedule in between (a stale recompute).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Given a copy of M_ShipmentSchedule shipmentSchedule2 is loaded for a later recompute
	 * </pre>
	 */
	@And("^a copy of M_ShipmentSchedule (.*) is loaded for a later recompute$")
	public void load_copy_for_later_recompute(@NonNull final String shipmentScheduleIdentifier)
	{
		final I_M_ShipmentSchedule copy = loadUncachedCopy(shipmentScheduleIdentifier);
		staleShipmentScheduleCopiesByIdentifier.put(shipmentScheduleIdentifier, copy);
	}

	/**
	 * Runs, on the copy kept by {@link #load_copy_for_later_recompute(String)}, the first part of the schedule recompute
	 * (as {@code ShipmentScheduleUpdater} does: update from the referenced order line and order, the header aggregation key,
	 * the picked quantity) and saves the copy.
	 * <p>
	 * Stands in for the schedule recompute that {@code ShipmentScheduleUpdater} runs in production when a schedule is
	 * invalidated (e.g. its order line changed). It calls the business logic directly because the scenario needs a
	 * deterministic order of two events (this save between the run's async batch stamp and the workpackage enqueue); the
	 * asynchronous recompute pass would make that timing flaky.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the earlier loaded copy of M_ShipmentSchedule shipmentSchedule2 is recomputed from its order and saved
	 * </pre>
	 */
	@And("^the earlier loaded copy of M_ShipmentSchedule (.*) is recomputed from its order and saved$")
	public void recompute_earlier_loaded_copy(@NonNull final String shipmentScheduleIdentifier)
	{
		final I_M_ShipmentSchedule copy = staleShipmentScheduleCopiesByIdentifier.remove(shipmentScheduleIdentifier);
		assertThat(copy).as("copy of M_ShipmentSchedule %s loaded by an earlier step", shipmentScheduleIdentifier).isNotNull();

		recomputeFromOrderAndSave(shipmentScheduleIdentifier, copy);
	}

	/**
	 * Like {@link #recompute_earlier_loaded_copy(String)}, but loads the schedule now (a recompute that reads the
	 * current state).
	 * <p>
	 * Stands in for the same production recompute ({@code ShipmentScheduleUpdater}), called directly for the same reason:
	 * a deterministic order of the events in the race scenario, which the asynchronous recompute pass cannot give.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When M_ShipmentSchedule shipmentSchedule2 is loaded now, recomputed from its order and saved
	 * </pre>
	 */
	@And("^M_ShipmentSchedule (.*) is loaded now, recomputed from its order and saved$")
	public void recompute_current_state(@NonNull final String shipmentScheduleIdentifier)
	{
		recomputeFromOrderAndSave(shipmentScheduleIdentifier, loadUncachedCopy(shipmentScheduleIdentifier));
	}

	/**
	 * Waits until the schedule, read from the DB, carries no {@code C_Async_Batch_ID}; fails on timeout.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, M_ShipmentSchedule shipmentSchedule1 carries no C_Async_Batch_ID
	 * </pre>
	 */
	@And("^after not more than (\\d+)s, M_ShipmentSchedule (.*) carries no C_Async_Batch_ID$")
	public void waitUntilNoAsyncBatch(final int timeoutSec, @NonNull final String shipmentScheduleIdentifier) throws InterruptedException
	{
		StepDefUtil.tryAndWait(timeoutSec, 500,
				() -> loadUncachedCopy(shipmentScheduleIdentifier).getC_Async_Batch_ID() <= 0,
				() -> logger.info("C_Async_Batch_ID of M_ShipmentSchedule {}: {}", shipmentScheduleIdentifier, loadUncachedCopy(shipmentScheduleIdentifier).getC_Async_Batch_ID()));
	}

	/**
	 * Asserts that the schedule, read from the DB, still carries the async batch of the given workpackage.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, C_Queue_WorkPackage_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And M_ShipmentSchedule shipmentSchedule2 carries the C_Async_Batch_ID of the C_Queue_WorkPackage shipmentWorkPackage
	 * </pre>
	 */
	@And("^M_ShipmentSchedule (.*) carries the C_Async_Batch_ID of the C_Queue_WorkPackage (.*)$")
	public void schedule_carries_async_batch_of_workpackage(
			@NonNull final String shipmentScheduleIdentifier,
			@NonNull final String workPackageIdentifier)
	{
		final int workPackageAsyncBatchId = workPackageTable.get(workPackageIdentifier).getC_Async_Batch_ID();
		assertThat(workPackageAsyncBatchId).as("C_Async_Batch_ID of C_Queue_WorkPackage %s", workPackageIdentifier).isGreaterThan(0);

		assertThat(loadUncachedCopy(shipmentScheduleIdentifier).getC_Async_Batch_ID())
				.as("C_Async_Batch_ID of M_ShipmentSchedule %s", shipmentScheduleIdentifier)
				.isEqualTo(workPackageAsyncBatchId);
	}

	@NonNull
	private I_M_ShipmentSchedule loadUncachedCopy(@NonNull final String shipmentScheduleIdentifier)
	{
		final int shipmentScheduleId = shipmentScheduleTable.get(shipmentScheduleIdentifier).getM_ShipmentSchedule_ID();
		// a query builds a new model instance from the DB row, so the copy is not shared with any cached instance
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId)
				.create()
				.firstOnlyNotNull(I_M_ShipmentSchedule.class);
	}

	private void recomputeFromOrderAndSave(@NonNull final String shipmentScheduleIdentifier, @NonNull final I_M_ShipmentSchedule schedule)
	{
		// the same calls ShipmentScheduleUpdater.updateSchedules makes on a loaded schedule (order line + order, header key, picked quantity);
		// the picked quantity matters for a stale copy: PO saves only if a column really differs from the loaded value, and then writes every set column
		shipmentScheduleHandlerBL.updateShipmentScheduleFromReferencedRecord(schedule);
		shipmentScheduleBL.updateHeaderAggregationKey(schedule);
		schedule.setQtyPickList(shipmentScheduleAllocBL.retrieveQtyPickedAndUnconfirmed(schedule).toBigDecimal());
		InterfaceWrapperHelper.save(schedule);

		shipmentScheduleTable.putOrReplace(shipmentScheduleIdentifier, InterfaceWrapperHelper.load(schedule.getM_ShipmentSchedule_ID(), I_M_ShipmentSchedule.class));
	}

	private void validateNoShipmentScheduleCreatedForOrder(@NonNull final OrderId orderId)
	{
		final I_M_ShipmentSchedule schedule = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId.getRepoId())
				.create()
				.firstOnlyOrNull(I_M_ShipmentSchedule.class);

		assertThat(schedule).isNull();
	}

	private void validateNoShipmentScheduleCreatedForOrderLine(@NonNull final OrderLineId orderLineId)
	{
		final I_M_ShipmentSchedule schedule = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID, orderLineId)
				.create()
				.firstOnlyOrNull(I_M_ShipmentSchedule.class);

		assertThat(schedule).as("M_ShipmentSchedule for C_OrderLine_ID=%s", orderLineId.getRepoId()).isNull();
	}

	private ShipmentScheduleQueries createShipmentScheduleQueries(@NonNull final DataTableRows rows)
	{
		final ShipmentScheduleQueries.ShipmentScheduleQueriesBuilder queries = ShipmentScheduleQueries.builder();
		rows.setAdditionalRowIdentifierColumnName(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.forEach(row -> {
					final ShipmentScheduleQuery shipmentScheduleQuery = createShipmentScheduleQuery(row);
					queries.query(shipmentScheduleQuery);
				});
		return queries.build();
	}

	private ShipmentScheduleQuery createShipmentScheduleQuery(@NonNull final DataTableRow row)
	{
		final IQueryBuilder<I_M_ShipmentSchedule> queryBuilder = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class);

		final OrderLineId orderLineId = orderLineTable.getId(row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID));
		queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID, orderLineId);
		row.getAsOptionalIdentifier("Warehouse_ID")
				.ifPresent(warehouseIdentifier -> {
					final WarehouseId warehouseId = warehouseTable.getIdOptional(warehouseIdentifier)
							.orElseGet(() -> warehouseIdentifier.getAsId(WarehouseId.class));

					queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_ID, warehouseId);
				});
		row.getAsOptionalBigDecimal(COLUMNNAME_QtyToDeliver)
				.ifPresent(qtyToDeliver -> queryBuilder.addEqualsFilter(COLUMNNAME_QtyToDeliver, qtyToDeliver));
		row.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyPickList)
				.ifPresent(qtyPickList -> queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyPickList, qtyPickList));
		row.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_Processed)
				.ifPresent(processed -> queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, processed));

		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Product_ID)
				.ifPresent(identifier ->
						queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Product_ID, identifier.lookupIdIn(carrierProductTable))
				);
		row.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Goods_Type_ID)
				.ifPresent(identifier ->
						queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Goods_Type_ID, identifier.lookupIdIn(carrierGoodsTypeTable))
				);
		row.getAsOptionalEnum(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Advising_Status, CarrierAdviseStatus.class)
				.ifPresent(carrierAdvisingStatus ->
						queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Advising_Status, carrierAdvisingStatus)
				);

		final IQuery<I_M_ShipmentSchedule> query = queryBuilder.create();

		return ShipmentScheduleQuery.builder()
				.shipmentScheduleInvalidateBL(shipmentScheduleInvalidateBL)
				.shipmentScheduleIdentifier(row.getAsIdentifier().getAsString())
				.query(query)
				.isToRecompute(row.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsToRecompute).toBooleanOrNull())
				.build();
	}

	private void assertShipmentScheduleIsClosed(@NonNull final Map<String, String> tableRow)
	{
		final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + ".Identifier");
		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);

		final I_M_ShipmentSchedule refreshedSchedule = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, shipmentSchedule.getM_ShipmentSchedule_ID())
				.create()
				.firstOnlyNotNull(I_M_ShipmentSchedule.class);

		assertThat(shipmentSchedule).isNotNull();
		assertThat(refreshedSchedule.isClosed()).isTrue();
	}

	public void generateShipmentForSchedule(@NonNull final DataTableRow row) throws InterruptedException
	{
		final ImmutableSet<ShipmentScheduleId> scheduleIds = row.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID)
				.toCommaSeparatedList()
				.stream()
				.map(id -> id.lookupNotNullIdIn(shipmentScheduleTable))
				.collect(ImmutableSet.toImmutableSet());
		final M_ShipmentSchedule_QuantityTypeToUse qtyTypeToUse = row.getAsOptionalEnum("quantityTypeToUse", M_ShipmentSchedule_QuantityTypeToUse.class).orElse(M_ShipmentSchedule_QuantityTypeToUse.TYPE_BOTH);
		final boolean isCompleteShipment = row.getAsOptionalBoolean("isCompleteShipment").orElseTrue();

		waitUntilValid(60, scheduleIds);

		// When a workstation assignment is given, ship via the (shipment-schedule, job-schedule) pair and close the
		// assignment out — this is the production close-out: GenerateInOutFromShipmentSchedules.closeSchedules() marks
		// the linked M_Picking_Job_Schedule as Processed=Y once the shipment is generated.
		final PickingJobScheduleId jobScheduleId = row.getAsOptionalIdentifier(I_M_Picking_Job_Schedule.COLUMNNAME_M_Picking_Job_Schedule_ID)
				.map(identifier -> identifier.lookupNotNullIdIn(pickingJobScheduleTable))
				.orElse(null);

		// OPT IsOnTheFlyPickToPackingInstructions: mirror the real shipper-transportation flow, where shipment
		// generation packs the on-the-fly-picked CUs into TUs per the order line's M_HU_PI_Item_Product
		// (ShipmentService#generateShipmentOlCands sets it true — "we might need to create a shipper transportation,
		// so we need TUs"). Default false keeps the plain qty-to-deliver generation used by other features.
		final GenerateShipmentsForSchedulesRequest.GenerateShipmentsForSchedulesRequestBuilder requestBuilder = GenerateShipmentsForSchedulesRequest.builder()
				.quantityTypeToUse(qtyTypeToUse)
				.isCompleteShipment(isCompleteShipment)
				.onTheFlyPickToPackingInstructions(row.getAsOptionalBoolean("IsOnTheFlyPickToPackingInstructions").orElseFalse());

		if (jobScheduleId != null)
		{
			final ShipmentScheduleId shipmentScheduleId = scheduleIds.iterator().next();
			requestBuilder
					.scheduleIds(ShipmentScheduleAndJobScheduleIdSet.of(ShipmentScheduleAndJobScheduleId.of(shipmentScheduleId, jobScheduleId)))
					.isCloseShipmentSchedules(true);
		}
		else
		{
			requestBuilder.shipmentScheduleIds(scheduleIds);
		}

		final Set<InOutId> inOutIds = shipmentService.generateShipmentsForScheduleIds(requestBuilder.build());

		final List<StepDefDataIdentifier> shipmentIdentifiers = row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID)
				.map(StepDefDataIdentifier::toCommaSeparatedList)
				.orElse(null);
		if (shipmentIdentifiers != null)
		{
			assertThat(inOutIds).as("generated shipments count").hasSameSizeAs(shipmentIdentifiers);

			final List<InOutId> oldestFirstInOutIds = inOutIds.stream().sorted().collect(ImmutableList.toImmutableList());

			for (int shipmentIndex = 0; shipmentIndex < oldestFirstInOutIds.size(); shipmentIndex++)
			{
				shipmentTable.putOrReplace(shipmentIdentifiers.get(shipmentIndex), InterfaceWrapperHelper.load(oldestFirstInOutIds.get(shipmentIndex), I_M_InOut.class));
			}
		}
	}

	public void alterShipmentSchedule(@NonNull final DataTableRow tableRow)
	{
		final I_M_ShipmentSchedule shipmentScheduleRecord = shipmentScheduleTable.get(tableRow.getAsIdentifier());

		tableRow.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override).ifPresent(shipmentScheduleRecord::setQtyOrdered_Override);
		tableRow.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override).ifPresent(shipmentScheduleRecord::setQtyToDeliver_Override);
		tableRow.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliverCatch_Override).ifPresent(shipmentScheduleRecord::setQtyToDeliverCatch_Override);
		tableRow.getAsOptionalInstantTimestamp(I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override).ifPresent(shipmentScheduleRecord::setPreparationDate_Override);
		tableRow.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID)
				.ifPresent(identifier -> shipmentScheduleRecord.setM_Shipper_ID(ShipperId.toRepoId(identifier.lookupIdIn(shipperTable))));
		tableRow.getAsOptionalInstantTimestamp(I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override).ifPresent(shipmentScheduleRecord::setDeliveryDate_Override);
		tableRow.getAsOptionalIdentifier(de.metas.handlingunits.model.I_M_ShipmentSchedule.COLUMNNAME_M_HU_PI_Item_Product_Override_ID)
				.ifPresent(identifier -> InterfaceWrapperHelper.create(shipmentScheduleRecord, de.metas.handlingunits.model.I_M_ShipmentSchedule.class)
						.setM_HU_PI_Item_Product_Override_ID(HUPIItemProductId.toRepoId(identifier.lookupIdIn(huPiItemProductTable))));
		tableRow.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID)
				.ifPresent(identifier -> shipmentScheduleRecord.setC_BPartner_Override_ID(identifier.lookupNotNullIn(bpartnerTable).getC_BPartner_ID()));
		tableRow.getAsOptionalIdentifier(I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID)
				.ifPresent(identifier -> shipmentScheduleRecord.setC_BP_Location_Override_ID(identifier.lookupNotNullIn(bpartnerLocationTable).getC_BPartner_Location_ID()));
		tableRow.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop).ifPresent(shipmentScheduleRecord::setIsDeliveryStop);

		saveRecord(shipmentScheduleRecord);
	}

	/**
	 * Whether the readiness poll should wait for {@code IsScheduledForPicking} to reach the expected value.
	 * Only the settled state ({@code Y}) is awaited: the pre-picking {@code N} is the column default and is
	 * present from the start, so gating on it would add no readiness value (and, paired with the nullable
	 * {@code QtyScheduledForPicking}, would break the poll — see {@link #shouldGateOnQtyScheduledForPicking}).
	 */
	static boolean shouldGateOnScheduledForPicking(final Boolean expectedIsScheduledForPicking)
	{
		return Boolean.TRUE.equals(expectedIsScheduledForPicking);
	}

	/**
	 * Whether the readiness poll should wait for {@code QtyScheduledForPicking} to reach the expected value.
	 * Only a settled non-zero qty is awaited: {@code QtyScheduledForPicking} is nullable with no default, so
	 * pre-picking it is NULL in the DB; gating on the expected {@code 0} would emit SQL
	 * {@code QtyScheduledForPicking = 0}, which never matches NULL, so the poll would time out.
	 */
	static boolean shouldGateOnQtyScheduledForPicking(final BigDecimal expectedQtyScheduledForPicking)
	{
		return expectedQtyScheduledForPicking != null && expectedQtyScheduledForPicking.signum() != 0;
	}

	/**
	 * @param timeoutSec how long to wait for a pending recompute and for the polled values; {@code null} reads the schedule as it is now
	 */
	private void validateShipmentSchedule(@Nullable final Integer timeoutSec, @NonNull final DataTableRow tableRow) throws InterruptedException
	{
		final BigDecimal qtyOrdered = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered);
		final BigDecimal qtyReserved = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyReserved);
		final BigDecimal qtyToDeliver = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver);
		final BigDecimal qtyToDeliverOverride = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override);
		final BigDecimal qtyPicked = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyPickList);
		final BigDecimal qtyDelivered = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyDelivered);
		final BigDecimal qtyOnHand = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyOnHand);
		// Picking-reconcile columns: gate the poll on these so the assertion below reads them only once the
		// async picking-job-schedule reconcile has settled (they are written after the schedule already exists).
		final Boolean isScheduledForPicking = tableRow.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking).toBooleanOrNull();
		final BigDecimal qtyScheduledForPicking = tableRow.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyScheduledForPicking).orElse(null);
		final Boolean isProcessed = getBooleanOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_Processed);
		final Boolean isClosed = getBooleanOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_IsClosed);
		final String carrierAdvisingStatus = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_Carrier_Advising_Status);

		final StepDefDataIdentifier shipmentScheduleIdentifier = tableRow.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID);
		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleIdentifier.lookupNotNullIn(shipmentScheduleTable);
		final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(shipmentSchedule.getM_ShipmentSchedule_ID());

		if (timeoutSec != null)
		{
			waitUntilValid(timeoutSec, shipmentScheduleId);
		}

		// The updater deletes the recompute markers out of trx, before its own trx (which writes the dates) commits.
		// So "no markers" does not yet mean "dates written": poll for the expected dates too.
		final ZoneId scheduleZoneId = orgDAO.getTimeZone(OrgId.ofRepoId(shipmentSchedule.getAD_Org_ID()));
		final LocalDate expectedPreparationDate = tableRow.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_PreparationDate).orElse(null);
		final LocalDate expectedDeliveryDate = tableRow.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate).orElse(null);
		final Predicate<I_M_ShipmentSchedule> hasExpectedDates = record ->
				(expectedPreparationDate == null || expectedPreparationDate.equals(TimeUtil.asLocalDate(record.getPreparationDate(), scheduleZoneId)))
						&& (expectedDeliveryDate == null || expectedDeliveryDate.equals(TimeUtil.asLocalDate(record.getDeliveryDate(), scheduleZoneId)));

		final Supplier<Boolean> isShipmentScheduleFound = () -> {
			final IQueryBuilder<I_M_ShipmentSchedule> queryBuilder = queryBL
					.createQueryBuilder(I_M_ShipmentSchedule.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId);
			if (qtyToDeliver != null)
			{
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver, qtyToDeliver);
			}
			if (qtyToDeliverOverride != null)
			{
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override, qtyToDeliverOverride);
			}
			if (qtyOnHand != null)
			{
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyOnHand, qtyOnHand);
			}
			if (Check.isNotBlank(carrierAdvisingStatus))
			{
				// the carrier advise runs async; waiting for its status lets a scenario continue only after the advise has settled
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Advising_Status, carrierAdvisingStatus);
			}
			// Gate only on the SETTLED picking state; see shouldGateOn* for why the unsettled N/0 must not gate.
			if (shouldGateOnScheduledForPicking(isScheduledForPicking))
			{
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking, true);
			}
			if (shouldGateOnQtyScheduledForPicking(qtyScheduledForPicking))
			{
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyScheduledForPicking, qtyScheduledForPicking);
			}
			if (Check.isNotBlank(carrierAdvisingStatus))
			{
				// the carrier advise runs async; waiting for its status lets a scenario continue only after the advise has settled
				queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Carrier_Advising_Status, carrierAdvisingStatus);
			}
			return queryBuilder
					.create()
					.firstOnlyOptional(I_M_ShipmentSchedule.class)
					.filter(hasExpectedDates)
					.isPresent();
		};

		if (timeoutSec != null)
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, isShipmentScheduleFound);
		}

		InterfaceWrapperHelper.refresh(shipmentSchedule);
		final SoftAssertions softly = new SoftAssertions();
		tableRow.getAsOptionalIdentifier(de.metas.handlingunits.model.I_M_ShipmentSchedule.COLUMNNAME_M_HU_PI_Item_Product_Override_ID)
				.ifPresent(identifier -> softly.assertThat(InterfaceWrapperHelper.create(shipmentSchedule, de.metas.handlingunits.model.I_M_ShipmentSchedule.class).getM_HU_PI_Item_Product_Override_ID())
						.as("M_HU_PI_Item_Product_Override_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier)
						.isEqualTo(HUPIItemProductId.toRepoId(identifier.lookupIdIn(huPiItemProductTable))));
		if (qtyToDeliverOverride != null)
		{
			softly.assertThat(shipmentSchedule.getQtyToDeliver_Override().stripTrailingZeros()).as("QtyToDeliver_Override for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyToDeliverOverride.stripTrailingZeros());
		}

		if (qtyPicked != null)
		{
			softly.assertThat(shipmentSchedule.getQtyPickList().stripTrailingZeros()).as("QtyPickList for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyPicked.stripTrailingZeros());
		}

		if (qtyToDeliver != null)
		{
			softly.assertThat(shipmentSchedule.getQtyToDeliver().stripTrailingZeros()).as("QtyToDeliver for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyToDeliver.stripTrailingZeros());
		}

		if (qtyOrdered != null)
		{
			softly.assertThat(shipmentSchedule.getQtyOrdered().stripTrailingZeros()).as("QtyOrdered for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyOrdered.stripTrailingZeros());
		}

		if (qtyDelivered != null)
		{
			softly.assertThat(shipmentSchedule.getQtyDelivered().stripTrailingZeros()).as("QtyDelivered for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyDelivered.stripTrailingZeros());
		}
		if (qtyReserved != null)
		{
			softly.assertThat(shipmentSchedule.getQtyReserved().stripTrailingZeros()).as("QtyReserved for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyReserved.stripTrailingZeros());
		}

		if (isClosed != null)
		{
			assertThat(shipmentSchedule.isClosed()).as("IsClosed for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(isClosed);
		}
		if (isProcessed != null)
		{
			softly.assertThat(shipmentSchedule.isProcessed()).as("Processed for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(isProcessed);
		}

		final BigDecimal qtyOrderedTU = getBigDecimalOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_TU);
		if (qtyOrderedTU != null)
		{
			softly.assertThat(shipmentSchedule.getQtyOrdered_TU()).as("QtyOrdered_TU for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyOrderedTU);
		}

		if (qtyOnHand != null)
		{
			softly.assertThat(shipmentSchedule.getQtyOnHand()).as("QtyOnHand for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(qtyOnHand);
		}

		final String bpartnerIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_ID);
		if (Check.isNotBlank(bpartnerIdentifier))
		{
			final I_C_BPartner bPartner = bpartnerTable.get(bpartnerIdentifier);
			softly.assertThat(shipmentSchedule.getC_BPartner_ID()).as("C_BPartner_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(bPartner.getC_BPartner_ID());
		}

		final String bpLocationIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Location_ID);
		if (Check.isNotBlank(bpLocationIdentifier))
		{
			final I_C_BPartner_Location bpLocation = bpartnerLocationTable.get(bpLocationIdentifier);
			softly.assertThat(shipmentSchedule.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(bpLocation.getC_BPartner_Location_ID());
		}

		final String billBPIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_Bill_BPartner_ID);
		if (Check.isNotBlank(billBPIdentifier))
		{
			final I_C_BPartner billBP = bpartnerTable.get(billBPIdentifier);
			softly.assertThat(shipmentSchedule.getBill_BPartner_ID()).as("Bill_BPartner_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(billBP.getC_BPartner_ID());
		}

		final String billBPLocationIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_Bill_Location_ID);
		if (Check.isNotBlank(billBPLocationIdentifier))
		{
			final I_C_BPartner_Location billBPLocation = bpartnerLocationTable.get(billBPLocationIdentifier);
			softly.assertThat(shipmentSchedule.getBill_Location_ID()).as("Bill_Location_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(billBPLocation.getC_BPartner_Location_ID());
		}

		final String productIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID);
		if (Check.isNotBlank(productIdentifier))
		{
			final I_M_Product product = productTable.get(productIdentifier);
			softly.assertThat(shipmentSchedule.getM_Product_ID()).as("M_Product_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(product.getM_Product_ID());
		}

		if (Check.isNotBlank(carrierAdvisingStatus))
		{
			softly.assertThat(shipmentSchedule.getCarrier_Advising_Status()).as("Carrier_Advising_Status for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(carrierAdvisingStatus);
		}

		final String exportStatus = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_ExportStatus);
		if (Check.isNotBlank(exportStatus))
		{
			softly.assertThat(shipmentSchedule.getExportStatus()).as("ExportStatus for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(exportStatus);
		}
		final String orderIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID);
		if (Check.isNotBlank(orderIdentifier))
		{
			final I_C_Order order = orderTable.get(orderIdentifier);
			softly.assertThat(shipmentSchedule.getC_Order_ID()).as("C_Order_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(order.getC_Order_ID());
		}

		final String orderLineIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID);
		if (Check.isNotBlank(orderLineIdentifier))
		{
			final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
			softly.assertThat(shipmentSchedule.getC_OrderLine_ID()).as("C_OrderLine_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(orderLine.getC_OrderLine_ID());
		}

		final String userIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_AD_User_ID);
		if (Check.isNotBlank(userIdentifier))
		{
			final I_AD_User user = userTable.get(userIdentifier);
			softly.assertThat(shipmentSchedule.getAD_User_ID()).as("AD_User_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(user.getAD_User_ID());
		}

		final String billUserIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_Bill_User_ID);
		if (Check.isNotBlank(billUserIdentifier))
		{
			final I_AD_User billUser = userTable.get(billUserIdentifier);
			softly.assertThat(shipmentSchedule.getBill_User_ID()).as("Bill_User_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(billUser.getAD_User_ID());
		}

		final String shipperIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID);
		if (Check.isNotBlank(shipperIdentifier))
		{
			final I_M_Shipper shipper = shipperTable.get(shipperIdentifier);
			softly.assertThat(shipmentSchedule.getM_Shipper_ID()).as("M_Shipper_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(shipper.getM_Shipper_ID());
		}

		final String attributeSetInstanceIdentifier = getIdentifierOrNull(tableRow, COLUMNNAME_M_AttributeSetInstance_ID);
		if (Check.isNotBlank(attributeSetInstanceIdentifier))
		{
			final I_M_AttributeSetInstance expectedASI = attributeSetInstanceTable.get(attributeSetInstanceIdentifier);

			final AttributesKey actualAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(shipmentSchedule.getM_AttributeSetInstance_ID()))
					.orElse(AttributesKey.NONE);
			final AttributesKey expectedAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(expectedASI.getM_AttributeSetInstance_ID()))
					.orElse(AttributesKey.NONE);

			softly.assertThat(actualAttributesKeys).as("AttributesKeys for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(expectedAttributesKeys);
		}

		final String internalName = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_AD_InputDataSource_ID + "." + I_AD_InputDataSource.COLUMNNAME_InternalName);
		if (Check.isNotBlank(internalName))
		{
			final I_AD_InputDataSource dataSource = inputDataSourceDAO.retrieveInputDataSource(Env.getCtx(), internalName, true, Trx.TRXNAME_None);
			softly.assertThat(shipmentSchedule.getAD_InputDataSource_ID()).as("AD_InputDataSource_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(dataSource.getAD_InputDataSource_ID());
		}

		final String deliveryRule = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule);
		if (Check.isNotBlank(deliveryRule))
		{
			softly.assertThat(shipmentSchedule.getDeliveryRule()).as("DeliveryRule for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(deliveryRule);
		}

		final String externalHeaderId = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_ExternalHeaderId);
		if (Check.isNotBlank(externalHeaderId))
		{
			softly.assertThat(shipmentSchedule.getExternalHeaderId()).as("ExternalHeaderId for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(externalHeaderId);
		}

		final String externalLineId = getStringOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_ExternalLineId);
		if (Check.isNotBlank(externalLineId))
		{
			softly.assertThat(shipmentSchedule.getExternalLineId()).as("ExternalLineId for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(externalLineId);
		}

		tableRow.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking)
				.ifPresent(expected -> softly.assertThat(shipmentSchedule.isScheduledForPicking()).as("IsScheduledForPicking").isEqualTo(expected));
		tableRow.getAsOptionalBigDecimal(I_M_ShipmentSchedule.COLUMNNAME_QtyScheduledForPicking)
				.ifPresent(expected -> softly.assertThat(shipmentSchedule.getQtyScheduledForPicking()).as("QtyScheduledForPicking").isEqualTo(expected));

		// Delivery stop flag propagated from M_Shipment_Constraint (gh#28631)
		tableRow.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop)
				.ifPresent(expected -> softly.assertThat(shipmentSchedule.isDeliveryStop()).as("IsDeliveryStop for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(expected));

		// Compare the schedule's per-line dates at DATE granularity in the order's time zone — these are date fields,
		// and a plain date in the feature (e.g. 2022-08-10) means "that calendar day in the org tz", not UTC midnight.
		tableRow.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_PreparationDate)
				.ifPresent(expected -> softly.assertThat(TimeUtil.asLocalDate(shipmentSchedule.getPreparationDate(), scheduleZoneId))
						.as("PreparationDate for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier)
						.isEqualTo(expected));

		tableRow.getAsOptionalLocalDate(I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate)
				.ifPresent(expected -> softly.assertThat(TimeUtil.asLocalDate(shipmentSchedule.getDeliveryDate(), scheduleZoneId))
						.as("DeliveryDate for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier)
						.isEqualTo(expected));

		final String projectIdentifier = getIdentifierOrNull(tableRow, I_M_ShipmentSchedule.COLUMNNAME_C_Project_ID);
		if (Check.isNotBlank(projectIdentifier))
		{
			final I_C_Project project = projectTable.get(projectIdentifier);
			softly.assertThat(shipmentSchedule.getC_Project_ID()).as("C_Project_ID for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(project.getC_Project_ID());
		}

		tableRow.getAsOptionalString(I_M_ShipmentSchedule.COLUMNNAME_PriorityRule)
				.ifPresent(expected -> softly.assertThat(shipmentSchedule.getPriorityRule()).as("PriorityRule for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(expected));

		tableRow.getAsOptionalBoolean(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryDataLocked)
				.ifPresent(expected -> softly.assertThat(shipmentSchedule.isDeliveryDataLocked()).as("IsDeliveryDataLocked for M_ShipmentSchedule_ID.Identifier=%s", shipmentScheduleIdentifier).isEqualTo(expected));

		softly.assertAll();
	}

	/**
	 * @return the value of the given column, which the table may give with or without the {@code OPT.} prefix; {@code null} if the column is
	 * missing or its cell is blank or the null placeholder
	 */
	@Nullable
	private static String getStringOrNull(@NonNull final DataTableRow tableRow, @NonNull final String columnName)
	{
		return tableRow.getAsOptionalString(columnName)
				.filter(value -> !DataTableUtil.isNullPlaceholder(value))
				.orElse(null);
	}

	/**
	 * Like {@link #getStringOrNull(DataTableRow, String)}, parsed as a number.
	 */
	@Nullable
	private static BigDecimal getBigDecimalOrNull(@NonNull final DataTableRow tableRow, @NonNull final String columnName)
	{
		final String value = getStringOrNull(tableRow, columnName);
		if (value == null)
		{
			return null;
		}

		try
		{
			return new BigDecimal(value);
		}
		catch (final NumberFormatException e)
		{
			throw new AdempiereException("Can't parse value=" + value + " of columnName=" + columnName, e)
					.appendParametersToMessage()
					.setParameter("tableRow", tableRow);
		}
	}

	/**
	 * Like {@link #getStringOrNull(DataTableRow, String)}, parsed as a boolean; {@code null} also for a value that is not a boolean.
	 */
	@Nullable
	private static Boolean getBooleanOrNull(@NonNull final DataTableRow tableRow, @NonNull final String columnName)
	{
		final String value = getStringOrNull(tableRow, columnName);
		return StringUtils.toBoolean(value, null);
	}

	/**
	 * @return the identifier given in the column {@code <columnName>}, with or without the {@code OPT.} prefix and the {@code .Identifier}
	 * suffix; {@code null} if the column is missing or holds the null placeholder
	 */
	@Nullable
	private static String getIdentifierOrNull(@NonNull final DataTableRow tableRow, @NonNull final String columnName)
	{
		return tableRow.getAsOptionalIdentifier(columnName)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.map(StepDefDataIdentifier::getAsString)
				.orElse(null);
	}

	@Value
	private static class ShipmentScheduleQueries
	{
		ImmutableList<ShipmentScheduleQuery> allQueries;

		HashSet<ShipmentScheduleQuery> remainingQueries;

		@Builder
		private ShipmentScheduleQueries(@Singular final ImmutableList<ShipmentScheduleQuery> queries)
		{
			this.allQueries = queries;
			this.remainingQueries = new HashSet<>(queries);
		}

		public Map<String, I_M_ShipmentSchedule> executeAllRemaining()
		{
			final ImmutableMap.Builder<String, I_M_ShipmentSchedule> result = ImmutableMap.builder();
			for (final ShipmentScheduleQuery query : allQueries)
			{
				if (!remainingQueries.contains(query))
				{
					continue;
				}
				final I_M_ShipmentSchedule shipmentSchedule = query.execute();
				if (shipmentSchedule != null)
				{
					remainingQueries.remove(query);
					result.put(query.shipmentScheduleIdentifier, shipmentSchedule);
				}
			}
			return result.build();
		}

		public boolean isAllDone()
		{
			return remainingQueries.isEmpty();
		}
	}

	@Value
	@Builder
	private static class ShipmentScheduleQuery
	{
		@NonNull IShipmentScheduleInvalidateBL shipmentScheduleInvalidateBL;

		@NonNull String shipmentScheduleIdentifier;
		@NonNull IQuery<I_M_ShipmentSchedule> query;
		@Nullable Boolean isToRecompute;

		@Nullable
		public I_M_ShipmentSchedule execute()
		{
			final I_M_ShipmentSchedule shipmentScheduleRecord = query.firstOnly(I_M_ShipmentSchedule.class);
			if (shipmentScheduleRecord == null)
			{
				return null;
			}

			if (isToRecompute != null)
			{
				final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(shipmentScheduleRecord.getM_ShipmentSchedule_ID());
				final boolean flaggedForRecompute = shipmentScheduleInvalidateBL.isFlaggedForRecompute(shipmentScheduleId);
				return flaggedForRecompute == isToRecompute ? shipmentScheduleRecord : null;
			}
			return shipmentScheduleRecord;
		}
	}

	private void validateJsonCustomer(
			@NonNull final JsonCustomer jsonCustomer,
			@NonNull final Map<String, String> row)
	{
		final String companyName = DataTableUtil.extractStringForColumnName(row, "companyName");
		final String contactName = DataTableUtil.extractStringOrNullForColumnName(row, "contactName");
		final String contactEmail = DataTableUtil.extractStringOrNullForColumnName(row, "contactEmail");
		final String contactPhone = DataTableUtil.extractStringOrNullForColumnName(row, "contactPhone");
		final String street = DataTableUtil.extractStringForColumnName(row, "street");
		final String streetNo = DataTableUtil.extractStringForColumnName(row, "streetNo");
		final String postal = DataTableUtil.extractStringForColumnName(row, "postal");
		final String city = DataTableUtil.extractStringForColumnName(row, "city");
		final String countryCode = DataTableUtil.extractStringForColumnName(row, "countryCode");
		final String language = DataTableUtil.extractStringForColumnName(row, "language");
		final boolean isCompany = DataTableUtil.extractBooleanForColumnName(row, "company");

		assertThat(jsonCustomer.getStreet()).isEqualTo(street);
		assertThat(jsonCustomer.getStreetNo()).isEqualTo(streetNo);
		assertThat(jsonCustomer.getPostal()).isEqualTo(postal);
		assertThat(jsonCustomer.getCity()).isEqualTo(city);
		assertThat(jsonCustomer.getCountryCode()).isEqualTo(countryCode);
		assertThat(jsonCustomer.getContactName()).isEqualTo(contactName);
		assertThat(jsonCustomer.getContactEmail()).isEqualTo(contactEmail);
		assertThat(jsonCustomer.getContactPhone()).isEqualTo(contactPhone);
		assertThat(jsonCustomer.getLanguage()).isEqualTo(language);
		assertThat(jsonCustomer.isCompany()).isEqualTo(isCompany);
		assertThat(jsonCustomer.getCompanyName()).isEqualTo(companyName);
	}

	private void logWorkPackageProgressForShipmentSchedule(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier shipmentScheduleIdentifier = row.getAsOptionalIdentifier(COLUMNNAME_M_ShipmentSchedule_ID)
				.map(id -> id.toCommaSeparatedList().get(0)) // support comma-separated; use first for logging context
				.orElse(null);
		if (shipmentScheduleIdentifier == null)
		{
			logger.info("No shipment schedule identifier present --> Cannot log work package progress!");
			return;
		}

		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);
		assertThat(shipmentSchedule).isNotNull();

		final AsyncBatchId asyncBatchId = AsyncBatchId.ofRepoIdOrNull(shipmentSchedule.getC_Async_Batch_ID());

		if (asyncBatchId == null)
		{
			logger.info("M_ShipmentSchedule.C_AsyncBatch_ID = null --> Cannot log work package progress!");
			return;
		}

		final StringBuilder message = new StringBuilder();

		message.append("Looking for instance with:").append("\n")
				.append(COLUMNNAME_C_Async_Batch_ID).append(" : ").append(asyncBatchId.getRepoId()).append("\n");

		message.append("C_Queue_WorkPackage records:").append("\n");

		queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Async_Batch_ID, asyncBatchId)
				.create()
				.stream(I_C_Queue_WorkPackage.class)
				.forEach(wp -> message
						.append(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID).append(" : ").append(wp.getC_Queue_WorkPackage_ID()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_Created).append(" : ").append(wp.getCreated()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_Updated).append(" : ").append(wp.getUpdated()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID).append(" : ").append(wp.getC_Queue_PackageProcessor_ID()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_Processed).append(" : ").append(wp.isProcessed()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_IsError).append(" : ").append(wp.isError()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_IsReadyForProcessing).append(" : ").append(wp.isReadyForProcessing()).append(" ; ")
						.append(I_C_Queue_WorkPackage.COLUMNNAME_SkippedAt).append(" : ").append(wp.getSkippedAt()).append(" ; ")
						.append("\n"));

		logger.error("*** Work package progress: \n" + message);
	}
}
