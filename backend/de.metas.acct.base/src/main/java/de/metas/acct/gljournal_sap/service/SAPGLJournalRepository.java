package de.metas.acct.gljournal_sap.service;

import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalCurrencyConversionCtx;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.document.engine.DocStatus;
import de.metas.util.lang.SeqNo;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.util.DB;
import org.springframework.stereotype.Repository;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Repository Tables: SAP_GLJournal, SAP_GLJournalLine
 * Repository Cluster: SAPGLJournalRepository, SAPGLJournalLoaderAndSaver
 */
@Repository
public class SAPGLJournalRepository
{
	@NonNull
	public SAPGLJournal getById(@NonNull final SAPGLJournalId id)
	{
		final SAPGLJournalLoaderAndSaver loader = new SAPGLJournalLoaderAndSaver();
		return loader.getById(id);
	}

	/**
	 * Reads the accounting schema from the saved header record only (the lines are not loaded).
	 */
	@NonNull
	public AcctSchemaId getAcctSchemaId(@NonNull final SAPGLJournalId id)
	{
		final I_SAP_GLJournal header = InterfaceWrapperHelper.load(id.getRepoId(), I_SAP_GLJournal.class);
		return AcctSchemaId.ofRepoId(header.getC_AcctSchema_ID());
	}

	/**
	 * Reads the currency conversion context from the saved header record only (the lines are not loaded).
	 */
	@NonNull
	public SAPGLJournalCurrencyConversionCtx getCurrencyConversionCtx(@NonNull final SAPGLJournalId id)
	{
		final I_SAP_GLJournal header = InterfaceWrapperHelper.load(id.getRepoId(), I_SAP_GLJournal.class);
		return SAPGLJournalLoaderAndSaver.extractConversionCtx(header);
	}

	@NonNull
	public SAPGLJournal getByRecord(@NonNull final I_SAP_GLJournal record)
	{
		final SAPGLJournalId id = SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID());
		final SAPGLJournalLoaderAndSaver loader = new SAPGLJournalLoaderAndSaver();
		loader.addToCacheAndAvoidSaving(record);
		return loader.getById(id);
	}

	public SeqNo getNextSeqNo(@NonNull final SAPGLJournalId glJournalId)
	{
		final SAPGLJournalLoaderAndSaver loader = new SAPGLJournalLoaderAndSaver();
		return loader.getNextSeqNo(glJournalId);
	}

	public void updateWhileSaving(
			@NonNull final I_SAP_GLJournal record,
			@NonNull final Consumer<SAPGLJournal> consumer)
	{
		final SAPGLJournalId glJournalId = SAPGLJournalLoaderAndSaver.extractId(record);

		final SAPGLJournalLoaderAndSaver loaderAndSaver = new SAPGLJournalLoaderAndSaver();
		loaderAndSaver.addToCacheAndAvoidSaving(record);
		loaderAndSaver.updateById(glJournalId, consumer);
	}

	public void updateById(
			@NonNull final SAPGLJournalId glJournalId,
			@NonNull final Consumer<SAPGLJournal> consumer)
	{
		final SAPGLJournalLoaderAndSaver loaderAndSaver = new SAPGLJournalLoaderAndSaver();
		loaderAndSaver.updateById(glJournalId, consumer);
	}

	public <R> R updateById(
			@NonNull final SAPGLJournalId glJournalId,
			@NonNull final Function<SAPGLJournal, R> processor)
	{
		final SAPGLJournalLoaderAndSaver loaderAndSaver = new SAPGLJournalLoaderAndSaver();
		return loaderAndSaver.updateById(glJournalId, processor);
	}

	public DocStatus getDocStatus(final SAPGLJournalId glJournalId)
	{
		final SAPGLJournalLoaderAndSaver loader = new SAPGLJournalLoaderAndSaver();
		return loader.getDocStatus(glJournalId);
	}

	@NonNull
	public SAPGLJournal create(
			@NonNull final SAPGLJournalCreateRequest createRequest,
			@NonNull final SAPGLJournalCurrencyConverter currencyConverter)
	{
		final SAPGLJournalLoaderAndSaver loaderAndSaver = new SAPGLJournalLoaderAndSaver();
		return loaderAndSaver.create(createRequest, currencyConverter);
	}

	public void save(@NonNull final SAPGLJournal sapglJournal)
	{
		final SAPGLJournalLoaderAndSaver loaderAndSaver = new SAPGLJournalLoaderAndSaver();
		loaderAndSaver.save(sapglJournal);
	}

	public SAPGLJournalLineId acquireLineId(@NonNull final SAPGLJournalId sapGLJournalId)
	{
		final int lineRepoId = DB.getNextID(ClientId.METASFRESH.getRepoId(), I_SAP_GLJournalLine.Table_Name);
		return SAPGLJournalLineId.ofRepoId(sapGLJournalId, lineRepoId);
	}
}
