package de.metas.connecttransport.send;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Maps;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.calendar.CalendarId;
import de.metas.calendar.ICalendarDAO;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.location.CountryId;
import de.metas.location.ICountryDAO;
import de.metas.location.ILocationDAO;
import de.metas.location.LocationId;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.product.IProductDAO;
import de.metas.product.ProductCategoryId;
import de.metas.product.ProductId;
import de.metas.shipping.IShipperDAO;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import de.metas.tourplanning.api.ITourDAO;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourVersionId;
import de.metas.util.Services;
import de.metas.util.lang.RepoIdAware;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.persistence.TableModelLoader;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseDAO;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Loads the master data Connect-Transport needs (records of core tables, with their Connect-Transport columns) with one query per table
 * instead of one per row. It owns no table: records are read through their owners' DAOs and repositories. The {@code get…ByIds} methods for
 * warehouses, product categories, countries and shippers read in the current transaction and include inactive records. The depot time windows
 * come from {@link CTDepotTimeWindowRepository}.
 */
@Service
@RequiredArgsConstructor
public class CTMasterDataLoader
{
	@VisibleForTesting
	public static CTMasterDataLoader newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				CTMasterDataLoader.class,
				() -> new CTMasterDataLoader(
						CTDepotTimeWindowRepository.newInstanceForUnitTesting(),
						ShipperRepository.newInstanceForUnitTesting()));
	}

	@NonNull private final CTDepotTimeWindowRepository depotTimeWindowRepository;
	@NonNull private final ShipperRepository shipperRepository;

	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	private final ILocationDAO locationDAO = Services.get(ILocationDAO.class);
	private final IProductDAO productDAO = Services.get(IProductDAO.class);
	private final ITourDAO tourDAO = Services.get(ITourDAO.class);
	private final ICalendarDAO calendarDAO = Services.get(ICalendarDAO.class);
	private final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);
	private final ICountryDAO countryDAO = Services.get(ICountryDAO.class);
	private final IShipperDAO shipperDAO = Services.get(IShipperDAO.class);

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
		return getByNonNullIds(ids, warehouseDAO::getByIdsInTrxIncludingInactive, I_M_Warehouse.class);
	}

	/** In the current transaction (unlike {@code IProductDAO#getProductCategoryById}, which reads out of transaction). */
	@NonNull
	public CTRecordsById<ProductCategoryId, I_M_Product_Category> getProductCategoriesByIds(@NonNull final Collection<ProductCategoryId> ids)
	{
		return getByNonNullIds(ids, productDAO::getProductCategoriesByIdsInTrxIncludingInactive, I_M_Product_Category.class);
	}

	/** In the current transaction, including inactive ones (unlike the cached {@code ICountryDAO#getById}). */
	@NonNull
	public CTRecordsById<CountryId, I_C_Country> getCountriesByIds(@NonNull final Collection<CountryId> ids)
	{
		return getByNonNullIds(ids, countryDAO::getByIdsInTrxIncludingInactive, I_C_Country.class);
	}

	/**
	 * The e-mail of each location's ship-to contact, see {@link IBPartnerDAO#retrieveShipToDefaultContactEMailsByLocationIds}.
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
		return bpartnerDAO.retrieveShipToDefaultContactEMailsByLocationIds(ImmutableSet.copyOf(locationIds));
	}

	/** In the current transaction, including inactive ones (unlike {@code IShipperDAO#getByIds}, which reads only active ones). */
	@NonNull
	public CTRecordsById<ShipperId, I_M_Shipper> getShippersByIds(@NonNull final Collection<ShipperId> ids)
	{
		return getByNonNullIds(ids, shipperDAO::getByIdsInTrxIncludingInactive, I_M_Shipper.class);
	}

	private static <ID extends RepoIdAware, T> CTRecordsById<ID, T> getByNonNullIds(
			@NonNull final Collection<ID> ids,
			@NonNull final Function<Set<ID>, List<T>> query,
			@NonNull final Class<T> modelClass)
	{
		final ImmutableSet<ID> nonNullIds = ids.stream()
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		return index(nonNullIds.isEmpty() ? ImmutableList.of() : query.apply(nonNullIds), modelClass);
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
		return depotTimeWindowRepository.getByWarehousesAndTour(warehouseIds, tourId);
	}

	/** In the current transaction. @return the first active Connect-Transport shipper ({@link CTShipperGateway}, lowest {@code M_Shipper_ID}), if any */
	@NonNull
	public Optional<I_M_Shipper> getFirstCTShipper()
	{
		return shipperRepository.getActiveShipperIdsByGateway(CTShipperGateway.ID)
				.stream()
				.findFirst()
				.map(shipperDAO::getByIdInTrx);
	}

	/** Reads committed data (out of transaction). */
	@NonNull
	public I_M_Shipper getShipperOutOfTrx(@NonNull final ShipperId shipperId)
	{
		return shipperDAO.getById(shipperId);
	}

	/** Reads committed data (out of transaction). @return the calendars that have an active non-business day */
	@NonNull
	public ImmutableSet<CalendarId> getCalendarIdsWithNonBusinessDays()
	{
		return calendarDAO.getCalendarIdsWithActiveNonBusinessDays();
	}

	/** @return the active tour version lines ({@code M_TourVersionLine}) of the given delivery addresses */
	@NonNull
	public List<I_M_TourVersionLine> getActiveTourVersionLinesByLocationIds(@NonNull final Collection<BPartnerLocationId> locationIds)
	{
		return tourDAO.retrieveActiveTourVersionLinesByLocationIds(locationIds);
	}

	@NonNull
	public List<I_M_TourVersion> getActiveTourVersionsByIds(@NonNull final Collection<TourVersionId> tourVersionIds)
	{
		return tourDAO.retrieveActiveTourVersionsByIds(tourVersionIds);
	}

	/** @return all active versions of the given tours */
	@NonNull
	public List<I_M_TourVersion> getActiveTourVersionsByTourIds(@NonNull final Collection<TourId> tourIds)
	{
		return tourDAO.retrieveActiveTourVersionsByTourIds(tourIds);
	}

	@NonNull
	public List<I_M_Tour> getActiveToursByIds(@NonNull final Collection<TourId> tourIds)
	{
		return tourDAO.getActiveByIds(tourIds);
	}
}
