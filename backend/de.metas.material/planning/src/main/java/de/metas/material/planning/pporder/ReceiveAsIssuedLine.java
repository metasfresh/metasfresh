package de.metas.material.planning.pporder;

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

	@NonNull
	public BigDecimal getQtyBatchOrZero()
	{
		return qtyBatch != null ? qtyBatch : BigDecimal.ZERO;
	}

	@NonNull
	public BigDecimal getQtyBOMOrZero()
	{
		return qtyBOM != null ? qtyBOM : BigDecimal.ZERO;
	}
}
