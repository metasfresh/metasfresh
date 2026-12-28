package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.printing.IMassPrintingService;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessInfoParameter;
import de.metas.report.server.ReportConstants;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Process;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/** A tour label is printed by running the label report without preview, with the label as its JSON data, archived for the label record. */
public class CTTourLabelPrinterTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the process run belongs to the logged-in user
	}

	@Test
	public void reportRun()
	{
		final I_AD_Process reportProcess = newInstance(I_AD_Process.class);
		reportProcess.setValue(CTTourLabelPrinter.REPORT_PROCESS_VALUE);
		reportProcess.setType("JasperReportsJSON");
		saveRecord(reportProcess);
		final CTTourLabelData label = CTTourLabelData.builder()
				.tourLabelRepoId(4711)
				.labelId("T1000000").tourRef("T-4711").stopNo(20).positionNo(1).pieceNo(1)
				.qty(BigDecimal.ONE).printedAt(LocalDateTime.of(2027, 1, 18, 6, 30))
				.build();

		final ProcessInfo processInfo = new CTTourLabelPrinter().newReportProcessInfo(label).build();

		assertThat(processInfo.getAdProcessId().getRepoId()).isEqualTo(reportProcess.getAD_Process_ID());
		assertThat(processInfo.isPrintPreview()).as("direct print").isFalse();
		assertThat(processInfo.getRecordRefNotNull()).isEqualTo(TableRecordReference.of(I_CT_TourLabel.Table_Name, 4711));
		assertThat(processInfo.getParametersNoLoad())
				.extracting(ProcessInfoParameter::getParameterName, ProcessInfoParameter::getParameterAsString)
				.contains(
						org.assertj.core.groups.Tuple.tuple(ReportConstants.REPORT_PARAM_JSON_DATA, CTTourLabelReportData.toJsonString(ImmutableList.of(label))),
						org.assertj.core.groups.Tuple.tuple(IMassPrintingService.PARAM_PrintCopies, "1"));
	}
}
