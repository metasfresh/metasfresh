package de.metas.frontend_testing.packing;

import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import lombok.NonNull;

import javax.annotation.Nullable;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Loads and persists the {@code M_HU_PI_Item_Product} through the model, so the packing caches are reset (unlike a SQL update).
 */
class PackingFlagsRepository
{
	@Nullable
	I_M_HU_PI_Item_Product getById(final int huPIItemProductId)
	{
		return load(huPIItemProductId, I_M_HU_PI_Item_Product.class);
	}

	void save(@NonNull final I_M_HU_PI_Item_Product packing)
	{
		saveRecord(packing);
	}
}
