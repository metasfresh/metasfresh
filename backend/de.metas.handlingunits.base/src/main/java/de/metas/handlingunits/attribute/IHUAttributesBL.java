/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2024 metas GmbH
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

package de.metas.handlingunits.attribute;

import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.product.ProductId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.adempiere.exceptions.NoUOMConversionException;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.api.IAttributeSet;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Attribute;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;

public interface IHUAttributesBL extends ISingletonService
{

	/**
	 * Gets underlying {@link I_M_HU} from given <code>attributeSet</code>.
	 * <p>
	 * If there is no underlying HU, this method will throw an exception
	 *
	 * @param attributeSet not null
	 * @return underlying HU; never return <code>null</code>
	 * @throws IllegalArgumentException if there is no underlying HU
	 */
	I_M_HU getM_HU(IAttributeSet attributeSet);

	/**
	 * Gets underlying {@link I_M_HU} from given <code>attributeSet</code>.
	 * <p>
	 * If there is no underlying HU, this method will return <code>null</code>.
	 *
	 * @return underlying HU or <code>null</code> if given <code>attributeSet</code> does not support HUs.
	 */
	I_M_HU getM_HU_OrNull(IAttributeSet attributeSet);

	/**
	 * Iterates the HU-tree of the given HU and sets the given attribute to the given attributeValue.
	 *
	 * @param onlyHUStatus may be <code>null</code> or empty. Otherwise, only HUs with the given status are updated. However, all HUs are iterated.
	 * @deprecated
	 */
	@Deprecated
	void updateHUAttributeRecursive(
			I_M_HU hu,
			I_M_Attribute attribute,
			@Nullable Object attributeValue,
			@Nullable String onlyHUStatus);

	void updateHUAttribute(@NonNull final I_M_HU destHU, @NonNull final I_M_HU sourceHU, @NonNull final AttributeCode attributeCode);

	void updateHUAttribute(@NonNull final IHUContext huContext, @NonNull final I_M_HU destHU, @NonNull final I_M_HU sourceHU, @NonNull final AttributeCode attributeCode);

	/**
	 * Iterates the HU-tree of the given HU and applies {@code request}. See
	 * {@link HUAttributeUpdateRequest} for the available options
	 * ({@code onlyHUStatus}, {@code onlyIfNotSet}).
	 * <p>
	 * For complex scenarios (distributing a weight onto an HU-tree) see
	 * {@link de.metas.handlingunits.attribute.propagation.IHUAttributePropagator} and
	 * {@link de.metas.handlingunits.attribute.strategy.IAttributeStrategy}.
	 */
	void updateHUAttributeRecursive(@NonNull HuId huId, @NonNull HUAttributeUpdateRequest request);

	/** Same as {@link #updateHUAttributeRecursive(HuId, HUAttributeUpdateRequest)} but skips re-loading the HU. */
	void updateHUAttributeRecursive(@NonNull I_M_HU hu, @NonNull HUAttributeUpdateRequest request);

	/** Bulk variant — apply {@code request} to each HU in {@code huIds}. */
	void updateHUAttributeRecursive(@NonNull Collection<HuId> huIds, @NonNull HUAttributeUpdateRequest request);

	/**
	 * @return quality discount percent (between 0...100); never return null
	 */
	BigDecimal getQualityDiscountPercent(I_M_HU hu);

	boolean isAutomaticallySetLotNumber();

	boolean isAutomaticallySetBestBeforeDate();

	void validateMandatoryShipmentAttributes(HuId huId, ProductId productId);

	void validateMandatoryPickingAttributes(HuId huId, ProductId productId);

	Optional<String> extractCommonAttributeValue(ImmutableSet<HuId> huIds, AttributeCode attributeCode);

	/**
	 * For each storage-relevant attribute (i.e. {@code M_Attribute.isStorageRelevant=true}) that all given HUs share a common value for,
	 * returns an {@link ImmutableAttributeSet} containing those common values. Missing attributes are treated as "common".
	 * Attributes where the HUs have different values, or which are not storage-relevant, are excluded.
	 */
	ImmutableAttributeSet extractCommonStorageRelevantAttributeSet(ImmutableSet<HuId> huIds);

	boolean areMandatoryPickingAttributesFulfilled(@NonNull HuId huId,
												   @NonNull ProductId productId);

	void transferAttributesForSingleProductHUs(@NonNull I_M_HU huFrom, @NonNull I_M_HU huTo);

	void updateHUAttribute(@NonNull HuId huId, @NonNull AttributeCode attributeCode, @Nullable Object attributeValue);

	@Nullable
	String getHUAttributeValue(@NonNull I_M_HU hu, @NonNull AttributeCode attributeCode);

	@Nullable
	IAttributeValue getAttributeValue(@NonNull I_M_HU hu, @NonNull AttributeCode attributeCode);

	Optional<IAttributeValue> getAttributeValueIfExists(@NonNull I_M_HU hu, @NonNull AttributeCode attributeCode);

	/**
	 * @return true if the product has a positive net weight in the given UOM, false if it has none
	 * @throws NoUOMConversionException if the product has a net weight which cannot be converted to the given UOM
	 */
	boolean isHUWeightCalculatedFromProduct(@NonNull ProductId productId, @NonNull I_C_UOM qtyUOM);
}
