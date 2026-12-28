package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTTourType;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class ReturnPickupRepositoryTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 28);

	private ReturnPickupRepository repository;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		repository = new ReturnPickupRepository();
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
