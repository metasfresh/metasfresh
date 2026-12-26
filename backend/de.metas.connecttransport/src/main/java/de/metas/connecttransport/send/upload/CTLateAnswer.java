package de.metas.connecttransport.send.upload;

import de.metas.i18n.AdMessageKey;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/** What the answer of Connect-Transport says, when it arrives after the send was declared result unknown; picks the notice the dispatcher gets */
@RequiredArgsConstructor
public enum CTLateAnswer
{
	/** The file was imported */
	IMPORTED(AdMessageKey.of("de.metas.connecttransport.UploadLateImported")),

	/** The file was imported except the failing steps */
	PARTLY_IMPORTED(AdMessageKey.of("de.metas.connecttransport.UploadLatePartlyImported")),

	/** Nothing was imported; the final send of the run is locked as sent, so the run can be re-uploaded */
	REJECTED_RUN_LOCKED(AdMessageKey.of("de.metas.connecttransport.UploadLateRejectedRunLocked")),

	/** Nothing was imported; an hourly send locks nothing, the next hourly file carries the orders again */
	REJECTED_NOT_LOCKED(AdMessageKey.of("de.metas.connecttransport.UploadLateRejectedNotLocked")),
	;

	/** The notice the dispatcher gets: {0} = the send; for a partly imported file {1} = the failed orders, {2} = the failed tours; for a rejection {1} = its HTTP status and reason; the run of the file is the last parameter */
	@Getter
	@NonNull private final AdMessageKey noticeMessage;
}
