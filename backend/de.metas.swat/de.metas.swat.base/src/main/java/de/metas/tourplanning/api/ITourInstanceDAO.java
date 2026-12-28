package de.metas.tourplanning.api;

import de.metas.organization.OrgId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.ISingletonService;
import lombok.NonNull;

import java.time.LocalDate;

public interface ITourInstanceDAO extends ISingletonService
{
	/**
	 * Retrieves open (not processed) and generic (a tour version without shipper transportation) tour instance.
	 * 
	 * @param params
	 * @return existing tour instance or null
	 */
	I_M_Tour_Instance retrieveTourInstance(final Object contextProvider, final ITourInstanceQueryParams params);

	boolean isTourInstanceMatches(I_M_Tour_Instance tourInstance, ITourInstanceQueryParams params);

	/**
	 * 
	 * @param tourInstance
	 * @return true if given <code>tourInstance</code> has delivery days assigned
	 */
	boolean hasDeliveryDays(I_M_Tour_Instance tourInstance);

	/** Creates and saves a tour instance of the given tour on the given delivery date, in the given organization. */
	@NonNull
	TourInstanceId createTourInstance(@NonNull TourId tourId, @NonNull LocalDate deliveryDate, @NonNull OrgId orgId);
}
