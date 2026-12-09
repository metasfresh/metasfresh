package de.metas.connecttransport.send.interceptor;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/** A deleted send takes its snapshot ({@code CT_Send_Planning}) with it. */
@Interceptor(I_CT_Send.class)
@Component
public class CT_Send
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_DELETE)
	public void deleteSnapshotRows(@NonNull final I_CT_Send send)
	{
		queryBL.createQueryBuilder(I_CT_Send_Planning.class, send)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.create()
				.deleteDirectly();
	}
}
