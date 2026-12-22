package de.metas.connecttransport.notify;

import de.metas.i18n.AdMessageKey;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What Connect-Transport changed for an order after picking had started for it. */
@RequiredArgsConstructor
public enum CTLateChange
{
	/** the stop was moved to another tour; the detail is the reference of the new tour */
	REPOINTED("moved to another tour", AdMessageKey.of("de.metas.connecttransport.OrderRepointedAfterPickingStarted")),
	/** the stop was cancelled or reported not delivered, the order is planned again; the detail is the result code and its text */
	CANCELLED("cancelled, planned again", AdMessageKey.of("de.metas.connecttransport.OrderCancelledAfterPickingStarted"));

	/** English wording for the {@code AD_Issue} text */
	@Getter private final String issueText;
	/** the translated notification: {0} = order number, {1} = detail */
	@Getter private final AdMessageKey message;
}
