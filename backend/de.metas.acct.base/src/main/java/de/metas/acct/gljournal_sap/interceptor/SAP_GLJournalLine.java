package de.metas.acct.gljournal_sap.interceptor;

import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine;
import de.metas.acct.gljournal_sap.service.SAPGLJournalRepository;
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
	@NonNull private final SAPGLJournalRepository glJournalRepository;

	/**
	 * Pre-fills {@code TaxSOPOType} on every save (UI or not): a new line without a value, and a line whose tax changed.
	 * A new line that already has a value (copied, entered by the user or set by the callout) keeps it.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE })
	public void beforeSave_updateTaxSOPOType(final I_SAP_GLJournalLine record, final ModelChangeType timing)
	{
		final boolean update = timing.isNew()
				? record.getTaxSOPOType() == null
				: InterfaceWrapperHelper.isValueChanged(record, I_SAP_GLJournalLine.COLUMNNAME_C_Tax_ID);
		if (update)
		{
			final AcctSchemaId acctSchemaId = glJournalRepository.getAcctSchemaId(SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID()));
			glJournalService.updateTaxSOPOType(record, acctSchemaId);
		}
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
