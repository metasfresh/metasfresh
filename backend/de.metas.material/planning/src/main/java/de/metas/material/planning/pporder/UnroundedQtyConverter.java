package de.metas.material.planning.pporder;

import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UOMConversionContext;
import de.metas.uom.UOMConversionContext.Rounding;
import de.metas.uom.UOMPrecision;
import de.metas.uom.UomId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Converts quantities without rounding them to the target UOM, so that the caller can calculate first and round only the result.
 * {@link IUOMConversionBL} rounds each quantity up: 7 kg of a product with 6 kg per piece are 2 pieces there.
 */
@RequiredArgsConstructor
public class UnroundedQtyConverter
{
	private static final int CALCULATION_SCALE = 12;
	/** Drops the rest of a periodic number (e.g. 3 x 0.333333333334), so that it does not count as a further piece. */
	private static final UOMPrecision NOISE_FREE_PRECISION = UOMPrecision.ofInt(9);

	@NonNull private final IUOMConversionBL uomConversionBL;

	@NonNull
	public Quantity convert(@NonNull final Quantity qty, @NonNull final ProductId productId, @NonNull final UomId toUomId)
	{
		if (UomId.equals(qty.getUomId(), toUomId))
		{
			return qty;
		}

		final BigDecimal qtyBD = qty.toBigDecimal();
		final BigDecimal qtyConverted = uomConversionBL.convertQty(
				UOMConversionContext.of(productId, Rounding.PRESERVE_SCALE),
				qtyBD.setScale(Math.max(qtyBD.scale(), CALCULATION_SCALE)),
				qty.getUomId(),
				toUomId);
		return Quantitys.of(qtyConverted, toUomId);
	}

	/** How much of the target UOM fits into the given quantity: 7 kg of a product with 6 kg per piece are 1 piece. */
	@NonNull
	public Quantity convertRoundedDown(@NonNull final Quantity qty, @NonNull final ProductId productId, @NonNull final UomId toUomId)
	{
		return roundToUOMPrecision(convert(qty, productId, toUomId), RoundingMode.DOWN);
	}

	@NonNull
	public static Quantity withoutNoise(@NonNull final Quantity qty)
	{
		return qty.setScale(NOISE_FREE_PRECISION, RoundingMode.HALF_UP);
	}

	@NonNull
	public static Quantity roundToUOMPrecision(@NonNull final Quantity qty, @NonNull final RoundingMode roundingMode)
	{
		return withoutNoise(qty).setScale(qty.getUOMPrecision(), roundingMode);
	}
}
