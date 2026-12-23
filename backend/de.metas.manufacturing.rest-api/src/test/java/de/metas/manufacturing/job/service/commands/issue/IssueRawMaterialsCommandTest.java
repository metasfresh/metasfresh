package de.metas.manufacturing.job.service.commands.issue;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import de.metas.business.BusinessTestHelper;
import de.metas.common.util.time.SystemTime;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.picking.QtyRejectedReasonCode;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueSchedule;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleId;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleProcessRequest;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleService;
import de.metas.i18n.TranslatableStrings;
import de.metas.manufacturing.config.MobileUIManufacturingConfig;
import de.metas.manufacturing.config.MobileUIManufacturingConfigRepository;
import de.metas.manufacturing.job.model.HUInfo;
import de.metas.manufacturing.job.model.LocatorInfo;
import de.metas.manufacturing.job.model.RawMaterialsIssueStep;
import de.metas.manufacturing.job.service.ManufacturingJobLoaderAndSaver;
import de.metas.manufacturing.job.service.ManufacturingJobLoaderAndSaverSupportingServices;
import de.metas.material.planning.pporder.PPRoutingActivityType;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.OptionalBoolean;
import de.metas.util.Services;
import de.metas.util.lang.SeqNo;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.qrcode.LocatorQRCode;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderRoutingActivityId;
import org.eevolution.api.PPOrderRoutingActivityStatus;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.I_PP_Order_Node;
import org.eevolution.model.I_PP_Order_Workflow;
import org.eevolution.model.X_PP_Order_Workflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.ZoneOffset;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IssueRawMaterialsCommandTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
	}

	@Nested
	class assertEmptyingAllowed
	{
		// IMPORTANT: plain string, not a reference to the private IssueRawMaterialsCommand.MSG_EmptyingNotAllowedForHU
		// field, so a refactoring that silently changes the message key also breaks this test.
		private static final String MSG_EMPTYING_NOT_ALLOWED_FOR_HU = "de.metas.manufacturing.job.service.EmptyingNotAllowedForHU";

		private RawMaterialsIssueStep stepWithAllowEmptying(final boolean isAllowEmptying)
		{
			final I_C_UOM uom = newInstance(I_C_UOM.class);
			uom.setUOMSymbol("Ea");
			final Quantity qty = Quantity.of(BigDecimal.TEN, uom);

			return RawMaterialsIssueStep.builder()
					.id(PPOrderIssueScheduleId.ofRepoId(1))
					.productId(ProductId.ofRepoId(1))
					.productName(TranslatableStrings.constant("Test product"))
					.qtyToIssue(qty)
					.issueFromLocator(LocatorInfo.builder()
							.id(LocatorId.ofRepoId(1, 1))
							.caption("Loc")
							.qrCode(LocatorQRCode.builder().locatorId(LocatorId.ofRepoId(1, 1)).caption("Loc").build())
							.build())
					.issueFromHU(HUInfo.builder()
							.id(HuId.ofRepoId(1))
							.huCapacity(qty)
							.build())
					.isAllowEmptying(isAllowEmptying)
					.build();
		}

		private MobileUIManufacturingConfig configWithOffer(final boolean offerEmptyingHUs)
		{
			return MobileUIManufacturingConfig.builder()
					.isScanResourceRequired(OptionalBoolean.FALSE)
					.isAllowIssuingAnyHU(OptionalBoolean.FALSE)
					.editableAttributeCodesInOrder(ImmutableList.of())
					.isAllowFinishedGoodsReceiveToLU(OptionalBoolean.UNKNOWN)
					.isAllowFinishedGoodsReceiveToTU(OptionalBoolean.UNKNOWN)
					.isSkipFinishedGoodsReceiveTargetStep(OptionalBoolean.UNKNOWN)
					.isCaptureCatchWeightAtReceipt(OptionalBoolean.UNKNOWN)
					.isAllowReceiveWithoutPackingItem(OptionalBoolean.UNKNOWN)
					.isAllowEmptyingHUs(offerEmptyingHUs ? OptionalBoolean.TRUE : OptionalBoolean.FALSE)
					.build();
		}

		@Test
		void reasonNotEmptied_doesNotThrow_evenWhenStepAndConfigWouldRefuse()
		{
			IssueRawMaterialsCommand.assertEmptyingAllowed(stepWithAllowEmptying(false), configWithOffer(false), null);
			// no exception
		}

		@Test
		void stepEligible_configOffers_doesNotThrow()
		{
			IssueRawMaterialsCommand.assertEmptyingAllowed(stepWithAllowEmptying(true), configWithOffer(true), QtyRejectedReasonCode.EMPTIED);
			// no exception
		}

		@Test
		void stepNotEligible_configOffers_throws()
		{
			assertThatThrownBy(() -> IssueRawMaterialsCommand.assertEmptyingAllowed(stepWithAllowEmptying(false), configWithOffer(true), QtyRejectedReasonCode.EMPTIED))
					.isInstanceOf(AdempiereException.class)
					.extracting(e -> ((AdempiereException)e).getErrorCode())
					.isEqualTo(MSG_EMPTYING_NOT_ALLOWED_FOR_HU);
		}

		@Test
		void stepEligible_configDoesNotOffer_throws()
		{
			assertThatThrownBy(() -> IssueRawMaterialsCommand.assertEmptyingAllowed(stepWithAllowEmptying(true), configWithOffer(false), QtyRejectedReasonCode.EMPTIED))
					.isInstanceOf(AdempiereException.class)
					.extracting(e -> ((AdempiereException)e).getErrorCode())
					.isEqualTo(MSG_EMPTYING_NOT_ALLOWED_FOR_HU);
		}

		// An ALTERNATIVE (non-FEFO) step that is a pallet-nested TU (not top-level) must stay locked: a
		// replayed/crafted EMPTIED on it is refused even though the TU itself is emptying-eligible.
		private RawMaterialsIssueStep alternativeStep(final boolean isAllowEmptying, final boolean isTopLevelHU)
		{
			final I_C_UOM uom = newInstance(I_C_UOM.class);
			uom.setUOMSymbol("Ea");
			final Quantity qty = Quantity.of(BigDecimal.TEN, uom);

			return RawMaterialsIssueStep.builder()
					.id(PPOrderIssueScheduleId.ofRepoId(1))
					.isAlternativeIssue(true)
					.productId(ProductId.ofRepoId(1))
					.productName(TranslatableStrings.constant("Test product"))
					.qtyToIssue(qty)
					.issueFromLocator(LocatorInfo.builder()
							.id(LocatorId.ofRepoId(1, 1))
							.caption("Loc")
							.qrCode(LocatorQRCode.builder().locatorId(LocatorId.ofRepoId(1, 1)).caption("Loc").build())
							.build())
					.issueFromHU(HUInfo.builder()
							.id(HuId.ofRepoId(1))
							.huCapacity(qty)
							.build())
					.isAllowEmptying(isAllowEmptying)
					.isIssueFromTopLevelHU(isTopLevelHU)
					.build();
		}

		@Test
		void alternativeStep_notTopLevelHU_throws()
		{
			assertThatThrownBy(() -> IssueRawMaterialsCommand.assertEmptyingAllowed(alternativeStep(true, false), configWithOffer(true), QtyRejectedReasonCode.EMPTIED))
					.isInstanceOf(AdempiereException.class)
					.extracting(e -> ((AdempiereException)e).getErrorCode())
					.isEqualTo(MSG_EMPTYING_NOT_ALLOWED_FOR_HU);
		}

		@Test
		void alternativeStep_topLevelHU_doesNotThrow()
		{
			IssueRawMaterialsCommand.assertEmptyingAllowed(alternativeStep(true, true), configWithOffer(true), QtyRejectedReasonCode.EMPTIED);
			// no exception: a free-standing top-level alternative HU is the feature's intended empty target
		}
	}

	@Nested
	class assertWithinRemainingDemand
	{
		// IMPORTANT: plain string, not a reference to the private
		// IssueRawMaterialsCommand.MSG_CannotIssueMoreThanRemainingDemand field, so a refactoring that
		// silently changes the message key also breaks this test.
		private static final String MSG_CANNOT_ISSUE_MORE_THAN_REMAINING = "de.metas.manufacturing.job.service.CannotIssueMoreThanRemainingDemand";

		private RawMaterialsIssueStep step()
		{
			final I_C_UOM uom = newInstance(I_C_UOM.class);
			uom.setUOMSymbol("Ea");
			final Quantity qty = Quantity.of(BigDecimal.TEN, uom);

			return RawMaterialsIssueStep.builder()
					.id(PPOrderIssueScheduleId.ofRepoId(1))
					.productId(ProductId.ofRepoId(1))
					.productName(TranslatableStrings.constant("Test product"))
					.qtyToIssue(qty)
					.issueFromLocator(LocatorInfo.builder()
							.id(LocatorId.ofRepoId(1, 1))
							.caption("Loc")
							.qrCode(LocatorQRCode.builder().locatorId(LocatorId.ofRepoId(1, 1)).caption("Loc").build())
							.build())
					.issueFromHU(HUInfo.builder()
							.id(HuId.ofRepoId(1))
							.huCapacity(qty)
							.build())
					.build();
		}

		private Quantity qty(final String value)
		{
			final I_C_UOM uom = newInstance(I_C_UOM.class);
			uom.setUOMSymbol("kg");
			return Quantity.of(new BigDecimal(value), uom);
		}

		@Test
		void qtyIssuedBelowRemaining_doesNotThrow()
		{
			IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("10"), new BigDecimal("9"));
			// no exception
		}

		@Test
		void qtyIssuedEqualsRemaining_doesNotThrow()
		{
			IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("10"), new BigDecimal("10"));
			// no exception: issuing exactly the remaining demand is allowed
		}

		@Test
		void qtyIssuedExceedsRemaining_throws()
		{
			assertThatThrownBy(() -> IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("10"), new BigDecimal("11")))
					.isInstanceOf(AdempiereException.class)
					.extracting(e -> ((AdempiereException)e).getErrorCode())
					.isEqualTo(MSG_CANNOT_ISSUE_MORE_THAN_REMAINING);
		}

		@Test
		void qtyIssuedWithFloatNoiseAtBoundary_doesNotThrow()
		{
			// an on-scale weightable issue can arrive as 5.200000000000001 (unrounded JS subtraction); the
			// float-noise tolerance absorbs it, so it is not refused as an over-issue.
			IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("5.2"), new BigDecimal("5.200000000000001"));
			// no exception
		}

		@Test
		void qtyIssuedFractionallyOver_throws()
		{
			// a real sub-unit over-issue (0.4 over a demand of 10) must be refused regardless of UOM
			// precision -- a UOM-precision HALF_UP round would have admitted it at precision 0.
			assertThatThrownBy(() -> IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("10"), new BigDecimal("10.4")))
					.isInstanceOf(AdempiereException.class);
		}

		@Test
		void qtyIssuedEqualsFinerScaledRemaining_doesNotThrow()
		{
			// issuing exactly a finer-scaled remaining demand (5.25) must be allowed -- a UOM-precision round
			// of the request could have pushed it above the ceiling and falsely refused it.
			IssueRawMaterialsCommand.assertWithinRemainingDemand(step(), qty("5.25"), new BigDecimal("5.25"));
			// no exception
		}
	}

	/** Component 10 kg and a Variant without quantity, which may replace it: they share the 10 kg. */
	@Nested
	class execute_variantGroup
	{
		private static final int NODE_AD_WF_NODE_ID = 1;

		private I_C_UOM uomKg;
		private PPOrderId ppOrderId;
		private I_PP_Order_Node node;
		private I_PP_Order_BOMLine component;
		private I_PP_Order_BOMLine variant;
		private PPOrderIssueSchedule schedule;

		private PPOrderIssueScheduleService issueScheduleService;
		private ManufacturingJobLoaderAndSaverSupportingServices supportingServices;

		@BeforeEach
		void beforeEach()
		{
			uomKg = BusinessTestHelper.createUOM("Kg", 3);
			ppOrderId = createOrder();
			node = createRawMaterialsIssueNode();
			component = createBOMLine(BOMComponentType.Component, "10");
			variant = createBOMLine(BOMComponentType.Variant, "0");

			issueScheduleService = mock(PPOrderIssueScheduleService.class);
			when(issueScheduleService.issue(any())).thenAnswer(invocation -> issue(invocation.getArgument(0)));

			// everything about HUs is irrelevant here
			supportingServices = spy(ManufacturingJobLoaderAndSaverSupportingServices.newInstanceForUnitTesting());
			doReturn(ZoneOffset.UTC).when(supportingServices).getTimeZone(any());
			doReturn("Loc").when(supportingServices).getLocatorName(any());
			doReturn(null).when(supportingServices).getFirstQRCodeByHuId(any());
			doReturn(Quantity.of("10", uomKg)).when(supportingServices).getHUCapacity(any(), any(), any());
			doReturn(false).when(supportingServices).isEmptyingEligible(any());
			doReturn(true).when(supportingServices).isTopLevelHU(any());
			doAnswer(invocation -> ImmutableListMultimap.of(schedule.getPpOrderBOMLineId(), schedule)).when(supportingServices).getIssueSchedules(any());
		}

		@Test
		void allIssuedOnTheComponent_activityIsStoredAsCompleted()
		{
			schedule = scheduleFor(component);
			issueOnMobile("10");
			assertThat(getStoredStatus()).isEqualTo(PPOrderRoutingActivityStatus.COMPLETED);
		}

		@Test
		void allIssuedOnTheVariant_activityIsStoredAsCompleted()
		{
			schedule = scheduleFor(variant);
			issueOnMobile("10");
			assertThat(getStoredStatus()).isEqualTo(PPOrderRoutingActivityStatus.COMPLETED);
		}

		@Test
		void somethingLeft_activityIsStoredAsInProgress()
		{
			schedule = scheduleFor(variant);
			issueOnMobile("4");
			assertThat(getStoredStatus()).isEqualTo(PPOrderRoutingActivityStatus.IN_PROGRESS);
		}

		/** Only a variant group makes an issue complete another line. */
		@Test
		void jobIsLoadedAgain_onlyIfTheOrderHasAVariantGroup()
		{
			schedule = scheduleFor(component);
			issueOnMobile("4");
			verify(supportingServices, times(2)).getIssueSchedules(any()); // the test itself loads the job once

			component.setVariantGroup(null);
			InterfaceWrapperHelper.saveRecord(component);
			variant.setVariantGroup(null);
			InterfaceWrapperHelper.saveRecord(variant);
			clearInvocations(supportingServices);
			schedule = scheduleFor(component);
			issueOnMobile("5");
			verify(supportingServices, times(1)).getIssueSchedules(any());
		}

		private void issueOnMobile(final String qty)
		{
			IssueRawMaterialsCommand.builder()
					.trxManager(Services.get(ITrxManager.class))
					.ppOrderIssueScheduleService(issueScheduleService)
					.loadingAndSavingSupportServices(supportingServices)
					.ppOrderBL(Services.get(IHUPPOrderBL.class))
					.mobileUIManufacturingConfigRepository(mock(MobileUIManufacturingConfigRepository.class))
					.job(new ManufacturingJobLoaderAndSaver(supportingServices).load(ppOrderId))
					.request(PPOrderIssueScheduleProcessRequest.builder()
							.activityId(PPOrderRoutingActivityId.ofRepoId(ppOrderId, node.getPP_Order_Node_ID()))
							.issueScheduleId(schedule.getId())
							.qtyIssued(new BigDecimal(qty))
							.build())
					.build().execute();
		}

		/** Books the issue on the BOM line, as the cost collector does. */
		private PPOrderIssueSchedule issue(final PPOrderIssueScheduleProcessRequest request)
		{
			final I_PP_Order_BOMLine bomLine = InterfaceWrapperHelper.load(schedule.getPpOrderBOMLineId(), I_PP_Order_BOMLine.class);
			bomLine.setQtyDelivered(request.getQtyIssued());
			bomLine.setQtyDeliveredActual(request.getQtyIssued());
			InterfaceWrapperHelper.saveRecord(bomLine);

			schedule = schedule.withIssued(PPOrderIssueSchedule.Issued.builder().qtyIssued(Quantity.of(request.getQtyIssued(), uomKg)).build());
			return schedule;
		}

		private PPOrderRoutingActivityStatus getStoredStatus()
		{
			final I_PP_Order_Node nodeReloaded = InterfaceWrapperHelper.load(node.getPP_Order_Node_ID(), I_PP_Order_Node.class);
			return PPOrderRoutingActivityStatus.ofDocStatus(nodeReloaded.getDocStatus());
		}

		private PPOrderIssueSchedule scheduleFor(final I_PP_Order_BOMLine bomLine)
		{
			return PPOrderIssueSchedule.builder()
					.id(PPOrderIssueScheduleId.ofRepoId(1))
					.ppOrderId(ppOrderId)
					.ppOrderBOMLineId(PPOrderBOMLineId.ofRepoId(bomLine.getPP_Order_BOMLine_ID()))
					.seqNo(SeqNo.ofInt(10))
					.productId(ProductId.ofRepoId(bomLine.getM_Product_ID()))
					.qtyToIssue(Quantity.of("10", uomKg))
					.issueFromHUId(HuId.ofRepoId(1))
					.issueFromLocatorId(LocatorId.ofRepoId(1, 1))
					.build();
		}

		private PPOrderId createOrder()
		{
			final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
			ppOrder.setDocumentNo("PP1");
			ppOrder.setDocStatus(DocStatus.Completed.getCode());
			ppOrder.setM_Product_ID(BusinessTestHelper.createProductId("finished good", uomKg).getRepoId());
			ppOrder.setC_UOM_ID(uomKg.getC_UOM_ID());
			ppOrder.setM_Warehouse_ID(1);
			ppOrder.setDateStartSchedule(SystemTime.asTimestamp());
			InterfaceWrapperHelper.saveRecord(ppOrder);
			return PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		}

		private I_PP_Order_Node createRawMaterialsIssueNode()
		{
			final I_PP_Order_Workflow workflow = newInstance(I_PP_Order_Workflow.class);
			workflow.setPP_Order_ID(ppOrderId.getRepoId());
			workflow.setDurationUnit(X_PP_Order_Workflow.DURATIONUNIT_Second);
			workflow.setAD_Workflow_ID(1);
			InterfaceWrapperHelper.saveRecord(workflow);

			final I_PP_Order_Node node = newInstance(I_PP_Order_Node.class);
			node.setPP_Order_ID(ppOrderId.getRepoId());
			node.setPP_Order_Workflow_ID(workflow.getPP_Order_Workflow_ID());
			node.setAD_Workflow_ID(1);
			node.setAD_WF_Node_ID(NODE_AD_WF_NODE_ID);
			node.setValue("issue");
			node.setName("Issue");
			node.setS_Resource_ID(BusinessTestHelper.createManufacturingResource("workstation", uomKg).getRepoId());
			node.setC_UOM_ID(uomKg.getC_UOM_ID());
			node.setPP_Activity_Type(PPRoutingActivityType.RawMaterialsIssue.getCode());
			node.setDocStatus(PPOrderRoutingActivityStatus.NOT_STARTED.getDocStatus());
			InterfaceWrapperHelper.saveRecord(node);

			workflow.setPP_Order_Node_ID(node.getPP_Order_Node_ID());
			InterfaceWrapperHelper.saveRecord(workflow);
			return node;
		}

		private I_PP_Order_BOMLine createBOMLine(final BOMComponentType componentType, final String qtyRequired)
		{
			final I_PP_Order_BOMLine bomLine = newInstance(I_PP_Order_BOMLine.class);
			bomLine.setPP_Order_ID(ppOrderId.getRepoId());
			bomLine.setComponentType(componentType.getCode());
			bomLine.setVariantGroup("01");
			bomLine.setM_Product_ID(BusinessTestHelper.createProductId(componentType.name(), uomKg).getRepoId());
			bomLine.setC_UOM_ID(uomKg.getC_UOM_ID());
			bomLine.setQtyRequiered(new BigDecimal(qtyRequired));
			InterfaceWrapperHelper.saveRecord(bomLine);
			return bomLine;
		}
	}
}
