package de.metas.connecttransport.send;

import lombok.Value;

/** Outcome of {@link CTSendService#sendInOneFile}: the sends of one upload file. */
@Value
public class CTFileSendResult
{
	/** sends that were created and went into the file (a superseded send is not counted) */
	int sendCount;
	/** due sends whose send could not be created; the other runs still went into the file */
	int failedCount;
}
