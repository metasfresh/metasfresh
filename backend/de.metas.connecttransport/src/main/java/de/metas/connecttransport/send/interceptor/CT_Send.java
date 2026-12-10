package de.metas.connecttransport.send.interceptor;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.CTSendRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/** A deleted send takes its snapshot ({@code CT_Send_Planning}) with it. */
@Interceptor(I_CT_Send.class)
@Component
@RequiredArgsConstructor
public class CT_Send
{
	@NonNull private final CTSendRepository sendRepository;

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_DELETE)
	public void deleteSnapshotRows(@NonNull final I_CT_Send send)
	{
		sendRepository.deleteSnapshotOf(send);
	}
}
