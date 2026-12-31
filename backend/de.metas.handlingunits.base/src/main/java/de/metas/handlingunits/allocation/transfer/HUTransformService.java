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

package de.metas.handlingunits.allocation.transfer;

import com.google.common.base.Preconditions;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ListMultimap;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.ClearanceStatusInfo;
import de.metas.handlingunits.HUContextHolder;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.HuPackingInstructionsItemId;
import de.metas.handlingunits.IHUCapacityBL;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHUContextFactory;
import de.metas.handlingunits.IHUPIItemProductBL;
import de.metas.handlingunits.IHUStatusBL;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.IMutableHUContext;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.IAllocationDestination;
import de.metas.handlingunits.allocation.IAllocationRequest;
import de.metas.handlingunits.allocation.IAllocationSource;
import de.metas.handlingunits.allocation.IHUContextProcessor;
import de.metas.handlingunits.allocation.impl.AllocationUtils;
import de.metas.handlingunits.allocation.impl.HUListAllocationSourceDestination;
import de.metas.handlingunits.allocation.impl.HULoader;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.allocation.spi.impl.AggregateHUTrxListener;
import de.metas.handlingunits.allocation.strategy.AllocationStrategyType;
import de.metas.handlingunits.allocation.transfer.LUTUResult.LU;
import de.metas.handlingunits.allocation.transfer.LUTUResult.TU;
import de.metas.handlingunits.allocation.transfer.LUTUResult.TUsList;
import de.metas.handlingunits.allocation.transfer.impl.HUSplitBuilderCoreEngine;
import de.metas.handlingunits.allocation.transfer.impl.LUTUProducerDestination;
import de.metas.handlingunits.attribute.IHUAttributesBL;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.document.IHUAllocations;
import de.metas.handlingunits.document.IHUDocument;
import de.metas.handlingunits.document.IHUDocumentFactoryService;
import de.metas.handlingunits.document.IHUDocumentLine;
import de.metas.handlingunits.exceptions.HUException;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_PI_Version;
import de.metas.handlingunits.model.I_M_ReceiptSchedule;
import de.metas.handlingunits.model.X_M_HU_PI_Item;
import de.metas.handlingunits.movement.HUIdAndQRCode;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.qrcodes.service.QRCodeConfigurationService;
import de.metas.handlingunits.storage.EmptyHUListener;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.handlingunits.storage.IHUStorage;
import de.metas.handlingunits.storage.IHUStorageFactory;
import de.metas.i18n.AdMessageKey;
import de.metas.product.ProductId;
import de.metas.quantity.Capacity;
import de.metas.quantity.Quantity;
import de.metas.quantity.StockQtyAndUOMQty;
import de.metas.quantity.StockQtyAndUOMQtys;
import de.metas.uom.UomId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Singular;
import lombok.Value;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.IAutoCloseable;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.compiere.util.Env;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

import static de.metas.handlingunits.impl.HandlingUnitsBL.getTUsCount;
import static de.metas.handlingunits.impl.HandlingUnitsBL.isAggregatedTUHolder;

/**
 * This class contains business logic run by clients when they transform HUs.
 * Use {@link #newInstance(IHUContext)} to obtain an instance.
 */
public class HUTransformService
{

	public static HUTransformService newInstance()
	{
		final IHUContext huContext = HUContextHolder.getCurrentOrNull();
		if (huContext == null)
		{
			return builder().build();
		}
		else
		{
			return newInstance(huContext);
		}
	}

	public static HUTransformService newInstance(@NonNull final IHUContext huContext)
	{
		return builderForHUcontext().huContext(huContext).build();
	}

