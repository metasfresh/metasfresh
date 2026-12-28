package de.metas.connecttransport.label.interceptor;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.label.CTTourLabelService;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inout.ShipmentScheduleId;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/** A started picking job (its new lines) tells the tour labels which shipment schedules are being picked. */
public class M_Picking_Job_Line_CTTourLabelTest
{
	private CTTourLabelService tourLabelService;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		tourLabelService = Mockito.mock(CTTourLabelService.class);
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new M_Picking_Job_Line_CTTourLabel(tourLabelService, new CTIssueReporter()));
	}

	@Test
	public void newPickingJobLine_tellsTheTourLabels()
	{
		final I_M_Picking_Job_Line line = newInstance(I_M_Picking_Job_Line.class);
		line.setM_ShipmentSchedule_ID(4711);
		saveRecord(line);

		Mockito.verify(tourLabelService).onPickingStarted(ImmutableSet.of(ShipmentScheduleId.ofRepoId(4711)));
	}

	@Test
	public void changedPickingJobLine_tellsNothing()
	{
		final I_M_Picking_Job_Line line = newInstance(I_M_Picking_Job_Line.class);
		line.setM_ShipmentSchedule_ID(4711);
		saveRecord(line);
		Mockito.reset(tourLabelService);

		line.setIsManuallyClosed(true);
		saveRecord(line);

		Mockito.verifyZeroInteractions(tourLabelService);
	}
}
