package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * The results of finished stops that wait for their proof of delivery ({@code CT_PendingResult}). The stop key is stored in upper case, so that the lookups are
 * equalities on the stored value. A processed row stays as the record, without its payload (it holds personal data).
 * <p>
 * Repository Tables: CT_PendingResult (read, create, update)
 * Repository Cluster: CTPendingResultRepository
 */
@Repository
public class CTPendingResultRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** Adds the result unless an open one of the same stop and event time is there already (the same file arrived again while it waits). */
	public void addIfMissing(@NonNull final JsonCTEvent event, @NonNull final Timestamp receivedAt)
	{
		final String stopKey = normalize(event.getOrderKey());
		final Timestamp eventAt = new Timestamp(event.getEventTimestamp());
		final boolean isOpenRowThere = queryOpen()
				.addEqualsFilter(I_CT_PendingResult.COLUMNNAME_CT_StopKey, stopKey)
				.addEqualsFilter(I_CT_PendingResult.COLUMNNAME_EventTimestamp, eventAt)
				.create()
				.anyMatch();
		if (isOpenRowThere)
		{
			return;
		}

		final I_CT_PendingResult row = InterfaceWrapperHelper.newInstance(I_CT_PendingResult.class);
		row.setCT_StopKey(stopKey);
		row.setEventTimestamp(eventAt);
		row.setEventPayload(CTEventJson.toJson(event));
		row.setPdfFileName(event.getPdfFileName());
		row.setReceivedAt(receivedAt);
		InterfaceWrapperHelper.saveRecord(row);
	}

	/** @return the open results of the stop, the oldest event first */
	@NonNull
	public List<I_CT_PendingResult> getOpenByStopKey(@NonNull final String stopKey)
	{
		return queryOpen()
				.addEqualsFilter(I_CT_PendingResult.COLUMNNAME_CT_StopKey, normalize(stopKey))
				.orderBy(I_CT_PendingResult.COLUMNNAME_EventTimestamp)
				.orderBy(I_CT_PendingResult.COLUMNNAME_CT_PendingResult_ID)
				.create()
				.list(I_CT_PendingResult.class);
	}

	/** @return those of the stops that have an open result, their keys as stored (upper case): one query */
	@NonNull
	public ImmutableSet<String> getStopKeysWithOpen(@NonNull final Collection<String> stopKeys)
	{
		if (stopKeys.isEmpty())
		{
			return ImmutableSet.of();
		}
		return ImmutableSet.copyOf(queryOpen()
				.addInArrayFilter(I_CT_PendingResult.COLUMNNAME_CT_StopKey, stopKeys.stream().map(CTPendingResultRepository::normalize).collect(ImmutableSet.toImmutableSet()))
				.create()
				.listDistinct(I_CT_PendingResult.COLUMNNAME_CT_StopKey, String.class));
	}

	/** @return the open results whose event named this PDF file */
	@NonNull
	public List<I_CT_PendingResult> getOpenByPdfFileName(@NonNull final String pdfFileName)
	{
		return queryOpen()
				.addEqualsFilter(I_CT_PendingResult.COLUMNNAME_PdfFileName, pdfFileName)
				.orderBy(I_CT_PendingResult.COLUMNNAME_CT_PendingResult_ID)
				.create()
				.list(I_CT_PendingResult.class);
	}

	/**
	 * @return the open results received at or before the instant, the oldest first: a guaranteed iterator, i.e. a snapshot of the ids, read in chunks.
	 * Marking rows processed while iterating skips none. A row processed by another thread after the snapshot comes back processed. The caller closes it.
	 */
	@NonNull
	public Iterator<I_CT_PendingResult> iterateOpenReceivedAtOrBefore(@NonNull final Timestamp receivedAtOrBefore)
	{
		return queryOpen()
				.addCompareFilter(I_CT_PendingResult.COLUMNNAME_ReceivedAt, CompareQueryFilter.Operator.LESS_OR_EQUAL, receivedAtOrBefore)
				.orderBy(I_CT_PendingResult.COLUMNNAME_ReceivedAt)
				.orderBy(I_CT_PendingResult.COLUMNNAME_CT_PendingResult_ID)
				.create()
				.setOption(IQuery.OPTION_GuaranteedIteratorRequired, true)
				.setOption(IQuery.OPTION_IteratorBufferSize, 50)
				.iterate(I_CT_PendingResult.class);
	}

	/** Marks the row processed and drops its payload. */
	public void markProcessed(@NonNull final I_CT_PendingResult row)
	{
		row.setProcessed(true);
		row.setEventPayload(null);
		InterfaceWrapperHelper.saveRecord(row);
	}

	@NonNull
	public static String normalize(@NonNull final String stopKey)
	{
		return stopKey.trim().toUpperCase(Locale.ROOT);
	}

	private IQueryBuilder<I_CT_PendingResult> queryOpen()
	{
		return queryBL.createQueryBuilder(I_CT_PendingResult.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_PendingResult.COLUMNNAME_Processed, false);
	}
}
