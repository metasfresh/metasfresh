package org.eevolution.callout;

import de.metas.document.sequence.IDocumentNoBuilderFactory;
import org.adempiere.ad.callout.annotations.CalloutMethod;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.impl.ProductBOMVersionsDAO;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.assertj.core.api.Assertions.assertThat;

class PP_OrderPackingCalloutTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	void registeredForTheProductColumn() throws NoSuchMethodException
	{
		final CalloutMethod annotation = PP_Order.class.getMethod("clearPackingOnProductChange", I_PP_Order.class)
				.getAnnotation(CalloutMethod.class);

		assertThat(annotation).isNotNull();
		assertThat(annotation.columnNames()).containsExactly(I_PP_Order.COLUMNNAME_M_Product_ID);
	}

	@Test
	void productChanged_packingCleared()
	{
		final PP_Order callout = new PP_Order(Mockito.mock(IDocumentNoBuilderFactory.class), Mockito.mock(ProductBOMVersionsDAO.class));
		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setM_HU_PI_Item_Product_ID(15);

		callout.clearPackingOnProductChange(ppOrder);

		assertThat(ppOrder.getM_HU_PI_Item_Product_ID()).isLessThanOrEqualTo(0);
	}
}
