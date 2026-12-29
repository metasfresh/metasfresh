package de.metas.frontend_testing.packing;

import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

/**
 * Sets {@code M_HU_PI_Item_Product.IsDefaultForProduct} through the model, so the packing caches are reset (unlike a SQL update),
 * and returns the previous value so a spec can restore it.
 */
@Builder
public class SetPackingFlagsCommand
{
	@NonNull private final PackingFlagsRepository repository = new PackingFlagsRepository();
	@NonNull private final JsonSetPackingFlagsRequest request;

	public JsonSetPackingFlagsResponse execute()
	{
		final I_M_HU_PI_Item_Product packing = repository.getById(request.getHuPIItemProductId());
		if (packing == null)
		{
			throw new AdempiereException("M_HU_PI_Item_Product not found: " + request.getHuPIItemProductId());
		}

		final JsonSetPackingFlagsResponse previous = JsonSetPackingFlagsResponse.builder()
				.huPIItemProductId(packing.getM_HU_PI_Item_Product_ID())
				.isDefaultForProduct(packing.isDefaultForProduct())
				.build();

		if (request.getIsDefaultForProduct() != null)
		{
			packing.setIsDefaultForProduct(request.getIsDefaultForProduct());
		}
		repository.save(packing);

		return previous;
	}
}
