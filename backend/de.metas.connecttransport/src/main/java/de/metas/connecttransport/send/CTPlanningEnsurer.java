package de.metas.connecttransport.send;

import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Finds the <b>current</b> delivery planning of a shipment schedule (the newest {@code M_Delivery_Planning_ID}; a remainder
 * gets a newer one, D36) and creates it when the schedule has none.
 * <p>
 * Creation goes through {@link DeliveryPlanningService#generateOutgoingDeliveryPlanning(I_M_ShipmentSchedule)} - the same code the
 * schedule's AFTER_NEW interceptor runs - but, unlike the interceptor, it does <b>not</b> check the shipper's
 * {@code IsCreateDeliveryPlanning} gate: Connect-Transport needs a planning for its own shipper whether or not that flag is set.
 */
@Service
public class CTPlanningEnsurer
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final DeliveryPlanningService deliveryPlanningService;

	public CTPlanningEnsurer(@NonNull final DeliveryPlanningService deliveryPlanningService)
	{
		this.deliveryPlanningService = deliveryPlanningService;
	}

	public Optional<I_M_Delivery_Planning> getCurrentPlanning(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId)
				.addOnlyActiveRecordsFilter()
				.orderByDescending(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.firstOptional(I_M_Delivery_Planning.class);
	}

	/**
	 * Call inside the send transaction, so that the planning that is created is the one the send then writes its fields to.
	 */
	public DeliveryPlanningId ensureCurrentPlanning(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		final Optional<I_M_Delivery_Planning> existing = getCurrentPlanning(shipmentScheduleId);
		if (existing.isPresent())
		{
			return DeliveryPlanningId.ofRepoId(existing.get().getM_Delivery_Planning_ID());
		}

		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(shipmentScheduleId, I_M_ShipmentSchedule.class);
		deliveryPlanningService.generateOutgoingDeliveryPlanning(schedule);

		return getCurrentPlanning(shipmentScheduleId)
				.map(planning -> DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()))
				.orElseThrow(() -> new AdempiereException("No delivery planning found after creating it for " + shipmentScheduleId));
	}
}
