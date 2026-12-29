package org.eevolution.callout;

import de.metas.document.sequence.IDocumentNoBuilderFactory;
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
	void productChanged_packingCleared()
	{
		final PP_Order callout = new PP_Order(Mockito.mock(IDocumentNoBuilderFactory.class), Mockito.mock(ProductBOMVersionsDAO.class));
		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setM_HU_PI_Item_Product_ID(15);

		callout.clearPackingOnProductChange(ppOrder);

		assertThat(ppOrder.getM_HU_PI_Item_Product_ID()).isLessThanOrEqualTo(0);
	}
}
