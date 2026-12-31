package de.metas.materialtracking.model.validator;

import de.metas.handlingunits.HUPIItemProductId;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PP_Order_CopyTemplateCustomizerTest
{
	@Test
	void packingColumn_handledByTheCustomizer()
	{
		assertThat(new PP_Order_CopyTemplateCustomizer()
				.extractValueToCopy(null, I_PP_Order.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.isSpecified()).isTrue();
	}

	@Test
	void noPackingItem_leftOut()
	{
		assertThat(PP_Order_CopyTemplateCustomizer.computePackingToCopy(HUPIItemProductId.VIRTUAL_HU.getRepoId())).isNull();
	}

	@Test
	void realPacking_copied()
	{
		assertThat(PP_Order_CopyTemplateCustomizer.computePackingToCopy(15)).isEqualTo(15);
	}

	@Test
	void empty_staysEmpty()
	{
		assertThat(PP_Order_CopyTemplateCustomizer.computePackingToCopy(0)).isNull();
	}
}
