package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * What the {@code CT_SendIfDue} scheduler does at every tick: for every Connect-Transport shipper, checks the final-send deadline, reports a shipper without order cut-off time
 * ({@link CTUnscheduledShipperMonitor}), reports a tour type without configured run tour ({@link CTRunTourConfigMonitor}) and
 * collects the sends that are due at the given time; then sends all of them in one upload file ({@link CTSendService#sendInOneFile}). A
 * failure of one shipper (its due sends cannot be determined, its deadline check fails) or of one send is logged and counted; the other
 * shippers and sends still go out.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTSendScheduler
{
	@NonNull private final ShipperRepository shipperRepository;
	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTSendService sendService;
	@NonNull private final CTFinalSendDeadlineMonitor deadlineMonitor;
	@NonNull private final CTUnscheduledShipperMonitor unscheduledShipperMonitor;
	@NonNull private final CTRunTourConfigMonitor runTourConfigMonitor;
	@NonNull private final CTUploadResultService uploadResults;

	public CTSendDueResult sendDue(@NonNull final Instant now)
	{
		// an upload that got no answer within the read timeout is a result-unknown send, whether or not anything is due now
		try
		{
			uploadResults.markExpiredUploadsResultUnknown();
		}
		catch (final Exception ex)
		{
			log.error("Failed to resolve the uploads without an answer; continuing", ex);
		}

		final ImmutableList<ShipperId> shipperIds = shipperRepository.getActiveShipperIdsByGateway(CTShipperGateway.ID);

		final List<CTDueSend> dueSends = new ArrayList<>();
		int failedCount = 0;
		for (final ShipperId shipperId : shipperIds)
		{
			try
			{
				dueSends.addAll(runCalendar.getDueSends(now, shipperId));
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to determine the due sends of shipperId={}; continuing with the next shipper", shipperId.getRepoId(), ex);
				continue;
			}

			try
			{
				deadlineMonitor.notifyIfDeadlinePassed(shipperId, now);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to check the final-send deadline of shipperId={}; continuing", shipperId.getRepoId(), ex);
			}

			try
			{
				unscheduledShipperMonitor.notifyIfNotScheduled(shipperId, now);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to check whether shipperId={} is scheduled; continuing", shipperId.getRepoId(), ex);
			}

			try
			{
				runTourConfigMonitor.notifyIfRunTourNotConfigured(shipperId, now);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to check the run tour configuration for shipperId={}; continuing", shipperId.getRepoId(), ex);
			}
		}

		if (dueSends.isEmpty())
		{
			return new CTSendDueResult(shipperIds.size(), 0, failedCount);
		}

		final CTFileSendResult fileResult = sendService.sendInOneFile(dueSends);
		return new CTSendDueResult(shipperIds.size(), fileResult.getSendCount(), failedCount + fileResult.getFailedCount());
	}
}
