package de.metas.connecttransport.send;

import de.metas.connecttransport.notify.CTNotifier;
import de.metas.organization.OrgId;
import de.metas.shipping.ShipperId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Shipper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * A Connect-Transport shipper without order cut-off time is not transmitted on a schedule; the dispatcher is told so once per day instead
 * of the shipper being skipped silently.
 */
public class CTUnscheduledShipperMonitorTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");

	private CTNotifier notifier;
	private CTUnscheduledShipperMonitor monitor;
	private OrgId orgId;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);
		notifier = Mockito.mock(CTNotifier.class);
		final CTMasterDataLoader masterDataLoader = CTMasterDataLoader.newInstanceForUnitTesting();
		final CTRunCalendar runCalendar = new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTSendRepository(), masterDataLoader);
		monitor = new CTUnscheduledShipperMonitor(runCalendar, notifier, masterDataLoader);
	}

	@Test
	public void shipperWithoutOrderCutOffTime_isReportedOncePerDay()
	{
		final ShipperId shipperId = shipper("CT Lieferweg", null);

		monitor.notifyIfNotScheduled(shipperId, at(23, 6, 30));
		monitor.notifyIfNotScheduled(shipperId, at(23, 14, 40));
		Mockito.verify(notifier, Mockito.times(1)).notifyShipperWithoutOrderCutOffTime("CT Lieferweg");

		monitor.notifyIfNotScheduled(shipperId, at(24, 6, 30));
		Mockito.verify(notifier, Mockito.times(2)).notifyShipperWithoutOrderCutOffTime("CT Lieferweg");
	}

	@Test
	public void shipperWithOrderCutOffTime_isNotReported()
	{
		final ShipperId shipperId = shipper("CT Lieferweg", Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, 14, 30)));

		monitor.notifyIfNotScheduled(shipperId, at(23, 6, 30));

		Mockito.verifyZeroInteractions(notifier);
	}

	private ShipperId shipper(final String name, final Timestamp cutOffTime)
	{
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setAD_Org_ID(orgId.getRepoId());
		shipper.setName(name);
		shipper.setShipperGateway(CTShipperGateway.ID.toJson());
		shipper.setOrderTransmissionStartTime(Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, 6, 30)));
		shipper.setOrderCutOffTime(cutOffTime);
		saveRecord(shipper);
		return ShipperId.ofRepoId(shipper.getM_Shipper_ID());
	}

	private static Instant at(final int dayOfNovember, final int hour, final int minute)
	{
		return LocalDateTime.of(2026, 11, dayOfNovember, hour, minute).atZone(ORG_ZONE).toInstant();
	}
}
