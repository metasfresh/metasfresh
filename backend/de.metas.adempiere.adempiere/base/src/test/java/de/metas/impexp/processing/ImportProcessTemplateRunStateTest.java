package de.metas.impexp.processing;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.error.AdIssueId;
import de.metas.error.IErrorManager;
import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.DataImportService;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.ImportRecordsRequest;
import de.metas.impexp.MockedImportRecordsAsyncExecutor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.process.PInstanceId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.api.Params;
import org.adempiere.util.lang.IMutable;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_I_BPartner;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Run states of {@link ImportProcessTemplate}: the validate-once start, import-only batches with their failure handling, and the
 * validate-per-batch chain. The import source is an in-memory fake, so the template logic is tested without SQL.
 */
class ImportProcessTemplateRunStateTest
{
	private static final QueryLimit BATCH_SIZE = QueryLimit.ofInt(3);

	private IErrorManager errorManager;
	private MockedImportRecordsAsyncExecutor asyncExecutor;
	private boolean schedulingFails;
	private FakeImportSource source;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		errorManager = Mockito.mock(IErrorManager.class);
		Mockito.when(errorManager.createIssue(any(Throwable.class))).thenReturn(AdIssueId.ofRepoId(1));
		Services.registerService(IErrorManager.class, errorManager);

