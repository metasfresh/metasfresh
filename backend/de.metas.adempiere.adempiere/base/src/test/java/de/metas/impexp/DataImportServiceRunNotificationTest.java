package de.metas.impexp;

import de.metas.impexp.config.DataImportConfigRepository;
import de.metas.impexp.format.ImpFormatRepository;
import de.metas.impexp.processing.IImportProcess;
import de.metas.impexp.processing.IImportProcessFactory;
import de.metas.impexp.processing.ImportProcessResult;
import de.metas.impexp.processing.ImportRunTotals;
import de.metas.notification.INotificationBL;
import de.metas.notification.UserNotificationRequest;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_I_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * The end-of-run notification of {@link DataImportService#validateAndImportRecordsNow(ImportRecordsRequest)} by run state,
 * and {@link DataImportService#isImportOnlyBatchingSupported(String)}.
 */
public class DataImportServiceRunNotificationTest
{
	private static final String MSG_Finished = "org.adempiere.impexp.async.Event_ImportRunFinished";
	private static final String MSG_FinishedUnflagged = "org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged";
	private static final String MSG_Stopped = "org.adempiere.impexp.async.Event_ImportRunStopped";
	private static final String MSG_RecordsImported = "org.adempiere.impexp.async.Event_RecordsImported";

	private INotificationBL notificationBL;
	private IImportProcess<?> importProcess;
	private IImportProcessFactory importProcessFactory;
	private DataImportService dataImportService;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		notificationBL = Mockito.mock(INotificationBL.class);
		Services.registerService(INotificationBL.class, notificationBL);

		final IADTableDAO tableDAO = Mockito.mock(IADTableDAO.class);
		Mockito.when(tableDAO.retrieveWindowName(any(), anyString())).thenReturn("Product");
		Services.registerService(IADTableDAO.class, tableDAO);

		importProcess = Mockito.mock(IImportProcess.class);
		importProcessFactory = Mockito.mock(IImportProcessFactory.class);
		Mockito.doReturn(importProcess).when(importProcessFactory).newImportProcessForTableName(I_I_Product.Table_Name);
		Services.registerService(IImportProcessFactory.class, importProcessFactory);

		dataImportService = new DataImportService(
				Mockito.mock(DataImportConfigRepository.class),
				Mockito.mock(ImpFormatRepository.class),
				Mockito.mock(DataImportRunsService.class),
				Mockito.mock(InsertIntoImportTableService.class),
				Optional.empty(),
				Optional.of(() -> { /* database reachable */ }));
	}

	private ImportProcessResult.ImportProcessResultCollector newCollector()
	{
		return ImportProcessResult.newCollector("M_Product").importTableName(I_I_Product.Table_Name);
	}

	private UserNotificationRequest runAndCaptureNotification(final ImportProcessResult result)
	{
		Mockito.doReturn(result).when(importProcess).validateAndImport(any());
		dataImportService.validateAndImportRecordsNow(ImportRecordsRequest.builder()
				.importTableName(I_I_Product.Table_Name)
				.notifyUserId(UserId.ofRepoId(100))
				.build());

		final ArgumentCaptor<UserNotificationRequest> captor = ArgumentCaptor.forClass(UserNotificationRequest.class);
		Mockito.verify(notificationBL, Mockito.times(1)).send(captor.capture());
		return captor.getValue();
	}

	@Test
	void singlePass_sendsTheUnchangedMessage()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.addInsertsIntoTargetTable(3);
		collector.addUpdatesIntoTargetTable(2);

		final UserNotificationRequest request = runAndCaptureNotification(collector.toResult());

		assertThat(request.getContentADMessage().toAD_Message()).isEqualTo(MSG_RecordsImported);
		assertThat(request.getContentADMessageParams()).containsExactly("3", "2", "Product");
	}

	@Test
	void chainFinished_sendsOneFinishedMessage()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.chainFinished(new ImportRunTotals(11, 7, 2, 0), 4);

		final UserNotificationRequest request = runAndCaptureNotification(collector.toResult());

		assertThat(request.getContentADMessage().toAD_Message()).isEqualTo(MSG_Finished);
		assertThat(request.getContentADMessageParams()).containsExactly("11", "4", "7", "2", "Product");
	}

	@Test
	void chainFinished_failedCountUnknown_showsQuestionMark()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.chainFinished(new ImportRunTotals(11, 7, 2, 0), -1);

		final UserNotificationRequest request = runAndCaptureNotification(collector.toResult());

		assertThat(request.getContentADMessageParams()).containsExactly("11", "?", "7", "2", "Product");
	}

	@Test
	void chainFinished_withUnflaggedRows_sendsTheUnflaggedMessage()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.chainFinished(new ImportRunTotals(6, 6, 0, 3), 0);

		final UserNotificationRequest request = runAndCaptureNotification(collector.toResult());

		assertThat(request.getContentADMessage().toAD_Message()).isEqualTo(MSG_FinishedUnflagged);
		assertThat(request.getContentADMessageParams()).containsExactly("6", "0", "6", "0", "Product", "3");
	}

	@Test
	void chainStopped_sendsTheStopMessageWithErrorAndOpenRows()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.chainStopped(new ImportRunTotals(3, 3, 0, 0), 0, 6, "Simulated selection error in batch 2");

		final UserNotificationRequest request = runAndCaptureNotification(collector.toResult());

		assertThat(request.getContentADMessage().toAD_Message()).isEqualTo(MSG_Stopped);
		assertThat(request.getContentADMessageParams()).containsExactly("3", "0", "3", "0", "Product", "Simulated selection error in batch 2", "6");
	}

	@Test
	void chainContinues_sendsNothing()
	{
		final ImportProcessResult.ImportProcessResultCollector collector = newCollector();
		collector.chainContinues(ImportRunTotals.ZERO);
		Mockito.doReturn(collector.toResult()).when(importProcess).validateAndImport(any());

		dataImportService.validateAndImportRecordsNow(ImportRecordsRequest.builder()
				.importTableName(I_I_Product.Table_Name)
				.notifyUserId(UserId.ofRepoId(100))
				.build());

		Mockito.verify(notificationBL, Mockito.never()).send(any(UserNotificationRequest.class));
	}

	@Test
	void isImportOnlyBatchingSupported_asksTheFactoryAboutTheRegisteredClass_andNeverCreatesAProcess()
	{
		Mockito.when(importProcessFactory.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).thenReturn(true);
		assertThat(dataImportService.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).isTrue();

		Mockito.when(importProcessFactory.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).thenReturn(false);
		assertThat(dataImportService.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).isFalse();

		Mockito.verify(importProcessFactory, Mockito.never()).newImportProcessForTableName(anyString());
		Mockito.verifyNoInteractions(importProcess);
	}

}
