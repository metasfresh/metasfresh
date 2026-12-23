package de.metas.connecttransport.send;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Iterables;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.tourplanning.model.TourId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.persistence.TableModelLoader;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the depot time windows.
 * <p>
 * Repository Tables: CT_DepotTimeWindow
 * Repository Cluster: CTDepotTimeWindowRepository
 */
@Repository
public class CTDepotTimeWindowRepository
{
	@VisibleForTesting
	public static CTDepotTimeWindowRepository newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(CTDepotTimeWindowRepository.class, CTDepotTimeWindowRepository::new);
	}

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** @return the active depot time windows of the given warehouses for the given tour, by warehouse (unique per warehouse and tour) */
	@NonNull
	public ImmutableMap<WarehouseId, I_CT_DepotTimeWindow> getByWarehousesAndTour(@NonNull final Collection<WarehouseId> warehouseIds, @NonNull final TourId tourId)
	{
		final Map<WarehouseId, I_CT_DepotTimeWindow> result = new LinkedHashMap<>();
		for (final List<WarehouseId> warehouseIdsChunk : Iterables.partition(warehouseIds, TableModelLoader.MAX_IDS_PER_QUERY))
		{
			queryBL.createQueryBuilder(I_CT_DepotTimeWindow.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Warehouse_ID, warehouseIdsChunk)
					.addEqualsFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Tour_ID, tourId)
					.create()
					.stream(I_CT_DepotTimeWindow.class)
					// unique per warehouse and tour (index CT_DepotTimeWindow_Warehouse_Tour)
					.forEach(window -> result.putIfAbsent(WarehouseId.ofRepoId(window.getM_Warehouse_ID()), window));
		}
		return ImmutableMap.copyOf(result);
	}
}
