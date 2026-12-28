package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.handlingunits.model.I_M_Picking_Job_Step;
import de.metas.handlingunits.model.X_M_Picking_Job;
import de.metas.inout.ShipmentScheduleId;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.warehouse.api.IWarehouseDAO;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Locator;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Repository Tables: CT_TourLabel (read, create, update, delete); M_Picking_Job, M_Picking_Job_Line, M_Picking_Job_Step (read only: whether and where a
 * piece is picked); M_Locator (read only, through IWarehouseDAO)
 * Repository Cluster: CTTourLabelRepository, PickingJobRepository (owner of the M_Picking_Job tables; read only here; core does not name this
 * downstream class by design), WarehouseDAO (owner of M_Locator)
 */
@Repository
public class CTTourLabelRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);

	/** @return the labels of the given plannings, by planning and piece no. */
	public List<I_CT_TourLabel> getByPlanningIds(@NonNull final Collection<DeliveryPlanningId> planningIds)
	{
		if (planningIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return queryBL.createQueryBuilder(I_CT_TourLabel.class)
				.addInArrayFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planningIds)
				.orderBy(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID)
				.orderBy(I_CT_TourLabel.COLUMNNAME_CT_PieceNo)
				.create()
				.listImmutable(I_CT_TourLabel.class);
	}

	public I_CT_TourLabel create(@NonNull final I_M_Delivery_Planning planning, final int pieceNo, @NonNull final String labelId)
	{
		final I_CT_TourLabel label = newInstance(I_CT_TourLabel.class);
		label.setAD_Org_ID(planning.getAD_Org_ID());
		label.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		label.setC_OrderLine_ID(planning.getC_OrderLine_ID());
		label.setCT_PieceNo(pieceNo);
		label.setDocumentNo(labelId);
		label.setCT_PrintCount(0);
		saveRecord(label);
		return label;
	}

	public void save(@NonNull final I_CT_TourLabel label)
	{
		saveRecord(label);
	}

	/** The labels of the planning are due for printing again (not printed since); their label IDs and print counts stay. */
	public void markDueAgain(@NonNull final I_M_Delivery_Planning planning)
	{
		queryBL.createQueryBuilder(I_CT_TourLabel.class, planning)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.addNotNull(I_CT_TourLabel.COLUMNNAME_CT_LastPrintedAt)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_CT_TourLabel.COLUMNNAME_CT_LastPrintedAt, null)
				.execute();
	}

	/** Deletes the tour labels of the given planning, in the planning's transaction. */
	public void deleteLabelsOf(@NonNull final I_M_Delivery_Planning planning)
	{
		queryBL.createQueryBuilder(I_CT_TourLabel.class, planning)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.deleteDirectly();
	}

	/** @return the given schedules that are in a picking job that is not voided (in progress or completed) */
	public ImmutableSet<ShipmentScheduleId> getScheduleIdsWithPickingJob(@NonNull final Collection<ShipmentScheduleId> scheduleIds)
	{
		return getScheduleIdsInPickingJob(scheduleIds, ImmutableList.of(X_M_Picking_Job.DOCSTATUS_Voided));
	}

	/**
	 * @return the given shipment schedules that are being picked now: they have a line in a picking job that is neither completed (an earlier
	 * delivery) nor voided (aborted)
	 */
	public ImmutableSet<ShipmentScheduleId> getScheduleIdsInOpenPickingJob(@NonNull final Collection<ShipmentScheduleId> scheduleIds)
	{
		if (scheduleIds.isEmpty())
		{
			return ImmutableSet.of();
		}
		return getScheduleIdsInPickingJob(scheduleIds, ImmutableList.of(X_M_Picking_Job.DOCSTATUS_Completed, X_M_Picking_Job.DOCSTATUS_Voided));
	}

	private ImmutableSet<ShipmentScheduleId> getScheduleIdsInPickingJob(@NonNull final Collection<ShipmentScheduleId> scheduleIds, @NonNull final List<String> excludedDocStatuses)
	{
		if (scheduleIds.isEmpty())
		{
			return ImmutableSet.of();
		}
		return queryBL.createQueryBuilder(I_M_Picking_Job_Line.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Picking_Job_Line.COLUMNNAME_M_ShipmentSchedule_ID, scheduleIds)
				.addInSubQueryFilter(I_M_Picking_Job_Line.COLUMNNAME_M_Picking_Job_ID, I_M_Picking_Job.COLUMNNAME_M_Picking_Job_ID,
						queryBL.createQueryBuilder(I_M_Picking_Job.class)
								.addNotInArrayFilter(I_M_Picking_Job.COLUMNNAME_DocStatus, excludedDocStatuses)
								.create())
				.create()
				.listDistinctAsImmutableSet(I_M_Picking_Job_Line.COLUMNNAME_M_ShipmentSchedule_ID, ShipmentScheduleId.class);
	}

	/**
	 * Where the pieces of each given shipment schedule are picked from: the steps of the schedule in its newest picking job that is not voided (an
	 * aborted job keeps its steps; an earlier, completed job picked earlier pieces), in step order.
	 */
	public ImmutableListMultimap<ShipmentScheduleId, PickStep> getPickSteps(@NonNull final Collection<ShipmentScheduleId> scheduleIds)
	{
		if (scheduleIds.isEmpty())
		{
			return ImmutableListMultimap.of();
		}

		final List<I_M_Picking_Job_Step> steps = queryBL.createQueryBuilder(I_M_Picking_Job_Step.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Picking_Job_Step.COLUMNNAME_M_ShipmentSchedule_ID, scheduleIds)
				.addInSubQueryFilter(I_M_Picking_Job_Step.COLUMNNAME_M_Picking_Job_ID, I_M_Picking_Job.COLUMNNAME_M_Picking_Job_ID,
						queryBL.createQueryBuilder(I_M_Picking_Job.class)
								.addNotEqualsFilter(I_M_Picking_Job.COLUMNNAME_DocStatus, X_M_Picking_Job.DOCSTATUS_Voided)
								.create())
				.orderBy(I_M_Picking_Job_Step.COLUMNNAME_M_Picking_Job_ID)
				.orderBy(I_M_Picking_Job_Step.COLUMNNAME_M_Picking_Job_Step_ID)
				.create()
				.list(I_M_Picking_Job_Step.class);

		final Map<Integer, String> locatorValues = warehouseDAO.getLocatorByIds(warehouseDAO.getLocatorIdsByRepoId(steps.stream()
						.map(I_M_Picking_Job_Step::getPickFrom_Locator_ID)
						.filter(id -> id > 0)
						.collect(ImmutableSet.toImmutableSet())))
				.stream()
				.collect(Collectors.toMap(I_M_Locator::getM_Locator_ID, I_M_Locator::getValue));

		// per schedule only the steps of its newest job
		final Map<Integer, Integer> newestJobIdBySchedule = steps.stream()
				.collect(Collectors.toMap(I_M_Picking_Job_Step::getM_ShipmentSchedule_ID, I_M_Picking_Job_Step::getM_Picking_Job_ID, Math::max));
		return steps.stream()
				.filter(step -> step.getM_Picking_Job_ID() == newestJobIdBySchedule.get(step.getM_ShipmentSchedule_ID()))
				.sorted(Comparator.comparingInt(I_M_Picking_Job_Step::getM_Picking_Job_Step_ID))
				.collect(ImmutableListMultimap.toImmutableListMultimap(
						step -> ShipmentScheduleId.ofRepoId(step.getM_ShipmentSchedule_ID()),
						step -> new PickStep(step.getQtyToPick(), UomId.ofRepoIdOrNull(step.getC_UOM_ID()), locatorValues.get(step.getPickFrom_Locator_ID()))));
	}

	/** One picking job step: how much it picks, in which unit, and the value of the locator it picks from */
	@Value
	public static class PickStep
	{
		@NonNull BigDecimal qtyToPick;
		@Nullable UomId uomId;
		@Nullable String locatorValue;
	}

}
