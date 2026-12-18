package de.metas.impexp.processing;

import de.metas.util.ISingletonService;

/**
 * {@link IImportProcess} factory.
 * 
 * @author tsa
 *
 */
public interface IImportProcessFactory extends ISingletonService
{
	/**
	 * Registers which {@link IImportProcess} shall be used for a given import table model.
	 * 
	 * @param modelImportClass import table model (e.g. I_I_BPartner).
	 * @param importProcessClass import process class to be used
	 */
	<ImportRecordType> void registerImportProcess(Class<ImportRecordType> modelImportClass, Class<? extends IImportProcess<ImportRecordType>> importProcessClass);

	void setDeleteImportDataProcessClass(Class<?> deleteImportDataProcessClass);

	<ImportRecordType> IImportProcess<ImportRecordType> newImportProcess(Class<ImportRecordType> modelImportClass);

	<ImportRecordType> IImportProcess<ImportRecordType> newImportProcessForTableName(String importTableName);

	/**
	 * @return true if the process class registered for the given import table is marked {@link ImportOnlyBatching}; asks the class, never creates a process
	 * @throws org.adempiere.exceptions.AdempiereException if no import process is registered for the table
	 */
	boolean isImportOnlyBatchingSupported(String importTableName);
}
