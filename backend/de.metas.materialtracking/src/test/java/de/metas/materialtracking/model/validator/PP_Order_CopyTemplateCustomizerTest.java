package de.metas.materialtracking.model.validator;

import de.metas.handlingunits.HUPIItemProductId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PP_Order_CopyTemplateCustomizerTest
{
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
