package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.shipping.ShipperId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_M_Shipper;
import org.springframework.stereotype.Repository;

/** Connect-Transport reads of {@code M_Shipper}. */
@Repository
public class CTShipperRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** @return the active shippers with {@code IsCT_Enabled = Y}, ordered by {@code M_Shipper_ID} */
	public ImmutableList<ShipperId> getCTEnabledShipperIds()
	{
		return ImmutableList.copyOf(queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.orderBy(I_M_Shipper.COLUMNNAME_M_Shipper_ID)
				.create()
				.listIds(ShipperId::ofRepoId));
	}
}
