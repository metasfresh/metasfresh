package de.metas.acct.gljournal_sap.interceptor;

import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine;
import de.metas.acct.gljournal_sap.service.SAPGLJournalService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.ModelChangeType;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

@Interceptor(I_SAP_GLJournalLine.class)
@Component
@RequiredArgsConstructor
public class SAP_GLJournalLine
{
	@NonNull private final SAPGLJournalService glJournalService;

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_NEW)
	public void beforeNew_updateTaxSOPOType(final I_SAP_GLJournalLine record)
	{
		glJournalService.updateTaxSOPOTypeIfEmpty(record);
	}

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_CHANGE, ifColumnsChanged = I_SAP_GLJournalLine.COLUMNNAME_C_Tax_ID)
	public void beforeChange_updateTaxSOPOType(final I_SAP_GLJournalLine record)
	{
		// a writer that sets the VAT direction itself in the same save keeps its explicit value
		if (InterfaceWrapperHelper.isValueChanged(record, I_SAP_GLJournalLine.COLUMNNAME_TaxSOPOType))
		{
			return;
		}
		glJournalService.updateTaxSOPOType(record);
	}

	@ModelChange(timings = { ModelValidator.TYPE_AFTER_NEW, ModelValidator.TYPE_AFTER_CHANGE })
	public void afterSave(final I_SAP_GLJournalLine record, final ModelChangeType timing)
	{
		if (InterfaceWrapperHelper.isUIAction(record))
		{
			if (timing.isNew() || InterfaceWrapperHelper.isValueChanged(record, I_SAP_GLJournalLine.COLUMNNAME_PostingSign, I_SAP_GLJournalLine.COLUMNNAME_AmtAcct))
			{
				final SAPGLJournalId glJournalId = SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID());
				glJournalService.updateTotalsFromLines(glJournalId);
			}
		}
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_DELETE })
	public void beforeDelete(final I_SAP_GLJournalLine record)
	{
		if (InterfaceWrapperHelper.isUIAction(record))
		{
			final SAPGLJournalId glJournalId = SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID());
			final SAPGLJournalLineId glJournalLineId = SAPGLJournalLineId.ofRepoId(glJournalId, record.getSAP_GLJournalLine_ID());
			glJournalService.updateById(
					glJournalId,
					glJournal -> glJournal.removeLinesIf(line -> SAPGLJournalLineId.equals(line.getParentId(), glJournalLineId)));
		}
	}

	@ModelChange(timings = { ModelValidator.TYPE_AFTER_DELETE })
	public void afterDelete(final I_SAP_GLJournalLine record)
	{
		if (InterfaceWrapperHelper.isUIAction(record))
		{
			final SAPGLJournalId glJournalId = SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID());
			glJournalService.updateById(glJournalId, SAPGLJournal::updateTotals);
		}
	}

}
