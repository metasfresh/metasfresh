package de.metas.connecttransport.send;

import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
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
 * The lock of the upload to a Connect-Transport endpoint, which takes one file at a time: it makes "no upload awaits its response" and "create
 * and export the next send" one step across all callers (scheduler ticks, manual actions, application instances). It locks the
 * {@code ExternalSystem_Endpoint} record the upload goes to. The caller holds it from its check until the outcome of its export is stored and
 * then {@link ILock#unlockAll() releases} it. A lock left behind by a crashed instance stays until the startup housekeeping ({@code ClearLocks})
 * of the next server start removes it; until then, uploads to that endpoint are skipped (scheduler) or refused (manual actions).
 */
@Component
public class CTUploadLock
{
	@NonNull private final ILockManager lockManager = Services.get(ILockManager.class);

	/** @return the lock; empty if another caller holds it, i.e. an upload to the endpoint is being sent right now */
	@NonNull
	public Optional<ILock> tryLock(@NonNull final ExternalSystemEndpointId endpointId)
	{
		try
		{
			return Optional.of(lockManager
					.lock()
					.setOwner(LockOwner.newOwner("CTUpload"))
					.setFailIfAlreadyLocked(true)
					.setAutoCleanup(true)
					.addRecord(TableRecordReference.of(I_ExternalSystem_Endpoint.Table_Name, endpointId))
					.acquire());
		}
		catch (final LockFailedException e)
		{
			// another caller holds the lock: that is the answer, not an error
			return Optional.empty();
		}
	}
}
