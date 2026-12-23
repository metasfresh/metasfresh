package de.metas.connecttransport.send;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Whether a run already has its final send. */
@Component
@RequiredArgsConstructor
public class CTFinalSends
{
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTSendRepository sendRepository;

	/**
	 * @return {@code true} if the run has a final {@code CT_Send} that is pending or succeeded, or its tour instance has {@code CT_FinalSentAt}.
	 * A result-unknown final send ({@code U}) counts as sent, and so does a final send Connect-Transport rejected for good
	 * ({@code R}: an HTTP 4xx other than 408 and 429, or any rejection that arrived after the result was declared unknown). Neither another
	 * final send nor an hourly send is due for such a run; any other failed final send ({@code E}) does not count (it is retried).
	 */
	public boolean exists(@NonNull final CTRun run)
	{
		return sendRepository.hasFinalSendPendingOrSucceeded(run.getRunDate(), run.getTourType())
				|| sendRepository.hasFinalSendRejectedWithoutRetry(run.getRunDate(), run.getTourType())
				|| tourInstanceRepository.isFinallySent(run);
	}
}
