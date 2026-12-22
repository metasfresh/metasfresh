package de.metas.handlingunits.snapshot.impl;

/*
 * #%L
 * de.metas.handlingunits.base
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


import com.google.common.collect.ImmutableList;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU_Attribute_Snapshot;
import de.metas.handlingunits.model.I_M_HU_Storage_Snapshot;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.mm.attributes.AttributeId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.snapshot.IHUSnapshotDAO;
import de.metas.handlingunits.snapshot.ISnapshotProducer;
import de.metas.handlingunits.snapshot.ISnapshotRestorer;

/**
 * Repository Tables: M_HU_Snapshot, M_HU_Item_Snapshot, M_HU_Item_Storage_Snapshot, M_HU_Attribute_Snapshot, M_HU_Storage_Snapshot
 * Repository Cluster: HUSnapshotDAO, M_HU_Snapshot_ProducerAndRestorer, M_HU_SnapshotHandler, M_HU_Item_SnapshotHandler, M_HU_Item_Storage_SnapshotHandler, M_HU_Attribute_SnapshotHandler, M_HU_Storage_SnapshotHandler
 */
public class HUSnapshotDAO implements IHUSnapshotDAO
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private final String createSnapshotId()
	{
		return UUID.randomUUID().toString();
	}

	@Override
	public ISnapshotProducer<I_M_HU> createSnapshot()
	{
		final M_HU_Snapshot_ProducerAndRestorer snapshotProducer = new M_HU_Snapshot_ProducerAndRestorer();

		//
		// Create a new Snapshot ID
		final String snapshotId = createSnapshotId();
		snapshotProducer.setSnapshotId(snapshotId);

		return snapshotProducer;
	}

	@Override
	public ISnapshotRestorer<I_M_HU> restoreHUs()
	{
		return new M_HU_Snapshot_ProducerAndRestorer();
	}

	@Override
	public List<I_M_HU_Attribute_Snapshot> retrieveHUAttributeSnapshots(
			@NonNull final Collection<String> snapshotIds,
			@NonNull final Collection<HuId> huIds,
			@NonNull final AttributeId attributeId)
	{
		if (snapshotIds.isEmpty() || huIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL
				.createQueryBuilder(I_M_HU_Attribute_Snapshot.class)
				.addInArrayFilter(I_M_HU_Attribute_Snapshot.COLUMNNAME_Snapshot_UUID, snapshotIds)
				.addInArrayFilter(I_M_HU_Attribute_Snapshot.COLUMNNAME_M_HU_ID, huIds)
				.addEqualsFilter(I_M_HU_Attribute_Snapshot.COLUMNNAME_M_Attribute_ID, attributeId)
				.create()
				.list();
	}

	@Override
	public List<I_M_HU_Storage_Snapshot> retrieveHUStorageSnapshots(
			@NonNull final Collection<String> snapshotIds,
			@NonNull final Collection<HuId> huIds)
	{
		if (snapshotIds.isEmpty() || huIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL
				.createQueryBuilder(I_M_HU_Storage_Snapshot.class)
				.addInArrayFilter(I_M_HU_Storage_Snapshot.COLUMNNAME_Snapshot_UUID, snapshotIds)
				.addInArrayFilter(I_M_HU_Storage_Snapshot.COLUMNNAME_M_HU_ID, huIds)
				.create()
				.list();
	}
}
