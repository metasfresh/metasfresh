package de.metas.connecttransport.label;

import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Repository;

/**
 * Repository Tables: CT_TourLabel (delete)
 */
@Repository
public class CTTourLabelRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** Deletes the tour labels of the given planning, in the planning's transaction. */
	public void deleteLabelsOf(@NonNull final I_M_Delivery_Planning planning)
	{
		queryBL.createQueryBuilder(I_CT_TourLabel.class, planning)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.deleteDirectly();
	}
}
