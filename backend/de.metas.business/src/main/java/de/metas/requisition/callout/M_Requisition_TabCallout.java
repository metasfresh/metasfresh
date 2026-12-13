package de.metas.requisition.callout;

/*
 * #%L
 * de.metas.business
 * %%
 * Copyright (C) 2019 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import de.metas.document.DocTypeId;
import de.metas.document.IDocTypeDAO;
import de.metas.document.sequence.IDocumentNoBuilder;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.document.sequence.impl.IDocumentNoInfo;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.callout.api.ICalloutRecord;
import org.adempiere.ad.ui.spi.ITabCallout;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_M_Requisition;

/**
 * Sets a preliminary document number when a new purchase requisition is created in the UI,
 * so users do not have to enter the document number manually (gh5010).
 * <p>
 * If the selected document type controls the document number, the preliminary number from
 * the document type's sequence is used (same logic as {@link M_Requisition#onDocTypeChanged}).
 * Otherwise we fall back to the table based sequence {@code DocumentNo_M_Requisition},
 * which {@code PO} resolves to a definite number on save because
 * {@code M_Requisition.DocumentNo} has {@code IsUseDocSequence='Y'}.
 */
public class M_Requisition_TabCallout implements ITabCallout
{
	@Override
	public void onNew(@NonNull final ICalloutRecord calloutRecord)
	{
		final I_M_Requisition requisition = calloutRecord.getModel(I_M_Requisition.class);

		if (!Check.isBlank(requisition.getDocumentNo()))
		{
			return;
		}

		if (setPreliminaryDocumentNoFromDocType(requisition))
		{
			return;
		}

		final String documentNo = Services.get(IDocumentNoBuilderFactory.class)
				.forTableName(I_M_Requisition.Table_Name, requisition.getAD_Client_ID(), requisition.getAD_Org_ID())
				.setDocumentModel(requisition)
				.setFailOnError(false)
				.setUsePreliminaryDocumentNo(true)
				.build();

		if (documentNo != IDocumentNoBuilder.NO_DOCUMENTNO)
		{
			requisition.setDocumentNo(documentNo);
		}
	}

	private boolean setPreliminaryDocumentNoFromDocType(@NonNull final I_M_Requisition requisition)
	{
		final DocTypeId docTypeId = DocTypeId.ofRepoIdOrNull(requisition.getC_DocType_ID());
		if (docTypeId == null)
		{
			return false;
		}

		final I_C_DocType docType = Services.get(IDocTypeDAO.class).getById(docTypeId);
		final IDocumentNoInfo documentNoInfo = Services.get(IDocumentNoBuilderFactory.class)
				.createPreliminaryDocumentNoBuilder()
				.setNewDocType(docType)
				.setOldDocumentNo(requisition.getDocumentNo())
				.setDocumentModel(requisition)
				.buildOrNull();

		if (documentNoInfo != null && documentNoInfo.isDocNoControlled() && !Check.isBlank(documentNoInfo.getDocumentNo()))
		{
			requisition.setDocumentNo(documentNoInfo.getDocumentNo());
			return true;
		}

		return false;
	}
}
