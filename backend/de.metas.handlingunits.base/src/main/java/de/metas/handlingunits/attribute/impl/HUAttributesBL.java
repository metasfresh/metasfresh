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

package de.metas.handlingunits.attribute.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.HUIteratorListenerAdapter;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUAware;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.IMutableHUContext;
import de.metas.handlingunits.allocation.IHUContextProcessorExecutor;
import de.metas.handlingunits.attribute.HUAttributeConstants;
import de.metas.handlingunits.attribute.HUAttributeUpdateRequest;
import de.metas.handlingunits.attribute.IAttributeValue;
import de.metas.handlingunits.attribute.IHUAttributesBL;
import de.metas.handlingunits.attribute.IHUAttributesDAO;
import de.metas.handlingunits.attribute.IHUTransactionAttributeBuilder;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.storage.IAttributeStorageFactory;
import de.metas.handlingunits.attribute.storage.IAttributeStorageFactoryService;
import de.metas.handlingunits.attribute.strategy.IHUAttributeTransferRequest;
import de.metas.handlingunits.attribute.strategy.impl.HUAttributeTransferRequestBuilder;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.impl.HUIterator;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Attribute;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.handlingunits.storage.IHUStorage;
import de.metas.handlingunits.storage.IHUStorageFactory;
import de.metas.i18n.AdMessageKey;
import de.metas.logging.LogManager;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.Check;
import de.metas.util.ILoggable;
import de.metas.util.Loggables;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.AttributeValueType;
import org.adempiere.mm.attributes.api.Attribute;
import org.adempiere.mm.attributes.api.IAttributeDAO;
import org.adempiere.mm.attributes.api.IAttributeSet;
import org.adempiere.mm.attributes.api.IAttributesBL;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.model.PlainContextAware;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.IContextAware;
import org.adempiere.util.lang.IMutable;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Attribute;
import org.compiere.util.Env;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class HUAttributesBL implements IHUAttributesBL
{

	private final static Logger logger = LogManager.getLogger(HUAttributesBL.class);

	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IAttributeStorageFactoryService attributeStorageFactoryService = Services.get(IAttributeStorageFactoryService.class);
	private final IAttributeDAO attributeDAO = Services.get(IAttributeDAO.class);
	private final IAttributesBL attributesBL = Services.get(IAttributesBL.class);
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);

	private final IHUAttributesDAO huAttributesDAO = Services.get(IHUAttributesDAO.class);

	private final AdMessageKey MSG_MandatoryOnPicking = AdMessageKey.of("M_AttributeUse_MandatoryOnPicking");
	private final AdMessageKey MSG_MandatoryOnShipment = AdMessageKey.of("M_AttributeUse_MandatoryOnShipment");

	@Override
	@Nullable
	public I_M_HU getM_HU_OrNull(@Nullable final IAttributeSet attributeSet)
	{
		if (attributeSet instanceof IHUAware)
		{
			final IHUAware huAware = (IHUAware)attributeSet;
			return huAware.getM_HU();
		}
		else
		{
			return null;
		}
	}

	@Override
	public I_M_HU getM_HU(@NonNull final IAttributeSet attributeSet)
	{
		final I_M_HU hu = getM_HU_OrNull(attributeSet);
		if (hu == null)
		{
			throw new IllegalArgumentException("Cannot get M_HU from " + attributeSet);
		}

		return hu;
	}

	@Override
	public void updateHUAttribute(@NonNull final I_M_HU destHU, @NonNull final I_M_HU sourceHU, @NonNull final AttributeCode attributeCode)
	{
		final IHUStorageFactory storageFactory = handlingUnitsBL.getStorageFactory();
		final IAttributeStorageFactory huAttributeStorageFactory = attributeStorageFactoryService.createHUAttributeStorageFactory(storageFactory);

		updateHUAttribute(huAttributeStorageFactory, destHU, sourceHU, attributeCode);
	}

	@Override
	public void updateHUAttribute(
			@NonNull final IHUContext huContext,
			@NonNull final I_M_HU destHU,
			@NonNull final I_M_HU sourceHU,
			@NonNull final AttributeCode attributeCode)
	{
		final IAttributeStorageFactory attributesStorageFactory = huContext.getHUAttributeStorageFactory();
		updateHUAttribute(attributesStorageFactory, destHU, sourceHU, attributeCode);
	}

	private void updateHUAttribute(
			@NonNull final IAttributeStorageFactory huAttributeStorageFactory,
			@NonNull final I_M_HU destHU,
			@NonNull final I_M_HU sourceHU,
			@NonNull final AttributeCode attributeCode)
	{
		final ILoggable loggable = Loggables.get();

		final IAttributeStorage sourceHUAttrStorage = huAttributeStorageFactory.getAttributeStorage(sourceHU);
		if (sourceHUAttrStorage.hasAttribute(attributeCode))
		{
			final Object attributeValue = sourceHUAttrStorage.getValue(attributeCode);
			final IAttributeStorage destHUAttrStorage = huAttributeStorageFactory.getAttributeStorage(destHU);
			if (destHUAttrStorage.hasAttribute(attributeCode))
			{
				final Object existingAttributeValue = sourceHUAttrStorage.getValue(attributeCode);
				loggable.addLog("for HUID={} overwriting attribute={} from {} to {}", destHU.getM_HU_ID(), attributeCode, attributeValue, existingAttributeValue);
			}
			destHUAttrStorage.setValue(attributeCode, attributeValue);
			destHUAttrStorage.saveChangesIfNeeded();
		}
	}

	@Override
	public void updateHUAttributeRecursive(@NonNull final HuId huId, @NonNull final HUAttributeUpdateRequest request)
	{
		final I_M_Attribute attribute = resolveAttributeOrNull(request.getAttributeCode());
		if (attribute == null)
		{
			return;
		}
		final I_M_HU hu = handlingUnitsDAO.getById(huId);
		updateHUAttributeRecursive0(hu, attribute, request);
	}

	@Override
	public void updateHUAttributeRecursive(@NonNull final I_M_HU hu, @NonNull final HUAttributeUpdateRequest request)
	{
		final I_M_Attribute attribute = resolveAttributeOrNull(request.getAttributeCode());
		if (attribute == null)
		{
			return;
		}
		updateHUAttributeRecursive0(hu, attribute, request);
	}

	@Override
	public void updateHUAttributeRecursive(@NonNull final Collection<HuId> huIds, @NonNull final HUAttributeUpdateRequest request)
	{
		if (huIds.isEmpty())
		{
			return;
		}
		final I_M_Attribute attribute = resolveAttributeOrNull(request.getAttributeCode());
		if (attribute == null)
		{
			return;
		}
		for (final I_M_HU hu : handlingUnitsDAO.getByIds(huIds))
		{
			updateHUAttributeRecursive0(hu, attribute, request);
		}
	}

	@Override
	@Deprecated
	public void updateHUAttributeRecursive(final I_M_HU hu,
										   final I_M_Attribute attribute,
										   final Object attributeValue,
										   final String onlyHUStatus)
	{
		updateHUAttributeRecursive0(hu, attribute, HUAttributeUpdateRequest.builder()
				.attributeCode(AttributeCode.ofString(attribute.getValue()))
				.attributeValue(attributeValue)
				.onlyHUStatus(onlyHUStatus)
				.build());
	}

	@Nullable
	private I_M_Attribute resolveAttributeOrNull(@NonNull final AttributeCode attributeCode)
	{
		final I_M_Attribute attribute = attributeDAO.retrieveActiveAttributeByValueOrNull(attributeCode);
		if (attribute == null)
		{
			logger.debug("M_Attribute with Value={} does not exist or is inactive; -> do nothing", attributeCode.getCode());
		}
		return attribute;
	}

	private void updateHUAttributeRecursive0(@NonNull final I_M_HU rootHU,
											 @NonNull final I_M_Attribute attribute,
											 @NonNull final HUAttributeUpdateRequest request)
	{
		final Object attributeValue = request.getAttributeValue();
		final String onlyHUStatus = request.getOnlyHUStatus();
		final boolean onlyIfNotSet = request.isOnlyIfNotSet();
		final ILoggable loggable = Loggables.get();

		final IHUStorageFactory storageFactory = handlingUnitsBL.getStorageFactory();
		final IAttributeStorageFactory huAttributeStorageFactory = attributeStorageFactoryService.createHUAttributeStorageFactory(storageFactory);

		final HUIterator iterator = new HUIterator();
		// I'm not 100% sure which time to pick, but i think for the iterator itself it makes no difference, and i also don't need it in the beforeHU implementation.
		iterator.setDate(SystemTime.asZonedDateTime());
		iterator.setListener(new HUIteratorListenerAdapter()
		{
			@Override
			public Result beforeHU(final IMutable<I_M_HU> currentHUMutable)
			{
				final I_M_HU currentHU = currentHUMutable.getValue();
				if (Check.isEmpty(onlyHUStatus) || onlyHUStatus.equals(currentHU.getHUStatus()))
				{
					final IAttributeStorage attributeStorage = huAttributeStorageFactory.getAttributeStorage(currentHU);

					if (attributeStorage.hasAttribute(attribute)
							&& (!onlyIfNotSet || Check.isEmpty(attributeStorage.getValue(attribute))))
					{
						attributeStorage.setValueNoPropagate(attribute, attributeValue);
						attributeStorage.saveChangesIfNeeded();
						final String msg = "Updated IAttributeStorage " + attributeStorage + " of M_HU " + currentHU;
						loggable.addLog(msg);
					}
				}

				return Result.CONTINUE;
			}
		});
		iterator.iterate(rootHU);
	}

	@Override
	public BigDecimal getQualityDiscountPercent(final I_M_HU hu)
	{

		final IContextAware ctxAware = InterfaceWrapperHelper.getContextAware(hu);

		final IHUContext huContext = handlingUnitsBL.createMutableHUContext(ctxAware);

		final IAttributeStorage attributeStorage = getAttributeStorage(huContext, hu);

		final I_M_Attribute attr_QualityDiscountPercent = attributeDAO.retrieveAttributeByValue(HUAttributeConstants.ATTR_QualityDiscountPercent_Value);

		if (!attributeStorage.hasAttribute(attr_QualityDiscountPercent))
		{
			return BigDecimal.ZERO;
		}

		final BigDecimal qualityDiscountPercent = attributeStorage.getValueAsBigDecimal(attr_QualityDiscountPercent);
		if (qualityDiscountPercent == null)
		{
			return BigDecimal.ZERO;
		}

		return qualityDiscountPercent.divide(Env.ONEHUNDRED);
	}

	private IAttributeStorage getAttributeStorage(final IHUContext huContext, final I_M_HU hu)
	{
		final IAttributeStorageFactory attributeStorageFactory = huContext.getHUAttributeStorageFactory();
		return attributeStorageFactory.getAttributeStorage(hu);
	}

	@Override
	public boolean isAutomaticallySetLotNumber()
	{
		return sysConfigBL.getBooleanValue("de.metas.handlingunits.attributes.AutomaticallySetLotNumber", false);
	}

	@Override
	public boolean isAutomaticallySetBestBeforeDate()
	{
		return sysConfigBL.getBooleanValue("de.metas.handlingunits.attributes.AutomaticallySetBestBeforeDate", false);
	}

	@Override
	public void validateMandatoryShipmentAttributes(@NonNull final HuId huId, @NonNull final ProductId productId)
	{
		final ImmutableList<Attribute> attributesMandatoryOnShipment = attributesBL.getAttributesMandatoryOnShipment(productId);
		validateMandatoryAttributes(huId, productId, attributesMandatoryOnShipment, MSG_MandatoryOnShipment);

	}

	@Override
	public void validateMandatoryPickingAttributes(@NonNull final HuId huId, @NonNull final ProductId productId)
	{
		final ImmutableList<Attribute> attributesMandatoryOnPicking = attributesBL.getAttributesMandatoryOnPicking(productId);
		validateMandatoryAttributes(huId, productId, attributesMandatoryOnPicking, MSG_MandatoryOnPicking);
	}

	private void validateMandatoryAttributes(@NonNull final HuId huId,
											 @NonNull final ProductId productId,
											 @NonNull final ImmutableList<Attribute> mandatoryAttributes,
											 @NonNull final AdMessageKey messageKey)
	{
		final I_M_HU huRecord = handlingUnitsDAO.getById(huId);

		final IAttributeStorageFactory attributesFactory = attributeStorageFactoryService.createHUAttributeStorageFactory();

		final IAttributeStorage attributeStorage = attributesFactory.getAttributeStorage(huRecord);

		for (final Attribute attribute : mandatoryAttributes)
		{
			final Object attributeValue = attributeStorage.getValue(attribute.getAttributeCode());
			if (Check.isEmpty(attributeValue))
			{
				final String productName = productBL.getProductName(productId);
				throw new AdempiereException(messageKey, attribute.getDisplayName(), productName);
			}
		}
	}

	@Override
	public Optional<String> extractCommonAttributeValue(final ImmutableSet<HuId> huIds, final AttributeCode attributeCode)
	{
		if (huIds.isEmpty())
		{
			return Optional.empty();
		}

		final AttributeId attributeId = attributeDAO.retrieveActiveAttributeIdByValueOrNull(attributeCode);
		if (attributeId == null)
		{
			return Optional.empty();
		}

		return huAttributesDAO.extractCommonStringAttributeValue(huIds, attributeId);
	}

	@Override
	public ImmutableAttributeSet extractCommonStorageRelevantAttributeSet(final ImmutableSet<HuId> huIds)
	{
		if (huIds.isEmpty())
		{
			return ImmutableAttributeSet.EMPTY;
		}

		final Map<AttributeId, List<I_M_HU_Attribute>> huAttributesByAttributeId = huAttributesDAO.retrieveAllAttributesNoCache(huIds)
				.stream()
				.collect(Collectors.groupingBy(a -> AttributeId.ofRepoId(a.getM_Attribute_ID())));

		final Map<AttributeId, I_M_Attribute> attributeRecordsById = attributeDAO.getAttributeRecordsByIds(huAttributesByAttributeId.keySet())
				.stream()
				.collect(Collectors.toMap(a -> AttributeId.ofRepoId(a.getM_Attribute_ID()), a -> a));

		final ImmutableAttributeSet.Builder builder = ImmutableAttributeSet.builder();
		for (final Map.Entry<AttributeId, List<I_M_HU_Attribute>> entry : huAttributesByAttributeId.entrySet())
		{
			final I_M_Attribute attribute = attributeRecordsById.get(entry.getKey());
			if (attribute == null || !attribute.isStorageRelevant())
			{
				continue;
			}

			final AttributeValueType valueType = AttributeValueType.ofCode(attribute.getAttributeValueType());
			extractCommonValue(valueType, entry.getValue())
					.ifPresent(commonValue -> builder.attributeValue(attribute, commonValue));
		}

		return builder.build();
	}

	private static Optional<Object> extractCommonValue(
			@NonNull final AttributeValueType valueType,
			@NonNull final List<I_M_HU_Attribute> huAttributes)
	{
		switch (valueType)
		{
			case STRING:
			case LIST:
			{
				final Set<String> distinctValues = huAttributes.stream()
						.map(I_M_HU_Attribute::getValue)
						.filter(Objects::nonNull)
						.collect(Collectors.toSet());
				return distinctValues.size() == 1 ? Optional.of(distinctValues.iterator().next()) : Optional.empty();
			}
			case DATE:
			{
				final Set<Timestamp> distinctValues = huAttributes.stream()
						.map(I_M_HU_Attribute::getValueDate)
						.filter(Objects::nonNull)
						.collect(Collectors.toSet());
				return distinctValues.size() == 1 ? Optional.of(distinctValues.iterator().next()) : Optional.empty();
			}
			case NUMBER:
			{
				final Set<BigDecimal> distinctValues = huAttributes.stream()
						.map(I_M_HU_Attribute::getValueNumber)
						.filter(Objects::nonNull)
						.map(BigDecimal::stripTrailingZeros)
						.collect(Collectors.toSet());
				return distinctValues.size() == 1 ? Optional.of(distinctValues.iterator().next()) : Optional.empty();
			}
			default:
				return Optional.empty();
		}
	}

	@Override
	public boolean areMandatoryPickingAttributesFulfilled(
			@NonNull final HuId huId,
			@NonNull final ProductId productId)
	{
		final ImmutableList<Attribute> attributesMandatoryOnPicking = attributesBL.getAttributesMandatoryOnPicking(productId);

		final I_M_HU huRecord = handlingUnitsDAO.getById(huId);

		final IAttributeStorageFactory attributesFactory = attributeStorageFactoryService.createHUAttributeStorageFactory();

		final IAttributeStorage attributeStorage = attributesFactory.getAttributeStorage(huRecord);

		for (final Attribute attribute : attributesMandatoryOnPicking)
		{
			final Object attributeValue = attributeStorage.getValue(attribute.getAttributeCode());
			if (Check.isEmpty(attributeValue))
			{
				return false;
			}
		}

		return true;
	}

	public void transferAttributesForSingleProductHUs(
			@NonNull final I_M_HU huFrom,
			@NonNull final I_M_HU huTo)
	{
		final IHUContextProcessorExecutor executor = huTrxBL.createHUContextProcessorExecutor();

		executor.run(huContext -> {

			final IHUTransactionAttributeBuilder trxAttributesBuilder = executor.getTrxAttributesBuilder();

			final IAttributeStorageFactory attributeStorageFactory = huContext.getHUAttributeStorageFactory();
			final IAttributeStorage huAttributeStorageFrom = attributeStorageFactory.getAttributeStorage(huFrom);
			final IAttributeStorage huAttributeStorageTo = attributeStorageFactory.getAttributeStorage(huTo);

			final IHUStorageFactory storageFactory = huContext.getHUStorageFactory();
			final IHUStorage huStorageFrom = storageFactory.getStorage(huTo);

			final IHUProductStorage productStorage = handlingUnitsBL.getSingleHUProductStorage(huTo);

			final IHUAttributeTransferRequest request = new HUAttributeTransferRequestBuilder(huContext)
					.setProductId(productStorage.getProductId())
					.setQuantity(productStorage.getQty())
					.setAttributeStorageFrom(huAttributeStorageFrom)
					.setAttributeStorageTo(huAttributeStorageTo)
					.setHUStorageFrom(huStorageFrom)
					.create();

			trxAttributesBuilder.transferAttributes(request);
		});
	}

	@Override
	public void updateHUAttribute(@NonNull final HuId huId, @NonNull final AttributeCode attributeCode, @Nullable final Object attributeValue)
	{
		final I_M_Attribute attribute = attributeDAO.retrieveActiveAttributeByValueOrNull(attributeCode);
		if (attribute == null)
		{
			logger.debug("M_Attribute with Value={} does not exist or it is inactive; -> do nothing", attributeCode.getCode());
			return;
		}

		final I_M_HU hu = handlingUnitsDAO.getById(huId);

		huTrxBL.createHUContextProcessorExecutor().run(huContext -> {

			final IAttributeStorageFactory attributeStorageFactory = huContext.getHUAttributeStorageFactory();
			final IAttributeStorage attributeStorage = attributeStorageFactory.getAttributeStorage(hu);

			if (attributeStorage.hasAttribute(attribute))
			{
				attributeStorage.setValue(attribute, attributeValue);
			}

			attributeStorage.saveChangesIfNeeded();
		});
	}

	@Override
	@Nullable
	public String getHUAttributeValue(@NonNull final I_M_HU hu, @NonNull final AttributeCode attributeCode)
	{
		return Optional.ofNullable(attributeDAO.retrieveActiveAttributeIdByValueOrNull(attributeCode))
				.map(atrId -> huAttributesDAO.retrieveAttribute(hu, atrId))
				.map(I_M_HU_Attribute::getValue)
				.orElse(null);
	}

	@Override
	@Nullable
	public IAttributeValue getAttributeValue(@NonNull final I_M_HU hu, @NonNull final AttributeCode attributeCode)
	{
		final IMutableHUContext huContext = handlingUnitsBL
				.createMutableHUContext(PlainContextAware.newWithThreadInheritedTrx());

		final IAttributeStorageFactory attributeStorageFactory = huContext.getHUAttributeStorageFactory();
		final IAttributeStorage attributeStorage = attributeStorageFactory.getAttributeStorage(hu);
		return attributeStorage.getAttributeValue(attributeCode);
	}

	@Override
	public Optional<IAttributeValue> getAttributeValueIfExists(@NonNull final I_M_HU hu, @NonNull final AttributeCode attributeCode)
	{
		final IMutableHUContext huContext = handlingUnitsBL.createMutableHUContext(PlainContextAware.newWithThreadInheritedTrx());

		final IAttributeStorageFactory attributeStorageFactory = huContext.getHUAttributeStorageFactory();
		final IAttributeStorage attributeStorage = attributeStorageFactory.getAttributeStorage(hu);
		if (!attributeStorage.hasAttribute(attributeCode))
		{
			return Optional.empty();
		}

		return Optional.of(attributeStorage.getAttributeValue(attributeCode));
	}

	@Override
	public boolean isHUWeightCalculatedFromProduct(@NonNull final ProductId productId, @NonNull final I_C_UOM qtyUOM)
	{
		return productBL.getNetWeight(productBL.getById(productId), qtyUOM)
				.filter(Quantity::isPositive)
				.isPresent();
	}

}
