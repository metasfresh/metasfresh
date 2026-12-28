package de.metas.handlingunits.picking.job.service.external.shipmentschedule;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import de.metas.bpartner.ShipmentAllocationBestBeforePolicy;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.shipmentschedule.api.AddQtyPickedRequest;
import de.metas.handlingunits.shipmentschedule.api.IHUShipmentScheduleBL;
import de.metas.inout.ShipmentScheduleId;
import com.google.common.collect.ImmutableSet;
import de.metas.inoutcandidate.CarrierServiceId;
import de.metas.inoutcandidate.ShipmentSchedule;
import de.metas.inoutcandidate.ShipmentScheduleCarrierServiceRepository;
import de.metas.inoutcandidate.ShipmentScheduleQuery;
import de.metas.inoutcandidate.ShipmentScheduleRepository;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.ShipmentScheduleLoadingCache;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderLineId;
import de.metas.organization.ClientAndOrgId;
import de.metas.picking.api.IPackagingDAO;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.PackageableQuery;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class PickingJobShipmentScheduleService
{
	@NonNull private final IHUShipmentScheduleBL huShipmentScheduleBL = Services.get(IHUShipmentScheduleBL.class);
	@NonNull private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final IPackagingDAO packagingDAO = Services.get(IPackagingDAO.class);
	@NonNull private final ShipmentScheduleRepository shipmentScheduleRepository;
	@NonNull private final ShipmentScheduleCarrierServiceRepository carrierServiceRepository;

	@VisibleForTesting
	public static PickingJobShipmentScheduleService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				PickingJobShipmentScheduleService.class,
				() -> new PickingJobShipmentScheduleService(
						ShipmentScheduleRepository.newInstanceForUnitTesting(),
						ShipmentScheduleCarrierServiceRepository.newInstanceForUnitTesting())
		);
	}

	public ImmutableSet<CarrierServiceId> getCarrierServiceIds(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		return carrierServiceRepository.getAssignedServiceIdsByShipmentScheduleId(shipmentScheduleId);
	}

	public ShipmentScheduleInfoLoadingCache newLoadingCache()
	{
		return new ShipmentScheduleInfoLoadingCache(this);
	}

	public ShipmentScheduleInfo getById(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		final I_M_ShipmentSchedule shipmentSchedule = huShipmentScheduleBL.getById(shipmentScheduleId);

		return fromRecord(shipmentSchedule);
	}

	public Map<ShipmentScheduleId, ShipmentScheduleInfo> getByIds(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		final Map<ShipmentScheduleId, de.metas.handlingunits.model.I_M_ShipmentSchedule> map = huShipmentScheduleBL.getByIds(shipmentScheduleIds);
		final HashMap<ShipmentScheduleId, ShipmentScheduleInfo> result = new HashMap<>(map.size());
		map.forEach((shipmentScheduleId, shipmentSchedule) -> result.put(shipmentScheduleId, fromRecord(shipmentSchedule)));
		return result;
	}

	public Map<ShipmentScheduleId, de.metas.handlingunits.model.I_M_ShipmentSchedule> getByIdsAsRecordMap(@NonNull final Set<ShipmentScheduleId> ids)
	{
		return huShipmentScheduleBL.getByIds(ids);
	}

	public I_M_ShipmentSchedule getByIdAsRecord(@NonNull final ShipmentScheduleId id)
	{
		return huShipmentScheduleBL.getById(id);
	}

	public Quantity getQtyToDeliver(@NonNull final I_M_ShipmentSchedule schedule)
	{
		return huShipmentScheduleBL.getQtyToDeliver(schedule);
	}

	public Quantity getQtyScheduledForPicking(@NonNull final I_M_ShipmentSchedule shipmentScheduleRecord)
	{
		return huShipmentScheduleBL.getQtyScheduledForPicking(shipmentScheduleRecord);
	}

	public ImmutableList<ShipmentSchedule> getBy(@NonNull final ShipmentScheduleQuery query)
	{
		return shipmentScheduleRepository.getBy(query);
	}

	private ShipmentScheduleInfo fromRecord(final I_M_ShipmentSchedule shipmentSchedule)
	{
		return ShipmentScheduleInfo.builder()
				.clientAndOrgId(ClientAndOrgId.ofClientAndOrg(shipmentSchedule.getAD_Client_ID(), shipmentSchedule.getAD_Org_ID()))
				.warehouseId(shipmentScheduleBL.getWarehouseId(shipmentSchedule))
				.bpartnerId(shipmentScheduleBL.getBPartnerId(shipmentSchedule))
				.salesOrderLineId(Optional.ofNullable(OrderLineId.ofRepoIdOrNull(shipmentSchedule.getC_OrderLine_ID())))
				.productId(ProductId.ofRepoId(shipmentSchedule.getM_Product_ID()))
				.asiId(AttributeSetInstanceId.ofRepoIdOrNone(shipmentSchedule.getM_AttributeSetInstance_ID()))
				.bestBeforePolicy(ShipmentAllocationBestBeforePolicy.optionalOfNullableCode(shipmentSchedule.getShipmentAllocation_BestBefore_Policy()))
				.record(shipmentSchedule)
				.build();
	}

	public void addQtyPickedAndUpdateHU(@NonNull final AddQtyPickedRequest request)
	{
		huShipmentScheduleBL.addQtyPickedAndUpdateHU(request);
	}

	/**
	 * Consolidate an aggregate-HU snapshot-replay pick into the single existing un-shipped QtyPicked row
	 * for the same VHU, rather than creating a duplicate. Self-gated: returns {@code false} (no merge) for
	 * genuine job-schedule-bound picks, catch-weight, negative, anonymous-on-the-fly or non-virtual picks.
	 *
	 * @return {@code true} if the qty was merged into an existing row (caller must NOT also add a new row).
	 */
	public boolean tryMergeQtyPickedIntoExistingForVHU(@NonNull final AddQtyPickedRequest request)
	{
		return huShipmentScheduleBL.tryMergeQtyPickedIntoExistingForVHU(request);
	}

	public void deleteByTopLevelHUsAndShipmentScheduleId(@NonNull final Collection<I_M_HU> topLevelHUs, @NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		huShipmentScheduleBL.deleteByTopLevelHUsAndShipmentScheduleId(topLevelHUs, shipmentScheduleId);
	}

	/**
	 * @see IHUShipmentScheduleBL#reduceQtyPickedForPickToTU(ShipmentScheduleId, HuId, Quantity)
	 */
	public void reduceQtyPickedForPickToTU(
			@NonNull final ShipmentScheduleId shipmentScheduleId,
			@NonNull final HuId pickToTuId,
			@NonNull final Quantity qtyToReduce)
	{
		huShipmentScheduleBL.reduceQtyPickedForPickToTU(shipmentScheduleId, pickToTuId, qtyToReduce);
	}

	public void deleteByVHUsAndShipmentScheduleId(@NonNull final Collection<HuId> vhuIds, @NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		huShipmentScheduleBL.deleteByVHUsAndShipmentScheduleId(vhuIds, shipmentScheduleId);
	}

	public Stream<Packageable> stream(@NonNull final PackageableQuery query)
	{
		return packagingDAO.stream(query);
	}

	/** @see IPackagingDAO#assertReleasedForPicking(Set) */
	public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		packagingDAO.assertReleasedForPicking(shipmentScheduleIds);
	}

	public Quantity getQtyRemainingToScheduleForPicking(@NonNull final I_M_ShipmentSchedule shipmentScheduleRecord)
	{
		return huShipmentScheduleBL.getQtyRemainingToScheduleForPicking(shipmentScheduleRecord);
	}

	public void flagForRecompute(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		huShipmentScheduleBL.flagForRecompute(shipmentScheduleIds);
	}

	public void flagForRecompute(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds, @Nullable final String dataTrxName)
	{
		huShipmentScheduleBL.flagForRecompute(shipmentScheduleIds, dataTrxName);
	}

	public ShipmentScheduleLoadingCache<de.metas.handlingunits.model.I_M_ShipmentSchedule> newHuShipmentLoadingCache()
	{
		return huShipmentScheduleBL.newLoadingCache();
	}

}
