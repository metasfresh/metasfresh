package de.metas.handlingunits.snapshot;

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU_Attribute_Snapshot;
import de.metas.handlingunits.model.I_M_HU_Storage_Snapshot;
import lombok.NonNull;
import org.adempiere.mm.attributes.AttributeId;
import java.util.Collection;
import java.util.List;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.util.ISingletonService;

public interface IHUSnapshotDAO extends ISingletonService
{
	/**
	 * Start creating snapshots from {@link I_M_HU}s.
	 * 
	 * @return {@link I_M_HU} snapshots producer
	 */
	ISnapshotProducer<I_M_HU> createSnapshot();

	/**
	 * Restore {@link I_M_HU}s from snapshots.
	 * 
	 * @return {@link I_M_HU} from snapshots restorer.
	 */
	ISnapshotRestorer<I_M_HU> restoreHUs();

	/**
	 * @return the snapshot records of the given attribute, of the given HUs, taken under any of the given snapshot IDs; inactive ones included
	 */
	List<I_M_HU_Attribute_Snapshot> retrieveHUAttributeSnapshots(
			@NonNull Collection<String> snapshotIds,
			@NonNull Collection<HuId> huIds,
			@NonNull AttributeId attributeId);

	/**
	 * @return the storage snapshot records of the given HUs, taken under any of the given snapshot IDs; inactive ones included
	 */
	List<I_M_HU_Storage_Snapshot> retrieveHUStorageSnapshots(
			@NonNull Collection<String> snapshotIds,
			@NonNull Collection<HuId> huIds);
}
