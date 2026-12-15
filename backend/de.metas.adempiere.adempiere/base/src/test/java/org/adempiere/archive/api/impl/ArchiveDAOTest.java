/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2026 metas GmbH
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

package org.adempiere.archive.api.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.process.AdProcessId;
import org.adempiere.archive.ArchiveId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.adempiere.model.InterfaceWrapperHelper.setValue;
import static org.assertj.core.api.Assertions.assertThat;

class ArchiveDAOTest
{
	private static final AdProcessId PROCESS_1 = AdProcessId.ofRepoId(101);
	private static final AdProcessId PROCESS_2 = AdProcessId.ofRepoId(102);

	private ArchiveDAO archiveDAO;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		archiveDAO = new ArchiveDAO();
	}

	private static TableRecordReference newRecordRef()
	{
		final I_C_BPartner record = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		InterfaceWrapperHelper.saveRecord(record);
		return TableRecordReference.of(record);
	}

	private static void createArchive(final TableRecordReference recordRef, final AdProcessId processId, final boolean active)
	{
		final I_AD_Archive archive = InterfaceWrapperHelper.newInstance(I_AD_Archive.class);
		archive.setAD_Table_ID(recordRef.getAD_Table_ID());
		archive.setRecord_ID(recordRef.getRecord_ID());
		archive.setAD_Process_ID(processId.getRepoId());
		archive.setIsActive(active);
		InterfaceWrapperHelper.saveRecord(archive);
	}

	@Test
	void countArchives_countsActiveArchivesOfTheRecordOnly_optionallyOfOneProcess()
	{
		final TableRecordReference record = newRecordRef();
		final TableRecordReference otherRecord = newRecordRef();
		createArchive(record, PROCESS_1, true);
		createArchive(record, PROCESS_1, true);
		createArchive(record, PROCESS_2, true);
		createArchive(record, PROCESS_1, false);
		createArchive(otherRecord, PROCESS_1, true);

		assertThat(archiveDAO.countArchives(record, null)).isEqualTo(3);
		assertThat(archiveDAO.countArchives(record, PROCESS_1)).isEqualTo(2);
		assertThat(archiveDAO.countArchives(record, PROCESS_2)).isEqualTo(1);
		assertThat(archiveDAO.countArchives(otherRecord, PROCESS_2)).isZero();
	}

	private I_AD_Archive archive(final TableRecordReference recordRef, final String created, final boolean isActive)
	{
		final I_AD_Archive archive = newInstance(I_AD_Archive.class);
		archive.setAD_Table_ID(recordRef.getAD_Table_ID());
		archive.setRecord_ID(recordRef.getRecord_ID());
		archive.setIsActive(isActive);
		saveRecord(archive);
		// set after the first save, so the save does not overwrite it
		setValue(archive, I_AD_Archive.COLUMNNAME_Created, Timestamp.from(Instant.parse(created)));
		saveRecord(archive);
		return archive;
	}

	@Nested
	class RetrieveLastArchivesByRecordRef
	{
		@Test
		void newestActivePerRecord_recordsWithoutArchiveAbsent()
		{
			final TableRecordReference order1 = TableRecordReference.of(I_C_Order.Table_Name, 1);
			final TableRecordReference order2 = TableRecordReference.of(I_C_Order.Table_Name, 2);
			final TableRecordReference invoice1 = TableRecordReference.of(I_C_Invoice.Table_Name, 1);
			final TableRecordReference orderWithoutArchive = TableRecordReference.of(I_C_Order.Table_Name, 3);
			final TableRecordReference notAsked = TableRecordReference.of(I_C_Order.Table_Name, 4);

			archive(order1, "2026-01-01T10:00:00Z", true);
			final I_AD_Archive order1Newest = archive(order1, "2026-01-02T10:00:00Z", true);
			archive(order1, "2026-01-03T10:00:00Z", false); // inactive: never the last archive
			final I_AD_Archive order2Only = archive(order2, "2026-01-01T10:00:00Z", true);
			final I_AD_Archive invoice1Only = archive(invoice1, "2026-01-01T10:00:00Z", true);
			archive(notAsked, "2026-01-05T10:00:00Z", true);

			final ImmutableMap<TableRecordReference, I_AD_Archive> result = archiveDAO.retrieveLastArchivesByRecordRef(
					ImmutableList.of(order1, order2, invoice1, orderWithoutArchive));

			assertThat(result).containsOnlyKeys(order1, order2, invoice1);
			assertThat(result.get(order1).getAD_Archive_ID()).isEqualTo(order1Newest.getAD_Archive_ID());
			assertThat(result.get(order2).getAD_Archive_ID()).isEqualTo(order2Only.getAD_Archive_ID());
			assertThat(result.get(invoice1).getAD_Archive_ID()).isEqualTo(invoice1Only.getAD_Archive_ID());
		}

		@Test
		void sameCreated_higherIdWins()
		{
			final TableRecordReference order1 = TableRecordReference.of(I_C_Order.Table_Name, 1);
			archive(order1, "2026-01-01T10:00:00Z", true);
			final I_AD_Archive second = archive(order1, "2026-01-01T10:00:00Z", true);

			final ImmutableMap<TableRecordReference, I_AD_Archive> result = archiveDAO.retrieveLastArchivesByRecordRef(ImmutableList.of(order1));

			assertThat(result.get(order1).getAD_Archive_ID()).isEqualTo(second.getAD_Archive_ID());
		}

		@Test
		void emptyInput()
		{
			assertThat(archiveDAO.retrieveLastArchivesByRecordRef(ImmutableList.of())).isEmpty();
		}
	}

	@Test
	void retrieveArchivesByIds_unknownIdsAbsent()
	{
		final I_AD_Archive archive1 = archive(TableRecordReference.of(I_C_Order.Table_Name, 1), "2026-01-01T10:00:00Z", true);
		final I_AD_Archive archive2 = archive(TableRecordReference.of(I_C_Order.Table_Name, 2), "2026-01-01T10:00:00Z", false);
		final ArchiveId archiveId1 = ArchiveId.ofRepoId(archive1.getAD_Archive_ID());
		final ArchiveId archiveId2 = ArchiveId.ofRepoId(archive2.getAD_Archive_ID());

		final ImmutableMap<ArchiveId, I_AD_Archive> result = archiveDAO.retrieveArchivesByIds(ImmutableList.of(archiveId1, archiveId2, ArchiveId.ofRepoId(999999)));

		assertThat(result).containsOnlyKeys(archiveId1, archiveId2);
	}
}
