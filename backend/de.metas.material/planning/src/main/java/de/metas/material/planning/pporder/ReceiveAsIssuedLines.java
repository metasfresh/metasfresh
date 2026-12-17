package de.metas.material.planning.pporder;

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
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.EqualsAndHashCode;
import lombok.NonNull;
import lombok.ToString;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.exceptions.NoUOMConversionException;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.IProductBOMBL;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;

import java.util.Collection;
import java.util.Objects;

/**
 * The lines of one BOM (of a production order or of a product BOM) as {@link ReceiveAsIssuedLine}s,
 * with what "Receive as issued" needs to know about them.
 */
@EqualsAndHashCode
@ToString
public final class ReceiveAsIssuedLines
{
	private static final AdMessageKey MSG_NoUOMConversion = AdMessageKey.of("de.metas.material.planning.pporder.ReceiveAsIssuedLines.NoUOMConversion");
	private static final AdMessageKey MSG_NoRawQtyPerFinishedGood = AdMessageKey.of("de.metas.material.planning.pporder.ReceiveAsIssuedLines.NoRawQtyPerFinishedGood");

	private final ImmutableList<ReceiveAsIssuedLine> lines;

	private ReceiveAsIssuedLines(@NonNull final Collection<ReceiveAsIssuedLine> lines)
	{
		this.lines = ImmutableList.copyOf(lines);
	}

	public static ReceiveAsIssuedLines of(@NonNull final Collection<ReceiveAsIssuedLine> lines)
	{
		return new ReceiveAsIssuedLines(lines);
	}

	/**
	 * @param bomLines the lines of the given product BOM
	 */
	public static ReceiveAsIssuedLines ofProductBOM(@NonNull final I_PP_Product_BOM bom, @NonNull final Collection<I_PP_Product_BOMLine> bomLines)
	{
		final IProductBOMBL productBOMBL = Services.get(IProductBOMBL.class);
		return of(bomLines.stream()
				.map(bomLine -> {
					final BOMComponentIssueMethod issueMethod = BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod());
					return ReceiveAsIssuedLine.builder()
							.productId(ProductId.ofRepoId(bomLine.getM_Product_ID()))
							.componentType(BOMComponentType.ofCode(bomLine.getComponentType()))
							.variantGroup(bomLine.getVariantGroup())
							.qtyPerFinishedGood(productBOMBL.toQtyCalculationsBOMLine(bomLine, bom).getQtyRequiredForOneFinishedGood())
							.receiveAsIssued(issueMethod != null && issueMethod.isReceiveAsIssued())
							.build();
				})
				.collect(ImmutableList.toImmutableList()));
	}

	/** converts with the product's UOM conversion, keeping the scale of the quantity (a small quantity per finished good must not be rounded to the target UOM's precision) */
	public static QuantityUOMConverter defaultUomConverter()
	{
		final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
		return (qty, productId, targetUomId) -> uomConversionBL.convertQuantityTo(
				qty,
				UOMConversionContext.of(productId, UOMConversionContext.Rounding.PRESERVE_SCALE),
				targetUomId);
	}

	/**
	 * The raw lines, whose issues feed the co-/by-product lines: the Component lines and the Variant lines that stand in for one of them,
	 * i.e. whose variant group is the one of a Component line. Another Variant line (e.g. the variant of a packing line) is no raw line.
	 */
	public ImmutableList<ReceiveAsIssuedLine> getRawLines()
	{
		final ImmutableSet<String> componentVariantGroups = lines.stream()
				.filter(line -> line.getComponentType().isComponent())
				.map(ReceiveAsIssuedLine::getVariantGroup)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());

		return lines.stream()
				.filter(line -> line.getComponentType().isComponent()
						|| (line.getComponentType().isVariant() && line.getVariantGroup() != null && componentVariantGroups.contains(line.getVariantGroup())))
				.collect(ImmutableList.toImmutableList());
	}

	public boolean isRawLine(@NonNull final PPOrderBOMLineId id)
	{
		return getRawLines().stream().anyMatch(line -> PPOrderBOMLineId.equals(line.getId(), id));
	}

	public ImmutableList<ReceiveAsIssuedLine> getReceiveAsIssuedCoProductLines()
	{
		return lines.stream()
				.filter(ReceiveAsIssuedLine::isReceiveAsIssuedCoProduct)
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * Fails if any of the "Receive as issued" co-/by-product lines could not receive, see {@link #assertCanReceive(ReceiveAsIssuedLine, QuantityUOMConverter)}.
	 */
	public void assertCanReceive()
	{
		final QuantityUOMConverter uomConverter = defaultUomConverter();
		getReceiveAsIssuedCoProductLines().forEach(coProductLine -> assertCanReceive(coProductLine, uomConverter));
	}

	/**
	 * Fails if the given co-/by-product line could not receive, so that a raw issue would not silently book nothing.
	 * A co-/by-product line without quantity is fine: it has nothing to receive.
	 *
	 * @see #computeComponentsQtyPerFinishedGood(ReceiveAsIssuedLine, QuantityUOMConverter)
	 */
	public void assertCanReceive(@NonNull final ReceiveAsIssuedLine coProductLine, @NonNull final QuantityUOMConverter uomConverter)
	{
		if (!coProductLine.getQtyPerFinishedGood().isZero())
		{
			computeComponentsQtyPerFinishedGood(coProductLine, uomConverter);
		}
	}

	/**
	 * @return the sum of the Component lines' quantity per finished good, in the UOM of the given co-/by-product line
	 * @throws AdempiereException if a Component or Variant line cannot be converted to that UOM, or if the Component lines have no quantity at all
	 */
	@NonNull
	public Quantity computeComponentsQtyPerFinishedGood(
			@NonNull final ReceiveAsIssuedLine coProductLine,
			@NonNull final QuantityUOMConverter uomConverter)
	{
		final UomId coProductUomId = coProductLine.getUomId();

		Quantity componentsQty = Quantitys.zero(coProductUomId);
		for (final ReceiveAsIssuedLine rawLine : getRawLines())
		{
			// a Variant line is not part of the sum, but its issues count, so it needs the conversion too
			final Quantity qtyInCoProductUom = convertTo(rawLine, coProductLine, uomConverter);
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

	private static Quantity convertTo(
			@NonNull final ReceiveAsIssuedLine rawLine,
			@NonNull final ReceiveAsIssuedLine coProductLine,
			@NonNull final QuantityUOMConverter uomConverter)
	{
		final UomId targetUomId = coProductLine.getUomId();
		if (UomId.equals(rawLine.getUomId(), targetUomId))
		{
			return rawLine.getQtyPerFinishedGood();
		}

		try
		{
			return uomConverter.convertQuantityTo(rawLine.getQtyPerFinishedGood(), rawLine.getProductId(), targetUomId);
		}
		catch (final NoUOMConversionException ex)
		{
			throw newNoUOMConversionException(rawLine.getProductId(), rawLine.getUomId(), coProductLine, ex);
		}
	}

	/**
	 * @return the refusal for a raw material that cannot be converted to the unit of the co-/by-product line
	 */
	@NonNull
	public static AdempiereException newNoUOMConversionException(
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

	private static String productName(@NonNull final ProductId productId)
	{
		return Services.get(IProductBL.class).getProductValueAndName(productId);
	}

	private static String uomSymbol(@NonNull final UomId uomId)
	{
		return Services.get(IUOMDAO.class).getById(uomId).getUOMSymbol();
	}
}
