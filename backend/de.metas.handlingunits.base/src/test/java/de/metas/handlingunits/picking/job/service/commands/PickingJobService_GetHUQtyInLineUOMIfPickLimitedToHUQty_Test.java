package de.metas.handlingunits.picking.job.service.commands;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.picking.config.mobileui.PickAboveHUQtyPolicy;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The HU qty in the picking line's UOM is given only when the job limits a pick to the HU qty ({@link PickAboveHUQtyPolicy#BLOCK});
 * it is read from the HU's storage, and a missing UOM conversion is then a user validation error, not an omitted value.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobService_GetHUQtyInLineUOMIfPickLimitedToHUQty_Test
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

	private HuId createVHU(final String qty, final X12DE355 uom)
	{
		return helper.createHU(HuPackingInstructionsId.VIRTUAL, productId, Quantitys.of(new BigDecimal(qty), uom));
	}

	private Optional<Quantity> getHUQtyInLineUOM(final PickingJob pickingJob, final HuId huId)
	{
		return getHUQtyInLineUOM(pickingJob, huId, PickingJobTestHelper.PICKER_ID);
	}

	private Optional<Quantity> getHUQtyInLineUOM(final PickingJob pickingJob, final HuId huId, final UserId callerId)
	{
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());
		return helper.pickingJobService.getHUQtyInLineUOMIfPickLimitedToHUQty(pickingJob.getId(), line.getId(), huId, callerId);
	}

	@Test
	void allow_noValue()
	{
		helper.setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.ALLOW);
		final HuId huId = createVHU("16", X12DE355.EACH);
		final PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "30");

		assertThat(getHUQtyInLineUOM(pickingJob, huId)).isEmpty();
	}

	@Test
	void block_givesTheHUQtyInLineUOM()
	{
		helper.setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final HuId huId = createVHU("16", X12DE355.EACH);
		final PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "30");
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThat(getHUQtyInLineUOM(pickingJob, huId))
				.hasValueSatisfying(qty -> {
					assertThat(qty.toBigDecimal()).isEqualByComparingTo("16");
					assertThat(qty.getUomId()).isEqualTo(line.getQtyToPick().getUomId());
				});
	}

	@Test
	void block_convertsWithTheProductUOMConversion()
	{
		helper.setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final HuId huId = createVHU("2", X12DE355.COLI);
		final PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "30");
		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());

		assertThat(getHUQtyInLineUOM(pickingJob, huId))
				.hasValueSatisfying(qty -> {
					assertThat(qty.toBigDecimal()).isEqualByComparingTo("16");
					assertThat(qty.getUomId()).isEqualTo(line.getQtyToPick().getUomId());
				});
	}

	@Test
	void block_missingUOMConversion_isAnError()
	{
		helper.setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final HuId huId = createVHU("16", X12DE355.KILOGRAM);
		final PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "30");

		assertThatThrownBy(() -> getHUQtyInLineUOM(pickingJob, huId))
				.isInstanceOf(NoUOMConversionException.class)
				// shown to the picker as is: the missing conversion is master data the user can have fixed
				.satisfies(ex -> assertThat(AdempiereException.isUserValidationError(ex)).isTrue());
	}

	@Test
	void callerWhoMayNotEditTheJob_isRefused()
	{
		helper.setPickAboveHUQtyPolicy(PickAboveHUQtyPolicy.BLOCK);
		final HuId huId = createVHU("16", X12DE355.EACH);
		final PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "30");

		assertThatThrownBy(() -> getHUQtyInLineUOM(pickingJob, huId, UserId.ofRepoId(999)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("Can be edited only by the user who locked the job");
	}
}
