package de.metas.connecttransport.label;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.printing.IMassPrintingService;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.report.PrintCopies;
import de.metas.report.server.ReportConstants;
import de.metas.util.Services;
import lombok.NonNull;
import org.compiere.util.Env;
import org.springframework.stereotype.Component;

/**
 * Prints one tour label: runs the label report (process {@value #REPORT_PROCESS_VALUE}, {@code JasperReportsJSON}) without preview, as the HU labels
 * are printed. The report's PDF is archived for the label record and goes to the printing queue; which printer it reaches is the printer routing of
 * the report process.
 */
@Component
public class CTTourLabelPrinter
{
	public static final String REPORT_PROCESS_VALUE = "CT_TourLabel_Report";

	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);

	public void print(@NonNull final CTTourLabelData label)
	{
		newReportProcessInfo(label)
				.buildAndPrepareExecution()
				.onErrorThrowException(true)
				.executeSync();
	}

	/** The label report's run for the label: no preview (direct print), archived for the label record, the label as JSON data */
	@VisibleForTesting
	ProcessInfo.ProcessInfoBuilder newReportProcessInfo(@NonNull final CTTourLabelData label)
	{
		final AdProcessId reportProcessId = adProcessDAO.retrieveProcessIdByValue(REPORT_PROCESS_VALUE);
		return ProcessInfo.builder()
				.setCtx(Env.getCtx())
				.setAD_Process_ID(reportProcessId)
				.setRecord(I_CT_TourLabel.Table_Name, label.getTourLabelRepoId())
				.addParameter(ReportConstants.REPORT_PARAM_JSON_DATA, CTTourLabelReportData.toJsonString(ImmutableList.of(label)))
				.addParameter(IMassPrintingService.PARAM_PrintCopies, PrintCopies.ONE.toInt())
				.setPrintPreview(false);
	}
}
