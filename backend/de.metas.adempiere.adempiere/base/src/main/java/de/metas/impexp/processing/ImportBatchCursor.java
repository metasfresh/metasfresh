package de.metas.impexp.processing;

import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

/**
 * Position after the last import record of the previous batch: records are processed ordered by
 * (AD_Org_ID, group value, import record ID), the next batch continues strictly after this cursor.
 */
@Value
public class ImportBatchCursor
{
	int adOrgId;
	/** {@code ""} stands for a NULL group value */
	@NonNull String groupValue;
	int importRecordId;

	public ImportBatchCursor(final int adOrgId, @NonNull final String groupValue, final int importRecordId)
	{
		if (importRecordId <= 0)
		{
			throw new AdempiereException("importRecordId must be > 0 but was " + importRecordId);
		}
		this.adOrgId = adOrgId;
		this.groupValue = groupValue;
		this.importRecordId = importRecordId;
	}
}
