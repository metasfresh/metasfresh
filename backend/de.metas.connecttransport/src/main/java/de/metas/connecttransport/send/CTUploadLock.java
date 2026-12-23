package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.lock.api.ILock;
import de.metas.lock.api.ILockManager;
import de.metas.lock.api.LockOwner;
import de.metas.lock.exceptions.LockFailedException;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The lock of the upload to Connect-Transport, which takes one file at a time: it makes "no upload awaits its response" and "create and export
 * the next send" one step across all callers (scheduler ticks, manual actions, application instances). The caller holds it from its check until
 * the outcome of its export is stored and then {@link ILock#unlockAll() releases} it. A lock left behind by a crashed instance is cleaned up
 * automatically.
 */
@Component
public class CTUploadLock
{
	@NonNull private final ILockManager lockManager = Services.get(ILockManager.class);

	/** @return the lock; empty if another caller holds it, i.e. an upload is being sent right now */
	@NonNull
	public Optional<ILock> tryLock()
	{
		try
		{
			return Optional.of(lockManager
					.lock()
					.setOwner(LockOwner.newOwner("CTUpload"))
					.setFailIfAlreadyLocked(true)
					.setAutoCleanup(true)
					// not a record: one lock for all uploads
					.addRecord(TableRecordReference.of(I_CT_Send.Table_Name, 0))
					.acquire());
		}
		catch (final LockFailedException e)
		{
			return Optional.empty();
		}
	}
}
