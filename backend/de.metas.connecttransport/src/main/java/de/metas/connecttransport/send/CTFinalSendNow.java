package de.metas.connecttransport.send;

import de.metas.common.util.time.SystemTime;
import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;

/**
 * The two manual sends of a run's tour instance:
 * <ul>
 *     <li>"send final now": sends the final snapshot immediately; offered only while the run has no successful final send
 *     ({@code M_Tour_Instance.CT_FinalSentAt} empty);</li>
 *     <li>"Connect-Transport re-upload": offered once the run has a successful final send, also after the cut-off; refused with
 *     {@link #MSG_ReUploadTourAssigned} once CT assigned a tour of the run and with {@link #MSG_ReUploadPickingStarted} once picking started
 *     for an order of the run; see {@link CTSendService#reUpload}.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class CTFinalSendNow
{
	public static final AdMessageKey MSG_RunAlreadyFinallySent = AdMessageKey.of("de.metas.connecttransport.RunAlreadyFinallySent");
	public static final AdMessageKey MSG_NotACTTourInstance = AdMessageKey.of("de.metas.connecttransport.NotACTTourInstance");
	public static final AdMessageKey MSG_ReUploadNotAllowed = AdMessageKey.of("de.metas.connecttransport.ReUploadNotAllowed");
	/** Connect-Transport takes no file that touches a tour after the start of its planning: the dispatcher confirms that it has not started */
	public static final AdMessageKey MSG_ReUploadPlanningNotConfirmed = AdMessageKey.of("de.metas.connecttransport.ReUploadPlanningNotConfirmed");
	/** {0} = the document numbers of the run's orders for which picking started */
	public static final AdMessageKey MSG_ReUploadPickingStarted = AdMessageKey.of("de.metas.connecttransport.ReUploadPickingStarted");
	/** Connect-Transport assigned a tour of the run (its planning has begun) and takes no file that touches a planned tour */
	public static final AdMessageKey MSG_ReUploadTourAssigned = AdMessageKey.of("de.metas.connecttransport.ReUploadTourAssigned");

	@NonNull private final CTSendService sendService;
	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	/** @return {@code true} if the tour instance belongs to a Connect-Transport run tour (configured in {@link CTTourInstanceRepository#getRunTourSysConfigName}) */
	public boolean isCTTourInstance(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return getTourTypeOrNull(tourInstance) != null;
	}

	/**
	 * @return {@code true} if the tour instance has a Connect-Transport run: it is of a run tour and has a send. "Send final now" needs one;
	 * an instance of a run tour without a send is no run's.
	 */
	public boolean hasRun(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return getRunOrNull(tourInstance) != null;
	}

	/** @return {@code true} while the run has no successful final send; afterwards only the re-upload sends again */
	public boolean isAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return tourInstance.getCT_FinalSentAt() == null;
	}

	public void assertAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		if (!isAllowed(tourInstance))
		{
			throw new AdempiereException(MSG_RunAlreadyFinallySent);
		}
	}

	/**
	 * Re-checks {@link #assertAllowed} and sends the final snapshot of the run now. The send service checks again under the run's lock: a
	 * pending final send may have succeeded in between, then this one is superseded and rejected like here.
	 */
	public CTSendResult sendNow(@NonNull final I_M_Tour_Instance tourInstance)
	{
		assertAllowed(tourInstance);
		final CTSendResult result = sendService.send(toFinalDueSend(tourInstance));
		if (result.isSuperseded())
		{
			throw new AdempiereException(MSG_RunAlreadyFinallySent);
		}
		return result;
	}

	/**
	 * @return {@code true} once the run has a successful final send, as long as its delivery is not over (delivery date today or later, in
	 * the Connect-Transport shipper's org time zone). A past run's open orders are the nightly re-entry's.
	 */
	public boolean isReUploadAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		if (tourInstance.getCT_FinalSentAt() == null)
		{
			return false;
		}
		final CTRun run = getRunOrNull(tourInstance);
		return run != null && !runCalendar.isDeliveryOver(run, SystemTime.asInstant());
	}

	/**
	 * Re-checks {@link #isReUploadAllowed} and re-uploads the run (also re-checked by {@link CTSendService#reUpload} under the run's lock).
	 *
	 * @param reUploadConfirmed the dispatcher's confirmation that the planning of the run's tours in Connect-Transport has not started
	 * @throws AdempiereException {@link #MSG_ReUploadPlanningNotConfirmed} without the confirmation, before anything else is checked
	 */
	public CTSendResult reUpload(@NonNull final I_M_Tour_Instance tourInstance, final boolean reUploadConfirmed)
	{
		if (!reUploadConfirmed)
		{
			throw new AdempiereException(MSG_ReUploadPlanningNotConfirmed);
		}
		if (!isReUploadAllowed(tourInstance))
		{
			throw new AdempiereException(MSG_ReUploadNotAllowed);
		}
		return sendService.reUpload(toFinalDueSend(tourInstance));
	}

	private CTDueSend toFinalDueSend(final I_M_Tour_Instance tourInstance)
	{
		final CTRun run = getRunOrNull(tourInstance);
		if (run == null)
		{
			throw new AdempiereException(MSG_NotACTTourInstance);
		}

		return CTDueSend.builder()
				.runDate(run.getRunDate())
				.deliveryDate(run.getDeliveryDate())
				.tourType(run.getTourType())
				.isFinal(true)
				.slotStart(SystemTime.asInstant())
				.build();
	}

	/**
	 * @return the run of a Connect-Transport tour instance, read from the instance's own sends (its date is the delivery date, not the run
	 * date); {@code null} if the instance is not of a run tour or has no send
	 */
	@Nullable
	private CTRun getRunOrNull(final I_M_Tour_Instance tourInstance)
	{
		if (getTourTypeOrNull(tourInstance) == null)
		{
			return null;
		}
		return tourInstanceRepository.getRunOfTourInstance(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID())).orElse(null);
	}

	@Nullable
	private CTTourType getTourTypeOrNull(final I_M_Tour_Instance tourInstance)
	{
		final TourId tourId = TourId.ofRepoIdOrNull(tourInstance.getM_Tour_ID());
		return tourId != null ? tourInstanceRepository.getRunTourType(tourId).orElse(null) : null;
	}
}
