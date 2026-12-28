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

	private static I_M_Delivery_Planning planning()
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		saveRecord(planning);
		return planning;
	}

	private static void label(final I_M_Delivery_Planning planning, final int pieceNo)
	{
		final I_CT_TourLabel label = newInstance(I_CT_TourLabel.class);
		label.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		label.setC_OrderLine_ID(planning.getC_OrderLine_ID());
		label.setCT_PieceNo(pieceNo);
		label.setDocumentNo("T" + planning.getM_Delivery_Planning_ID() + "-" + pieceNo);
		saveRecord(label);
	}

	private static int labelsOf(final I_M_Delivery_Planning planning)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_TourLabel.class)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.count();
	}
}
