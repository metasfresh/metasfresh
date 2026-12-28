package de.metas.connecttransport.picking;

import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import de.metas.order.IOrderBL;
import de.metas.order.OrderId;
import de.metas.picking.api.PickingGate;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Picking gate of Connect-Transport: a Connect-Transport schedule ({@link de.metas.connecttransport.send.CTShippingTypeFilter}) is offered for picking,
 * and a picking job for it can start, only when Connect-Transport assigned its stop to a tour after the run's final send or the back office released it
 * by hand, and its stop is not reported delivered; the rule is {@link CTPickingGateRepository}'s. Other schedules pass.
 */
@Component
@RequiredArgsConstructor
public class CTPickingGate implements PickingGate
{
	public static final AdMessageKey MSG_OrderNotReleasedForPicking = AdMessageKey.of("de.metas.connecttransport.OrderNotReleasedForPicking");

	@NonNull private final IOrderBL orderBL = Services.get(IOrderBL.class);
	@NonNull private final CTPickingGateRepository repository;

	@Override
	@NonNull
	public IQueryFilter<I_M_Packageable_V> createReleasedFilter()
	{
		return repository.createReleasedFilter();
	}

	/**
	 * @throws AdempiereException naming the order of the first schedule (by order) that is not released
	 */
	@Override
	public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		final CTPickingGateRepository.NotReleasedSchedule notReleased = repository.getFirstNotReleased(shipmentScheduleIds).orElse(null);
		if (notReleased == null)
		{
			return;
		}

		final OrderId orderId = notReleased.getOrderId();
		final String orderDocumentNo = orderId != null ? orderBL.getDocumentNoById(orderId) : String.valueOf(notReleased.getShipmentScheduleId().getRepoId());
		throw new AdempiereException(MSG_OrderNotReleasedForPicking, orderDocumentNo).markAsUserValidationError();
	}
}
