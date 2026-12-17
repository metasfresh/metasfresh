package de.metas.manufacturing.workflows_api;

import de.metas.business.BusinessTestHelper;
import de.metas.i18n.TranslatableStrings;
import de.metas.manufacturing.job.model.FinishedGoodsReceiveLine;
import de.metas.product.ProductId;
import de.metas.quantity.Quantitys;
import de.metas.uom.UomId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.PPOrderBOMLineId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManufacturingRestServiceTest
{
	private UomId uomId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		uomId = UomId.ofRepoId(BusinessTestHelper.createUOM("Kg", 3).getC_UOM_ID());
	}

	private FinishedGoodsReceiveLine coProductLine(final boolean allowManualReceipt)
	{
		return FinishedGoodsReceiveLine.builder()
				.productId(ProductId.ofRepoId(2))
				.productName(TranslatableStrings.constant("rework"))
				.productValue("CP")
				.attributes(ImmutableAttributeSet.EMPTY)
				.qtyToReceive(Quantitys.of(BigDecimal.TEN, uomId))
				.qtyReceived(Quantitys.zero(uomId))
				.coProductBOMLineId(PPOrderBOMLineId.ofRepoId(3))
				.allowManualReceipt(allowManualReceipt)
				.build();
	}

	@Test
	void manualReceiptIsRefused_forAnAutomaticallyReceivedLine()
	{
		assertThatThrownBy(() -> ManufacturingRestService.assertManualReceiptAllowed(coProductLine(false)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("ReceiveAsIssued");
	}

	@Test
	void manualReceiptIsAccepted_forAnOrdinaryLine()
	{
		assertThatCode(() -> ManufacturingRestService.assertManualReceiptAllowed(coProductLine(true))).doesNotThrowAnyException();
	}
}
