package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessInfoParameter;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Finds the {@code CT_Send} behind an external-system invocation callback (PLAN 0.3).
 * <p>
 * First by {@code CT_Send.AD_PInstance_ID}; when the callback beat that write, by the {@code Record_ID} parameter of the
 * invocation's {@code AD_PInstance} (saved before the invocation is sent, SPIKE-1 Q1 iii; stored as a number, hence the number-tolerant read).
 */
@Component
public class CTSendLookup
{
	private static final String PARAM_Record_ID = "Record_ID";

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IADPInstanceDAO pInstanceDAO = Services.get(IADPInstanceDAO.class);

	@NonNull
	public Optional<I_CT_Send> findByPInstanceId(@NonNull final PInstanceId pInstanceId)
	{
		final I_CT_Send byColumn = queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_AD_PInstance_ID, pInstanceId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.first(I_CT_Send.class);
		if (byColumn != null)
		{
			return Optional.of(byColumn);
		}

		return pInstanceDAO.retrieveProcessInfoParameters(pInstanceId).stream()
				.filter(param -> PARAM_Record_ID.equals(param.getParameterName()))
				.map(ProcessInfoParameter::getParameterAsInt)
				.filter(recordId -> recordId > 0)
				.findFirst()
				.map(ctSendId -> queryBL.createQueryBuilder(I_CT_Send.class)
						.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, ctSendId)
						.create()
						.first(I_CT_Send.class));
	}
}