		SpringContextHolder.registerJUnitBean(DBFunctionsRepository.class, new DBFunctionsRepository()
		{
			@Override
			public DBFunctions retrieveByTableName(@NonNull final String tableName) {return DBFunctions.builder().tableName(tableName).build();}
		});
		SpringContextHolder.registerJUnitBean(ImportTableDescriptorRepository.class, new ImportTableDescriptorRepository());
		asyncExecutor = new MockedImportRecordsAsyncExecutor();
		schedulingFails = false;
		SpringContextHolder.registerJUnitBean(ImportRecordsAsyncExecutor.class, request -> {
			if (schedulingFails)
			{
				throw new AdempiereException("Simulated scheduling error");
			}
			return asyncExecutor.schedule(request);
		});
	}

	private void givenOpenRows(final int count)
	{
		source = new FakeImportSource();
		for (int i = 1; i <= count; i++)
		{
			final I_I_BPartner record = newInstance(I_I_BPartner.class);
			record.setBPValue("V" + i);
			saveRecord(record);
			source.addOpenRow(record);
		}
	}

	/** @return the ID of the n-th row (1-based) created by {@link #givenOpenRows(int)} */
	private int id(final int rowNo) {return source.rowIds.get(rowNo - 1);}

	private Integer[] ids(final int... rowNos) {return java.util.Arrays.stream(rowNos).mapToObj(this::id).toArray(Integer[]::new);}

	private void givenSchedulingFails() {schedulingFails = true;}

	private TestImportProcess newProcess(final boolean importOnlyBatchingSupported)
	{
		final TestImportProcess process = new TestImportProcess(source, importOnlyBatchingSupported);
		process.setCtx(Env.getCtx());
		process.clientId(ClientId.METASFRESH);
		return process;
	}

	private static ImportRunParams runParams(@NonNull final ImportRecordsRequest request) {return ImportRunParams.ofParams(request.toParams());}

	private ImportRecordsRequest scheduledRequest(@SuppressWarnings("SameParameterValue") final int index)
	{
		assertThat(index).isZero();
		return asyncExecutor.getSingleScheduledRequest();
	}

	@Nested
	class ImportOnlyStart
	{
		@Test
		void validatesWholeSelectionOnce_andSchedulesFirstImportOnlyBatch()
		{
			givenOpenRows(5);
			final TestImportProcess process = newProcess(true);
			process.async(true).limit(BATCH_SIZE);

			final ImportProcessResult result = process.run();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(process.createdSourceLimits).containsExactly(QueryLimit.NO_LIMIT);
			assertThat(source.clearErrorsCalls).isEqualTo(1);
			assertThat(source.resetStandardColumnsCalls).isEqualTo(1);
			assertThat(process.validationCalls).isEqualTo(1);
			assertThat(source.importedIds()).isEmpty();

			asyncExecutor.assertOneCall();
			final ImportRecordsRequest request = scheduledRequest(0);
			assertThat(runParams(request).isImportOnly()).isTrue();
			assertThat(runParams(request).getBatchCursor()).isNull();
			assertThat(runParams(request).getRunTotals()).isEqualTo(ImportRunTotals.ZERO);
			assertThat(request.getLimit()).isEqualTo(BATCH_SIZE);
			// a selection of its own (e.g. of a REST upload) is narrowed to its rows that are not imported at the start, too:
			// a selected row that is inactive at the start (so not validated) and re-activated later must not be imported by this run
			assertThat(source.runSelectionCalls).isEqualTo(1);
			assertThat(request.getSelectionId()).isEqualTo(FakeImportSource.RUN_SELECTION_ID);
		}

		/**
		 * The WebUI start has no selection: the main selection is every row of the client. The batches must import only the rows that
		 * existed when the start began to validate, not the rows that become open or active later (during the validation or while the run is running).
		 */
		@Test
		void withoutMainSelection_schedulesTheBatchesOnASelectionTakenAfterTheResetAndBeforeTheValidation()
		{
			givenOpenRows(5);
			source.mainSelectionId = null;
			final TestImportProcess process = newProcess(true);
			process.async(true).limit(BATCH_SIZE);

			process.run();

			assertThat(source.runSelectionCalls).isEqualTo(1);
			assertThat(source.runSelectionResetCallsBefore).as("the selection is taken after the reset").isEqualTo(1);
			assertThat(source.runSelectionValidationCallsBefore).as("the selection is taken before the validation").isZero();
			asyncExecutor.assertOneCall();
			assertThat(scheduledRequest(0).getSelectionId()).isEqualTo(FakeImportSource.RUN_SELECTION_ID);
		}

		@Test
		void validateOnly_schedulesNothing()
		{
			givenOpenRows(5);
			final TestImportProcess process = newProcess(true);
			process.async(true).limit(BATCH_SIZE).validateOnly(true);

			final ImportProcessResult result = process.run();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.SINGLE_PASS);
			assertThat(process.validationCalls).isEqualTo(1);
			asyncExecutor.assertNoCalls();
			assertThat(source.runSelectionCalls).as("nothing is imported, so no rows are pinned").isZero();
		}
	}

	@Nested
	class ImportOnlyBatch
	{
		private TestImportProcess newBatchProcess(@Nullable final ImportBatchCursor cursor, @NonNull final ImportRunTotals totals)
		{
			final TestImportProcess process = newProcess(true);
			process.validateAndImport(ImportRecordsRequest.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.clientId(ClientId.METASFRESH)
					.selectionId(FakeImportSource.MAIN_SELECTION_ID)
					.limit(BATCH_SIZE)
					.additionalParameters(ImportRunParams.builder()
							.importOnly(true)
							.batchCursor(cursor)
							.runTotals(totals)
							.build()
							.toParams(Params.EMPTY))
					.build());
			return process;
		}

		@Test
		void importsOneBatch_withoutValidation_andSchedulesTheNextFromTheCursorInMemory()
		{
			givenOpenRows(5);

			final TestImportProcess process = newBatchProcess(null, new ImportRunTotals(10, 4, 1, 0));
			final ImportProcessResult result = process.getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(source.importedIds()).containsExactly(ids(1, 2, 3));
			assertThat(process.validationCalls).isZero();
			assertThat(source.resetStandardColumnsCalls).isZero();
			assertThat(source.clearErrorsCalls).isZero();
			assertThat(process.afterImportCalls).isZero();
			assertThat(source.afterAllForMainSelectionCalls).isZero();
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(13, 7, 1, 0));

			asyncExecutor.assertOneCall();
			final ImportRecordsRequest request = scheduledRequest(0);
			assertThat(runParams(request).isImportOnly()).isTrue();
			assertThat(runParams(request).getBatchCursor()).isEqualTo(new ImportBatchCursor(0, "V3", id(3)));
			assertThat(runParams(request).getRunTotals()).isEqualTo(new ImportRunTotals(13, 7, 1, 0));
		}

		@Test
		void emptyBatch_finishesTheRun_once()
		{
			givenOpenRows(3);
			source.markError(id(1));
			source.markImported(id(2));
			source.markImported(id(3));

			final TestImportProcess process = newBatchProcess(new ImportBatchCursor(0, "V3", id(3)), new ImportRunTotals(2, 2, 0, 0));
			final ImportProcessResult result = process.getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_FINISHED);
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(2, 2, 0, 0));
			assertThat(result.getCountFailedImportRecordsInRun()).isEqualTo(1);
			assertThat(process.afterImportCalls).isEqualTo(1);
			assertThat(source.afterAllForMainSelectionCalls).isEqualTo(1);
			asyncExecutor.assertNoCalls();
		}

		@Test
		void failingEndOfRun_stopsTheRun()
		{
			givenOpenRows(3);
			source.markImported(id(1));
			source.markImported(id(2));
			source.markImported(id(3));
			source.failAfterAllForMainSelection = true;

			final ImportProcessResult result = newBatchProcess(new ImportBatchCursor(0, "V3", id(3)), new ImportRunTotals(3, 3, 0, 0)).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_STOPPED);
			assertThat(result.getRunStopError()).contains("Simulated after-all error");
			assertThat(result.getCountOpenImportRecordsInRun()).isZero();
			asyncExecutor.assertNoCalls();
		}

		@Test
		void selectionFailingOnce_isRetried_andTheBatchIsImported()
		{
			givenOpenRows(5);
			source.failingSelectionAttempts = 1;

			final TestImportProcess process = newBatchProcess(null, ImportRunTotals.ZERO);

			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(source.selectionAttempts).isEqualTo(2);
			assertThat(process.pauses).containsExactly(Duration.ofSeconds(5));
			assertThat(source.importedIds()).containsExactly(ids(1, 2, 3));
			asyncExecutor.assertOneCall();
		}

		@Test
		void selectionFailingOnEveryAttempt_stopsTheRun_afterFourAttempts()
		{
			givenOpenRows(5);
			source.failingSelectionAttempts = Integer.MAX_VALUE;

			final TestImportProcess process = newBatchProcess(new ImportBatchCursor(0, "V1", id(1)), new ImportRunTotals(1, 1, 0, 0));
			final ImportProcessResult result = process.getResult();

			assertThat(source.selectionAttempts).isEqualTo(4);
			assertThat(process.pauses).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(30));
			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_STOPPED);
			assertThat(result.getRunStopError()).contains("Simulated selection error");
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(1, 1, 0, 0));
			assertThat(result.getCountOpenImportRecordsInRun()).isEqualTo(5);
			assertThat(result.getCountFailedImportRecordsInRun()).isZero();
			assertThat(process.afterImportCalls).isZero(); // a stopped run does not call afterImport()
			verify(errorManager, times(1)).createIssue(any(Throwable.class));
			asyncExecutor.assertNoCalls();
		}

		@Test
		void failingBatch_flagsItsRowsWithTheRealError_andTheRunContinues()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;

			final ImportProcessResult result = newBatchProcess(null, ImportRunTotals.ZERO).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(source.flaggingErrorMessages).containsExactly("Simulated database error");
			assertThat(source.errorIds()).containsExactly(ids(1, 2, 3));
			assertThat(result.getRunTotals()).isEqualTo(ImportRunTotals.ZERO);
			verify(errorManager, never()).createIssue(any(Throwable.class)); // the flagging writes the AD_Issue
			assertThat(runParams(scheduledRequest(0)).getBatchCursor()).isEqualTo(new ImportBatchCursor(0, "V3", id(3)));
		}

		@Test
		void flaggingFailingOnce_isRetriedWithGenericMessage()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;
			source.failingFlaggingCalls = 1;

			final ImportProcessResult result = newBatchProcess(null, ImportRunTotals.ZERO).getResult();

			assertThat(source.flaggingErrorMessages).containsExactly("Simulated database error", "Batch import failed, details in AD_Issue");
			assertThat(source.errorIds()).containsExactly(ids(1, 2, 3));
			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(result.getRunTotals().getCountUnflaggedRows()).isZero();
		}

		@Test
		void flaggingFailingTwice_leavesTheRowsOpen_countsThem_andTheCursorMovesPastThem()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;
			source.failingFlaggingCalls = 2;

			final ImportProcessResult result = newBatchProcess(null, new ImportRunTotals(1, 1, 0, 0)).getResult();

			assertThat(source.flaggingErrorMessages).hasSize(2);
			assertThat(source.errorIds()).isEmpty();
			verify(errorManager, times(1)).createIssue(any(Throwable.class));
			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(1, 1, 0, 3));
			assertThat(runParams(scheduledRequest(0)).getBatchCursor()).isEqualTo(new ImportBatchCursor(0, "V3", id(3)));
			assertThat(runParams(scheduledRequest(0)).getRunTotals()).isEqualTo(new ImportRunTotals(1, 1, 0, 3));
		}

		@Test
		void flaggingFailingTwice_andCountingFailing_countsAllRowsOfTheBatch()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;
			source.failingFlaggingCalls = 2;
			source.failRetrieveOpenIdsOfBatch = true;

			final ImportProcessResult result = newBatchProcess(null, ImportRunTotals.ZERO).getResult();

			assertThat(result.getRunTotals().getCountUnflaggedRows()).isEqualTo(3);
		}

		@Test
		void schedulingFailing_stopsTheRun_withTheTotalsIncludingThisBatch()
		{
			givenOpenRows(5);
			givenSchedulingFails();

			final ImportProcessResult result = newBatchProcess(null, ImportRunTotals.ZERO).getResult();

			assertThat(source.importedIds()).containsExactly(ids(1, 2, 3));
			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_STOPPED);
			assertThat(result.getRunStopError()).contains("Simulated scheduling error");
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(3, 3, 0, 0));
			assertThat(result.getCountOpenImportRecordsInRun()).isEqualTo(2);
		}
	}

	@Nested
	class ValidatePerBatchChain
	{
		private TestImportProcess newBatchProcess(@NonNull final ImportRunTotals totals, @NonNull final ImmutableSet<Integer> excludedIds, final boolean validateOnly)
		{
			final TestImportProcess process = newProcess(false);
			process.validateOnly(validateOnly);
			process.validateAndImport(ImportRecordsRequest.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.clientId(ClientId.METASFRESH)
					.selectionId(FakeImportSource.MAIN_SELECTION_ID)
					.limit(BATCH_SIZE)
					.additionalParameters(ImportRunParams.builder()
							.runTotals(totals)
							.excludedRecordIds(excludedIds)
							.build()
							.toParams(Params.EMPTY))
					.build());
			return process;
		}

		@Test
		void start_doesNotValidate_andSchedulesTheFirstBatch()
		{
			givenOpenRows(5);
			final TestImportProcess process = newProcess(false);
			process.async(true).limit(BATCH_SIZE);

			final ImportProcessResult result = process.run();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(process.validationCalls).isZero();
			assertThat(source.clearErrorsCalls).isEqualTo(1);
			asyncExecutor.assertOneCall();
			assertThat(runParams(scheduledRequest(0)).isImportOnly()).isFalse();
			assertThat(runParams(scheduledRequest(0)).getRunTotals()).isEqualTo(ImportRunTotals.ZERO);
		}

		@Test
		void batchWithValidationErrors_continues_andErrorsAreNotCleared()
		{
			givenOpenRows(5);
			final TestImportProcess process = newProcess(false);
			process.failValidationOf(id(2));
			process.validateAndImport(ImportRecordsRequest.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.clientId(ClientId.METASFRESH)
					.selectionId(FakeImportSource.MAIN_SELECTION_ID)
					.limit(BATCH_SIZE)
					.build());
			final ImportProcessResult result = process.getResult();

			assertThat(process.validationCalls).isEqualTo(1);
			assertThat(source.resetStandardColumnsCalls).isEqualTo(1);
			assertThat(source.importedIds()).containsExactly(ids(1, 3));
			assertThat(source.errorIds()).containsExactly(ids(2));
			assertThat(source.clearErrorsCalls).isZero();
			assertThat(process.afterImportCalls).isEqualTo(1); // per batch, as before
			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(2, 2, 0, 0));
			assertThat(runParams(scheduledRequest(0)).isImportOnly()).isFalse();
		}

		@Test
		void batchWithOnlyValidationErrors_stillContinues()
		{
			givenOpenRows(2);
			final TestImportProcess process = newProcess(false);
			process.failValidationOf(id(1));
			process.failValidationOf(id(2));
			process.validateAndImport(ImportRecordsRequest.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.clientId(ClientId.METASFRESH)
					.selectionId(FakeImportSource.MAIN_SELECTION_ID)
					.limit(BATCH_SIZE)
					.build());

			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			asyncExecutor.assertOneCall();
		}

		@Test
		void batchWithoutProgress_finishes()
		{
			givenOpenRows(2);
			source.importNothing = true;

			final ImportProcessResult result = newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(), false).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_FINISHED);
			asyncExecutor.assertNoCalls();
		}

		@Test
		void emptyBatch_finishes()
		{
			givenOpenRows(2);
			source.markImported(id(1));
			source.markError(id(2));

			final ImportProcessResult result = newBatchProcess(new ImportRunTotals(1, 1, 0, 0), ImmutableSet.of(), false).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_FINISHED);
			assertThat(result.getRunTotals()).isEqualTo(new ImportRunTotals(1, 1, 0, 0));
			assertThat(result.getCountFailedImportRecordsInRun()).isEqualTo(1);
			asyncExecutor.assertNoCalls();
		}

		@Test
		void validateOnly_finishesAfterTheFirstBatch()
		{
			givenOpenRows(5);

			final ImportProcessResult result = newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(), true).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_FINISHED);
			assertThat(source.importedIds()).isEmpty();
			asyncExecutor.assertNoCalls();
		}

		@Test
		void flaggingFailingTwice_excludesTheOpenRowsFromTheNextBatches()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;
			source.failingFlaggingCalls = 2;

			final ImportProcessResult result = newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(99), false).getResult();

			assertThat(result.getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(result.getRunTotals().getCountUnflaggedRows()).isEqualTo(3);
			assertThat(runParams(scheduledRequest(0)).getExcludedRecordIds()).containsExactlyInAnyOrder(99, id(1), id(2), id(3));
			assertThat(runParams(scheduledRequest(0)).isImportOnly()).isFalse();
		}

		@Test
		void flaggingFailingTwice_andRetrievingOpenIdsFailing_excludesAllRowsOfTheBatch()
		{
			givenOpenRows(5);
			source.failRetrieveRecordsToImport = true;
			source.failingFlaggingCalls = 2;
			source.failRetrieveOpenIdsOfBatch = true;

			final ImportProcessResult result = newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(), false).getResult();

			assertThat(runParams(scheduledRequest(0)).getExcludedRecordIds()).containsExactlyInAnyOrder(ids(1, 2, 3));
			assertThat(result.getRunTotals().getCountUnflaggedRows()).isEqualTo(3);
		}

		@Test
		void excludedRows_areNotSelected()
		{
			givenOpenRows(5);

			newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(id(1), id(2)), false);

			assertThat(source.importedIds()).containsExactly(ids(3, 4, 5));
		}

		@Test
		void selectionFailingOnEveryAttempt_stopsTheRun()
		{
			givenOpenRows(5);
			source.failingSelectionAttempts = Integer.MAX_VALUE;

			final TestImportProcess process = newBatchProcess(ImportRunTotals.ZERO, ImmutableSet.of(), false);

			assertThat(source.selectionAttempts).isEqualTo(4);
			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.CHAIN_STOPPED);
			asyncExecutor.assertNoCalls();
		}
	}

	/**
	 * A REST background upload hands the import to a work package with the same request as a synchronous REST upload (no limit, no run state).
	 * Only the work package carries the async executor's marker, so only there a batching process starts a run of import-only batches.
	 */
	@Nested
	class StartWithoutLimit
	{
		private TestImportProcess runWithoutLimit(final boolean importOnlyBatchingSupported, final boolean inAsyncWorkpackage)
		{
			final DataImportService dataImportService = Mockito.mock(DataImportService.class);
			Mockito.when(dataImportService.getImportBatchSize(ClientId.METASFRESH)).thenReturn(BATCH_SIZE);
			SpringContextHolder.registerJUnitBean(DataImportService.class, dataImportService);

			final TestImportProcess process = newProcess(importOnlyBatchingSupported);
			process.validateAndImport(ImportRecordsRequest.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.clientId(ClientId.METASFRESH)
					.selectionId(FakeImportSource.MAIN_SELECTION_ID)
					.additionalParameters(inAsyncWorkpackage
							? Params.ofMap(ImmutableMap.<String, Object> of(ImportRecordsAsyncExecutor.PARAM_IsAsyncImportWorkpackage, true))
							: Params.EMPTY)
					.build());
			return process;
		}

		@Test
		void batchingProcess_inAsyncWorkpackage_validatesOnce_andSchedulesImportOnlyBatchesOfTheBatchSize()
		{
			givenOpenRows(5);

			final TestImportProcess process = runWithoutLimit(true, true);

			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.CHAIN_CONTINUES);
			assertThat(process.validationCalls).isEqualTo(1);
			assertThat(source.importedIds()).isEmpty();
			assertThat(process.createdSourceLimits).containsExactly(QueryLimit.NO_LIMIT);

			asyncExecutor.assertOneCall();
			final ImportRecordsRequest request = scheduledRequest(0);
			assertThat(runParams(request).isImportOnly()).isTrue();
			assertThat(runParams(request).getBatchCursor()).isNull();
			assertThat(request.getLimit()).isEqualTo(BATCH_SIZE);
			assertThat(request.getSelectionId()).isEqualTo(FakeImportSource.RUN_SELECTION_ID);
		}

		@Test
		void batchingProcess_synchronousCall_importsEverythingNow()
		{
			givenOpenRows(5);

			final TestImportProcess process = runWithoutLimit(true, false);

			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.SINGLE_PASS);
			assertThat(source.importedIds()).containsExactly(ids(1, 2, 3, 4, 5));
			assertThat(process.validationCalls).isEqualTo(1);
			asyncExecutor.assertNoCalls();
		}

		@Test
		void nonBatchingProcess_inAsyncWorkpackage_importsEverythingNow()
		{
			givenOpenRows(5);

			final TestImportProcess process = runWithoutLimit(false, true);

			assertThat(process.getResult().getRunState()).isEqualTo(ImportRunState.SINGLE_PASS);
			assertThat(source.importedIds()).containsExactly(ids(1, 2, 3, 4, 5));
			asyncExecutor.assertNoCalls();
		}
	}

	@Test
	void singlePass_unchanged()
	{
		givenOpenRows(5);
		final TestImportProcess process = newProcess(true);

		final ImportProcessResult result = process.run();

		assertThat(result.getRunState()).isEqualTo(ImportRunState.SINGLE_PASS);
		assertThat(source.importedIds()).containsExactly(ids(1, 2, 3, 4, 5));
		assertThat(process.validationCalls).isEqualTo(1);
		assertThat(process.afterImportCalls).isEqualTo(1);
		assertThat(source.selectionAttempts).isZero(); // single pass does not select a batch
		asyncExecutor.assertNoCalls();
	}

	//
	//
	//

	private static class TestImportProcess extends ImportProcessTemplate<I_I_BPartner, Integer>
	{
		private final FakeImportSource source;
		private final boolean importOnlyBatchingSupported;
		private final List<QueryLimit> createdSourceLimits = new ArrayList<>();
		private final List<Duration> pauses = new ArrayList<>();
		private final Set<Integer> idsFailingValidation = new java.util.HashSet<>();
		private int validationCalls = 0;
		private int afterImportCalls = 0;
		private ImportProcessResult result;

		private TestImportProcess(@NonNull final FakeImportSource source, final boolean importOnlyBatchingSupported)
		{
			this.source = source;
			this.importOnlyBatchingSupported = importOnlyBatchingSupported;
			source.process = this;
		}

		void failValidationOf(final int id) {idsFailingValidation.add(id);}

		@Override
		public ImportProcessResult validateAndImport(@NonNull final ImportRecordsRequest request)
		{
			// what the SQL source gets from the process, the fake gets from the request
			source.cursor = runParams(request).getBatchCursor();
			source.excludedIds = runParams(request).getExcludedRecordIds();
			result = super.validateAndImport(request);
			return result;
		}

		ImportProcessResult getResult() {return result;}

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
		protected String getBatchGroupColumnNameOrNull() {return importOnlyBatchingSupported ? I_I_BPartner.COLUMNNAME_BPValue : null;}

		@Override
		protected ImportSource<I_I_BPartner> createInputSource(@NonNull final QueryLimit limit)
		{
			createdSourceLimits.add(limit);
			source.limit = limit;
			return source;
		}

		@Override
		protected void pauseBeforeBatchSelectionRetry(@NonNull final Duration pause) {pauses.add(pause);}

		@Override
		protected void updateAndValidateImportRecordsImpl()
		{
			validationCalls++;
			idsFailingValidation.stream().filter(source::isInBatch).forEach(source::markError);
		}

		@Override
		protected Integer extractImportGroupKey(final I_I_BPartner importRecord) {return importRecord.getI_BPartner_ID();}

		@Override
		protected ImportGroupResult importRecords(final Integer groupKey, final List<I_I_BPartner> importRecords, final IMutable<Object> stateHolder)
		{
			return ImportGroupResult.countInserted(importRecords.size());
		}

		@Override
		protected void markImported(final I_I_BPartner importRecord) {source.markImported(importRecord.getI_BPartner_ID());}

		@Override
		protected void afterImport() {afterImportCalls++;}

		@Override
		public I_I_BPartner retrieveImportRecord(final Properties ctx, final ResultSet rs) {throw new UnsupportedOperationException();}
	}

	/**
	 * Rows in key order = ID order; status 'N' (open), 'Y' or 'E'. The batch is chosen at {@link #getSelection()} like the SQL source does it.
	 */
	private static class FakeImportSource implements ImportSource<I_I_BPartner>
	{
		static final PInstanceId MAIN_SELECTION_ID = PInstanceId.ofRepoId(123);
		static final PInstanceId RUN_SELECTION_ID = PInstanceId.ofRepoId(456);

		@Nullable PInstanceId mainSelectionId = MAIN_SELECTION_ID;
		@Nullable TestImportProcess process; // to record the validations done before the run selection
		int runSelectionCalls = 0;
		int runSelectionValidationCallsBefore = -1;
		int runSelectionResetCallsBefore = -1;

		private final Map<Integer, I_I_BPartner> records = new LinkedHashMap<>();
		private final Map<Integer, String> status = new LinkedHashMap<>();

		// set by the process
		QueryLimit limit = QueryLimit.NO_LIMIT;
		@Nullable ImportBatchCursor cursor;
		Set<Integer> excludedIds = ImmutableSet.of();

		// failures
		int failingSelectionAttempts = 0;
		int failingFlaggingCalls = 0;
		boolean failRetrieveRecordsToImport;
		boolean failRetrieveOpenIdsOfBatch;
		boolean failAfterAllForMainSelection;
		boolean importNothing;

		// recorded
		int selectionAttempts = 0;
		int clearErrorsCalls = 0;
		int resetStandardColumnsCalls = 0;
		int afterAllForMainSelectionCalls = 0;
		final List<String> flaggingErrorMessages = new ArrayList<>();

		@Nullable private ImmutableList<Integer> batchIds; // lazy

		final List<Integer> rowIds = new ArrayList<>();

		void addOpenRow(final I_I_BPartner record)
		{
			rowIds.add(record.getI_BPartner_ID());
			records.put(record.getI_BPartner_ID(), record);
			status.put(record.getI_BPartner_ID(), "N");
		}

		void markImported(final int id) {status.put(id, "Y");}

		void markError(final int id) {status.put(id, "E");}

		boolean isInBatch(final int id) {return batchIds != null && batchIds.contains(id);}

		List<Integer> importedIds() {return idsWithStatus("Y");}

		List<Integer> errorIds() {return idsWithStatus("E");}

		private List<Integer> idsWithStatus(final String s) {return status.entrySet().stream().filter(e -> s.equals(e.getValue())).map(Map.Entry::getKey).collect(Collectors.toList());}

		private boolean isOpen(final int id) {return "N".equals(status.get(id));}

		@Override
		public ImportRecordsSelection getSelection()
		{
			if (batchIds == null)
			{
				selectionAttempts++;
				if (selectionAttempts <= failingSelectionAttempts)
				{
					throw new AdempiereException("Simulated selection error");
				}
				batchIds = status.keySet().stream()
						.filter(this::isOpen)
						.filter(id -> !excludedIds.contains(id))
						.filter(id -> cursor == null || id > cursor.getImportRecordId())
						.limit(limit.isLimited() ? limit.toInt() : Integer.MAX_VALUE)
						.collect(ImmutableList.toImmutableList());
			}
			return ImportRecordsSelection.builder()
					.importTableName(I_I_BPartner.Table_Name)
					.importKeyColumnName(I_I_BPartner.COLUMNNAME_I_BPartner_ID)
					.clientId(ClientId.METASFRESH)
					.selectionId(MAIN_SELECTION_ID)
					.empty(batchIds.isEmpty())
					.build();
		}

		private ImmutableList<Integer> batchIds()
		{
			getSelection();
			return batchIds;
		}

		@Override
		public Optional<ImportBatchCursor> getBatchEndCursor()
		{
			final ImmutableList<Integer> ids = batchIds();
			if (ids.isEmpty())
			{
				return Optional.empty();
			}
			final int lastId = ids.get(ids.size() - 1);
			return Optional.of(new ImportBatchCursor(0, records.get(lastId).getBPValue(), lastId));
		}

		@Override
		public Set<Integer> getBatchRecordIds() {return ImmutableSet.copyOf(batchIds());}

		@Override
		public boolean isEmpty() {return status.values().stream().noneMatch("N"::equals);}

		@Override
		public String getTableName() {return I_I_BPartner.Table_Name;}

		@Override
		public String getKeyColumnName() {return I_I_BPartner.COLUMNNAME_I_BPartner_ID;}

		@Override
		public int deleteImportedRecordsOfMainSelection() {return 0;}

		@Override
		public int deleteImportRecords(@NonNull final ImportDataDeleteRequest request) {return 0;}

		@Override
		public void clearErrorsForMainSelection() {clearErrorsCalls++;}

		@Override
		public void resetStandardColumns() {resetStandardColumnsCalls++;}

		@Override
		public Iterator<I_I_BPartner> retrieveRecordsToImport()
		{
			if (failRetrieveRecordsToImport)
			{
				throw new AdempiereException("Simulated database error");
			}
			if (importNothing)
			{
				return ImmutableList.<I_I_BPartner>of().iterator();
			}
			final List<Integer> ids = batchIds != null ? batchIds : ImmutableList.copyOf(status.keySet()); // single pass: whole selection
			return ids.stream().filter(this::isOpen).map(records::get).collect(Collectors.toList()).iterator();
		}

		@Override
		public void runSQLAfterRowImport(final I_I_BPartner importRecord) {}

		@Override
		public void runSQLAfterAllImport() {}

		@Override
		public void runSQLAfterAllImportForMainSelection()
		{
			afterAllForMainSelectionCalls++;
			if (failAfterAllForMainSelection)
			{
				throw new AdempiereException("Simulated after-all error");
			}
		}

		@Override
		public PInstanceId getMainSelectionId() {return mainSelectionId;}

		@Override
		public PInstanceId createSelectionOfNotImportedRecordsInMainSelection()
		{
			runSelectionCalls++;
			runSelectionValidationCallsBefore = process != null ? process.validationCalls : -1;
			runSelectionResetCallsBefore = resetStandardColumnsCalls;
			return RUN_SELECTION_ID;
		}

		@Override
		public ActualImportRecordsResult.Error markAsError(@NonNull final Set<Integer> importRecordIds, @NonNull final Throwable exception)
		{
			importRecordIds.forEach(this::markError);
			return ActualImportRecordsResult.Error.builder().message(exception.getMessage()).adIssueId(AdIssueId.ofRepoId(1)).build();
		}

		@Override
		public void markNotImportedRecordsOfBatchAsError(@NonNull final Throwable exception)
		{
			flaggingErrorMessages.add(AdempiereException.extractMessage(exception));
			if (flaggingErrorMessages.size() <= failingFlaggingCalls)
			{
				throw new AdempiereException("Simulated flagging error");
			}
			batchIds().stream().filter(this::isOpen).forEach(this::markError);
		}

		@Override
		public Set<Integer> retrieveOpenRecordIdsInBatchSelection()
		{
			if (failRetrieveOpenIdsOfBatch)
			{
				throw new AdempiereException("Simulated error retrieving open IDs");
			}
			return batchIds().stream().filter(this::isOpen).collect(ImmutableSet.toImmutableSet());
		}

		@Override
		public int countOpenRecordsInBatchSelection() {return (int)batchIds().stream().filter(this::isOpen).count();}

		@Override
		public int countImportedRecordsInBatchSelection() {return (int)batchIds().stream().filter(id -> "Y".equals(status.get(id))).count();}

		@Override
		public int countErrorRecordsInMainSelection() {return errorIds().size();}

		@Override
		public int countOpenRecordsInMainSelection() {return idsWithStatus("N").size();}
	}
}
