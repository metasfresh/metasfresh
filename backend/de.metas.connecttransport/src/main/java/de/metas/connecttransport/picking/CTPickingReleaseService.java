package de.metas.connecttransport.picking;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTShippingTypeFilter;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.order.OrderId;
import de.metas.user.UserId;
import de.metas.user.api.IUserDAO;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.Env;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * "Release for picking without Connect-Transport": the back office releases a sales order for picking by hand, e.g. when Connect-Transport's tour
 * assignment does not come. The current planning of every open Connect-Transport schedule of the order gets {@code CT_PickingReleasedAt}, which opens
 * {@link CTPickingGate} for it; the note goes into one comment on the order.
 */
@Service
@RequiredArgsConstructor
public class CTPickingReleaseService
{
	public static final AdMessageKey MSG_PickingReleasedComment = AdMessageKey.of("de.metas.connecttransport.PickingReleasedComment");

	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IUserDAO userDAO = Services.get(IUserDAO.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTShippingTypeFilter shippingTypeFilter;
	@NonNull private final CommentsRepository commentsRepository;

	/** @return {@code true} if the order has an open (not processed) schedule of a Connect-Transport shipper: only such an order can be released */
	public boolean hasOpenCTSchedule(@NonNull final OrderId orderId)
	{
		return !getOpenCTScheduleIds(orderId).isEmpty();
	}

	/**
	 * @param note free text, written to the comment on the sales order
	 * @throws AdempiereException if the order has no open schedule of a Connect-Transport shipper; nothing is changed then
	 */
	public void releaseForPicking(@NonNull final OrderId orderId, @NonNull final String note)
	{
		final ImmutableList<ShipmentScheduleId> scheduleIds = getOpenCTScheduleIds(orderId);
		if (scheduleIds.isEmpty())
		{
			throw new AdempiereException(CTLockService.MSG_OrderNotCTRelevant).markAsUserValidationError();
		}

		final Timestamp now = SystemTime.asTimestamp();
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.ensureCurrentPlannings(scheduleIds);
		for (final I_M_Delivery_Planning planning : plannings.values())
		{
			planning.setCT_PickingReleasedAt(now);
			planningRepository.save(planning);
		}

		commentsRepository.createCommentEntry(buildComment(note), TableRecordReference.of(I_C_Order.Table_Name, orderId));
	}

	private ImmutableList<ShipmentScheduleId> getOpenCTScheduleIds(@NonNull final OrderId orderId)
	{
		return shipmentScheduleBL.retrieveActiveByOrderId(orderId)
				.stream()
				.filter(schedule -> !schedule.isProcessed())
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.filter(shippingTypeFilter::isCTShippingType)
				.collect(ImmutableList.toImmutableList());
	}

	private String buildComment(final String note)
	{
		final Optional<UserId> userId = Env.getLoggedUserIdIfExists();
		final String userName = userId.map(userDAO::retrieveUserFullName).orElse("Connect-Transport");
		final ZonedDateTime now = SystemTime.asZonedDateTime();
		return msgBL.getTranslatableMsgText(MSG_PickingReleasedComment, userName, TranslatableStrings.dateAndTime(now), note)
				.translate(Env.getADLanguageOrBaseLanguage());
	}
}
