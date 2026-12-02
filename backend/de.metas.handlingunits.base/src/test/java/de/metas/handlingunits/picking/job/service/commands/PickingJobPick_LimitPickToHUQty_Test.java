package de.metas.handlingunits.picking.job.service.commands;

import de.metas.business.BusinessTestHelper;
import de.metas.document.DocBaseAndSubType;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.handlingunits.inventory.InventoryTestHelper;
import de.metas.handlingunits.picking.config.mobileui.PickAboveHUQtyPolicy;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.service.PickingJobService;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Inventory;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A mobile pick of 30 from an HU holding 16, driven through {@link PickingJobService#processStepEvent} (the path the mobile UI calls).
 * With the picking profile's {@link PickAboveHUQtyPolicy#BLOCK} the pick is refused and no virtual inventory is created.
 * <p>
 * The {@link PickAboveHUQtyPolicy#ALLOW} case (the missing qty is made up by a virtual inventory) needs a completed inventory document,
 * which this in-memory fixture does not provide, so it is not tested here.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobPick_LimitPickToHUQty_Test
{
	private static final UserId PICKER_ID = UserId.ofRepoId(1234);

	private PickingJobTestHelper helper;
	private ProductId productId;
	private HUInfo hu16;
	private IQueryBL queryBL;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		queryBL = Services.get(IQueryBL.class);
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		final I_M_Product product = BusinessTestHelper.createProduct("P1", helper.uomEach);
		productId = ProductId.ofRepoId(product.getM_Product_ID());

		// lets a pick that wrongly goes down the "make up the missing qty" path create its virtual inventory, so the assertions below see it
		InventoryTestHelper.createDocType(DocBaseAndSubType.of(DocBaseType.MaterialPhysicalInventory, DocSubType.VirtualInventory));
	}

	private void setPickAboveHUQtyPolicy(final PickAboveHUQtyPolicy policy)
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.defaultPickingJobOptions(profile.getDefaultPickingJobOptions().toBuilder().pickAboveHUQtyPolicy(policy).build())
				.build());
	}

	/**
	 * Picking any HU, like the mobile pick by scanning an HU code: the job has no planned steps, so the HU is not checked at job creation.
	 */
	private PickingJob createPickingJob_HU16_LineQty30()
	{
		hu16 = helper.createVHUInfo(productId, "16", "QR-HU16");

		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		final Packageable packageable = helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("30")
				.build();
		assertThat(packageable).isNotNull();

		return helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.pickerId(PICKER_ID)
								.aggregationType(PickingJobAggregationType.SALES_ORDER)
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(true)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));
	}

	private PickingJob pick30(final PickingJob pickingJob)
	{
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		return helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(hu16.getQrCode().toScannedCode())
				.qtyPicked(new BigDecimal("30"))
				.build());
	}

	private int countVirtualInventories(final PickingJob pickingJob)
	{
		return queryBL.createQueryBuilder(I_M_Inventory.class)
				.addEqualsFilter(I_M_Inventory.COLUMNNAME_M_Picking_Job_ID, pickingJob.getId())
				.create()
				.count();
	}

	@Test
	void limitOn_pickAboveHUQty_isRefused_andNoInventoryIsCreated()
	{
		setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final PickingJob pickingJob = createPickingJob_HU16_LineQty30();

		assertThatThrownBy(() -> pick30(pickingJob))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("PICK_QTY_EXCEEDS_HU_QTY_ERROR_MSG");

		assertThat(countVirtualInventories(pickingJob)).isZero();
	}
}
