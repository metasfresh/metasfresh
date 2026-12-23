package org.compiere.process;

import de.metas.impexp.DataImportService;
import de.metas.impexp.processing.IImportProcess;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * An {@link AbstractImportJavaProcess} that does not import in the calling thread:
 * the import runs in the background, in batches of {@link DataImportService#getImportBatchSize} rows.
 */
public abstract class AbstractBatchImportJavaProcess<ImportRecordType> extends AbstractImportJavaProcess<ImportRecordType>
{
	private final SpringContextHolder.Lazy<DataImportService> dataImportServiceHolder = SpringContextHolder.lazyBean(DataImportService.class);

	protected AbstractBatchImportJavaProcess(@NonNull final Class<ImportRecordType> importRecordClass)
	{
		super(importRecordClass);
	}

	@Override
	protected final void customizeImportProcess(@NonNull final IImportProcess<ImportRecordType> importProcess)
	{
		importProcess.async(true);
		importProcess.limit(dataImportServiceHolder.get().getImportBatchSize(getClientId()));
	}
}
