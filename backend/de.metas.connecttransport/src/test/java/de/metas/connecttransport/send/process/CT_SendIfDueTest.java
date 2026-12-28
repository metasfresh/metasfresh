package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTShipperGateway;
import com.google.common.collect.ImmutableList;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTFileSendResult;
import de.metas.connecttransport.send.CTFinalSendDeadlineMonitor;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTRunTourConfigMonitor;
import de.metas.connecttransport.send.CTSendScheduler;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.send.CTUnscheduledShipperMonitor;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.impl.PlainMsgBL;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Shipper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CT_SendIfDueTest
{
	@Test
	public void doIt_countsOnlySendsThatWereCreated_notSkippedOnes()
	{
		AdempiereTestHelper.get().init();
		Services.registerService(IMsgBL.class, new PlainMsgBL()); // renders an AD_Message as "key - param, param, ..."
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setShipperGateway(CTShipperGateway.ID.toJson());
		saveRecord(shipper);

		final CTDueSend hourly = dueSend(false);
		final CTDueSend finalSend = dueSend(true);
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		Mockito.when(calendar.getDueSends(Mockito.any(), Mockito.any())).thenReturn(ImmutableList.of(hourly, finalSend));
		final CTSendService sendService = Mockito.mock(CTSendService.class);
		// the slot's sends go out in one file: the hourly send is superseded, the final one is created
		Mockito.when(sendService.sendInOneFile(ImmutableList.of(hourly, finalSend))).thenReturn(new CTFileSendResult(1, 0));
		SpringContextHolder.registerJUnitBean(CTSendScheduler.class, new CTSendScheduler(new ShipperRepository(), calendar, sendService, Mockito.mock(CTFinalSendDeadlineMonitor.class), Mockito.mock(CTUnscheduledShipperMonitor.class), Mockito.mock(CTRunTourConfigMonitor.class), Mockito.mock(CTUploadResultService.class)));

		final String summary = new CT_SendIfDue().doIt();

		assertThat(summary).isEqualTo(CT_SendIfDue.MSG_Result.toAD_Message() + " - 1, 1, 0"); // shippers, sends succeeded, failed
	}

	@Test
	public void doIt_asksForTheSendsDueAtTheSystemTime()
	{
		AdempiereTestHelper.get().init();
		final Instant now = Instant.parse("2026-11-23T10:30:00Z");
		SystemTime.setFixedTimeSource(now.atZone(ZoneId.of("Europe/Berlin")));
		try
		{
			final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
			shipper.setShipperGateway(CTShipperGateway.ID.toJson());
			saveRecord(shipper);
			final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
			Mockito.when(calendar.getDueSends(Mockito.any(), Mockito.any())).thenReturn(ImmutableList.of());
			final CTFinalSendDeadlineMonitor deadlineMonitor = Mockito.mock(CTFinalSendDeadlineMonitor.class);
			SpringContextHolder.registerJUnitBean(CTSendScheduler.class, new CTSendScheduler(new ShipperRepository(), calendar, Mockito.mock(CTSendService.class), deadlineMonitor, Mockito.mock(CTUnscheduledShipperMonitor.class), Mockito.mock(CTRunTourConfigMonitor.class), Mockito.mock(CTUploadResultService.class)));

			new CT_SendIfDue().doIt();

			Mockito.verify(calendar).getDueSends(Mockito.eq(now), Mockito.eq(ShipperId.ofRepoId(shipper.getM_Shipper_ID())));
			Mockito.verify(deadlineMonitor).notifyIfDeadlinePassed(Mockito.eq(ShipperId.ofRepoId(shipper.getM_Shipper_ID())), Mockito.eq(now));
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	private static CTDueSend dueSend(final boolean isFinal)
	{
		return CTDueSend.builder()
				.runDate(LocalDate.of(2026, 11, 23))
				.deliveryDate(LocalDate.of(2026, 11, 24))
				.tourType(CTTourType.NIGHT)
				.isFinal(isFinal)
				.slotStart(Instant.parse("2026-11-23T10:30:00Z"))
				.build();
	}
}
