package de.metas.material.planning.pporder;

import de.metas.common.util.CoalesceUtil;
import de.metas.uom.UomId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;
import java.math.BigDecimal;

/**
 * Plain snapshot of a production order BOM line, as needed by {@link ReceiveAsIssuedQtyCalculator}.
 * Null numbers mean zero.
 */
@Value
@Builder
public class ReceiveAsIssuedLine
{
	@NonNull PPOrderBOMLineId id;
	@NonNull BOMComponentType componentType;
	boolean qtyPercentage;
	@Nullable BigDecimal qtyBatch;
	@Nullable BigDecimal qtyBOM;
	@NonNull UomId uomId;

	/**
	 * The single definition of "raw issued" for "Receive as issued": a Component or Variant line in the co-product line's UOM.
	 *
	 * @param coProductUomId UOM of the co-/by-product line that receives
	 */
	public boolean countsAsRawIssueFor(@NonNull final UomId coProductUomId)
	{
		return componentType.isComponentOrVariant() && UomId.equals(uomId, coProductUomId);
	}

	@NonNull
	public BigDecimal getQtyBatchOrZero()
	{
		return CoalesceUtil.coalesceNotNull(qtyBatch, BigDecimal.ZERO);
	}

	@NonNull
	public BigDecimal getQtyBOMOrZero()
	{
		return CoalesceUtil.coalesceNotNull(qtyBOM, BigDecimal.ZERO);
	}
}
