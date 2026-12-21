package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPartnerId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_C_BPartner;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Set;

/**
 * Repository Tables: C_BPartner (virtual column {@code Invoice_Email})
 * Repository Cluster: CTInvoiceEmailRepository, CTMasterDataRepository (reads AD_User: ship-to contacts)
 * <p>
 * {@code C_BPartner.Invoice_Email} is a lazy-loaded virtual column, so it is selected in one query for all requested partners
 * instead of through the model getter, which would load it once per partner.
 */
@Repository
public class CTInvoiceEmailRepository implements CTInvoiceEmailSource
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@Override
	@NonNull
	public ImmutableMap<BPartnerId, String> getInvoiceEmails(@NonNull final Set<BPartnerId> bpartnerIds)
	{
		if (bpartnerIds.isEmpty())
		{
			return ImmutableMap.of();
		}

		final ImmutableMap.Builder<BPartnerId, String> result = ImmutableMap.builder();
		for (final Map<String, Object> row : queryBL.createQueryBuilder(I_C_BPartner.class)
				.addInArrayFilter(I_C_BPartner.COLUMNNAME_C_BPartner_ID, bpartnerIds)
				.create()
				.listColumns(I_C_BPartner.COLUMNNAME_C_BPartner_ID, I_C_BPartner.COLUMNNAME_Invoice_Email))
		{
			final String email = StringUtils.trimBlankToNull((String)row.get(I_C_BPartner.COLUMNNAME_Invoice_Email));
			if (email != null)
			{
				result.put(BPartnerId.ofRepoId((int)row.get(I_C_BPartner.COLUMNNAME_C_BPartner_ID)), email);
			}
		}
		return result.build();
	}
}
