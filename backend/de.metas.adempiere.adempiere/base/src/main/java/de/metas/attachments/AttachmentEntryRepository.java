package de.metas.attachments;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.ImmutableSet;
import de.metas.attachments.listener.TableAttachmentListenerService;
import de.metas.common.util.FileUtil;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_AttachmentEntry;
import org.compiere.model.I_AD_Attachment_MultiRef;
import org.compiere.model.X_AD_AttachmentEntry;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.deleteRecord;
import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.loadOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2018 metas GmbH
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

@Repository
public class AttachmentEntryRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final AttachmentEntryFactory attachmentEntryFactory;
	private final TableAttachmentListenerService tableAttachmentListenerService;

	public AttachmentEntryRepository(
			@NonNull final AttachmentEntryFactory attachmentEntryFactory,
			@NonNull final TableAttachmentListenerService tableAttachmentListenerService)
	{
		this.attachmentEntryFactory = attachmentEntryFactory;
		this.tableAttachmentListenerService = tableAttachmentListenerService;
	}

	public AttachmentEntry getById(@NonNull final AttachmentEntryId id)
	{
		final I_AD_AttachmentEntry attachmentEntryRecord = retrieveAttachmentEntryRecordOutOfTrx(id);
		return forRecord(attachmentEntryRecord);
	}

	/**
	 * Loads the attachment entry only if it is actively linked to the given record: the entry is selected through its link in one query,
	 * so nothing of an entry which belongs to another record is loaded or converted.
	 *
	 * @return the active attachment entry with the given ID (including all its active links), or empty if there is no such entry linked to the given record
	 */
	public Optional<AttachmentEntry> getByIdAndReferencedRecord(
			@NonNull final AttachmentEntryId id,
			@NonNull final TableRecordReference referencedRecord)
	{
		return queryBL
				.createQueryBuilder(I_AD_Attachment_MultiRef.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMN_AD_AttachmentEntry_ID, id)
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMN_Record_ID, referencedRecord.getRecord_ID())
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMNNAME_AD_Table_ID, referencedRecord.getAD_Table_ID())
				.andCollect(I_AD_Attachment_MultiRef.COLUMN_AD_AttachmentEntry_ID)
				.addOnlyActiveRecordsFilter() // the entry itself must be active too, not only its link
				.create()
				.firstOnlyOptional()
				.map(this::forRecord);
	}

	private I_AD_AttachmentEntry retrieveAttachmentEntryRecordInTrx(@NonNull final AttachmentEntryId attachmentEntryId)
	{
		return load(attachmentEntryId, I_AD_AttachmentEntry.class);
	}

	private I_AD_AttachmentEntry retrieveAttachmentEntryRecordOutOfTrx(@NonNull final AttachmentEntryId attachmentEntryId)
	{
		return loadOutOfTrx(attachmentEntryId, I_AD_AttachmentEntry.class);
	}

	public List<AttachmentEntry> getByReferencedRecord(@NonNull final TableRecordReference referencedRecord)
	{
		final List<I_AD_Attachment_MultiRef> multiRefRecords = queryBL
				.createQueryBuilder(I_AD_Attachment_MultiRef.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMN_Record_ID, referencedRecord.getRecord_ID())
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMNNAME_AD_Table_ID, referencedRecord.getAD_Table_ID())
				.create()
				.list();

		final List<Integer> attachmentEntryIds = CollectionUtils.extractDistinctElements(multiRefRecords, I_AD_Attachment_MultiRef::getAD_AttachmentEntry_ID);

		final List<I_AD_AttachmentEntry> attachmentEntryRecords = queryBL
				.createQueryBuilder(I_AD_AttachmentEntry.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_AD_AttachmentEntry.COLUMN_AD_AttachmentEntry_ID, attachmentEntryIds)
				.create()
				.list();

		final ImmutableList.Builder<AttachmentEntry> result = ImmutableList.builder();
		for (final I_AD_AttachmentEntry attachmentEntryRecord : attachmentEntryRecords)
		{
			final AttachmentEntry attachmentEntry = forRecord(attachmentEntryRecord);
			result.add(attachmentEntry);
		}

		return result.build();
	}

	/**
	 * @return the active entries linked to each of the records, with all the records each entry is linked to; one query per table of the records plus two,
	 * whatever the number of records (unlike {@link #getByReferencedRecords(Set)}, which queries per record)
	 */
	@NonNull
	public ImmutableSetMultimap<TableRecordReference, AttachmentEntry> getByReferencedRecordsGrouped(@NonNull final Collection<TableRecordReference> referencedRecords)
	{
		if (referencedRecords.isEmpty())
		{
			return ImmutableSetMultimap.of();
		}

		final ImmutableListMultimap.Builder<AttachmentEntryId, TableRecordReference> recordsByEntryIdBuilder = ImmutableListMultimap.builder();
		final Map<Integer, List<TableRecordReference>> recordsByTableId = referencedRecords.stream()
				.distinct()
				.collect(Collectors.groupingBy(TableRecordReference::getAD_Table_ID));
		for (final Map.Entry<Integer, List<TableRecordReference>> recordsOfTable : recordsByTableId.entrySet())
		{
			queryBL.createQueryBuilder(I_AD_Attachment_MultiRef.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMNNAME_AD_Table_ID, recordsOfTable.getKey())
					.addInArrayFilter(I_AD_Attachment_MultiRef.COLUMNNAME_Record_ID, recordsOfTable.getValue().stream().map(TableRecordReference::getRecord_ID).collect(ImmutableSet.toImmutableSet()))
					.create()
					.list()
					.forEach(multiRef -> recordsByEntryIdBuilder.put(
							AttachmentEntryId.ofRepoId(multiRef.getAD_AttachmentEntry_ID()),
							TableRecordReference.of(multiRef.getAD_Table_ID(), multiRef.getRecord_ID())));
		}
		final ImmutableListMultimap<AttachmentEntryId, TableRecordReference> recordsByEntryId = recordsByEntryIdBuilder.build();
		if (recordsByEntryId.isEmpty())
		{
			return ImmutableSetMultimap.of();
		}

		final List<I_AD_AttachmentEntry> entryRecords = queryBL.createQueryBuilder(I_AD_AttachmentEntry.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_AD_AttachmentEntry.COLUMNNAME_AD_AttachmentEntry_ID, recordsByEntryId.keySet())
				.create()
				.list();
		final ImmutableListMultimap<Integer, I_AD_Attachment_MultiRef> allLinksByEntryId = Multimaps.index(
				queryBL.createQueryBuilder(I_AD_Attachment_MultiRef.class)
						.addOnlyActiveRecordsFilter()
						.addInArrayFilter(I_AD_Attachment_MultiRef.COLUMNNAME_AD_AttachmentEntry_ID, recordsByEntryId.keySet())
						.orderBy(I_AD_Attachment_MultiRef.COLUMNNAME_AD_Attachment_MultiRef_ID)
						.create()
						.list(),
				I_AD_Attachment_MultiRef::getAD_AttachmentEntry_ID);

		final ImmutableSetMultimap.Builder<TableRecordReference, AttachmentEntry> result = ImmutableSetMultimap.builder();
		for (final I_AD_AttachmentEntry entryRecord : entryRecords)
		{
			final AttachmentEntry entry = forRecord(entryRecord, allLinksByEntryId.get(entryRecord.getAD_AttachmentEntry_ID()));
			recordsByEntryId.get(entry.getId()).forEach(record -> result.put(record, entry));
		}
		return result.build();
	}

	/** @return the data of the entries, read with one query (as {@link #retrieveAttachmentEntryData} per entry); an entry without data is missing */
	@NonNull
	public ImmutableMap<AttachmentEntryId, byte[]> retrieveAttachmentEntryData(@NonNull final Collection<AttachmentEntryId> attachmentEntryIds)
	{
		if (attachmentEntryIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		final ImmutableMap.Builder<AttachmentEntryId, byte[]> result = ImmutableMap.builder();
		for (final I_AD_AttachmentEntry entryRecord : queryBL.createQueryBuilder(I_AD_AttachmentEntry.class)
				.addInArrayFilter(I_AD_AttachmentEntry.COLUMNNAME_AD_AttachmentEntry_ID, ImmutableSet.copyOf(attachmentEntryIds))
				.create()
				.list())
		{
			final byte[] data = getBinaryData(entryRecord);
			if (data != null)
			{
				result.put(AttachmentEntryId.ofRepoId(entryRecord.getAD_AttachmentEntry_ID()), data);
			}
		}
		return result.build();
	}

	@NonNull
	public Set<AttachmentEntry> getByReferencedRecords(@NonNull final Set<TableRecordReference> referencedRecords)
	{
		final ImmutableSet.Builder<AttachmentEntry> attachmentEntries = ImmutableSet.builder();

		for (final TableRecordReference tableRecordReference : referencedRecords)
		{
			getByReferencedRecord(tableRecordReference)
					.forEach(attachmentEntries::add);
		}
		return attachmentEntries.build();
	}

	public byte[] retrieveAttachmentEntryData(@NonNull final AttachmentEntryId attachmentEntryId)
	{
		final I_AD_AttachmentEntry record = retrieveAttachmentEntryRecordInTrx(attachmentEntryId);
		return getBinaryData(record);
	}

	public AttachmentEntryDataResource retrieveAttachmentEntryDataResource(@NonNull final AttachmentEntryId attachmentEntryId)
	{
		final I_AD_AttachmentEntry record = retrieveAttachmentEntryRecordInTrx(attachmentEntryId);

		return AttachmentEntryDataResource.builder()
				.source(getBinaryData(record))
				.filename(record.getFileName())
				.description(record.getDescription())
				.build();
	}

	public void updateAttachmentEntryData(
			@NonNull final AttachmentEntryId attachmentEntryId,
			@NonNull final byte[] data)
	{
		final I_AD_AttachmentEntry entryRecord = retrieveAttachmentEntryRecordInTrx(attachmentEntryId);
		if (X_AD_AttachmentEntry.TYPE_Data.equals(entryRecord.getType()))
		{
			throw new AdempiereException("Only entries of type Data support attaching data").setParameter("entryRecord", entryRecord);
		}

		entryRecord.setBinaryData(data);
		saveRecord(entryRecord);
	}

	private AttachmentEntry forRecord(@NonNull final I_AD_AttachmentEntry attachmentEntryRecord)
	{
		final AttachmentEntryId attachmentEntryId = AttachmentEntryId.ofRepoIdOrNull(attachmentEntryRecord.getAD_AttachmentEntry_ID());
		final ImmutableList<I_AD_Attachment_MultiRef> attachmentMultiRefRecords = retrieveAttachmentMultiRefs(attachmentEntryId);

		return forRecord(attachmentEntryRecord, attachmentMultiRefRecords);
	}

	private AttachmentEntry forRecord(
			@NonNull final I_AD_AttachmentEntry attachmentEntryRecord,
			@NonNull final ImmutableList<I_AD_Attachment_MultiRef> attachmentMultiRefRecords)
	{
		final AttachmentEntry attachmentEntry = attachmentEntryFactory.toAttachmentEntry(attachmentEntryRecord);

		final AttachmentEntry.AttachmentEntryBuilder builder = attachmentEntry.toBuilder();

		final Map<TableRecordReference, String> recordReference2AttachmentName = attachmentMultiRefRecords.stream()
				.filter(multiRefRecord -> Check.isNotBlank(multiRefRecord.getFileName_Override()))
				.collect(Collectors.toMap(multiRefRecord -> TableRecordReference.of(multiRefRecord.getAD_Table_ID(), multiRefRecord.getRecord_ID()),
										  I_AD_Attachment_MultiRef::getFileName_Override));

		builder.linkedRecord2AttachmentName(recordReference2AttachmentName);

		for (final I_AD_Attachment_MultiRef attachmentMultiRefRecord : attachmentMultiRefRecords)
		{
			final TableRecordReference referencedRecord = TableRecordReference.of(
					attachmentMultiRefRecord.getAD_Table_ID(),
					attachmentMultiRefRecord.getRecord_ID());
			builder.linkedRecord(referencedRecord);
		}
		return builder.build();
	}

	public ImmutableList<AttachmentEntry> saveAll(@NonNull final Collection<AttachmentEntry> attachmentEntries)
	{
		final ImmutableList.Builder<AttachmentEntry> result = ImmutableList.builder();
		for (final AttachmentEntry attachmentEntry : attachmentEntries)
		{
			result.add(save(attachmentEntry));
		}
		return result.build();
	}

	public AttachmentEntry save(@NonNull final AttachmentEntry attachmentEntry)
	{
		final I_AD_AttachmentEntry attachmentEntryRecord;
		if (attachmentEntry.getId() != null)
		{
			attachmentEntryRecord = retrieveAttachmentEntryRecordInTrx(attachmentEntry.getId());
		}
		else
		{
			attachmentEntryRecord = newInstance(I_AD_AttachmentEntry.class);
		}

		attachmentEntryFactory.syncToRecord(attachmentEntry, attachmentEntryRecord);
		saveRecord(attachmentEntryRecord); // needed in case the record was new, because we need an ID for it

		syncLinkedRecords(attachmentEntry, attachmentEntryRecord);

		return forRecord(attachmentEntryRecord);
	}

	private void syncLinkedRecords(
			@NonNull final AttachmentEntry attachmentEntry,
			@NonNull final I_AD_AttachmentEntry attachmententryRecord)
	{
		tableAttachmentListenerService.fireBeforeRecordLinked(attachmentEntry);

		final Set<TableRecordReference> attachmentReferences = new HashSet<>(attachmentEntry.getLinkedRecords());

		// delete superflous
		if (attachmentEntry.getId() != null)
		{
			final List<I_AD_Attachment_MultiRef> attachmentMultiRefRecords = retrieveAttachmentMultiRefs(attachmentEntry.getId());
			for (final I_AD_Attachment_MultiRef attachmentMultiRefRecord : attachmentMultiRefRecords)
			{
				final TableRecordReference recordReference = TableRecordReference.of(
						attachmentMultiRefRecord.getAD_Table_ID(),
						attachmentMultiRefRecord.getRecord_ID());
				final boolean recordReferenceWasIncluded = attachmentReferences.remove(recordReference);
				if (!recordReferenceWasIncluded)
				{
					deleteRecord(attachmentMultiRefRecord);
				}
			}
		}


		// create missing
		// i.e. iterate the references that did not yet have an I_AD_Attachment_MultiRef record
		for (final TableRecordReference attachmentReference : attachmentReferences)
		{
			final I_AD_Attachment_MultiRef attachmentMultiRefRecord = newInstance(I_AD_Attachment_MultiRef.class);
			attachmentMultiRefRecord.setAD_AttachmentEntry(attachmententryRecord);
			attachmentMultiRefRecord.setAD_Table_ID(attachmentReference.getAD_Table_ID());
			attachmentMultiRefRecord.setRecord_ID(attachmentReference.getRecord_ID());
			saveRecord(attachmentMultiRefRecord);

			tableAttachmentListenerService.fireAfterRecordLinked(attachmentEntry, attachmentReference);
		}
	}

	private ImmutableList<I_AD_Attachment_MultiRef> retrieveAttachmentMultiRefs(
			@Nullable final AttachmentEntryId attachmentEntryId)
	{
		if (attachmentEntryId == null)
		{
			return ImmutableList.of();
		}

		return queryBL
				.createQueryBuilder(I_AD_Attachment_MultiRef.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMN_AD_AttachmentEntry_ID, attachmentEntryId)
				.create()
				.listImmutable(I_AD_Attachment_MultiRef.class);
	}

	private void deleteAllAttachmentMultiRefs(@NonNull final AttachmentEntryId attachmententryId)
	{
		queryBL
				.createQueryBuilder(I_AD_Attachment_MultiRef.class)
				.addEqualsFilter(I_AD_Attachment_MultiRef.COLUMN_AD_AttachmentEntry_ID, attachmententryId)
				.create()
				.delete();
	}

	public void delete(@NonNull final AttachmentEntry attachmentEntry)
	{
		deleteAllAttachmentMultiRefs(attachmentEntry.getId());

		queryBL.createQueryBuilder(I_AD_AttachmentEntry.class)
				.addEqualsFilter(I_AD_AttachmentEntry.COLUMN_AD_AttachmentEntry_ID, attachmentEntry.getId())
				.create()
				.delete();
	}

	private static byte[] getBinaryDataFromLocalFileURL(@NonNull final URI uri){
		try
		{
			final URL url = uri.toURL();

			final Path filePath = FileUtil.getFilePath(url);

			return Files.readAllBytes(filePath);
		}
		catch (final IOException e)
		{
			throw new AdempiereException("Could not get binary data from url " + uri, e);
		}
	}

	private static byte[] getBinaryData(@NonNull final I_AD_AttachmentEntry record)
	{
		final AttachmentEntryType type = AttachmentEntryType.ofCode(record.getType());

		if (AttachmentEntryType.LocalFileURL.equals(type))
		{
			Check.assumeNotNull(record.getURL(), "AD_AttachmentEntry.URL cannot be null for type = {}, AD_AttachmentEntry_ID = {}",
								AttachmentEntryType.LocalFileURL.getCode(), record.getAD_AttachmentEntry_ID());

			return getBinaryDataFromLocalFileURL(URI.create(record.getURL()));
		}

		return record.getBinaryData();
	}
}
