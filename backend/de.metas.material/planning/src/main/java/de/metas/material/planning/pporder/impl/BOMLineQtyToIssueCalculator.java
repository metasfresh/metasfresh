package de.metas.material.planning.pporder.impl;

import com.google.common.collect.ImmutableList;
import de.metas.logging.LogManager;
import de.metas.material.planning.pporder.BOMLineQtyToIssue;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.material.planning.pporder.UnroundedQtyConverter;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UomId;
import de.metas.util.Check;
import lombok.NonNull;
import org.adempiere.exceptions.NoUOMConversionException;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.slf4j.Logger;

import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Computes how much may be issued in total on a BOM line of a manufacturing order.
 * <p>
 * Usually that is the line's own required quantity. A Variant line may carry no quantity: its product replaces the product of its main line
 * (the Component or Packing line with the same variant group), so both lines share the quantity of the main line.
 * Example: Component 19.2 kg required.
 * <ul>
 * <li>6 kg issued on the Component: 13.2 kg of the Variant may be issued.
 * <li>18 kg issued on the Variant: 1.2 kg of the Component may be issued.
 * </ul>
 */
class BOMLineQtyToIssueCalculator
{
	private static final Logger logger = LogManager.getLogger(BOMLineQtyToIssueCalculator.class);

	@NonNull private final UnroundedQtyConverter qtyConverter;
	@NonNull private final Function<I_PP_Order_BOMLine, OrderBOMLineQuantities> quantitiesProvider;

	BOMLineQtyToIssueCalculator(
			@NonNull final IUOMConversionBL uomConversionBL,
			@NonNull final Function<I_PP_Order_BOMLine, OrderBOMLineQuantities> quantitiesProvider)
	{
		this.qtyConverter = new UnroundedQtyConverter(uomConversionBL);
		this.quantitiesProvider = quantitiesProvider;
	}

	/**
	 * @param orderBOMLines all BOM lines of the order
	 * @return quantities in the line's UOM
	 */
	@NonNull
	BOMLineQtyToIssue getTotalQtyToIssue(@NonNull final I_PP_Order_BOMLine bomLine, @NonNull final List<I_PP_Order_BOMLine> orderBOMLines)
	{
		final String variantGroup = bomLine.getVariantGroup();
		if (Check.isBlank(variantGroup))
		{
			return getOwnQtyToIssue(bomLine);
		}

		final ImmutableList<I_PP_Order_BOMLine> groupLines = orderBOMLines.stream()
				.filter(line -> Objects.equals(line.getVariantGroup(), variantGroup))
				.collect(ImmutableList.toImmutableList());
		try
		{
			if (isMainLine(bomLine))
			{
				return getQtyNotReplacedByVariants(bomLine, groupLines);
			}
			else if (isVariantWithoutQty(bomLine) && groupLines.stream().anyMatch(BOMLineQtyToIssueCalculator::isMainLine))
			{
				return getQtyTakenOverFromMainLines(bomLine, groupLines);
			}
			else
			{
				return getOwnQtyToIssue(bomLine);
			}
		}
		catch (final NoUOMConversionException ex)
		{
			// Not propagated: missing master data of one group must not make the whole order unusable.
			logger.warn("The quantities of variant group {} cannot be compared, so BOM line {} (PP_Order_ID={}) keeps its own quantity. Add the missing UOM conversion.",
					variantGroup, bomLine.getLine(), bomLine.getPP_Order_ID(), ex);
			return getOwnQtyToIssue(bomLine);
		}
	}

	private BOMLineQtyToIssue getOwnQtyToIssue(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		final OrderBOMLineQuantities quantities = quantitiesProvider.apply(bomLine);
		return BOMLineQtyToIssue.builder()
				.qty(quantities.getQtyRequired())
				.qtyReplacedByVariants(quantities.getQtyRequired().toZero())
				.toleranceSpec(quantities.getIssuingToleranceSpec())
				.build();
	}

	private BOMLineQtyToIssue getQtyNotReplacedByVariants(@NonNull final I_PP_Order_BOMLine mainLine, @NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		final Quantity qtyReplaced = UnroundedQtyConverter.withoutNoise(getQtyReplacedByVariants(mainLine, groupLines));
		if (qtyReplaced.isZero())
		{
			return getOwnQtyToIssue(mainLine);
		}

		final OrderBOMLineQuantities quantities = quantitiesProvider.apply(mainLine);
		final Quantity qty = roundOpenQtyUp(quantities.getQtyRequired().subtract(qtyReplaced), quantities);
		return BOMLineQtyToIssue.builder()
				.qty(qty)
				.qtyReplacedByVariants(qtyReplaced)
				.toleranceSpec(quantities.getIssuingToleranceSpec())
				.isVariantGroupFulfilled(isNothingLeft(quantities, qty) || quantities.isEnoughByTolerance(quantities.getQtyIssuedOrReceived().add(qtyReplaced)))
				.build();
	}

