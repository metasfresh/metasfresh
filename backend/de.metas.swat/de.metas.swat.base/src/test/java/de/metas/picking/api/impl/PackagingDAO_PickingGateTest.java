package de.metas.picking.api.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.PackageableQuery;
import de.metas.picking.api.PickingGate;
import de.metas.picking.api.PickingGates;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A picking gate (a Spring bean) holds shipment schedules back from picking: a query that asks for only the released ones does not list the
 * others, and the job start asks the gates to confirm the schedules it is about to pick.
 */
public class PackagingDAO_PickingGateTest
{
	private static final ShipmentScheduleId RELEASED = ShipmentScheduleId.ofRepoId(101);
	private static final ShipmentScheduleId HELD_BACK = ShipmentScheduleId.ofRepoId(102);

	private PackagingDAO packagingDAO;
	private int uomId;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		packagingDAO = new PackagingDAO();

		final I_C_UOM uom = newInstance(I_C_UOM.class);
		uom.setUOMSymbol("PCE");
		saveRecord(uom);
		uomId = uom.getC_UOM_ID();

		createPackageable(RELEASED);
		createPackageable(HELD_BACK);
	}

	@Test
	public void onlyReleasedForPicking_leavesOutWhatAGateHoldsBack()
	{
		SpringContextHolder.registerJUnitBean(PickingGates.class, new PickingGates(Optional.of(ImmutableList.of(new HoldBackGate(HELD_BACK)))));

		assertThat(streamScheduleIds(PackageableQuery.builder().onlyReleasedForPicking(true).build())).containsExactly(RELEASED);
	}

	@Test
	public void withoutOnlyReleasedForPicking_listsEverything()
	{
		SpringContextHolder.registerJUnitBean(PickingGates.class, new PickingGates(Optional.of(ImmutableList.of(new HoldBackGate(HELD_BACK)))));

		assertThat(streamScheduleIds(PackageableQuery.builder().build())).containsExactlyInAnyOrder(RELEASED, HELD_BACK);
	}

	@Test
	public void withoutAnyGate_onlyReleasedForPicking_listsEverything()
	{
		assertThat(streamScheduleIds(PackageableQuery.builder().onlyReleasedForPicking(true).build())).containsExactlyInAnyOrder(RELEASED, HELD_BACK);
	}

	@Test
	public void assertReleasedForPicking_failsWithTheGatesMessage()
	{
		SpringContextHolder.registerJUnitBean(PickingGates.class, new PickingGates(Optional.of(ImmutableList.of(new HoldBackGate(HELD_BACK)))));

		packagingDAO.assertReleasedForPicking(ImmutableSet.of(RELEASED));
		assertThatThrownBy(() -> packagingDAO.assertReleasedForPicking(ImmutableSet.of(RELEASED, HELD_BACK)))
				.hasMessageContaining("held back: " + HELD_BACK.getRepoId());
	}

	private ImmutableList<ShipmentScheduleId> streamScheduleIds(final PackageableQuery query)
	{
		return packagingDAO.stream(query).map(Packageable::getShipmentScheduleId).collect(ImmutableList.toImmutableList());
	}

	private void createPackageable(final ShipmentScheduleId shipmentScheduleId)
	{
		final I_M_Packageable_V record = newInstance(I_M_Packageable_V.class);
		record.setM_ShipmentSchedule_ID(shipmentScheduleId.getRepoId());
		record.setAD_Org_ID(1);
		record.setC_BPartner_Customer_ID(2);
		record.setC_BPartner_Location_ID(3);
		record.setHandOver_Partner_ID(2);
		record.setHandOver_Location_ID(3);
		record.setM_Warehouse_ID(4);
		record.setM_Product_ID(5);
		record.setProductValue("P5");
		record.setProductName("Product 5");
		record.setC_UOM_ID(uomId);
		record.setQtyOrdered(BigDecimal.TEN);
		record.setQtyToDeliver(BigDecimal.TEN);
		record.setQtyDelivered(BigDecimal.ZERO);
		record.setQtyPickedAndDelivered(BigDecimal.ZERO);
		record.setQtyPickedNotDelivered(BigDecimal.ZERO);
		record.setQtyPickedPlanned(BigDecimal.ZERO);
		saveRecord(record);
	}

	/** Holds back the given schedule; an in-memory filter, as the gates of real modules filter in SQL */
	private static class HoldBackGate implements PickingGate
	{
		@NonNull private final ShipmentScheduleId heldBack;

		private HoldBackGate(@NonNull final ShipmentScheduleId heldBack) {this.heldBack = heldBack;}

		@Override
		public IQueryFilter<I_M_Packageable_V> createReleasedFilter()
		{
			return record -> record.getM_ShipmentSchedule_ID() != heldBack.getRepoId();
		}

		@Override
		public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
		{
			if (shipmentScheduleIds.contains(heldBack))
			{
				throw new AdempiereException("held back: " + heldBack.getRepoId());
			}
		}
	}
}
