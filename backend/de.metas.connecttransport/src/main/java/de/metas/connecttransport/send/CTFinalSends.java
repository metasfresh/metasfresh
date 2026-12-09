package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.IQuery;
import org.compiere.util.TimeUtil;

import java.time.LocalDate;

/** Whether a run (run date and tour type) already has its final send. */
@UtilityClass
class CTFinalSends
{
	/**
	 * @return {@code true} if the run has a final {@code CT_Send} that is pending or succeeded, or its tour instance has {@code CT_FinalSentAt}.
	 * Neither another final send nor an hourly send is due for such a run; a failed final send ({@code E}) does not count.
	 */
	static boolean exists(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		final IQueryBL queryBL = Services.get(IQueryBL.class);

		final boolean finalSendExists = queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, X_CT_Send.CT_SENDSTATUS_S, X_CT_Send.CT_SENDSTATUS_P)
				.create()
				.anyMatch();
		if (finalSendExists)
		{
			return true;
		}

		final IQuery<I_M_Tour> toursOfType = queryBL.createQueryBuilderOutOfTrx(I_M_Tour.class)
				.addEqualsFilter(I_M_Tour.COLUMNNAME_CT_TourType, tourType)
				.create();
		return queryBL.createQueryBuilderOutOfTrx(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, TimeUtil.asTimestamp(runDate)) // keyed by the run date
				.addNotNull(I_M_Tour_Instance.COLUMNNAME_CT_FinalSentAt)
				.addInSubQueryFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, I_M_Tour.COLUMNNAME_M_Tour_ID, toursOfType)
				.create()
				.anyMatch();
	}
}
