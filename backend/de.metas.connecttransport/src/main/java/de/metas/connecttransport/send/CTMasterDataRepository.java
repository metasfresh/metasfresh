package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import java.util.Optional;
import java.util.function.Function;
import com.google.common.collect.Iterables;
import com.google.common.collect.Maps;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.calendar.CalendarId;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.location.CountryId;
import de.metas.location.ILocationDAO;
import de.metas.location.LocationId;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.product.IProductDAO;
import de.metas.product.ProductCategoryId;
import de.metas.product.ProductId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.TourId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.lang.RepoIdAware;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import java.util.ArrayList;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.persistence.TableModelLoader;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_NonBusinessDay;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reads the master data Connect-Transport needs (records of core tables, with their Connect-Transport columns) with one query per table
 * instead of one per row. Shipment schedules, orders, order lines, partners, partner locations, locations and products are read through
 * their owners' DAOs; warehouses, product categories, countries and shippers are read here, because their owners read out of transaction,
 * from a cache or only active records.
 * <p>
 * Repository Tables: M_Warehouse, M_Product_Category, C_Country, M_Shipper (read), AD_User (read: ship-to contacts), C_NonBusinessDay (read), CT_DepotTimeWindow (read),
 * M_Tour, M_TourVersion, M_TourVersionLine (read: the tour master of the delivery addresses)
 * Repository Cluster: CTMasterDataRepository, WarehouseRepository, WarehouseDAO, HUWarehouseDAO, ProductDAO, ShipperRepository, CiiMappingRepository, CTInvoiceEmailRepository
 */
