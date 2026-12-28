package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import lombok.Builder;
import lombok.NonNull;
import org.mockito.Mockito;

/**
 * Builds {@link CTUploadResultService} and {@link CTSendService} for unit tests: the collaborators a test sets, the real (POJO-backed)
 * repositories for all others, and mocks for the selector, the planning ensurer and the export invoker unless set.
 */
@Builder
public class CTSendTestServices
{
	@NonNull private final CTNotifier notifier;
	@Builder.Default @NonNull private final CTExportInvoker invoker = Mockito.mock(CTExportInvoker.class);
	@Builder.Default @NonNull private final CTScheduleSelector selector = Mockito.mock(CTScheduleSelector.class);
	@Builder.Default @NonNull private final CTPlanningEnsurer planningEnsurer = Mockito.mock(CTPlanningEnsurer.class);
	@Builder.Default @NonNull private final CTRunLock runLock = new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository());
	@Builder.Default @NonNull private final CTSendRepository sendRepository = new CTSendRepository();
	@Builder.Default @NonNull private final CTInvoiceEmailSource invoiceEmailSource = bpartnerIds -> ImmutableMap.of();
	@Builder.Default @NonNull private final ReturnPickupRepository returnPickupRepository = new ReturnPickupRepository();

	public CTUploadResultService newUploadResultService()
	{
		return new CTUploadResultService(invoker, notifier, new CTTourInstanceRepository(), runLock, CTMasterDataLoader.newInstanceForUnitTesting(), sendRepository, new CTDeliveryPlanningRepository(), returnPickupRepository);
	}

	public CTSendService newSendService()
	{
		return newSendService(newUploadResultService());
	}

	public CTSendService newSendService(@NonNull final CTUploadResultService uploadResults)
	{
		return new CTSendService(
				selector,
				planningEnsurer,
				invoker,
				notifier,
				new CTStopJsonMapper(CTMasterDataLoader.newInstanceForUnitTesting(), invoiceEmailSource),
				new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()),
				new CTTourInstanceRepository(),
				runLock,
				CTMasterDataLoader.newInstanceForUnitTesting(),
				sendRepository,
				new CTDeliveryPlanningRepository(),
				new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()),
				new CTStopBuilder(),
				new CTUploadLock(),
				uploadResults,
				new CTRunTours(new CTDeliveryPlanningRepository(), new CTTourRepository()),
				new CTPickupSelector(returnPickupRepository, CTMasterDataLoader.newInstanceForUnitTesting()),
				returnPickupRepository);
	}
}
