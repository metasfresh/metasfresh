package de.metas.cucumber.stepdefs.data_import;

import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.compiere.model.I_C_DataImport;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An import process that is started without a selection takes ALL open, active rows of the client from its import table (e.g. {@code I_Product}).
 * So a scenario must not find open rows of somebody else ({@link #assertNoOpenRows}), and must not leave its own ones behind ({@link #deleteOpenRows}).
 */
@UtilityClass
public class ImportStagingRows
{
	/** Fails if the client has rows that the next start of the import would take, in addition to those of the scenario. */
	public static void assertNoOpenRows(@NonNull final String importTableName)
	{
		final List<Integer> openRowIds = queryOpenRows(importTableName)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(ImportTableDescriptor.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.create()
				.listDistinct(keyColumnName(importTableName), Integer.class);
		assertThat(openRowIds)
				.as("%s of open, active %s rows left behind by somebody else: the import would take them, too. "
								+ "A scenario removes its own rows at its end; rows of an aborted test run have to be deleted by hand",
						keyColumnName(importTableName), importTableName)
				.isEmpty();
	}

	/** Deletes those of the given rows that are not imported; an imported row is never taken again. */
	static void deleteOpenRows(@NonNull final String importTableName, @NonNull final Collection<Integer> importRecordIds)
	{
		deleteOpenRows(importTableName, keyColumnName(importTableName), importRecordIds);
	}

	/** Same as {@link #deleteOpenRows(String, Collection)}, for the rows that were loaded with the given data import configs ({@code C_DataImport_ID}). */
	public static void deleteOpenRowsOfDataImports(@NonNull final String importTableName, @NonNull final Collection<Integer> dataImportIds)
	{
		deleteOpenRows(importTableName, I_C_DataImport.COLUMNNAME_C_DataImport_ID, dataImportIds);
	}

	private static void deleteOpenRows(@NonNull final String importTableName, @NonNull final String columnName, @NonNull final Collection<Integer> values)
	{
		if (values.isEmpty())
		{
			return;
		}
		queryOpenRows(importTableName)
				.addInArrayFilter(columnName, values.stream().distinct().collect(Collectors.toList()))
				.create()
				.deleteDirectly();
	}

	/** @return query for the rows that are not imported: new ones ({@code N}) and failed ones ({@code E}), which a start of the import takes again */
	private static IQueryBuilder<Object> queryOpenRows(@NonNull final String importTableName)
	{
		return Services.get(IQueryBL.class)
				.createQueryBuilderOutOfTrx(importTableName)
				.addNotEqualsFilter(ImportTableDescriptor.COLUMNNAME_I_IsImported, "Y");
	}

	private static String keyColumnName(@NonNull final String importTableName) {return importTableName + "_ID";}
}
