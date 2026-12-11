/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2020 metas GmbH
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

package de.metas.inoutcandidate;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerContactId;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.cache.model.CacheInvalidateMultiRequest;
import de.metas.cache.model.ModelCacheInvalidationService;
import de.metas.cache.model.ModelCacheInvalidationTiming;
import de.metas.externalsystem.ExternalSystemId;
import de.metas.inout.PriorityRule;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.exportaudit.APIExportStatus;
import de.metas.inoutcandidate.invalidation.segments.IShipmentScheduleSegment;
import de.metas.inoutcandidate.invalidation.segments.ShipmentScheduleAttributeSegment;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_Recompute;
import de.metas.order.OrderAndLineId;
import de.metas.order.OrderId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.shipping.CarrierProductId;
import de.metas.shipping.ShipperId;
import de.metas.shipping.mpackage.PackageId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.ICompositeQueryFilter;
import org.adempiere.ad.dao.ICompositeQueryUpdater;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryOrderBy.Direction;
import org.adempiere.ad.dao.IQueryOrderBy.Nulls;
import org.adempiere.ad.dao.impl.ASIQueryFilterModifier;
import org.adempiere.ad.dao.impl.DateTruncQueryFilterModifier;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.service.ClientId;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.compiere.model.IQuery;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_PackageLine;
import org.compiere.model.X_C_Order;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_AD_Client_ID;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_ExportStatus;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_PreparationDate;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMNNAME_Processed;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMN_CanBeExportedFrom;
import static de.metas.inoutcandidate.model.I_M_ShipmentSchedule.COLUMN_QtyToDeliver;
import static de.metas.inoutcandidate.model.X_M_ShipmentSchedule.EXPORTSTATUS_DONT_EXPORT;
import static de.metas.inoutcandidate.model.X_M_ShipmentSchedule.EXPORTSTATUS_EXPORTED;
import static de.metas.inoutcandidate.model.X_M_ShipmentSchedule.EXPORTSTATUS_EXPORTED_AND_FORWARDED;
import static org.adempiere.ad.dao.impl.CompareQueryFilter.Operator.GREATER;
import static org.adempiere.ad.dao.impl.CompareQueryFilter.Operator.LESS_OR_EQUAL;
import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.loadByRepoIdAwares;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.compiere.util.TimeUtil.asTimestamp;

/**
 * Repository Tables: M_ShipmentSchedule (query owner), M_ShipmentSchedule_QtyPicked (read, {@link #loadByPackageIds}),
 * M_ShipmentSchedule_Recompute (sub-query filter only), M_PackageLine (read, {@link #loadByPackageIds}),
 * M_Locator (read, {@link #streamFromSegment}), C_Order (sub-query filter only)
 * Repository Cluster: ShipmentScheduleRepository, CTDeliveryPlanningRepository (uses M_ShipmentSchedule only as a sub-query filter)
 */
