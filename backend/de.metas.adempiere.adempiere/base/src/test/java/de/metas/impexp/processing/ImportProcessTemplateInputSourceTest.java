package de.metas.impexp.processing;

import com.google.common.collect.ImmutableSet;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.process.PInstanceId;
import lombok.NonNull;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.api.Params;
import org.adempiere.util.lang.IMutable;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_I_BPartner;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.sql.ResultSet;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The run state that arrives as process parameters reaches the SQL import source that {@link ImportProcessTemplate} creates.
 */
class ImportProcessTemplateInputSourceTest
{
	private static final PInstanceId SELECTION_ID = PInstanceId.ofRepoId(123);

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		SpringContextHolder.registerJUnitBean(DBFunctionsRepository.class, new DBFunctionsRepository()
		{
			@Override
			public DBFunctions retrieveByTableName(@NonNull final String tableName) {return DBFunctions.builder().tableName(tableName).build();}
		});
		final ImportTableDescriptorRepository importTableDescriptorRepo = Mockito.spy(new ImportTableDescriptorRepository());
		Mockito.doReturn(ImportTableDescriptor.builder()
						.tableName(I_I_BPartner.Table_Name)
						.keyColumnName(I_I_BPartner.COLUMNNAME_I_BPartner_ID)
						.build())
				.when(importTableDescriptorRepo).getByTableName(I_I_BPartner.Table_Name);
		SpringContextHolder.registerJUnitBean(ImportTableDescriptorRepository.class, importTableDescriptorRepo);
		SpringContextHolder.registerJUnitBean(ImportRecordsAsyncExecutor.class, Mockito.mock(ImportRecordsAsyncExecutor.class));
	}

	private static TestImportProcess newProcess(@NonNull final Params params)
	{
		final TestImportProcess process = new TestImportProcess();
		process.setCtx(Env.getCtx());
		process.clientId(ClientId.METASFRESH);
		process.setParameters(params);
		return process;
	}

	private static Params mainSelectionParams()
	{
		return Params.builder().value(IImportProcess.PARAM_Selection_ID, SELECTION_ID.getRepoId()).build();
	}

	@Test
	void runParams_reachTheSqlSource()
	{
		final TestImportProcess process = newProcess(ImportRunParams.builder()
				.importOnly(true)
				.batchCursor(new ImportBatchCursor(1000003, "P1", 42))
				.excludedRecordIds(ImmutableSet.of(11, 12))
				.build()
				.toParams(mainSelectionParams()));

		final SqlImportSource<I_I_BPartner> source = (SqlImportSource<I_I_BPartner>)process.createInputSource(QueryLimit.ofInt(10));

		assertThat(source.isImportOnly()).isTrue();
		assertThat(source.getBatchCursor()).isEqualTo(new ImportBatchCursor(1000003, "P1", 42));
		assertThat(source.getExcludedRecordIds()).containsExactlyInAnyOrder(11, 12);
		assertThat(source.getLimit()).isEqualTo(QueryLimit.ofInt(10));
		assertThat(source.getBatchGroupColumnName()).isEqualTo(I_I_BPartner.COLUMNNAME_BPValue);
		assertThat(source.getMainSelectionId()).isEqualTo(SELECTION_ID);
	}

	@Test
	void noRunParams_firstBatchOfANewRun()
	{
		final TestImportProcess process = newProcess(mainSelectionParams());

		final SqlImportSource<I_I_BPartner> source = (SqlImportSource<I_I_BPartner>)process.createInputSource(QueryLimit.ofInt(10));

		assertThat(source.isImportOnly()).isFalse();
		assertThat(source.getBatchCursor()).isNull();
		assertThat(source.getExcludedRecordIds()).isEmpty();
		assertThat(source.getMainSelectionId()).isEqualTo(SELECTION_ID);
	}

	private static class TestImportProcess extends ImportProcessTemplate<I_I_BPartner, Integer>
	{
		@Override
		public Class<I_I_BPartner> getImportModelClass() {return I_I_BPartner.class;}

		@Override
		public String getImportTableName() {return I_I_BPartner.Table_Name;}

		@Override
		protected String getTargetTableName() {return "C_BPartner";}

		@Override
		protected String getImportOrderBySql() {return I_I_BPartner.COLUMNNAME_I_BPartner_ID;}

		@Nullable
		@Override
		protected String getBatchGroupColumnNameOrNull() {return I_I_BPartner.COLUMNNAME_BPValue;}

		@Override
		protected void updateAndValidateImportRecordsImpl() {throw new UnsupportedOperationException();}

		@Override
		protected Integer extractImportGroupKey(final I_I_BPartner importRecord) {throw new UnsupportedOperationException();}

		@Override
		protected ImportGroupResult importRecords(final Integer groupKey, final List<I_I_BPartner> importRecords, final IMutable<Object> stateHolder) {throw new UnsupportedOperationException();}

		@Override
		protected void markImported(final I_I_BPartner importRecord) {throw new UnsupportedOperationException();}

		@Override
		public I_I_BPartner retrieveImportRecord(final Properties ctx, final ResultSet rs) {throw new UnsupportedOperationException();}
	}
}
