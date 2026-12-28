/*
 * #%L
 * de.metas.externalsystem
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

package de.metas.externalsystem.scriptedexportconversion;

import com.google.common.base.Strings;
import de.metas.error.AdIssueId;
import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.externalsystem.ExternalSystemExportStatus;
import de.metas.externalsystem.model.I_ExternalSystem_Config_ScriptedExportConversion;
import de.metas.process.PInstanceId;
import de.metas.util.Services;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_InOut;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Tests for {@link ScriptedExportStatusErrorListener}.
 * <p>
 * The listener must be a no-op (no throw) when there is no matching log row.
 * Main path: when a pInstanceId has a matching Enqueued log row, the listener must transition
 * the row to Error, set the message, and link the AD_Issue created via {@link IErrorManager}.
 */
@ExtendWith(AdempiereTestWatcher.class)
public class ScriptedExportStatusErrorListenerTest
{
	private static final AdIssueId STUB_AD_ISSUE_ID = AdIssueId.ofRepoId(8888);

	private IErrorManager errorManager;
	private ExternalSystemExportStatusRepository repo;
	private ExternalSystemExportStatusService statusService;
	private ScriptedExportStatusErrorListener listener;

	@BeforeEach
	void setUp()
	{
		AdempiereTestHelper.get().init();

		errorManager = Mockito.mock(IErrorManager.class);
		Mockito.when(errorManager.createIssue(Mockito.any(IssueCreateRequest.class))).thenReturn(STUB_AD_ISSUE_ID);
		SpringContextHolder.registerJUnitBean(IErrorManager.class, errorManager);

		repo = ExternalSystemExportStatusRepository.newInstanceForUnitTesting();
		statusService = ExternalSystemExportStatusService.newInstanceForUnitTesting();
		listener = new ScriptedExportStatusErrorListener(statusService);
	}

	@Test
	void applies_trueForAllContexts()
	{
		for (final ExternalSystemInvocationContext ctx : ExternalSystemInvocationContext.values())
		{
			assertThat(listener.applies(ctx))
					.as("applies() must return true for context %s", ctx)
					.isTrue();
		}
	}

	// -----------------------------------------------------------------------
	// Main path: Enqueued row → Error + message stored + AD_Issue (via IErrorManager) linked
	// -----------------------------------------------------------------------
	@Test
	void onInvocationError_setsErrorStatus_andLinksAdIssue_whenMatchingLogRowExists()
	{
		final I_M_InOut inout = InterfaceWrapperHelper.newInstance(I_M_InOut.class);
		InterfaceWrapperHelper.saveRecord(inout);
		final TableRecordReference sourceRecord = TableRecordReference.of(I_M_InOut.Table_Name, inout.getM_InOut_ID());

		final I_ExternalSystem_Config_ScriptedExportConversion cfg = createConfig(getM_InOutTableId());
		final ExternalSystemScriptedExportConversionConfigId configId =
				ExternalSystemScriptedExportConversionConfigId.ofRepoId(cfg.getExternalSystem_Config_ScriptedExportConversion_ID());

		final PInstanceId pInstanceId = PInstanceId.ofRepoId(1001);
		statusService.recordPending(configId, sourceRecord);
		statusService.markEnqueued(configId, sourceRecord, pInstanceId);

		final Optional<ScriptedExportConversionStatus> before = repo.getLatestByPInstanceId(pInstanceId);
		assertThat(before).isPresent();
		assertThat(before.get().getStatus()).isEqualTo(ExternalSystemExportStatus.Enqueued);

		listener.onInvocationError(pInstanceId, ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("Something went wrong"));

		final Optional<ScriptedExportConversionStatus> after = repo.getLatestByPInstanceId(pInstanceId);
		assertThat(after).isPresent();
		assertThat(after.get().getStatus()).isEqualTo(ExternalSystemExportStatus.Error);
		assertThat(after.get().getStatusMessage()).isEqualTo("Something went wrong");
		assertThat(after.get().getAdIssueId())
				.as("Status row must be linked to the AD_Issue created via IErrorManager")
				.isEqualTo(STUB_AD_ISSUE_ID);
	}

