/**
 *
 */
package de.metas.tourplanning.api;

import de.metas.bpartner.BPartnerLocationId;
import de.metas.organization.OrgId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourVersionId;
import de.metas.util.ISingletonService;
import lombok.NonNull;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Properties;

/**
 * @author cg
 *
 */
public interface ITourDAO extends ISingletonService
{
	I_M_Tour getById(TourId tourId);

	/** Creates and saves an active tour with the given name in the given organization. */
	@NonNull
	TourId createTour(@NonNull String name, @NonNull OrgId orgId);

	List<I_M_Tour> retriveAllTours(Properties ctx);

	/** @return the active ones of the given tours */
	@NonNull
	List<I_M_Tour> getActiveByIds(@NonNull Collection<TourId> tourIds);

	/** @return the active tour version lines of the given delivery addresses */
	@NonNull
	List<I_M_TourVersionLine> retrieveActiveTourVersionLinesByLocationIds(@NonNull Collection<BPartnerLocationId> locationIds);

	/** @return the active ones of the given tour versions */
	@NonNull
	List<I_M_TourVersion> retrieveActiveTourVersionsByIds(@NonNull Collection<TourVersionId> tourVersionIds);

	/** @return all active versions of the given tours */
	@NonNull
	List<I_M_TourVersion> retrieveActiveTourVersionsByTourIds(@NonNull Collection<TourId> tourIds);

	List<I_M_TourVersion> retrieveTourVersions(I_M_Tour tour);

	List<I_M_TourVersionLine> retrieveTourVersionLines(I_M_TourVersion tourVersion);

	/**
	 * Retrieve Tour Version ranges for given [<code>dateFrom</code>, <code>dateTo</code>] range.
	 *
	 * NOTE: first range will start with <code>dateFrom</code> (in case the version was valid before) and last range will end with <code>dateTo</code>.
	 *
	 * @param tour
	 * @param dateFrom
	 * @param dateTo
	 * @return tour version ranges
	 */
	List<ITourVersionRange> retrieveTourVersionRanges(I_M_Tour tour, LocalDate dateFrom, LocalDate dateTo);

	ITourVersionRange generateTourVersionRange(I_M_TourVersion tourVersion, LocalDate validFrom, LocalDate validTo);
}
