package de.metas.connecttransport.send;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Whether a run (run date and tour type) already has its final send. */
@Component
@RequiredArgsConstructor
public class CTFinalSends
{
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTSendRepository sendRepository;

	/**
	 * @return {@code true} if the run has a final {@code CT_Send} that is pending or succeeded, or its tour instance has {@code CT_FinalSentAt}.
	 * A result-unknown final send ({@code U}) counts as sent, and so does a final send Connect-Transport rejected for good (HTTP 4xx). Neither another
	 * final send nor an hourly send is due for such a run; any other failed final send ({@code E}) does not count (it is retried).
	 */
	public boolean exists(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return sendRepository.hasFinalSendPendingOrSucceeded(runDate, tourType)
				|| sendRepository.hasFinalSendRejectedWithoutRetry(runDate, tourType)
				|| tourInstanceRepository.isFinallySent(runDate, tourType);
	}
}
