package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.externalsystem.ExternalSystemExportStatus;
import de.metas.externalsystem.endpoint.ExternalSystemEndpoint;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointRepository;
import de.metas.externalsystem.endpoint.TransportType;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemParentConfigId;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemExportStatusService;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemInvocationResult;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionConfig;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionConfigId;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionRepository;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionService;
import de.metas.externalsystem.scriptedexportconversion.ScriptedExportConversionStatus;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.util.Services;
import org.adempiere.ad.table.api.AdTableAndClientId;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Table;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

public class CTScriptedExportInvokerTest
{
	private static final int CT_SEND_ID = 4711;
	private static final PInstanceId P_INSTANCE_ID = PInstanceId.ofRepoId(123);

	private ExternalSystemScriptedExportConversionService conversionService;
	private ExternalSystemExportStatusService statusService;
	private ExternalSystemScriptedExportConversionConfig config;
	private CTScriptedExportInvoker invoker;
	private ExternalSystemEndpointRepository endpointRepository;
	private TableRecordReference sourceRecord;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		conversionService = Mockito.mock(ExternalSystemScriptedExportConversionService.class);
		statusService = ExternalSystemExportStatusService.newInstanceForUnitTesting();

		final I_AD_Table ctSendTable = InterfaceWrapperHelper.newInstance(I_AD_Table.class);
		ctSendTable.setTableName(I_CT_Send.Table_Name);
		InterfaceWrapperHelper.saveRecord(ctSendTable);

