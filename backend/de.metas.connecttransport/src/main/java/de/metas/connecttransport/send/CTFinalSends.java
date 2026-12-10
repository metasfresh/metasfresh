package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Whether a run (run date and tour type) already has its final send. */
@Component
@RequiredArgsConstructor
public class CTFinalSends
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	/**
	 * @return {@code true} if the run has a final {@code CT_Send} that is pending or succeeded, or its tour instance has {@code CT_FinalSentAt}.
	 * Neither another final send nor an hourly send is due for such a run; a failed final send ({@code E}) does not count.
	 */
	public boolean exists(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		final boolean finalSendExists = queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, X_CT_Send.CT_SENDSTATUS_S, X_CT_Send.CT_SENDSTATUS_P)
				.create()
				.anyMatch();
		return finalSendExists || tourInstanceRepository.isFinallySent(runDate, tourType);
	}
}
