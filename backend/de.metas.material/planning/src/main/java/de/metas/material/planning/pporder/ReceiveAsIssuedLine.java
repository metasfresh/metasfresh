package de.metas.material.planning.pporder;

import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.UomId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;

/**
 * Plain snapshot of a BOM line (of a production order or of a product BOM): its product, component type, variant group and quantity (with UOM) for one finished good.
 * <p>
 * {@link #qtyPerFinishedGood} is the line's quantity for one finished good in the line's own UOM (a percentage line already resolved
 * with the BOM product's UOM conversion, see {@code QtyCalculationsBOMLine#getQtyRequiredForOneFinishedGood()}).
 */
@Value
@Builder
public class ReceiveAsIssuedLine
{
	/** the order BOM line; null for a line of a product BOM (nothing is issued there) */
	@Nullable PPOrderBOMLineId id;
	@NonNull ProductId productId;
	@NonNull BOMComponentType componentType;
	@NonNull Quantity qtyPerFinishedGood;
	/** the variant group of a Component line and of its Variant lines (a Variant line stands in for the Component line of the same group) */
	@Nullable String variantGroup;
	/** true if the line's issue method is "Receive as issued" */
	boolean receiveAsIssued;

	/**
	 * The one place that maps the columns of a BOM line (a product BOM line or an order BOM line) to a {@link ReceiveAsIssuedLine}.
	 *
	 * @param issueMethodCode {@code IssueMethod} column value, null if none
	 */
	public static ReceiveAsIssuedLine ofBOMLineValues(
			@Nullable final PPOrderBOMLineId id,
			@NonNull final ProductId productId,
			@NonNull final String componentTypeCode,
			@Nullable final String variantGroup,
			@NonNull final Quantity qtyPerFinishedGood,
			@Nullable final String issueMethodCode)
	{
		return builder()
				.id(id)
				.productId(productId)
				.componentType(BOMComponentType.ofCode(componentTypeCode))
				.variantGroup(variantGroup)
				.qtyPerFinishedGood(qtyPerFinishedGood)
				.receiveAsIssued(BOMComponentIssueMethod.isReceiveAsIssued(issueMethodCode))
				.build();
	}

	public UomId getUomId()
	{
		return qtyPerFinishedGood.getUomId();
	}

	/** false for a line without quantity: it has nothing to receive and nothing to convert */
	public boolean hasQtyPerFinishedGood()
	{
		return !qtyPerFinishedGood.isZero();
	}

	/** a co-/by-product line with issue method "Receive as issued" */
	public boolean isReceiveAsIssuedCoProduct()
	{
		return receiveAsIssued && componentType.isByOrCoProduct();
	}

	@NonNull
	public PPOrderBOMLineId getIdNotNull()
	{
		if (id == null)
		{
			throw new IllegalStateException("Not an order BOM line: " + this);
		}
		return id;
	}
}
