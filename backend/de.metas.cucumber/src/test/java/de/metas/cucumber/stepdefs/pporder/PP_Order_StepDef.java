/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2021 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.cucumber.stepdefs.pporder;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Ordering;
import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefDocAction;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.billofmaterial.PP_Product_BOM_StepDefData;
import de.metas.cucumber.stepdefs.billofmaterial.PP_Product_Bom_StepDef;
import de.metas.cucumber.stepdefs.externalsystem.ExternalSystem_Config_LeichMehl_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.message.AD_Message_StepDefData;
import de.metas.cucumber.stepdefs.productplanning.PP_Product_Planning_StepDefData;
import de.metas.cucumber.stepdefs.rabbitMQ.RabbitMQ_StepDef;
import de.metas.cucumber.stepdefs.resource.S_Resource_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.document.engine.DocStatus;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.export.pporder.ExportPPOrderToExternalSystem;
import de.metas.externalsystem.leichmehl.ExternalSystemLeichMehlConfigId;
import de.metas.externalsystem.model.I_ExternalSystem_Config_LeichMehl;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.pporder.api.HUPPOrderIssueReceiptCandidatesProcessor;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.ITranslatableString;
import de.metas.material.event.commons.AttributesKey;
import de.metas.material.planning.ProductPlanningId;
import de.metas.organization.ClientAndOrgId;
import de.metas.process.AdProcessId;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.product.ResourceId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.util.Optionals;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.keys.AttributesKeys;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.IQuery;
import org.compiere.model.I_AD_Message;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_S_Resource;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderCreateRequest;
import org.eevolution.api.PPOrderDocBaseType;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.api.ProductBOMId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_OrderCandidate_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.I_PP_Order_Candidate;
import org.eevolution.process.PP_Order_PostCalculation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Step definitions for {@code PP_Order} — manufacturing orders. Covers creating orders and their
 * BOM lines, driving their document actions (complete, close, reactivate, void), and asserting the
 * resulting order state.
 */
@RequiredArgsConstructor
public class PP_Order_StepDef
{
	private static final AdMessageKey MISSING_PRODUCT_PLU_CONFIG = AdMessageKey.of("de.metas.externalsystem.leichmehl.ExportPPOrderToLeichMehlService.MissingPLUConfigForProduct");

	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IPPOrderBL ppOrderService = Services.get(IPPOrderBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	private final IADPInstanceDAO pinstanceDAO = Services.get(IADPInstanceDAO.class);
	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);
	private final IProductBL productBL = Services.get(IProductBL.class);

	private final ExportPPOrderToExternalSystem exportPPOrderToExternalSystem = SpringContextHolder.instance.getBean(ExportPPOrderToExternalSystem.class);

	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final PP_Product_BOM_StepDefData productBOMTable;
	@NonNull private final PP_Product_Planning_StepDefData productPlanningTable;
	@NonNull private final C_BPartner_StepDefData bPartnerTable;
	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final S_Resource_StepDefData resourceTable;
	@NonNull private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBomLineTable;
	@NonNull private final M_HU_PI_Item_Product_StepDefData huPiItemProductTable;
	@NonNull private final PP_Order_Candidate_StepDefData ppOrderCandidateTable;
	@NonNull private final M_HU_StepDefData huTable;
	@NonNull private final ExternalSystem_Config_LeichMehl_StepDefData leichMehlConfigTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final AD_Message_StepDefData messageTable;
	@NonNull private final RabbitMQ_StepDef rabbitMQStepDef;

	/**
	 * Waits (up to {@code timeoutSec}) for the committed {@code PP_Order} record(s) matching the DataTable.
	 * <p>
	 * The rabbitMQ queues are drained first via {@link RabbitMQ_StepDef#wait_empty_all_queues()} (material-events
	 * then async-batch) so the async candidate-to-order generation chain has fully settled before the poll asserts.
	 * This keeps the technical drain out of the feature file — see module CLAUDE.md rule 7 ("drain inside the
	 * consuming step def, as late as possible, never as a bare step in the .feature file").
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (optional) alias of an already-created PP_Order; looked up directly instead of by the criteria columns below<br>
	 *   <b>M_Product_ID</b> — (optional, identifier-ref) main product<br>
	 *   <b>PP_Product_BOM_ID</b> — (optional, identifier-ref) BOM used by the order<br>
	 *   <b>PP_Product_Planning_ID</b> — (optional, identifier-ref) product planning record<br>
	 *   <b>S_Resource_ID</b> — (optional, identifier-ref or raw ID) plant resource<br>
	 *   <b>QtyEntered</b> — (optional) expected entered quantity with UOM<br>
	 *   <b>QtyOrdered</b> — (optional) expected ordered quantity<br>
	 *   <b>DatePromised</b> — (optional) expected/lookup promised date<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref) BPartner<br>
	 *   <b>M_AttributeSetInstance_ID</b> — (optional, identifier-ref) expected ASI, compared by attributes-key<br>
	 *   <b>M_HU_PI_Item_Product_ID</b> — (optional, identifier-ref) expected packing item-product<br>
	 *   <b>DocStatus</b> — (optional) expected document status<br>
	 *   <b>CostDifference</b> — (optional) expected cumulatedamt minus postcalculationamt on the order's main-product (MR) PP_Order_Cost row, i.e. the negation of the residual the post-calculation posts<br>
	 * @cucumber.depends StepDefData: PP_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, PP_Orders are found
	 *   | Identifier | CostDifference |
	 *   | ppOrder    | 15             |
	 * </pre>
	 * @see de.metas.cucumber.stepdefs.costing.PP_Order_Cost_StepDef for the underlying PP_Order_Cost rows
	 */
	@And("^after not more than (.*)s, PP_Orders are found$")
	public void validatePP_Order(
			final int timeoutSec,
			@NonNull final DataTable dataTable) throws InterruptedException
	{
		rabbitMQStepDef.wait_empty_all_queues();

		DataTableRows.of(dataTable).forEach(row -> validatePP_Order(timeoutSec, row));
	}

