package de.metas.connecttransport.result;

import lombok.NonNull;

/** Attaches a proof-of-delivery PDF to the stops it belongs to. Implementations must be idempotent. */
public interface CTPodAttacher
{
	/** @param fileName the file name as the carrier wrote it ({@code A_}/{@code Z_} + stop key + {@code .pdf}) */
	void attach(@NonNull String fileName, @NonNull byte[] content);
}
