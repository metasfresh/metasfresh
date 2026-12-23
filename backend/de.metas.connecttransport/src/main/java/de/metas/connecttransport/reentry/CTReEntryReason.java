package de.metas.connecttransport.reentry;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Why delivery plannings re-enter Connect-Transport (every re-entry).
 */
@RequiredArgsConstructor
@Getter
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

	/** the re-entry turns {@code M_ShipmentSchedule.IsDeliveryDataLocked} off */
	private final boolean isReleasingLock;

	/**
	 * the order leaves its run for good ({@code CT_ReEntryFromRunDate}): no later send of that run carries it, the next delivery day's run does.
	 * Not for the nightly re-entry: its runs' delivery is over, so no re-upload follows.
	 */
	private final boolean isLeavingRun;
}
