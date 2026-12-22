package de.metas.connecttransport.send;

import lombok.Getter;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

/**
 * A run cannot be sent because its delivery date already belongs to another run: the other run's tour instance is keyed by that date.
 * This happens when a non-business day is removed after a day run's first send, so two day runs compute the same delivery date.
 */
@Getter
public class CTRunDeliveryDateTakenException extends AdempiereException
{
	private final CTRun run;
	private final CTRun otherRun;

	public CTRunDeliveryDateTakenException(@NonNull final CTRun run, @NonNull final CTRun otherRun)
	{
		super(CTTourInstanceRepository.MSG_RunDeliveryDateTaken,
				run.getRunDate() + " " + run.getTourType().getCode(),
				run.getDeliveryDate().toString(),
				otherRun.getRunDate().toString());
		this.run = run;
		this.otherRun = otherRun;
	}
}
