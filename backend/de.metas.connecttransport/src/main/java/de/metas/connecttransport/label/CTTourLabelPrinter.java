package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.printing.IMassPrintingService;
import de.metas.process.AdProcessId;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.IADProcessDAO;
import de.metas.process.PInstanceId;
import de.metas.process.PInstanceRequest;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessInfoParameter;
import de.metas.report.client.ReportsClient;
import de.metas.report.PrintCopies;
import de.metas.report.server.OutputType;
import de.metas.report.server.ReportConstants;
import de.metas.report.server.ReportResult;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.archive.api.ArchiveInfo;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.util.Env;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

/**
 * Prints one tour label: renders the label report (process {@value #REPORT_PROCESS_VALUE}, {@code JasperReportsJSON}) as PDF and hands it to the
 * printing service without preview, archived for the label record. Which printer it goes to is the printer routing of the report process.
 */
@Component
@RequiredArgsConstructor
public class CTTourLabelPrinter
{
	public static final String REPORT_PROCESS_VALUE = "CT_TourLabel_Report";

	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IADPInstanceDAO adPInstanceDAO = Services.get(IADPInstanceDAO.class);
	@NonNull private final IMassPrintingService massPrintingService;

	public void print(@NonNull final CTTourLabelData label)
	{
		final AdProcessId reportProcessId = adProcessDAO.retrieveProcessIdByValue(REPORT_PROCESS_VALUE);
		final PInstanceId pinstanceId = adPInstanceDAO.createADPinstanceAndADPInstancePara(PInstanceRequest.builder()
				.processId(reportProcessId)
				.processParams(ImmutableList.of(ProcessInfoParameter.of(ReportConstants.REPORT_PARAM_JSON_DATA, CTTourLabelReportData.toJsonString(ImmutableList.of(label)))))
				.build());

		final ReportResult report = ReportsClient.get().report(ProcessInfo.builder()
				.setCtx(Env.getCtx())
				.setAD_Process_ID(reportProcessId)
				.setPInstanceId(pinstanceId)
				.setJRDesiredOutputType(OutputType.PDF)
				.build());

		final ArchiveInfo archiveInfo = new ArchiveInfo("Tour-Etikett_" + label.getLabelId() + ".pdf", TableRecordReference.of(I_CT_TourLabel.Table_Name, label.getTourLabelRepoId()));
		archiveInfo.setProcessId(reportProcessId);
		archiveInfo.setPInstanceId(pinstanceId);
		archiveInfo.setCopies(PrintCopies.ONE);
		massPrintingService.print(new ByteArrayResource(report.getReportContent()), archiveInfo);
	}
}
