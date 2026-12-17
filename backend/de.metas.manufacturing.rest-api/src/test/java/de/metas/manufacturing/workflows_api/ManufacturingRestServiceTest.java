package de.metas.manufacturing.workflows_api;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.business.BusinessTestHelper;
import de.metas.common.util.time.SystemTime;
import de.metas.manufacturing.job.model.FinishedGoodsReceive;
import de.metas.manufacturing.job.model.ManufacturingJobActivity;
import de.metas.manufacturing.job.model.ManufacturingJobActivityId;
import de.metas.material.planning.pporder.PPAlwaysAvailableToUser;
import de.metas.material.planning.pporder.PPRoutingActivityType;
import org.adempiere.warehouse.WarehouseId;
import org.eevolution.api.PPOrderRoutingActivityId;
import org.eevolution.api.PPOrderRoutingActivityStatus;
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

import de.metas.manufacturing.job.model.ManufacturingJob;
import de.metas.manufacturing.job.service.ManufacturingJobService;
import de.metas.manufacturing.workflows_api.rest_api.json.JsonManufacturingOrderEvent;
import org.eevolution.api.PPOrderId;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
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

	private ManufacturingJob job(final PPOrderId ppOrderId, final String documentNo)
	{
		final PPOrderRoutingActivityId routingActivityId = PPOrderRoutingActivityId.ofRepoId(ppOrderId, 1);
		return ManufacturingJob.builder()
				.ppOrderId(ppOrderId)
				.documentNo(documentNo)
				.allowUserReporting(true)
				.dateStartSchedule(SystemTime.asZonedDateTime())
				.warehouseId(WarehouseId.ofRepoId(1))
				.activities(ImmutableList.of(ManufacturingJobActivity.builder()
						.id(ManufacturingJobActivityId.of(routingActivityId))
						.name("Receive")
						.type(PPRoutingActivityType.MaterialReceipt)
						.finishedGoodsReceive(FinishedGoodsReceive.builder().linesById(ImmutableMap.of()).build())
						.orderRoutingActivityId(routingActivityId)
						.routingActivityStatus(PPOrderRoutingActivityStatus.NOT_STARTED)
						.alwaysAvailableToUser(PPAlwaysAvailableToUser.DEFAULT)
						.build()))
				.build();
	}

	@Test
	void processEvent_issueTo_returnsTheJobReloadedAfterTheIssue()
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(10);
		final ManufacturingJob jobBeforeIssue = job(ppOrderId, "before");
		final ManufacturingJob jobAfterIssueInMemory = job(ppOrderId, "in memory");
		final ManufacturingJob jobReloaded = job(ppOrderId, "reloaded");

		final ManufacturingJobService jobService = mock(ManufacturingJobService.class);
		when(jobService.issueRawMaterials(any(), any())).thenReturn(jobAfterIssueInMemory);
		when(jobService.getJobById(ppOrderId)).thenReturn(jobReloaded);

		final ManufacturingJob result = new ManufacturingRestService(jobService).processEvent(
				jobBeforeIssue,
				JsonManufacturingOrderEvent.builder()
						.wfProcessId("mfg-10")
						.wfActivityId("1")
						.issueTo(JsonManufacturingOrderEvent.IssueTo.builder()
								.issueStepId("1")
								.huQRCode("qr")
								.qtyIssued(BigDecimal.ONE)
								.build())
						.build());

		// the receipts booked automatically by the issue are only in the reloaded job
		assertThat(result).isSameAs(jobReloaded);
	}
}
