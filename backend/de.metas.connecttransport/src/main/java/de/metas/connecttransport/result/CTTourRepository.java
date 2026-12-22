package de.metas.connecttransport.result;

import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.springframework.stereotype.Repository;

import java.util.Collection;

/**
 * The tours of a tour instance as reported by Connect-Transport ({@code CT_Tour}).
 * <p>
 * Repository Tables: CT_Tour (read)
 * Repository Cluster: CTTourRepository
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
}