	/**
	 * A failed upload answered with an HTTP status: the row stores the readable message and the status code, as the success path stores its
	 * code.
	 */
	@Test
	void failedUpload_storesTheHttpStatusCode()
	{
		final PInstanceId pInstanceId = enqueuedRow(1003);

		listener.onInvocationError(pInstanceId, ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.builder()
				.message("HTTP 400: Invalid token")
				.httpUploadFailure(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(400).responseBody("Invalid token").build())
				.build());

		final ScriptedExportConversionStatus after = repo.getLatestByPInstanceId(pInstanceId).get();
		assertThat(after.getStatus()).isEqualTo(ExternalSystemExportStatus.Error);
		assertThat(after.getStatusMessage()).isEqualTo("HTTP 400: Invalid token");
		assertThat(after.getHttpResponseCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	/** An upload without a response (timeout, transport failure) has no HTTP status code. */
	@Test
	void failedUploadWithoutResponse_storesNoHttpStatusCode()
	{
		final PInstanceId pInstanceId = enqueuedRow(1004);

		listener.onInvocationError(pInstanceId, ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.builder()
				.message("The upload got no response within the read timeout")
				.httpUploadFailure(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.TIMEOUT).responseBody("").build())
				.build());

		final ScriptedExportConversionStatus after = repo.getLatestByPInstanceId(pInstanceId).get();
		assertThat(after.getStatusMessage()).isEqualTo("The upload got no response within the read timeout");
		assertThat(after.getHttpResponseCode()).isNull();
	}

	/** A long message (e.g. with a response body excerpt) is stored as it is; the persistence layer cuts it to the column length of {@code StatusMessage}. */
	@Test
	void longMessage_isStoredAsItIs()
	{
		final PInstanceId pInstanceId = enqueuedRow(1002);

		listener.onInvocationError(pInstanceId, ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("HTTP 500: " + Strings.repeat("0123456789", 100)));

		final ScriptedExportConversionStatus after = repo.getLatestByPInstanceId(pInstanceId).get();
		assertThat(after.getStatus()).isEqualTo(ExternalSystemExportStatus.Error);
		assertThat(after.getStatusMessage()).isEqualTo("HTTP 500: " + Strings.repeat("0123456789", 100));
	}

	private PInstanceId enqueuedRow(final int pInstanceRepoId)
	{
		final I_M_InOut inout = InterfaceWrapperHelper.newInstance(I_M_InOut.class);
		InterfaceWrapperHelper.saveRecord(inout);
		final TableRecordReference sourceRecord = TableRecordReference.of(I_M_InOut.Table_Name, inout.getM_InOut_ID());
		final I_ExternalSystem_Config_ScriptedExportConversion cfg = createConfig(getM_InOutTableId());
		final ExternalSystemScriptedExportConversionConfigId configId =
				ExternalSystemScriptedExportConversionConfigId.ofRepoId(cfg.getExternalSystem_Config_ScriptedExportConversion_ID());
		final PInstanceId pInstanceId = PInstanceId.ofRepoId(pInstanceRepoId);
		statusService.recordPending(configId, sourceRecord);
		statusService.markEnqueued(configId, sourceRecord, pInstanceId);
		return pInstanceId;
	}

	// -----------------------------------------------------------------------
	// no matching log row → no-op, no throw
	// -----------------------------------------------------------------------
	@Test
	void onInvocationError_noopAndNoThrow_whenNoMatchingLogRow()
	{
		final PInstanceId unknownPInstance = PInstanceId.ofRepoId(99997);
		assertThatCode(() -> listener.onInvocationError(
				unknownPInstance,
				ExternalSystemInvocationContext.UNKNOWN,
				ExternalSystemInvocationError.ofMessage("Some error")))
				.doesNotThrowAnyException();
	}

	// -----------------------------------------------------------------------
	// Helpers
	// -----------------------------------------------------------------------

	private I_ExternalSystem_Config_ScriptedExportConversion createConfig(final int adTableId)
	{
		final I_ExternalSystem_Config_ScriptedExportConversion cfg =
				InterfaceWrapperHelper.newInstance(I_ExternalSystem_Config_ScriptedExportConversion.class);
		cfg.setAD_Table_ID(adTableId);
		cfg.setExternalSystemValue("test-error-listener");
		cfg.setScriptIdentifier("test.js");
		cfg.setWhereClause("1=1");
		cfg.setIsTriggerOnComplete(true);
		cfg.setIsActive(true);
		InterfaceWrapperHelper.saveRecord(cfg);
		return cfg;
	}

	private int getM_InOutTableId()
	{
		return Services.get(IADTableDAO.class).retrieveTableId(I_M_InOut.Table_Name);
	}
}
