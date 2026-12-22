package de.metas.material.planning.pporder;

import de.metas.product.IssuingToleranceSpec;
import de.metas.quantity.Quantity;
import lombok.NonNull;
import lombok.Value;
import org.eevolution.model.I_PP_Order_BOMLine;

import javax.annotation.Nullable;
import java.util.List;

/** How much may be issued on a BOM line of a manufacturing order, see {@link IPPOrderBOMBL#getQtyToIssue(I_PP_Order_BOMLine, List)}. */
@Value(staticConstructor = "of")
public class BOMLineQtyToIssue
{
	/** How much may be issued on the line in total; what was already issued on it is NOT subtracted. */
	@NonNull Quantity qty;

	/** How much {@link #qty} may be exceeded; null if there is no tolerance or if it is already contained in {@link #qty}. */
	@Nullable IssuingToleranceSpec toleranceSpec;

	/** The line shares the quantity of its variant group and nothing of it is left for this line, no matter on which line of the group it was issued. */
	boolean nothingLeftInVariantGroup;

	/** Something is left in the variant group, but the issuing tolerance of this line does not allow to issue it here. */
	boolean notAllowedByTolerance;
}
