package de.metas.connecttransport.send;

import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import lombok.NonNull;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Optional;

/**
 * Starts the scripted export (outbound process, script, SFTP delivery) of one {@code CT_Send}. Split in two steps because the
 * outbound process must read the <b>committed</b> {@code CT_Send}.
 */
public interface CTExportInvoker
{
	/** Call inside the send transaction: records the export-status row ({@code Pending}) of the {@code CT_Send}; a no-op if no export is configured. */
	void recordPending(@NonNull CTSendId ctSendId);

	/**
	 * Call instead of {@link #export} when the file has no data rows (Connect-Transport rejects such a file): records that the
	 * {@code CT_Send} was not exported ({@code DontSend}), so its {@code Pending} row does not stay open; a no-op if no export is configured.
	 */
	void recordNotExported(@NonNull CTSendId ctSendId);

	/**
	 * Call instead of {@link #export} when the file could not be built: records that the {@code CT_Send} failed before anything was exported
	 * ({@code Invalid} with the reason), so its {@code Pending} row does not stay in flight; a no-op if no export is configured.
	 */
	void recordExportFailed(@NonNull CTSendId ctSendId, @Nullable String errorMsg);

	/**
	 * @return how long the client waits for the response of an upload (the read timeout of the endpoint the export sends to); empty if none is
	 * configured or no export is configured
	 */
	@NonNull
	default Optional<Duration> getUploadResponseTimeout()
	{
		return Optional.empty();
	}

	/** @return the endpoint the export uploads to; empty if no export is configured (then nothing is uploaded) */
	@NonNull
	default Optional<ExternalSystemEndpointId> getUploadEndpointId()
	{
		return Optional.empty();
	}

	/** Call after the send transaction committed. Never throws: a failure is reported in the outcome. */
	@NonNull CTExportOutcome export(@NonNull CTSendId ctSendId);
}