		config = ExternalSystemScriptedExportConversionConfig.builder()
				.id(ExternalSystemScriptedExportConversionConfigId.ofRepoId(7))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(1))
				.value("ct")
				.scriptIdentifier("ct.js")
				.tableAndClientId(AdTableAndClientId.of(AdTableId.ofRepoId(ctSendTable.getAD_Table_ID()), ClientId.ofRepoId(1)))
				.whereClause("1=1")
				.active(true)
				.isTriggerOnComplete(false)
				.build();
		sourceRecord = TableRecordReference.of(config.getTableId(), CT_SEND_ID);

		final ExternalSystemScriptedExportConversionRepository configRepository = Mockito.mock(ExternalSystemScriptedExportConversionRepository.class);
		Mockito.when(configRepository.getById(config.getId())).thenReturn(config);

		// the real conversion service records the Pending row through the status service
		Mockito.doAnswer(inv -> {
			statusService.recordPending(config.getId(), sourceRecord);
			return null;
		}).when(conversionService).recordPendingForConfig(Mockito.any(), Mockito.eq(CT_SEND_ID));

		endpointRepository = Mockito.mock(ExternalSystemEndpointRepository.class);
		invoker = new CTScriptedExportInvoker(conversionService, configRepository, statusService, endpointRepository);
		setConfigIdSysConfig("7");
	}

	@Test
	public void uploadResponseTimeout_isTheReadTimeoutOfTheConfiguredEndpoint()
	{
		Mockito.when(endpointRepository.getById(ExternalSystemEndpointId.ofRepoId(1)))
				.thenReturn(ExternalSystemEndpoint.builder()
						.id(ExternalSystemEndpointId.ofRepoId(1))
						.value("ct")
						.transportType(TransportType.HTTP)
						.formTokenReadTimeout(Duration.ofSeconds(900))
						.build());

		assertThat(invoker.getUploadResponseTimeout()).contains(Duration.ofSeconds(900));
		assertThat(invoker.getUploadEndpointId()).as("the endpoint the upload lock is taken on").contains(ExternalSystemEndpointId.ofRepoId(1));
	}

	@Test
	public void uploadResponseTimeout_isEmptyWithoutAReadTimeoutOrAConfiguredExport()
	{
		Mockito.when(endpointRepository.getById(ExternalSystemEndpointId.ofRepoId(1)))
				.thenReturn(ExternalSystemEndpoint.builder().id(ExternalSystemEndpointId.ofRepoId(1)).value("ct").transportType(TransportType.HTTP).build());
		assertThat(invoker.getUploadResponseTimeout()).as("no read timeout on the endpoint").isEmpty();

		setConfigIdSysConfig("");
		assertThat(invoker.getUploadResponseTimeout()).as("no export configured").isEmpty();
		assertThat(invoker.getUploadEndpointId()).as("no export configured").isEmpty();
	}

	@Test
	public void pendingRowExistsBeforeTheInvocation()
	{
		final AtomicReference<ExternalSystemExportStatus> statusAtInvocation = new AtomicReference<>();
		Mockito.when(conversionService.executeInvokeScriptedExportConversionActionAndGetResult(config, CT_SEND_ID, ExternalSystemInvocationContext.UNKNOWN))
				.thenAnswer(inv -> {
					statusAtInvocation.set(latestStatus().getStatus());
					statusService.markEnqueued(config.getId(), sourceRecord, P_INSTANCE_ID);
					return ExternalSystemInvocationResult.success(P_INSTANCE_ID);
				});

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(statusAtInvocation.get()).isEqualTo(ExternalSystemExportStatus.Pending);
		assertThat(outcome.isFailed()).isFalse();
		assertThat(outcome.getPInstanceId()).isEqualTo(P_INSTANCE_ID);
	}

	/** A file without data rows is not exported: its Pending row must not stay open but say that it was not sent. */
	@Test
	public void recordNotExported_closesThePendingRowAsDontSend_withoutInvoking()
	{
		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		invoker.recordNotExported(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(latestStatus().getStatus()).isEqualTo(ExternalSystemExportStatus.DontSend);
		Mockito.verify(conversionService, Mockito.never()).executeInvokeScriptedExportConversionActionAndGetResult(Mockito.any(), Mockito.anyInt(), Mockito.any());
	}

	/** The file could not be built, so nothing was exported: the Pending row is closed as Invalid with the reason, not left in flight. */
	@Test
	public void recordExportFailed_closesThePendingRowAsInvalid_withoutInvoking()
	{
		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		invoker.recordExportFailed(CTSendId.ofRepoId(CT_SEND_ID), "master data gone");

		assertThat(latestStatus().getStatus()).isEqualTo(ExternalSystemExportStatus.Invalid);
		assertThat(latestStatus().getStatusMessage()).isEqualTo("master data gone");
		Mockito.verify(conversionService, Mockito.never()).executeInvokeScriptedExportConversionActionAndGetResult(Mockito.any(), Mockito.anyInt(), Mockito.any());
	}

	@Test
	public void successWithInvalidStatusRow_isFailed_withTheRowsMessage()
	{
		Mockito.when(conversionService.executeInvokeScriptedExportConversionActionAndGetResult(config, CT_SEND_ID, ExternalSystemInvocationContext.UNKNOWN))
				.thenAnswer(inv -> {
					// what the real service does on a process error: marks the row Invalid, still returns success(pInstanceId)
					statusService.markInvalidByRecord(config.getId(), sourceRecord, "script failed");
					return ExternalSystemInvocationResult.success(P_INSTANCE_ID);
				});

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(outcome.isFailed()).isTrue();
		assertThat(outcome.getErrorMsg()).isEqualTo("script failed");
		assertThat(outcome.getPInstanceId()).isEqualTo(P_INSTANCE_ID);
	}

	@Test
	public void errorResult_isFailed_withTheExceptionMessage()
	{
		Mockito.when(conversionService.executeInvokeScriptedExportConversionActionAndGetResult(config, CT_SEND_ID, ExternalSystemInvocationContext.UNKNOWN))
				.thenReturn(ExternalSystemInvocationResult.error(new RuntimeException("boom")));

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(outcome.isFailed()).isTrue();
		assertThat(outcome.getErrorMsg()).isEqualTo("boom");
		assertThat(outcome.getPInstanceId()).isNull();
	}

	@Test
	public void successWithEnqueuedRow_isNotFailed()
	{
		Mockito.when(conversionService.executeInvokeScriptedExportConversionActionAndGetResult(config, CT_SEND_ID, ExternalSystemInvocationContext.UNKNOWN))
				.thenAnswer(inv -> {
					statusService.markEnqueued(config.getId(), sourceRecord, P_INSTANCE_ID);
					return ExternalSystemInvocationResult.success(P_INSTANCE_ID);
				});

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(outcome.isFailed()).isFalse();
		assertThat(outcome.getErrorMsg()).isNull();
	}

	@Test
	public void emptySysconfig_isFailed_andNothingIsInvoked()
	{
		setConfigIdSysConfig("");

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(outcome.isFailed()).isTrue();
		assertThat(outcome.getErrorMsg()).contains(CTScriptedExportInvoker.SYSCONFIG_ScriptedExportConfigId);
		Mockito.verify(conversionService, Mockito.never()).recordPendingForConfig(Mockito.any(), Mockito.anyInt());
		Mockito.verify(conversionService, Mockito.never()).executeInvokeScriptedExportConversionActionAndGetResult(Mockito.any(), Mockito.anyInt(), Mockito.any());
	}

	@Test
	public void malformedSysconfig_isFailed_andDoesNotThrow()
	{
		setConfigIdSysConfig("not-a-number");

		invoker.recordPending(CTSendId.ofRepoId(CT_SEND_ID));
		final CTExportOutcome outcome = invoker.export(CTSendId.ofRepoId(CT_SEND_ID));

		assertThat(outcome.isFailed()).isTrue();
		assertThat(outcome.getErrorMsg()).contains(CTScriptedExportInvoker.SYSCONFIG_ScriptedExportConfigId);
		Mockito.verify(conversionService, Mockito.never()).recordPendingForConfig(Mockito.any(), Mockito.anyInt());
		Mockito.verify(conversionService, Mockito.never()).executeInvokeScriptedExportConversionActionAndGetResult(Mockito.any(), Mockito.anyInt(), Mockito.any());
	}

	private ScriptedExportConversionStatus latestStatus()
	{
		final List<ScriptedExportConversionStatus> rows = statusService.getLatestStatusesBySourceRecord(sourceRecord);
		assertThat(rows).hasSize(1);
		return rows.get(0);
	}

	private static void setConfigIdSysConfig(final String value)
	{
		Services.get(ISysConfigBL.class).setValue(CTScriptedExportInvoker.SYSCONFIG_ScriptedExportConfigId, value, ClientId.SYSTEM, OrgId.ANY);
	}
}
