package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Iterables;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.tourplanning.model.TourId;
import de.metas.util.Services;
import de.metas.util.lang.RepoIdAware;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reads the master data Connect-Transport needs (records of core tables, with their Connect-Transport columns) with one query per table
 * instead of one per row.
 * <p>
 * Repository Tables: M_ShipmentSchedule, C_Order, C_OrderLine, C_BPartner, C_BPartner_Location, C_Location, C_Country, M_Product,
 * M_Product_Category, M_Warehouse, M_Shipper (read by id), CT_DepotTimeWindow (read)
 * Repository Cluster: CTMasterDataRepository
 */
@Repository
public class CTMasterDataRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/**
	 * Most ids in one {@code IN (?, …)} list: the PostgreSQL JDBC driver allows at most 32767 bind parameters per statement. Same value as
	 * {@code TableModelLoader.MAX_IDS_PER_QUERY}, by which {@link InterfaceWrapperHelper#loadByIds} chunks.
	 */
	public static final int MAX_IDS_PER_QUERY = 30000;

	/**
	 * @param ids record ids; {@code null}s are skipped
	 * @return the records, in the current (thread-inherited) transaction; an id without record is missing
	 */
	@NonNull
	public <ID extends RepoIdAware, T> CTRecordsById<ID, T> getByIds(@NonNull final Collection<ID> ids, @NonNull final Class<T> modelClass)
	{
		final ImmutableSet<Integer> repoIds = ids.stream()
				.filter(Objects::nonNull)
				.map(RepoIdAware::getRepoId)
				.collect(ImmutableSet.toImmutableSet());
		if (repoIds.isEmpty())
		{
			return new CTRecordsById<>(ImmutableMap.of(), modelClass);
		}
		return new CTRecordsById<>(Maps.uniqueIndex(InterfaceWrapperHelper.loadByIds(repoIds, modelClass), InterfaceWrapperHelper::getId), modelClass);
	}

	/** @return the active depot time windows of the given warehouses for the given tour, by warehouse (unique per warehouse and tour) */
	@NonNull
	public ImmutableMap<WarehouseId, I_CT_DepotTimeWindow> getDepotTimeWindows(@NonNull final Collection<WarehouseId> warehouseIds, @NonNull final TourId tourId)
	{
		final Map<WarehouseId, I_CT_DepotTimeWindow> result = new LinkedHashMap<>();
		for (final List<WarehouseId> warehouseIdsChunk : Iterables.partition(warehouseIds, MAX_IDS_PER_QUERY))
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