@Repository
@RequiredArgsConstructor
public class ShipmentScheduleRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final ModelCacheInvalidationService cacheInvalidationService;
	@NonNull private final IShipmentScheduleEffectiveBL shipmentScheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);
	@NonNull private final IAttributeSetInstanceBL asiBL = Services.get(IAttributeSetInstanceBL.class);

	public static ShipmentScheduleRepository newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				ShipmentScheduleRepository.class,
				() -> new ShipmentScheduleRepository(ModelCacheInvalidationService.newInstanceForUnitTesting())
		);
	}

	public ImmutableList<ShipmentSchedule> getBy(@NonNull final ShipmentScheduleQuery query)
	{
		return getMapBy(query).values().asList();
	}

	public ImmutableMap<ShipmentScheduleId, ShipmentSchedule> getMapBy(@NonNull final ShipmentScheduleQuery query)
	{
		final List<I_M_ShipmentSchedule> records = toSqlQuery(query)
				.create()
				.list();

		final ImmutableMap.Builder<ShipmentScheduleId, ShipmentSchedule> result = ImmutableMap.builder();
		for (final I_M_ShipmentSchedule record : records)
		{
			result.put(ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID()), ofRecord(record));
		}
		return result.build();
	}

	@NonNull
	private IQueryBuilder<I_M_ShipmentSchedule> toSqlQuery(@NonNull final ShipmentScheduleQuery query)
	{
		if (query.isAny())
		{
			throw new AdempiereException("Any query is not allowed");
		}

		final IQueryBuilder<I_M_ShipmentSchedule> queryBuilder = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(COLUMNNAME_AD_Client_ID, ClientId.METASFRESH);

		if (!query.getShipmentScheduleIds().isEmpty())
		{
			queryBuilder.addInArrayFilter(COLUMNNAME_M_ShipmentSchedule_ID, query.getShipmentScheduleIds());
		}

		if (query.getQueryFilter() != null)
		{
			queryBuilder.filter(query.getQueryFilter());
		}

		if (query.getProductId() != null)
		{
			queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID, query.getProductId());
		}
		if (!query.getWarehouseIds().isEmpty())
		{
			final ICompositeQueryFilter<I_M_ShipmentSchedule> inArrayWithoutOverride = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.setJoinAnd()
					.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_ID, query.getWarehouseIds())
					.addIsNull(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID);

			queryBuilder.addFilter(queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
							.setJoinOr()
							.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID, query.getWarehouseIds())
							.addFilter(inArrayWithoutOverride));
		}
		if (query.getShipperId() != null)
		{
			queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID, query.getShipperId());
		}
		if (query.getAttributesKey() != null)
		{
			queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_AttributeSetInstance_ID, query.getAttributesKey().getAsString(), ASIQueryFilterModifier.instance);
		}
		if (query.getOrgId() != null)
		{
			queryBuilder.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_AD_Org_ID, query.getOrgId());
		}
		if (query.isOnlyNonZeroReservedQty())
		{
			queryBuilder.addNotEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyReserved, 0);
		}

		if (query.getExportStatus() != null)
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_ExportStatus, query.getExportStatus().getCode());
		}

		final Instant canBeExportedFrom = query.getCanBeExportedFrom();

		if (canBeExportedFrom != null)
		{
			if (query.isOnlyIfAllFromOrderExportable())
			{
				final IQuery<I_C_Order> orderIdsWithSchedulesForTheFuture = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
						.addCompareFilter(I_M_ShipmentSchedule.COLUMNNAME_CanBeExportedFrom, GREATER, canBeExportedFrom)
						.addOnlyActiveRecordsFilter() // if a shipmentSchedule is inactive or was already exported, or shall *not* be exported, then don't let it stop the others
						.addNotInArrayFilter(COLUMNNAME_ExportStatus, ImmutableList.of(EXPORTSTATUS_DONT_EXPORT, EXPORTSTATUS_EXPORTED, EXPORTSTATUS_EXPORTED_AND_FORWARDED))
						.andCollect(I_C_Order.COLUMNNAME_C_Order_ID, I_C_Order.class)
						.create();
				queryBuilder.addNotInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, I_C_Order.COLUMNNAME_C_Order_ID, orderIdsWithSchedulesForTheFuture);
			}
			else
			{
				queryBuilder.addCompareFilter(COLUMN_CanBeExportedFrom, LESS_OR_EQUAL, asTimestamp(canBeExportedFrom));
			}
		}

		if (!query.isIncludeInvalid())
		{
			if (query.isOnlyIfAllFromOrderExportable())
			{
				final IQuery<I_C_Order> orderIdsWithInvalidSchedules = queryBL.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
						.andCollect(I_M_ShipmentSchedule_Recompute.COLUMN_M_ShipmentSchedule_ID)
						.addOnlyActiveRecordsFilter() // if a shipmentSchedule is inactive or was already exported, or shall *not* be exported, then don't let it stop the others
						.addNotInArrayFilter(COLUMNNAME_ExportStatus, ImmutableList.of(EXPORTSTATUS_DONT_EXPORT, EXPORTSTATUS_EXPORTED, EXPORTSTATUS_EXPORTED_AND_FORWARDED))
						.andCollect(I_M_ShipmentSchedule.COLUMN_C_Order_ID)
						.create();
				queryBuilder.addNotInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, I_C_Order.COLUMNNAME_C_Order_ID, orderIdsWithInvalidSchedules);
			}
			else
			{
				final IQuery<I_M_ShipmentSchedule_Recompute> recomputeQuery = queryBL
						.createQueryBuilder(I_M_ShipmentSchedule_Recompute.class)
						.create();
				queryBuilder.addNotInSubQueryFilter(COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule_Recompute.COLUMNNAME_M_ShipmentSchedule_ID, recomputeQuery);
			}
		}
		if (!query.isIncludeWithQtyToDeliverZero())
		{
			if (query.isOnlyIfAllFromOrderExportable())
			{
				final IQuery<I_C_Order> orderIdsWithZeroQtyToDeliver = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
						.addCompareFilter(COLUMN_QtyToDeliver, LESS_OR_EQUAL, BigDecimal.ZERO)
						.addOnlyActiveRecordsFilter() // if a shipmentSchedule is inactive or was already exported, or shall *not* be exported, then don't let it stop the others
						.addNotInArrayFilter(COLUMNNAME_ExportStatus, ImmutableList.of(EXPORTSTATUS_DONT_EXPORT, EXPORTSTATUS_EXPORTED, EXPORTSTATUS_EXPORTED_AND_FORWARDED))
						.andCollect(I_C_Order.COLUMNNAME_C_Order_ID, I_C_Order.class)
						.create();
				queryBuilder.addNotInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, I_C_Order.COLUMNNAME_C_Order_ID, orderIdsWithZeroQtyToDeliver);
			}
			else
			{
				queryBuilder.addCompareFilter(COLUMN_QtyToDeliver, GREATER, BigDecimal.ZERO);
			}
		}

		if (!query.isIncludeProcessed())
		{
			queryBuilder.addNotEqualsFilter(COLUMNNAME_Processed, true);
		}

		if (query.isOnlyNonZeroReservedQty())
		{
			queryBuilder.addNotEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_QtyReserved, 0);
		}

		if (query.getPreparationDate() != null)
		{
			queryBuilder.addCoalesceEqualsFilter(
					query.getPreparationDate(),
					DateTruncQueryFilterModifier.DAY,
					COLUMNNAME_PreparationDate_Override, COLUMNNAME_PreparationDate);
		}

		if (query.isFromCompleteOrderOrNullOrder())
		{
			final IQuery<I_C_Order> completedOrClosedOrdersQuery = queryBL.createQueryBuilder(I_C_Order.class)
					.addInArrayFilter(I_C_Order.COLUMN_DocStatus, X_C_Order.DOCSTATUS_Closed, X_C_Order.DOCSTATUS_Completed)
					.create();

			queryBuilder.addFilter(queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.setJoinOr()
					.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_C_Order_ID, null)
					.addInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, I_C_Order.COLUMNNAME_C_Order_ID, completedOrClosedOrdersQuery)
			);
		}

		if (query.getIsScheduledForPicking() != null)
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_IsScheduledForPicking, query.getIsScheduledForPicking());
		}

		if (query.getLimit().isLimited())
		{
			queryBuilder.setLimit(query.getLimit());
		}

		if (query.isOrderByOrderId())
		{
			queryBuilder.orderBy()
					.addColumn(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, Direction.Ascending, Nulls.First)
					.endOrderBy();
		}
		else
		{
			queryBuilder
					.orderBy(COLUMNNAME_M_ShipmentSchedule_ID);
		}

		return queryBuilder;
	}

	private ShipmentSchedule ofRecord(final I_M_ShipmentSchedule record)
	{
		final OrgId orgId = OrgId.ofRepoId(record.getAD_Org_ID());
		final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID());

		final OrderAndLineId orderAndLineId = record.getC_Order_ID() > 0 && record.getC_OrderLine_ID() > 0
				? OrderAndLineId.ofRepoIds(record.getC_Order_ID(), record.getC_OrderLine_ID())
				: null;

		final ShipmentSchedule.ShipmentScheduleBuilder shipmentScheduleBuilder = ShipmentSchedule.builder()
				.id(shipmentScheduleId)
				.orgId(orgId)

				.shipBPartnerId(shipmentScheduleEffectiveBL.getBPartnerId(record))
				.shipLocationId(shipmentScheduleEffectiveBL.getBPartnerLocationId(record))
				.shipContactId(shipmentScheduleEffectiveBL.getBPartnerContactId(record))

				.billBPartnerId(BPartnerId.ofRepoIdOrNull(record.getBill_BPartner_ID()))
				.billLocationId(BPartnerLocationId.ofRepoIdOrNull(record.getBill_BPartner_ID(), record.getBill_Location_ID()))
				.billContactId(BPartnerContactId.ofRepoIdOrNull(record.getBill_BPartner_ID(), record.getBill_User_ID()))

				.orderAndLineId(orderAndLineId)
				.productId(ProductId.ofRepoId(record.getM_Product_ID()))
				.warehouseId(shipmentScheduleBL.getWarehouseId(record))
				.attributeSetInstanceId(AttributeSetInstanceId.ofRepoIdOrNone(record.getM_AttributeSetInstance_ID()))
				.shipperId(ShipperId.ofRepoIdOrNull(record.getM_Shipper_ID()))
				.quantityToDeliver(shipmentScheduleBL.getQtyToDeliver(record))
				.orderedQuantity(shipmentScheduleBL.getQtyOrdered(record))
				.numberOfItemsForSameShipment(record.getNrOfOLCandsWithSamePOReference())
				.deliveredQuantity(shipmentScheduleBL.getQtyDelivered(record))
				.exportStatus(APIExportStatus.ofCode(record.getExportStatus()))
				.dateOrdered(TimeUtil.asLocalDateTime(record.getDateOrdered()))
				.deliveryDateEffective(TimeUtil.asLocalDate(record.getDeliveryDate_Effective()))
				.isProcessed(record.isProcessed())
				.isClosed(record.isClosed())
				.isActive(record.isActive())
				.carrierAdvisingStatus(CarrierAdviseStatus.ofCode(record.getCarrier_Advising_Status()))
				.carrierProductId(CarrierProductId.ofRepoIdOrNull(record.getCarrier_Product_ID()))
				.carrierGoodsTypeId(CarrierGoodsTypeId.ofRepoIdOrNull(record.getCarrier_Goods_Type_ID()))
				.priorityRule(PriorityRule.ofNullableCode(record.getPriorityRule()))
				.externalSystemId(ExternalSystemId.ofRepoIdOrNull(record.getExternalSystem_ID()));

		final ShipmentSchedule shipmentSchedule = shipmentScheduleBuilder.build();
		shipmentSchedule.setPersistedMutableFields(shipmentSchedule.toPersistedMutableFields());
		return shipmentSchedule;
	}

	public ShipmentSchedule getById(@NonNull final ShipmentScheduleId id)
	{
		return ofRecord(load(id, I_M_ShipmentSchedule.class));
	}

	public void exportStatusMassUpdate(
			@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds,
			@NonNull final APIExportStatus exportStatus)
	{
		if (shipmentScheduleIds.isEmpty())
		{
			return;
		}
		final ICompositeQueryUpdater<I_M_ShipmentSchedule> updater = queryBL.createCompositeQueryUpdater(I_M_ShipmentSchedule.class)
				.addSetColumnValue(COLUMNNAME_ExportStatus, exportStatus.getCode());

		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleIds)
				.create()
				.updateDirectly(updater);

		cacheInvalidationService.invalidate(
				CacheInvalidateMultiRequest.fromTableNameAndRepoIdAwares(I_M_ShipmentSchedule.Table_Name, shipmentScheduleIds),
				ModelCacheInvalidationTiming.AFTER_CHANGE);
	}

	public void saveAll(@NonNull final ImmutableCollection<ShipmentSchedule> shipmentSchedules)
	{
		for (final ShipmentSchedule shipmentSchedule : shipmentSchedules)
		{
			save(shipmentSchedule);
		}
	}

	/**
	 * Persists the mutable fields that were changed since the given instance was loaded (or last saved).
	 * Unchanged fields are not written, so a concurrent update of them (e.g. the export API setting the ExportStatus
	 * while the async carrier advise holds an instance it loaded before) is not overwritten with a stale value.
	 */
	public void save(@NonNull final ShipmentSchedule shipmentSchedule)
	{
		final I_M_ShipmentSchedule record = load(shipmentSchedule.getId(), I_M_ShipmentSchedule.class);

		// right now these are the only mutable properties
		final ShipmentSchedule.PersistedMutableFields persisted = shipmentSchedule.getPersistedMutableFields();
		final ShipmentSchedule.PersistedMutableFields current = shipmentSchedule.toPersistedMutableFields();
		if (isChanged(persisted, current, ShipmentSchedule.PersistedMutableFields::getExportStatus))
		{
			record.setExportStatus(current.getExportStatus().getCode());
		}
		if (isChanged(persisted, current, ShipmentSchedule.PersistedMutableFields::getCarrierAdvisingStatus))
		{
			record.setCarrier_Advising_Status(current.getCarrierAdvisingStatus().getCode());
		}
		if (isChanged(persisted, current, ShipmentSchedule.PersistedMutableFields::getCarrierGoodsTypeId))
		{
			record.setCarrier_Goods_Type_ID(CarrierGoodsTypeId.toRepoId(current.getCarrierGoodsTypeId()));
		}
		if (isChanged(persisted, current, ShipmentSchedule.PersistedMutableFields::getCarrierProductId))
		{
			record.setCarrier_Product_ID(CarrierProductId.toRepoId(current.getCarrierProductId()));
		}
		if (isChanged(persisted, current, ShipmentSchedule.PersistedMutableFields::getCarrierAdviseErrorMessage))
		{
			record.setCarrierAdviceErrorMsg(current.getCarrierAdviseErrorMessage());
		}
		saveRecord(record);

		shipmentSchedule.setPersistedMutableFields(current);
	}

	private static boolean isChanged(
			@Nullable final ShipmentSchedule.PersistedMutableFields persisted,
			@NonNull final ShipmentSchedule.PersistedMutableFields current,
			@NonNull final Function<ShipmentSchedule.PersistedMutableFields, Object> field)
	{
		return persisted == null || !Objects.equals(field.apply(persisted), field.apply(current));
	}

	public ImmutableMap<ShipmentScheduleId, ShipmentSchedule> getByIds(@NonNull final ImmutableSet<ShipmentScheduleId> shipmentScheduleIds)
	{
		final List<I_M_ShipmentSchedule> records = loadByRepoIdAwares(shipmentScheduleIds, I_M_ShipmentSchedule.class);
		final ImmutableMap.Builder<ShipmentScheduleId, ShipmentSchedule> result = ImmutableMap.builder();
		for (final I_M_ShipmentSchedule record : records)
		{
			result.put(ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID()), ofRecord(record));
		}
		return result.build();
	}

	public Stream<ShipmentSchedule> streamFromSegment(@NonNull final IShipmentScheduleSegment shipmentScheduleSegment)
	{
		final IQueryBuilder<I_M_ShipmentSchedule> shipmentScheduleIQueryBuilder = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter();

		if (!Check.isEmpty(shipmentScheduleSegment.getBpartnerIds()) && !shipmentScheduleSegment.isAnyBPartner())
		{
			final ICompositeQueryFilter<I_M_ShipmentSchedule> bPartnerFilter = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID, null)
					.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_ID, shipmentScheduleSegment.getBpartnerIds());

			final ICompositeQueryFilter<I_M_ShipmentSchedule> bPartnerOverrideFilter = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.addNotNull(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID)
					.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID, shipmentScheduleSegment.getBpartnerIds());

			final ICompositeQueryFilter<I_M_ShipmentSchedule> orJoinedBPartnerFilters = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.setJoinOr()
					.addFilter(bPartnerFilter)
					.addFilter(bPartnerOverrideFilter);

			shipmentScheduleIQueryBuilder.filter(orJoinedBPartnerFilters);
		}

		if (!Check.isEmpty(shipmentScheduleSegment.getBillBPartnerIds()) && !shipmentScheduleSegment.isAnyBillBPartner())
		{
			shipmentScheduleIQueryBuilder.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_Bill_BPartner_ID, shipmentScheduleSegment.getBillBPartnerIds());
		}

		if (!Check.isEmpty(shipmentScheduleSegment.getLocatorIds()) && !shipmentScheduleSegment.isAnyLocator())
		{
			final Set<WarehouseId> warehouseIds = queryBL.createQueryBuilder(I_M_Locator.class)
					.addInArrayFilter(I_M_Locator.COLUMNNAME_M_Locator_ID, shipmentScheduleSegment.getLocatorIds())
					.create()
					.stream()
					.map(I_M_Locator::getM_Warehouse_ID)
					.map(WarehouseId::ofRepoId)
					.collect(ImmutableSet.toImmutableSet());

			final ICompositeQueryFilter<I_M_ShipmentSchedule> warehouseFilter = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID, null)
					.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_ID, warehouseIds);

			final ICompositeQueryFilter<I_M_ShipmentSchedule> warehouseOverrideFilter = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.addNotNull(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID)
					.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID, warehouseIds);

			final ICompositeQueryFilter<I_M_ShipmentSchedule> orJoinedWarehouseFilters = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.setJoinOr()
					.addFilter(warehouseFilter)
					.addFilter(warehouseOverrideFilter);

			shipmentScheduleIQueryBuilder.filter(orJoinedWarehouseFilters);
		}

		if (!Check.isEmpty(shipmentScheduleSegment.getProductIds()) && !shipmentScheduleSegment.isAnyProduct())
		{
			shipmentScheduleIQueryBuilder.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID, shipmentScheduleSegment.getProductIds());
		}

		Stream<ShipmentSchedule> shipmentScheduleStream = shipmentScheduleIQueryBuilder.create()
				.stream()
				.map(this::ofRecord);

		if (!Check.isEmpty(shipmentScheduleSegment.getAttributes()))
		{
			final ImmutableSet<AttributeSetInstanceId> targetAsiIds = shipmentScheduleSegment.getAttributes()
					.stream()
					.map(ShipmentScheduleAttributeSegment::getAttributeSetInstanceId)
					.filter(asiId -> !asiId.equals(AttributeSetInstanceId.NONE))
					.collect(ImmutableSet.toImmutableSet());

			shipmentScheduleStream = shipmentScheduleStream.filter(shipmentSchedule -> shipmentSchedule.hasAttributes(targetAsiIds, asiBL));
		}

		return shipmentScheduleStream;
	}

	/**
	 * Resolves the shipment schedules for ALL the given packages in a fixed number of queries (package-lines, then
	 * their picked-line→schedule links, then the schedules), instead of one multi-hop query per package. Returns a
	 * package → its (distinct) schedules map; a package with no shipped line is simply absent.
	 * <p>
	 * The package's shipment schedules are those of the lines it actually holds:
	 * M_PackageLine → M_InOutLine → M_ShipmentSchedule_QtyPicked → M_ShipmentSchedule. The pick row is the
	 * authoritative shipped-line → schedule link (source-agnostic, unlike navigating via C_OrderLine, which only
	 * works for order-line-based schedules). M_PackageLine is written per shipped line by
	 * HUPackageBL.createPackageLines, so a multi-line package (e.g. a mixed LU) yields exactly its lines.
	 */
	public ImmutableListMultimap<PackageId, ShipmentSchedule> loadByPackageIds(@NonNull final Set<PackageId> packageIds)
	{
		if (packageIds.isEmpty())
		{
			return ImmutableListMultimap.of();
		}

		final List<I_M_PackageLine> packageLines = queryBL.createQueryBuilder(I_M_PackageLine.class)
				.addInArrayFilter(I_M_PackageLine.COLUMNNAME_M_Package_ID, packageIds)
				.create()
				.list();
		if (packageLines.isEmpty())
		{
			return ImmutableListMultimap.of();
		}

		final ImmutableSet<Integer> inOutLineIds = packageLines.stream()
				.map(I_M_PackageLine::getM_InOutLine_ID)
				.collect(ImmutableSet.toImmutableSet());

		// M_ShipmentSchedule_ID is nullable on M_ShipmentSchedule_QtyPicked → resolve the id once, skip unset
		final ImmutableListMultimap.Builder<Integer, ShipmentScheduleId> scheduleIdsByInOutLineIdBuilder = ImmutableListMultimap.builder();
		queryBL
				.createQueryBuilder(I_M_ShipmentSchedule_QtyPicked.class)
				.addInArrayFilter(I_M_ShipmentSchedule_QtyPicked.COLUMNNAME_M_InOutLine_ID, inOutLineIds)
				.create()
				.stream()
				.forEach(qtyPickedRecord -> {
					final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoIdOrNull(qtyPickedRecord.getM_ShipmentSchedule_ID());
					if (shipmentScheduleId == null)
					{
						return;
					}
					scheduleIdsByInOutLineIdBuilder.put(qtyPickedRecord.getM_InOutLine_ID(), shipmentScheduleId);
				});
		final ImmutableListMultimap<Integer, ShipmentScheduleId> scheduleIdsByInOutLineId = scheduleIdsByInOutLineIdBuilder.build();
		if (scheduleIdsByInOutLineId.isEmpty())
		{
			return ImmutableListMultimap.of();
		}

		final ImmutableMap<ShipmentScheduleId, ShipmentSchedule> schedulesById =
				getByIds(ImmutableSet.copyOf(scheduleIdsByInOutLineId.values()));

		final ImmutableListMultimap.Builder<PackageId, ShipmentSchedule> result = ImmutableListMultimap.builder();
		final Set<PackageScheduleKey> seenPackageSchedule = new HashSet<>();
		for (final I_M_PackageLine packageLine : packageLines)
		{
			final PackageId packageId = PackageId.ofRepoId(packageLine.getM_Package_ID());
			for (final ShipmentScheduleId scheduleId : scheduleIdsByInOutLineId.get(packageLine.getM_InOutLine_ID()))
			{
				final ShipmentSchedule schedule = schedulesById.get(scheduleId);
				// dedup per package: two lines of one package can hit the same schedule
				if (schedule != null && seenPackageSchedule.add(new PackageScheduleKey(packageId, scheduleId)))
				{
					result.put(packageId, schedule);
				}
			}
		}
		return result.build();
	}

	public ImmutableSet<ShipmentScheduleId> getIdsByQuery(@NonNull final ShipmentScheduleQuery query)
	{
		return toSqlQuery(query).create().idsAsSet(ShipmentScheduleId::ofRepoId);
	}

	/** @return {@code true} if the order has a shipment schedule that was ever put into a Connect-Transport file ({@code IsCT_Relevant}) */
	public boolean existsCTRelevantByOrderId(@NonNull final OrderId orderId)
	{
		return existsByQuery(ShipmentScheduleQuery.builder()
				.queryFilter(queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
						.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
						.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsCT_Relevant, true))
				.build());
	}

	/**
	 * @return {@code true} if at least one shipment schedule matches the given query. Uses {@link IQuery#anyMatch()},
	 * which does not fail when multiple records match, so it is safe to use as a plain existence probe.
	 */
	public boolean existsByQuery(@NonNull final ShipmentScheduleQuery query)
	{
		return toSqlQuery(query).create().anyMatch();
	}

	/** Dedup key for {@link #loadByPackageIds} — a (package, schedule) pair with value equality (avoids a string key). */
	@Value
	private static class PackageScheduleKey
	{
		@NonNull PackageId packageId;
		@NonNull ShipmentScheduleId shipmentScheduleId;
	}
}
