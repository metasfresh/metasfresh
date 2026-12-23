package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.organization.OrgId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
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
 * A run tour type without a configured active run tour (sysconfig {@code de.metas.connecttransport.RunTourId.*}) sends nothing; the
 * dispatcher is told so once per run date and tour type instead of the scheduler only logging an error at every tick.
 */
public class CTRunTourConfigMonitorTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");

	private CTNotifier notifier;
	private CTRunTourConfigMonitor monitor;
	private OrgId orgId;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);
		notifier = Mockito.mock(CTNotifier.class);
		final CTMasterDataLoader masterDataLoader = CTMasterDataLoader.newInstanceForUnitTesting();
		final CTTourInstanceRepository tourInstanceRepository = new CTTourInstanceRepository();
		final CTRunCalendar runCalendar = new CTRunCalendar(new CTFinalSends(tourInstanceRepository, new CTSendRepository()), new CTSendRepository(), masterDataLoader);
		monitor = new CTRunTourConfigMonitor(runCalendar, notifier, tourInstanceRepository);
	}

	@Test
	public void unconfiguredRunTour_isReportedOncePerRunDateAndTourType()
	{
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour(CTTourType.NIGHT, true));
		final ShipperId shipperId = shipper(cutOff(14, 30));

		monitor.notifyIfRunTourNotConfigured(shipperId, at(23, 6, 30));
		monitor.notifyIfRunTourNotConfigured(shipperId, at(23, 14, 40));
		Mockito.verify(notifier, Mockito.times(1)).notifyRunTourNotConfigured(CTTourType.DAY, CTTourInstanceRepository.SYSCONFIG_RunTourId_Day);

		monitor.notifyIfRunTourNotConfigured(shipperId, at(24, 6, 30));
		Mockito.verify(notifier, Mockito.times(2)).notifyRunTourNotConfigured(CTTourType.DAY, CTTourInstanceRepository.SYSCONFIG_RunTourId_Day);
		Mockito.verify(notifier, Mockito.never()).notifyRunTourNotConfigured(Mockito.eq(CTTourType.NIGHT), Mockito.anyString());
	}

	@Test
	public void inactiveRunTour_isReported()
	{
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour(CTTourType.NIGHT, false));
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, tour(CTTourType.DAY, true));

		monitor.notifyIfRunTourNotConfigured(shipper(cutOff(14, 30)), at(23, 6, 30));

		Mockito.verify(notifier, Mockito.times(1)).notifyRunTourNotConfigured(CTTourType.NIGHT, CTTourInstanceRepository.SYSCONFIG_RunTourId_Night);
		Mockito.verify(notifier, Mockito.never()).notifyRunTourNotConfigured(Mockito.eq(CTTourType.DAY), Mockito.anyString());
	}

	@Test
	public void shipperWithoutCutOffTime_nothingIsDue_notReported()
	{
		monitor.notifyIfRunTourNotConfigured(shipper(null), at(23, 6, 30));

		Mockito.verifyZeroInteractions(notifier);
	}

	private I_M_Tour tour(final CTTourType tourType, final boolean active)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName("Run " + tourType.getCode());
		tour.setIsActive(active);
		saveRecord(tour);
		return tour;
	}

	private ShipperId shipper(final Timestamp cutOffTime)
	{
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setAD_Org_ID(orgId.getRepoId());
		shipper.setName("CT");
		shipper.setShipperGateway(CTShipperGateway.ID.toJson());
		shipper.setOrderTransmissionStartTime(cutOff(6, 30));
		shipper.setOrderCutOffTime(cutOffTime);
		saveRecord(shipper);
		return ShipperId.ofRepoId(shipper.getM_Shipper_ID());
	}

	private static Timestamp cutOff(final int hour, final int minute)
	{
		return Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, hour, minute));
	}

	private static Instant at(final int dayOfNovember, final int hour, final int minute)
	{
		return LocalDateTime.of(2026, 11, dayOfNovember, hour, minute).atZone(ORG_ZONE).toInstant();
	}
}
