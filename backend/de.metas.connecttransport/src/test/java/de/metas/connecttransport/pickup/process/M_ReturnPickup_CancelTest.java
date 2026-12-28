package de.metas.connecttransport.pickup.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupCancelService;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupFinalSendRule;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTFinalSends;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.i18n.AdMessageKey;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.organization.OrgId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * "Stornieren" of a return pickup: allowed when open, when sent before the final send, and when sent with the final send but its delivery date
 * passed; refused otherwise.
 */
public class M_ReturnPickup_CancelTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final CTRun RUN = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));

	private OrgId orgId;
	private ReturnPickupRepository repository;
	private CTRunLock runLock;
	private CTFinalSends finalSends;
	private ReturnPickupCancelService service;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);
		repository = Mockito.spy(new ReturnPickupRepository());
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		finalSends = Mockito.mock(CTFinalSends.class);
		service = new ReturnPickupCancelService(repository, runLock, new ReturnPickupFinalSendRule(finalSends));
		SpringContextHolder.registerJUnitBean(service);
		today(RUN_DATE);
	}

	@AfterEach
	public void reset()
	{
		SystemTime.resetTimeSource();
	}

	@Test
	public void open_cancelled()
	{
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.OPEN);

		service.cancel(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
	}

	@Test
	public void sentNotFinal_cancelledKeyCleared()
	{
		final I_M_ReturnPickup pickup = sent(false);

		service.cancel(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(pickup.getCT_StopKey()).as("the next file of its run leaves it out").isNull();
	}

	@Test
	public void finallySent_beforeDeliveryDate_refused()
	{
		final I_M_ReturnPickup pickup = sent(true);
		today(RUN.getDeliveryDate()); // on the delivery date itself the tour may still pick it up

		assertRefused(pickup, ReturnPickupConstants.MSG_ReturnPickupFinallySent);
	}

	@Test
	public void finallySent_afterDeliveryDateNoResult_cancelled()
	{
		final I_M_ReturnPickup pickup = sent(true);
		today(RUN.getDeliveryDate().plusDays(1));

		service.cancel(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(pickup.getCT_StopKey()).isNull();
	}

	/** the pickup's org is far ahead of the system's zone: at 00:30 there it is the day after the delivery date, in the system's zone still the delivery date */
	@Test
	public void finallySent_dayAfterDeliveryDateInOrgZone_cancelled()
	{
		final I_M_ReturnPickup pickup = sent(true);
		final ZoneId farAheadZone = ZoneId.of("Pacific/Auckland");
		pickup.setAD_Org_ID(AdempiereTestHelper.createOrgWithTimeZone(farAheadZone).getRepoId());
		saveRecord(pickup);
		SystemTime.setFixedTimeSource(RUN.getDeliveryDate().plusDays(1).atTime(0, 30).atZone(farAheadZone).withZoneSameInstant(ORG_ZONE));
		assertThat(SystemTime.asLocalDate()).as("the system's date").isEqualTo(RUN.getDeliveryDate());

		service.cancel(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
	}

	/** the final send of its run is pending (or its upload result not yet stored): Connect-Transport may have the file, no later file leaves it out */
	@Test
	public void sentWithPendingFinalSend_beforeDeliveryDate_refused()
	{
		final I_M_ReturnPickup pickup = sent(false);
		Mockito.when(finalSends.exists(RUN)).thenReturn(true);

		assertRefused(pickup, ReturnPickupConstants.MSG_ReturnPickupFinallySent);
	}

	/** a send keyed the open pickup between the decision and the write: the decision is taken again on the new state */
	@Test
	public void keyedMeanwhile_decidedAgain_cancelled()
	{
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.OPEN);
		final boolean[] keyed = { false };
		Mockito.doAnswer(invocation -> {
			if (!keyed[0])
			{
				keyed[0] = true;
				final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
				stored.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
				stored.setCT_StopKey("20261123-N-4711-P-0-55500");
				stored.setCT_RunDate(TimeUtil.asTimestamp(RUN.getRunDate()));
				stored.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN.getDeliveryDate()));
				stored.setCT_TourType(RUN.getTourType().getCode());
				saveRecord(stored);
			}
			return invocation.callRealMethod();
		}).when(repository).markCancelled(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

		service.cancel(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(pickup.getCT_StopKey()).isNull();
	}

	@Test
	public void pickedUpReceivedOrCancelled_refused()
	{
		assertRefused(pickup(ReturnPickupStatus.PICKED_UP), ReturnPickupConstants.MSG_ReturnPickupNotCancellable);
		assertRefused(pickup(ReturnPickupStatus.RECEIVED), ReturnPickupConstants.MSG_ReturnPickupNotCancellable);
		assertRefused(pickup(ReturnPickupStatus.CANCELLED), ReturnPickupConstants.MSG_ReturnPickupNotCancellable);
	}

	@Test
	public void cancel_keyedPickup_takesRunLock()
	{
		final I_M_ReturnPickup pickup = sent(false);

		service.cancel(idOf(pickup));

		@SuppressWarnings("unchecked") final ArgumentCaptor<Supplier<I_M_ReturnPickup>> reader = ArgumentCaptor.forClass(Supplier.class);
		@SuppressWarnings("unchecked") final ArgumentCaptor<Function<I_M_ReturnPickup, Collection<CTRun>>> runsOf = ArgumentCaptor.forClass(Function.class);
		Mockito.verify(runLock).readUnderRunLocksOfRuns(reader.capture(), runsOf.capture());
		assertThat(runsOf.getValue().apply(reader.getValue().get())).as("the run the pickup is keyed to").containsExactly(RUN);
		// the decision is taken on the state read under the lock, and the write is the compare-and-set on the stored row
		Mockito.verify(repository).markCancelled(idOf(pickup), ReturnPickupStatus.SENT, RUN);
	}

	/** CT reported it picked up after the cancel read the pickup: the cancel is refused and does not overwrite the new status */
	@Test
	public void statusChangedMeanwhile_refusedNotOverwritten()
	{
		final I_M_ReturnPickup pickup = sent(false);
		Mockito.doAnswer(invocation -> {
			final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
			stored.setReturnPickupStatus(ReturnPickupStatus.PICKED_UP.getCode());
			saveRecord(stored);
			return invocation.callRealMethod();
		}).when(repository).markCancelled(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

		assertThatThrownBy(() -> service.cancel(idOf(pickup)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotCancellable.toAD_Message());

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
	}

	@Test
	public void precondition_offeredForOpenAndSentOnly()
	{
		assertThat(preconditionFor(pickup(ReturnPickupStatus.OPEN)).isAccepted()).isTrue();
		assertThat(preconditionFor(sent(true)).isAccepted()).isTrue();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.PICKED_UP)).isAccepted()).isFalse();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.RECEIVED)).isAccepted()).isFalse();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.CANCELLED)).isAccepted()).isFalse();
	}

	private static ProcessPreconditionsResolution preconditionFor(final I_M_ReturnPickup pickup)
	{
		final IProcessPreconditionsContext context = Mockito.mock(IProcessPreconditionsContext.class);
		Mockito.when(context.isNoSelection()).thenReturn(false);
		Mockito.when(context.isSingleSelection()).thenReturn(true);
		Mockito.when(context.getSelectedModel(I_M_ReturnPickup.class)).thenReturn(pickup);
		return new M_ReturnPickup_Cancel().checkPreconditionsApplicable(context);
	}

	private void assertRefused(final I_M_ReturnPickup pickup, final AdMessageKey expectedMessage)
	{
		final String statusBefore = pickup.getReturnPickupStatus();
		assertThatThrownBy(() -> service.cancel(idOf(pickup)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(expectedMessage.toAD_Message());
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(statusBefore);
	}

	private I_M_ReturnPickup pickup(final ReturnPickupStatus status)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setAD_Org_ID(orgId.getRepoId());
		pickup.setQty(BigDecimal.ONE);
		pickup.setReturnPickupStatus(status.getCode());
		saveRecord(pickup);
		return pickup;
	}

	private I_M_ReturnPickup sent(final boolean finallySent)
	{
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.SENT);
		pickup.setCT_StopKey("20261123-N-4711-P-0-55500");
		pickup.setCT_RunDate(TimeUtil.asTimestamp(RUN.getRunDate()));
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN.getDeliveryDate()));
		pickup.setCT_TourType(RUN.getTourType().getCode());
		pickup.setIsCT_FinalSent(finallySent);
		saveRecord(pickup);
		return pickup;
	}

	private static void today(final LocalDate date)
	{
		SystemTime.setFixedTimeSource(date.atTime(10, 0).atZone(ORG_ZONE));
	}

	private static ReturnPickupId idOf(final I_M_ReturnPickup pickup)
	{
		return ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID());
	}
}
