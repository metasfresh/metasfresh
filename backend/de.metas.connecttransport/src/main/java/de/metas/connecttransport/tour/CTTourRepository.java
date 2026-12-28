package de.metas.connecttransport.tour;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.organization.OrgId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The tours of a tour instance as reported by Connect-Transport ({@code CT_Tour}).
 * <p>
 * Repository Tables: CT_Tour (read, create, update)
 * Repository Cluster: CTTourRepository, CTPickingGateRepository
 */
@Repository
public class CTTourRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/**
	 * @return true if any of the references was ever stored as a tour reference. Inactive tours count on purpose: a tour deactivated after
	 * a re-assignment still marks its files as ours.
	 */
	public boolean isAnyTourRefKnown(@NonNull final Collection<String> tourRefs)
	{
		if (tourRefs.isEmpty())
		{
			return false;
		}
		return queryBL.createQueryBuilder(I_CT_Tour.class)
				.addInArrayFilter(I_CT_Tour.COLUMNNAME_TourRef, tourRefs)
				.create()
				.anyMatch();
	}

	/** @return the active tour with the reference in the tour instance, if any (at most one: unique index on the active ones) */
	@Nullable
	public I_CT_Tour getActiveByTourRefOrNull(@NonNull final TourInstanceId tourInstanceId, @NonNull final String tourRef)
	{
		return queryBL.createQueryBuilder(I_CT_Tour.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Tour.COLUMNNAME_M_Tour_Instance_ID, tourInstanceId)
				.addEqualsFilter(I_CT_Tour.COLUMNNAME_TourRef, tourRef)
				.create()
				.firstOnly(I_CT_Tour.class);
	}

	@NonNull
	public I_CT_Tour getById(@NonNull final CTTourId ctTourId)
	{
		return InterfaceWrapperHelper.load(ctTourId, I_CT_Tour.class);
	}

	/** @return the tours, in one query */
	@NonNull
	public List<I_CT_Tour> getByIds(@NonNull final Set<CTTourId> ctTourIds)
	{
		return ctTourIds.isEmpty() ? ImmutableList.of() : InterfaceWrapperHelper.loadByRepoIdAwares(ctTourIds, I_CT_Tour.class);
	}

	/** @return a new, not yet saved tour of the tour instance */
	@NonNull
	public I_CT_Tour newTour(@NonNull final TourInstanceId tourInstanceId, @NonNull final OrgId orgId, @NonNull final String tourRef)
	{
		final I_CT_Tour tour = InterfaceWrapperHelper.newInstance(I_CT_Tour.class);
		tour.setAD_Org_ID(orgId.getRepoId());
		tour.setM_Tour_Instance_ID(tourInstanceId.getRepoId());
		tour.setTourRef(tourRef);
		return tour;
	}

	public void deactivateAll(@NonNull final Collection<CTTourId> ctTourIds)
	{
		if (ctTourIds.isEmpty())
		{
			return;
		}
		queryBL.createQueryBuilder(I_CT_Tour.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_CT_Tour.COLUMNNAME_CT_Tour_ID, ctTourIds)
				.create()
				.list(I_CT_Tour.class)
				.forEach(tour -> {
					tour.setIsActive(false);
					save(tour);
				});
	}

	public void save(@NonNull final I_CT_Tour tour)
	{
		InterfaceWrapperHelper.saveRecord(tour);
	}
}
