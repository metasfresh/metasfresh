package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPartnerId;
import de.metas.util.StringUtils;
import lombok.NonNull;
import org.compiere.util.DB;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Repository Tables: AD_User, C_BPartner_Location (both read through the SQL function {@code get_bill_to_email})
 * Repository Cluster: CTInvoiceEmailRepository, CTMasterDataRepository (reads AD_User: ship-to contacts)
 * <p>
 * Same value as the virtual column {@code C_BPartner.Invoice_Email}; the SQL function is called directly because the model getter loads lazily,
 * once for all requested partners.
 */
@Repository
public class CTInvoiceEmailRepository implements CTInvoiceEmailSource
{
	@Override
	@NonNull
	public ImmutableMap<BPartnerId, String> getInvoiceEmails(@NonNull final Set<BPartnerId> bpartnerIds)
	{
		if (bpartnerIds.isEmpty())
		{
			return ImmutableMap.of();
		}

		final ArrayList<Object> sqlParams = new ArrayList<>();
		final String sql = "SELECT p.id, get_bill_to_email(p.id) FROM unnest(" + DB.TO_ARRAY(bpartnerIds.stream().map(BPartnerId::getRepoId).collect(Collectors.toList()), sqlParams) + ") AS p(id)";

		final ImmutableMap.Builder<BPartnerId, String> result = ImmutableMap.builder();
		DB.retrieveRows(sql, sqlParams, rs -> new SimpleImmutableEntry<>(BPartnerId.ofRepoId(rs.getInt(1)), StringUtils.trimBlankToNull(rs.getString(2))))
				.stream()
				.filter(entry -> entry.getValue() != null)
				.forEach(entry -> result.put(entry.getKey(), entry.getValue()));
		return result.build();
	}
}