@Repository
public class CTMasterDataRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	private final ILocationDAO locationDAO = Services.get(ILocationDAO.class);
	private final IProductDAO productDAO = Services.get(IProductDAO.class);

	/** Most ids in one {@code IN (?, …)} list (bind parameter limit of the JDBC driver); the chunk size of {@link InterfaceWrapperHelper#loadByIds}. */
	public static final int MAX_IDS_PER_QUERY = TableModelLoader.MAX_IDS_PER_QUERY;

	@NonNull
	public CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> getShipmentSchedulesByIds(@NonNull final Collection<ShipmentScheduleId> ids)
	{
		return index(ids.isEmpty() ? ImmutableList.of() : shipmentScheduleBL.getByIds(ImmutableSet.copyOf(ids)).values(), I_M_ShipmentSchedule.class);
	}

	@NonNull
	public CTRecordsById<OrderId, I_C_Order> getOrdersByIds(@NonNull final Collection<OrderId> ids)
	{
		return index(ids.isEmpty() ? ImmutableList.of() : orderDAO.getByIds(ids), I_C_Order.class);
	}

	@NonNull
	public CTRecordsById<OrderLineId, I_C_OrderLine> getOrderLinesByIds(@NonNull final Collection<OrderLineId> ids)
	{
		return index(inChunks(ids, chunk -> orderDAO.retrieveOrderLinesByIds(ImmutableSet.copyOf(chunk))), I_C_OrderLine.class);
	}

	@NonNull
	public CTRecordsById<BPartnerId, I_C_BPartner> getBPartnersByIds(@NonNull final Collection<BPartnerId> ids)
	{
		return index(inChunks(ids, chunk -> bpartnerDAO.retrieveByIds(ImmutableSet.copyOf(chunk))), I_C_BPartner.class);
	}

	@NonNull
	public CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> getBPartnerLocationsByIds(@NonNull final Collection<BPartnerLocationId> ids)
	{
		return index(bpartnerDAO.retrieveBPartnerLocationsByIds(ImmutableSet.copyOf(ids)), I_C_BPartner_Location.class);
	}

	@NonNull
	public CTRecordsById<LocationId, I_C_Location> getLocationsByIds(@NonNull final Collection<LocationId> ids)
	{
		return index(ids.isEmpty() ? ImmutableList.of() : locationDAO.getByIds(ImmutableSet.copyOf(ids)), I_C_Location.class);
	}

	@NonNull
	public CTRecordsById<ProductId, I_M_Product> getProductsByIds(@NonNull final Collection<ProductId> ids)
	{
		return index(ids.isEmpty() ? ImmutableList.of() : productDAO.getByIdsInTrxIncludingInactive(ImmutableSet.copyOf(ids)), I_M_Product.class);
	}

	/** In the current transaction, including inactive ones (unlike {@code IWarehouseDAO#getByIds}, which reads out of transaction). */
	@NonNull
	public CTRecordsById<WarehouseId, I_M_Warehouse> getWarehousesByIds(@NonNull final Collection<WarehouseId> ids)
	{
		return loadByIds(ids, I_M_Warehouse.class);
	}

	/** In the current transaction (unlike {@code IProductDAO#getProductCategoryById}, which reads out of transaction). */
	@NonNull
	public CTRecordsById<ProductCategoryId, I_M_Product_Category> getProductCategoriesByIds(@NonNull final Collection<ProductCategoryId> ids)
	{
		return loadByIds(ids, I_M_Product_Category.class);
	}

	/** In the current transaction, including inactive ones (unlike the cached {@code ICountryDAO#getById}). */
	@NonNull
	public CTRecordsById<CountryId, I_C_Country> getCountriesByIds(@NonNull final Collection<CountryId> ids)
	{
		return loadByIds(ids, I_C_Country.class);
	}

	/**
	 * The e-mail of each location's ship-to contact: an active contact ({@code AD_User}) of the location ({@code C_BPartner_Location_ID}) with
	 * {@code IsShipToContact_Default = Y} and a non-blank e-mail; the one with the lowest {@code AD_User_ID} if there are several.
	 * <p>
	 * Deliberately narrower than the core lookup ({@code IBPartnerBL#retrieveContactOrNull} with {@code SHIP_TO_DEFAULT}), which falls back to
	 * the partner's default ship-to contact of another location or of no location: the e-mail goes to Connect-Transport as the contact of
	 * this one delivery stop, and a contact of another location (e.g. the head office for a branch) would receive the delivery notices of a
	 * stop it has nothing to do with. Without a contact at the location, the stop is sent without e-mail.
	 *
	 * @return the e-mail by location; a location without such a contact is missing
	 */
	@NonNull
	public ImmutableMap<BPartnerLocationId, String> getShipToContactEmails(@NonNull final Collection<BPartnerLocationId> locationIds)
	{
		final Map<Integer, BPartnerLocationId> locationIdsByRepoId = new LinkedHashMap<>();
		locationIds.forEach(locationId -> locationIdsByRepoId.put(locationId.getRepoId(), locationId));

		final Map<BPartnerLocationId, String> result = new LinkedHashMap<>();
		for (final List<Integer> chunk : Iterables.partition(locationIdsByRepoId.keySet(), MAX_IDS_PER_QUERY))
		{
			queryBL.createQueryBuilder(I_AD_User.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_AD_User.COLUMNNAME_C_BPartner_Location_ID, chunk)
					.addEqualsFilter(I_AD_User.COLUMNNAME_IsShipToContact_Default, true)
					.addNotNull(I_AD_User.COLUMNNAME_EMail)
					.orderBy(I_AD_User.COLUMNNAME_AD_User_ID)
					.create()
					.stream(I_AD_User.class)
					.filter(contact -> !Check.isBlank(contact.getEMail()))
					.forEach(contact -> result.putIfAbsent(locationIdsByRepoId.get(contact.getC_BPartner_Location_ID()), contact.getEMail().trim()));
		}
		return ImmutableMap.copyOf(result);
	}

	/** In the current transaction, including inactive ones (unlike {@code IShipperDAO#getByIds}, which reads only active ones). */
	@NonNull
	public CTRecordsById<ShipperId, I_M_Shipper> getShippersByIds(@NonNull final Collection<ShipperId> ids)
	{
		return loadByIds(ids, I_M_Shipper.class);
	}

	private static <ID extends RepoIdAware, T> CTRecordsById<ID, T> loadByIds(@NonNull final Collection<ID> ids, @NonNull final Class<T> modelClass)
	{
		final ImmutableSet<Integer> repoIds = ids.stream()
				.filter(Objects::nonNull)
				.map(RepoIdAware::getRepoId)
				.collect(ImmutableSet.toImmutableSet());
		return index(repoIds.isEmpty() ? ImmutableList.of() : InterfaceWrapperHelper.loadByIds(repoIds, modelClass), modelClass);
	}

	/** For owner queries with an {@code IN} list: at most {@link #MAX_IDS_PER_QUERY} ids per query. */
	private static <ID extends RepoIdAware, T> List<T> inChunks(@NonNull final Collection<ID> ids, @NonNull final Function<List<ID>, List<T>> query)
	{
		final ImmutableList.Builder<T> result = ImmutableList.builder();
		for (final List<ID> chunk : Iterables.partition(ImmutableSet.copyOf(ids), MAX_IDS_PER_QUERY))
		{
			result.addAll(query.apply(chunk));
		}
		return result.build();
	}

	private static <ID extends RepoIdAware, T> CTRecordsById<ID, T> index(@NonNull final Collection<? extends T> records, @NonNull final Class<T> modelClass)
	{
		final ImmutableMap<Integer, T> recordsById = Maps.uniqueIndex(ImmutableList.<T>copyOf(records), InterfaceWrapperHelper::getId);
		return new CTRecordsById<>(recordsById, modelClass);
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

	/** @return the first active Connect-Transport shipper ({@link CTShipperGateway}, lowest {@code M_Shipper_ID}), if any */
	@NonNull
	public Optional<I_M_Shipper> getFirstCTShipper()
	{
		return Optional.ofNullable(queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_ShipperGateway, CTShipperGateway.ID.toJson())
				.orderBy(I_M_Shipper.COLUMNNAME_M_Shipper_ID)
				.create()
				.first(I_M_Shipper.class));
	}

	/** Reads committed data (out of transaction). */
	@NonNull
	public I_M_Shipper getShipperOutOfTrx(@NonNull final ShipperId shipperId)
	{
		return InterfaceWrapperHelper.loadOutOfTrx(shipperId, I_M_Shipper.class);
	}

	/** Reads committed data (out of transaction). @return the calendars that have an active non-business day */
	@NonNull
	public ImmutableSet<CalendarId> getCalendarIdsWithNonBusinessDays()
	{
		return queryBL.createQueryBuilderOutOfTrx(I_C_NonBusinessDay.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.listDistinct(I_C_NonBusinessDay.COLUMNNAME_C_Calendar_ID, Integer.class)
				.stream()
				.map(CalendarId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	/** @return the active tour version lines ({@code M_TourVersionLine}) of the given delivery addresses */
	@NonNull
	public List<I_M_TourVersionLine> getActiveTourVersionLinesByLocationRepoIds(@NonNull final Collection<Integer> locationRepoIds)
	{
		return listActiveIn(I_M_TourVersionLine.class, I_M_TourVersionLine.COLUMNNAME_C_BPartner_Location_ID, locationRepoIds);
	}

	@NonNull
	public List<I_M_TourVersion> getActiveTourVersionsByIds(@NonNull final Collection<Integer> tourVersionRepoIds)
	{
		return listActiveIn(I_M_TourVersion.class, I_M_TourVersion.COLUMNNAME_M_TourVersion_ID, tourVersionRepoIds);
	}

	/** @return all active versions of the given tours */
	@NonNull
	public List<I_M_TourVersion> getActiveTourVersionsByTourIds(@NonNull final Collection<TourId> tourIds)
	{
		return listActiveIn(I_M_TourVersion.class, I_M_TourVersion.COLUMNNAME_M_Tour_ID,
				tourIds.stream().map(TourId::getRepoId).collect(ImmutableSet.toImmutableSet()));
	}

	@NonNull
	public List<I_M_Tour> getActiveToursByIds(@NonNull final Collection<TourId> tourIds)
	{
		return listActiveIn(I_M_Tour.class, I_M_Tour.COLUMNNAME_M_Tour_ID,
				tourIds.stream().map(TourId::getRepoId).collect(ImmutableSet.toImmutableSet()));
	}

	private <T> List<T> listActiveIn(final Class<T> modelClass, final String columnName, final Collection<Integer> repoIds)
	{
		final List<T> result = new ArrayList<>();
		for (final List<Integer> chunk : Iterables.partition(ImmutableSet.copyOf(repoIds), MAX_IDS_PER_QUERY))
		{
			result.addAll(queryBL.createQueryBuilder(modelClass)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(columnName, chunk)
					.create()
					.list(modelClass));
		}
		return result;
	}
}
