package de.metas.material.planning.pporder;

import de.metas.product.IssuingToleranceSpec;
import de.metas.quantity.Quantity;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.eevolution.model.I_PP_Order_BOMLine;

import javax.annotation.Nullable;
import java.util.List;

/** How much may be issued on a BOM line of a manufacturing order, see {@link IPPOrderBOMBL#getTotalQtyToIssue(I_PP_Order_BOMLine, List)}. */
@Value
@Builder
public class BOMLineQtyToIssue
{
	/** How much may be issued on the line in total; what was already issued on it is NOT subtracted. */
	@NonNull Quantity qty;

	/** How much of the line's required quantity was issued on Variant lines instead, not rounded. */
	@NonNull Quantity qtyReplacedByVariants;

	/** How much {@link #qty} may be exceeded; null if there is no tolerance or if it is already contained in {@link #qtyMaxByTolerance}. */
	@Nullable IssuingToleranceSpec toleranceSpec;

	/** Only for a Variant line without quantity: the most its issuing tolerance allows in total, no matter how much the variant group still needs. */
	@Nullable Quantity qtyMaxByTolerance;

	/** The line shares the quantity of its variant group and the group has what it needs, no matter on which of its lines that was issued. */
	boolean isVariantGroupFulfilled;
}
