package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.send.CTTourType;
import de.metas.inout.InOutId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class ReturnPickupRepositoryTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 28);

	private static final CTRun RUN = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));
	private static final CTStopKey KEY = CTStopKey.ofString("20261229-N-4711-P-Kirchberg");

	private ReturnPickupRepository repository;
	private Instant now = Instant.parse("2026-12-28T10:00:00Z");

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		SystemTime.setFixedTimeSource(now.atZone(ZoneId.of("Europe/Berlin")));
		repository = new ReturnPickupRepository();
	}

	@AfterEach
	void afterEach()
	{
		SystemTime.resetTimeSource();
	}

	@Test
	void getByStopKey_caseInsensitive()
	{
		final I_M_ReturnPickup keyed = pickup("20261229-N-4711-P-Kirchberg", RUN_DATE);
		final I_M_ReturnPickup sameKeyOtherRun = pickup("20261229-N-4711-P-Kirchberg", RUN_DATE.minusDays(1));
		pickup("20261229-N-4712-P-Kirchberg", RUN_DATE);

		assertThat(repository.getByStopKey(RUN_DATE, "20261229-n-4711-p-KIRCHBERG"))
				.extracting(I_M_ReturnPickup::getM_ReturnPickup_ID)
				.containsExactly(keyed.getM_ReturnPickup_ID());
		assertThat(repository.getByStopKey(RUN_DATE.minusDays(1), "20261229-N-4711-P-Kirchberg"))
				.extracting(I_M_ReturnPickup::getM_ReturnPickup_ID)
				.containsExactly(sameKeyOtherRun.getM_ReturnPickup_ID());
	}

	@Test
	void markSent_skipsCancelled()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.CANCELLED);

		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isFalse();

		final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
		assertThat(stored.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(stored.getCT_StopKey()).isNull();
	}

	@Test
	void markSent_fromOpenOrSentOfSameRun()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);

		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		final I_M_ReturnPickup sent = repository.getById(idOf(pickup));
		assertSentWith(sent, KEY, RUN);

		// a later send of the same run (another delivery stop key, e.g. after a re-grouping) keys it again
		advanceClock();
		final CTStopKey otherKey = CTStopKey.ofString("20261229-N-4711-P-Kirchberg2");
		assertThat(repository.markSent(idOf(sent), sent.getUpdated(), otherKey, RUN)).isTrue();
		assertSentWith(repository.getById(idOf(pickup)), otherKey, RUN);

		// the same run with another tour type is another run
		final I_M_ReturnPickup again = repository.getById(idOf(pickup));
		assertThat(repository.markSent(idOf(again), again.getUpdated(), KEY, CTRun.of(RUN_DATE, CTTourType.DAY, RUN_DATE))).isFalse();
	}

	@Test
	void markSent_fromSentOfEarlierNotFinalRun()
	{
		final CTRun earlierRun = CTRun.of(RUN_DATE.minusDays(1), CTTourType.NIGHT, RUN_DATE);
		final I_M_ReturnPickup notFinal = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(notFinal), notFinal.getUpdated(), KEY, earlierRun)).isTrue();
		final I_M_ReturnPickup final_ = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(final_), final_.getUpdated(), KEY, earlierRun)).isTrue();
		final I_M_ReturnPickup finalStored = repository.getById(idOf(final_));
		finalStored.setIsCT_FinalSent(true);
		saveRecord(finalStored);
		advanceClock();

		final I_M_ReturnPickup notFinalStored = repository.getById(idOf(notFinal));
		assertThat(repository.markSent(idOf(notFinalStored), notFinalStored.getUpdated(), KEY, RUN)).isTrue();
		assertSentWith(repository.getById(idOf(notFinal)), KEY, RUN);

		final I_M_ReturnPickup finalReloaded = repository.getById(idOf(final_));
		assertThat(repository.markSent(idOf(finalReloaded), finalReloaded.getUpdated(), KEY, RUN)).as("the earlier run was finally sent").isFalse();

		// a later run is not an earlier one
		final I_M_ReturnPickup laterKeyed = repository.getById(idOf(notFinal));
		assertThat(repository.markSent(idOf(laterKeyed), laterKeyed.getUpdated(), KEY, earlierRun)).isFalse();

		// "earlier" is by delivery date, as the selection decides: the day run of the run date delivers before this night run
		final I_M_ReturnPickup ofDayRun = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(ofDayRun), ofDayRun.getUpdated(), KEY, CTRun.of(RUN_DATE, CTTourType.DAY, RUN_DATE))).isTrue();
		final I_M_ReturnPickup ofDayRunStored = repository.getById(idOf(ofDayRun));
		assertThat(repository.markSent(idOf(ofDayRunStored), ofDayRunStored.getUpdated(), KEY, RUN)).isTrue();
	}

	@Test
	void markSent_rowChangedAfterSelection_false()
	{
		final I_M_ReturnPickup selected = pickupInStatus(ReturnPickupStatus.OPEN);
		final Timestamp updatedAsRead = selected.getUpdated();

		advanceClock();
		final I_M_ReturnPickup editedMeanwhile = repository.getById(idOf(selected));
		editedMeanwhile.setQty(new BigDecimal("3"));
		saveRecord(editedMeanwhile);

		assertThat(repository.markSent(idOf(selected), updatedAsRead, KEY, RUN)).isFalse();
		assertThat(repository.getById(idOf(selected)).getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
	}

	@Test
	void markSent_clearsReEntryFromRunDateAndFinalFlag()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		pickup.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(RUN_DATE.minusDays(1)));
		saveRecord(pickup);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		final I_M_ReturnPickup sent = repository.getById(idOf(pickup));
		assertThat(sent.getCT_ReEntryFromRunDate()).isNull();

		sent.setIsCT_FinalSent(true);
		saveRecord(sent);
		advanceClock();
		assertThat(repository.markSent(idOf(sent), sent.getUpdated(), KEY, RUN)).isTrue();
		assertThat(repository.getById(idOf(pickup)).isCT_FinalSent()).isFalse();
	}

	@Test
	void markCancelled_onlyFromExpectedStatus()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();

		assertThat(repository.markCancelled(idOf(pickup), ReturnPickupStatus.OPEN, null)).as("it is sent by now").isFalse();
		assertThat(repository.getById(idOf(pickup)).getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());

		assertThat(repository.markCancelled(idOf(pickup), ReturnPickupStatus.SENT, null)).isTrue();
		final I_M_ReturnPickup cancelled = repository.getById(idOf(pickup));
		assertThat(cancelled.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(cancelled.getCT_StopKey()).isNull();
	}

	@Test
	void markReceived_onlyFromExpectedStatus()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.PICKED_UP);
		final InOutId customerReturnId = InOutId.ofRepoId(4711);

		assertThat(repository.markReceived(idOf(pickup), ReturnPickupStatus.SENT, null, customerReturnId)).isFalse();
		assertThat(repository.getById(idOf(pickup)).getReturn_InOut_ID()).isLessThanOrEqualTo(0);

		assertThat(repository.markReceived(idOf(pickup), ReturnPickupStatus.PICKED_UP, null, customerReturnId)).isTrue();
		final I_M_ReturnPickup received = repository.getById(idOf(pickup));
		assertThat(received.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.RECEIVED.getCode());
		assertThat(received.getReturn_InOut_ID()).isEqualTo(4711);

		assertThat(repository.markReceived(idOf(pickup), ReturnPickupStatus.PICKED_UP, null, customerReturnId)).as("received is final").isFalse();
	}

	@Test
	void leaveRun_sentWithThatRun_backToOpenWithoutKey()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();

		assertThat(repository.leaveRun(idOf(pickup), RUN, null)).isTrue();

		final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
		assertThat(stored.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(stored.getCT_StopKey()).isNull();
		assertThat(stored.getCT_RunDate()).isNull();
	}

	/** a send of a later-delivering run re-keyed the pickup after the caller read it: the stored row is left as it is */
	@Test
	void leaveRun_reKeyedToAnotherRunMeanwhile_false()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		final CTRun laterRun = CTRun.of(RUN_DATE.plusDays(1), CTTourType.NIGHT, RUN_DATE.plusDays(2));
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, laterRun)).isTrue();

		assertThat(repository.leaveRun(idOf(pickup), RUN, null)).isFalse();

		assertSentWith(repository.getById(idOf(pickup)), KEY, laterRun);
	}

	@Test
	void leaveRun_finallySentOrOtherSend_false()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		repository.setSendId(idOf(pickup), CTSendId.ofRepoId(10));

		assertThat(repository.leaveRun(idOf(pickup), RUN, CTSendId.ofRepoId(11))).as("keyed by another send of the run").isFalse();

		final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
		stored.setIsCT_FinalSent(true);
		saveRecord(stored);
		assertThat(repository.leaveRun(idOf(pickup), RUN, null)).as("finally sent").isFalse();
		assertThat(repository.getById(idOf(pickup)).getCT_StopKey()).isEqualTo(KEY.getAsString());
	}

	@Test
	void markFinallySent_onlyWhileSentWithThatRun()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		final CTRun otherRun = CTRun.of(RUN_DATE.plusDays(1), CTTourType.NIGHT, RUN_DATE.plusDays(2));

		assertThat(repository.markFinallySent(idOf(pickup), otherRun)).isFalse();
		assertThat(repository.getById(idOf(pickup)).isCT_FinalSent()).isFalse();

		assertThat(repository.markFinallySent(idOf(pickup), RUN)).isTrue();
		assertThat(repository.getById(idOf(pickup)).isCT_FinalSent()).isTrue();

		assertThat(repository.markCancelled(idOf(pickup), ReturnPickupStatus.SENT, null)).isTrue();
		assertThat(repository.markFinallySent(idOf(pickup), RUN)).as("cancelled meanwhile").isFalse();
	}

	@Test
	void leaveFinallySentRun_onlyFinallySentWithThatRun()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		assertThat(repository.leaveFinallySentRun(idOf(pickup), RUN, null)).as("not finally sent").isFalse();

		assertThat(repository.markFinallySent(idOf(pickup), RUN)).isTrue();
		assertThat(repository.leaveFinallySentRun(idOf(pickup), RUN, null)).isTrue();

		final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
		assertThat(stored.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(stored.isCT_FinalSent()).isFalse();
		assertThat(stored.getCT_StopKey()).isNull();
		assertThat(stored.getCT_RunDate()).isNull();
	}

	@Test
	void reKeyFinallySent_keepsFinalFlag_onlyFinallySentWithThatRun()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, RUN)).isTrue();
		final CTStopKey otherDepotKey = CTStopKey.ofString("20261229-N-4711-P-Mitte");
		assertThat(repository.reKeyFinallySent(idOf(pickup), RUN, otherDepotKey)).as("not finally sent").isFalse();

		assertThat(repository.markFinallySent(idOf(pickup), RUN)).isTrue();
		assertThat(repository.reKeyFinallySent(idOf(pickup), RUN, otherDepotKey)).isTrue();

		final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
		assertThat(stored.getCT_StopKey()).isEqualTo(otherDepotKey.getAsString());
		assertThat(stored.isCT_FinalSent()).isTrue();
		assertThat(stored.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
	}

	@Test
	void markCancelled_reKeyedToAnotherRun_false()
	{
		final I_M_ReturnPickup pickup = pickupInStatus(ReturnPickupStatus.OPEN);
		final CTRun laterRun = CTRun.of(RUN_DATE.plusDays(1), CTTourType.NIGHT, RUN_DATE.plusDays(2));
		assertThat(repository.markSent(idOf(pickup), pickup.getUpdated(), KEY, laterRun)).isTrue();

		assertThat(repository.markCancelled(idOf(pickup), ReturnPickupStatus.SENT, RUN)).isFalse();
		assertSentWith(repository.getById(idOf(pickup)), KEY, laterRun);

		assertThat(repository.markCancelled(idOf(pickup), ReturnPickupStatus.SENT, laterRun)).isTrue();
	}

	private static void assertSentWith(final I_M_ReturnPickup pickup, final CTStopKey key, final CTRun run)
	{
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_StopKey()).isEqualTo(key.getAsString());
		assertThat(CTRun.ofReturnPickupOrNull(pickup)).isEqualTo(run);
	}

	private I_M_ReturnPickup pickupInStatus(final ReturnPickupStatus status)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setQty(BigDecimal.ONE);
		pickup.setReturnPickupStatus(status.getCode());
		saveRecord(pickup);
		advanceClock();
		return pickup;
	}

	private void advanceClock()
	{
		now = now.plusSeconds(1);
		SystemTime.setFixedTimeSource(now.atZone(ZoneId.of("Europe/Berlin")));
	}

	@Test
	void getByIds_inTheGivenOrder()
	{
		final I_M_ReturnPickup first = pickup("K1", RUN_DATE);
		final I_M_ReturnPickup second = pickup("K2", RUN_DATE);

		assertThat(repository.getByIds(ImmutableList.of(idOf(second), idOf(first))))
				.extracting(I_M_ReturnPickup::getM_ReturnPickup_ID)
				.containsExactly(second.getM_ReturnPickup_ID(), first.getM_ReturnPickup_ID());
	}

	@Test
	void streamSelectable_openAndSentNotFinal()
	{
		final I_M_ReturnPickup open = withStatus(pickup("K1", RUN_DATE), ReturnPickupStatus.OPEN);
		final I_M_ReturnPickup sent = pickup("K2", RUN_DATE);
		final I_M_ReturnPickup finallySent = pickup("K3", RUN_DATE);
		finallySent.setIsCT_FinalSent(true);
		saveRecord(finallySent);
		withStatus(pickup("K4", RUN_DATE), ReturnPickupStatus.PICKED_UP);
		withStatus(pickup("K5", RUN_DATE), ReturnPickupStatus.RECEIVED);
		withStatus(pickup("K6", RUN_DATE), ReturnPickupStatus.CANCELLED);
		final I_M_ReturnPickup inactive = withStatus(pickup("K7", RUN_DATE), ReturnPickupStatus.OPEN);
		inactive.setIsActive(false);
		saveRecord(inactive);

		assertThat(repository.streamSelectable())
				.extracting(I_M_ReturnPickup::getM_ReturnPickup_ID)
				.containsExactly(open.getM_ReturnPickup_ID(), sent.getM_ReturnPickup_ID());
	}

	@Test
	void getFinallySentOfRun()
	{
		final I_M_ReturnPickup finallySent = pickup("K1", RUN_DATE);
		finallySent.setCT_TourType(CTTourType.NIGHT.getCode());
		finallySent.setIsCT_FinalSent(true);
		saveRecord(finallySent);
		final I_M_ReturnPickup otherTourType = pickup("K2", RUN_DATE);
		otherTourType.setCT_TourType(CTTourType.DAY.getCode());
		otherTourType.setIsCT_FinalSent(true);
		saveRecord(otherTourType);
		final I_M_ReturnPickup notFinal = pickup("K3", RUN_DATE);
		notFinal.setCT_TourType(CTTourType.NIGHT.getCode());
		saveRecord(notFinal);
		final I_M_ReturnPickup otherRunDate = pickup("K4", RUN_DATE.minusDays(1));
		otherRunDate.setCT_TourType(CTTourType.NIGHT.getCode());
		otherRunDate.setIsCT_FinalSent(true);
		saveRecord(otherRunDate);
		// picked up meanwhile: CT reported it done, it is not the run's to carry any more
		final I_M_ReturnPickup pickedUp = withStatus(pickup("K5", RUN_DATE), ReturnPickupStatus.PICKED_UP);
		pickedUp.setCT_TourType(CTTourType.NIGHT.getCode());
		pickedUp.setIsCT_FinalSent(true);
		saveRecord(pickedUp);

		assertThat(repository.getFinallySentOfRun(RUN_DATE, CTTourType.NIGHT))
				.extracting(I_M_ReturnPickup::getM_ReturnPickup_ID)
				.containsExactly(finallySent.getM_ReturnPickup_ID());
	}

	private static I_M_ReturnPickup withStatus(final I_M_ReturnPickup pickup, final ReturnPickupStatus status)
	{
		pickup.setReturnPickupStatus(status.getCode());
		saveRecord(pickup);
		return pickup;
	}

	private static ReturnPickupId idOf(final I_M_ReturnPickup pickup)
	{
		return ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID());
	}

	private static I_M_ReturnPickup pickup(final String stopKey, final LocalDate runDate)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setQty(BigDecimal.ONE);
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		pickup.setCT_StopKey(stopKey);
		pickup.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		saveRecord(pickup);
		return pickup;
	}
}
