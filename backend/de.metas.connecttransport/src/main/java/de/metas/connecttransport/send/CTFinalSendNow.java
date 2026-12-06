package de.metas.connecttransport.send;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.IQuery;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.time.LocalDate;

/**
 * "Send final now" (D24) of a run's tour instance: sends the final snapshot immediately.
 * <p>
 * Allowed while the run has no successful final send ({@code M_Tour_Instance.CT_FinalSentAt} empty), or as a final <b>re-send</b>
 * as long as Connect-Transport has not assigned a tour to the run ({@code CT_Tour} under the instance) and no picking job exists
 * for the run's finally sent shipment schedules.
 */
@Component
@RequiredArgsConstructor
public class CTFinalSendNow
{
	public static final AdMessageKey MSG_FinalResendNotPossible = AdMessageKey.of("de.metas.connecttransport.FinalResendNotPossible");

	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final CTSendService sendService;
	@NonNull private final CTRunCalendar runCalendar;

	/** @return {@code true} if the tour instance belongs to a Connect-Transport tour (the tour has a {@code CT_TourType}) */
	public boolean isCTTourInstance(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return getTourTypeOrNull(tourInstance) != null;
	}

	public boolean isAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return isAllowed(tourInstance, getTourTypeOrNull(tourInstance));
	}

	private boolean isAllowed(final I_M_Tour_Instance tourInstance, @Nullable final CTTourType tourType)
	{
		if (tourInstance.getCT_FinalSentAt() == null)
		{
			return true;
		}

		return !existsCTTour(tourInstance) && !existsPickingJob(tourInstance, tourType);
	}

	public void assertAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		if (!isAllowed(tourInstance))
		{
			throw new AdempiereException(MSG_FinalResendNotPossible);
		}
	}

	/** Re-checks {@link #assertAllowed} and sends the final snapshot of the run now. */
	public CTSendResult sendNow(@NonNull final I_M_Tour_Instance tourInstance)
	{
		final CTTourType tourType = getTourTypeOrNull(tourInstance);
		if (tourType == null)
		{
			throw new AdempiereException("Tour instance " + tourInstance.getM_Tour_Instance_ID() + " does not belong to a Connect-Transport tour");
		}
		if (!isAllowed(tourInstance, tourType))
		{
			throw new AdempiereException(MSG_FinalResendNotPossible);
		}

		final LocalDate runDate = TimeUtil.asLocalDate(tourInstance.getDeliveryDate()); // D21: the tour instance is keyed by the run date
		return sendService.send(CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(runCalendar.getDeliveryDate(runDate, tourType))
				.tourType(tourType)
				.isFinal(true)
				.slotStart(SystemTime.asInstant())
				.build());
	}

	private static CTTourType getTourTypeOrNull(final I_M_Tour_Instance tourInstance)
	{
		final I_M_Tour tour = InterfaceWrapperHelper.load(tourInstance.getM_Tour_ID(), I_M_Tour.class);
		final String code = tour != null ? tour.getCT_TourType() : null;
		return code != null ? CTTourType.ofCode(code) : null;
	}

	private boolean existsCTTour(final I_M_Tour_Instance tourInstance)
	{
		return queryBL.createQueryBuilder(I_CT_Tour.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Tour.COLUMNNAME_M_Tour_Instance_ID, tourInstance.getM_Tour_Instance_ID())
				.create()
				.anyMatch();
	}

	/** @return {@code true} if a picking job exists for a shipment schedule behind a finally sent planning of the run */
	private boolean existsPickingJob(final I_M_Tour_Instance tourInstance, @Nullable final CTTourType tourType)
	{
		if (tourType == null)
		{
			return false;
		}

		final IQuery<I_M_Delivery_Planning> finallySentPlannings = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, tourInstance.getDeliveryDate())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, tourType.getCode())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.create();

		return queryBL.createQueryBuilder(I_M_Picking_Job_Line.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Picking_Job_Line.COLUMNNAME_M_ShipmentSchedule_ID, I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, finallySentPlannings)
				.create()
				.anyMatch();
	}
}
