package de.metas.handlingunits.picking.job.service.commands;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.picking.config.mobileui.PickAboveHUQtyPolicy;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.quantity.Quantitys;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.user.UserId;
import de.metas.util.collections.CollectionUtils;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.exceptions.NoUOMConversionException;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The HU qty in the picking line's UOM is given only when the job limits a pick to the HU qty ({@link PickAboveHUQtyPolicy#BLOCK});
 * then a missing UOM conversion is a user validation error, not an omitted value.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobService_ConvertToLineUOMIfPickLimitedToHUQty_Test
{
	private PickingJobTestHelper helper;
	private ProductId productId;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		final I_M_Product product = BusinessTestHelper.createProduct("P1", helper.uomEach);
		productId = ProductId.ofRepoId(product.getM_Product_ID());
		BusinessTestHelper.createUomKg();

		// one pack (COLI) is 8 pieces
		final UomId coliUomId = UomId.ofRepoId(BusinessTestHelper.createUOM("Pack", 0, X12DE355.COLI).getC_UOM_ID());
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(UomId.ofRepoId(helper.uomEach.getC_UOM_ID()))
				.toUomId(coliUomId)
				.fromToMultiplier(new BigDecimal("0.125"))
				.build());
	}

	private void setPickAboveHUQtyPolicy(final PickAboveHUQtyPolicy policy)
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.defaultPickingJobOptions(profile.getDefaultPickingJobOptions().toBuilder().pickAboveHUQtyPolicy(policy).build())
				.build());
	}

	private PickingJob createPickingJob()
	{
		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("30")
				.build();

		return helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.pickerId(UserId.ofRepoId(1234))
								.aggregationType(PickingJobAggregationType.SALES_ORDER)
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(true)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));
	}

	@Test
	void allow_noValue_evenWithoutUOMConversion()
	{
		setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.ALLOW);
		final PickingJob pickingJob = createPickingJob();
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThat(helper.pickingJobService.convertToLineUOMIfPickLimitedToHUQty(pickingJob.getId(), line.getId(), Quantitys.of(new BigDecimal("16"), X12DE355.KILOGRAM)))
				.isEmpty();
	}

	@Test
	void block_convertsToLineUOM()
	{
		setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final PickingJob pickingJob = createPickingJob();
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThat(helper.pickingJobService.convertToLineUOMIfPickLimitedToHUQty(pickingJob.getId(), line.getId(), Quantitys.of(new BigDecimal("16"), X12DE355.EACH)))
				.hasValueSatisfying(qty -> {
					assertThat(qty.toBigDecimal()).isEqualByComparingTo("16");
					assertThat(qty.getUomId()).isEqualTo(line.getQtyToPick().getUomId());
				});
	}

	@Test
	void block_convertsWithTheProductUOMConversion()
	{
		setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final PickingJob pickingJob = createPickingJob();
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThat(helper.pickingJobService.convertToLineUOMIfPickLimitedToHUQty(pickingJob.getId(), line.getId(), Quantitys.of(new BigDecimal("2"), X12DE355.COLI)))
				.hasValueSatisfying(qty -> {
					assertThat(qty.toBigDecimal()).isEqualByComparingTo("16");
					assertThat(qty.getUomId()).isEqualTo(line.getQtyToPick().getUomId());
				});
	}

	@Test
	void block_missingUOMConversion_isAnError()
	{
		setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final PickingJob pickingJob = createPickingJob();
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThatThrownBy(() -> helper.pickingJobService.convertToLineUOMIfPickLimitedToHUQty(pickingJob.getId(), line.getId(), Quantitys.of(new BigDecimal("16"), X12DE355.KILOGRAM)))
				.isInstanceOf(NoUOMConversionException.class)
				// shown to the picker as is: the missing conversion is master data the user can have fixed
				.satisfies(ex -> assertThat(AdempiereException.isUserValidationError(ex)).isTrue());
	}
}
