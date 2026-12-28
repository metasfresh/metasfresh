package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.Value;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;

/**
 * A Connect-Transport run: its identity is the run date and the tour type; {@code deliveryDate} is the day the run delivers, frozen by the
 * run's first send ({@code CT_Send.DeliveryDate}). The run's tour instance is keyed by the delivery date ({@link CTTourInstanceRepository}).
 */
@Value(staticConstructor = "of")
public class CTRun
{
	@NonNull LocalDate runDate;
	@NonNull CTTourType tourType;
	@NonNull LocalDate deliveryDate;

	/** @return the run the planning was last sent with; {@code null} if the planning is not keyed to a run */
	@Nullable
	public static CTRun ofPlanningOrNull(@NonNull final I_M_Delivery_Planning planning)
	{
		return ofOrNull(planning.getCT_RunDate(), planning.getCT_TourType(), planning.getCT_DeliveryDate());
	}

	@Nullable
	private static CTRun ofOrNull(@Nullable final Timestamp runDateTS, @Nullable final String tourType, @Nullable final Timestamp deliveryDateTS)
	{
		final LocalDate runDate = TimeUtil.asLocalDate(runDateTS);
		final String tourTypeCode = StringUtils.trimBlankToNull(tourType);
		final LocalDate deliveryDate = TimeUtil.asLocalDate(deliveryDateTS);
		if (runDate == null || tourTypeCode == null || deliveryDate == null)
		{
			return null;
		}
		return of(runDate, CTTourType.ofCode(tourTypeCode), deliveryDate);
	}

	/** @return the run the return pickup was last sent with; {@code null} if the pickup is not keyed to a run */
	@Nullable
	public static CTRun ofReturnPickupOrNull(@NonNull final I_M_ReturnPickup pickup)
	{
		return ofOrNull(pickup.getCT_RunDate(), pickup.getCT_TourType(), pickup.getCT_DeliveryDate());
	}

	@NonNull
	public static CTRun ofSend(@NonNull final I_CT_Send send)
	{
		return of(
				TimeUtil.asLocalDate(send.getCT_RunDate()),
				CTTourType.ofCode(send.getCT_TourType()),
				TimeUtil.asLocalDate(send.getDeliveryDate()));
	}

	/** @return the label of the run in messages: run date and tour type code, e.g. {@code 2026-11-23 N} */
	@NonNull
	public String describe()
	{
		return runDate + " " + tourType.getCode();
	}

	/** @return {@code true} if this run delivers before the other one: a pickup of this run that was not finally sent is taken up by the other */
	public boolean deliversBefore(@NonNull final CTRun other)
	{
		return deliveryDate.isBefore(other.deliveryDate);
	}

	/** @return {@code true} if both are the same run (run date and tour type), whatever their delivery dates */
	public boolean isSameRun(@NonNull final CTRun other)
	{
		return runDate.equals(other.runDate) && tourType == other.tourType;
	}
}
