package de.metas.connecttransport.pickup;

import de.metas.connecttransport.model.I_M_ReturnPickup;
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
