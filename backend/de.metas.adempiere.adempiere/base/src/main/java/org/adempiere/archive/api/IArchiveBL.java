package org.adempiere.archive.api;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.report.PrintCopies;
import de.metas.user.UserId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.adempiere.ad.persistence.ModelDynAttributeAccessor;
import org.adempiere.archive.AdArchive;
import org.adempiere.archive.ArchiveId;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Archive;
import org.springframework.core.io.Resource;

import java.io.InputStream;
import java.util.Collection;
import java.util.Optional;

/**
 * Archive related business logic
 *
 * @author tsa
 */
public interface IArchiveBL extends ISingletonService
{
	/**
	 * Allow to store the required number of copies per archive. Storing it inside the AD_Archive record (i.e. DB) makes no sense, because one AD_Archive can be printed multiple times.
	 * The value that is set here will be used in the respective printing queue item
	 *
	 * @implSpec Task <a href="https://github.com/metasfresh/metasfresh/issues/1240">1240</a>
	 */
	ModelDynAttributeAccessor<I_AD_Archive, PrintCopies> COPIES_PER_ARCHIVE = new ModelDynAttributeAccessor<>(PrintCopies.class);

	/**
	 * Stamp the transient suppress-auto-print flag on the given archive. When {@code true}, the printing module skips
	 * printing-queue-item creation for this archive, even if it would otherwise qualify (e.g. direct-enqueue /
	 * direct-process-queue-item config). The flag is transient (non-persisted): storing it inside the AD_Archive record
	 * (i.e. DB) makes no sense for the same reason as {@link #COPIES_PER_ARCHIVE}: one AD_Archive can be printed multiple
	 * times, and this decision is specific to the printing-queue-item created right after this archive.
	 */
	void setSuppressAutoPrint(I_AD_Archive archive, boolean suppressAutoPrint);

	/**
	 * @return the transient suppress-auto-print flag stamped on the given archive via
	 * {@link #setSuppressAutoPrint(I_AD_Archive, boolean)}, or {@code false} when it was never set.
	 */
	boolean isSuppressAutoPrint(I_AD_Archive archive);

	@NonNull
	ArchiveResult archive(@NonNull ArchiveRequest request);

	String getContentType(I_AD_Archive archive);

	byte[] getBinaryData(I_AD_Archive archive);

	InputStream getBinaryDataAsStream(I_AD_Archive archive);

	void setBinaryData(I_AD_Archive archive, byte[] data);

	Optional<I_AD_Archive> getLastArchiveRecord(@NonNull TableRecordReference reference);

	Optional<AdArchive> getLastArchive(@NonNull TableRecordReference reference);

	Optional<Resource> getLastArchiveBinaryData(@NonNull TableRecordReference reference);

	/**
	 * Batch variant of {@link #getLastArchiveRecord(TableRecordReference)}: the newest active archive per given record.
	 *
	 * @return records without an active archive are not in the map
	 */
	ImmutableMap<TableRecordReference, I_AD_Archive> getLastArchiveRecordsByRecordRef(@NonNull Collection<TableRecordReference> recordRefs);

	/**
	 * @return empty if there is no archive with the given ID
	 */
	Optional<I_AD_Archive> getArchiveRecordById(@NonNull ArchiveId archiveId);

	/**
	 * @return IDs without an archive are not in the map
	 */
	ImmutableMap<ArchiveId, I_AD_Archive> getArchiveRecordsByIds(@NonNull Collection<ArchiveId> archiveIds);

	void updatePrintedRecords(ImmutableSet<ArchiveId> ids, UserId userId);
}
