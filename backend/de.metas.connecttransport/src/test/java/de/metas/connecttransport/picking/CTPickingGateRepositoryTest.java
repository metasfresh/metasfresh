package de.metas.connecttransport.picking;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTShippingTypeFilter;
import de.metas.connecttransport.send.CTSqlCondition;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import org.adempiere.ad.dao.ISqlQueryFilter;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The gate decides which schedules are Connect-Transport schedules with the same replaceable {@link CTShippingTypeFilter} the send and the manual
 * release use, not with a rule of its own. The rule itself is SQL (the in-memory test DB cannot run it); it is covered by the picking-gate cucumber
 * scenarios.
 */
public class CTPickingGateRepositoryTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void gateUsesTheShippingTypeFilterToTellConnectTransportSchedules()
	{
		final CTShippingTypeFilter replacedFilter = new CTShippingTypeFilter()
		{
			@Override
			public boolean isCTShippingType(@NonNull final ShipmentScheduleId shipmentScheduleId)
			{
				throw new AssertionError("the gate's list filter is SQL");
			}

			@Override
			public CTSqlCondition toSqlCondition(@NonNull final String shipmentScheduleAlias)
			{
				// an OR must not escape the gate's other conditions
				return CTSqlCondition.of(shipmentScheduleAlias + ".MarkerColumn = ? OR " + shipmentScheduleAlias + ".OtherColumn = 1", ImmutableList.of("marker"));
			}
		};

		final ISqlQueryFilter filter = (ISqlQueryFilter)new CTPickingGateRepository(replacedFilter).createReleasedFilter();

		assertThat(filter.getSql()).contains("AND (ct_ss.MarkerColumn = ? OR ct_ss.OtherColumn = 1) AND").doesNotContain("ShipperGateway");
		assertThat(filter.getSqlParams(null)).containsExactly("marker", CTPlanningStatus.DELIVERED.getCode());
	}
}
