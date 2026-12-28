package de.metas.handlingunits.picking.job.service.commands;

import com.google.common.collect.ImmutableList;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.picking.job.model.PickingJobCandidate;
import de.metas.handlingunits.picking.job.model.PickingJobQuery;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import de.metas.picking.api.PickingGate;
import de.metas.picking.api.PickingGates;
import de.metas.product.ProductId;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A picking gate that holds back an order: mobile picking does not offer it, and a job start (from a list that is older than the gate's
 * state) fails with the gate's message.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJob_PickingGate_Test
{
	private PickingJobTestHelper helper;
	private ProductId productId;
	private boolean isHoldingBack;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		final I_M_Product product = BusinessTestHelper.createProduct("P1", helper.uomEach);
		productId = ProductId.ofRepoId(product.getM_Product_ID());
		helper.createVHU(productId, "10");

		SpringContextHolder.registerJUnitBean(PickingGates.class, new PickingGates(Optional.of(ImmutableList.of(new SwitchableGate()))));
	}

	@Test
	void heldBack_jobStartFailsWithTheGatesMessage()
	{
		isHoldingBack = true;

		assertThatThrownBy(() -> helper.createPickingJobForOneOrderLine(productId, "10"))
				.hasMessageContaining("held back by the test gate");
	}

	@Test
	void notHeldBack_jobStarts()
	{
		isHoldingBack = false;

		assertThat(helper.createPickingJobForOneOrderLine(productId, "10").getLines()).hasSize(1);
	}

	@Test
	void heldBack_notOfferedForPicking()
	{
		helper.packageable()
				.orderAndLineId(helper.createOrderAndLineId("SO1"))
				.productId(productId)
				.qtyToDeliver("10")
				.build();

		isHoldingBack = false;
		assertThat(streamCandidates()).hasSize(1);

		isHoldingBack = true;
		assertThat(streamCandidates()).isEmpty();
	}

	private ImmutableList<PickingJobCandidate> streamCandidates()
	{
		return helper.pickingJobService.streamPickingJobCandidates(PickingJobQuery.builder().userId(PickingJobTestHelper.PICKER_ID).build())
				.collect(ImmutableList.toImmutableList());
	}

	/** Holds back everything while {@link #isHoldingBack} is set */
	private class SwitchableGate implements PickingGate
	{
		@Override
		public @NonNull IQueryFilter<I_M_Packageable_V> createReleasedFilter()
		{
			final boolean isHoldingBackNow = isHoldingBack;
			return record -> !isHoldingBackNow;
		}

		@Override
		public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
		{
			if (isHoldingBack)
			{
				throw new AdempiereException("held back by the test gate: "
						+ shipmentScheduleIds.stream().map(id -> String.valueOf(id.getRepoId())).collect(Collectors.joining(",")));
			}
		}
	}
}
