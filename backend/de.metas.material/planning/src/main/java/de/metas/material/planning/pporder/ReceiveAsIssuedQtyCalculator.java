package de.metas.material.planning.pporder;

import com.google.common.collect.ImmutableList;
import de.metas.uom.UomId;
import lombok.Builder;
import lombok.NonNull;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Computes the quantity of a "Receive as issued" co-/by-product to receive right now:
 * <pre>
 * total = issued qty of all raw lines (Component + Variant, same UOM as the co-product line)
 *         * |co-product qty per finished good| / sum of qty per finished good of the raw Component lines
 * target = total, rounded once (HALF_UP) to the precision
 * receive now = max(target - alreadyReceived, 0)
 * </pre>
 * Pure arithmetic, no DB access.
 */
@Builder
public class ReceiveAsIssuedQtyCalculator
{
	private static final int INTERMEDIATE_SCALE = 12;

	@NonNull private final ReceiveAsIssuedLine coProductLine;
	@NonNull private final List<ReceiveAsIssuedLine> orderBOMLines;
	/** real issued qty per order BOM line, in the co-product line's UOM; a missing line counts as 0 */
	@NonNull private final Map<PPOrderBOMLineId, BigDecimal> issuedQtyByLineId;
	/** absolute quantity already received (processed + draft) */
	@Nullable private final BigDecimal alreadyReceived;
	private final int precision;
	/** only called when the co-product line and the raw Component lines mix percentage and non-percentage lines */
	@Nullable private final Function<PPOrderBOMLineId, BigDecimal> qtyPerFinishedGoodResolver;

	public BigDecimal computeQtyToReceiveNow()
	{
		final UomId uomId = coProductLine.getUomId();

		final ImmutableList<ReceiveAsIssuedLine> countingLines = orderBOMLines.stream()
				.filter(line -> isCountingType(line.getComponentType()))
				.filter(line -> UomId.equals(line.getUomId(), uomId))
				.collect(ImmutableList.toImmutableList());
		final ImmutableList<ReceiveAsIssuedLine> countingComponentLines = countingLines.stream()
				.filter(line -> line.getComponentType() == BOMComponentType.Component)
				.collect(ImmutableList.toImmutableList());
		if (countingComponentLines.isEmpty())
		{
			return BigDecimal.ZERO;
		}

		final BigDecimal numerator = countingLines.stream()
				.map(line -> issuedQtyByLineId.get(line.getId()))
				.filter(qty -> qty != null)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		final QtyPerFGMode mode = computeMode(countingComponentLines);
		final BigDecimal coProductQtyPerFG = qtyPerFinishedGood(mode, coProductLine).abs();
		final BigDecimal denominator = countingComponentLines.stream()
				.map(line -> qtyPerFinishedGood(mode, line))
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		if (coProductQtyPerFG.signum() == 0 || denominator.signum() <= 0)
		{
			return BigDecimal.ZERO;
		}

		final BigDecimal target = numerator
				.multiply(coProductQtyPerFG)
				.divide(denominator, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
				.setScale(precision, RoundingMode.HALF_UP);

		final BigDecimal qtyNow = target.subtract(alreadyReceived != null ? alreadyReceived.abs() : BigDecimal.ZERO);
		return qtyNow.signum() > 0 ? qtyNow : BigDecimal.ZERO;
	}

	private static boolean isCountingType(final BOMComponentType type)
	{
		return type == BOMComponentType.Component || type == BOMComponentType.Variant;
	}

	private QtyPerFGMode computeMode(final List<ReceiveAsIssuedLine> countingComponentLines)
	{
		final boolean coProductPercentage = coProductLine.isQtyPercentage();
		final boolean allSame = countingComponentLines.stream().allMatch(line -> line.isQtyPercentage() == coProductPercentage);
		if (allSame)
		{
			return coProductPercentage ? QtyPerFGMode.PERCENTAGE : QtyPerFGMode.QTY_BOM;
		}
		return QtyPerFGMode.RESOLVER;
	}

	private enum QtyPerFGMode
	{
		PERCENTAGE, QTY_BOM, RESOLVER
	}

	private BigDecimal qtyPerFinishedGood(final QtyPerFGMode mode, final ReceiveAsIssuedLine line)
	{
		switch (mode)
		{
			case PERCENTAGE:
				return line.getQtyBatchOrZero();
			case QTY_BOM:
				return line.getQtyBOMOrZero();
			default:
				if (qtyPerFinishedGoodResolver == null)
				{
					throw new IllegalStateException("qtyPerFinishedGoodResolver is required for mixed percentage / quantity lines");
				}
				final BigDecimal qty = qtyPerFinishedGoodResolver.apply(line.getId());
				return qty != null ? qty : BigDecimal.ZERO;
		}
	}
}
