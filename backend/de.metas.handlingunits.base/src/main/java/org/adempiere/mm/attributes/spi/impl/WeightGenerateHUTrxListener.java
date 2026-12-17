package org.adempiere.mm.attributes.spi.impl;

/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.attribute.IHUAttributesBL;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.hutransaction.IHUTrxListener;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_Trx_Line;
import de.metas.handlingunits.storage.IHUItemStorage;
import de.metas.handlingunits.storage.IProductStorage;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UOMPrecision;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeCode;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Changes the weights of a VHU when a quantity is transferred between it and a document. Applies only to products with a net weight.
 * <ul>
 * <li>The VHU keeps its own net weight per piece. A VHU with a quantity but without a positive weight gets no weight, because its weight is not known.
 * <li>The weight of the product is used where the VHU does not tell its own weight per piece: it was empty before, it also contains another product,
 * or the reversal of a document gave a weight back before.
 * <li>The tare changes by the packaging weight of the product.
 * </ul>
 *
 * @author tsa
 * @implSpec <a href="http://dewiki908/mediawiki/index.php/06936_Packtischdialog_weights_%28103796014800%29">task</a>
 */
public class WeightGenerateHUTrxListener implements IHUTrxListener
{
	public static final WeightGenerateHUTrxListener instance = new WeightGenerateHUTrxListener();

	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);
	@NonNull private final IHUAttributesBL huAttributesBL = Services.get(IHUAttributesBL.class);
	private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);

	@Override
	public void trxLineProcessed(final IHUContext huContext, final I_M_HU_Trx_Line trxLine)
	{
		// In case we are adjusting the HU Storage based on Weight attribute,
		// then we shall not update the WeightNet attribute here again because we will double it. (08728)
		final boolean storageAdjustment = huContext.isPropertyTrue(IHUContext.PROPERTY_IsStorageAdjustmentFromWeightAttribute);
		if (storageAdjustment)
		{
			return;
		}

		final TrxWeightDeltas deltas = calculateTrxWeightDeltasIfApplies(trxLine);
		if (deltas == null || deltas.getNetDelta().isZero())
		{
			return;
		}

		final IAttributeStorage attributeStorage = getAttributeStorageIfApplies(huContext, trxLine);
		if (attributeStorage == null)
		{
			return;
		}
		final IWeightable weightable = Weightables.wrap(attributeStorage);
		if (!weightable.hasWeightNet())
		{
			return;
		}

		final VHUQtyChange qtyChange = getVHUQtyChange(huContext, trxLine);
		final boolean isWeightGivenBackByReversal = huContext.isPropertyTrue(IHUContext.PROPERTY_IsWeightGivenBackByReversal);
		final UOMPrecision weightPrecision = UOMPrecision.ofInt(weightable.getWeightNetUOM().getStdPrecision());
		final BigDecimal netDelta = toWeightUOM(deltas.getNetDelta(), qtyChange.getProductId(), weightable);
		final BigDecimal tareDelta = toWeightUOM(deltas.getTareDelta(), qtyChange.getProductId(), weightable);

		// IWeightable does not expose setWeightTare by design (Tare is structural / seeded);
		// follow AggregateHUTrxListener and write via the attribute storage directly.
		final AttributeCode weightNetAttribute = weightable.getWeightNetAttribute();
		final AttributeCode weightTareAttribute = weightable.getWeightTareAttribute();
		final boolean isTareChanged = tareDelta.signum() != 0 && weightable.hasWeightTare();

		final BigDecimal weightNetOld = getKnownWeightOrNull(attributeStorage, weightNetAttribute, qtyChange);
		final BigDecimal weightTareOld = isTareChanged ? getKnownWeightOrNull(attributeStorage, weightTareAttribute, qtyChange) : null;

		final BigDecimal weightNetNew = qtyChange.isOwnWeightPerPieceKnown() && !isWeightGivenBackByReversal
				? scaleWeight(weightNetOld, qtyChange, weightPrecision)
				: addWeight(weightNetOld, netDelta);
		// The emptied VHU takes all its net weight out of the HUs it is included in
		weightable.setWeightNet(qtyChange.isEmptied() ? BigDecimal.ZERO : weightNetNew);

		// WeightTare is not proportional to the qty, because it can contain packing materials.
		if (isTareChanged)
		{
			attributeStorage.setValue(weightTareAttribute, addWeight(weightTareOld, tareDelta));
			attributeStorage.pushUp();
		}

		if (qtyChange.isEmptied() && isKeepingWeightDifferenceWhenEmptied(trxLine))
		{
			if (isTareChanged)
			{
				attributeStorage.setValueNoPropagate(weightTareAttribute, computeWeightOfEmptiedVHU(weightTareOld, tareDelta));
			}
			// Last, because the callouts of WeightTare calculate WeightGross and from it WeightNet
			weightable.setWeightNetNoPropagate(computeWeightOfEmptiedVHU(weightNetOld, netDelta));
		}
	}

	private BigDecimal toWeightUOM(@NonNull final Quantity weight, @NonNull final ProductId productId, @NonNull final IWeightable weightable)
	{
		return uomConversionBL.convertQuantityTo(weight, productId, weightable.getWeightNetUOM()).toBigDecimal();
	}

	/**
	 * @return the weight of the VHU before the trx line, or null if it is not known: the VHU has a qty but no positive weight, or it was emptied in that state.
	 */
	@Nullable
	private BigDecimal getKnownWeightOrNull(
			@NonNull final IAttributeStorage attributeStorage,
			@NonNull final AttributeCode weightAttribute,
			@NonNull final VHUQtyChange qtyChange)
	{
		final BigDecimal weight = (BigDecimal)attributeStorage.getValue(weightAttribute);
		if (qtyChange.isEmptyBefore())
		{
			// A new VHU can also have no value: there is nothing in it yet, so its weight is zero
			return weight == null && !qtyChange.isDestroyed() ? BigDecimal.ZERO : weight;
		}
		return weight != null && weight.signum() > 0 ? weight : null;
	}

	/**
	 * @return the old weight in proportion to the qty; an unknown weight gives zero
	 */
	private static BigDecimal scaleWeight(@Nullable final BigDecimal weightOld, @NonNull final VHUQtyChange qtyChange, @NonNull final UOMPrecision weightPrecision)
	{
		return weightOld == null
				? BigDecimal.ZERO
				: weightOld.multiply(qtyChange.getQtyNew().toBigDecimal())
				.divide(qtyChange.getQtyOld().toBigDecimal(), weightPrecision.toInt(), RoundingMode.HALF_UP)
				.max(BigDecimal.ZERO);
	}

	/**
	 * @return the old weight plus the delta, never negative; an unknown weight gives zero
	 */
	private static BigDecimal addWeight(@Nullable final BigDecimal weightOld, @NonNull final BigDecimal weightDelta)
	{
		return weightOld == null ? BigDecimal.ZERO : weightOld.add(weightDelta).max(BigDecimal.ZERO);
	}

	/**
	 * An emptied VHU keeps by how much its weight differed from the product's weight, so that a reversal, which adds the product's weight, gets back to the old weight.
	 * It is negative if the VHU was lighter.
	 *
	 * @return null if the old weight was not known, so that a reversal does not calculate one
	 */
	@Nullable
	private static BigDecimal computeWeightOfEmptiedVHU(@Nullable final BigDecimal weightOld, @NonNull final BigDecimal weightDelta)
	{
		return weightOld == null ? null : weightOld.add(weightDelta);
	}

	/**
	 * @return false for a VHU which stays included in another HU and counts for its weight, i.e. an aggregate VHU. Other emptied VHUs are taken out of their parent.
	 */
	private boolean isKeepingWeightDifferenceWhenEmptied(@NonNull final I_M_HU_Trx_Line trxLine)
	{
		final I_M_HU_Item vhuItem = trxLine.getVHU_Item();
		return handlingUnitsBL.isPureVirtual(vhuItem) || handlingUnitsBL.isTopLevel(getVHU(vhuItem));
	}

	private I_M_HU getVHU(@NonNull final I_M_HU_Item vhuItem)
	{
		return handlingUnitsBL.getById(HuId.ofRepoId(vhuItem.getM_HU_ID()));
	}

	private VHUQtyChange getVHUQtyChange(@NonNull final IHUContext huContext, @NonNull final I_M_HU_Trx_Line trxLine)
	{
		final I_M_HU_Item vhuItem = trxLine.getVHU_Item();
		final ProductId productId = ProductId.ofRepoId(trxLine.getM_Product_ID());
		final I_C_UOM uom = IHUTrxBL.extractUOMOrNull(trxLine);

		// The storage already contains the qty of the trx line.
		final IHUItemStorage vhuStorage = huContext.getHUStorageFactory().getStorage(vhuItem);
		final Quantity qtyNew = Quantity.of(vhuStorage.getQty(productId, uom), uom);
		final boolean isOtherProductIncluded = vhuStorage.getProductStorages(huContext.getDate())
				.stream()
				.map(IProductStorage::getProductId)
				.anyMatch(otherProductId -> !otherProductId.equals(productId) && !vhuStorage.isEmpty(otherProductId));

		return VHUQtyChange.builder()
				.productId(productId)
				.qtyOld(qtyNew.subtract(Quantity.of(trxLine.getQty(), uom)))
				.qtyNew(qtyNew)
				.otherProductIncluded(isOtherProductIncluded)
				.destroyed(handlingUnitsBL.isDestroyed(getVHU(vhuItem)))
				.build();
	}

	@Value
	@Builder
	private static class VHUQtyChange
	{
		@NonNull ProductId productId;
		@NonNull Quantity qtyOld;
		@NonNull Quantity qtyNew;
		boolean otherProductIncluded;
		boolean destroyed;

		boolean isEmptyBefore() {return qtyOld.isZero() && !otherProductIncluded;}

		boolean isEmptied() {return qtyNew.isZero() && !otherProductIncluded;}

		/**
		 * With another product in the VHU, the weight of the VHU does not tell the weight of one piece.
		 */
		boolean isOwnWeightPerPieceKnown() {return qtyOld.isPositive() && !otherProductIncluded;}
	}

	/**
	 * Net + Tare deltas to apply on a VHU after a trx line was processed.
	 * Both are expressed in the trx UOM; the caller converts to the weight UOM.
	 */
	@Value
	private static class TrxWeightDeltas
	{
		Quantity netDelta;
		Quantity tareDelta;
	}

	/**
	 * Calculates the net and tare deltas for the trx line, derived from the product's
	 * master-data weights. Returns null when no derivation is possible (no qty,
	 * no product, no UOM, or no net weight on the product master).
	 */
	@Nullable
	private TrxWeightDeltas calculateTrxWeightDeltasIfApplies(final I_M_HU_Trx_Line trxLine)
	{
		// Get transaction UOM (NOT the weight UOM!)
		final I_C_UOM qtyUOM = IHUTrxBL.extractUOMOrNull(trxLine);
		if (qtyUOM == null)
		{
			return null;
		}

		// Get transaction Qty.
		final Quantity qty = Quantity.of(trxLine.getQty(), qtyUOM);
		if (qty.isZero())
		{
			return null;
		}

		// Get transaction Product.
		final I_M_Product product = IHUTrxBL.extractProductOrNull(trxLine);
		if (product == null)
		{
			return null;
		}

		final ProductId productId = ProductId.ofRepoId(product.getM_Product_ID());
		if (!huAttributesBL.isHUWeightCalculatedFromProduct(productId, qtyUOM))
		{
			return null;
		}

		// Product's weights (per-CU)
		final Quantity productNet = productBL.getNetWeight(product, qtyUOM).orElseThrow(() -> new AdempiereException("No net weight for " + productId));
		final Quantity productGross = productBL.getGrossWeight(product, qtyUOM).orElse(productNet);

		// Net and gross may carry different UOMs: net is hardcoded to KG (see IProductBL),
		// gross uses M_Product.GrossWeight_UOM_ID and may be e.g. grams. Normalise gross
		// to the net's UOM before subtracting so the per-CU tare delta is correct.
		// IUOMConversionBL.convertQuantityTo no-ops when source and target UOM already match.
		final Quantity productGrossInNetUOM = uomConversionBL.convertQuantityTo(productGross, productId, productNet.getUOM());

		// Calculate transaction's deltas (per-CU × qty).
		final Quantity netDelta = productNet.multiply(qty.toBigDecimal());

		// Per-CU packaging delta: only meaningful when gross > net. A misconfigured product
		// with gross <= net would produce a non-positive delta — same skip semantic as
		// WeightTareAttributeValueCallout.calculateProductPackagingDelta and
		// WeightTareDeltaTransferStrategy.computePerCUDelta, so the incremental and
		// recompute paths stay consistent.
		final Quantity productGrossNetDiff = productGrossInNetUOM.subtract(productNet);
		final Quantity tareDelta = productGrossNetDiff.isPositive()
				? productGrossNetDiff.multiply(qty.toBigDecimal())
				: productGrossNetDiff.toZero();

		return new TrxWeightDeltas(netDelta, tareDelta);
	}

	@Nullable
	private IAttributeStorage getAttributeStorageIfApplies(final IHUContext huContext, final I_M_HU_Trx_Line trxLine)
	{
		//
		// If there is no VHU involved in this transaction, then it does not apply
		final I_M_HU_Item vhuItem = trxLine.getVHU_Item();
		if (vhuItem == null || vhuItem.getM_HU_Item_ID() <= 0)
		{
			return null;
		}

		//
		// Make sure we are NOT transferring between HUs.
		// In that case we rely on the per-attribute transfer strategies registered on M_HU_PI_Attribute:
		//   - WeightNet  → RedistributeQtyHUAttributeTransferStrategy (proportional split by qty)
		//   - WeightTare → WeightTareDeltaTransferStrategy             (moves only the per-CU packaging delta;
		//                                                                packing material stays with the physical container)
		final I_M_HU_Trx_Line trxLineCounterpart = huTrxBL.retrieveCounterpartTrxLine(trxLine);
		if (trxLineCounterpart.getVHU_Item_ID() > 0)
		{
			return null;
		}

		//
		// Resolve the VHU's attribute storage from the trx line's VHU item id.
		final HuId vhuId = HuId.ofRepoId(vhuItem.getM_HU_ID());
		final I_M_HU vhu = handlingUnitsBL.getById(vhuId);
		return huContext.getHUAttributeStorageFactory().getAttributeStorage(vhu);
	}
}
