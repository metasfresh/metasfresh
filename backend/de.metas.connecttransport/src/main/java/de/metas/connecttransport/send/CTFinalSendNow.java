package de.metas.connecttransport.send;

import de.metas.common.util.time.SystemTime;
import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.time.LocalDate;

/**
 * The two manual sends of a run's tour instance (D24, AC36):
 * <ul>
 *     <li>"send final now": sends the final snapshot immediately; offered only while the run has no successful final send
 *     ({@code M_Tour_Instance.CT_FinalSentAt} empty);</li>
 *     <li>"Connect-Transport re-upload": offered once the run has a successful final send, at any time (also after CT assigned tours and
 *     after picking started); see {@link CTSendService#reUpload}.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class CTFinalSendNow
{
	public static final AdMessageKey MSG_RunAlreadyFinallySent = AdMessageKey.of("de.metas.connecttransport.RunAlreadyFinallySent");

	@NonNull private final CTSendService sendService;
	@NonNull private final CTRunCalendar runCalendar;

	/** @return {@code true} if the tour instance belongs to a Connect-Transport tour (the tour has a {@code CT_TourType}) */
	public boolean isCTTourInstance(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return getTourTypeOrNull(tourInstance) != null;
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

	/** Re-checks {@link #assertAllowed} and sends the final snapshot of the run now. */
	public CTSendResult sendNow(@NonNull final I_M_Tour_Instance tourInstance)
	{
		assertAllowed(tourInstance);
		return sendService.send(toFinalDueSend(tourInstance));
	}

	/** @return {@code true} once the run has a successful final send */
	public boolean isReUploadAllowed(@NonNull final I_M_Tour_Instance tourInstance)
	{
		return tourInstance.getCT_FinalSentAt() != null;
	}

	/** Re-checks {@link #isReUploadAllowed} and re-uploads the run (also re-checked by {@link CTSendService#reUpload} under the run's lock). */
	public CTSendResult reUpload(@NonNull final I_M_Tour_Instance tourInstance)
	{
		if (!isReUploadAllowed(tourInstance))
		{
			throw new AdempiereException("Tour instance " + tourInstance.getM_Tour_Instance_ID() + " has no successful final send yet: nothing to re-upload");
		}
		return sendService.reUpload(toFinalDueSend(tourInstance));
	}

	private CTDueSend toFinalDueSend(final I_M_Tour_Instance tourInstance)
	{
		final CTTourType tourType = getTourTypeOrNull(tourInstance);
		if (tourType == null)
		{
			throw new AdempiereException("Tour instance " + tourInstance.getM_Tour_Instance_ID() + " does not belong to a Connect-Transport tour");
		}

		final LocalDate runDate = TimeUtil.asLocalDate(tourInstance.getDeliveryDate()); // D21: the tour instance is keyed by the run date
		return CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(runCalendar.getDeliveryDate(runDate, tourType))
				.tourType(tourType)
				.isFinal(true)
				.slotStart(SystemTime.asInstant())
				.build();
	}

	@Nullable
	private static CTTourType getTourTypeOrNull(final I_M_Tour_Instance tourInstance)
	{
		final I_M_Tour tour = InterfaceWrapperHelper.load(tourInstance.getM_Tour_ID(), I_M_Tour.class);
		final String code = tour != null ? tour.getCT_TourType() : null;
		return code != null ? CTTourType.ofCode(code) : null;
	}
}