	// services
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IHUStatusBL huStatusBL = Services.get(IHUStatusBL.class);
	private final IHUDocumentFactoryService huDocumentFactoryService = Services.get(IHUDocumentFactoryService.class);
	private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);
	private final IHUCapacityBL huCapacityBL = Services.get(IHUCapacityBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IHUContextFactory huContextFactory = Services.get(IHUContextFactory.class);
	private final IHUAttributesBL huAttributesBL = Services.get(IHUAttributesBL.class);
	private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	private final SpringContextHolder.Lazy<HUQRCodesService> huQRCodesService;
	private final SpringContextHolder.Lazy<QRCodeConfigurationService> qrCodeConfigurationService;

	@NonNull private final IHUContext huContext;
	private final ImmutableList<TableRecordReference> referencedObjects;
	/**
	 * VHU IDs that are exempt from the reservation guard.
	 * The caller sets this when it <em>owns</em> the reservation and is explicitly allowed to
	 * transform those HUs (e.g. shipment picking for the sales order that reserved them).
	 * Obtain the IDs via {@link de.metas.handlingunits.reservation.HUReservationService#getVHUIdsByDocumentRef}.
	 */
	@NonNull private final ImmutableSet<HuId> allowedReservedVhuIds;

	private static final AdMessageKey MSG_HU_PACK_INSTR_MATERIAL_LINE_NOT_FOUND = AdMessageKey.of("HU_PACK_INSTR_MATERIAL_LINE_NOT_FOUND");
	private static final AdMessageKey MSG_CANNOT_TRANSFORM_RESERVED_HU = AdMessageKey.of("de.metas.handlingunits.CannotTransformReservedHU");

	/**
	 * Uses {@link IHUContextFactory#createMutableHUContext(Properties, String)} with the given {@code ctx} and {@code trxName} and returns a new {@link HUTransformService} instance with that huContext.
	 *
	 * @param ctx               optional
	 * @param trxName           optional
	 * @param referencedObjects Optional; the given list contains references that can be turned into {@link IHUDocument}s using the {@link IHUDocumentFactoryService}.
	 *                          They may be assigned to HUs that are given as parameters to this service's methods.
	 *                          It's required to use this method if the service works on HUs that are assigned to other records such as {@link I_M_ReceiptSchedule}s, because otherwise. those assignments are not updated correctly.
	 */
	@Builder
	private HUTransformService(
			@Nullable final HUQRCodesService huQRCodesService,
			@Nullable final Properties ctx,
			@Nullable final String trxName,
			@Nullable final EmptyHUListener emptyHUListener,
			@Nullable final List<TableRecordReference> referencedObjects,
			@Nullable final Collection<HuId> allowedReservedVhuIds)
	{
		this.huQRCodesService = SpringContextHolder.lazyBean(HUQRCodesService.class, huQRCodesService);
		this.qrCodeConfigurationService = SpringContextHolder.lazyBean(QRCodeConfigurationService.class, null);

		this.referencedObjects = referencedObjects != null ? ImmutableList.copyOf(referencedObjects) : ImmutableList.of();
		this.allowedReservedVhuIds = allowedReservedVhuIds != null ? ImmutableSet.copyOf(allowedReservedVhuIds) : ImmutableSet.of();

		final IMutableHUContext mutableHUContext = createHUContext(ctx, trxName);
		if (emptyHUListener != null)
		{
			mutableHUContext.addEmptyHUListener(emptyHUListener);
		}

		huContext = createHUContext(ctx, trxName);
	}

	private static IMutableHUContext createHUContext(final @Nullable Properties ctx, final @Nullable String trxName)
	{
		if (ctx == null && trxName == null)
		{
			final IMutableHUContext current = HUContextHolder.getCurrentOrNull();
			if (current != null)
			{
				return current;
			}
		}

		final IHUContextFactory huContextFactory = Services.get(IHUContextFactory.class);

		final Properties effectiveCtx = ctx != null ? ctx : Env.getCtx();
		final String effectiveTrxName = CoalesceUtil.coalesceNotNull(trxName, ITrx.TRXNAME_ThreadInherited);
		return huContextFactory.createMutableHUContext(effectiveCtx, effectiveTrxName);
	}

	/**
	 * When running unit tests, then use this builder to get your instance. Pass the HUTestHelper's getHUContext() result to it, to avoid transactional trouble.
	 */
	@Builder(builderClassName = "BuilderForHUcontext", builderMethodName = "builderForHUcontext")
	private HUTransformService(@NonNull final IHUContext huContext,
							   @Nullable final List<TableRecordReference> referencedObjects,
							   @Nullable final Collection<HuId> allowedReservedVhuIds)
	{
		this.huQRCodesService = SpringContextHolder.lazyBean(HUQRCodesService.class);
		this.qrCodeConfigurationService = SpringContextHolder.lazyBean(QRCodeConfigurationService.class, null);

		this.referencedObjects = referencedObjects != null ? ImmutableList.copyOf(referencedObjects) : ImmutableList.of();
		this.allowedReservedVhuIds = allowedReservedVhuIds != null ? ImmutableSet.copyOf(allowedReservedVhuIds) : ImmutableSet.of();
		this.huContext = huContext;
	}

	private List<TableRecordReference> getReferencedObjects()
	{
		// TODO: in case there were no referenced objects, i think we shall search & retrieve all the referenced documents/lines
		return referencedObjects;
	}

	//
	// =========================================================
	// Reservation guards
	// =========================================================

	/**
	 * Throws {@link AdempiereException} if the given HU itself has {@code IsReserved=Y},
	 * unless its {@link HuId} is in {@link #allowedReservedVhuIds} (i.e. the caller owns the reservation).
	 * <p>
	 * Used for <b>source</b> HUs (CU-level operations where the source is the exact VHU being transformed,
	 * and TU/LU-level operations that merely re-parent an HU without touching its content)
	 * as well as <b>target</b> HUs (e.g. existing TU/LU/CU that content is being moved into).
	 * <p>
	 * Checking only the HU's own flag is intentional: a TU whose VHU children are reserved
	 * can still be moved as a container, and content can still be added to a TU/LU whose
	 * children happen to be reserved — only the target container itself must not be reserved.
	 */
	private void assertNotReserved(@NonNull final I_M_HU hu)
	{
		if (!hu.isReserved())
		{
			return;
		}
		final HuId huId = HuId.ofRepoId(hu.getM_HU_ID());
		if (allowedReservedVhuIds.contains(huId))
		{
			return;
		}
		throw new AdempiereException(MSG_CANNOT_TRANSFORM_RESERVED_HU)
				.appendParametersToMessage()
				.setParameter("M_HU_ID", hu.getM_HU_ID());
	}

	/** Convenience overload for a collection of HUs. */
	private void assertNoneReserved(@NonNull final Collection<I_M_HU> hus)
	{
		hus.forEach(this::assertNotReserved);
	}

	/**
	 * Throws if the given HU <em>or any of its descendants</em> has {@code IsReserved=Y}.
	 * <p>
	 * Used by {@link #husToNewCUs} when the active {@link ReservedHUsPolicy} would include
	 * reserved VHUs in the extraction (i.e. the policy does not already filter them out).
	 */
	private void assertNotReservedRecursively(@NonNull final I_M_HU hu)
	{
		assertNotReserved(hu);
		for (final I_M_HU child : handlingUnitsDAO.retrieveIncludedHUs(hu))
		{
			assertNotReservedRecursively(child);
		}
	}

	// =========================================================

	private IAllocationRequest createCUAllocationRequest(
			@NonNull final IHUContext huContext,
			@NonNull final ProductId cuProductId,
			@NonNull final Quantity qtyCU,
			final boolean forceAllocation)
	{
		//
		// Create allocation request for the quantity user entered
		final IAllocationRequest allocationRequest = AllocationUtils.createQtyRequest(huContext,
				cuProductId,
				qtyCU,
				SystemTime.asZonedDateTime(),
				null, // referenced model
				forceAllocation);

		if (allocationRequest.isZeroQty())
		{
			throw new AdempiereException("@QtyCU@ shall be greather than zero");
		}

		return allocationRequest;
	}

	public QtyTU getMaximumQtyTU(@NonNull final I_M_HU tu)
	{
		return handlingUnitsBL.getTUsCount(tu);
	}

	public Quantity getMaximumQtyCU(@NonNull final I_M_HU cu, @NonNull final I_C_UOM uom)
	{

		final IHUStorageFactory storageFactory = handlingUnitsBL.getStorageFactory();
		final IHUStorage storage = storageFactory.getStorage(cu);

		return storage.getQtyForProductStorages(uom);
	}

	/**
	 * Takes a quantity out of a TU <b>or</b> splits one CU into two.
	 *
	 * @param cuHU  the currently selected source CU line
	 * @param qtyCU the CU-quantity to take out or split
	 * @return the newly created CU.
	 */
	public List<I_M_HU> cuToNewCU(
			@NonNull final I_M_HU cuHU,
			@NonNull final Quantity qtyCU)
	{
		assertNotReserved(cuHU);
		Check.assume(qtyCU.signum() > 0, "Paramater qtyCU={} needs to be >0; (source-)cuHU={}", qtyCU, cuHU);
		return cuToNewCU0(cuHU, qtyCU, false);
	}

	/**
	 * @return the now-standalone CUs, also if it was already standalone to start with.
	 */
	private List<I_M_HU> cuToNewCU0(
			@NonNull final I_M_HU cuOrAggregateHU,
			@NonNull final Quantity qtyCU,
			final boolean keepCUsUnderSameParent)
	{
		Check.assume(qtyCU.signum() > 0, "Parameter qtyCU={} needs to be >0; (source-)cuOrAggregateHU={}", qtyCU, cuOrAggregateHU);

		final boolean qtyCuExceedsCuHU = qtyCU.compareTo(getMaximumQtyCU(cuOrAggregateHU, qtyCU.getUOM())) >= 0;
		final boolean huIsCU = !handlingUnitsBL.isAggregateHU(cuOrAggregateHU);

		final IHUStorageFactory storageFactory = handlingUnitsBL.getStorageFactory();
		final IHUStorage storage = storageFactory.getStorage(cuOrAggregateHU);

		final I_C_UOM huUOM = storage.getC_UOMOrNull();
		final UomId huUOMId = UomId.ofRepoId(huUOM == null ? -1 : huUOM.getC_UOM_ID());
		final boolean isSameUOM = qtyCU.getUomId().equals(huUOMId);

		if (qtyCuExceedsCuHU && huIsCU && isSameUOM)
		{
			// deal with the complete cuHU, i.e. no partial quantity will remain at the source.
			final I_M_HU_Item cuParentItem = handlingUnitsDAO.retrieveParentItem(cuOrAggregateHU);
			if (cuParentItem == null)
			{
				// the caller wants to process the complete cuHU, but there is nothing to do because the cuHU is not attached to a parent.
				return ImmutableList.of(cuOrAggregateHU);
			}
			else
			{
				if (!keepCUsUnderSameParent)
				{
					// detach cuHU from its parent
					setParent(
							cuOrAggregateHU,
							null,
							true,
							// before
							localHuContext -> {
								final I_M_HU oldTuHU = handlingUnitsDAO.retrieveParent(cuOrAggregateHU);
								final I_M_HU oldLuHU = oldTuHU == null ? null : handlingUnitsDAO.retrieveParent(cuOrAggregateHU);
								updateAllocation(oldLuHU, oldTuHU, cuOrAggregateHU, qtyCU, true, localHuContext);
							},
							// after
							localHuContext -> {
								final I_M_HU newTuHU = handlingUnitsDAO.retrieveParent(cuOrAggregateHU);
								final I_M_HU newLuHU = newTuHU == null ? null : handlingUnitsDAO.retrieveParent(cuOrAggregateHU);
								updateAllocation(newLuHU, newTuHU, cuOrAggregateHU, qtyCU, false, localHuContext);
							});
				}
				return ImmutableList.of(cuOrAggregateHU);
			}
		}

		// we split even if cuOrAggregateHU's qty is equal to qtyCU, because we want a CU without packaging; not an aggregated TU
		final HUProducerDestination destination = HUProducerDestination.ofVirtualPI();
		final IHUProductStorage singleProductStorage = getSingleProductStorage(cuOrAggregateHU);
		HUSplitBuilderCoreEngine.builder()
				.huContextInitital(huContext)
				.huToSplit(cuOrAggregateHU)
				.requestProvider(huContext -> createCUAllocationRequest(
						huContext,
						singleProductStorage.getProductId(),
						qtyCU,
						false) // forceAllocation = false; no need, because destination has no capacity constraints
				)
				.destination(destination)
				.build()
				.withPropagateHUValues()
				.withAllowPartialUnloads(true) // we allow partial loads and unloads so if a user enters a very large number, then that will just account to "all of it" and there will be no error
				.performSplit();

		final List<I_M_HU> createdHUs = destination.getCreatedHUs();
		if (keepCUsUnderSameParent)
		{
			final I_M_HU parentOfSourceCU = handlingUnitsDAO.retrieveParent(cuOrAggregateHU);
			if (parentOfSourceCU != null)
			{
				addCUsToTU(createdHUs, parentOfSourceCU);
			}
		}

		return createdHUs;
	}

	private IHUProductStorage getSingleProductStorage(@NonNull final I_M_HU hu)
	{
		return huContext.getSingleHUProductStorage(hu);
	}

	/**
	 * Similar to {@link #cuToNewTUs(I_M_HU, Quantity, I_M_HU_PI_Item_Product, boolean)} , but the destination TU already exists
	 * <p>
	 * <b>Important:</b> the user is allowed to exceed the TU capacity which was configured in metasfresh! No new TUs will be created.<br>
	 * That's because if a user manages to squeeze something into a box in reality, it is mandatory that he/she can do the same in metasfresh, no matter what the master data says.
	 * <p>
	 *
	 * @param sourceCuHU the source CU to be split or joined
	 * @param qtyCU      the CU-quantity to join or split
	 * @param targetTuHU the target TU
	 * @return the CUs that were created
	 */
	public List<I_M_HU> cuToExistingTU(
			@NonNull final I_M_HU sourceCuHU,
			@NonNull final Quantity qtyCU,
			@NonNull final I_M_HU targetTuHU)
	{
		assertNotReserved(sourceCuHU);
		assertNotReserved(targetTuHU);
		// NOTE: because this method does several non-atomic operations it is important to glue them together in a transaction
		return trxManager.call(ITrx.TRXNAME_ThreadInherited, () -> cuToExistingTU_InTrx(sourceCuHU, qtyCU, targetTuHU));
	}

	private List<I_M_HU> cuToExistingTU_InTrx(
			@NonNull final I_M_HU sourceCuHU,
			@NonNull final Quantity qtyCU,
			@NonNull final I_M_HU targetTuHU)
	{
		final IAllocationDestination destination;
		final boolean isTargetAggregatedTU = handlingUnitsBL.isAggregateHU(targetTuHU);
		if (isTargetAggregatedTU)
		{
			// we will load directly to the given tuHU which is actually a VHU
			destination = HUListAllocationSourceDestination.of(targetTuHU);
		}
		else
		{
			// we are later going to attach something as a child to the given 'tuHU'
			if (qtyCU.compareTo(getMaximumQtyCU(sourceCuHU, qtyCU.getUOM())) >= 0)
			{
				// we will attach the whole cuHU to tuHU and thus not load/split anything
				destination = null;
			}
			else
			{
				// we will load qtCU do a new VHU (a new CU) and then attach that new CU to 'tuHU'
				destination = HUProducerDestination.ofVirtualPI();
			}
		}

		final IHUProductStorage singleProductStorage = getSingleProductStorage(sourceCuHU);

		if (destination != null)
		{
			HUSplitBuilderCoreEngine.builder()
					.huContextInitital(huContext)
					.huToSplit(sourceCuHU)
					.requestProvider(huContext -> createCUAllocationRequest(huContext,
							singleProductStorage.getProductId(),
							qtyCU,
							true /* forceAllocation */))
					.destination(destination)
					.build()
					.withPropagateHUValues()
					.withAllowPartialUnloads(true) // we allow partial loads and unloads so if a user enters a very large number, then that will just account to "all of it" and there will be no error
					.performSplit();
		}

		if (isTargetAggregatedTU)
		{
			return ImmutableList.of(); // we are done; no attaching
		}

		// we attach the
		final List<I_M_HU> childCUs;
		if (destination == null)
		{
			childCUs = ImmutableList.of(sourceCuHU);
		}
		else
		{
			// destination must be the HUProducerDestination we created further up, otherwise we would already have returned
			childCUs = ((HUProducerDestination)destination).getCreatedHUs(); // i think there will be just one, but no need to bother
		}

		addCUsToTU(childCUs, targetTuHU);

		return childCUs;
	}

	/**
	 * Update {@link IHUAllocations}. Currently know examples are receipt schedule allocations and shipment schedule allocations.
	 *
	 * @param cuHU  if {@code null}, then all cuHus of the given tuHU are iterated.
	 * @param qtyCU ignored if cuHU is {@code null} may be null, then it's also ignored. If ignored, then this method uses the respective CU's storage's Qty instead.
	 */
	private void updateAllocation(
			@Nullable final I_M_HU luHU,
			@Nullable final I_M_HU tuHU,
			@Nullable final I_M_HU cuHU,
			@Nullable final Quantity qtyCU,
			final boolean negateQtyCU,
			final IHUContext localHuContext)
	{
		final List<I_M_HU> cuHUsToUse;
		if (cuHU == null)
		{
			Check.assumeNotNull(tuHU, "tuHU shall not be null");
			cuHUsToUse = handlingUnitsDAO.retrieveIncludedHUs(tuHU);
		}
		else
		{
			cuHUsToUse = ImmutableList.of(cuHU);
		}

		for (final I_M_HU currentCuHU : cuHUsToUse)
		{
			final IHUProductStorage singleProductStorage = getSingleProductStorage(currentCuHU);

			final BigDecimal factor = negateQtyCU ? BigDecimal.ONE.negate() : BigDecimal.ONE;
			final Quantity qtyToUse;
			if (cuHU == null || qtyCU == null)
			{
				qtyToUse = singleProductStorage.getQty().multiply(factor);
			}
			else
			{
				qtyToUse = qtyCU.multiply(factor);
			}

			final Quantity catchWeightOrNull;
			final IAttributeStorage attributeStorage = huContext.getHUAttributeStorageFactory().getAttributeStorage(currentCuHU);
			final IWeightable weightable = Weightables.wrap(attributeStorage);
			if (weightable != null)
			{
				catchWeightOrNull = Quantity.of(weightable.getWeightNet().multiply(factor), weightable.getWeightNetUOM());
			}
			else
			{
				catchWeightOrNull = null;
			}

			for (final TableRecordReference ref : getReferencedObjects())
			{
				final List<IHUDocument> huDocuments = huDocumentFactoryService.createHUDocuments(localHuContext.getCtx(), ref.getTableName(), ref.getRecord_ID());
				for (final IHUDocument huDocument : huDocuments)
				{
					final List<IHUDocumentLine> huDocumentLines = huDocument.getLines();
					final Optional<IHUDocumentLine> huDocumentLine = huDocumentLines.stream()
							.filter(l -> l.getProductId() != null && Objects.equals(l.getProductId(), singleProductStorage.getProductId()))
							.findFirst();
					if (huDocumentLine.isPresent())
					{
						final StockQtyAndUOMQty qtyToAllocate = StockQtyAndUOMQtys.createConvert(
								qtyToUse,
								huDocumentLine.get().getProductId(),
								catchWeightOrNull);

						final IHUAllocations huAllocations = huDocumentLine.get().getHUAllocations();
						huAllocations.allocate(luHU, tuHU, currentCuHU, qtyToAllocate, false/* deleteOldTUAllocations */);
					}
				}
			}
		}
	}

	/**
	 * Similar to {@link #tuToNewLUs}, but the destination LU already exists (selectable as process parameter).<br>
	 * <b>Important:</b> the user is allowed to exceed the LU TU-capacity which was configured in metasfresh! No new LUs will be created.<br>
	 * That's because if a user manages to jenga another box onto a loaded pallet in reality, it is mandatory that he/she can do the same in metasfresh, no matter what the master data says.
	 * <p>
	 * <b>Also, please note that an aggregate TU is "de-aggregated" before it is added to the LU.</b>
	 *
	 * @param sourceTuHU the source TU to process. Can be an aggregated HU and therefore represent many homogeneous TUs
	 * @param qtyTU      the number of TUs to join or split one the target LU
	 * @param luHU       the target LU
	 * @return the TUs that were added to {@code luHU}
	 */
	public LUTUResult tuToExistingLU(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final I_M_HU luHU)
	{
		return tuToExistingLU(sourceTuHU, qtyTU, luHU, null);
	}

	/**
	 * @param luPIItem the LU item via which the TUs shall be attached (e.g. the product-specific item the LU was created with);
	 *                 {@code null} means that it's looked up. Whole TUs: the LU's item, else the item of the resolved partner, else a product-specific item.
	 *                 Partial move from an aggregate TU: a product-specific item is used only if the LU/TU producer's own lookup (without partner and product) finds no item
	 *                 for the TU's PI; it then wins over a partner-bound item, which is looked up only if there is no product-specific item either.
	 */
	private LUTUResult tuToExistingLU(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final I_M_HU luHU,
			@Nullable final I_M_HU_PI_Item luPIItem)
	{
		assertNotReserved(sourceTuHU);
		assertNotReserved(luHU);
		LUTUResult result = LUTUResult.EMPTY;
		final List<I_M_HU> tuHUsToAttachToLU;

		// resolve before any de-aggregation/split, which would detach the TU from the pallet it is taken from
		final BPartnerId luItemBPartnerId = resolveBPartnerForLUItem(luHU, sourceTuHU);

		final boolean qtyTuExceedsSourceTuHU = qtyTU.compareTo(getMaximumQtyTU(sourceTuHU)) >= 0;
		if (qtyTuExceedsSourceTuHU)
		{
			// qtyTU is so large that the complete tuHU will be dealt with
			if (handlingUnitsBL.isAggregateHU(sourceTuHU))
			{
				// de-aggregate tuHU. we only want to add "real" TUs.
				// It might be the case that luHU only has "real" HUs already and in that case, we might be able to add an aggregate TU..
				// but it make this BL more complicated and i'm not sure we need it, or that it is even a good thing in terms of predictability for the user.
				// sourceTuHU is also the parent for the new TU we will create, so make sure to destroy it. It will receive the new TU a child a few lines below.
				try (final IAutoCloseable ignore = huContext.temporarilyDontDestroyHU(HuId.ofRepoId(luHU.getM_HU_ID())))
				{
					tuHUsToAttachToLU = tuToNewTUs(sourceTuHU, qtyTU).getTopLevelTURecords();
				}
			}
			else
			{
				// just move huTU as-is
				tuHUsToAttachToLU = ImmutableList.of(sourceTuHU);
			}
		}
		else
		{
			if (handlingUnitsBL.isAggregateHU(sourceTuHU)
					&& !handlingUnitsBL.isTUIncludedInLU(sourceTuHU, luHU))
			{
				final Capacity tuCapacity = extractTUCapacity(sourceTuHU);
				final I_M_HU_PI effectiveTuPI = handlingUnitsBL.getEffectivePI(sourceTuHU);
				final LUTUProducerDestination lutuProducer = new LUTUProducerDestination();
				lutuProducer.setLU(luHU);
				final I_M_HU_PI_Item luPIItemToUse = luPIItem != null
						? luPIItem
						: getProductSpecificLUPIItemIfProducerFindsNoneOrNull(luHU, effectiveTuPI, tuCapacity.getProductId());
				if (luPIItemToUse != null)
				{
					lutuProducer.setLUItemPI(luPIItemToUse);
				}
				lutuProducer.setMaxLUs(0);
				lutuProducer.setMaxTUsPerLUInfinite();
				lutuProducer.setTUPI(effectiveTuPI);
				// the partner is only used to find the right (possibly partner-bound) LU->TU item; it is NOT stamped onto the created TUs.
				// An LU item given by the caller (e.g. the product-specific one the LU was created with), or a product-specific one found above, wins.
				if (luPIItemToUse == null && luItemBPartnerId != null)
				{
					retrieveLUItemForTU(luHU, handlingUnitsBL.getEffectivePackingInstructionsId(sourceTuHU), luItemBPartnerId)
							.ifPresent(lutuProducer::setLUItemPI);
				}
				lutuProducer.addCUPerTU(tuCapacity);

				HULoader.builder()
						.source(HUListAllocationSourceDestination.of(sourceTuHU))
						.destination(lutuProducer)
						.load(AllocationUtils.builder()
								.setHUContext(huContext)
								.setProduct(tuCapacity.getProductId())
								.setQuantity(qtyTU.computeTotalQtyCUsUsingQtyCUsPerTU(tuCapacity.toQuantity()))
								.setFromReferencedModel(sourceTuHU)
								.setForceQtyAllocation(true)
								.create());

				result = result.mergeWith(lutuProducer.getResult());
				tuHUsToAttachToLU = ImmutableList.of();
			}
			else
			{
				// create one or many new TUs for qtyTU
				tuHUsToAttachToLU = tuToNewTUs(sourceTuHU, qtyTU).getTopLevelTURecords();
			}
		}

		tuHUsToAttachToLU.forEach(tuToAttach -> {
			final I_M_HU_PI tuPI = handlingUnitsBL.getPI(tuToAttach);

			final I_M_HU_PI_Item parentPIItem = luPIItem != null && luPIItem.getIncluded_HU_PI_ID() == tuPI.getM_HU_PI_ID()
					? luPIItem
					: retrieveLUPIItemForWholeTUOrNull(luHU, tuPI, tuToAttach, luItemBPartnerId);
			if (parentPIItem == null)
			{
				throw new AdempiereException("LU `" + handlingUnitsBL.getDisplayName(luHU) + "` cannot stack TU `" + handlingUnitsBL.getDisplayName(tuToAttach) + "` because there is no link between them.")
						.setParameter("tuToAttach", tuToAttach)
						.setParameter("tuPI", tuPI)
						.setParameter("luHU", luHU);
			}

			final I_M_HU_Item luItem = handlingUnitsDAO.createHUItemIfNotExists(luHU, parentPIItem).getLeft();

			setParent(tuToAttach,
					luItem,
					true,
					localHuContext -> {
						// before
						final I_M_HU oldParentLU = handlingUnitsDAO.retrieveParent(tuToAttach);
						updateAllocation(oldParentLU, tuToAttach, null, null, true, localHuContext);
					},
					localHuContext -> {
						final I_M_HU newParentLU = handlingUnitsDAO.retrieveParent(tuToAttach);
						updateAllocation(newParentLU, tuToAttach, null, null, false, localHuContext);
					});
		});

		final LU lu = LU.of(luHU, TUsList.ofSingleTUsList(tuHUsToAttachToLU)).markedAsPreExistingLU();
		result = result.mergeWith(lu);

		return result;
	}

	/**
	 * @return {@code true} if the given TU can be put on a new LU of the given packing instructions, i.e. the LU PI has an item for the TU's (effective) PI,
	 * for the partner {@link #tuToNewLU} resolves (the TU's own, else the one of the pallet the TU sits on); the same lookup as {@link #tuToNewLU(I_M_HU, QtyTU, HuPackingInstructionsId)}, i.e. without product context (no product-specific items).
	 * A TU without real packing instructions is not checked ({@code true}).
	 */
	public boolean isTUAttachableToNewLU(@NonNull final HuPackingInstructionsId luPIId, @NonNull final I_M_HU tu)
	{
		final HuPackingInstructionsId tuPIId = handlingUnitsBL.getEffectivePackingInstructionsId(tu);
		if (!tuPIId.isRealPackingInstructions())
		{
			return true;
		}
		// same partner as tuToNewLU: the TU's own, else the one of the pallet it sits on
		return handlingUnitsBL.isTUTypeTakenByLUType(luPIId, tuPIId, resolveBPartnerForLUItem(null, tu));
	}

	/**
	 * @return {@code true} if the whole given TU can be attached to the given existing LU, i.e. the LU's PI has an item for the TU's (effective) PI:
	 * the LU's own item (e.g. a product-specific one it was built from), the generic item or the LU partner's item without product, else the item of the partner resolved by {@link #resolveBPartnerForLUItem} (the TU's own, else the one of the pallet the TU sits on),
	 * else a product-specific item; the same lookup as the whole-TU attach of {@link #tuToExistingLU(I_M_HU, QtyTU, I_M_HU)}
	 */
	public boolean isTUAttachableToExistingLU(@NonNull final I_M_HU tu, @NonNull final I_M_HU lu)
	{
		return retrieveLUPIItemForWholeTUOrNull(lu, handlingUnitsBL.getEffectivePI(tu), tu, resolveBPartnerForLUItem(lu, tu)) != null;
	}

	/**
	 * The single lookup of the LU item for attaching a whole TU, shared by {@link #tuToExistingLU} and {@link #isTUAttachableToExistingLU}, so that they cannot drift apart:
	 * the generic item or the LU partner's item without product, else the item of the given (resolved) partner, else a product-specific item.
	 */
	@Nullable
	private I_M_HU_PI_Item retrieveLUPIItemForWholeTUOrNull(
			@NonNull final I_M_HU luHU,
			@NonNull final I_M_HU_PI tuPI,
			@NonNull final I_M_HU tu,
			@Nullable final BPartnerId luItemBPartnerId)
	{
		final I_M_HU_PI_Item luPIItem = handlingUnitsDAO.retrieveParentPIItemForChildHUOrNull(luHU, tuPI, huContext);
		if (luPIItem != null)
		{
			return luPIItem;
		}
		if (luItemBPartnerId != null)
		{
			final I_M_HU_PI_Item partnerItem = retrieveLUItemForTU(luHU, HuPackingInstructionsId.ofRepoId(tuPI.getM_HU_PI_ID()), luItemBPartnerId).orElse(null);
			if (partnerItem != null)
			{
				return partnerItem;
			}
		}
		// last resort: a product-specific item (the LU PI links the TU PI only via product-specific items)
		return retrieveProductSpecificLUPIItemForTUOrNull(luHU, tuPI, tu);
	}

	/**
	 * @return if the LU PI links the TU PI via product-specific items, one of those (preferably the TU's product's), because different products on the same LU are allowed; else {@code null}.
	 */
	@Nullable
	private I_M_HU_PI_Item retrieveProductSpecificLUPIItemForTUOrNull(
			@NonNull final I_M_HU luHU,
			@NonNull final I_M_HU_PI tuPI,
			@NonNull final I_M_HU tu)
	{
		final ProductId tuProductId = handlingUnitsBL.getStorageFactory().getStorage(tu).getSingleProductIdOrNull();
		return handlingUnitsDAO.retrieveProductSpecificParentPIItemForChildHUOrNull(luHU, tuPI, tuProductId, huContext);
	}

	/**
	 * The LU/TU producer created here gets neither a partner nor a fallback product, so its own lookup ({@link LUTUProducerDestination#getLUItemPI()}) finds only
	 * an item without partner and without product, and none if the LU PI links the TU PI only via partner- or product-specific items. Only in that case, return
	 * a product-specific item (different products on the same LU are allowed); otherwise {@code null}, so the producer's lookup is unchanged.
	 * A partner-specific item without product is not returned here; the caller then looks it up (only if this returns {@code null}),
	 * so a product-specific item wins over a partner-specific one.
	 * <p>
	 * The check mirrors the producer's lookup, so it uses the LU PI's current version like the producer does; the product-specific item is taken from the LU's own PI version.
	 * <p>
	 * Mobile picking onto an existing LU first keeps the item the LU already uses, with the same lookup as the HU editor
	 * ({@link IHandlingUnitsDAO#retrieveParentPIItemForChildHUOrNull}). Its fallback after that is deliberately different from the producer's own fallback ({@link LUTUProducerDestination#setLUItemFallbackProductId(ProductId)}, used by mobile picking):
	 * here, if the TU's product has no item, <b>another product's</b> item is returned (moving existing TUs onto an LU may mix products),
	 * and the "is there an item without product" check ignores the partner; the producer's fallback uses only the given product's item and honours its partner.
	 */
	@Nullable
	private I_M_HU_PI_Item getProductSpecificLUPIItemIfProducerFindsNoneOrNull(
			@NonNull final I_M_HU luHU,
			@NonNull final I_M_HU_PI tuPI,
			@Nullable final ProductId tuProductId)
	{
		final HuPackingInstructionsId luPIId = HuPackingInstructionsId.ofRepoId(handlingUnitsBL.getPI(luHU).getM_HU_PI_ID());
		final HuPackingInstructionsId tuPIId = HuPackingInstructionsId.ofRepoId(tuPI.getM_HU_PI_ID());
		if (handlingUnitsDAO.retrieveFirstPIItem(luPIId, tuPIId, null).isPresent())
		{
			return null;
		}

		return handlingUnitsDAO.retrieveProductSpecificParentPIItemForChildHUOrNull(luHU, tuPI, tuProductId, huContext);
	}

	/**
	 * Creates one or more TUs (depending on the given quantity and the TU capacity) and joins, splits and/or distributes the source CU to them.<br>
	 * If the user goes with the full quantity of the source CU and if the source CU fits into one TU, then it remains unchanged.
	 *
	 * @param cuHU                  the currently selected source CU line
	 * @param qtyCU                 optional; the CU-quantity to join or split. If {@code null}, then the whole CU is consumed.
	 * @param tuPIItemProduct       the PI item product to specify both the PI and capacity of the target TU
	 * @param isOwnPackingMaterials indicates if the packaging material (e.g. palox boxes) are owned by to us (true) or by respective bPartner (false).
	 */
	public List<I_M_HU> cuToNewTUs(
			@NonNull final I_M_HU cuHU,
			@Nullable final Quantity qtyCU,
			@NonNull final I_M_HU_PI_Item_Product tuPIItemProduct,
			final boolean isOwnPackingMaterials)
	{
		assertNotReserved(cuHU);
		final LUTUProducerDestination destination = new LUTUProducerDestination();
		destination.setTUPI(tuPIItemProduct.getM_HU_PI_Item().getM_HU_PI_Version().getM_HU_PI());
		destination.setIsHUPlanningReceiptOwnerPM(isOwnPackingMaterials);

		// gh #1759: explicitly take the capacity from the tuPIItemProduct which the user selected
		final ProductId productId = ProductId.ofRepoId(tuPIItemProduct.getM_Product_ID());
		final I_C_UOM uom = IHUPIItemProductBL.extractUOMOrNull(tuPIItemProduct);
		final Capacity capacity = huCapacityBL.getCapacity(tuPIItemProduct, productId, uom);
		destination.addCUPerTU(capacity);

		destination.setNoLU();

		final List<IHUProductStorage> storages = huContext.getHUStorageFactory().getStorage(cuHU).getProductStorages();
		Check.errorUnless(storages.size() == 1, "Param' cuHU' needs to have *one* storage; storages={}; cuHU={};", storages, cuHU);
		final IHUProductStorage singleCUStorage = storages.get(0);

		final Quantity qtyCUToUse = CoalesceUtil.coalesceSuppliersNotNull(() -> qtyCU, singleCUStorage::getQty);

		HUSplitBuilderCoreEngine.builder()
				.huContextInitital(huContext)
				.huToSplit(cuHU)
				// forceAllocation = false; we want to create as many new TUs as are implied by the qtyCU and the TUs' capacity
				.requestProvider(huContext -> createCUAllocationRequest(huContext, singleCUStorage.getProductId(), qtyCUToUse, false))
				.destination(destination)
				.build()
				.withPropagateHUValues()
				.withTuPIItem(tuPIItemProduct.getM_HU_PI_Item())
				.withAllowPartialUnloads(true) // we allow partial loads and unloads so if a user enters a very large number, then that will just account to "all of it" and there will be no error
				.performSplit();

		return destination.getCreatedHUs();
	}

	/**
	 * Takes a TU off a LU or splits one aggregate TU into two. This has the effect of "de-aggregating" the given {@code sourceTuHU}.<br>
	 * The resulting TUs will always have the same PI as the source TU.
	 *
	 * @param sourceTuHU he source TU to process. Can be an aggregated HU and therefore represent many homogeneous TUs
	 * @param qtyTU      the number of TUs to take off or split
	 */
	public LUTUResult tuToNewTUs(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU)
	{
		assertNotReserved(sourceTuHU);
		final QtyTU availableTUs = getMaximumQtyTU(sourceTuHU);
		if (qtyTU.compareTo(availableTUs) >= 0) // the caller wants to process the entire sourceTuHU
		{
			if (handlingUnitsDAO.retrieveParentItem(sourceTuHU) == null) // ..but the sourceTuHU is not attached to a parent, so there isn't anything to do at all.)
			{
				return LUTUResult.ofSingleTopLevelTU(sourceTuHU);
			}
			if (!handlingUnitsBL.isAggregateHU(sourceTuHU))
			{
				setParent(
						sourceTuHU,
						null,
						true,
						localHuContext -> {
							final I_M_HU oldParentLU = handlingUnitsDAO.retrieveParent(sourceTuHU);
							updateAllocation(oldParentLU, sourceTuHU, sourceTuHU, null, true, localHuContext);
						},
						localHuContext -> {
							final I_M_HU newParentLU = handlingUnitsDAO.retrieveParent(sourceTuHU);
							updateAllocation(newParentLU, sourceTuHU, sourceTuHU, null, false, localHuContext);
						});

				return LUTUResult.ofSingleTopLevelTU(sourceTuHU);
			}
		}

		// note: as of now an aggregated TU needs a parent, so also if the user just wants fully to remove an aggregate TU from its parent, we still need to split it.
		return tuToTopLevelHUs(
				sourceTuHU,
				qtyTU,
				null, // luPIItem is null => top level HU is a TU
				false // newPackingMaterialsAreOurOwn doesn't matter because no new packaging material is required
		);
	}

	/**
	 * Extract a given number of TUs from an LU or TU/AggregatedTU.
	 */
	@lombok.Value
	public static class HUsToNewTUsRequest
	{
		@NonNull List<I_M_HU> sourceHUs;
		@NonNull QtyTU qtyTU;
		@Nullable ProductId expectedProductId;

		public static HUsToNewTUsRequest forSourceHuAndQty(@NonNull final I_M_HU sourceHU, final int qtyTU)
		{
			return HUsToNewTUsRequest.builder().sourceHU(sourceHU).qtyTU(qtyTU).build();
		}

		@lombok.Builder
		private HUsToNewTUsRequest(
				@Singular("sourceHU") @NonNull final List<I_M_HU> sourceHUs,
				@NonNull final QtyTU qtyTU,
				@Nullable final ProductId expectedProductId)
		{
			Check.assume(qtyTU.isPositive(), "qtyTU shall be positive");
			this.sourceHUs = sourceHUs;
			this.expectedProductId = expectedProductId;
			this.qtyTU = qtyTU;
		}

		@SuppressWarnings("unused")
		public static class HUsToNewTUsRequestBuilder
		{
			public HUsToNewTUsRequestBuilder qtyTU(final int qtyTU) {return qtyTU(QtyTU.ofInt(qtyTU));}

			public HUsToNewTUsRequestBuilder qtyTU(final QtyTU qtyTU)
			{
				this.qtyTU = qtyTU;
				return this;
			}
		}
	}

	/**
	 * Extract a given amount of TUs from an LU or TU/AggregatedTU.
	 */
	public TUsList husToNewTUs(@NonNull final HUsToNewTUsRequest newTUsRequest)
	{
		assertNoneReserved(newTUsRequest.getSourceHUs());
		QtyTU qtyTuLeft = newTUsRequest.getQtyTU();

		final ArrayList<TU> result = new ArrayList<>();
		for (final I_M_HU sourceHU : newTUsRequest.getSourceHUs())
		{
			if (qtyTuLeft.isZero())
			{
				break;
			}

			final TUsList currentResult = huToNewTUs(sourceHU, qtyTuLeft, newTUsRequest.getExpectedProductId());
			result.addAll(currentResult.toList());

			qtyTuLeft = qtyTuLeft.subtractOrZero(currentResult.getQtyTU());
		}

		return TUsList.of(result);
	}

	private TUsList huToNewTUs(
			@NonNull final I_M_HU sourceHU,
			final QtyTU qtyTU,
			@Nullable final ProductId expectedProductId)
	{
		if (handlingUnitsBL.isLoadingUnit(sourceHU))
		{
			return luExtractTUs(
					LUExtractTUsRequest.builder()
							.sourceLU(sourceHU)
							.qtyTU(qtyTU)
							.targetLU(TargetLU.NONE) // not only extract the new TUs, but also make them "free" standalone TUs.
							.expectedProductId(expectedProductId)
							.build()
			)
					.assertNoLUs()
					.getTopLevelTUs();
		}
		else if (handlingUnitsBL.isTransportUnitOrAggregate(sourceHU))
		{
			if (expectedProductId != null && !huContext.getHUStorageFactory().isSingleProductStorageMatching(sourceHU, expectedProductId))
			{
				return TUsList.EMPTY;
			}

			return tuToNewTUs(sourceHU, qtyTU).getTopLevelTUs();
		}
		else
		{
			throw new HUException("Cannot extract TUs from CU").setParameter("sourceHU", sourceHU);
		}
	}

	@Value
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	public static class TargetLU
	{
		public static final TargetLU NONE = new TargetLU(null, null);

		@Nullable I_M_HU existingLU;
		@Nullable I_M_HU_PI newLU;

		public static TargetLU ofExistingLU(@NonNull final I_M_HU existingLU) {return new TargetLU(existingLU, null);}

		public static TargetLU ofNewLU(@NonNull final I_M_HU_PI newLU) {return new TargetLU(null, newLU);}

		public boolean isExistingLU() {return existingLU != null;}

		public I_M_HU getExistingLUNotNull() {return Check.assumeNotNull(getExistingLU(), "expected existing LU not null");}

		public boolean isNewLU() {return newLU != null;}

		public I_M_HU_PI getNewLUNotNull() {return Check.assumeNotNull(getNewLU(), "expected new LU not null");}

		public HuPackingInstructionsId getNewLUIdNotNull() {return HuPackingInstructionsId.ofRepoId(getNewLUNotNull().getM_HU_PI_ID());}

		public boolean isNone() {return existingLU == null && newLU == null;}

	}

	@Value
	@Builder
	public static class LUExtractTUsRequest
	{
		@NonNull I_M_HU sourceLU;
		@NonNull QtyTU qtyTU;
		@NonNull @Builder.Default TargetLU targetLU = TargetLU.NONE;
		@Nullable HashSet<HuId> alreadyExtractedTUIds;
		@Nullable ProductId expectedProductId;
		/** product moved onto the new LU(s); only relevant if {@link #targetLU} is a new LU. See {@link #tuToNewLU(I_M_HU, QtyTU, HuPackingInstructionsId, ProductId)} */
		@Nullable ProductId newLUProductId;

		/**
		 * If {@code true}, a TU is only taken after the fuller ones of the same product and packing instructions. An overfull TU goes first.
		 * By default the LU's own order applies (separate TUs before aggregated ones), which callers that take single pieces need
		 * to not split an aggregated TU without need.
		 */
		boolean isPartFilledTUsLast;
	}

	/**
	 * Extract a given number of TUs from an LU.
	 */
	public LUTUResult luExtractTUs(@NonNull final LUExtractTUsRequest request)
	{
		assertNotReserved(request.getSourceLU());
		@NonNull final LU sourceLU = retrieveLUWithTUs(request.getSourceLU());
		@NonNull final QtyTU qtyTU = request.getQtyTU();
		@NonNull final HashSet<HuId> alreadyExtractedTUIds = request.getAlreadyExtractedTUIds() != null
				? request.getAlreadyExtractedTUIds()
				: new HashSet<>();
		@Nullable final ProductId expectedProductId = request.getExpectedProductId();

		//
		// Validate request
		Check.assumeGreaterThanZero(qtyTU.toInt(), "qtyTU");

		final TargetLU targetLU = request.getTargetLU();
		QtyTU qtyTUsRemaining = qtyTU; // how many TUs we still have to extract
		LUTUResult result = LUTUResult.EMPTY;
		I_M_HU lastNewLU = null; // only relevant if targetLU is a new LU: the LU that was created last, which might still have room for more TUs

		//
		// Check if we can take the LU as is.
		// Note: in this case the source LU keeps its current LU item (e.g. the generic one), even if a product-specific item would exist for request.newLUProductId;
		// the LU is not rebuilt, because it already has the requested packing instructions and exactly the requested TUs.
		if (!sourceLU.containsAnyOfHUIds(alreadyExtractedTUIds) // sourceLU shall not (soon to) be modified, it must be intact
				&& QtyTU.equals(sourceLU.getQtyTU(), qtyTU) // expected number of TUs
				&& isSourceLUMatching_TargetLU(sourceLU, targetLU) // expected packing
				&& isSourceLUMatching_SingleProductId(sourceLU, expectedProductId) // expected single product
		)
		{
			return LUTUResult.ofLU(sourceLU);
		}

		// if keepSourceLuAsParent==true, then includedHUs probably contains TUs we already extracted; that's why we need alreadyExtractedTUIds.
		final List<TU> sourceTUs = request.isPartFilledTUsLast() ? sortPartFilledTUsLast(sourceLU.getTus().toList()) : sourceLU.getTus().toList();
		for (final TU tu : sourceTUs)
		{
			if (qtyTUsRemaining.isZero())
			{
				break;
			}
			if (alreadyExtractedTUIds.contains(tu.getId()))
			{
				continue;
			}
			if (expectedProductId != null && !isSingleProductMatching(tu.toHU(), expectedProductId))
			{
				continue;
			}

			final LUTUResult extractedTUs;

			//
			// TU (aggregated or non-aggregated)
			if (tu.isTransportUnitOrAggregate())
			{
				final QtyTU qtyTUsAvailable = tu.getQtyTU();
				if (qtyTUsAvailable.isZero())
				{
					continue;
				}

				final QtyTU qtyTUsToExtract = qtyTUsRemaining.min(qtyTUsAvailable);
				if (targetLU.isExistingLU())
				{
					extractedTUs = tuToExistingLU(tu.toHU(), qtyTUsToExtract, targetLU.getExistingLUNotNull());
				}
				else if (targetLU.isNewLU())
				{
					final TUsToNewLUsResult tusToNewLUsResult = tuToLastNewLUThenNewLUs(tu.toHU(), qtyTUsToExtract, targetLU.getNewLUIdNotNull(), request.getNewLUProductId(), lastNewLU);
					extractedTUs = tusToNewLUsResult.getResult();
					lastNewLU = tusToNewLUsResult.getLastNewLU();
				}
				else if (targetLU.isNone())
				{
					extractedTUs = tuToNewTUs(tu.toHU(), qtyTUsToExtract);
				}
				else
				{
					throw new AdempiereException("Unknown LU target: " + targetLU);
				}
			}
			//
			// VHU on LU
			else if (tu.isVHU())
			{
				// Skip VHUs, which are directly set on LU
				extractedTUs = LUTUResult.EMPTY;
			}
			else
			{
				throw new AdempiereException("Unknown HU type: " + tu);
			}

			result = result.mergeWith(extractedTUs);
			qtyTUsRemaining = qtyTUsRemaining.subtractOrZero(extractedTUs.getQtyTUs());

		} // each TU

		alreadyExtractedTUIds.addAll(result.getAllTUIds());

		return result;
	}

	@Value
	private static class TUsToNewLUsResult
	{
		@NonNull LUTUResult result;
		@Nullable I_M_HU lastNewLU;
	}

	/**
	 * Moves the given TUs onto new LUs, for one TU line of {@link #luExtractTUs(LUExtractTUsRequest)}:
	 * first fills the {@code lastNewLU} (which was created for a previous TU line) up to the TU capacity of its LU item, then creates further new LUs for the rest.
	 * Unlike {@link #tuToExistingLU(I_M_HU, QtyTU, I_M_HU)}, the capacity is respected, because the LUs are new LUs which we create.
	 *
	 * @param lastNewLU the LU that was created last for a previous TU line, or {@code null} if no new LU was created yet
	 */
	private TUsToNewLUsResult tuToLastNewLUThenNewLUs(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final HuPackingInstructionsId luPIId,
			@Nullable final ProductId productId,
			@Nullable final I_M_HU lastNewLU)
	{
		LUTUResult result = LUTUResult.EMPTY;
		QtyTU qtyTUsRemaining = qtyTU;

		if (lastNewLU != null)
		{
			// same LU item which tuToNewLU used (or would use) for this TU
			final I_M_HU_PI_Item luPIItem = getLuPIItem(
					luPIId,
					handlingUnitsBL.getEffectivePackingInstructionsId(sourceTuHU),
					resolveBPartnerForLUItem(null, sourceTuHU),
					productId);
			final QtyTU qtyTUsFreeOnLastNewLU = QtyTU.ofBigDecimal(luPIItem.getQty()).subtractOrZero(retrieveLUWithTUs(lastNewLU).getQtyTU());
			final QtyTU qtyTUsToLastNewLU = qtyTUsRemaining.min(qtyTUsFreeOnLastNewLU);
			if (qtyTUsToLastNewLU.isPositive())
			{
				final LUTUResult resultOnLastNewLU = tuToExistingLU(sourceTuHU, qtyTUsToLastNewLU, lastNewLU, luPIItem);
				result = result.mergeWith(resultOnLastNewLU);
				qtyTUsRemaining = qtyTUsRemaining.subtractOrZero(resultOnLastNewLU.getQtyTUs());
			}
		}

		if (qtyTUsRemaining.isZero())
		{
			return new TUsToNewLUsResult(result, lastNewLU);
		}

		final LUTUResult resultOnNewLUs = tuToNewLU(sourceTuHU, qtyTUsRemaining, luPIId, productId);
		resultOnNewLUs.assertNoTopLevelTUs();
		// LUTUProducerDestination returns the new LUs in creation order (unlike LUTUResult.mergeWith), so the last one is the one which might still have room
		final List<I_M_HU> newLUs = resultOnNewLUs.getLURecords();
		return new TUsToNewLUsResult(result.mergeWith(resultOnNewLUs), newLUs.get(newLUs.size() - 1));
	}

	/**
	 * Sorts the TUs of the same product and packing instructions by their content, fullest first. Equally full TUs keep their order.
	 * An overfull TU therefore goes first.
	 * <p>
	 * TUs only change places within their group, so a LU with several products or kinds of TUs still gives them in the same order.
	 */
	private List<TU> sortPartFilledTUsLast(@NonNull final List<TU> tus)
	{
		final HashMap<HuId, Quantity> qtyCUsPerTU = new HashMap<>();
		final ListMultimap<ProductAndPackingInstructions, Integer> positionsByGroup = ArrayListMultimap.create();
		for (int position = 0; position < tus.size(); position++)
		{
			final TU tu = tus.get(position);
			final IHUProductStorage productStorage = tu.isTransportUnitOrAggregate() ? getSingleProductStorageOrNull(tu.toHU()) : null;
			if (productStorage != null)
			{
				qtyCUsPerTU.put(tu.getId(), computeQtyCUsPerTU(tu, productStorage));
				positionsByGroup.put(
						ProductAndPackingInstructions.of(productStorage.getProductId(), handlingUnitsBL.getEffectivePackingInstructionsId(tu.toHU())),
						position);
			}
		}

		final Comparator<TU> fullestFirst = Comparator.comparing((TU tu) -> qtyCUsPerTU.get(tu.getId())).reversed();

		final ArrayList<TU> result = new ArrayList<>(tus);
		for (final ProductAndPackingInstructions group : positionsByGroup.keySet())
		{
			final List<Integer> positions = positionsByGroup.get(group);
			final List<TU> sortedTUs = positions.stream().map(tus::get).sorted(fullestFirst).collect(ImmutableList.toImmutableList());
			for (int i = 0; i < positions.size(); i++)
			{
				result.set(positions.get(i), sortedTUs.get(i));
			}
		}
		return result;
	}

	@Value(staticConstructor = "of")
	private static class ProductAndPackingInstructions
	{
		@NonNull ProductId productId;
		@NonNull HuPackingInstructionsId packingInstructionsId;
	}

	private static Quantity computeQtyCUsPerTU(@NonNull final TU tu, @NonNull final IHUProductStorage productStorage)
	{
		// more digits than the UOM has, because the TUs of an aggregated TU may hold an uneven quantity on average
		return productStorage.getQtyInStockingUOM().divide(tu.getQtyTU().toBigDecimal(), 12, RoundingMode.HALF_UP);
	}

	/**
	 * A product that was completely taken out leaves a storage with quantity zero; such storages only count if the HU holds nothing else.
	 */
	@Nullable
	private IHUProductStorage getSingleProductStorageOrNull(@NonNull final I_M_HU hu)
	{
		final List<IHUProductStorage> productStorages = huContext.getHUStorageFactory().getStorage(hu).getProductStorages();
		final List<IHUProductStorage> notEmptyStorages = productStorages.stream()
				.filter(productStorage -> !productStorage.isEmpty())
				.collect(ImmutableList.toImmutableList());

		final List<IHUProductStorage> relevantStorages = notEmptyStorages.isEmpty() ? productStorages : notEmptyStorages;
		return relevantStorages.size() == 1 ? relevantStorages.get(0) : null;
	}

	private boolean isSingleProductMatching(@NonNull final I_M_HU hu, @NonNull final ProductId expectedProductId)
	{
		final IHUProductStorage productStorage = getSingleProductStorageOrNull(hu);
		return productStorage != null && ProductId.equals(productStorage.getProductId(), expectedProductId);
	}

	private boolean isSourceLUMatching_TargetLU(
			@NonNull final LU sourceLU,
			@NonNull final TargetLU targetLU)
	{
		if (targetLU.isNone())
		{
			return true;
		}
		else if (targetLU.isNewLU())
		{
			return HuPackingInstructionsId.equals(targetLU.getNewLUIdNotNull(), handlingUnitsBL.getPIId(sourceLU.toHU()));
		}
		else
		{
			return false;
		}
	}

	private boolean isSourceLUMatching_SingleProductId(
			@NonNull final LU sourceLU,
			@Nullable final ProductId expectedProductId)
	{
		return expectedProductId == null || isSingleProductMatching(sourceLU.toHU(), expectedProductId);
	}

	private LU retrieveLUWithTUs(@NonNull final I_M_HU luHU)
	{
		Check.assume(handlingUnitsBL.isLoadingUnit(luHU), "Expected LU: {}", luHU);

		final ArrayList<TU> tus = new ArrayList<>();

		final Set<Integer> seenTUIds = new HashSet<>();
		for (final I_M_HU_Item luItem : handlingUnitsDAO.retrieveItems(luHU))
		{
			for (final I_M_HU tuHU : handlingUnitsDAO.retrieveIncludedHUs(luItem))
			{
				final int tuId = tuHU.getM_HU_ID();
				if (!seenTUIds.add(tuId))
				{
					continue;
				}

				final TU tu;

				//
				// Aggregated TUs
				if (isAggregatedTUHolder(luItem))
				{
					final QtyTU qtyTUs = getTUsCount(luItem);
					if (qtyTUs.isPositive())
					{
						tu = TU.ofAggregatedTU(tuHU, qtyTUs);
					}
					else
					{
						tu = null;
					}
				}
				//
				// Single (non-aggregated) TU
				// or VHU on LU
				else
				{
					tu = TU.ofSingleTU(tuHU);
				}

				if (tu != null)
				{
					tus.add(tu);
				}
			}
		}

		return LU.of(luHU, tus)
				.markedAsPreExistingLU();
	}

	/**
	 * @param parentItem may be {@code null} if the childHU in question is removed from it's parent HU.
	 */
	private void setParent(
			@NonNull final I_M_HU childHU,
			@Nullable final I_M_HU_Item parentItem,
			final boolean failIfAggregatedTU,
			@NonNull final Consumer<IHUContext> beforeParentChange,
			@NonNull final Consumer<IHUContext> afterParentChange)
	{
		final int parentItemId = parentItem == null ? 0 : parentItem.getM_HU_Item_ID();
		if (childHU.getM_HU_Item_Parent_ID() == parentItemId)
		{
			// Nothing to do. Note that IHUTrxBL.setParentHU() won't do anything either.
			// But by returning even before we call it, we avoid applying 'beforeParentChange' and 'afterParentChange'.
			// That way, we avoid one useless -1/+1 pair of allocations
			return;
		}

		huTrxBL
				.createHUContextProcessorExecutor(huContext)
				.run(
						localHuContext -> {
							Preconditions.checkNotNull(localHuContext, "Param 'localHuContext' may not be null");
							trxManager.assertTrxNotNull(localHuContext);

							beforeParentChange.accept(localHuContext);

							// Take it out from its parent
							huTrxBL.setParentHU(IHUTrxBL.ChangeParentHURequest.builder()
									.huContext(localHuContext)
									.parentHUItem(parentItem) // might be null
									.hu(childHU)
									.destroyOldParentIfEmptyStorage(true)
									.failIfAggregateTU(failIfAggregatedTU)
									.build());

							afterParentChange.accept(localHuContext);

							return IHUContextProcessor.NULL_RESULT; // we don't care about the result
						});
	}

	public LUTUResult tuToNewLU(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final HuPackingInstructionsId luPIId)
	{
		return tuToNewLU(sourceTuHU, qtyTU, luPIId, null);
	}

	/**
	 * @param productId the product that is moved onto the new LU(s); if an LU PI item is configured for exactly this product, it is used (and its TU capacity splits the TUs over LUs).
	 *                  {@code null} (e.g. unknown or several products) means "no product context": product-specific LU items are not eligible.
	 */
	public LUTUResult tuToNewLU(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final HuPackingInstructionsId luPIId,
			@Nullable final ProductId productId)
	{
		assertNotReserved(sourceTuHU);
		final HuPackingInstructionsId tuPIId = handlingUnitsBL.getEffectivePackingInstructionsId(sourceTuHU);
		final BPartnerId bpartnerId = resolveBPartnerForLUItem(null, sourceTuHU);

		final I_M_HU_PI_Item luPIItem = getLuPIItem(luPIId, tuPIId, bpartnerId, productId);

		return tuToNewLUs(sourceTuHU, qtyTU, luPIItem, true);
	}

	/**
	 * Resolves the partner used to look up a partner-bound LU to TU packing instructions item.
	 * Precedence: the target LU's partner, then the source TU's own partner, then the partner of the pallet the source TU sits on.
	 * The last one is needed because the partner of a partner-bound item is often only set on the pallet, not on the TUs taken off it.
	 */
	@Nullable
	private BPartnerId resolveBPartnerForLUItem(@Nullable final I_M_HU targetLU, @NonNull final I_M_HU sourceTuHU)
	{
		if (targetLU != null)
		{
			final BPartnerId targetLUBPartnerId = IHandlingUnitsBL.extractBPartnerIdOrNull(targetLU);
			if (targetLUBPartnerId != null)
			{
				return targetLUBPartnerId;
			}
		}

		final BPartnerId tuBPartnerId = IHandlingUnitsBL.extractBPartnerIdOrNull(sourceTuHU);
		if (tuBPartnerId != null)
		{
			return tuBPartnerId;
		}

		final I_M_HU topLevelParent = handlingUnitsBL.getTopLevelParent(sourceTuHU);
		if (topLevelParent == null || HuId.equals(HuId.ofRepoId(topLevelParent.getM_HU_ID()), HuId.ofRepoId(sourceTuHU.getM_HU_ID())))
		{
			return null;
		}
		return IHandlingUnitsBL.extractBPartnerIdOrNull(topLevelParent);
	}

	/**
	 * Finds the LU to TU item of the LU's own packing instructions version for the given partner (which may be the partner of the pallet the TU was taken from, not the LU's own).
	 */
	private Optional<I_M_HU_PI_Item> retrieveLUItemForTU(
			@NonNull final I_M_HU luHU,
			@NonNull final HuPackingInstructionsId tuPIId,
			@NonNull final BPartnerId bpartnerId)
	{
		return retrieveFirstLUItem(luHU.getM_HU_PI_Version(), tuPIId, bpartnerId);
	}

	/**
	 * Picks the LU to TU item (item type HU) of the given LU version that fits the partner.
	 * If both a generic item and one bound to the partner exist, the partner-bound one wins; remaining ties are broken by lowest M_HU_PI_Item_ID, so that the outcome is deterministic.
	 *
	 * @param tuPIId if {@code null}, the included packing instructions are not constrained
	 */
	private Optional<I_M_HU_PI_Item> retrieveFirstLUItem(
			@NonNull final I_M_HU_PI_Version luPIVersion,
			@Nullable final HuPackingInstructionsId tuPIId,
			@Nullable final BPartnerId bpartnerId)
	{
		return handlingUnitsDAO.retrievePIItems(luPIVersion, bpartnerId)
				.stream()
				.filter(piItem -> X_M_HU_PI_Item.ITEMTYPE_HandlingUnit.equals(piItem.getItemType()))
				.filter(piItem -> tuPIId == null || HuPackingInstructionsId.equals(HuPackingInstructionsId.ofRepoIdOrNull(piItem.getIncluded_HU_PI_ID()), tuPIId))
				.min(Comparator.comparing((I_M_HU_PI_Item piItem) -> piItem.getC_BPartner_ID() > 0 ? 0 : 1) // partner-bound before generic
						.thenComparingInt(I_M_HU_PI_Item::getM_HU_PI_Item_ID));
	}

	private I_M_HU_PI_Item getLuPIItem(
			@NonNull final HuPackingInstructionsId luPIId,
			@NonNull final HuPackingInstructionsId tuPIId,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		final I_M_HU_PI_Version luPIVersion = handlingUnitsDAO.retrievePICurrentVersion(luPIId);
		if (tuPIId.isRealPackingInstructions())
		{
			// a product-specific item (M_HU_PI_Item.M_Product_ID = productId) wins; otherwise the partner-aware lookup of the LU version
			final Optional<I_M_HU_PI_Item> productSpecificItem = productId != null
					? handlingUnitsDAO.retrieveFirstPIItem(luPIId, tuPIId, bpartnerId, productId).filter(piItem -> piItem.getM_Product_ID() > 0)
					: Optional.empty();
			return (productSpecificItem.isPresent() ? productSpecificItem : retrieveFirstLUItem(luPIVersion, tuPIId, bpartnerId))
					.orElseThrow(() -> {
						final String luPIName = handlingUnitsBL.getPIName(luPIId);
						final String tuPIName = handlingUnitsBL.getPIName(tuPIId);
						final String bpartnerName = bpartnerId != null ? bpartnerDAO.getBPartnerNameById(bpartnerId) : "*";
						return new AdempiereException("TU " + tuPIName + " is not configured to be stored into LU " + luPIName + ", at least for partner " + bpartnerName);
					});
		}
		else
		{
			return retrieveFirstLUItem(luPIVersion, null, bpartnerId)
					.orElseThrow(() -> {
						final String luPIName = handlingUnitsBL.getPIName(luPIId);
						final String bpartnerName = bpartnerId != null ? bpartnerDAO.getBPartnerNameById(bpartnerId) : "*";
						return new AdempiereException("CU is not configured to be stored directly into LU " + luPIName + ", at least for partner " + bpartnerName);
					});
		}
	}

	/**
	 * Creates a new LU and joins or splits a source TU to it. If the user goes with the full quantity of the (aggregate) source TU(s), and if if all fits on one LU, then the source remains unchanged and is only joined.<br>
	 * Otherwise, the source is split and distributed over many LUs.
	 *
	 * @param sourceTuHU the source TU line to process. Can be an aggregated HU and therefore represent many homogeneous TUs.
	 * @param qtyTU      the number of TUs to join or split onto the destination LU(s).
	 * @param luPIItem   the LU's PI item (with type "HU") that specifies both the LUs' PI and the number of TUs that fit on one LU.
	 */
	public LUTUResult tuToNewLUs(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@NonNull final I_M_HU_PI_Item luPIItem,
			final boolean isOwnPackingMaterials)
	{
		assertNotReserved(sourceTuHU);
		final QtyTU qtyTU_of_sourceTuHU = getMaximumQtyTU(sourceTuHU);
		if (qtyTU.compareTo(qtyTU_of_sourceTuHU) >= 0 // the complete sourceTuHU shall be processed
				&& qtyTU_of_sourceTuHU.compareTo(luPIItem.getQty()) <= 0 // the complete sourceTuHU fits onto one pallet
		)
		{
			// don't split; just create a new LU and "move" the TU

			// create the new LU
			final I_M_HU lu = handlingUnitsDAO
					.createHUBuilder(huContext)
					.setBPartnerId(IHandlingUnitsBL.extractBPartnerIdOrNull(sourceTuHU))
					.setC_BPartner_Location_ID(sourceTuHU.getC_BPartner_Location_ID())
					.setLocatorId(IHandlingUnitsBL.extractLocatorId(sourceTuHU))
					.setHUPlanningReceiptOwnerPM(isOwnPackingMaterials)
					.setHUStatus(sourceTuHU.getHUStatus()) // gh #1975: when creating a new parent-LU inherit the source's status
					.setHUClearanceStatusInfo(ClearanceStatusInfo.ofHU(sourceTuHU))
					.create(luPIItem.getM_HU_PI_Version());

			// get or create the new parent item
			final I_M_HU_Item luItem;
			final boolean isAggregatedSourceTU = handlingUnitsBL.isAggregateHU(sourceTuHU);
			{
				if (isAggregatedSourceTU)
				{
					// get the existing HA-item from LU
					luItem = handlingUnitsDAO.retrieveAggregatedItem(lu);
				}
				else
				{
					// create the new parent-item that will link sourceTuHU with lu
					final I_M_HU_PI tuPI = handlingUnitsBL.getPI(sourceTuHU);
					// a product-specific LU item chosen by the caller is never returned by the lookup below; use it if it is the link to the TU's PI.
					I_M_HU_PI_Item parentPIItem = luPIItem.getM_Product_ID() > 0 && luPIItem.getIncluded_HU_PI_ID() == tuPI.getM_HU_PI_ID()
							? luPIItem
							: handlingUnitsDAO.retrieveParentPIItemForChildHUOrNull(lu, tuPI, huContext);
					if (parentPIItem == null && luPIItem.getIncluded_HU_PI_ID() == tuPI.getM_HU_PI_ID())
					{
						// the new LU carries the TU's partner (maybe none); luPIItem is the item the LU was created from and links it to this TU's PI, even if partner-bound
						parentPIItem = luPIItem;
					}
					if (parentPIItem == null)
					{
						throw new AdempiereException("LU `" + handlingUnitsBL.getDisplayName(lu) + "` cannot stack TU `" + handlingUnitsBL.getDisplayName(sourceTuHU) + "` because there is no link between them.")
								.setParameter("sourceTuHU", sourceTuHU)
								.setParameter("tuPI", tuPI)
								.setParameter("lu", lu);
					}

					luItem = handlingUnitsDAO.createHUItemIfNotExists(lu, parentPIItem).getLeft();
				}
			}

			// store the old parent-item of sourceTuHU
			final I_M_HU_Item sourceLUItem = handlingUnitsDAO.retrieveParentItem(sourceTuHU); // needed in case sourceTuHU is an aggregate

			// assign sourceTuHU to lu
			setParent(sourceTuHU,
					luItem,
					false, // sourceTuHU might be an aggregated HU, so don't fail
					localHuContext -> {
						final I_M_HU oldParentLu = handlingUnitsDAO.retrieveParent(sourceTuHU);
						updateAllocation(oldParentLu, sourceTuHU, null, null, true, localHuContext);
					},
					localHuContext -> {
						final I_M_HU newParentLu = handlingUnitsDAO.retrieveParent(sourceTuHU);
						updateAllocation(newParentLu, sourceTuHU, null, null, false, localHuContext);
					});

			if (isAggregatedSourceTU)
			{
				// update the huItemOfLU if needed
				final I_M_HU_Item huItemOfLU = handlingUnitsDAO.retrieveItems(lu).get(0);
				final QtyTU qtyTUEffective = QtyTU.ofBigDecimal(sourceLUItem.getQty());
				huItemOfLU.setQty(qtyTUEffective.toBigDecimal());
				// a product-specific item the new LU was created for must be kept; otherwise keep the source LU's item as before
				huItemOfLU.setM_HU_PI_Item(luPIItem.getM_Product_ID() > 0 ? luPIItem : handlingUnitsBL.getPIItem(sourceLUItem));
				InterfaceWrapperHelper.save(huItemOfLU);

				huAttributesBL.updateHUAttribute(huContext, lu, sourceTuHU, AttributeConstants.ATTR_LotNumber);

				return LUTUResult.ofLU(lu, TU.ofAggregatedTU(sourceTuHU, qtyTUEffective));
			}
			else
			{
				return LUTUResult.ofLU(lu, TU.ofSingleTU(sourceTuHU));
			}
		}
		else
		{
			return tuToTopLevelHUs(sourceTuHU, qtyTU, luPIItem, isOwnPackingMaterials);
		}
	}

	/**
	 * Split TU to top-level (either LU or new TU)
	 *
	 * @param sourceTuHU                   the source TU from which we split
	 * @param qtyTU                        the TU qty which we split. This is one factor to the actual cuQty
	 * @param luPIItem                     the packing instruction for the TU level of the new hierarchy which we create. may be {@code null}. If null, then the resulting top level HU will be a TU
	 * @param newPackingMaterialsAreOurOwn if we create a new LU to put the given {@code sourceTuHU} onto, then this flag decides whether that LU's packaging material is owned by us or not.
	 */
	private LUTUResult tuToTopLevelHUs(
			@NonNull final I_M_HU sourceTuHU,
			@NonNull final QtyTU qtyTU,
			@Nullable final I_M_HU_PI_Item luPIItem,
			final boolean newPackingMaterialsAreOurOwn)
	{
		final List<IHUProductStorage> productStorages = retrieveAllProductStoragesOfTU(sourceTuHU);

		final LUTUResult result;

		// deal with the first of potentially many cuHUs and their storages
		{
			final IHUProductStorage firstProductStorage = productStorages.get(0);

			final BigDecimal qtyOfStorage = firstProductStorage.getQty().toBigDecimal();

			final BigDecimal sourceQtyCUperTU; // will be used to get the overall cuQty to transfer, by multiplying with the given qtyTU
			if (handlingUnitsBL.isAggregateHU(sourceTuHU))
			{
				final I_M_HU_Item tuHUsParentItem = handlingUnitsDAO.retrieveParentItem(sourceTuHU); // can't be null because if is was isAggregateHU() would return false.
				final BigDecimal representedTUsCount = tuHUsParentItem.getQty();
				Preconditions.checkState(representedTUsCount.signum() > 0, "Param 'tuHU' is an aggregate HU whose M_HU_Item_Parent has a qty of %s; tuHU=%s; tuHU's M_HU_Item_Parent=%s", representedTUsCount, sourceTuHU, tuHUsParentItem);

				final int uomPrecision = firstProductStorage.getC_UOM().getStdPrecision();
				// always round floor for a more stable split calculation
				sourceQtyCUperTU = qtyOfStorage.divide(representedTUsCount, uomPrecision, RoundingMode.FLOOR);
				// since we do full TU split: store how many TUs we split off, so that we update the storage qty by subtracting this number.
				final I_M_HU_Item item = sourceTuHU.getM_HU_Item_Parent();
				huContext.setProperty(AggregateHUTrxListener.mkQtyTUsToSplitPropertyKey(item), qtyTU.toBigDecimal());
			}
			else
			{
				sourceQtyCUperTU = qtyOfStorage;
			}
			final ProductId cuProductId = Preconditions.checkNotNull(firstProductStorage.getProductId(), "M_Product of firstProductStorage may not be null; firstProductStorage=%s", firstProductStorage);
			final I_C_UOM cuUOM = Preconditions.checkNotNull(firstProductStorage.getC_UOM(), "C_UOM of firstProductStorage may not be null; firstProductStorage=%s", firstProductStorage);

			final LUTUProducerDestination destination = new LUTUProducerDestination();

			// LU config
			if (luPIItem == null)
			{
				destination.setNoLU();
				destination.setIsHUPlanningReceiptOwnerPM(sourceTuHU.isHUPlanningReceiptOwnerPM());
			}
			else
			{
				destination.setLUItemPI(luPIItem);
				destination.setLUPI(luPIItem.getM_HU_PI_Version().getM_HU_PI());
				destination.setIsHUPlanningReceiptOwnerPM(newPackingMaterialsAreOurOwn);
			}

			// TU config
			final I_M_HU_PI tuPI = handlingUnitsBL.getEffectivePIVersion(sourceTuHU).getM_HU_PI();
			final I_M_HU_PI_Item materialItem = handlingUnitsDAO
					.retrievePIItems(tuPI, BPartnerId.ofRepoIdOrNull(sourceTuHU.getC_BPartner_ID()))
					.stream()
					.filter(i -> X_M_HU_PI_Item.ITEMTYPE_Material.equals(i.getItemType()))
					.findFirst().orElse(null);
			if (materialItem == null)
			{
				throw new HUException(MSG_HU_PACK_INSTR_MATERIAL_LINE_NOT_FOUND, tuPI.getName(), tuPI.getM_HU_PI_ID(), sourceTuHU.getM_HU_ID())
						.markAsUserValidationError();
			}
			destination.setTUPI(tuPI);
			destination.addCUPerTU(cuProductId, sourceQtyCUperTU, cuUOM); // explicitly declaring capacity to make sure that all aggregate HUs have it

			HUSplitBuilderCoreEngine.builder()
					.huContextInitital(huContext)
					.huToSplit(sourceTuHU)
					.requestProvider(huContext -> createCUAllocationRequest(huContext, cuProductId, Quantity.of(qtyTU.toBigDecimal().multiply(sourceQtyCUperTU), cuUOM), false))
					.destination(destination)
					.build()
					.withPropagateHUValues()
					.withTuPIItem(materialItem)

					// we allow partial loads and unloads so if a user enters a very large number, then that will just account to "all of it" and there will be no error
					.withAllowPartialUnloads(true)

					// without this, if sourceTuHU is aggregate, then the system might try to get another TU packing material from the empties warehouse, because a new M_HU record is created
					.withAutomaticallyMovePackingMaterials(false)
					.performSplit();

			result = destination.getResult();
		}

		// if productStorages has more than one element, then iterate the remaining rows
		for (int i = 1; i < productStorages.size(); i++)
		{
			final IHUProductStorage currentHuProductStorage = productStorages.get(i);

			final Quantity qtyCU = currentHuProductStorage.getQty();
			for (final I_M_HU createdTU : result.getAllTURecords())
			{
				cuToExistingTU(currentHuProductStorage.getM_HU(), qtyCU, createdTU);
			}
		}

		return result;
	}

	private Capacity extractTUCapacity(final I_M_HU tu)
	{
		final QtyTU qtyTUs = getMaximumQtyTU(tu);
		final IHUProductStorage productStorage = getSingleProductStorage(tu);
		final Quantity qtyCUsTotal = productStorage.getQty();
		final Quantity qtyCUsPerTU = qtyTUs.computeQtyCUsPerTUUsingTotalQty(qtyCUsTotal);
		return Capacity.createCapacity(qtyCUsPerTU, productStorage.getProductId());
	}

	private List<IHUProductStorage> retrieveAllProductStoragesOfTU(final I_M_HU tuHU)
	{
		final IHUStorageFactory storageFactory = handlingUnitsBL.getStorageFactory();

		final List<IHUProductStorage> productStorages = new ArrayList<>();

		if (handlingUnitsBL.isAggregateHU(tuHU))
		{
			productStorages.addAll(storageFactory.getStorage(tuHU).getProductStorages());
		}
		else
		{
			handlingUnitsDAO.retrieveIncludedHUs(tuHU)
					.forEach(cuHU -> productStorages.addAll(storageFactory.getStorage(cuHU).getProductStorages()));
		}
		Preconditions.checkState(!productStorages.isEmpty(), "The list of productStorages below the given 'tuHU' may not be empty; tuHU=%s", tuHU);
		return productStorages;
	}

	@Value
	public static class HUsToNewCUsRequest
	{
		@NonNull ImmutableList<I_M_HU> sourceHUs;
		@NonNull ProductId productId;
		@NonNull Quantity qtyCU;

		/**
		 * if true, the extract CUs, but don't let them end up stand alone;
		 * instead, keep them as separate VHU under the same parent that the respective source CU had.
		 */
		boolean keepNewCUsUnderSameParent;

		/**
		 * only the VHUs allowed by this policy are split in order to get our new CUs
		 */
		@NonNull ReservedHUsPolicy reservedVHUsPolicy;

		@lombok.Builder(toBuilder = true)
		private HUsToNewCUsRequest(
				@Singular("sourceHU") @NonNull final ImmutableList<I_M_HU> sourceHUs,
				@NonNull final ProductId productId,
				@NonNull final Quantity qtyCU,
				@Nullable final Boolean keepNewCUsUnderSameParent,
				@Nullable final ReservedHUsPolicy reservedVHUsPolicy)
		{
			Check.assumeNotEmpty(sourceHUs, "sourceHUs is not empty");

			this.sourceHUs = sourceHUs;
			this.qtyCU = qtyCU;
			this.productId = productId;
			this.keepNewCUsUnderSameParent = CoalesceUtil.coalesceNotNull(keepNewCUsUnderSameParent, false);
			this.reservedVHUsPolicy = CoalesceUtil.coalesceNotNull(reservedVHUsPolicy, ReservedHUsPolicy.CONSIDER_ALL);

			Check.assume(qtyCU.signum() > 0, "Paramater qtyCU={} needs to be >0; this={}", qtyCU, this);
		}
	}

	@Value
	@Builder
	public static class HUsToNewCUsResponse
	{
		@NonNull ImmutableList<I_M_HU> newCUs;
		@NonNull Quantity qtyCUsLeft;

		public I_M_HU singleCU() {return CollectionUtils.singleElement(newCUs);}
	}

	public I_M_HU huToNewSingleCU(@NonNull final HUsToNewCUsRequest newCURequest)
	{
		Check.assume(newCURequest.getSourceHUs().size() == 1, "Only one source HU expected: {}", newCURequest);
		return husToNewCUs(newCURequest).singleCU();
	}

	/** Like {@link #husToNewCUs(HUsToNewCUsRequest)}, but returns exactly ONE new CU: if the quantity came from several source pieces, the other new CUs are merged into the first. */
	public I_M_HU husToNewSingleCU(@NonNull final HUsToNewCUsRequest request)
	{
		Check.assume(!request.isKeepNewCUsUnderSameParent(), "keepNewCUsUnderSameParent is not supported, the result is a standalone CU: {}", request);

		return trxManager.callInThreadInheritedTrx(() -> husToNewSingleCU_InTrx(request));
	}

	private I_M_HU husToNewSingleCU_InTrx(@NonNull final HUsToNewCUsRequest request)
	{
		final List<I_M_HU> newCUs = husToNewCUs(request).getNewCUs();
		if (newCUs.isEmpty())
		{
			throw new AdempiereException("No CU could be created from the given source HUs; request=" + request);
		}

		final I_M_HU singleCU = newCUs.get(0);
		if (newCUs.size() > 1)
		{
			// never load straight from the source HUs (that would bypass the reservation guard); only merge the CUs we just split off
			cusToExistingCU(newCUs.subList(1, newCUs.size()), singleCU);
		}
		return singleCU;
	}

	/**
	 * Creates new CUs (vhus) according to the given request
	 */
	public HUsToNewCUsResponse husToNewCUs(@NonNull final HUsToNewCUsRequest newCUsRequest)
	{
		// If the policy would process reserved VHUs (e.g. CONSIDER_ALL), do a full recursive check
		// so we fail fast before touching any reserved CU.
		// If the policy already excludes reserved VHUs (e.g. CONSIDER_ONLY_NOT_RESERVED, as used by
		// HUReservationService), we skip this check — the policy itself acts as the guard.
		if (newCUsRequest.getReservedVHUsPolicy().requiresRecursiveReservationGuard())
		{
			newCUsRequest.getSourceHUs().forEach(this::assertNotReservedRecursively);
		}
		@NonNull Quantity qtyCuLeft = newCUsRequest.getQtyCU();

		final ImmutableList.Builder<I_M_HU> result = ImmutableList.builder();
		for (final I_M_HU sourceHU : newCUsRequest.getSourceHUs())
		{
			final HUsToNewCUsRequest singleHuRequest = newCUsRequest.toBuilder()
					.clearSourceHUs()
					.sourceHU(sourceHU)
					.qtyCU(qtyCuLeft)
					.build();

			final List<I_M_HU> currentResult = huToNewCUs(singleHuRequest);
			result.addAll(currentResult);

			qtyCuLeft = qtyCuLeft.subtract(calculateTotalQtyOfCUs(currentResult, qtyCuLeft.getUOM()));

			if (qtyCuLeft.signum() <= 0)
			{
				break;
			}
		}

		return HUsToNewCUsResponse.builder()
				.newCUs(result.build())
				.qtyCUsLeft(qtyCuLeft)
				.build();
	}

	/**
	 * If the given HU is aggregated, split out one TU and assign the given QR-code to it. Otherwise do nothing and jsut return the given {@code huId}.
	 */
	@NonNull
	public HuId extractIfAggregatedByQRCode(@NonNull final HuId huId, @NonNull final HUQRCode huQRCode)
	{
		huQRCodesService.get().assertQRCodeAssignedToHU(huQRCode, huId);

		final I_M_HU hu = handlingUnitsBL.getById(huId);
		assertNotReserved(hu);

		if (handlingUnitsBL.isAggregateHU(hu))
		{
			final HuId extractedTUId = splitOutTUFromAggregated(hu);

			final boolean ensureSingleAssignment = !qrCodeConfigurationService.get().isOneQrCodeForAggregatedHUsEnabledFor(hu);
			if (ensureSingleAssignment)
			{
				huQRCodesService.get().removeAssignment(huQRCode, ImmutableSet.of(huId));
			}
			huQRCodesService.get().assign(huQRCode, extractedTUId, ensureSingleAssignment);

			return extractedTUId;
		}
		else
		{
			return huId;
		}
	}

	private List<I_M_HU> huToNewCUs(@NonNull final HUsToNewCUsRequest singleSourceHuRequest)
	{
		final I_M_HU sourceHU = CollectionUtils.singleElement(singleSourceHuRequest.getSourceHUs());

		if (handlingUnitsBL.isLoadingUnit(sourceHU))
		{
			return luExtractCUs(singleSourceHuRequest);
		}
		else if (handlingUnitsBL.isTransportUnit(sourceHU))
		{
			return tuExtractCUs(singleSourceHuRequest);
		}
		else
		{
			// sourceHU is a VHU — check the policy before attempting the transform,
			// so that CONSIDER_ONLY_NOT_RESERVED returns empty instead of throwing.
			if (!singleSourceHuRequest.getReservedVHUsPolicy().isConsiderVHU(sourceHU))
			{
				return ImmutableList.of();
			}
			return cuToNewCU(sourceHU, singleSourceHuRequest.getQtyCU());
		}
	}

	private List<I_M_HU> luExtractCUs(@NonNull final HUsToNewCUsRequest singleSourceLuRequest)
	{
		Preconditions.checkArgument(singleSourceLuRequest.getQtyCU().signum() > 0, "qtyCU > 0");

		final ImmutableList.Builder<I_M_HU> extractedCUs = new ImmutableList.Builder<>();

		Quantity qtyCUsRemaining = singleSourceLuRequest.getQtyCU(); // how many CUs we still have to extract

		final I_M_HU sourceLU = CollectionUtils.singleElement(singleSourceLuRequest.getSourceHUs());

		// in this number, aggregate HUs count according to the number of TUs that they represent.
		// reminder: one "aggregated" TU can represent many TUs
		final int logicalNumberOfIncludedHUs = handlingUnitsDAO
				.retrieveIncludedHUs(sourceLU)
				.stream()
				.map(this::getMaximumQtyTU)
				.reduce(QtyTU.ZERO, QtyTU::add)
				.toInt();

		final HashSet<HuId> alreadyExtractedTUIds = new HashSet<>();

		for (int i = 0; i < logicalNumberOfIncludedHUs; i++)
		{
			if (qtyCUsRemaining.signum() <= 0)
			{
				break;
			}

			final List<I_M_HU> extractedTUs = luExtractTUs(
					LUExtractTUsRequest.builder()
							.sourceLU(sourceLU)
							.qtyTU(QtyTU.ONE) // we extract only one TU at a time because we don't know how many CUs we will get out of each TU.
							.targetLU(TargetLU.ofExistingLU(sourceLU)) // we need a "dedicated" TU, but it shall remain with sourceLU.
							.alreadyExtractedTUIds(alreadyExtractedTUIds)
							.expectedProductId(null)
							.build()
			)
					.getAllTURecords();

			// There are no real TUs in the LU. Extract the virtual HUs (CUs) directly, if found
			if (extractedTUs.isEmpty())
			{
				extractedCUs.addAll(extractCUsDirectlyFromLU(sourceLU, qtyCUsRemaining));
			}

			else
			{
				final I_M_HU extractedTU = CollectionUtils.singleElement(extractedTUs);
				final HUsToNewCUsRequest singleSourceTuRequest = singleSourceLuRequest.toBuilder()
						.clearSourceHUs()
						.sourceHU(extractedTU)
						.qtyCU(qtyCUsRemaining).build();

				final List<I_M_HU> cusFromTU = tuExtractCUs(singleSourceTuRequest);

				extractedCUs.addAll(cusFromTU);

				qtyCUsRemaining = qtyCUsRemaining.subtract(calculateTotalQtyOfCUs(cusFromTU, qtyCUsRemaining.getUOM()));
			}

		}
		return extractedCUs.build();
	}

	private ImmutableList<I_M_HU> extractCUsDirectlyFromLU(@NonNull final I_M_HU sourceLU, @NonNull Quantity qtyCUsRemaining)
	{
		if (qtyCUsRemaining.signum() <= 0)
		{
			return ImmutableList.of();
		}

		final ImmutableList.Builder<I_M_HU> extractedCUs = new ImmutableList.Builder<>();
		final List<I_M_HU> includedHUs = handlingUnitsDAO.retrieveIncludedHUs(sourceLU);

		for (final I_M_HU hu : includedHUs)
		{
			if (qtyCUsRemaining.signum() <= 0)
			{
				break;
			}

			if (!handlingUnitsBL.isVirtual(hu))
			{
				// Skip all that is not a VHU
				continue;
			}

			final Quantity qtyCUsAvailable = getMaximumQtyCU(hu, qtyCUsRemaining.getUOM());
			if (qtyCUsAvailable.signum() <= 0)
			{
				continue;
			}
			final Quantity qtyToExtract = qtyCUsAvailable.min(qtyCUsRemaining);

			final List<I_M_HU> newCUs = cuToNewCU(hu, qtyToExtract);

			extractedCUs.addAll(newCUs);
			qtyCUsRemaining = qtyCUsRemaining.subtract(qtyToExtract);
		}

		return extractedCUs.build();
	}

	private List<I_M_HU> tuExtractCUs(@NonNull final HUsToNewCUsRequest singleSourceTuRequest)
	{
		final ImmutableList.Builder<I_M_HU> extractedCUs = new ImmutableList.Builder<>();
		Quantity qtyCUsRemaining = singleSourceTuRequest.getQtyCU();

		final I_M_HU sourceTU = CollectionUtils.singleElement(singleSourceTuRequest.getSourceHUs());

		for (final I_M_HU cu : handlingUnitsDAO.retrieveIncludedHUs(sourceTU))
		{
			if (!singleSourceTuRequest.getReservedVHUsPolicy().isConsiderVHU(cu))
			{
				continue; // the request only wants us to use unreserved source HUs
			}

			final IHUProductStorage productStorageOrNull = handlingUnitsBL
					.getStorageFactory()
					.getStorage(cu)
					.getProductStorageOrNull(singleSourceTuRequest.getProductId());
			if (productStorageOrNull == null)
			{
				continue; // cu doesn't have the product we are looking for
			}

			if (qtyCUsRemaining.signum() <= 0)
			{
				break;
			}

			final List<I_M_HU> newCUs = cuToNewCU0(
					cu,
					qtyCUsRemaining,
					singleSourceTuRequest.isKeepNewCUsUnderSameParent());

			extractedCUs.addAll(newCUs);

			qtyCUsRemaining = qtyCUsRemaining.subtract(calculateTotalQtyOfCUs(newCUs, qtyCUsRemaining.getUOM()));
		}
		return extractedCUs.build();
	}

	private Quantity calculateTotalQtyOfCUs(@NonNull final List<I_M_HU> cus, @NonNull final I_C_UOM uom)
	{
		Quantity totalQtyCU = Quantity.zero(uom);

		for (final I_M_HU cu : cus)
		{
			final Quantity qtyToAdd = getMaximumQtyCU(cu, uom);

			totalQtyCU = totalQtyCU.add(qtyToAdd);
		}
		return totalQtyCU;
	}

	public void addCUsToTU(
			@NonNull final List<I_M_HU> childCUs,
			@NonNull final I_M_HU targetTU)
	{
		assertNoneReserved(childCUs);
		assertNotReserved(targetTU);
		final I_M_HU_Item tuMaterialItem = handlingUnitsDAO.retrieveItems(targetTU)
				.stream()
				.filter(piItem -> X_M_HU_PI_Item.ITEMTYPE_Material.equals(piItem.getItemType()))
				.findFirst()
				.orElseThrow(() -> new AdempiereException("No Material HU Item found for " + targetTU));

		childCUs.forEach(childCU -> {
			setParent(childCU,
					tuMaterialItem,
					true,
					// before the newChildCU's parent item is set,
					localHuContext -> {
						final I_M_HU oldParentTU = handlingUnitsDAO.retrieveParent(childCU);
						final I_M_HU oldParentLU = oldParentTU == null ? null : handlingUnitsDAO.retrieveParent(oldParentTU);
						updateAllocation(oldParentLU, oldParentTU, childCU, null, true, localHuContext);
					},

					// after the newChildCU's parent item is set,
					localHuContext -> {
						final I_M_HU newParentTU = handlingUnitsDAO.retrieveParent(childCU);
						final I_M_HU newParentLU = newParentTU == null ? null : handlingUnitsDAO.retrieveParent(newParentTU);
						updateAllocation(newParentLU, newParentTU, childCU, null, false, localHuContext);
					});

			// Make sure child CU will have the same status as the target TU
			huStatusBL.setHUStatus(huContext, childCU, targetTU.getHUStatus());
			handlingUnitsDAO.saveHU(childCU);
		});
	}

	@NonNull
	public Set<HuId> extractToTopLevel(@NonNull final Set<HUIdAndQRCode> huIdAndQRCodes)
	{
		return huIdAndQRCodes.stream()
				.map(this::extractToTopLevel)
				.collect(ImmutableSet.toImmutableSet());
	}

	@NonNull
	public HuId extractToTopLevel(@NonNull final HUIdAndQRCode huIdAndQRCode)
	{
		return extractToTopLevel(huIdAndQRCode.getHuId(), huIdAndQRCode.getHuQRCode());
	}

	@NonNull
	public HuId extractToTopLevel(@NonNull final HuId huId, @Nullable final HUQRCode huQRCode)
	{
		if (huQRCode != null)
		{
			huQRCodesService.get().assertQRCodeAssignedToHU(huQRCode, huId);
		}

		final I_M_HU hu = handlingUnitsBL.getById(huId);
		assertNotReserved(hu);
		if (handlingUnitsBL.isTopLevel(hu))
		{
			return huId;
		}
		else if (handlingUnitsBL.isAggregateHU(hu))
		{
			if (huQRCode != null)
			{
				return extractIfAggregatedByQRCode(huId, huQRCode);
			}
			else
			{
				return splitOutTU(hu);
			}
		}
		else
		{
			huTrxBL.extractHUFromParentIfNeeded(hu);
			return huId;
		}
	}

	@NonNull
	public Set<HuId> extractFromAggregatedByQrCode(
			@NonNull final HuId aggregatedHuId,
			@Nullable final HUQRCode huQRCode,
			@NonNull final QtyTU qtyTU,
			@Nullable final HuPackingInstructionsItemId newLUPackingItem)
	{
		final I_M_HU hu = handlingUnitsBL.getById(aggregatedHuId);
		assertNotReserved(hu);

		if (!handlingUnitsBL.isAggregateHU(hu))
		{
			throw new AdempiereException("extractFromAggregatedByQrCode called for a non aggregated HU!")
					.appendParametersToMessage()
					.setParameter("huId", aggregatedHuId);
		}

		final Consumer<ImmutableSet<HuId>> propagateQRConsumer;
		if (huQRCode != null)
		{
			if (!qrCodeConfigurationService.get().isOneQrCodeForAggregatedHUsEnabledFor(hu))
			{
				throw new AdempiereException("extractFromAggregatedByQrCode cannot be performed as OneQrCodeForAggregatedHUs is not enabled!")
						.appendParametersToMessage()
						.setParameter("huId", aggregatedHuId);
			}

			huQRCodesService.get().assertQRCodeAssignedToHU(huQRCode, aggregatedHuId);
			propagateQRConsumer = (newHUIds) -> huQRCodesService.get().assign(huQRCode, newHUIds);
		}
		else
		{
			propagateQRConsumer = (newHUIds) -> {};
		}

		if (newLUPackingItem != null)
		{
			final I_M_HU_PI_Item newLUPIItem = handlingUnitsBL.getPackingInstructionItemById(newLUPackingItem);
			final List<I_M_HU> newLUs = tuToNewLUs(hu, qtyTU, newLUPIItem, false).getLURecords();
			final ImmutableSet<HuId> newAggreagtedHUIds = newLUs.stream()
					.map(handlingUnitsDAO::retrieveIncludedHUs)
					.flatMap(Collection::stream)
					.map(I_M_HU::getM_HU_ID)
					.map(HuId::ofRepoId)
					.collect(ImmutableSet.toImmutableSet());
			propagateQRConsumer.accept(newAggreagtedHUIds);
			return newLUs.stream()
					.map(I_M_HU::getM_HU_ID)
					.map(HuId::ofRepoId)
					.collect(ImmutableSet.toImmutableSet());
		}
		else
		{
			final ImmutableSet<HuId> splitHuIds = splitOutTUsFromAggregated(hu, qtyTU);
			propagateQRConsumer.accept(splitHuIds);
			return splitHuIds;
		}
	}

	@NonNull
	public HuId splitOutTU(@NonNull final I_M_HU hu)
	{
		final I_M_HU extractedTU = splitOutTURecord(hu);
		return HuId.ofRepoId(extractedTU.getM_HU_ID());
	}

	@NonNull
	public I_M_HU splitOutTURecord(@NonNull final I_M_HU hu)
	{
		return tuToNewTUs(hu, QtyTU.ONE).getSingleTopLevelTURecord();
	}

	@NonNull
	private ImmutableSet<HuId> splitOutTUsFromAggregated(@NonNull final I_M_HU hu, @NonNull final QtyTU qtyTU)
	{
		final QtyTU availableNrOfTUs = handlingUnitsBL.getTUsCount(hu);
		if (qtyTU.isGreaterThan(availableNrOfTUs))
		{
			throw new AdempiereException("Not enough TUs available!")
					.appendParametersToMessage()
					.setParameter("qtyTUToMove", qtyTU.toInt())
					.setParameter("availableQtyTU", availableNrOfTUs.toInt());
		}

		final List<I_M_HU> extractedTUs = HUTransformService.builderForHUcontext()
				.huContext(huContext)
				.allowedReservedVhuIds(allowedReservedVhuIds)
				.build()
				.tuToNewTUs(hu, qtyTU).getAllTURecords();
		return extractedTUs.stream()
				.map(I_M_HU::getM_HU_ID)
				.map(HuId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	@NonNull
	private HuId splitOutTUFromAggregated(@NonNull final I_M_HU hu)
	{
		final Set<HuId> extractedTUIds = splitOutTUsFromAggregated(hu, QtyTU.ONE);
		return CollectionUtils.singleElement(extractedTUIds);
	}

	public HuId tusToExistingLU(
			@NonNull final List<I_M_HU> tusOrVhus,
			@Nullable final I_M_HU existingLU)
	{
		assertNoneReserved(tusOrVhus);
		if (existingLU != null)
		{
			assertNotReserved(existingLU);
		}
		return trxManager.callInThreadInheritedTrx(() -> tusToLU(tusOrVhus, existingLU, null));
	}

	public HuId tusToExistingLUId(
			@NonNull final List<I_M_HU> tusOrVhus,
			@NonNull final HuId existingLUId)
	{
		assertNoneReserved(tusOrVhus);
		final I_M_HU existingLU = handlingUnitsBL.getById(existingLUId);
		assertNotReserved(existingLU);
		return trxManager.callInThreadInheritedTrx(() -> tusToLU(tusOrVhus, existingLU, null));
	}

	public HuId tuIdsToExistingLUId(
			@NonNull final Set<HuId> tusOrVhuIds,
			@NonNull final HuId existingLUId)
	{
		final List<I_M_HU> tusOrVhus = handlingUnitsBL.getByIds(tusOrVhuIds);
		assertNoneReserved(tusOrVhus);
		final I_M_HU existingLU = handlingUnitsBL.getById(existingLUId);
		assertNotReserved(existingLU);
		return trxManager.callInThreadInheritedTrx(() -> tusToLU(tusOrVhus, existingLU, null));
	}

	private HuId tusToLU(
			@NonNull final Collection<I_M_HU> tusOrVhus,
			@Nullable final I_M_HU existingLU,
			@Nullable final HuPackingInstructionsItemId newLUPIItemId)
	{
		I_M_HU lu = existingLU;

		for (final I_M_HU tu : tusOrVhus)
		{

			if (lu == null)
			{
				final I_M_HU_PI_Item newLUPIItem = handlingUnitsBL.getPackingInstructionItemById(Objects.requireNonNull(newLUPIItemId));

				final LUTUResult createdLUs = tuToNewLUs(
						tu,
						QtyTU.ONE,
						newLUPIItem,
						false);
				lu = createdLUs.getSingleLURecord();
			}
			else
			{
				tuToExistingLU(tu, QtyTU.ONE, lu);
			}
		}

		if (lu == null)
		{
			// shall not happen
			throw new AdempiereException("No LU was created");
		}

		return HuId.ofRepoId(lu.getM_HU_ID());
	}

	@NonNull
	public ImmutableList<I_M_HU> cusToExistingTU(
			@NonNull final List<I_M_HU> sourceCuHUs,
			@NonNull final I_M_HU targetTuHU)
	{
		assertNoneReserved(sourceCuHUs);
		assertNotReserved(targetTuHU);
		final ImmutableList.Builder<I_M_HU> resultCollector = ImmutableList.builder();
		sourceCuHUs.forEach(sourceCU -> {
			final Quantity quantity = getSingleProductStorage(sourceCU).getQtyInStockingUOM();
			resultCollector.addAll(cuToExistingTU(sourceCU, quantity, targetTuHU));
		});

		return resultCollector.build();
	}

	public void cusToExistingCU(@NonNull final List<I_M_HU> sourceCuHUs, @NonNull final I_M_HU targetCU)
	{
		assertNoneReserved(sourceCuHUs);
		assertNotReserved(targetCU);
		sourceCuHUs.forEach(sourceCU -> cuToExistingCU(sourceCU, targetCU));
	}

	private void cuToExistingCU(@NonNull final I_M_HU sourceCuHU, @NonNull final I_M_HU targetHU)
	{
		trxManager.runInThreadInheritedTrx(() -> cuToExistingCU_InTrx(sourceCuHU, targetHU));
	}

	private void cuToExistingCU_InTrx(
			@NonNull final I_M_HU sourceCuHU,
			@NonNull final I_M_HU targetHU)
	{
		final IMutableHUContext huContextWithOrgId = huContextFactory.createMutableHUContext(InterfaceWrapperHelper.getContextAware(targetHU));
		final List<IHUProductStorage> productStorages = huContext.getHUStorageFactory()
				.getStorage(targetHU)
				.getProductStorages();
		if (productStorages.size() > 1)
		{
			throw new AdempiereException("CUs with more than one product are not supported!");
		}

		final IAllocationSource source = HUListAllocationSourceDestination
				.of(sourceCuHU, AllocationStrategyType.UNIFORM)
				.setDestroyEmptyHUs(true);
		final IAllocationDestination destination = HUListAllocationSourceDestination.of(targetHU, AllocationStrategyType.UNIFORM);

		final IHUProductStorage sourceProductStorage = getSingleProductStorage(sourceCuHU);
		final ProductId targetHUProductId = productStorages.isEmpty()
				? sourceProductStorage.getProductId()
				: productStorages.get(0).getProductId();

		Check.assume(sourceProductStorage.getProductId().equals(targetHUProductId), "Source and Target HU productId must match!");

		HULoader.of(source, destination)
				.load(AllocationUtils.builder()
						.setHUContext(huContextWithOrgId)
						.setDateAsToday()
						.setProduct(sourceProductStorage.getProductId())
						.setQuantity(sourceProductStorage.getQtyInStockingUOM())
						.setFromReferencedModel(sourceCuHU)
						.setForceQtyAllocation(true)
						.create());
	}
}