	@And("^after not more than (.*)s, PP_Order_BomLines are found$")
	public void validatePP_Order_BomLine(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> validatePP_Order_BomLine(timeoutSec, row));
	}

	/**
	 * Creates PP_Orders via {@code PPOrderService#createOrder}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_ID</b> — (required, identifier) the created PP_Order<br>
	 *   <b>DocBaseType</b> — (required) e.g. MOP<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) the product to manufacture<br>
	 *   <b>QtyEntered</b> — (required) in the product's stocking UOM (each)<br>
	 *   <b>S_Resource_ID</b> — (required, identifier-ref) the plant<br>
	 *   <b>DateOrdered</b>, <b>DatePromised</b>, <b>DateStartSchedule</b> — (required) ISO-8601, e.g. 2025-04-01T23:59:00Z<br>
	 *   <b>M_Warehouse_ID</b> — (optional, identifier-ref) defaults to {@link StepDefConstants#WAREHOUSE_ID}<br>
	 *   <b>PP_Product_Planning_ID</b> — (optional, identifier-ref)<br>
	 *   <b>WorkStation_ID</b> — (optional, identifier-ref) the workstation, distinct from the plant; a lot-number provider
	 *   resolves the production line via {@code PP_Order.WorkStation_ID -> S_Resource.LotNumberCode}<br>
	 *   <b>completeDocument</b> — (optional) defaults to false<br>
	 *   <b>DocumentNo</b> — (optional) overrides the generated order number (after completion, if completed),
	 *   so that PDF text assertions can name it; test data only, the real flow assigns the number at create<br>
	 *   Column names may also carry the {@code OPT.} prefix and the {@code .Identifier} suffix.
	 * @cucumber.depends StepDefData: PP_Order_StepDefData, M_Product_StepDefData, S_Resource_StepDefData, M_Warehouse_StepDefData, PP_Product_Planning_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And create PP_Order:
	 *   | PP_Order_ID       | DocBaseType | M_Product_ID      | QtyEntered | S_Resource_ID | WorkStation_ID | DateOrdered          | DatePromised         | DateStartSchedule    | completeDocument |
	 *   | ppOrder_lotno_ws5 | MOP         | finishedGoodsProd | 10         | testResource  | wsLineFive     | 2025-04-01T23:59:00Z | 2025-04-01T23:59:00Z | 2025-04-01T23:59:00Z | Y                |
	 * </pre>
	 */
	@And("create PP_Order:")
	public void compute_PPOrderCreateRequest_to_create_pp_order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createPPOrder);
	}

	private void createPPOrder(@NonNull final DataTableRow row)
	{
		final PPOrderDocBaseType docBaseType = PPOrderDocBaseType.ofCode(row.getAsString(I_PP_Order.COLUMNNAME_DocBaseType));
		final ClientAndOrgId clientAndOrgId = ClientAndOrgId.ofClientAndOrg(Env.getClientId(), Env.getOrgId());

		final ResourceId resourceId = row.getAsIdentifier(I_S_Resource.COLUMNNAME_S_Resource_ID).lookupNotNullIdIn(resourceTable);
		final ProductId productId = row.getAsIdentifier(I_M_Product.COLUMNNAME_M_Product_ID).lookupNotNullIdIn(productTable);

		final Quantity quantity = Quantity.of(row.getAsInt(I_PP_Order.COLUMNNAME_QtyEntered), uomDAO.getEachUOM());

		final WarehouseId warehouseId = row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_M_Warehouse_ID)
				.map(warehouseTable::getId)
				.orElse(StepDefConstants.WAREHOUSE_ID);

		final PPOrderCreateRequest.PPOrderCreateRequestBuilder ppOrderCreateRequest = PPOrderCreateRequest.builder()
				.docBaseType(docBaseType)
				.clientAndOrgId(clientAndOrgId)
				.plantId(resourceId)
				.warehouseId(warehouseId)
				.productId(productId)
				.qtyRequired(quantity)
				.dateOrdered(row.getAsInstant(I_PP_Order.COLUMNNAME_DateOrdered))
				.datePromised(row.getAsInstant(I_PP_Order.COLUMNNAME_DatePromised))
				.dateStartSchedule(row.getAsInstant(I_PP_Order.COLUMNNAME_DateStartSchedule))
				.completeDocument(row.getAsOptionalBoolean("completeDocument").orElseFalse());

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_PP_Product_Planning_ID)
				.map(productPlanningTable::get)
				.ifPresent(productPlanning -> ppOrderCreateRequest.productPlanningId(productPlanning.getIdNotNull()));

		// The workstation is what a lot-number provider resolves the production line from
		// (PP_Order.WorkStation_ID -> S_Resource.LotNumberCode), so it must be settable here
		// independently of the plant.
		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_WorkStation_ID)
				.map(workstationIdentifier -> workstationIdentifier.lookupNotNullIdIn(resourceTable))
				.ifPresent(ppOrderCreateRequest::workstationId);

		final I_PP_Order ppOrder = ppOrderService.createOrder(ppOrderCreateRequest.build());
		assertThat(ppOrder).isNotNull();

		// lets the PDF text assertions name a literal order number (the generated one is not predictable)
		row.getAsOptionalString(I_PP_Order.COLUMNNAME_DocumentNo).ifPresent(documentNo -> {
			ppOrder.setDocumentNo(documentNo);
			saveRecord(ppOrder);
		});

		ppOrderTable.put(row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID), ppOrder);
	}

	/**
	 * Mirrors {@link #compute_PPOrderCreateRequest_to_create_pp_order(DataTable)} but asserts the creation is
	 * REFUSED with the given error code — used to prove a guard that fires while the manufacturing order is
	 * being created, e.g. the product life-cycle status check in {@code PP_Order#validateBOMAndProduct}.
	 * <p>
	 * The DataTable takes the same columns as {@code create PP_Order:}; the order is never created, so its
	 * identifier is not registered for later steps.
	 *
	 * <pre>{@code
	 * Then create PP_Order expecting error code M_Product_BBSStatus_ActionBlocked:
	 *   | PP_Order_ID.Identifier | DocBaseType | M_Product_ID.Identifier | QtyEntered | S_Resource_ID.Identifier | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument |
	 *   | refusedOrder           | MOP         | finishedProduct         | 5          | plant                    | 2021-04-16T07:00:00.00Z | 2021-04-18T07:00:00.00Z | 2021-04-16T07:00:00.00Z | N                |
	 * }</pre>
	 */
	@And("^create PP_Order expecting error code (.*):$")
	public void create_PP_Order_expecting_error_code(@NonNull final String errorCode, @NonNull final DataTable dataTable)
	{
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> compute_PPOrderCreateRequest_to_create_pp_order(dataTable));
	}

	/**
	 * Same as {@code create PP_Order expecting error code ...:}, for a refusal that has no AD_Message error code
	 * (e.g. the {@code MrpException} "Product BOM Configuration not verified"): asserts that the creation is refused
	 * with a message containing the given text. The order is never created, so its identifier is not registered.
	 *
	 * <pre>{@code
	 * Then create PP_Order expecting message containing not verified:
	 *   | PP_Order_ID  | DocBaseType | M_Product_ID    | QtyEntered | S_Resource_ID | DateOrdered             | DatePromised            | DateStartSchedule       | completeDocument |
	 *   | refusedOrder | MOP         | finishedProduct | 5          | plant         | 2021-04-16T07:00:00.00Z | 2021-04-18T07:00:00.00Z | 2021-04-16T07:00:00.00Z | N                |
	 * }</pre>
	 */
	@And("^create PP_Order expecting message containing (.*):$")
	public void create_PP_Order_expecting_message_containing(@NonNull final String expectedMessagePart, @NonNull final DataTable dataTable)
	{
		StepDefUtil.assertRefusedWithMessageContaining(expectedMessagePart, () -> compute_PPOrderCreateRequest_to_create_pp_order(dataTable));
	}

	@And("complete planning for PP_Order:")
	public void process_pp_order(@NonNull final DataTable dataTable) throws Exception
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Order ppOrder = ppOrderTable.get(row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID));

			final String errorMessage = row.getAsOptionalString("ErrorMessage").orElse(null);

			try
			{
				trxManager.runInThreadInheritedTrx(() -> huPPOrderBL.processPlanning(PPOrderPlanningStatus.COMPLETE, PPOrderId.ofRepoId(ppOrder.getPP_Order_ID())));

				assertThat(errorMessage).as("ErrorMessage should be null if huPPOrderBL.processPlanning() finished with no error!").isNull();
			}
			catch (final Exception e)
			{
				StepDefUtil.validateErrorMessage(e, errorMessage);
			}
		});
	}

	/**
	 * Updates already-loaded PP_Order_BOMLines through the normal save, so the save interceptors run.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_BOMLine_ID</b> — (required, identifier-ref) the BOM line to update<br>
	 *   <b>PickingInstruction</b> — (optional) the new picking instruction<br>
	 *   <b>IssueMethod</b> — (optional) enum name or code<br>
	 *   <b>ComponentType</b> — (optional) the new component type<br>
	 *   <b>ErrorCode</b> — (optional) the save must be refused with this AD_Message.ErrorCode (stable, unlike the translated text); <b>ErrorMessage</b> — (optional) a message containing this text
	 * @cucumber.depends StepDefData: PP_Order_BOMLine_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update PP_Order_BOMLines:
	 *   | PP_Order_BOMLine_ID | PickingInstruction | IssueMethod     | ErrorCode                              |
	 *   | bomLine1            | Shelf 4            |                 |                                        |
	 *   | rawOrderLine        |                    | ReceiveAsIssued | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE |
	 * </pre>
	 */
	@And("update PP_Order_BOMLines:")
	public void update_PP_Order_BOMLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Order_BOMLine bomLine = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID).lookupNotNullIn(ppOrderBomLineTable);

			row.getAsOptionalString(I_PP_Order_BOMLine.COLUMNNAME_PickingInstruction).ifPresent(bomLine::setPickingInstruction);
			PP_Product_Bom_StepDef.parseOptionalIssueMethod(row)
					.ifPresent(issueMethod -> bomLine.setIssueMethod(issueMethod.getCode()));
			row.getAsOptionalEnum(I_PP_Order_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class)
					.ifPresent(componentType -> bomLine.setComponentType(componentType.getCode()));

			if (PP_Product_Bom_StepDef.assertRefusedIfExpected(row, () -> saveRecord(bomLine)))
			{
				// discard the refused values, so a later save of this record does not store them
				InterfaceWrapperHelper.refresh(bomLine);
			}
			else
			{
				saveRecord(bomLine);
			}
		});
	}

	/**
	 * Updates existing PP_Orders.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_ID</b> — (required, identifier-ref) the PP_Order to update<br>
	 *   <b>QtyEntered</b> — (optional) new qty entered (also sets QtyOrdered)<br>
	 *   <b>DatePromised</b> — (optional) new date promised: a UTC instant ending in Z, e.g. 2021-04-16T21:00:00Z, or a local date-time in the JVM time zone<br>
	 *   <b>DateStartSchedule</b> — (optional) new scheduled start: a UTC instant ending in Z, e.g. 2021-04-16T21:00:00Z, or a local date-time in the JVM time zone<br>
	 *   <b>DocumentNo</b> — (optional) overrides the generated order number, so that PDF text assertions can name it<br>
	 *   Column names may also carry the {@code OPT.} prefix and the {@code .Identifier} suffix.
	 * @cucumber.depends StepDefData: PP_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update PP_Order:
	 *   | PP_Order_ID | QtyEntered |
	 *   | ppOrder     | 20         |
	 * </pre>
	 */
	@And("update PP_Order:")
	public void update_PP_Order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updatePPOrder);
	}

	/**
	 * Tries to update existing PP_Orders and asserts that the update is rejected with the given AD_Message.
	 * Same columns as {@code update PP_Order:}, plus the expected rejection.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_ID</b> — (required, identifier-ref) the PP_Order to update<br>
	 *   <b>AD_Message_ID</b> — (required, identifier-ref, see {@code load AD_Message:}) the AD_Message the rejection was raised with (matched by message key, not by translated text)<br>
	 *   <b>QtyEntered</b>, <b>DatePromised</b>, <b>DateStartSchedule</b> — (optional) as in {@code update PP_Order:}<br>
	 * @cucumber.depends StepDefData: PP_Order_StepDefData, AD_Message_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update PP_Order expecting error:
	 *   | PP_Order_ID | DateStartSchedule    | AD_Message_ID |
	 *   | ppOrder     | 2021-04-16T21:00:00Z | msg_rejected  |
	 * </pre>
	 */
	@And("update PP_Order expecting error:")
	public void update_PP_Order_expecting_error(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::assertUpdatePPOrderRejected);
	}

	private void assertUpdatePPOrderRejected(@NonNull final DataTableRow row)
	{
		final I_AD_Message expectedMessage = row.getAsIdentifier(I_AD_Message.COLUMNNAME_AD_Message_ID).lookupNotNullIn(messageTable);
		final AdMessageKey expectedMessageKey = AdMessageKey.of(expectedMessage.getValue());
		final I_PP_Order ppOrderRecord = ppOrderTable.get(row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID));

		final Throwable rejection = catchThrowable(() -> updatePPOrder(row));

		// the rejected update leaves the in-memory record mutated; reload the persisted state
		InterfaceWrapperHelper.refresh(ppOrderRecord);

		assertThat(rejection)
				.as("Expected the PP_Order update to be rejected, but it succeeded")
				.isNotNull();
		assertThat(isRejectedWithAdMessage(rejection, expectedMessageKey))
				.as("Expected a rejection with AD_Message %s but got: %s", expectedMessageKey, rejection)
				.isTrue();
	}

	/**
	 * Checks the exception (or one of its causes) for the AD_Message it was created with, so that message
	 * placeholders and translations do not matter.
	 */
	private static boolean isRejectedWithAdMessage(@NonNull final Throwable rejection, @NonNull final AdMessageKey expectedMessageKey)
	{
		for (Throwable t = rejection; t != null; t = t.getCause())
		{
			if (t instanceof AdempiereException
					&& expectedMessageKey.equals(((AdempiereException)t).getParameter("AD_Message")))
			{
				return true;
			}
		}
		return false;
	}

	@And("^validate that after not more than (.*)s, PP_Orders are created for PP_Order_Candidate in the following order:$")
	public void validate_PP_Orders_created_in_the_following_order(final int timeoutSec, @NonNull final DataTable dataTable0) throws InterruptedException
	{
		final DataTableRows dataTableRows = DataTableRows.of(dataTable0);
		final Map<String, ArrayList<String>> ppOrderCandidate2PPOrderIdsOrdered = getPPOrderCandIdentifier2PPOrderIdentifiers(dataTableRows);

		locateAndLoadPPOrders(timeoutSec, ppOrderCandidate2PPOrderIdsOrdered);

		final List<Integer> ppOrderIdsAsListedInFeatureFile = dataTableRows
				.stream()
				.map(row -> {
					final StepDefDataIdentifier ppOrderIdentifier = row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID);
					return ppOrderTable.get(ppOrderIdentifier).getPP_Order_ID();
				})
				.collect(ImmutableList.toImmutableList());

		assertThat(Ordering.<Integer>natural().isOrdered(ppOrderIdsAsListedInFeatureFile)).isTrue();
	}

	@And("export PP_Order to LeichMehl external system")
	public void export_PP_Order_LeichMehl(@NonNull final DataTable dataTable)
	{
		final Map<String, String> row = dataTable.asMaps().get(0);

		final String ppOrderIdentifier = DataTableUtil.extractStringForColumnName(row, I_PP_Order.COLUMNNAME_PP_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final TableRecordReference ppOrderRecordReference = TableRecordReference.of(ppOrder);

		final String leichMehlConfigIdentifier = DataTableUtil.extractStringForColumnName(row, I_ExternalSystem_Config_LeichMehl.COLUMNNAME_ExternalSystem_Config_LeichMehl_ID
				+ "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
		final I_ExternalSystem_Config_LeichMehl leichMehlConfig = leichMehlConfigTable.get(leichMehlConfigIdentifier);
		final ExternalSystemLeichMehlConfigId leichMehlConfigId = ExternalSystemLeichMehlConfigId.ofRepoId(leichMehlConfig.getExternalSystem_Config_LeichMehl_ID());

		exportPPOrderToExternalSystem.exportToExternalSystem(leichMehlConfigId, ppOrderRecordReference, pinstanceDAO.createSelectionId());
	}

	@And("export PP_Order to LeichMehl external system and expect MissingPLUConfigForProduct exception")
	public void export_PP_Order_LeichMehl_expect_exception(@NonNull final DataTable dataTable)
	{
		final AdempiereException adempiereException = StepDefUtil.assertThrowsWithAdMessage(() -> export_PP_Order_LeichMehl(dataTable), MISSING_PRODUCT_PLU_CONFIG);

		final String adLanguage = Env.getAD_Language();

		final Map<String, String> row = dataTable.asMaps().get(0);
		final String ppOrderIdentifier = DataTableUtil.extractStringForColumnName(row, I_PP_Order.COLUMNNAME_PP_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final String productName = productBL.getProductName(ProductId.ofRepoId(ppOrder.getM_Product_ID()));

		final ITranslatableString message = msgBL.getTranslatableMsgText(MISSING_PRODUCT_PLU_CONFIG, productName);

		assertThat(adempiereException.getMessage()).contains(message.translate(adLanguage));
	}

	@And("validate I_PP_Order_Qty")
	public void validate_order_qty(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps();
		for (final Map<String, String> tableRow : tableRows)
		{
			final String orderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_PP_Order.COLUMNNAME_PP_Order_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_PP_Order order = ppOrderTable.get(orderIdentifier);

			final String productIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_PP_Order.COLUMNNAME_M_Product_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_M_Product product = productTable.get(productIdentifier);

			final BigDecimal movementQty = DataTableUtil.extractBigDecimalForColumnName(tableRow, I_PP_Order_Qty.COLUMNNAME_Qty);

			final String bomLineIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_PP_Order_BOMLine bomLine = bomLineIdentifier != null ? ppOrderBomLineTable.get(bomLineIdentifier) : null;

			final I_PP_Order_Qty orderQty = queryBL.createQueryBuilder(I_PP_Order_Qty.class)
					.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID, order.getPP_Order_ID())
					.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
					.create()
					.firstOnly(I_PP_Order_Qty.class);

			assertThat(orderQty).isNotNull();
			assertThat(orderQty.getQty()).isEqualTo(movementQty);
			if (bomLine != null)
			{
				assertThat(orderQty.getPP_Order_BOMLine_ID()).isEqualTo(bomLine.getPP_Order_BOMLine_ID());
			}
		}
	}

	/**
	 * Runs a document action on the manufacturing order behind the given identifier and waits for the
	 * resulting doc status: {@code reactivated} to {@code IsInProgress}, {@code completed} to
	 * {@code IsCompleted}, {@code closed} to {@code IsClosed}.
	 * <p>
	 * Gherkin: {@code the manufacturing order identified by <identifier> is <reactivated|completed|closed>}
	 */
	@And("^the manufacturing order identified by (.*) is (reactivated|completed|closed)$")
	public void order_action(
			@NonNull final String orderIdentifier,
			@NonNull final String action)
	{
		final I_PP_Order orderRecord = ppOrderTable.get(orderIdentifier);

		switch (StepDefDocAction.valueOf(action))
		{
			case reactivated:
				orderRecord.setDocAction(IDocument.ACTION_Complete);
				documentBL.processEx(orderRecord, IDocument.ACTION_ReActivate, IDocument.STATUS_InProgress);
				break;
			case completed:
				orderRecord.setDocAction(IDocument.ACTION_Complete);
				documentBL.processEx(orderRecord, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
				break;
			case closed:
				// Closing reports the not-yet-started routing activities, which creates the ActivityControl cost collectors.
				// Also closes the order WITHOUT issuing its components — the BOM demand stays un-issued,
				// which leaves the ATP decremented for stock that was never consumed.
				orderRecord.setDocAction(IDocument.ACTION_Close);
				documentBL.processEx(orderRecord, IDocument.ACTION_Close, IDocument.STATUS_Closed);
				break;
			default:
				throw new AdempiereException("Unhandled PP_Order action")
						.appendParametersToMessage()
						.setParameter("action:", action);
		}
	}

	/**
	 * Asserts that completing the given manufacturing order is REFUSED, and that it is refused for the
	 * expected reason: the thrown {@link AdempiereException} must carry the given error code.
	 * <p>
	 * The error code pins WHY the completion failed; asserting that "some exception" was thrown would also
	 * pass if the manufacturing order happened to fail for an unrelated reason.
	 * <p>
	 * Parameters:<br>
	 *   <b>orderIdentifier</b> — identifier of a {@code PP_Order} created earlier in the scenario<br>
	 *   <b>errorCode</b> — the expected {@code AD_Message.ErrorCode}
	 *
	 * <pre>{@code
	 * And the manufacturing order identified by startedOrder cannot be completed because of error code M_Product_BBSStatus_ActionBlocked
	 * }</pre>
	 */
	@And("^the manufacturing order identified by (.*) cannot be completed because of error code (.*)$")
	public void manufacturing_order_cannot_be_completed_because_of_error_code(
			@NonNull final String orderIdentifier,
			@NonNull final String errorCode)
	{
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> order_action(orderIdentifier, StepDefDocAction.completed.name()));
	}

	/**
	 * Runs {@link PP_Order_PostCalculation} on the given order. It is a plain {@code AD_Process}, not a document
	 * action - but it closes the order as part of discharging the residual, so {@code DocStatus} ends up {@code CL}.
	 */
	@And("^the manufacturing order identified by (.*) is distributed$")
	public void distributeOrder(@NonNull final String orderIdentifier)
	{
		final I_PP_Order orderRecord = ppOrderTable.get(orderIdentifier);

		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(PP_Order_PostCalculation.class);

		ProcessInfo.builder()
				.setCtx(Env.getCtx())
				.setAD_Process_ID(processId)
				.setRecord(TableRecordReference.of(orderRecord))
				.buildAndPrepareExecution()
				.executeSync();
	}

	private void validatePP_Order_BomLine(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final I_PP_Order_BOMLine ppOrderBOMLine = StepDefUtil.tryAndWaitForItem(timeoutSec, 500, toPPOrderBOMLineQuery(row));

		row.getAsOptionalIdentifier(I_PP_Order_BOMLine.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(expectedAsiId -> {
					final AttributesKey expectedAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(expectedAsiId).orElse(AttributesKey.NONE);
					final AttributesKey ppOrderBOMLineAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(ppOrderBOMLine.getM_AttributeSetInstance_ID())).orElse(AttributesKey.NONE);
					assertThat(ppOrderBOMLineAttributesKeys).isEqualTo(expectedAttributesKeys);
				});

		// The no-arg getAsOptionalIdentifier() only matches a column literally named Identifier, so the tables
		// declaring PP_Order_BOMLine_ID.Identifier registered nothing. Both spellings are honoured here.
		Optionals.firstPresentOfSuppliers(
						() -> row.getAsOptionalIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID),
						row::getAsOptionalIdentifier)
				.ifPresent(identifier -> ppOrderBomLineTable.putOrReplace(identifier, ppOrderBOMLine));
	}

	private IQuery<I_PP_Order_BOMLine> toPPOrderBOMLineQuery(final @NonNull DataTableRow row)
	{
		final ProductId productId = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID).lookupIdIn(productTable);
		final PPOrderId ppOrderId = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID).lookupIdIn(ppOrderTable);
		final boolean isQtyPercentage = row.getAsOptionalBoolean(I_PP_Order_BOMLine.COLUMNNAME_IsQtyPercentage).orElseFalse();
		final Quantity qtyRequired = row.getAsQuantity(I_PP_Order_BOMLine.COLUMNNAME_QtyRequiered, I_PP_Order_BOMLine.COLUMNNAME_C_UOM_ID, uomDAO::getByX12DE355);
		final BOMComponentType componentType = row.getAsEnum(I_PP_Order_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class);

		return queryBL.createQueryBuilder(I_PP_Order_BOMLine.class)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID, ppOrderId)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID, productId)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_IsQtyPercentage, isQtyPercentage)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_QtyRequiered, qtyRequired.toBigDecimal())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_C_UOM_ID, qtyRequired.getUomId())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_ComponentType, componentType)
				.create();
	}

	private void validatePP_Order(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final I_PP_Order ppOrder = StepDefUtil.tryAndWaitForItem(toPPOrderQuery(row))
				.validateUsingConsumer(record -> validatePP_Order(row, record))
				.maxWaitSeconds(timeoutSec)
				.execute();

		row.getAsOptionalIdentifier().ifPresent(identifier -> ppOrderTable.putOrReplace(identifier, ppOrder));
	}

	private IQuery<I_PP_Order> toPPOrderQuery(final @NonNull DataTableRow row)
	{
		final PPOrderId ppOrderId = row.getAsOptionalIdentifier().flatMap(ppOrderTable::getIdOptional).orElse(null);
		if (ppOrderId != null)
		{
			final IQueryBuilder<I_PP_Order> queryBuilder = queryBL.createQueryBuilder(I_PP_Order.class)
					.addEqualsFilter(I_PP_Order.COLUMNNAME_PP_Order_ID, ppOrderId);

			row.getAsOptionalEnum(I_PP_Order.COLUMNNAME_DocStatus, DocStatus.class)
					.ifPresent(docStatus -> queryBuilder.addEqualsFilter(I_PP_Order.COLUMNNAME_DocStatus, docStatus));

			return queryBuilder.create();
		}

		final ProductId productId = row.getAsIdentifier(I_PP_Order.COLUMNNAME_M_Product_ID).lookupIdIn(productTable);
		final ProductBOMId bomId = row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Product_BOM_ID).lookupIdIn(productBOMTable);
		final ProductPlanningId productPlanningId = row.getAsIdentifier("PP_Product_Planning_ID").lookupIdIn(productPlanningTable);

		final StepDefDataIdentifier plantIdentifier = row.getAsIdentifier(I_PP_Order.COLUMNNAME_S_Resource_ID);
		final ResourceId plantId = resourceTable.getIdOptional(plantIdentifier).orElseGet(() -> plantIdentifier.getAsId(ResourceId.class));
		// final Quantity qtyEntered = row.getAsQuantity(I_PP_Order.COLUMNNAME_QtyEntered, I_PP_Order.COLUMNNAME_C_UOM_ID, uomDAO::getByX12DE355);
		// final BigDecimal qtyOrdered = row.getAsBigDecimal(I_PP_Order.COLUMNNAME_QtyOrdered);
		final Instant datePromised = row.getAsInstant(I_PP_Order_Candidate.COLUMNNAME_DatePromised);

		final IQueryBuilder<I_PP_Order> queryBuilder = queryBL.createQueryBuilder(I_PP_Order.class)
				.addEqualsFilter(I_PP_Order.COLUMNNAME_M_Product_ID, productId)
				.addEqualsFilter(I_PP_Order.COLUMNNAME_PP_Product_BOM_ID, bomId)
				.addEqualsFilter(I_PP_Order.COLUMNNAME_PP_Product_Planning_ID, productPlanningId)
				.addEqualsFilter(I_PP_Order.COLUMNNAME_S_Resource_ID, plantId)
				// .addEqualsFilter(I_PP_Order.COLUMNNAME_QtyEntered, qtyEntered.toBigDecimal())
				// .addEqualsFilter(I_PP_Order.COLUMNNAME_QtyOrdered, qtyOrdered)
				// .addEqualsFilter(I_PP_Order.COLUMNNAME_C_UOM_ID, qtyEntered.getUomId())
				.addEqualsFilter(I_PP_Order.COLUMNNAME_DatePromised, datePromised);

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_C_BPartner_ID)
				.map(bPartnerTable::getId)
				.ifPresent(bpartnerId -> queryBuilder.addEqualsFilter(I_PP_Order.COLUMNNAME_C_BPartner_ID, bpartnerId));

		// row.getAsOptionalEnum(I_PP_Order.COLUMNNAME_DocStatus, DocStatus.class)
		// 		.ifPresent(docStatus -> queryBuilder.addEqualsFilter(I_PP_Order.COLUMNNAME_DocStatus, docStatus));

		return queryBuilder.create();
	}

	private void validatePP_Order(@NonNull final DataTableRow row, @NonNull final I_PP_Order actual)
	{
		final SoftAssertions softly = new SoftAssertions();

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_M_Product_ID)
				.map(productTable::getId)
				.ifPresent(productId -> softly.assertThat(ProductId.ofRepoId(actual.getM_Product_ID())).as("M_Product_ID").isEqualTo(productId));

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_PP_Product_BOM_ID)
				.map(productBOMTable::getId)
				.ifPresent(bomId -> softly.assertThat(ProductBOMId.ofRepoId(actual.getPP_Product_BOM_ID())).as("PP_Product_BOM_ID").isEqualTo(bomId));

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_PP_Product_Planning_ID)
				.map(productPlanningTable::getId)
				.ifPresent(id -> softly.assertThat(ProductPlanningId.ofRepoId(actual.getPP_Product_Planning_ID())).as("PP_Product_Planning_ID").isEqualTo(id));

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_S_Resource_ID)
				.map(plantIdentifier -> resourceTable.getIdOptional(plantIdentifier).orElseGet(() -> plantIdentifier.getAsId(ResourceId.class)))
				.ifPresent(id -> softly.assertThat(ResourceId.ofRepoId(actual.getS_Resource_ID())).as("S_Resource_ID").isEqualTo(id));

		row.getAsOptionalQuantity(I_PP_Order.COLUMNNAME_QtyEntered, I_PP_Order.COLUMNNAME_C_UOM_ID, uomDAO::getByX12DE355)
				.ifPresent(qty -> {
					softly.assertThat(actual.getQtyEntered()).as("QtyEntered").isEqualByComparingTo(qty.toBigDecimal());
					softly.assertThat(actual.getC_UOM_ID()).as("C_UOM_ID").isEqualTo(qty.getUomId().getRepoId());
				});

		row.getAsOptionalBigDecimal(I_PP_Order.COLUMNNAME_QtyOrdered)
				.ifPresent(qty -> softly.assertThat(actual.getQtyOrdered()).as("QtyOrdered").isEqualByComparingTo(qty));

		row.getAsOptionalInstantTimestamp(I_PP_Order_Candidate.COLUMNNAME_DatePromised)
				.ifPresent(date -> softly.assertThat(actual.getDatePromised()).as("DatePromised").isEqualTo(date));

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(expectedAsiId -> {
					final AttributesKey expectedAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(expectedAsiId).orElse(AttributesKey.NONE);
					final AttributesKey ppOrderAttributesKeys = AttributesKeys.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(actual.getM_AttributeSetInstance_ID())).orElse(AttributesKey.NONE);
					softly.assertThat(ppOrderAttributesKeys).as("AttributeKeys").isEqualTo(expectedAttributesKeys);
				});

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.ifPresent(itemProductIdentifier -> {
					final HUPIItemProductId huPiItemProductId = huPiItemProductTable.getIdOptional(itemProductIdentifier)
							.orElseGet(() -> itemProductIdentifier.getAsId(HUPIItemProductId.class));

					softly.assertThat(actual.getM_HU_PI_Item_Product_ID()).as("M_HU_PI_Item_Product_ID").isEqualTo(huPiItemProductId.getRepoId());
				});

		row.getAsOptionalIdentifier(I_PP_Order.COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpartnerIdentifier -> {
					final BPartnerId bpartnerId = bpartnerIdentifier.lookupIdIn(bPartnerTable);
					softly.assertThat(BPartnerId.ofRepoIdOrNull(actual.getC_BPartner_ID())).as("C_BPartner_ID").isEqualTo(bpartnerId);
				});

		row.getAsOptionalEnum(I_PP_Order.COLUMNNAME_DocStatus, DocStatus.class)
				.ifPresent(docStatus -> softly.assertThat(actual.getDocStatus()).as("DocStatus").isEqualTo(docStatus.getCode()));

		row.getAsOptionalBigDecimal(I_PP_Order.COLUMNNAME_CostDifference)
				.ifPresent(costDifference -> softly.assertThat(actual.getCostDifference()).as("CostDifference").isEqualByComparingTo(costDifference));

		softly.assertAll();
	}

	private void locateAndLoadPPOrders(final int timeoutSec, @NonNull final Map<String, ArrayList<String>> ppOrderCandidate2PPOrderIdsOrdered) throws InterruptedException
	{
		for (final String ppOrderCandIdentifier : ppOrderCandidate2PPOrderIdsOrdered.keySet())
		{
			final I_PP_Order_Candidate ppOrderCandidate = ppOrderCandidateTable.get(ppOrderCandIdentifier);
			assertThat(ppOrderCandidate).isNotNull();

			final Supplier<Boolean> ppOrderAllocationsFound = () -> {

				final ImmutableList<PPOrderId> ppOrderIdsForCandidateSorted = queryBL.createQueryBuilder(I_PP_OrderCandidate_PP_Order.class)
						.addEqualsFilter(I_PP_OrderCandidate_PP_Order.COLUMNNAME_PP_Order_Candidate_ID, ppOrderCandidate.getPP_Order_Candidate_ID())
						.create()
						.stream()
						.map(I_PP_OrderCandidate_PP_Order::getPP_Order_ID)
						.sorted()
						.map(PPOrderId::ofRepoId)
						.collect(ImmutableList.toImmutableList());

				final List<String> ppOrderIdentifiersSorted = ppOrderCandidate2PPOrderIdsOrdered.get(ppOrderCandIdentifier);

				if (ppOrderIdsForCandidateSorted.size() != ppOrderIdentifiersSorted.size())
				{
					return false;
				}

				for (int i = 0; i < ppOrderIdsForCandidateSorted.size(); i++)
				{
					ppOrderTable.putOrReplace(ppOrderIdentifiersSorted.get(i), InterfaceWrapperHelper.load(ppOrderIdsForCandidateSorted.get(i), I_PP_Order.class));
				}

				return true;
			};

			StepDefUtil.tryAndWait(timeoutSec, 500, ppOrderAllocationsFound);
		}
	}

	@NonNull
	private static Map<String, ArrayList<String>> getPPOrderCandIdentifier2PPOrderIdentifiers(@NonNull final DataTableRows dataTable)
	{
		final Map<String, ArrayList<String>> ppOrderCandidate2PPOrderIdsOrdered = new HashMap<>();
		dataTable.forEach(row -> {
			final StepDefDataIdentifier ppOrderCandIdentifier = row.getAsIdentifier(I_PP_Order_Candidate.COLUMNNAME_PP_Order_Candidate_ID);
			final StepDefDataIdentifier ppOrderIdentifier = row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID);

			final ArrayList<String> ppOrderIdentifiers = new ArrayList<>();
			ppOrderIdentifiers.add(ppOrderIdentifier.getAsString());
			ppOrderCandidate2PPOrderIdsOrdered.merge(ppOrderCandIdentifier.getAsString(), ppOrderIdentifiers, (old, newL) -> {
				old.addAll(newL);
				return old;
			});
		});

		return ppOrderCandidate2PPOrderIdsOrdered;
	}

	private void updatePPOrder(@NonNull final DataTableRow row)
	{
		final I_PP_Order ppOrderRecord = ppOrderTable.get(row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID));

		row.getAsOptionalBigDecimal(I_PP_Order.COLUMNNAME_QtyEntered).ifPresent(qtyEntered -> {
			ppOrderRecord.setQtyEntered(qtyEntered);
			ppOrderRecord.setQtyOrdered(qtyEntered);
		});
		row.getAsOptionalInstant(I_PP_Order.COLUMNNAME_DatePromised)
				.ifPresent(datePromised -> ppOrderRecord.setDatePromised(TimeUtil.asTimestampNotNull(datePromised)));
		row.getAsOptionalInstant(I_PP_Order.COLUMNNAME_DateStartSchedule)
				.ifPresent(dateStartSchedule -> ppOrderRecord.setDateStartSchedule(TimeUtil.asTimestampNotNull(dateStartSchedule)));
		// lets the PDF text assertions name a literal order number, also for orders generated from candidates
		row.getAsOptionalString(I_PP_Order.COLUMNNAME_DocumentNo).ifPresent(ppOrderRecord::setDocumentNo);

		saveRecord(ppOrderRecord);
	}

	@And("load manufactured HU for PP_Order:")
	public void loadManufacturedHUs(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::loadManufacturedHu);
	}

	private void loadManufacturedHu(@NonNull final DataTableRow tableRow)
	{
		final IQueryBuilder<I_PP_Order_Qty> builder = queryBL.createQueryBuilder(I_PP_Order_Qty.class)
				.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_PP_Order_BOMLine_ID, null);
		final I_PP_Order ppOrder = tableRow.getAsOptionalIdentifier(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID)
				.map(ppOrderTable::get)
				.orElseThrow(() -> new AdempiereException("No PP_Order found for identifier " + tableRow.getAsString(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID)));
		builder.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_M_Product_ID, ppOrder.getM_Product_ID());

		final I_M_HU manufacturedHu = builder.andCollect(I_PP_Order_Qty.COLUMN_M_HU_ID)
				.create()
				.firstOnly(I_M_HU.class);
		assertThat(manufacturedHu).isNotNull();
		huTable.putOrReplace(tableRow.getAsIdentifier(I_M_HU.COLUMNNAME_M_HU_ID), manufacturedHu);
	}

	/**
	 * Same lookup as {@code load manufactured HU for PP_Order:} above, but for a receive line that produced MORE
	 * THAN ONE top-level HU in one call (e.g. a TU-only receive whose quantity spans several TUs) - registers
	 * every produced HU, ordered by {@code M_HU_ID}, against the comma-separated {@code M_HU_ID} identifier list.
	 *
	 * @cucumber.columns
	 *   <b>PP_Order_ID</b> - (required, identifier-ref) the manufacturing order<br>
	 *   <b>M_HU_ID</b> - (required, identifier-ref, comma-separated) one identifier per produced HU, in
	 *   {@code M_HU_ID} order
	 * @cucumber.example
	 * <pre>
	 * And load manufactured HUs for PP_Order:
	 *   | PP_Order_ID        | M_HU_ID                     |
	 *   | manufacturingOrder | Produced_TU_1,Produced_TU_2 |
	 * </pre>
	 */
	@And("load manufactured HUs for PP_Order:")
	public void loadManufacturedHUsList(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::loadManufacturedHusRow);
	}

	private void loadManufacturedHusRow(@NonNull final DataTableRow tableRow)
	{
		final I_PP_Order ppOrder = tableRow.getAsOptionalIdentifier(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID)
				.map(ppOrderTable::get)
				.orElseThrow(() -> new AdempiereException("No PP_Order found for identifier " + tableRow.getAsString(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID)));

		final List<I_M_HU> manufacturedHus = queryBL.createQueryBuilder(I_PP_Order_Qty.class)
				.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_PP_Order_BOMLine_ID, null)
				.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_Qty.COLUMNNAME_M_Product_ID, ppOrder.getM_Product_ID())
				.orderBy(I_PP_Order_Qty.COLUMN_M_HU_ID)
				.andCollect(I_PP_Order_Qty.COLUMN_M_HU_ID)
				.create()
				.list();

		final List<StepDefDataIdentifier> huIdentifiers = tableRow.getAsIdentifier(I_M_HU.COLUMNNAME_M_HU_ID).toCommaSeparatedList();
		assertThat(manufacturedHus).as("manufactured HUs for PP_Order " + ppOrder).hasSameSizeAs(huIdentifiers);

		for (int i = 0; i < huIdentifiers.size(); i++)
		{
			huTable.putOrReplace(huIdentifiers.get(i), manufacturedHus.get(i));
		}
	}

	@And("^the PP_Order (.*) is voided$")
	public void voidPPOrder(@NonNull final String ppOrderIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		ppOrder.setDocAction(IDocument.ACTION_Complete);
		documentBL.processEx(ppOrder, IDocument.ACTION_Void, IDocument.STATUS_Voided);
	}

	/**
	 * Tries to void the PP_Order and asserts that the void is rejected with the given AD_Message (matched by message key, not by translated text).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: PP_Order_StepDefData, AD_Message_StepDefData (see {@code load AD_Message:})
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order ppOrder is voided expecting rejection with AD_Message msg_rejected
	 * </pre>
	 */
	@And("^the PP_Order (.*) is voided expecting rejection with AD_Message (.*)$")
	public void voidPPOrderExpectingRejection(@NonNull final String ppOrderIdentifier, @NonNull final String messageIdentifier)
	{
		final I_AD_Message expectedMessage = StepDefDataIdentifier.ofString(messageIdentifier).lookupNotNullIn(messageTable);
		final AdMessageKey expectedMessageKey = AdMessageKey.of(expectedMessage.getValue());
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);

		final Throwable rejection = catchThrowable(() -> voidPPOrder(ppOrderIdentifier));

		InterfaceWrapperHelper.refresh(ppOrder);

		assertThat(rejection)
				.as("Expected voiding the PP_Order to be rejected, but it succeeded")
				.isNotNull();
		assertThat(isRejectedWithAdMessage(rejection, expectedMessageKey))
				.as("Expected a rejection with AD_Message %s but got: %s", expectedMessageKey, rejection)
				.isTrue();
	}

	/**
	 * Deletes the PP_Order record, like a user deleting it in the manufacturing order window.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: PP_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order ppOrder is deleted
	 * </pre>
	 */
	@And("^the PP_Order (.*) is deleted$")
	public void deletePPOrder(@NonNull final String ppOrderIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		InterfaceWrapperHelper.delete(ppOrder);
	}

	/** Looks the order line of the given order and product up fresh from the DB. */
	private I_PP_Order_BOMLine retrieveOrderBOMLineFresh(@NonNull final String ppOrderIdentifier, @NonNull final String productIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final I_M_Product product = productTable.get(productIdentifier);

		final I_PP_Order_BOMLine bomLine = queryBL.createQueryBuilder(I_PP_Order_BOMLine.class)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
				.create()
				.firstOnlyNotNull(I_PP_Order_BOMLine.class);

		InterfaceWrapperHelper.refresh(bomLine);
		return bomLine;
	}

	/**
	 * Looks the order line up fresh from the DB: the order lines are re-created when the order is re-pointed to another BOM version.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod ReceiveAsIssued
	 * </pre>
	 */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has IssueMethod (.*)$")
	public void order_bomLine_has_issueMethod(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedIssueMethod)
	{
		final I_PP_Order_BOMLine bomLine = retrieveOrderBOMLineFresh(ppOrderIdentifier, productIdentifier);
		assertThat(BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()))
				.as("PP_Order_BOMLine.IssueMethod of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(PP_Product_Bom_StepDef.parseIssueMethod(expectedIssueMethod));
	}

	/**
	 * Looks the order line up fresh from the DB and asserts its ComponentType.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has ComponentType CP
	 * </pre>
	 */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has ComponentType (.*)$")
	public void order_bomLine_has_componentType(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedComponentType)
	{
		final I_PP_Order_BOMLine bomLine = retrieveOrderBOMLineFresh(ppOrderIdentifier, productIdentifier);
		assertThat(bomLine.getComponentType())
				.as("PP_Order_BOMLine.ComponentType of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(BOMComponentType.ofCode(expectedComponentType).getCode());
	}

	/**
	 * The received (negative) or issued quantity the WebUI shows on the order BOM line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20
	 * </pre>
	 */
	@And("^the PP_Order_BOMLine (.*) has QtyDeliveredActual (.*)$")
	public void bom_line_has_qtyDeliveredActual(@NonNull final String bomLineIdentifier, @NonNull final String expectedQty)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBomLineTable.get(bomLineIdentifier);
		InterfaceWrapperHelper.refresh(bomLine);

		assertThat(bomLine.getQtyDeliveredActual())
				.as("PP_Order_BOMLine.QtyDeliveredActual of %s", bomLineIdentifier)
				.isEqualByComparingTo(new BigDecimal(expectedQty));
	}

	/**
	 * Processes the receipts and issues that were received or issued by hand but not processed yet, of an order whose planning status is already
	 * Complete (the step {@code complete planning for PP_Order} cannot run a second time: "Already COMPLETE"). Use it to receive again after a cost collector was reversed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the not yet processed receipts and issues of PP_Order ppOrder are processed
	 * </pre>
	 */
	@And("^the not yet processed receipts and issues of PP_Order (.*) are processed$")
	public void process_pending_receipts_and_issues(@NonNull final String ppOrderIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);

		trxManager.runInThreadInheritedTrx(() -> HUPPOrderIssueReceiptCandidatesProcessor.newInstance()
				.setCandidatesToProcessByPPOrderId(PPOrderId.ofRepoId(ppOrder.getPP_Order_ID()))
				.process());
	}

	/**
	 * In one transaction: issues the whole handling unit to the BOM line, receives the given quantity of the finished good (virtual HU, into the order's locator)
	 * and closes the order through {@link IPPOrderBL#closeOrder(PPOrderId)}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the HU inputHU is issued to PP_Order_BOMLine inputBomLine, the order ppOrder receives 3 PCE and is closed in one transaction
	 * </pre>
	 *
	 * @param quantityAndUom the quantity of the finished good and its UOM ({@code X12DE355}), e.g. {@code 3 PCE}
	 */
	@And("^the HU (.*) is issued to PP_Order_BOMLine (.*), the order (.*) receives (.*) and is closed in one transaction$")
	public void issue_receive_and_close_in_one_trx(
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier,
			@NonNull final String orderIdentifier,
			@NonNull final String quantityAndUom)
	{
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_PP_Order_BOMLine bomLine = ppOrderBomLineTable.get(bomLineIdentifier);
		final I_PP_Order ppOrder = ppOrderTable.get(orderIdentifier);
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		final Quantity qtyToReceive = DataTableRow.singleRow(ImmutableMap.of("Qty", quantityAndUom)).getAsQuantity("Qty", null, uomDAO::getByX12DE355);
		final LocatorId locatorId = LocatorId.ofRepoId(ppOrder.getM_Warehouse_ID(), ppOrder.getM_Locator_ID());

		trxManager.runInThreadInheritedTrx(() -> {
			huPPOrderBL.createIssueProducer(ppOrderId)
					.considerIssueMethodForQtyToIssueCalculation(false)
					.targetOrderBOMLine(bomLine)
					.createIssue(hu);

			huPPOrderBL.receivingMainProduct(ppOrderId)
					.locatorId(locatorId)
					.receiveVHU(qtyToReceive);

			// the receipt and the issue are processed in this transaction, as the picking and the maturing code do: the cost collectors are created, but not posted yet
			HUPPOrderIssueReceiptCandidatesProcessor.newInstance()
					.setCandidatesToProcessByPPOrderId(ppOrderId)
					.process();

			ppOrderService.closeOrder(ppOrderId);
		});
	}

	/**
	 * Asserts that the document action Close of the order is refused and that the refusal names the given {@code AD_Message.Value} (the line {@code AD_Message: <value>} of the
	 * exception message): a posting error of the co-product cost distribution has no {@code AD_Message.ErrorCode}. Without the message the step would also pass when the close
	 * failed for an unrelated reason.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And closing the manufacturing order identified by ppOrder fails with AD_Message de.metas.manufacturing.CoProductCostDistributionPercentSum_ExceedsMax
	 * </pre>
	 */
	@And("^closing the manufacturing order identified by (.*) fails with AD_Message (.*)$")
	public void closing_fails_with_AD_Message(
			@NonNull final String orderIdentifier,
			@NonNull final String expectedAdMessage)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(orderIdentifier);
		ppOrder.setDocAction(IDocument.ACTION_Close);

		// the exception message lists the parameter "AD_Message: <AD_Message.Value>" in every language
		assertThatThrownBy(() -> documentBL.processEx(ppOrder, IDocument.ACTION_Close, IDocument.STATUS_Closed))
				.as("closing PP_Order %s must be refused", orderIdentifier)
				.hasMessageContaining("AD_Message: " + expectedAdMessage);
	}
}
