package de.metas.material.planning.pporder;

import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.UOMPrecision;
import de.metas.uom.UomId;
import lombok.Builder;
import lombok.NonNull;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Computes the quantity of a "Receive as issued" co-/by-product to receive right now:
 * <pre>
 * total = issued qty of all raw lines (Component + Variant, in the co-product line's UOM)
 *         * |co-product qty per finished good| / sum of qty per finished good of the raw Component lines (in the co-product line's UOM)
 * target = total, rounded once (HALF_UP) to the precision
 * receive now = max(target - alreadyReceived, 0)
 * </pre>
 * Raw lines in another UOM than the co-product line are converted with the product's UOM conversion.
 * No DB access of its own: the conversion and the refusals are the caller's {@link ReceiveAsIssuedService}.
 */
@Builder
public class ReceiveAsIssuedQtyCalculator
{
	private static final int INTERMEDIATE_SCALE = 12;

	@NonNull private final ReceiveAsIssuedLines lines;
	@NonNull private final ReceiveAsIssuedLine coProductLine;
	/** real issued qty per order BOM line, in the co-product line's UOM; a missing line counts as 0 */
	@NonNull private final Map<PPOrderBOMLineId, Quantity> issuedQtyByLineId;
	/** absolute quantity already received (processed + draft), in the co-product line's UOM */
	@Nullable private final Quantity alreadyReceived;
	@NonNull private final UOMPrecision precision;
	@NonNull private final ReceiveAsIssuedService receiveAsIssuedService;

	/**
	 * @return quantity to receive now, in the co-product line's UOM; zero if there is nothing (more) to receive
	 * @throws org.adempiere.exceptions.AdempiereException if the co-product line has a quantity but cannot receive, see {@link ReceiveAsIssuedService#computeComponentsQtyPerFinishedGood}
	 */
	@NonNull
	public Quantity computeQtyToReceiveNow()
	{
		final UomId uomId = coProductLine.getUomId();
		final BigDecimal coProductQtyPerFGBD = coProductLine.getQtyPerFinishedGood().abs().toBigDecimal();
		if (coProductQtyPerFGBD.signum() == 0)
		{
			return Quantitys.zero(uomId);
		}

		final BigDecimal denominatorBD = receiveAsIssuedService.computeComponentsQtyPerFinishedGood(lines, coProductLine).toBigDecimal();

		Quantity issuedQty = Quantitys.zero(uomId);
		for (final ReceiveAsIssuedLine rawLine : lines.getRawLines())
		{
			final Quantity rawLineIssuedQty = issuedQtyByLineId.get(rawLine.getIdNotNull());
			if (rawLineIssuedQty != null)
			{
				issuedQty = issuedQty.add(rawLineIssuedQty);
			}
		}
		final BigDecimal numeratorBD = issuedQty.toBigDecimal();

		final BigDecimal targetBD = numeratorBD
				.multiply(coProductQtyPerFGBD)
				.divide(denominatorBD, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
				.setScale(precision.toInt(), RoundingMode.HALF_UP);

		final BigDecimal alreadyReceivedBD = alreadyReceived != null ? alreadyReceived.abs().toBigDecimal() : BigDecimal.ZERO;
		final BigDecimal qtyNowBD = targetBD.subtract(alreadyReceivedBD);
		return Quantitys.of(qtyNowBD.signum() > 0 ? qtyNowBD : BigDecimal.ZERO, uomId);
	}
}
