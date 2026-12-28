package de.metas.connecttransport.label.interceptor;

import de.metas.connecttransport.label.CTTourLabelRepository;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A delivery planning stays deletable after its tour labels were created: its labels are removed with it.
 */
public class M_Delivery_Planning_CTTourLabelTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new M_Delivery_Planning_CTTourLabel(new CTTourLabelRepository()));
	}

	@Test
	public void deletingAPlanning_deletesItsLabels_only()
	{
		final I_M_Delivery_Planning planning = planning();
		final I_M_Delivery_Planning otherPlanning = planning();
		label(planning, 1);
		label(planning, 2);
		label(otherPlanning, 1);

		InterfaceWrapperHelper.delete(planning);

		assertThat(labelsOf(planning)).isZero();
		assertThat(labelsOf(otherPlanning)).isEqualTo(1);
	}

	/** the planning leaves its tour (re-entry, dropped from the run): its printed labels are due again, with their label IDs and print count */
	@Test
	public void planningLeavingItsTour_labelsDueAgain()
	{
		final I_M_Delivery_Planning planning = planning();
		planning.setCT_StopKey("20270118-N-0001");
		planning.setCT_Tour_ID(4711);
		saveRecord(planning);
		final I_CT_TourLabel label = label(planning, 1);
		label.setCT_PrintCount(1);
		label.setCT_LastPrintedAt(new java.sql.Timestamp(1000));
		saveRecord(label);

		planning.setCT_Tour_ID(-1);
		saveRecord(planning);

		InterfaceWrapperHelper.refresh(label);
		assertThat(label.getCT_LastPrintedAt()).isNull();
		assertThat(label.getCT_PrintCount()).isEqualTo(1);
		assertThat(label.getDocumentNo()).isEqualTo("T" + planning.getM_Delivery_Planning_ID() + "-1");
	}

	/**
	 * the planning leaves its run before its labels were printed (labels created at a job start): the labels stay with their IDs, a paper label
	 * printed meanwhile keeps its record; whether they print at the next assignment depends on the picking job of the planning
	 */
	@Test
	public void planningLeavingItsRun_neverPrintedLabelsStay()
	{
		final I_M_Delivery_Planning planning = planning();
		planning.setCT_StopKey("20270118-N-0001");
		saveRecord(planning);
		label(planning, 1);

		planning.setCT_StopKey(null);
		saveRecord(planning);

		assertThat(labelsOf(planning)).isEqualTo(1);
	}

	/** a move to another tour keeps the labels printed: the dispatcher gets the "labels outdated" notice instead */
	@Test
	public void planningMovedToAnotherTour_labelsStayPrinted()
	{
		final I_M_Delivery_Planning planning = planning();
		planning.setCT_StopKey("20270118-N-0001");
		planning.setCT_Tour_ID(4711);
		saveRecord(planning);
		final I_CT_TourLabel label = label(planning, 1);
		label.setCT_LastPrintedAt(new java.sql.Timestamp(1000));
		saveRecord(label);

		planning.setCT_Tour_ID(4712);
		saveRecord(planning);

		InterfaceWrapperHelper.refresh(label);
		assertThat(label.getCT_LastPrintedAt()).isNotNull();
	}

	private static I_M_Delivery_Planning planning()
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		saveRecord(planning);
		return planning;
	}

	private static I_CT_TourLabel label(final I_M_Delivery_Planning planning, final int pieceNo)
	{
		final I_CT_TourLabel label = newInstance(I_CT_TourLabel.class);
		label.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		label.setC_OrderLine_ID(planning.getC_OrderLine_ID());
		label.setCT_PieceNo(pieceNo);
		label.setDocumentNo("T" + planning.getM_Delivery_Planning_ID() + "-" + pieceNo);
		label.setCT_PrintCount(0); // the column default
		saveRecord(label);
		return label;
	}

	private static int labelsOf(final I_M_Delivery_Planning planning)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_TourLabel.class)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.count();
	}
}
