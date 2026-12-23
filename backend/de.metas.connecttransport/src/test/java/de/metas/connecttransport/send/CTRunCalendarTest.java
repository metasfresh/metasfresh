package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.X_CT_Send;
import org.adempiere.service.ClientId;
import de.metas.organization.OrgId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Calendar;
import org.compiere.model.I_C_NonBusinessDay;
import org.compiere.model.I_M_Shipper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTRunCalendarTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	// 2026-11-23 is a Monday
	private static final LocalDate MON = LocalDate.of(2026, 11, 23);
	private static final LocalDate TUE = MON.plusDays(1);
	private static final LocalDate WED = MON.plusDays(2);
	private static final LocalDate THU = MON.plusDays(3);
	private static final LocalDate FRI = MON.plusDays(4);
	private static final LocalDate SAT = MON.plusDays(5);
	private static final LocalDate SUN = MON.plusDays(6);
	private static final LocalDate NEXT_MON = MON.plusDays(7);

	private CTRunCalendar calendar;
	private ShipperId shipperId;
	private I_M_Shipper shipper;
	private final java.util.Map<CTTourType, I_M_Tour> runTours = new java.util.EnumMap<>(CTTourType.class);

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// deliberately NOT put into Env: the zone must come from the shipper's org
		final OrgId shipperOrgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);
		calendar = new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTSendRepository(), CTMasterDataLoader.newInstanceForUnitTesting());

		shipper = newInstance(I_M_Shipper.class);
		shipper.setAD_Org_ID(shipperOrgId.getRepoId());
		shipper.setOrderTransmissionStartTime(time(6, 30));
		shipper.setOrderCutOffTime(time(14, 30));
		saveRecord(shipper);
		// the values the migration ships
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendDelayMinutes, 10);
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendRetryMinutes, 5);
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendDeadlineMinutes, 60);
		shipperId = ShipperId.ofRepoId(shipper.getM_Shipper_ID());
	}

	// ---------------------------------------------------------------- delivery over (manual re-upload)

	@Test
	public void isDeliveryOver_fromTheDayAfterTheDeliveryDate_inTheCTShipperOrgZone()
	{
		shipper.setShipperGateway(CTShipperGateway.ID.toJson());
		saveRecord(shipper);

		// night tour MON delivers TUE
		final CTRun mondayNightRun = calendar.getRun(MON, CTTourType.NIGHT);
		assertThat(calendar.isDeliveryOver(mondayNightRun, at(MON, 16, 0))).isFalse();
		assertThat(calendar.isDeliveryOver(mondayNightRun, at(TUE, 23, 59))).isFalse();
		assertThat(calendar.isDeliveryOver(mondayNightRun, at(WED, 0, 0))).isTrue();
		// 23:30 UTC on TUE is already WED in the shipper's zone
		assertThat(calendar.isDeliveryOver(mondayNightRun, LocalDateTime.of(TUE, LocalTime.of(23, 30)).atZone(ZoneId.of("UTC")).toInstant())).isTrue();
		// day tour FRI delivers NEXT_MON
		final CTRun fridayDayRun = calendar.getRun(FRI, CTTourType.DAY);
		assertThat(calendar.isDeliveryOver(fridayDayRun, at(SUN, 12, 0))).isFalse();
		assertThat(calendar.isDeliveryOver(fridayDayRun, at(NEXT_MON.plusDays(1), 0, 1))).isTrue();
	}

	// ---------------------------------------------------------------- hourly slots

	@Test
	public void firstHourlySlot_0630_forBothTourTypes()
	{
		assertThat(calendar.getDueSends(at(MON, 6, 29), shipperId)).isEmpty();

		final List<CTDueSend> due = calendar.getDueSends(at(MON, 6, 30), shipperId);
		assertThat(due).hasSize(2);
		assertThat(due).extracting(CTDueSend::getTourType).containsExactlyInAnyOrder(CTTourType.NIGHT, CTTourType.DAY);
		assertThat(due).allSatisfy(d -> {
			assertThat(d.isFinal()).isFalse();
			assertThat(d.getRunDate()).isEqualTo(MON);
			assertThat(d.getSlotStart()).isEqualTo(at(MON, 6, 30));
		});
	}

	@Test
	public void shipperWithoutOrderCutOffTime_isNotScheduled()
	{
		shipper.setOrderCutOffTime(null);
		saveRecord(shipper);

		assertThat(calendar.getDueSends(at(MON, 6, 30), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(MON, 13, 32), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(MON, 14, 40), shipperId)).isEmpty();
		assertThat(calendar.isFinalSendDeadlinePassed(shipperId, MON, at(MON, 23, 0))).isFalse();
	}

	@Test
	public void shipperWithCutOffButWithoutTransmissionStartTime_isRefused()
	{
		shipper.setOrderTransmissionStartTime(null);
		saveRecord(shipper);

		assertThatThrownBy(() -> dueOf(at(MON, 13, 32), CTTourType.NIGHT))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTRunCalendar.MSG_ShipperColumnNotSet.toAD_Message());
	}

	@Test
	public void hourlySlot_1330()
	{
		final CTDueSend due = dueOf(at(MON, 13, 32), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(due.isFinal()).isFalse();
		assertThat(due.getSlotStart()).isEqualTo(at(MON, 13, 30));
	}

	@Test
	public void noHourlySlotAtOrAfterCutOff_andNoFinalBeforeDelay()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 13, 30), false, X_CT_Send.CT_SENDSTATUS_S);
		assertThat(dueOf(at(MON, 14, 30), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 14, 39), CTTourType.NIGHT)).isEmpty();
	}

	@Test
	public void noDoubleSendInASlot_whateverTheStatus()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 6, 30), false, X_CT_Send.CT_SENDSTATUS_P);
		assertThat(dueOf(at(MON, 6, 35), CTTourType.NIGHT)).isEmpty();
		// the other tour type has no send yet
		assertThat(dueOf(at(MON, 6, 35), CTTourType.DAY)).isPresent();
	}

	@Test
	public void failedHourlySend_isNotRetried_nextHourlySlotSends()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 7, 30), false, X_CT_Send.CT_SENDSTATUS_E);
		assertThat(dueOf(at(MON, 7, 35), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 7, 40), CTTourType.NIGHT)).isEmpty();

		final CTDueSend next = dueOf(at(MON, 8, 30), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(next.getSlotStart()).isEqualTo(at(MON, 8, 30));
		assertThat(next.isFinal()).isFalse();
	}

	/** The scheduler asks every few minutes: outside a slot window the run's sends are not looked up. */
	@Test
	public void noRunLookupOutsideTheSlotWindows()
	{
		final CTSendRepository sendRepository = Mockito.spy(new CTSendRepository());
		final CTRunCalendar spiedCalendar = new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), sendRepository), sendRepository, CTMasterDataLoader.newInstanceForUnitTesting());

		assertThat(spiedCalendar.getDueSends(at(MON, 6, 29), shipperId)).isEmpty(); // before the start
		assertThat(spiedCalendar.getDueSends(at(MON, 14, 35), shipperId)).isEmpty(); // between cut-off and final send
		assertThat(spiedCalendar.getDueSends(at(MON, 15, 31), shipperId)).isEmpty(); // after the final send deadline

		Mockito.verify(sendRepository, Mockito.never()).getRunIfSent(Mockito.any(), Mockito.any());
	}

	// ---------------------------------------------------------------- final + retries

	@Test
	public void finalSlot_1440_atCutOff1430()
	{
		assertThat(dueOf(at(MON, 14, 39), CTTourType.NIGHT)).isEmpty();
		final CTDueSend due = dueOf(at(MON, 14, 40), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(due.isFinal()).isTrue();
		assertThat(due.getSlotStart()).isEqualTo(at(MON, 14, 40));
	}

	@Test
	public void finalSlot_1540_afterMasterDataSwitchToCutOff1530_sameDay()
	{
		shipper.setOrderCutOffTime(time(15, 30));
		saveRecord(shipper);

		assertThat(dueOf(at(MON, 14, 40), CTTourType.NIGHT).map(CTDueSend::isFinal)).contains(false); // still an hourly slot (14:30)
		assertThat(dueOf(at(MON, 15, 39), CTTourType.NIGHT)).isEmpty(); // nothing between cut-off and final
		final CTDueSend due = dueOf(at(MON, 15, 40), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(due.isFinal()).isTrue();
		assertThat(due.getSlotStart()).isEqualTo(at(MON, 15, 40));
	}

	@Test
	public void finalRetry_after_error_1445_1450_noneAfterDeadline()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 14, 40), true, X_CT_Send.CT_SENDSTATUS_E);
		assertThat(dueOf(at(MON, 14, 42), CTTourType.NIGHT)).isEmpty();

		final CTDueSend retry1 = dueOf(at(MON, 14, 45), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(retry1.isFinal()).isTrue();
		assertThat(retry1.getSlotStart()).isEqualTo(at(MON, 14, 45));

		sent(MON, CTTourType.NIGHT, at(MON, 14, 45), true, X_CT_Send.CT_SENDSTATUS_E);
		assertThat(dueOf(at(MON, 14, 47), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 14, 50), CTTourType.NIGHT).map(CTDueSend::getSlotStart)).contains(at(MON, 14, 50));

		// last retry slot is the deadline itself (cut-off 14:30 + 60 min = 15:30); after it nothing is due
		assertThat(calendar.isFinalSendDeadlinePassed(shipperId, MON, at(MON, 15, 30))).isFalse();
		assertThat(calendar.isFinalSendDeadlinePassed(shipperId, MON, at(MON, 15, 31))).isTrue();
		assertThat(dueOf(at(MON, 15, 35), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 16, 0), CTTourType.NIGHT)).isEmpty();
	}

	@Test
	public void finalSendDelayRetryAndDeadline_fromSysConfig()
	{
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendDelayMinutes, 20);
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendRetryMinutes, 10);
		setSysConfig(CTRunCalendar.SYSCONFIG_FinalSendDeadlineMinutes, 40);

		assertThat(dueOf(at(MON, 14, 45), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 14, 50), CTTourType.NIGHT).map(CTDueSend::getSlotStart)).contains(at(MON, 14, 50));

		sent(MON, CTTourType.NIGHT, at(MON, 14, 50), true, X_CT_Send.CT_SENDSTATUS_E);
		assertThat(dueOf(at(MON, 14, 55), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 15, 0), CTTourType.NIGHT).map(CTDueSend::getSlotStart)).contains(at(MON, 15, 0));
		assertThat(calendar.isFinalSendDeadlinePassed(shipperId, MON, at(MON, 15, 10))).isFalse();
		assertThat(calendar.isFinalSendDeadlinePassed(shipperId, MON, at(MON, 15, 11))).isTrue();
	}

	@Test
	public void noFinalRetry_afterSuccessfulOrPendingFinalSend()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 14, 40), true, X_CT_Send.CT_SENDSTATUS_S);
		sent(MON, CTTourType.DAY, at(MON, 14, 40), true, X_CT_Send.CT_SENDSTATUS_P);
		assertThat(calendar.getDueSends(at(MON, 14, 45), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(MON, 15, 0), shipperId)).isEmpty();
	}

	@Test
	public void noHourlySlot_afterEarlyFinalSend_pendingOrSucceeded()
	{
		// "send final now" at 11:00, before the cut-off: the run's hourly sends stop, also for the 11:30 / 12:30 slots
		sent(MON, CTTourType.NIGHT, at(MON, 11, 0), true, X_CT_Send.CT_SENDSTATUS_P);
		assertThat(dueOf(at(MON, 11, 30), CTTourType.NIGHT)).as("pending early final").isEmpty();
		assertThat(dueOf(at(MON, 12, 30), CTTourType.NIGHT)).as("pending early final").isEmpty();

		sent(MON, CTTourType.DAY, at(MON, 11, 0), true, X_CT_Send.CT_SENDSTATUS_S);
		assertThat(dueOf(at(MON, 11, 30), CTTourType.DAY)).as("succeeded early final").isEmpty();
		assertThat(dueOf(at(MON, 13, 30), CTTourType.DAY)).as("succeeded early final").isEmpty();
	}

	@Test
	public void noHourlySlot_whenTourInstanceHasFinalSentAt_beforeCutOff()
	{
		finallySentInstanceOfRun(CTTourType.NIGHT, MON);
		assertThat(dueOf(at(MON, 11, 30), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 11, 30), CTTourType.DAY)).as("the other tour type has no final send").isPresent();
	}

	@Test
	public void hourlySlot_stillDue_afterFailedEarlyFinalSend()
	{
		sent(MON, CTTourType.NIGHT, at(MON, 11, 0), true, X_CT_Send.CT_SENDSTATUS_E);
		assertThat(dueOf(at(MON, 11, 30), CTTourType.NIGHT)).isPresent();
	}

	@Test
	public void noFinalRetry_whenTourInstanceHasFinalSentAt()
	{
		finallySentInstanceOfRun(CTTourType.NIGHT, MON);
		assertThat(dueOf(at(MON, 14, 45), CTTourType.NIGHT)).isEmpty();
		assertThat(dueOf(at(MON, 14, 45), CTTourType.DAY)).isPresent();
	}

	@Test
	public void noFinalRetry_whenDayTourInstanceOfTheDeliveryDateHasFinalSentAt()
	{
		// the tour instance is keyed by the delivery date (Tuesday for Monday's day run), not by the run date: Monday's instance is
		// Friday's day run, it does not end Monday's run
		finallySentInstanceOn(CTTourType.DAY, MON);
		assertThat(dueOf(at(MON, 14, 45), CTTourType.DAY)).isPresent();

		finallySentInstanceOn(CTTourType.DAY, TUE);
		assertThat(dueOf(at(MON, 14, 45), CTTourType.DAY)).isEmpty();
	}

	@Test
	public void finalSentAtOfAnotherRunDate_doesNotBlock()
	{
		finallySentInstanceOfRun(CTTourType.NIGHT, TUE);
		assertThat(dueOf(at(MON, 14, 45), CTTourType.NIGHT)).isPresent();
	}

	@Test
	public void sendsOfAnotherRunDate_doNotCount()
	{
		sent(MON.minusDays(1), CTTourType.NIGHT, at(MON.minusDays(1), 6, 30), false, X_CT_Send.CT_SENDSTATUS_S);
		assertThat(dueOf(at(MON, 6, 35), CTTourType.NIGHT)).isPresent();
	}

	// ---------------------------------------------------------------- delivery date

	/**
	 * Once a run is sent, its delivery date is the one its first send froze: a non-business day added later on that date changes neither
	 * the run's delivery date nor its tour instance (else the run would get a second instance, lose its lock and be finally sent again).
	 */
	@Test
	public void getRun_prefersFrozenDeliveryDateOfTheRunsSend()
	{
		assertThat(calendar.getRun(FRI, CTTourType.DAY)).as("not sent: computed").isEqualTo(CTRun.of(FRI, CTTourType.DAY, NEXT_MON));
		assertThat(calendar.getRun(MON, CTTourType.NIGHT)).as("not sent: computed").isEqualTo(CTRun.of(MON, CTTourType.NIGHT, TUE));

		final CTTourInstanceRepository tourInstanceRepository = new CTTourInstanceRepository();
		configuredRunTour(CTTourType.DAY);
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getOrCreateByRun(calendar.getRun(FRI, CTTourType.DAY));
		final I_CT_Send firstSend = sent(FRI, CTTourType.DAY, at(FRI, 6, 30), false, X_CT_Send.CT_SENDSTATUS_S);
		firstSend.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		saveRecord(firstSend);

		nonBusinessDay(NEXT_MON);

		assertThat(calendar.getDeliveryDate(FRI, CTTourType.DAY)).as("computed anew").isEqualTo(NEXT_MON.plusDays(1));
		final CTRun run = calendar.getRun(FRI, CTTourType.DAY);
		assertThat(run).isEqualTo(CTRun.of(FRI, CTTourType.DAY, NEXT_MON));
		assertThat(dueOf(at(FRI, 7, 30), CTTourType.DAY).map(CTDueSend::getDeliveryDate)).contains(NEXT_MON);
		assertThat(tourInstanceRepository.getOrCreateByRun(run).getM_Tour_Instance_ID()).isEqualTo(tourInstance.getM_Tour_Instance_ID());
	}

	@Test
	public void deliveryDate_night_isNextCalendarDay()
	{
		assertThat(calendar.getDeliveryDate(MON, CTTourType.NIGHT)).isEqualTo(TUE);
		assertThat(calendar.getDeliveryDate(THU, CTTourType.NIGHT)).isEqualTo(FRI);
		assertThat(calendar.getDeliveryDate(FRI, CTTourType.NIGHT)).isEqualTo(FRI.plusDays(1)); // Saturday, no working-day skip
	}

	@Test
	public void tourDay_night_isRunDate_day_isDeliveryDate()
	{
		final CTDueSend night = dueOf(at(THU, 6, 30), CTTourType.NIGHT).orElseThrow(AssertionError::new);
		assertThat(night.getDeliveryDate()).isEqualTo(FRI);
		assertThat(night.getTourDay()).isEqualTo(THU);

		final CTDueSend day = dueOf(at(FRI, 6, 30), CTTourType.DAY).orElseThrow(AssertionError::new);
		assertThat(day.getTourDay()).isEqualTo(NEXT_MON).isEqualTo(day.getDeliveryDate());
	}

	@Test
	public void deliveryDate_day_isNextWorkingDay()
	{
		assertThat(calendar.getDeliveryDate(MON, CTTourType.DAY)).isEqualTo(TUE);
		assertThat(calendar.getDeliveryDate(FRI, CTTourType.DAY)).isEqualTo(NEXT_MON);
	}

	@Test
	public void deliveryDate_day_skipsNonBusinessDay()
	{
		nonBusinessDay(TUE);
		assertThat(calendar.getDeliveryDate(MON, CTTourType.DAY)).isEqualTo(WED);
	}

	@Test
	public void dueSend_carriesDeliveryDate()
	{
		assertThat(dueOf(at(FRI, 6, 30), CTTourType.NIGHT).map(CTDueSend::getDeliveryDate)).contains(FRI.plusDays(1));
		assertThat(dueOf(at(FRI, 6, 30), CTTourType.DAY).map(CTDueSend::getDeliveryDate)).contains(NEXT_MON);
	}

	// ---------------------------------------------------------------- no send on weekend / non business day

	@Test
	public void noSendOnSaturdayOrSunday()
	{
		assertThat(calendar.getDueSends(at(SAT, 6, 30), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(SAT, 14, 40), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(SUN, 6, 30), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(SUN, 14, 40), shipperId)).isEmpty();
	}

	@Test
	public void noSendOnNonBusinessDay()
	{
		nonBusinessDay(WED);
		assertThat(calendar.getDueSends(at(WED, 6, 30), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(WED, 14, 40), shipperId)).isEmpty();
		assertThat(calendar.getDueSends(at(TUE, 6, 30), shipperId)).hasSize(2);
	}

	@Test
	public void runDateIsTheOrgLocalDate_notTheUtcDate()
	{
		// 2026-11-23 23:45 UTC is already Tuesday 00:45 in Berlin; Berlin 00:45 is before the first slot -> nothing due, and no Monday run
		final Instant now = LocalDateTime.of(MON, LocalTime.of(23, 45)).atZone(ZoneId.of("UTC")).toInstant();
		assertThat(calendar.getDueSends(now, shipperId)).isEmpty();
		// Berlin 06:30 = 05:30 UTC
		final Instant sixThirtyBerlin = LocalDateTime.of(TUE, LocalTime.of(5, 30)).atZone(ZoneId.of("UTC")).toInstant();
		assertThat(calendar.getDueSends(sixThirtyBerlin, shipperId)).extracting(CTDueSend::getRunDate).containsOnly(TUE);
	}

	@Test
	public void getDueSend_withoutTourType_returnsFirstDueSend()
	{
		assertThat(calendar.getDueSend(at(MON, 6, 30), shipperId)).isPresent();
		assertThat(calendar.getDueSend(at(MON, 6, 29), shipperId)).isEmpty();
	}

	// ---------------------------------------------------------------- helpers

	private Optional<CTDueSend> dueOf(final Instant now, final CTTourType tourType)
	{
		return calendar.getDueSend(now, shipperId, tourType);
	}

	private static Instant at(final LocalDate date, final int hour, final int minute)
	{
		return LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(ORG_ZONE).toInstant();
	}

	private static Timestamp time(final int hour, final int minute)
	{
		return Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, hour, minute));
	}

	private static void setSysConfig(final String name, final int value)
	{
		Services.get(ISysConfigBL.class).setValue(name, value, ClientId.SYSTEM, OrgId.ANY);
	}

	private I_CT_Send sent(final LocalDate runDate, final CTTourType tourType, final Instant slotStart, final boolean isFinal, final String status)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		send.setDeliveryDate(TimeUtil.asTimestamp(calendar.getDeliveryDate(runDate, tourType))); // as CTSendRepository#createPending
		send.setCT_TourType(tourType.getCode());
		send.setCT_SlotStart(Timestamp.from(slotStart));
		send.setIsCT_Final(isFinal);
		send.setCT_SendStatus(status);
		saveRecord(send);
		return send;
	}

	/** a finally sent tour instance of the run: on the run's delivery date */
	private void finallySentInstanceOfRun(final CTTourType tourType, final LocalDate runDate)
	{
		finallySentInstanceOn(tourType, calendar.getDeliveryDate(runDate, tourType));
	}

	private void finallySentInstanceOn(final CTTourType tourType, final LocalDate deliveryDate)
	{
		final I_M_Tour_Instance ti = newInstance(I_M_Tour_Instance.class);
		ti.setM_Tour_ID(configuredRunTour(tourType).getM_Tour_ID());
		ti.setDeliveryDate(TimeUtil.asTimestamp(deliveryDate));
		ti.setCT_FinalSentAt(Timestamp.from(SystemTime.asInstant()));
		saveRecord(ti);
	}

	/** one run tour per tour type, as configured on an instance */
	private I_M_Tour configuredRunTour(final CTTourType tourType)
	{
		return runTours.computeIfAbsent(tourType, type -> {
			final I_M_Tour newTour = newInstance(I_M_Tour.class);
			newTour.setTourType(type.getCode());
			saveRecord(newTour);
			CTRunTourTestHelper.configureRunTour(type, newTour);
			return newTour;
		});
	}

	private void nonBusinessDay(final LocalDate date)
	{
		final I_C_Calendar cal = newInstance(I_C_Calendar.class);
		saveRecord(cal);
		final I_C_NonBusinessDay nbd = newInstance(I_C_NonBusinessDay.class);
		nbd.setC_Calendar_ID(cal.getC_Calendar_ID());
		nbd.setDate1(TimeUtil.asTimestamp(date));
		nbd.setName("holiday");
		saveRecord(nbd);
	}
}