	private BOMLineQtyToIssue getQtyTakenOverFromMainLines(@NonNull final I_PP_Order_BOMLine variantLine, @NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		final OrderBOMLineQuantities variantQtys = quantitiesProvider.apply(variantLine);

		Quantity qtyOfGroup = variantQtys.getQtyRequired().toZero();
		for (final I_PP_Order_BOMLine groupLine : groupLines)
		{
			final OrderBOMLineQuantities groupLineQtys = quantitiesProvider.apply(groupLine);
			if (isMainLine(groupLine))
			{
				qtyOfGroup = qtyOfGroup.add(convert(groupLineQtys.getRemainingQtyToIssue().toZeroIfNegative(), groupLine, qtyOfGroup.getUomId()));
			}
			else if (isVariantWithoutQty(groupLine) && !isSameLine(groupLine, variantLine))
			{
				qtyOfGroup = qtyOfGroup.subtract(convert(groupLineQtys.getQtyIssuedOrReceived(), groupLine, qtyOfGroup.getUomId()));
			}
		}
		qtyOfGroup = roundOpenQtyUp(qtyOfGroup, variantQtys).toZeroIfNegative();

		// The booking of the issue checks the tolerance against the line's own quantity, so it would refuse more than that.
		final Quantity qtyMaxByTolerance = variantQtys.getQtyMaxByTolerance();

		return BOMLineQtyToIssue.builder()
				.qty(qtyMaxByTolerance != null ? qtyOfGroup.min(qtyMaxByTolerance) : qtyOfGroup)
				.qtyReplacedByVariants(variantQtys.getQtyRequired().toZero())
				.qtyMaxByTolerance(qtyMaxByTolerance)
				.isVariantGroupFulfilled(isNothingLeft(variantQtys, qtyOfGroup) || isEachMainLineCompleted(groupLines))
				.build();
	}

	private boolean isEachMainLineCompleted(@NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		return groupLines.stream()
				.filter(BOMLineQtyToIssueCalculator::isMainLine)
				.allMatch(mainLine -> isMainLineCompleted(mainLine, groupLines));
	}

	/** An issue within the issuing tolerance completes the line, although its variants could still take over the rest. */
	private boolean isMainLineCompleted(@NonNull final I_PP_Order_BOMLine mainLine, @NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		final OrderBOMLineQuantities quantities = quantitiesProvider.apply(mainLine);
		final BOMLineQtyToIssue qtyToIssue = getQtyNotReplacedByVariants(mainLine, groupLines);
		return qtyToIssue.isVariantGroupFulfilled()
				|| isNothingLeft(quantities, qtyToIssue.getQty())
				|| (quantities.getQtyIssuedOrReceived().signum() > 0 && quantities.isEnoughByTolerance(quantities.getQtyIssuedOrReceived()));
	}

	private static boolean isNothingLeft(@NonNull final OrderBOMLineQuantities quantities, @NonNull final Quantity qtyToIssue)
	{
		return quantities.getProjectedRemainingQtyToIssue(qtyToIssue).signum() <= 0;
	}

	/** Rounds what is still open, not what was issued: with 6 kg per piece, 11 open kg are 2 pieces. */
	private static Quantity roundOpenQtyUp(@NonNull final Quantity qtyToIssue, @NonNull final OrderBOMLineQuantities quantities)
	{
		final Quantity qtyOpen = quantities.getProjectedRemainingQtyToIssue(qtyToIssue);
		return quantities.getQtyIssuedOrReceived().add(UnroundedQtyConverter.roundToUOMPrecision(qtyOpen, RoundingMode.CEILING));
	}

	/**
	 * @return how much of the main line's open quantity was already issued on the Variant lines without quantity, not rounded.
	 * If the group has several main lines, the issues of the variants fill them up one after the other.
	 */
	private Quantity getQtyReplacedByVariants(@NonNull final I_PP_Order_BOMLine mainLine, @NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		final Quantity zero = quantitiesProvider.apply(mainLine).getQtyRequired().toZero();

		Quantity qtyIssuedOnVariants = zero;
		for (final I_PP_Order_BOMLine groupLine : groupLines)
		{
			if (isVariantWithoutQty(groupLine))
			{
				qtyIssuedOnVariants = qtyIssuedOnVariants.add(convert(quantitiesProvider.apply(groupLine).getQtyIssuedOrReceived(), groupLine, zero.getUomId()));
			}
		}
		if (qtyIssuedOnVariants.signum() <= 0)
		{
			return zero;
		}

		for (final I_PP_Order_BOMLine groupLine : groupLines)
		{
			if (!isMainLine(groupLine))
			{
				continue;
			}

			final Quantity qtyReplaced = convert(quantitiesProvider.apply(groupLine).getRemainingQtyToIssue(), groupLine, zero.getUomId())
					.toZeroIfNegative()
					.min(qtyIssuedOnVariants);
			if (isSameLine(groupLine, mainLine))
			{
				return qtyReplaced;
			}
			qtyIssuedOnVariants = qtyIssuedOnVariants.subtract(qtyReplaced);
		}
		return zero;
	}

	private Quantity convert(@NonNull final Quantity qty, @NonNull final I_PP_Order_BOMLine bomLine, @NonNull final UomId uomId)
	{
		return qtyConverter.convert(qty, ProductId.ofRepoId(bomLine.getM_Product_ID()), uomId);
	}

	private boolean isVariantWithoutQty(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		return isVariant(bomLine) && quantitiesProvider.apply(bomLine).getQtyRequired().isZero();
	}

	private static boolean isVariant(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		return extractComponentType(bomLine).isVariant();
	}

	private static boolean isMainLine(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		return extractComponentType(bomLine).isComponentOrPacking();
	}

	private static BOMComponentType extractComponentType(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		return BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType());
	}

	private static boolean isSameLine(@NonNull final I_PP_Order_BOMLine line1, @NonNull final I_PP_Order_BOMLine line2)
	{
		return PPOrderBOMLineId.equals(
				PPOrderBOMLineId.ofRepoId(line1.getPP_Order_BOMLine_ID()),
				PPOrderBOMLineId.ofRepoId(line2.getPP_Order_BOMLine_ID()));
	}
}
