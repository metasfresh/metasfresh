package de.metas.material.planning.pporder.impl;

import com.google.common.collect.ImmutableList;
import de.metas.logging.LogManager;
import de.metas.material.planning.pporder.BOMLineQtyToIssue;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.product.IssuingToleranceSpec;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UomId;
import de.metas.util.Check;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.NoUOMConversionException;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.slf4j.Logger;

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
@RequiredArgsConstructor
class BOMLineQtyToIssueCalculator
{
	private static final Logger logger = LogManager.getLogger(BOMLineQtyToIssueCalculator.class);

	@NonNull private final IUOMConversionBL uomConversionBL;
	@NonNull private final Function<I_PP_Order_BOMLine, OrderBOMLineQuantities> quantitiesProvider;

	/**
	 * @param orderBOMLines all BOM lines of the order
	 * @return quantities in the line's UOM
	 */
	@NonNull
	BOMLineQtyToIssue getQtyToIssue(@NonNull final I_PP_Order_BOMLine bomLine, @NonNull final List<I_PP_Order_BOMLine> orderBOMLines)
	{
		final OrderBOMLineQuantities quantities = quantitiesProvider.apply(bomLine);
		final BOMLineQtyToIssue ownQtyToIssue = BOMLineQtyToIssue.of(quantities.getQtyRequired(), quantities.getIssuingToleranceSpec(), false, false);

		final String variantGroup = bomLine.getVariantGroup();
		if (Check.isBlank(variantGroup))
		{
			return ownQtyToIssue;
		}

		final ImmutableList<I_PP_Order_BOMLine> groupLines = orderBOMLines.stream()
				.filter(line -> Objects.equals(line.getVariantGroup(), variantGroup))
				.collect(ImmutableList.toImmutableList());
		try
		{
			if (isMainLine(bomLine))
			{
				final Quantity qtyReplaced = getQtyReplacedByVariants(bomLine, groupLines);
				if (qtyReplaced.isZero())
				{
					return ownQtyToIssue;
				}

				final Quantity qty = quantities.getQtyRequired().subtract(qtyReplaced);
				return BOMLineQtyToIssue.of(qty, quantities.getIssuingToleranceSpec(), isNothingLeft(quantities, qty), false);
			}
			else if (isVariantWithoutQty(bomLine) && groupLines.stream().anyMatch(BOMLineQtyToIssueCalculator::isMainLine))
			{
				return getQtyTakenOverFromMainLines(bomLine, groupLines);
			}
			else
			{
				return ownQtyToIssue;
			}
		}
		catch (final NoUOMConversionException ex)
		{
			// Not propagated: missing master data of one group must not make the whole order unusable.
			logger.warn("The quantities of variant group {} cannot be compared, so BOM line {} (PP_Order_ID={}) keeps its own quantity. Add the missing UOM conversion.",
					variantGroup, bomLine.getLine(), bomLine.getPP_Order_ID(), ex);
			return ownQtyToIssue;
		}
	}

	private BOMLineQtyToIssue getQtyTakenOverFromMainLines(@NonNull final I_PP_Order_BOMLine variantLine, @NonNull final List<I_PP_Order_BOMLine> groupLines)
	{
		final OrderBOMLineQuantities variantQtys = quantitiesProvider.apply(variantLine);

		Quantity result = variantQtys.getQtyRequired().toZero();
		for (final I_PP_Order_BOMLine groupLine : groupLines)
		{
			final OrderBOMLineQuantities groupLineQtys = quantitiesProvider.apply(groupLine);
			if (isMainLine(groupLine))
			{
				result = result.add(convert(groupLineQtys.getRemainingQtyToIssue(), groupLine, result.getUomId()));
			}
			else if (isVariant(groupLine) && !isSameLine(groupLine, variantLine))
			{
				// a variant's own required quantity is an alternative to the main line's one, so only its issues count
				result = result.subtract(convert(groupLineQtys.getQtyIssuedOrReceived(), groupLine, result.getUomId()));
			}
		}
		result = result.toZeroIfNegative();

		final boolean nothingLeftInVariantGroup = isNothingLeft(variantQtys, result);
		final IssuingToleranceSpec toleranceSpec = variantQtys.getIssuingToleranceSpec();
		if (toleranceSpec == null)
		{
			return BOMLineQtyToIssue.of(result, null, nothingLeftInVariantGroup, false);
		}

		// An issuing tolerance is checked against the line's own quantity when the issue is booked, so more than that would be refused there.
		final Quantity resultAllowed = result.min(toleranceSpec.addTo(variantQtys.getQtyRequired()));
		return BOMLineQtyToIssue.of(resultAllowed, null, nothingLeftInVariantGroup, !nothingLeftInVariantGroup && isNothingLeft(variantQtys, resultAllowed));
	}

	private static boolean isNothingLeft(@NonNull final OrderBOMLineQuantities quantities, @NonNull final Quantity qtyToIssue)
	{
		return quantities.getProjectedRemainingQtyToIssue(qtyToIssue).signum() <= 0;
	}

	/**
	 * @return how much of the main line's open quantity was already issued on the Variant lines without quantity.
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
		return uomConversionBL.convertQuantityTo(qty, ProductId.ofRepoId(bomLine.getM_Product_ID()), uomId);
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
