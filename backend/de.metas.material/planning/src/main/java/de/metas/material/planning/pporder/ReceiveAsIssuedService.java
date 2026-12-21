package de.metas.material.planning.pporder;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.i18n.AdMessageKey;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.QuantityUOMConverter;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UOMConversionContext;
import de.metas.uom.UOMPrecision;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.exceptions.NoUOMConversionException;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.IProductBOMBL;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * What "Receive as issued" needs the services for: building the {@link ReceiveAsIssuedLines} of a product BOM,
 * the UOM conversion, and the checks and refusals that name products and UOMs.
 * {@link ReceiveAsIssuedLines} and {@link ReceiveAsIssuedQtyCalculator} stay free of service lookups.
 */
@Service
public class ReceiveAsIssuedService
{
	private static final AdMessageKey MSG_NoUOMConversion = AdMessageKey.of("de.metas.material.planning.pporder.ReceiveAsIssuedService.NoUOMConversion");
	private static final AdMessageKey MSG_NoRawQtyPerFinishedGood = AdMessageKey.of("de.metas.material.planning.pporder.ReceiveAsIssuedService.NoRawQtyPerFinishedGood");

	/** digits a converted quantity keeps, so that no conversion rounds before the one rounding of the co-product total */
	private static final UOMPrecision CONVERSION_PRECISION = UOMPrecision.ofInt(12);

	@NonNull private final IProductBOMBL productBOMBL = Services.get(IProductBOMBL.class);
	@NonNull private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IProductBL productBL = Services.get(IProductBL.class);

