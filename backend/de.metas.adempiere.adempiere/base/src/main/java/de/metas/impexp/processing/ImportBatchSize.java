package de.metas.impexp.processing;

import de.metas.organization.OrgId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;

/**
 * The number of import rows per background batch, from the sysconfig {@code Import.BatchSize} (default 1000).
 */
@UtilityClass
public class ImportBatchSize
{
	private static final String SYSCONFIG_BatchSize = "Import.BatchSize";
	private static final int DEFAULT_BatchSize = 1000;

	public static QueryLimit get(@NonNull final ClientId clientId)
	{
		final int batchSize = Services.get(ISysConfigBL.class).getIntValue(SYSCONFIG_BatchSize, -1, clientId.getRepoId(), OrgId.ANY.getRepoId());
		return QueryLimit.ofInt(batchSize > 0 ? batchSize : DEFAULT_BatchSize);
	}
}
