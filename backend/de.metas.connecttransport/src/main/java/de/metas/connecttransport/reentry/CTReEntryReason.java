package de.metas.connecttransport.reentry;

/**
 * Why delivery plannings re-enter Connect-Transport (every re-entry).
 */
public enum CTReEntryReason
{
	/** Connect-Transport reported the stop cancelled. */
	CT_CANCELLED(true, true),
	/** Connect-Transport reported the stop failed. */
	CT_FAILED(true, true),
	/** A back-office user released the order from the Connect-Transport tour. */
	BACKOFFICE_RELEASE(true, true),
	/** The nightly re-entry of open orders of past runs: the order stays locked. */
	NIGHTLY(false, false);

	private final boolean releasesLock;
	private final boolean leavesTheRun;

	CTReEntryReason(final boolean releasesLock, final boolean leavesTheRun)
	{
		this.releasesLock = releasesLock;
		this.leavesTheRun = leavesTheRun;
	}

	/**
	 * @return {@code true} if the order leaves its run for good: no later send of that run (hourly, final, re-upload) carries it ({@code CT_ReEntryFromRunDate}); it goes
	 * with the next delivery day's run. The nightly re-entry concerns runs whose delivery is over, and the re-upload is offered only while
	 * the delivery of the run is not over ({@code CTFinalSendNow#isReUploadAllowed}), so no re-upload follows it.
	 */
	public boolean isLeavesTheRun()
	{
		return leavesTheRun;
	}

	/** @return {@code true} if the re-entry turns {@code M_ShipmentSchedule.IsCT_Locked} off */
	public boolean isReleasesLock()
	{
		return releasesLock;
	}
}
