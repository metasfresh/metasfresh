package de.metas.connecttransport.reentry;

/**
 * Why delivery plannings re-enter Connect-Transport (DESIGN 6 "every re-entry").
 */
public enum CTReEntryReason
{
	/** Connect-Transport reported the stop cancelled. */
	CT_CANCELLED(true),
	/** Connect-Transport reported the stop failed. */
	CT_FAILED(true),
	/** A back-office user released the order from the Connect-Transport tour. */
	BACKOFFICE_RELEASE(true),
	/** The nightly re-entry of open orders of past runs (D27): the order stays locked. */
	NIGHTLY(false);

	private final boolean releasesLock;

	CTReEntryReason(final boolean releasesLock)
	{
		this.releasesLock = releasesLock;
	}

	/** @return {@code true} if the re-entry turns {@code M_ShipmentSchedule.IsCT_Locked} off */
	public boolean isReleasesLock()
	{
		return releasesLock;
	}
}
