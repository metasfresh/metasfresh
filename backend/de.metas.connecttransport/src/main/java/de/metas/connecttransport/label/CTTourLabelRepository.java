package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Repository Tables: CT_TourLabel (read, create, update, delete)
 */
@Repository
public class CTTourLabelRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** @return the labels of the given plannings, by planning and piece no. */
	public List<I_CT_TourLabel> getByPlanningIds(@NonNull final Collection<Integer> planningIds)
	{
		if (planningIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return queryBL.createQueryBuilder(I_CT_TourLabel.class)
				.addInArrayFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planningIds)
				.orderBy(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID)
				.orderBy(I_CT_TourLabel.COLUMNNAME_CT_PieceNo)
				.create()
				.listImmutable(I_CT_TourLabel.class);
	}

	public I_CT_TourLabel create(@NonNull final I_M_Delivery_Planning planning, final int pieceNo, @NonNull final String labelId)
	{
		final I_CT_TourLabel label = newInstance(I_CT_TourLabel.class);
		label.setAD_Org_ID(planning.getAD_Org_ID());
		label.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		label.setC_OrderLine_ID(planning.getC_OrderLine_ID());
		label.setCT_PieceNo(pieceNo);
		label.setDocumentNo(labelId);
		saveRecord(label);
		return label;
	}

	public void save(@NonNull final I_CT_TourLabel label)
	{
		saveRecord(label);
	}

	/** Deletes the tour labels of the given planning, in the planning's transaction. */
	public void deleteLabelsOf(@NonNull final I_M_Delivery_Planning planning)
	{
		queryBL.createQueryBuilder(I_CT_TourLabel.class, planning)
				.addEqualsFilter(I_CT_TourLabel.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.deleteDirectly();
	}
}
