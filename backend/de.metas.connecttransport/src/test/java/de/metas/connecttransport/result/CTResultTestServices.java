package de.metas.connecttransport.result;

import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.send.CTRunTours;
import de.metas.attachments.AttachmentEntryService;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.compiere.model.I_AD_Issue;

import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/** The feedback side for unit tests of other parts: a real applier on the POJO-backed repositories, and results that wait for their PDF. */
@UtilityClass
public class CTResultTestServices
{
	/**
	 * A real applier: the given collaborators, the real repositories for all others. Registers the language of the delivery note, which applying a result needs;
	 * call it after {@code AdempiereTestHelper#init}.
	 */
	public static CTEventApplierImpl newApplier(
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTNotifier notifier)
	{
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		final AttachmentEntryService attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		return new CTEventApplierImpl(
				planningRepository,
				new CTReEntryService(runLock, planningRepository, new CTRunTours(planningRepository, new CTTourRepository())),
				runLock,
				notifier,
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				new CTPendingResultRepository(),
				podAttachments,
				new CTIssueReporter(),
				new CTShipmentAttachmentService(attachmentService, podAttachments, planningRepository, runLock, new CTIssueReporter()),
				new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()),
				new CTSendRepository(),
				new ReturnPickupRepository());
	}

	/** A green result of the stop (customer side, code 29999) that names its PDF and waits for it, as the applier parks it. */
	public static I_CT_PendingResult waitingFinish(@NonNull final String stopKey, final long eventTimestamp)
	{
		new CTPendingResultRepository().addIfMissing(
				JsonCTEvent.builder()
						.eventType(CTEventType.ORDER_FINISHED.getCode())
						.eventTimestamp(eventTimestamp)
						.orderKey(stopKey)
						.side("Z")
						.resultCode("29999")
						.resultText("")
						.pdfFileName("Z_" + stopKey + ".pdf")
						.build(),
				new Timestamp(eventTimestamp));
		return new CTPendingResultRepository().getOpenByStopKey(stopKey).get(0);
	}

	/** A waiting result of the stop whose payload cannot be read. */
	public static I_CT_PendingResult unreadableWaitingFinish(@NonNull final String stopKey, final long eventTimestamp)
	{
		final I_CT_PendingResult row = newInstance(I_CT_PendingResult.class);
		row.setCT_StopKey(stopKey.toUpperCase(Locale.ROOT));
		row.setEventTimestamp(new Timestamp(eventTimestamp));
		row.setEventPayload("{not json");
		row.setReceivedAt(new Timestamp(eventTimestamp));
		saveRecord(row);
		return row;
	}

	public static List<I_AD_Issue> issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class);
	}
}
