package de.metas.connecttransport.reentry.process;

import de.metas.connecttransport.send.CTShipperGateway;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryNightlyResult;
import de.metas.connecttransport.reentry.CTReEntryNightlyService;
import de.metas.connecttransport.send.CTFinalSends;
import de.metas.connecttransport.send.CTMasterDataLoader;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.impl.PlainMsgBL;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Shipper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CT_ReEntryNightlyTest
{
	@AfterEach
	public void resetTimeSource()
	{
		SystemTime.resetTimeSource();
	}

	/**
	 * "Today" is the local date in the org time zone of the Connect-Transport shipper, like the run calendar's day bound
	 * ({@link CTRunCalendar#isDeliveryOver}); not the zone of org {@code *}.
	 */
	@Test
	public void doIt_reEntersWithTodayInTheCTShipperOrgZone()
	{
		AdempiereTestHelper.get().init();
		// UTC+14: 2026-12-10 12:00 UTC is already 2026-12-11 there, while it is 2026-12-10 in every zone from UTC-12 to UTC+11
		Services.registerService(IMsgBL.class, new PlainMsgBL()); // renders an AD_Message as "key - param, param, ..."
		final OrgId shipperOrgId = AdempiereTestHelper.createOrgWithTimeZone(ZoneId.of("Pacific/Kiritimati"));
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setAD_Org_ID(shipperOrgId.getRepoId());
		shipper.setShipperGateway(CTShipperGateway.ID.toJson());
		saveRecord(shipper);
		SystemTime.setFixedTimeSource(Instant.parse("2026-12-10T12:00:00Z").atZone(ZoneId.of("UTC")));

		final CTReEntryNightlyService nightlyService = Mockito.mock(CTReEntryNightlyService.class);
		Mockito.when(nightlyService.reEnterOpenOrdersOfPastRuns(Mockito.any())).thenReturn(new CTReEntryNightlyResult(3, 1));
		SpringContextHolder.registerJUnitBean(CTReEntryNightlyService.class, nightlyService);
		SpringContextHolder.registerJUnitBean(CTRunCalendar.class, new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTSendRepository(), CTMasterDataLoader.newInstanceForUnitTesting()));

		final String summary = new CT_ReEntryNightly().doIt();

		Mockito.verify(nightlyService).reEnterOpenOrdersOfPastRuns(LocalDate.of(2026, 12, 11));
		assertThat(summary).isEqualTo(CT_ReEntryNightly.MSG_Result.toAD_Message() + " - 3, 1"); // plannings re-entered, waiting remainders
	}
}
