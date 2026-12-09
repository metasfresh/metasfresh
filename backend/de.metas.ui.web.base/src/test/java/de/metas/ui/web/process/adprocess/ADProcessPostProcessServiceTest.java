/*
 * #%L
 * metasfresh-webui-api
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.ui.web.process.adprocess;

import com.google.common.collect.ImmutableList;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessResultFile;
import de.metas.ui.web.process.ProcessInstanceResult;
import de.metas.ui.web.process.ProcessInstanceResult.DownloadFilesAction;
import de.metas.ui.web.process.download.DownloadFileProxyService;
import de.metas.ui.web.process.download.DownloadFileToken;
import de.metas.ui.web.view.IView;
import de.metas.ui.web.view.IViewsRepository;
import de.metas.ui.web.view.ViewId;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.model.DocumentCollection;
import de.metas.user.UserId;
import de.metas.websocket.sender.WebsocketSender;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_PInstance;
import org.compiere.model.I_AD_Process;
import org.compiere.model.X_AD_Process;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers how {@link ADProcessPostProcessService} invalidates the view a process was run from. */
@ExtendWith(AdempiereTestWatcher.class)
class ADProcessPostProcessServiceTest
{
	private static final UserId OTHER_USER = UserId.ofRepoId(UserId.METASFRESH.getRepoId() + 1);
	private static final WindowId windowId = WindowId.of(542175);

	private IViewsRepository viewsRepo;
	private IView view;
	private ViewId viewId;
	private ADProcessPostProcessService postProcessService;
	private DownloadFileProxyService downloadFileProxyService;

	@BeforeEach
	void setUp()
	{
		AdempiereTestHelper.get().init();
		// ProcessInfo.builder() resolves the logged user eagerly
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);
		// the plain-refresh branch broadcasts the view change itself, which needs the websocket bean
		SpringContextHolder.registerJUnitBean(WebsocketSender.class, Mockito.mock(WebsocketSender.class));

		downloadFileProxyService = new DownloadFileProxyService();

		viewId = ViewId.random(windowId);
		view = Mockito.mock(IView.class);
		Mockito.when(view.getViewId()).thenReturn(viewId);

		viewsRepo = Mockito.mock(IViewsRepository.class);
		Mockito.when(viewsRepo.getViewIfExists(viewId)).thenReturn(view);

		postProcessService = ADProcessPostProcessService.builder()
				.viewsRepo(viewsRepo)
				.documentsCollection(Mockito.mock(DocumentCollection.class))
				.downloadFileProxyService(downloadFileProxyService)
				.build();
	}

	@Test
	void viewIsLeftAlone_whenTheProcessAsksForNothing()
	{
		postProcess(result -> {});

		Mockito.verify(view, Mockito.never()).invalidateSelection();
		Mockito.verify(view, Mockito.never()).invalidateAll();
	}

	@Test
	void selectionIsRecreated_whenTheProcessAsksForIt()
	{
		postProcess(result -> result.setRecreateViewSelectionAfterExecution(true));

		Mockito.verify(view).invalidateSelection();
		// invalidateSelection() resets the row cache and broadcasts itself; invalidateAll() would duplicate
		Mockito.verify(view, Mockito.never()).invalidateAll();
	}

	/** Both processes of the cost monitor set both flags, for the sake of the Swing client. */
	@Test
	void onlyTheSelectionIsRecreated_whenTheProcessAsksForBoth()
	{
		postProcess(result -> {
			result.setRecreateViewSelectionAfterExecution(true);
			result.setRefreshAllAfterExecution(true);
		});

		Mockito.verify(view).invalidateSelection();
		Mockito.verify(view, Mockito.never()).invalidateAll();
	}

	@Test
	void onlyTheRowsAreReRead_whenTheProcessAsksForAPlainRefresh()
	{
		postProcess(result -> result.setRefreshAllAfterExecution(true));

		Mockito.verify(view).invalidateAll();
		Mockito.verify(view, Mockito.never()).invalidateSelection();
	}

	/** A DOWNLOAD result must not reach {@code getSingleReportData()}, which throws for it. */
	@Test
	void downloadResult_yieldsDownloadFilesActionWithOneTokenPerFile() throws IOException
	{
		final File fileA = File.createTempFile("download-a", ".pdf");
		final File fileB = File.createTempFile("download-b", ".zip");
		try
		{
			final ProcessInstanceResult result = postProcess(executionResult -> executionResult.setDownloadFiles(ImmutableList.of(
					ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf").tempFilePath(fileA.getAbsolutePath()).build(),
					ProcessResultFile.builder().filename("b.zip").contentType("application/zip").tempFilePath(fileB.getAbsolutePath()).build())));

			final DownloadFilesAction action = result.getAction(DownloadFilesAction.class);
			assertThat(action.getFiles()).hasSize(2);
			assertThat(action.getFiles().get(0).getFilename()).isEqualTo("a.pdf");
			assertThat(action.getFiles().get(0).getContentType()).isEqualTo("application/pdf");
			assertThat(action.getFiles().get(1).getFilename()).isEqualTo("b.zip");
			final DownloadFileToken tokenA = action.getFiles().get(0).getToken();
			final DownloadFileToken tokenB = action.getFiles().get(1).getToken();
			assertThat(tokenA).isNotEqualTo(tokenB);

			// the files are registered for the user who ran the process, and for nobody else
			assertThat(downloadFileProxyService.getFile(tokenA, UserId.METASFRESH)).isPresent();
			assertThat(downloadFileProxyService.getFile(tokenB, UserId.METASFRESH)).isPresent();
			assertThat(downloadFileProxyService.getFile(tokenA, OTHER_USER)).isEmpty();
			assertThat(downloadFileProxyService.getFile(tokenB, OTHER_USER)).isEmpty();
		}
		finally
		{
			fileA.delete();
			fileB.delete();
		}
	}

	private ProcessInstanceResult postProcess(@NonNull final Consumer<ProcessExecutionResult> resultCustomizer)
	{
		final ProcessInfo processInfo = ProcessInfo.builder()
				.setCtx(Env.getCtx())
				.setAD_Process_ID(createAdProcess())
				.setPInstanceId(createPInstanceId())
				.build();

		resultCustomizer.accept(processInfo.getResult());

		return postProcessService.postProcess(ADProcessPostProcessRequest.builder()
				.viewId(viewId)
				.processInfo(processInfo)
				.processExecutionResult(processInfo.getResult())
				.build());
	}

	private PInstanceId createPInstanceId()
	{
		final I_AD_PInstance pinstance = InterfaceWrapperHelper.newInstance(I_AD_PInstance.class);
		pinstance.setAD_User_ID(UserId.METASFRESH.getRepoId());
		InterfaceWrapperHelper.saveRecord(pinstance);
		return PInstanceId.ofRepoId(pinstance.getAD_PInstance_ID());
	}

	private int createAdProcess()
	{
		final I_AD_Process adProcess = InterfaceWrapperHelper.newInstance(I_AD_Process.class);
		adProcess.setValue("TestProcess");
		adProcess.setName("TestProcess");
		adProcess.setType(X_AD_Process.TYPE_Java);
		InterfaceWrapperHelper.saveRecord(adProcess);
		return adProcess.getAD_Process_ID();
	}
}