	@VisibleForTesting
	public static ReceiveAsIssuedService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(ReceiveAsIssuedService.class, ReceiveAsIssuedService::new);
	}

	/**
	 * Converts a quantity of a raw material to the UOM of the given co-/by-product line, with the raw product's UOM conversion.
	 *
	 * @throws AdempiereException if the raw material cannot be converted to that UOM, naming both products and both UOMs
	 */
	@NonNull
	public Quantity convertToCoProductUom(
			@NonNull final Quantity qty,
			@NonNull final ProductId rawProductId,
			@NonNull final ReceiveAsIssuedLine coProductLine)
	{
		final UomId targetUomId = coProductLine.getUomId();
		if (UomId.equals(qty.getUomId(), targetUomId))
		{
			return qty;
		}

		try
		{
			return getUomConverter().convertQuantityTo(qty, rawProductId, targetUomId);
		}
		catch (final NoUOMConversionException ex)
		{
			throw newNoUOMConversionException(rawProductId, qty.getUomId(), coProductLine, ex);
		}
	}

	/**
	 * Converts with the product's UOM conversion. The quantity gets {@link #CONVERSION_PRECISION} digits first and the conversion keeps them
	 * ({@link UOMConversionContext.Rounding#PRESERVE_SCALE} keeps at least the scale of the quantity),
	 * so a small quantity of few digits (e.g. an issue of {@code 1} PCE) is not rounded to the target UOM's precision before the total is rounded once.
	 */
	@NonNull
	private QuantityUOMConverter getUomConverter()
	{
		return (qty, productId, targetUomId) -> uomConversionBL.convertQuantityTo(
				qty.toBigDecimal().scale() >= CONVERSION_PRECISION.toInt() ? qty : qty.setScale(CONVERSION_PRECISION, RoundingMode.HALF_UP),
				UOMConversionContext.of(productId, UOMConversionContext.Rounding.PRESERVE_SCALE),
				targetUomId);
	}

	/**
	 * Only the lines that "Receive as issued" works with get their quantity per finished good computed: the raw lines (Component lines and the Variant lines of their variant groups)
	 * and the "Receive as issued" lines. The quantity of another line (e.g. a packing line) is not needed, and computing it can fail for no reason that matters here.
	 *
	 * @param bomLines the lines of the given product BOM
	 */
	@NonNull
	private ReceiveAsIssuedLines ofProductBOM(@NonNull final I_PP_Product_BOM bom, @NonNull final Collection<I_PP_Product_BOMLine> bomLines)
	{
		final ImmutableSet<String> componentVariantGroups = ReceiveAsIssuedLines.componentVariantGroups(
				bomLines,
				bomLine -> BOMComponentType.ofCode(bomLine.getComponentType()),
				I_PP_Product_BOMLine::getVariantGroup);

		return ReceiveAsIssuedLines.of(bomLines.stream()
				.map(bomLine -> ReceiveAsIssuedLine.ofBOMLineValues(
						null,
						ProductId.ofRepoId(bomLine.getM_Product_ID()),
						bomLine.getComponentType(),
						bomLine.getVariantGroup(),
						isQtyNeeded(bomLine, componentVariantGroups)
								? productBOMBL.toQtyCalculationsBOMLine(bomLine, bom).getQtyRequiredForOneFinishedGood()
								: Quantitys.zero(UomId.ofRepoId(bomLine.getC_UOM_ID())),
						bomLine.getIssueMethod()))
				.collect(ImmutableList.toImmutableList()));
	}

	private static boolean isQtyNeeded(@NonNull final I_PP_Product_BOMLine bomLine, @NonNull final Set<String> componentVariantGroups)
	{
		return BOMComponentIssueMethod.isReceiveAsIssued(bomLine.getIssueMethod())
				|| ReceiveAsIssuedLines.isRawLine(BOMComponentType.ofCode(bomLine.getComponentType()), bomLine.getVariantGroup(), componentVariantGroups);
	}

	/**
	 * Fails if any of the "Receive as issued" co-/by-product lines of the given product BOM could not receive, see {@link #assertCanReceive(ReceiveAsIssuedLines, ReceiveAsIssuedLine)}.
	 *
	 * @param bomLines the lines of the given product BOM
	 */
	public void assertCanReceive(@NonNull final I_PP_Product_BOM bom, @NonNull final Collection<I_PP_Product_BOMLine> bomLines)
	{
		// without such a line there is nothing to check and no quantity to compute
		if (bomLines.stream().noneMatch(bomLine -> BOMComponentIssueMethod.isReceiveAsIssued(bomLine.getIssueMethod())))
		{
			return;
		}

		assertCanReceive(ofProductBOM(bom, bomLines));
	}

	/**
	 * Fails if any of the "Receive as issued" co-/by-product lines could not receive, see {@link #assertCanReceive(ReceiveAsIssuedLines, ReceiveAsIssuedLine)}.
	 */
	public void assertCanReceive(@NonNull final ReceiveAsIssuedLines lines)
	{
		lines.getReceiveAsIssuedCoProductLines().forEach(coProductLine -> assertCanReceive(lines, coProductLine));
	}

	/**
	 * Fails if the given co-/by-product line could not receive, so that a raw issue would not silently book nothing.
	 * A co-/by-product line without quantity is fine: it has nothing to receive.
	 *
	 * @see #computeComponentsQtyPerFinishedGood(ReceiveAsIssuedLines, ReceiveAsIssuedLine)
	 */
	public void assertCanReceive(@NonNull final ReceiveAsIssuedLines lines, @NonNull final ReceiveAsIssuedLine coProductLine)
	{
		if (!coProductLine.getQtyPerFinishedGood().isZero())
		{
			computeComponentsQtyPerFinishedGood(lines, coProductLine);
			lines.getRawLines().forEach(rawLine -> assertCatchUomConvertible(rawLine, coProductLine));
		}
	}

	/**
	 * The issue of a weighed raw product (see {@link #getWeighedCatchUomId(ProductId)}) converts the real weight, in the catch UOM, to the UOM of the co-/by-product line;
	 * the conversion of the raw line's own UOM does not tell that this one exists.
	 */
	private void assertCatchUomConvertible(@NonNull final ReceiveAsIssuedLine rawLine, @NonNull final ReceiveAsIssuedLine coProductLine)
	{
		final ProductId rawProductId = rawLine.getProductId();
		getWeighedCatchUomId(rawProductId)
				.ifPresent(catchUomId -> convertToCoProductUom(Quantitys.of(BigDecimal.ONE, catchUomId), rawProductId, coProductLine));
	}

	/**
	 * @return the catch UOM of the given product if it is a weighed product, i.e. its catch UOM is set and is not its stock UOM; empty otherwise
	 */
	@NonNull
	public Optional<UomId> getWeighedCatchUomId(@NonNull final ProductId productId)
	{
		return productBL.getCatchUOMId(productId)
				.filter(catchUomId -> !UomId.equals(catchUomId, productBL.getStockUOMId(productId)));
	}

	/**
	 * @return the sum of the Component lines' quantity per finished good, in the UOM of the given co-/by-product line
	 * @throws AdempiereException if a Component or Variant line cannot be converted to that UOM, or if the Component lines have no quantity at all
	 */
	@NonNull
	public Quantity computeComponentsQtyPerFinishedGood(@NonNull final ReceiveAsIssuedLines lines, @NonNull final ReceiveAsIssuedLine coProductLine)
	{
		Quantity componentsQty = Quantitys.zero(coProductLine.getUomId());
		for (final ReceiveAsIssuedLine rawLine : lines.getRawLines())
		{
			// a Variant line is not part of the sum, but its issues count, so it needs the conversion too
			final Quantity qtyInCoProductUom = convertTo(rawLine, coProductLine);
			if (rawLine.getComponentType().isComponent())
			{
				componentsQty = componentsQty.add(qtyInCoProductUom);
			}
		}

		if (!componentsQty.isPositive())
		{
			throw new AdempiereException(MSG_NoRawQtyPerFinishedGood, productName(coProductLine.getProductId()));
		}
		return componentsQty;
	}

	private Quantity convertTo(@NonNull final ReceiveAsIssuedLine rawLine, @NonNull final ReceiveAsIssuedLine coProductLine)
	{
		return convertToCoProductUom(rawLine.getQtyPerFinishedGood(), rawLine.getProductId(), coProductLine);
	}

	/**
	 * @return the refusal for a raw material that cannot be converted to the unit of the co-/by-product line
	 */
	@NonNull
	private AdempiereException newNoUOMConversionException(
			@NonNull final ProductId rawProductId,
			@NonNull final UomId rawUomId,
			@NonNull final ReceiveAsIssuedLine coProductLine,
			@NonNull final NoUOMConversionException cause)
	{
		return new AdempiereException(MSG_NoUOMConversion,
				productName(rawProductId),
				uomSymbol(rawUomId),
				uomSymbol(coProductLine.getUomId()),
				productName(coProductLine.getProductId()))
				.setParameter("cause", cause.getMessage());
	}

	private String productName(@NonNull final ProductId productId)
	{
		return productBL.getProductValueAndName(productId);
	}

	private String uomSymbol(@NonNull final UomId uomId)
	{
		return uomDAO.getById(uomId).getUOMSymbol();
	}
}
