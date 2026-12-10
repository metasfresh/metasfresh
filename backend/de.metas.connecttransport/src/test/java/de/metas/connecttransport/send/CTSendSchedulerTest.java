package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Shipper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The loop of the {@code CT_SendIfDue} scheduler: per Connect-Transport shipper, the deadline check and every due send. A failure of one
 * shipper or one send is counted and logged; the other shippers and sends still go out.
 */
public class CTSendSchedulerTest
{
	private static final Instant NOW = Instant.parse("2026-11-23T10:30:00Z");

	private CTRunCalendar calendar;
	private CTSendService sendService;
	private CTFinalSendDeadlineMonitor deadlineMonitor;
	private CTSendScheduler scheduler;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		calendar = Mockito.mock(CTRunCalendar.class);
		sendService = Mockito.mock(CTSendService.class);
		deadlineMonitor = Mockito.mock(CTFinalSendDeadlineMonitor.class);
		scheduler = new CTSendScheduler(new ShipperRepository(), calendar, sendService, deadlineMonitor);
	}

	@Test
	public void sendsTheDueSendsOfEveryCTShipper_atTheGivenTime_skipsOtherShippers()
	{
		final ShipperId first = shipper(true);
		final ShipperId second = shipper(true);
		shipper(false);
		final CTDueSend firstSend = dueSend(CTTourType.NIGHT);
		final CTDueSend secondSend = dueSend(CTTourType.DAY);
		Mockito.when(calendar.getDueSends(NOW, first)).thenReturn(ImmutableList.of(firstSend));
		Mockito.when(calendar.getDueSends(NOW, second)).thenReturn(ImmutableList.of(secondSend));
		Mockito.when(sendService.send(Mockito.any())).thenReturn(new CTSendResult(CTSendId.ofRepoId(1), new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of())));

		final CTSendDueResult result = scheduler.sendDue(NOW);

		Mockito.verify(sendService).send(firstSend);
		Mockito.verify(sendService).send(secondSend);
		Mockito.verify(deadlineMonitor).notifyIfDeadlinePassed(first, NOW);
		Mockito.verify(deadlineMonitor).notifyIfDeadlinePassed(second, NOW);
		assertThat(result).isEqualTo(new CTSendDueResult(2, 2, 0));
	}

	@Test
	public void supersededSend_isNotCounted()
	{
		final ShipperId shipperId = shipper(true);
		final CTDueSend hourly = dueSend(CTTourType.NIGHT);
		Mockito.when(calendar.getDueSends(NOW, shipperId)).thenReturn(ImmutableList.of(hourly));
		Mockito.when(sendService.send(hourly)).thenReturn(CTSendResult.superseded());

		assertThat(scheduler.sendDue(NOW).getSummary()).isEqualTo("Shippers: 1, sends succeeded: 0, failed: 0");
	}

	@Test
	public void failingShipper_doesNotStopTheOthers()
	{
		final ShipperId broken = shipper(true);
		final ShipperId fine = shipper(true);
		final CTDueSend fineSend = dueSend(CTTourType.NIGHT);
		Mockito.when(calendar.getDueSends(NOW, broken)).thenThrow(new RuntimeException("no org time zone"));
		Mockito.when(calendar.getDueSends(NOW, fine)).thenReturn(ImmutableList.of(fineSend));
		Mockito.when(sendService.send(fineSend)).thenReturn(new CTSendResult(CTSendId.ofRepoId(1), new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of())));

		final CTSendDueResult result = scheduler.sendDue(NOW);

		Mockito.verify(sendService).send(fineSend);
		Mockito.verify(deadlineMonitor, Mockito.never()).notifyIfDeadlinePassed(Mockito.eq(broken), Mockito.any());
		assertThat(result).isEqualTo(new CTSendDueResult(2, 1, 1));
	}

	@Test
	public void failingSendOrDeadlineCheck_doesNotStopTheOtherSends()
	{
		final ShipperId shipperId = shipper(true);
		final CTDueSend failing = dueSend(CTTourType.NIGHT);
		final CTDueSend fine = dueSend(CTTourType.DAY);
		Mockito.when(calendar.getDueSends(NOW, shipperId)).thenReturn(ImmutableList.of(failing, fine));
		Mockito.doThrow(new RuntimeException("deadline check failed")).when(deadlineMonitor).notifyIfDeadlinePassed(shipperId, NOW);
		Mockito.when(sendService.send(failing)).thenThrow(new RuntimeException("no M_Tour"));
		Mockito.when(sendService.send(fine)).thenReturn(new CTSendResult(CTSendId.ofRepoId(1), new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of())));

		final CTSendDueResult result = scheduler.sendDue(NOW);

		Mockito.verify(sendService).send(fine);
		assertThat(result).isEqualTo(new CTSendDueResult(1, 1, 2));
	}

	private static ShipperId shipper(final boolean ctEnabled)
	{
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setIsCT_Enabled(ctEnabled);
		saveRecord(shipper);
		return ShipperId.ofRepoId(shipper.getM_Shipper_ID());
	}

	private static CTDueSend dueSend(final CTTourType tourType)
	{
		return CTDueSend.builder()
				.runDate(LocalDate.of(2026, 11, 23))
				.deliveryDate(LocalDate.of(2026, 11, 24))
				.tourType(tourType)
				.isFinal(false)
				.slotStart(NOW)
				.build();
	}
}
