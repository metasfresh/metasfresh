package de.metas.connecttransport.result;

/** Whether a file found in the carrier's feedback folders belongs to orders metasfresh sent. */
public enum CTFileVerdict
{
	/** Processed and deleted on the server by the caller. */
	OWN,
	/** Left untouched on the server. */
	FOREIGN
}
