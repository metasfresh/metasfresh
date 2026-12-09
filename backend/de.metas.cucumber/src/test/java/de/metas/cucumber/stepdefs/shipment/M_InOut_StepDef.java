/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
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

package de.metas.cucumber.stepdefs.shipment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.JsonObjectMapperHolder;
import de.metas.async.model.I_C_Queue_Element;
import de.metas.async.QueueWorkPackageId;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.common.rest_api.common.JsonMetasfreshId;
import de.metas.common.shipping.v2.receipt.JsonCreateReceiptsResponse;
import de.metas.common.util.time.SystemTime;
import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.DocumentProcessingInTrx;
import de.metas.cucumber.stepdefs.ItemProvider;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefDocAction;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.doctype.C_DocType_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.message.AD_Message_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.ShipmentScheduleRecomputeRaceHarness;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.cucumber.stepdefs.workpackage.C_Queue_WorkPackage_StepDefData;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.DocTypeId;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeDAO;
import de.metas.document.engine.DocStatus;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.ExternalSystemId;
import de.metas.externalsystem.ExternalSystemRepository;
import de.metas.externalsystem.ExternalSystemType;
import de.metas.externalsystem.model.I_ExternalSystem;
import de.metas.handlingunits.IHUWarehouseDAO;
import de.metas.handlingunits.inout.IHUInOutBL;
import de.metas.handlingunits.inout.IHUShipmentAssignmentBL;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.shipmentschedule.api.M_ShipmentSchedule_QuantityTypeToUse;
import de.metas.handlingunits.shipmentschedule.api.QtyToDeliverMap;
import de.metas.handlingunits.shipmentschedule.api.ShipmentScheduleEnqueuer;
import de.metas.handlingunits.shipmentschedule.api.ShipmentScheduleWorkPackageParameters;
import de.metas.handlingunits.shipmentschedule.api.ShipmentService;
import de.metas.handlingunits.shipmentschedule.api.HUShippingFacade;
import de.metas.handlingunits.shipmentschedule.async.GenerateInOutFromHU;
import de.metas.i18n.AdMessageKey;
import de.metas.impex.api.IInputDataSourceDAO;
import de.metas.impex.model.I_AD_InputDataSource;
import de.metas.inout.IInOutBL;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inout.model.I_M_InOutLine;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.logging.LogManager;
import de.metas.material.MovementType;
import de.metas.order.OrderLineId;
import de.metas.lock.api.ILockManager;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.quantity.StockQtyAndUOMQty;
import de.metas.quantity.StockQtyAndUOMQtys;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.IAutoCloseable;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Message;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_Project;
import org.compiere.model.I_M_InOut;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trx;
import org.slf4j.Logger;

import javax.annotation.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.compiere.model.I_AD_Message.COLUMNNAME_AD_Message_ID;
import static org.compiere.model.I_C_DocType.COLUMNNAME_DocBaseType;
import static org.compiere.model.I_C_DocType.COLUMNNAME_DocSubType;
import static org.compiere.model.I_C_DocType.COLUMNNAME_Name;
import static org.compiere.model.I_M_InOut.COLUMNNAME_C_Order_ID;
import static org.compiere.model.I_M_InOut.COLUMNNAME_DocStatus;
import static org.compiere.model.I_M_InOut.COLUMNNAME_IsSOTrx;
import static org.compiere.model.I_M_InOut.COLUMNNAME_M_InOut_ID;

@RequiredArgsConstructor
public class M_InOut_StepDef
{
	private static final Logger logger = LogManager.getLogger(M_InOut_StepDef.class);
	private final M_InOut_StepDefData inoutTable;
	private final M_InOutLine_StepDefData inoutLineTable;
	private final C_BPartner_StepDefData bpartnerTable;
	private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	private final AD_User_StepDefData userTable;
	private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	private final C_Order_StepDefData orderTable;
	private final C_OrderLine_StepDefData orderLineTable;
	private final M_Warehouse_StepDefData warehouseTable;
	private final AD_Message_StepDefData messageTable;
	private final C_DocType_StepDefData docTypeTable;
	private final M_Tour_StepDefData tourTable;
	private final M_HU_StepDefData huTable;
	private final C_Project_StepDefData projectTable;
	@NonNull private final M_Product_StepDefData productTable;
	private final M_Shipper_StepDefData shipperTable;
	@NonNull private final C_Queue_WorkPackage_StepDefData workPackageTable;
	private final TestContext restTestContext;
	@NonNull private final ShipmentScheduleRecomputeRaceHarness recomputeRaceHarness;

	private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	private final ShipmentService shipmentService = SpringContextHolder.instance.getBean(ShipmentService.class);
	private final ExternalSystemRepository externalSystemRepository = SpringContextHolder.instance.getBean(ExternalSystemRepository.class);
	private final ReturnsServiceFacade returnsServiceFacade = SpringContextHolder.instance.getBean(ReturnsServiceFacade.class);

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IADPInstanceDAO pinstanceDAO = Services.get(IADPInstanceDAO.class);
	private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	private final IInputDataSourceDAO inputDataSourceDAO = Services.get(IInputDataSourceDAO.class);
	private final IHUInOutBL huInOutBL = Services.get(IHUInOutBL.class);
	private final IInOutBL inOutBL = Services.get(IInOutBL.class);
	private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	private final IHUWarehouseDAO huWarehouseDAO = Services.get(IHUWarehouseDAO.class);
	private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	private final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
	private final IHUShipmentAssignmentBL huShipmentAssignmentBL = Services.get(IHUShipmentAssignmentBL.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final ILockManager lockManager = Services.get(ILockManager.class);
	private final int shipmentScheduleTableId = InterfaceWrapperHelper.getTableId(I_M_ShipmentSchedule.class);

	private static final String LOCK_BLOCKER_OWNER = "test-blocker";
	private static final int LOCK_GAP_TIMEOUT_SECONDS = 60;

	@Nullable private GenerateShipmentsRun lastGenerateShipmentsRun;
	@Nullable private CompletableFuture<Boolean> lockBlockerCommit;
	@Nullable private Thread lockBlockerThread;

	/**
	 * Validate M_InOut records (shipments or material receipts).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) alias from M_InOut_StepDefData<br>
	 * <b>C_BPartner_ID</b> — (required, identifier-ref) expected business partner<br>
	 * <b>C_BPartner_Location_ID</b> — (required, identifier-ref) expected BP location<br>
	 * <b>DateOrdered</b> — (required) expected date, e.g., "2022-05-17"<br>
	 * <b>MovementDate</b> — (optional) expected movement date, e.g., "2022-05-17"<br>
	 * <b>processed</b> — (required) true/false<br>
	 * <b>DocStatus</b> — (required) expected doc status: DR, IP, CO, VO, RE, CL<br>
	 * <b>POReference</b> — (optional) expected PO reference; {@code null} asserts that it is not set<br>
	 * <b>AD_InputDataSource_ID.InternalName</b> — (optional) expected input data source internal name<br>
	 * <b>ExternalSystem.Value</b> — (optional) expected external system value<br>
	 * <b>C_DocType.DocBaseType</b> — (optional) expected doc base type + C_DocType.Name<br>
	 * <b>ExternalId</b> — (optional) expected external ID<br>
	 * <b>M_Warehouse_ID</b> — (optional, identifier-ref) expected warehouse<br>
	 * <b>MovementType</b> — (optional) expected movement type code (e.g. {@code C+} for a customer return)<br>
	 * <b>AD_User_ID</b> — (optional, identifier-ref) expected contact, an alias from AD_User_StepDefData<br>
	 * <b>OPT.C_Order_ID</b> — (optional, identifier-ref, null-allowed) expected sales order; pass
	 *   {@code null} to assert the shipment/receipt carries no order (e.g. a POS return, which is order-less)<br>
	 * <b>M_Shipper_ID</b> — (optional, identifier-ref) expected shipper (Lieferweg) on the shipment header<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData, M_Shipper_StepDefData, AD_User_StepDefData
	 * @cucumber.example <pre>
	 * And validate the created shipments
	 *   | M_InOut_ID | C_BPartner_ID | C_BPartner_Location_ID | DateOrdered | processed | DocStatus |
	 *   | shipment_1 | bpartner_1    | bpLocation_1           | 2022-05-17  | true      | CO        |
	 * </pre>
	 */
	@And("^validate the created (shipments|material receipt)$")
	public void validate_created_shipments(@NonNull final String ignoredInoutType, @NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(this::validate_created_shipment);
	}

	private void validate_created_shipment(final DataTableRow row)
	{
		logger.info("validate_created_shipment: {}", row);
		final SoftAssertions softly = new SoftAssertions();

		final StepDefDataIdentifier identifier = row.getAsIdentifier(COLUMNNAME_M_InOut_ID);
		final I_M_InOut inout = inoutTable.get(identifier);

		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_C_BPartner_ID)
				.map(bpartnerTable::getIdOrParse)
				.ifPresent(expectedBPartnerId -> softly.assertThat(inout.getC_BPartner_ID()).isEqualTo(expectedBPartnerId.getRepoId()));

		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_C_BPartner_Location_ID)
				.map(bpartnerLocationTable::getIdOrParse)
				.ifPresent(expectedBPartnerLocationId -> softly.assertThat(inout.getC_BPartner_Location_ID()).isEqualTo(expectedBPartnerLocationId.getRepoId()));

		row.getAsOptionalLocalDate(I_M_InOut.COLUMNNAME_DateOrdered)
				.ifPresent(dateOrdered -> softly.assertThat(TimeUtil.asLocalDate(inout.getDateOrdered())).isEqualTo(dateOrdered));

		row.getAsOptionalLocalDate(I_M_InOut.COLUMNNAME_MovementDate)
				.ifPresent(movementDate -> softly.assertThat(TimeUtil.asLocalDate(inout.getMovementDate())).isEqualTo(movementDate));

		row.getAsOptionalString(I_M_InOut.COLUMNNAME_POReference)
				.filter(Check::isNotBlank)
				.ifPresent(poReference -> softly.assertThat(inout.getPOReference()).as("POReference").isEqualTo(DataTableUtil.nullToken2Null(poReference)));

		row.getAsOptionalBoolean("processed")
				.ifPresent(processed -> softly.assertThat(inout.isProcessed()).isEqualTo(processed));

		row.getAsOptionalString(COLUMNNAME_DocStatus)
				.ifPresent(docStatus -> softly.assertThat(inout.getDocStatus()).isEqualTo(docStatus));

		row.getAsOptionalString(I_M_InOut.COLUMNNAME_AD_InputDataSource_ID + "." + I_AD_InputDataSource.COLUMNNAME_InternalName)
				.filter(Check::isNotBlank)
				.ifPresent(internalName -> {
					final I_AD_InputDataSource dataSource = inputDataSourceDAO.retrieveInputDataSource(Env.getCtx(), internalName, true, Trx.TRXNAME_None);
					softly.assertThat(inout.getAD_InputDataSource_ID()).isEqualTo(dataSource.getAD_InputDataSource_ID());
				});

		row.getAsOptionalString(I_ExternalSystem.Table_Name + "." + I_ExternalSystem.COLUMNNAME_Value)
				.ifPresent(externalSystemValue -> {
					final ExternalSystemId externalSystemId = externalSystemRepository.getIdByType(ExternalSystemType.ofValue(externalSystemValue));
					softly.assertThat(inout.getExternalSystem_ID()).as("ExternalSystem_ID for value=%s", externalSystemValue).isEqualTo(externalSystemId.getRepoId());
				});

		row.getAsOptionalEnum(I_C_DocType.Table_Name + "." + COLUMNNAME_DocBaseType, DocBaseType.class)
				.ifPresent(docBaseType -> {
					final String docTypeName = row.getAsString(I_C_DocType.Table_Name + "." + COLUMNNAME_Name);

					final I_C_DocType docType = queryBL.createQueryBuilder(I_C_DocType.class)
							.addEqualsFilter(COLUMNNAME_DocBaseType, docBaseType)
							.addEqualsFilter(COLUMNNAME_Name, docTypeName)
							.create()
							.firstOnlyNotNull(I_C_DocType.class);

					softly.assertThat(inout.getC_DocType_ID()).isEqualTo(docType.getC_DocType_ID());
				});

		row.getAsOptionalString(I_M_InOut.COLUMNNAME_ExternalId).
				ifPresent(externalId -> softly.assertThat(inout.getExternalId()).isEqualTo(externalId));

		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_C_Project_ID)
				.ifPresent(projectIdentifier -> {
					final I_C_Project project = projectTable.get(projectIdentifier);
					softly.assertThat(inout.getC_Project_ID()).as("C_Project_ID").isEqualTo(project.getC_Project_ID());
				});

		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_M_Warehouse_ID)
				.map(warehouseTable::getIdOrParse)
				.ifPresent(expectedWarehouseId -> softly.assertThat(inout.getM_Warehouse_ID()).as("M_Warehouse_ID").isEqualTo(expectedWarehouseId.getRepoId()));

		row.getAsOptionalString(I_M_InOut.COLUMNNAME_MovementType)
				.ifPresent(movementType -> softly.assertThat(inout.getMovementType()).as("MovementType").isEqualTo(movementType));

		row.getAsOptionalIdentifier(COLUMNNAME_C_Order_ID)
				.ifPresent(orderIdentifier -> {
					final int expectedOrderId = orderIdentifier.isNullPlaceholder() ? 0 : orderTable.get(orderIdentifier.getAsString()).getC_Order_ID();
					softly.assertThat(inout.getC_Order_ID()).as("C_Order_ID").isEqualTo(expectedOrderId);
				});

		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_M_Shipper_ID)
				.map(shipperTable::getId)
				.ifPresent(expectedShipperId -> softly.assertThat(inout.getM_Shipper_ID()).as("M_Shipper_ID").isEqualTo(expectedShipperId.getRepoId()));
		row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_AD_User_ID)
				.map(userTable::getIdOrParse)
				.ifPresent(expectedUserId -> softly.assertThat(inout.getAD_User_ID()).as("AD_User_ID").isEqualTo(expectedUserId.getRepoId()));

		softly.assertAll();
	}

	/**
	 * Invoke the "generate shipments" async workpackage for each M_ShipmentSchedule row individually.
	 * Each row specifies its own QuantityType, IsCompleteShipments, and IsShipmentDateToday.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) shipment schedule alias<br>
	 * <b>QuantityType</b> — (required) "D" (delivery), "O" (ordered), etc.<br>
	 * <b>IsCompleteShipments</b> — (required) true/false — auto-complete the generated shipment<br>
	 * <b>IsShipToday</b> — (required) true/false — use today as shipment date<br>
	 * <b>QtyToDeliver_Override_For_M_ShipmentSchedule_ID</b> — (optional) override quantity to deliver.
	 * The column name really is that long: it is the workpackage parameter
	 * {@link ShipmentScheduleWorkPackageParameters#PARAM_QtyToDeliver_Override}, and a cell headed with the
	 * short name {@code QtyToDeliver_Override} is silently ignored — the full quantity ships instead.<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example <pre>
	 * And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
	 *   | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
	 *   | shipmentSchedule_1    | D            | true                | false       |
	 * </pre>
	 */
	@And("'generate shipments' process is invoked individually for each M_ShipmentSchedule")
	public void invokeGenerateShipmentsProcessIndividually(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(tableRow ->
				{
					final String quantityType = DataTableUtil.extractStringForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_QuantityType);
					final boolean isCompleteShipments = DataTableUtil.extractBooleanForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_IsCompleteShipments);
					final boolean isShipToday = DataTableUtil.extractBooleanForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_IsShipmentDateToday);
					final boolean isOnTheFlyPickToPackingInstructions = tableRow.getAsOptionalBoolean(ShipmentScheduleWorkPackageParameters.PARAM_IsOnTheFlyPickToPackingInstructions).orElse(false);

					invokeGenerateShipmentsProcess0(quantityType, isCompleteShipments, isShipToday, isOnTheFlyPickToPackingInstructions, DataTableRows.of(tableRow));
				}
		);
	}

	@And("'generate shipments' process is invoked individually for each M_ShipmentSchedule and expects error message")
	public void invokeGenerateShipmentsProcessIndividuallyAndAssertErrorMessage(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(tableRow ->
				{
					final String quantityType = DataTableUtil.extractStringForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_QuantityType);
					final boolean isCompleteShipments = DataTableUtil.extractBooleanForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_IsCompleteShipments);
					final boolean isShipToday = DataTableUtil.extractBooleanForColumnName(tableRow, ShipmentScheduleWorkPackageParameters.PARAM_IsShipmentDateToday);
					final boolean isOnTheFlyPickToPackingInstructions = tableRow.getAsOptionalBoolean(ShipmentScheduleWorkPackageParameters.PARAM_IsOnTheFlyPickToPackingInstructions).orElse(false);

					final AdMessageKey expectedErrorMessage = AdMessageKey.of(DataTableUtil.extractStringForColumnName(tableRow, "AD_Message.Value"));

					StepDefUtil.assertThrowsWithAdMessage(
							() -> invokeGenerateShipmentsProcess0(quantityType, isCompleteShipments, isShipToday, isOnTheFlyPickToPackingInstructions, DataTableRows.ofRows(ImmutableList.of(tableRow))),
							expectedErrorMessage);
				}
		);
	}

	/**
	 * Invoke the "generate shipments" async workpackage with parameters in the step text.
	 * All shipment schedules in the DataTable are enqueued together (single workpackage).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) shipment schedule alias<br>
	 * <b>QtyToDeliver_Override_For_M_ShipmentSchedule_ID</b> — (optional) override quantity to deliver.
	 * The column name really is that long: it is the workpackage parameter
	 * {@link ShipmentScheduleWorkPackageParameters#PARAM_QtyToDeliver_Override}, and a cell headed with the
	 * short name {@code QtyToDeliver_Override} is silently ignored — the full quantity ships instead.<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example <pre>
	 * And 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
	 *   | M_ShipmentSchedule_ID |
	 *   | shipmentSchedule_1    |
	 * </pre>
	 */
	@And("^'generate shipments' process is invoked with QuantityType=(.*), IsCompleteShipments=(true|false) and IsShipToday=(true|false)")
	public void invokeGenerateShipmentsProcess(
			@NonNull final String quantityType,
			final boolean isCompleteShipments,
			final boolean isShipToday,
			@NonNull final DataTable table)
	{
		invokeGenerateShipmentsProcess0(quantityType, isCompleteShipments, isShipToday, false, DataTableRows.of(table));
	}

	public void invokeGenerateShipmentsProcess0(
			@NonNull final String quantityType,
			final boolean isCompleteShipments,
			final boolean isShipToday,
			final boolean isOnTheFlyPickToPackingInstructions,
			@NonNull final DataTableRows dataTable)
	{
		final ImmutableMap.Builder<ShipmentScheduleId, StockQtyAndUOMQty> qtysToDeliverOverride = ImmutableMap.builder();
		final ArrayList<ShipmentScheduleId> schedIdsToEnqueue = new ArrayList<>();
		dataTable.forEach(tableRow ->
				{
					final StepDefDataIdentifier shipmentScheduleIdentifier = tableRow.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID);
					final I_M_ShipmentSchedule shipmentSchedule = InterfaceWrapperHelper.create(shipmentScheduleTable.get(shipmentScheduleIdentifier), I_M_ShipmentSchedule.class);
					final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(shipmentSchedule.getM_ShipmentSchedule_ID());
					schedIdsToEnqueue.add(shipmentScheduleId);

					tableRow.getAsOptionalBigDecimal(ShipmentScheduleWorkPackageParameters.PARAM_QtyToDeliver_Override)
							.ifPresent(qtyToDeliverOverride ->
							{
								final ProductId productId = ProductId.ofRepoId(shipmentSchedule.getM_Product_ID());
								qtysToDeliverOverride.put(shipmentScheduleId, StockQtyAndUOMQtys.ofQtyInStockUOM(qtyToDeliverOverride, productId));
							});
				}
		);

		final ShipmentScheduleWorkPackageParameters.ShipmentScheduleWorkPackageParametersBuilder workPackageParametersBuilder = newGenerateShipmentsParameters(
				pinstanceDAO.createSelectionId(),
				schedIdsToEnqueue,
				M_ShipmentSchedule_QuantityTypeToUse.ofCode(quantityType),
				isCompleteShipments,
				isShipToday)
				.qtysToDeliverOverride(QtyToDeliverMap.ofMap(qtysToDeliverOverride.build()))
				.onTheFlyPickToPackingInstructions(isOnTheFlyPickToPackingInstructions);

		final ShipmentScheduleEnqueuer.Result result = ShipmentScheduleEnqueuer.newInstance()
				.createWorkpackages(workPackageParametersBuilder.build());

		assertThat(result.getEnqueuedPackagesCount()).isGreaterThanOrEqualTo(1);
	}

	/**
	 * The "generate shipments" parameters for the given shipment schedules, with the selection filters the process uses.
	 */
	@NonNull
	private ShipmentScheduleWorkPackageParameters.ShipmentScheduleWorkPackageParametersBuilder newGenerateShipmentsParameters(
			@NonNull final PInstanceId pinstanceId,
			@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds,
			@NonNull final M_ShipmentSchedule_QuantityTypeToUse quantityType,
			final boolean isCompleteShipments,
			final boolean isShipToday)
	{
		final IQueryFilter<de.metas.handlingunits.model.I_M_ShipmentSchedule> queryFilter = queryBL.createCompositeQueryFilter(de.metas.handlingunits.model.I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleIds);

		return ShipmentScheduleWorkPackageParameters.builder()
				.adPInstanceId(pinstanceId)
				// NOTE: keep in sync with de.metas.handlingunits.shipmentschedule.process.M_ShipmentSchedule_EnqueueSelection.createShipmentSchedulesQueryFilters
				.queryFilters(shipmentService.createShipmentScheduleEnqueuerQueryFilters(queryFilter, Env.getZonedDateTime().toInstant()))
				.quantityType(quantityType)
				.completeShipments(isCompleteShipments)
				.isShipmentDateToday(isShipToday);
	}

	/**
	 * Generates shipments for the given shipment schedules, like the "generate shipments" process
	 * ({@code M_ShipmentSchedule_EnqueueSelection}) does in its process transaction: QuantityType=D, IsCompleteShipments=true, IsShipToday=false.
	 * The outcome (the failure, or the enqueued workpackages with the locks of their elements, as seen right before the commit) is kept for the
	 * {@code 'generate shipments' ended without error} and {@code ... shipment workpackage(s) ...} assertion steps.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>shipmentScheduleIdentifiers</b> -- comma-separated identifiers from M_ShipmentSchedule_StepDefData
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When 'generate shipments' is invoked for "s_a1,s_a2,s_b1"
	 * </pre>
	 */
	@When("'generate shipments' is invoked for {string}")
	public void generateShipmentsKeepingTheOutcome(@NonNull final String shipmentScheduleIdentifiers)
	{
		lastGenerateShipmentsRun = runGenerateShipmentsInProcessTrx(Env.copyCtx(Env.getCtx()), resolveShipmentScheduleIds(shipmentScheduleIdentifiers));
	}

	/**
	 * Stands in for "generate shipments" running while the recompute commits a schedule's quantity to deliver: the second schedule becomes eligible
	 * after "generate shipments" locked its selection, but before it re-reads that selection.
	 * <ol>
	 * <li>A blocker thread opens a transaction, inserts a {@code T_Lock} row for the first given schedule (owner {@value #LOCK_BLOCKER_OWNER},
	 * {@code IsAllowMultipleOwners='N'}, like the selection lock) and writes the second schedule's {@code QtyToDeliver} (its {@code QtyOrdered}),
	 * both uncommitted.</li>
	 * <li>Another thread generates shipments for all given schedules (see {@code 'generate shipments' is invoked for {string}}).
	 * Its selection lock statement then waits for the blocker's row (unique index {@code t_lock_reference_singleowner}); the step waits until
	 * {@code pg_stat_activity} shows that statement blocked by the blocker's backend.</li>
	 * <li>The blocker deletes its row and commits; the lock statement locks what matched when it started, so the second schedule is not locked.</li>
	 * </ol>
	 * The raw {@code T_Lock} row and the raw {@code QtyToDeliver} write are the documented exemption for a deterministic interleave:
	 * {@code QtyToDeliver} is the column the real recompute commits. The blocker's transaction is rolled back if the step fails midway, also by an
	 * {@code @After} hook. Pause the recompute queues before, so that no recompute rewrites {@code QtyToDeliver} meanwhile.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>shipmentScheduleIdentifiers</b> -- comma-separated identifiers of the schedules that are eligible when the selection is locked;
	 * the first one gets the blocker row<br>
	 * <b>becomingEligibleIdentifier</b> -- the schedule that becomes eligible after the selection was locked
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData<br>
	 * Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * When 'generate shipments' is invoked for "s0" while "s1" becomes eligible after the selection was locked
	 * </pre>
	 */
	@When("'generate shipments' is invoked for {string} while {string} becomes eligible after the selection was locked")
	public void generateShipmentsWhileAScheduleBecomesEligibleAfterLocking(
			@NonNull final String shipmentScheduleIdentifiers,
			@NonNull final String becomingEligibleIdentifier) throws Exception
	{
		final ImmutableList<ShipmentScheduleId> eligibleIds = resolveShipmentScheduleIds(shipmentScheduleIdentifiers);
		final I_M_ShipmentSchedule becomingEligible = InterfaceWrapperHelper.loadOutOfTrx(
				resolveShipmentScheduleIds(becomingEligibleIdentifier).get(0), I_M_ShipmentSchedule.class);
		final ShipmentScheduleId blockedId = eligibleIds.get(0);
		final ImmutableList<ShipmentScheduleId> allIds = ImmutableList.<ShipmentScheduleId>builder()
				.addAll(eligibleIds)
				.add(ShipmentScheduleId.ofRepoId(becomingEligible.getM_ShipmentSchedule_ID()))
				.build();
		final Properties ctx = Env.copyCtx(Env.getCtx());

		final CountDownLatch blockerReady = new CountDownLatch(1);
		final AtomicInteger blockerBackendPid = new AtomicInteger(-1);
		final AtomicReference<Throwable> blockerFailure = new AtomicReference<>();
		final CompletableFuture<Boolean> blockerCommit = new CompletableFuture<>();
		this.lockBlockerCommit = blockerCommit;
		final Thread blockerThread = new Thread(
				() -> {
					try (final IAutoCloseable ignored = Env.switchContext(ctx))
					{
						trxManager.callInThreadInheritedTrx(() -> {
							DB.executeUpdateAndThrowExceptionOnFail(
									"INSERT INTO T_Lock (AD_Table_ID, Record_ID, Owner, IsAutoCleanup, IsAllowMultipleOwners) VALUES (?, ?, ?, 'N', 'N')",
									new Object[] { shipmentScheduleTableId, blockedId.getRepoId(), LOCK_BLOCKER_OWNER },
									ITrx.TRXNAME_ThreadInherited);
							DB.executeUpdateAndThrowExceptionOnFail(
									"UPDATE M_ShipmentSchedule SET QtyToDeliver=? WHERE M_ShipmentSchedule_ID=?",
									new Object[] { becomingEligible.getQtyOrdered(), becomingEligible.getM_ShipmentSchedule_ID() },
									ITrx.TRXNAME_ThreadInherited);
							blockerBackendPid.set(DB.getSQLValueEx(ITrx.TRXNAME_ThreadInherited, "SELECT pg_backend_pid()"));
							blockerReady.countDown();

							if (!blockerCommit.get(LOCK_GAP_TIMEOUT_SECONDS, TimeUnit.SECONDS))
							{
								throw new AdempiereException("Rolling back the lock blocker's transaction");
							}
							DB.executeUpdateAndThrowExceptionOnFail(
									"DELETE FROM T_Lock WHERE Owner=? AND AD_Table_ID=? AND Record_ID=?",
									new Object[] { LOCK_BLOCKER_OWNER, shipmentScheduleTableId, blockedId.getRepoId() },
									ITrx.TRXNAME_ThreadInherited);
							return null;
						});
					}
					catch (final Throwable t)
					{
						blockerFailure.set(t);
					}
					finally
					{
						blockerReady.countDown();
					}
				},
				"generate-shipments-lock-blocker");
		blockerThread.setDaemon(true);
		this.lockBlockerThread = blockerThread;

		final AtomicReference<GenerateShipmentsRun> run = new AtomicReference<>();
		final Thread generateShipmentsThread = new Thread(
				() -> run.set(runGenerateShipmentsInProcessTrx(ctx, allIds)),
				"generate-shipments-during-lock-gap");
		generateShipmentsThread.setDaemon(true);

		try
		{
			blockerThread.start();
			assertThat(blockerReady.await(LOCK_GAP_TIMEOUT_SECONDS, TimeUnit.SECONDS)).as("The lock blocker reached its uncommitted state").isTrue();
			assertThat(blockerFailure.get()).as("Failure of the lock blocker").isNull();

			generateShipmentsThread.start();
			waitUntilSelectionLockIsBlockedBy(blockerBackendPid.get(), generateShipmentsThread, run);

			blockerCommit.complete(true);
			blockerThread.join(TimeUnit.SECONDS.toMillis(LOCK_GAP_TIMEOUT_SECONDS));
			assertThat(blockerThread.isAlive()).as("The lock blocker's thread is still running").isFalse();
			assertThat(blockerFailure.get()).as("Failure of the lock blocker").isNull();
		}
		finally
		{
			rollBackLockBlocker();
			generateShipmentsThread.join(TimeUnit.SECONDS.toMillis(LOCK_GAP_TIMEOUT_SECONDS));
		}

		assertThat(generateShipmentsThread.isAlive()).as("'generate shipments' is still running").isFalse();
		lastGenerateShipmentsRun = run.get();
		assertThat(lastGenerateShipmentsRun).as("Outcome of 'generate shipments'").isNotNull();
	}

	/**
	 * Safety net for {@code ... becomes eligible after the selection was locked}: rolls back the lock blocker's transaction if the step failed midway,
	 * so that no uncommitted blocker row holds back later lock statements.
	 */
	@After
	public void rollBackLockBlockerAfterScenario() throws InterruptedException
	{
		rollBackLockBlocker();
	}

	private void rollBackLockBlocker() throws InterruptedException
	{
		final CompletableFuture<Boolean> blockerCommit = this.lockBlockerCommit;
		if (blockerCommit != null)
		{
			blockerCommit.complete(false); // no-op if it was told to commit already
		}
		final Thread blockerThread = this.lockBlockerThread;
		if (blockerThread != null)
		{
			blockerThread.join(TimeUnit.SECONDS.toMillis(LOCK_GAP_TIMEOUT_SECONDS));
		}
	}

	private void waitUntilSelectionLockIsBlockedBy(
			final int blockerBackendPid,
			@NonNull final Thread generateShipmentsThread,
			@NonNull final AtomicReference<GenerateShipmentsRun> run) throws InterruptedException
	{
		final long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(LOCK_GAP_TIMEOUT_SECONDS);
		while (true)
		{
			if (!generateShipmentsThread.isAlive())
			{
				throw new AdempiereException("'generate shipments' ended before its selection lock waited for the blocker: " + run.get());
			}

			final int countBlocked = DB.getSQLValueEx(ITrx.TRXNAME_None,
					"SELECT COUNT(1) FROM pg_stat_activity WHERE wait_event_type='Lock' AND query ILIKE 'INSERT INTO T_Lock%' AND ?=ANY(pg_blocking_pids(pid))",
					blockerBackendPid);
			if (countBlocked > 0)
			{
				return;
			}

			if (System.currentTimeMillis() > deadline)
			{
				throw new AdempiereException("The selection lock of 'generate shipments' did not wait for the blocker within " + LOCK_GAP_TIMEOUT_SECONDS + "s");
			}
			Thread.sleep(50);
		}
	}

	/**
	 * Runs the enqueuer like the "generate shipments" process does (in its process transaction), and records the outcome right before the commit.
	 */
	@NonNull
	private GenerateShipmentsRun runGenerateShipmentsInProcessTrx(@NonNull final Properties ctx, @NonNull final ImmutableList<ShipmentScheduleId> shipmentScheduleIds)
	{
		final PInstanceId pinstanceId = pinstanceDAO.createSelectionId();
		final GenerateShipmentsRun.GenerateShipmentsRunBuilder run = GenerateShipmentsRun.builder()
				.pinstanceId(pinstanceId)
				.shipmentScheduleIds(ImmutableSet.copyOf(shipmentScheduleIds));
		try (final IAutoCloseable ignored = Env.switchContext(ctx))
		{
			final ShipmentScheduleWorkPackageParameters workPackageParameters = newGenerateShipmentsParameters(
					pinstanceId,
					shipmentScheduleIds,
					M_ShipmentSchedule_QuantityTypeToUse.TYPE_QTY_TO_DELIVER,
					true,
					false)
					.build();

			trxManager.callInThreadInheritedTrx(() -> {
				final ShipmentScheduleEnqueuer.Result result = ShipmentScheduleEnqueuer.newInstance(ctx, ITrx.TRXNAME_ThreadInherited).createWorkpackages(workPackageParameters);
				recordEnqueuedWorkPackagesAndLocks(run, pinstanceId, result, shipmentScheduleIds);
				return null;
			});
		}
		catch (final Throwable t)
		{
			run.failure(t);
		}
		return run.build();
	}

	private void recordEnqueuedWorkPackagesAndLocks(
			@NonNull final GenerateShipmentsRun.GenerateShipmentsRunBuilder run,
			@NonNull final PInstanceId pinstanceId,
			@NonNull final ShipmentScheduleEnqueuer.Result result,
			@NonNull final ImmutableList<ShipmentScheduleId> shipmentScheduleIds)
	{
		// every enqueued workpackage is listed, also one without shipment schedule elements
		final ImmutableListMultimap.Builder<Integer, ShipmentScheduleId> scheduleIdsByWorkPackageId = ImmutableListMultimap.builder();
		final ImmutableSet<Integer> workPackageIds = result.getEnqueuedPackageIds().stream()
				.map(QueueWorkPackageId::getRepoId)
				.collect(ImmutableSet.toImmutableSet());
		run.workPackageIds(workPackageIds);
		// the workpackages are not committed yet, so their elements are read in the process transaction
		queryBL.createQueryBuilder(I_C_Queue_Element.class)
				.addInArrayFilter(I_C_Queue_Element.COLUMNNAME_C_Queue_WorkPackage_ID, workPackageIds)
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_AD_Table_ID, shipmentScheduleTableId)
				.orderBy(I_C_Queue_Element.COLUMNNAME_C_Queue_Element_ID)
				.create()
				.stream()
				.forEach(element -> scheduleIdsByWorkPackageId.put(element.getC_Queue_WorkPackage_ID(), ShipmentScheduleId.ofRepoId(element.getRecord_ID())));
		run.scheduleIdsByWorkPackageId(scheduleIdsByWorkPackageId.build());

		// T_Lock is written out of transaction.
		// Raw SQL: ILockManager can tell whether a record is locked (by an owner), but cannot list the owners of a record's locks.
		final ImmutableMap.Builder<ShipmentScheduleId, String> lockOwnerByScheduleId = ImmutableMap.builder();
		for (final ShipmentScheduleId shipmentScheduleId : shipmentScheduleIds)
		{
			final String owner = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT string_agg(Owner, ',' ORDER BY Owner) FROM T_Lock WHERE AD_Table_ID=? AND Record_ID=?",
					shipmentScheduleTableId, shipmentScheduleId.getRepoId());
			if (owner != null)
			{
				lockOwnerByScheduleId.put(shipmentScheduleId, owner);
			}
		}
		run.lockOwnerByScheduleId(lockOwnerByScheduleId.build());
		run.selectionLockCount(DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM T_Lock WHERE Owner=? AND AD_Table_ID=? AND Record_ID IN ("
						+ shipmentScheduleIds.stream().map(id -> String.valueOf(id.getRepoId())).collect(Collectors.joining(",")) + ")",
				"ShipmentScheduleEnqueuer_" + pinstanceId.getRepoId(),
				shipmentScheduleTableId));
	}

	@NonNull
	private ImmutableList<ShipmentScheduleId> resolveShipmentScheduleIds(@NonNull final String commaSeparatedIdentifiers)
	{
		return StepDefUtil.extractIdentifiers(commaSeparatedIdentifiers)
				.stream()
				.map(identifier -> ShipmentScheduleId.ofRepoId(shipmentScheduleTable.get(identifier).getM_ShipmentSchedule_ID()))
				.collect(ImmutableList.toImmutableList());
	}

	@NonNull
	private GenerateShipmentsRun getLastGenerateShipmentsRun()
	{
		assertThat(lastGenerateShipmentsRun).as("Outcome of a previous 'generate shipments' step of this scenario").isNotNull();
		return lastGenerateShipmentsRun;
	}

	/**
	 * Asserts that the last {@code 'generate shipments' is invoked for ...} step ended without any error, e.g. without a
	 * {@code LockFailedException} when moving the schedules' locks from the selection to the workpackages; the failure message includes the error's.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then 'generate shipments' ended without error
	 * </pre>
	 */
	@Then("'generate shipments' ended without error")
	public void assertGenerateShipmentsEndedWithoutError()
	{
		final Throwable failure = getLastGenerateShipmentsRun().getFailure();
		if (failure != null)
		{
			throw new AssertionError("'generate shipments' failed: " + failure.getMessage(), failure);
		}
	}

	/**
	 * Asserts the workpackages that the last {@code 'generate shipments' is invoked for ...} step enqueued (scoped to its AD_PInstance_ID),
	 * and that together they contain exactly the given shipment schedules.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>expectedCount</b> -- number of enqueued workpackages<br>
	 * <b>shipmentScheduleIdentifiers</b> -- comma-separated identifiers of all shipment schedules in those workpackages
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And exactly 1 shipment workpackage was enqueued containing "s0"
	 * </pre>
	 */
	@Then("exactly {int} shipment workpackage(s) was/were enqueued containing {string}")
	public void assertEnqueuedShipmentWorkPackages(final int expectedCount, @NonNull final String shipmentScheduleIdentifiers)
	{
		final GenerateShipmentsRun run = getLastGenerateShipmentsRun();
		assertThat(run.getWorkPackageIds()).as("Enqueued shipment workpackages of %s", run).hasSize(expectedCount);
		assertThat(run.getScheduleIdsByWorkPackageId().values())
				.as("Shipment schedules in the enqueued workpackages of %s", run)
				.containsExactlyInAnyOrderElementsOf(resolveShipmentScheduleIds(shipmentScheduleIdentifiers));
	}

	/**
	 * Asserts on the last {@code 'generate shipments' is invoked for ...} step, right before its commit: each enqueued workpackage contains the
	 * shipment schedules of one header aggregation key and owns their locks ({@code ShipmentScheds_<HeaderAggregationKey>_...}),
	 * and no lock is left with the selection ({@code ShipmentScheduleEnqueuer_<AD_PInstance_ID>}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And each enqueued shipment workpackage owns the locks of its shipment schedules of one header aggregation key, and the selection lock is released
	 * </pre>
	 */
	@Then("each enqueued shipment workpackage owns the locks of its shipment schedules of one header aggregation key, and the selection lock is released")
	public void assertWorkPackagesOwnTheirLocks()
	{
		final GenerateShipmentsRun run = getLastGenerateShipmentsRun();
		final SoftAssertions softly = new SoftAssertions();
		final Set<String> headerAggregationKeys = new HashSet<>();
		final Set<String> lockOwners = new HashSet<>();
		for (final Integer workPackageId : run.getWorkPackageIds())
		{
			final ImmutableList<ShipmentScheduleId> scheduleIds = run.getScheduleIdsByWorkPackageId().get(workPackageId);
			if (scheduleIds.isEmpty())
			{
				softly.fail("Workpackage %s contains no shipment schedule", workPackageId);
				continue;
			}
			final Set<String> keysOfWorkPackage = scheduleIds.stream()
					.map(scheduleId -> InterfaceWrapperHelper.loadOutOfTrx(scheduleId, I_M_ShipmentSchedule.class).getHeaderAggregationKey())
					.collect(Collectors.toSet());
			softly.assertThat(keysOfWorkPackage).as("Header aggregation keys in workpackage %s", workPackageId).hasSize(1);
			final String headerAggregationKey = keysOfWorkPackage.iterator().next();
			softly.assertThat(headerAggregationKeys.add(headerAggregationKey)).as("Header aggregation key %s only in workpackage %s", headerAggregationKey, workPackageId).isTrue();

			final Set<String> ownersOfWorkPackage = scheduleIds.stream()
					.map(scheduleId -> run.getLockOwnerByScheduleId().get(scheduleId))
					.collect(Collectors.toSet());
			softly.assertThat(ownersOfWorkPackage).as("Lock owners of the shipment schedules in workpackage %s", workPackageId)
					.hasSize(1)
					.allSatisfy(owner -> assertThat(owner).startsWith("ShipmentScheds_" + headerAggregationKey + "_"));
			softly.assertThat(lockOwners.addAll(ownersOfWorkPackage)).as("Lock owner of workpackage %s is its own", workPackageId).isTrue();
		}
		softly.assertThat(run.getSelectionLockCount()).as("Locks left with the selection of %s", run).isZero();
		softly.assertAll();
	}

	/**
	 * Asserts that no lock exists for the given shipment schedule.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>shipmentScheduleIdentifier</b> -- identifier from M_ShipmentSchedule_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the shipment schedule "s1" is not locked
	 * </pre>
	 */
	@Then("the shipment schedule {string} is not locked")
	public void assertShipmentScheduleNotLocked(@NonNull final String shipmentScheduleIdentifier)
	{
		final ShipmentScheduleId shipmentScheduleId = resolveShipmentScheduleIds(shipmentScheduleIdentifier).get(0);
		assertThat(lockManager.isLocked(I_M_ShipmentSchedule.class, shipmentScheduleId.getRepoId()))
				.as("Shipment schedule %s is locked", shipmentScheduleIdentifier)
				.isFalse();
	}

	/**
	 * Outcome of a {@code 'generate shipments' is invoked for ...} step; the workpackages and locks as seen right before its commit.
	 */
	@Value
	@Builder
	private static class GenerateShipmentsRun
	{
		@NonNull PInstanceId pinstanceId;
		@NonNull ImmutableSet<ShipmentScheduleId> shipmentScheduleIds;
		@Nullable Throwable failure;
		@NonNull @Builder.Default ImmutableSet<Integer> workPackageIds = ImmutableSet.of();
		@NonNull @Builder.Default ImmutableListMultimap<Integer, ShipmentScheduleId> scheduleIdsByWorkPackageId = ImmutableListMultimap.of();
		@NonNull @Builder.Default ImmutableMap<ShipmentScheduleId, String> lockOwnerByScheduleId = ImmutableMap.of();
		@Builder.Default int selectionLockCount = -1;
	}

	/**
	 * Poll for a shipment/receipt created via async workpackage processing. Waits up to N seconds.
	 * Finds the M_InOut via M_ShipmentSchedule_QtyPicked.M_InOutLine_ID, filters by DocStatus if given.
	 * Stores the found M_InOut in M_InOut_StepDefData under the given identifier.
	 * Every row is checked; rows that share an M_InOut_ID alias must resolve to the same shipment.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the schedule that triggered the shipment<br>
	 * <b>M_InOut_ID</b> — (required) alias to store the found shipment under<br>
	 * <b>DocStatus</b> — (optional) filter by doc status (CO, DR, etc.)<br>
	 * <b>OPT.IgnoreCreated.M_InOut_ID.Identifier</b> — (optional) comma-separated shipment identifiers to skip<br>
	 * <b>REST.Context.M_InOut_ID</b> — (optional) store M_InOut_ID in REST test context variable<br>
	 * <b>REST.Context.DocumentNo</b> — (optional) store DocumentNo in REST test context variable<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And after not more than 60s, M_InOut is found:
	 *   | M_ShipmentSchedule_ID | M_InOut_ID | DocStatus |
	 *   | shipmentSchedule_1    | shipment_1 | CO        |
	 * </pre>
	 */
	@And("^after not more than (.*)s, M_InOut is found:$")
	public void shipmentIsFound(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> waitForShipmentOfSchedule(timeoutSec, row));
	}

	private void waitForShipmentOfSchedule(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final I_M_ShipmentSchedule shipmentSchedule = InterfaceWrapperHelper.create(
				row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID).lookupIn(shipmentScheduleTable),
				I_M_ShipmentSchedule.class);

		final StepDefDataIdentifier shipmentIdentifier = row.getAsIdentifier(COLUMNNAME_M_InOut_ID);
		final String docStatus = row.getAsOptionalString(I_M_InOut.COLUMNNAME_DocStatus).orElse(null);

		final Set<InOutLineId> alreadyCreatedShipmentLines = row.getAsOptionalString("OPT.IgnoreCreated" + "." + COLUMNNAME_M_InOut_ID + "." + TABLECOLUMN_IDENTIFIER)
				.map(StepDefUtil::extractIdentifiers)
				.map(this::getShipmentLinesForShipmentIdentifiers)
				.orElseGet(ImmutableSet::of);

		final Set<Integer> linesToIgnore = alreadyCreatedShipmentLines.isEmpty()
				? ImmutableSet.of(-1)
				: alreadyCreatedShipmentLines.stream().map(InOutLineId::getRepoId).collect(ImmutableSet.toImmutableSet());

		final Supplier<Boolean> isShipmentCreated = () -> {

			final List<I_M_ShipmentSchedule_QtyPicked> qtyPickedRecords = queryBL
					.createQueryBuilder(I_M_ShipmentSchedule_QtyPicked.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_M_ShipmentSchedule_QtyPicked.COLUMNNAME_M_ShipmentSchedule_ID, shipmentSchedule.getM_ShipmentSchedule_ID())
					.addNotNull(I_M_ShipmentSchedule_QtyPicked.COLUMNNAME_M_InOutLine_ID)
					.addNotInArrayFilter(I_M_ShipmentSchedule_QtyPicked.COLUMN_M_InOutLine_ID, linesToIgnore)
					.create()
					.list(I_M_ShipmentSchedule_QtyPicked.class);

			if (qtyPickedRecords.isEmpty())
			{
				return false;
			}

			final Set<InOutLineId> shipmentLineIds = qtyPickedRecords.stream()
					.map(I_M_ShipmentSchedule_QtyPicked::getM_InOutLine_ID)
					.map(InOutLineId::ofRepoId)
					.collect(ImmutableSet.toImmutableSet());

			final Set<InOutId> inOutIds = queryBL
					.createQueryBuilder(I_M_InOutLine.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_M_InOutLine.COLUMNNAME_M_InOutLine_ID, shipmentLineIds)
					.create()
					.stream()
					.map(I_M_InOutLine::getM_InOut_ID)
					.map(InOutId::ofRepoId)
					.collect(Collectors.toSet());

			if (inOutIds.size() > 1)
			{
				throw new AdempiereException("More than one M_InOut found for shipmentSchedule=" + shipmentSchedule.getM_ShipmentSchedule_ID());
			}

			final IQueryBuilder<I_M_InOut> shipmentQueryBuilder = queryBL
					.createQueryBuilder(I_M_InOut.class)
					.addOnlyActiveRecordsFilter();

			if (docStatus != null)
			{
				shipmentQueryBuilder.addEqualsFilter(I_M_InOut.COLUMNNAME_DocStatus, docStatus);
			}

			final I_M_InOut shipment = shipmentQueryBuilder
					.addEqualsFilter(I_M_InOut.COLUMNNAME_M_InOut_ID, inOutIds.iterator().next().getRepoId())
					.create()
					.firstOnly(I_M_InOut.class);

			if (shipment != null)
			{
				inoutTable.getOptional(shipmentIdentifier).ifPresent(prevShipment -> assertThat(prevShipment.getM_InOut_ID()).isEqualTo(shipment.getM_InOut_ID()));
				inoutTable.putOrReplace(shipmentIdentifier, shipment);
				restTestContext.setIntVariableFromRow(row, shipment::getM_InOut_ID);

				row.getAsOptionalIdentifier("REST.Context.M_InOut_ID")
						.ifPresent(id -> restTestContext.setVariable(id.getAsString(), shipment.getM_InOut_ID()));
				row.getAsOptionalIdentifier("REST.Context.DocumentNo")
						.ifPresent(id -> restTestContext.setVariable(id.getAsString(), shipment.getDocumentNo()));

				return true;
			}

			return false;
		};

		StepDefUtil.tryAndWait(timeoutSec, 500, isShipmentCreated);
	}

	/**
	 * Reverse a shipment/receipt and store the reversal under a new identifier.
	 * Performs Reverse_Correct doc action, then loads the reversal M_InOut record via Reversal_ID.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns (none — parameters are in the step text, not a DataTable)
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And the shipment identified by shipment_1 is reversed as shipment_1_reversal
	 * </pre>
	 */
	@And("^the (shipment|material receipt|return inOut) identified by (.*) is reversed as (.*)$")
	public void reverseInOut(
			@NonNull @SuppressWarnings("unused") final String model_UNUSED,
			@NonNull final String identifier,
			@NonNull final String reversalIdentifier)
	{
		final I_M_InOut inout = inoutTable.get(identifier);
		InterfaceWrapperHelper.refresh(inout);
		DocumentProcessingInTrx.processEx(inout, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);

		final InOutId reversalId = InOutId.ofRepoId(inout.getReversal_ID());
		final I_M_InOut reversal = inOutDAO.getById(reversalId);
		inoutTable.put(reversalIdentifier, reversal);
	}

	/**
	 * Process a shipment/receipt/return with a document action. No DataTable — parameters are in the step text.
	 * Actions: completed, reactivated, reversed, voided, closed.
	 * Note: "reversed" does NOT store the reversal; use "is reversed as &lt;reversalIdentifier&gt;" step instead if you need the reversal record.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns (none — parameters are in the step text)
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And the shipment identified by shipment_1 is completed
	 * And the shipment identified by shipment_1 is reversed
	 * And the material receipt identified by receipt_1 is completed
	 * </pre>
	 */
	@And("^the (shipment|material receipt|return inOut) identified by (.*) is (completed|reactivated|reversed|voided|closed)$")
	public void processInOut(
			@NonNull @SuppressWarnings("unused") final String model_UNUSED,
			@NonNull final String shipmentIdentifier,
			@NonNull final String action)
	{
		final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);
		InterfaceWrapperHelper.refresh(shipment);

		switch (StepDefDocAction.valueOf(action))
		{
			case completed:
				shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
				break;
			case reactivated:
				shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_ReActivate, IDocument.STATUS_InProgress);
				break;
			case reversed:
				shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
				break;
			case voided:
				shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_Void, IDocument.STATUS_Voided);
				break;
			case closed:
				shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_Close, IDocument.STATUS_Closed);
				break;
			default:
				throw new AdempiereException("Unhandled M_InOut action")
						.appendParametersToMessage()
						.setParameter("action:", action);
		}
	}

	private void reverse(@NonNull final I_M_InOut shipment)
	{
		shipment.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInOut.completeIt() won't complete it
		DocumentProcessingInTrx.processEx(shipment, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
	}

	/**
	 * Reverses the shipment like {@code the shipment identified by ... is reversed}, but keeps the reversal's transaction open while the pending shipment schedule
	 * recompute pass runs; the transaction is committed after the pass. Requires the paused recompute queues.
	 * While the transaction is open, asserts out of transaction that the reversal is not visible: the shipment is still completed and the
	 * sum of {@code M_ShipmentSchedule_QtyPicked.QtyPicked} over the shipment's lines is unchanged.
	 * <p>
	 * The real trigger: reversing a shipment ({@code M_InOut} Reverse_Correct, {@code M_InOut.java:295}) reopens the picking jobs of its HUs
	 * ({@code PickingJobService.reopenPickingJobs} -> {@code PickingJobReopenCommand}), which replays one add-qty-picked request per picked TU of an
	 * aggregate HU through the same VHU, merging them via {@code HUShipmentScheduleBL.tryMergeQtyPickedIntoExistingForVHU}. The reversal's transaction commits
	 * at an arbitrary moment in relation to a recompute pass; the held transaction makes that moment deterministic.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>shipmentIdentifier</b> -- the shipment's identifier in M_InOut_StepDefData
	 * @cucumber.depends StepDefData: M_InOut_StepDefData<br>
	 *   Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * When the shipment identified by shipment is reversed, committed only after the pending recompute ran
	 * </pre>
	 */
	@And("the shipment identified by {word} is reversed, committed only after the pending recompute ran")
	public void reverseShipmentCommittedAfterRecompute(@NonNull final String shipmentIdentifier) throws InterruptedException
	{
		final I_M_InOut shipmentOutOfTrx = inoutTable.get(shipmentIdentifier);
		final ImmutableSet<Integer> lineIds = inOutDAO.retrieveLines(shipmentOutOfTrx)
				.stream()
				.map(org.compiere.model.I_M_InOutLine::getM_InOutLine_ID)
				.collect(ImmutableSet.toImmutableSet());
		assertThat(lineIds).as("Lines of shipment %s", shipmentIdentifier).isNotEmpty();
		final BigDecimal qtyPickedBefore = retrieveQtyPickedOutOfTrx(lineIds);
		assertThat(qtyPickedBefore).as("QtyPicked of the shipment %s before its reversal", shipmentIdentifier).isGreaterThan(BigDecimal.ZERO);

		recomputeRaceHarness.runInTransactionCommittedAfterRecompute(
				() -> {
					final I_M_InOut shipment = InterfaceWrapperHelper.load(shipmentOutOfTrx.getM_InOut_ID(), I_M_InOut.class);
					reverse(shipment);
					return null;
				},
				() -> {
					assertThat(InterfaceWrapperHelper.loadOutOfTrx(shipmentOutOfTrx.getM_InOut_ID(), I_M_InOut.class).getDocStatus())
							.as("DocStatus of shipment %s visible outside the reversal's transaction", shipmentIdentifier)
							.isEqualTo(IDocument.STATUS_Completed);
					assertThat(retrieveQtyPickedOutOfTrx(lineIds))
							.as("QtyPicked of the shipment lines visible outside the reversal's transaction (the reversal must not commit before the recompute pass ran)")
							.isEqualByComparingTo(qtyPickedBefore);
				});
	}

	private BigDecimal retrieveQtyPickedOutOfTrx(@NonNull final Set<Integer> shipmentLineIds)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_M_ShipmentSchedule_QtyPicked.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_ShipmentSchedule_QtyPicked.COLUMNNAME_M_InOutLine_ID, shipmentLineIds)
				.create()
				.stream()
				.map(I_M_ShipmentSchedule_QtyPicked::getQtyPicked)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/**
	 * Load an existing M_InOut by matching on M_InOutLine.QtyEntered (and optionally C_OrderLine_ID).
	 * Validates DocStatus and optionally C_Order_ID. Stores both the line and header in StepDefData.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>QtyEntered</b> — (required) quantity to match the M_InOutLine by<br>
	 * <b>M_InOutLine_ID</b> — (required, identifier) alias to store the found shipment line<br>
	 * <b>M_InOut_ID</b> — (required, identifier) alias to store the found shipment header<br>
	 * <b>DocStatus</b> — (required) expected document status (CO, DR, etc.)<br>
	 * <b>C_OrderLine_ID</b> — (optional, identifier-ref) narrow search to lines for a specific order line<br>
	 * <b>C_Order_ID</b> — (optional, identifier-ref) assert the shipment belongs to a specific order<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_InOutLine_StepDefData, C_OrderLine_StepDefData, C_Order_StepDefData
	 */
	@And("load M_InOut:")
	public void loadM_InOut(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final BigDecimal qtyEntered = row.getAsBigDecimal(I_M_InOutLine.COLUMNNAME_QtyEntered);

			final IQueryBuilder<I_M_InOutLine> shipmentLineBuilder = queryBL.createQueryBuilder(I_M_InOutLine.class)
					.addEqualsFilter(I_M_InOutLine.COLUMNNAME_QtyEntered, qtyEntered);

			row.getAsOptionalIdentifier(I_M_InOutLine.COLUMNNAME_C_OrderLine_ID)
					.ifPresent(orderLineIdentifier -> {
						final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
						shipmentLineBuilder.addEqualsFilter(I_M_InOutLine.COLUMNNAME_C_OrderLine_ID, orderLine.getC_OrderLine_ID());
					});

			final I_M_InOutLine shipmentLine = shipmentLineBuilder.create()
					.firstOnlyNotNull(I_M_InOutLine.class);

			final StepDefDataIdentifier shipmentLineIdentifier = row.getAsIdentifier(I_M_InOutLine.COLUMNNAME_M_InOutLine_ID);
			inoutLineTable.putOrReplace(shipmentLineIdentifier, shipmentLine);

			final I_M_InOut shipment = InterfaceWrapperHelper.load(shipmentLine.getM_InOut_ID(), I_M_InOut.class);
			assertThat(shipment).isNotNull();

			final String docStatus = row.getAsString(I_M_InOut.COLUMNNAME_DocStatus);
			assertThat(shipment.getDocStatus()).isEqualTo(docStatus);

			row.getAsOptionalIdentifier(COLUMNNAME_C_Order_ID)
					.ifPresent(orderIdentifier -> {
						final I_C_Order order = orderTable.get(orderIdentifier);
						assertThat(shipment.getC_Order_ID()).isEqualTo(order.getC_Order_ID());
					});

			final StepDefDataIdentifier shipmentIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
			inoutTable.putOrReplace(shipmentIdentifier, shipment);
		});
	}

	/**
	 * Perform an arbitrary document action on a shipment/receipt. Uses DocAction codes directly (CO, RC, RA, VO, CL).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) the shipment to process<br>
	 * <b>DocAction</b> — (required) document action code: CO, RC, RA, VO, CL<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And perform shipment document action
	 *   | M_InOut_ID | DocAction |
	 *   | shipment_1 | RC        |
	 * </pre>
	 */
	@And("perform shipment document action")
	public void reverseShipment(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(row ->
		{
			final I_M_InOut shipment = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(inoutTable);
			final String docAction = row.getAsString(I_M_InOut.COLUMNNAME_DocAction);
			DocumentProcessingInTrx.processEx(shipment, docAction, null);
		});
	}

	/**
	 * Locate M_InOut via M_ShipmentSchedule_QtyPicked and store it in StepDefData.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the schedule that triggered the shipment<br>
	 * <b>M_InOut_ID</b> — (required, identifier) alias to store the found shipment<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_InOut_StepDefData
	 */
	@Then("locate M_InOut by shipment schedule Id")
	public void locate_shipment_by_scheduleId(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(this::locateShipmentByScheduleId);
	}

	@And("validate M_In_Out status")
	public void validate_M_In_Out_status(@NonNull final DataTable table)
	{
		DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_InOut_ID)
				.forEach(row -> {
					final I_M_InOut shipment = row.getAsIdentifier().lookupNotNullIn(inoutTable);
					InterfaceWrapperHelper.refresh(shipment);

					final SoftAssertions softly = new SoftAssertions();

					row.getAsOptionalEnum(COLUMNNAME_DocStatus, DocStatus.class)
							.ifPresent(docStatus -> assertThat(shipment.getDocStatus()).as("DocStatus").isEqualTo(docStatus.getCode()));

					softly.assertAll();
				});
	}

	/**
	 * Asserts that the shipment belongs to the async batch of the workpackage that created it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, C_Queue_WorkPackage_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the M_InOut shipment1 carries the C_Async_Batch_ID of the C_Queue_WorkPackage shipmentWorkPackage
	 * </pre>
	 */
	@And("^the M_InOut (.*) carries the C_Async_Batch_ID of the C_Queue_WorkPackage (.*)$")
	public void shipment_carries_async_batch_of_workpackage(
			@NonNull final String shipmentIdentifier,
			@NonNull final String workPackageIdentifier)
	{
		final I_C_Queue_WorkPackage workPackage = workPackageTable.get(workPackageIdentifier);
		assertThat(workPackage.getC_Async_Batch_ID()).as("C_Async_Batch_ID of C_Queue_WorkPackage %s", workPackageIdentifier).isGreaterThan(0);

		final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);
		InterfaceWrapperHelper.refresh(shipment);
		assertThat(shipment.getC_Async_Batch_ID()).as("C_Async_Batch_ID of M_InOut %s", shipmentIdentifier).isEqualTo(workPackage.getC_Async_Batch_ID());
	}

	@And("^reset M_InOut packing lines for shipment (.*)$")
	public void reset_M_InOut_PackingLines(@NonNull final String shipmentIdentifier)
	{
		final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);
		assertThat(shipment).isNotNull();

		huInOutBL.recreatePackingMaterialLines(shipment);
	}

	@And("^validate no M_InOut found for C_Order identified by (.*)$")
	public void no_M_InOut_found(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		assertThat(order).isNotNull();

		final I_M_InOut inOut = queryBL.createQueryBuilder(I_M_InOut.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.create()
				.firstOnly(I_M_InOut.class);

		assertThat(inOut).isNull();
	}

	/**
	 * Updates fields of an existing {@code M_InOut} (e.g. before or after completion, or a non-quantity field before reactivation) and saves it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_InOut_ID</b> — (required, identifier-ref) the shipment/receipt to update<br>
	 *   <b>MovementDate</b> — (optional) new movement date, e.g. 2022-05-17<br>
	 *   <b>POReference</b> — (optional) new PO reference<br>
	 *   <b>M_Tour_ID</b> — (optional, identifier-ref; also read as <code>OPT.M_Tour_ID</code>) tour to set on the shipment<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_Tour_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update M_InOut:
	 *   | M_InOut_ID | MovementDate | POReference |
	 *   | shipment_1 | 2022-05-17   | PO_4711     |
	 * </pre>
	 */
	@And("update M_InOut:")
	public void update_M_InOut(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_M_InOut inOut = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(inoutTable);
			InterfaceWrapperHelper.refresh(inOut);

			row.getAsOptionalLocalDateTimestamp(I_M_InOut.COLUMNNAME_MovementDate)
					.ifPresent(inOut::setMovementDate);
			row.getAsOptionalIdentifier("M_Tour_ID")
					.ifPresent(tourIdentifier -> inOut.setM_Tour_ID(tourTable.get(tourIdentifier).getM_Tour_ID()));
			row.getAsOptionalString(I_M_InOut.COLUMNNAME_POReference)
					.ifPresent(inOut::setPOReference);

			InterfaceWrapperHelper.saveRecord(inOut);
		});
	}

	/**
	 * Manually create M_InOut records (shipment/receipt). Primarily used for testing doc actions on manually created documents.
	 * Uses legacy DataTableUtil (not DataTableRow). Stores created record in M_InOut_StepDefData.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID.Identifier</b> — (required) alias to store the created record<br>
	 * <b>C_BPartner_ID.Identifier</b> — (required) business partner<br>
	 * <b>C_BPartner_Location_ID.Identifier</b> — (required) BP location<br>
	 * <b>IsSOTrx</b> — (required) true=shipment, false=receipt<br>
	 * <b>DeliveryRule</b> — (required) delivery rule code<br>
	 * <b>DeliveryViaRule</b> — (required) delivery via rule code<br>
	 * <b>FreightCostRule</b> — (required) freight cost rule code<br>
	 * <b>M_Warehouse_ID.Identifier</b> — (required) warehouse<br>
	 * <b>MovementDate</b> — (required) movement date<br>
	 * <b>MovementType</b> — (required) movement type code<br>
	 * <b>PriorityRule</b> — (required) priority rule code<br>
	 * <b>OPT.DocBaseType</b> — (optional) doc base type + OPT.DocSubType for doc type lookup<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData, M_Warehouse_StepDefData
	 * @cucumber.example <pre>
	 * And metasfresh contains M_InOut:
	 *   | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | IsSOTrx | DeliveryRule | DeliveryViaRule | FreightCostRule | M_Warehouse_ID.Identifier | MovementDate | MovementType | PriorityRule |
	 *   | shipment_1            | bpartner_1               | bpLocation_1                      | true    | F            | D               | I               | warehouse_1               | 2022-05-17   | C-           | 5            |
	 * </pre>
	 */
	@And("metasfresh contains M_InOut:")
	public void create_M_InOut(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final I_M_InOut inOut = InterfaceWrapperHelper.newInstance(I_M_InOut.class);

			final I_C_BPartner bPartner = row.getAsIdentifier(I_M_InOut.COLUMNNAME_C_BPartner_ID).lookupNotNullIn(bpartnerTable);
			inOut.setC_BPartner_ID(bPartner.getC_BPartner_ID());

			final I_C_BPartner_Location bPartnerLocation = row.getAsIdentifier(I_M_InOut.COLUMNNAME_C_BPartner_Location_ID).lookupNotNullIn(bpartnerLocationTable);
			inOut.setC_BPartner_Location_ID(bPartnerLocation.getC_BPartner_Location_ID());

			inOut.setIsSOTrx(row.getAsBoolean(COLUMNNAME_IsSOTrx));

			row.getAsOptionalString(COLUMNNAME_DocBaseType).ifPresent(docBaseType -> {
				final String docSubType = row.getAsOptionalString(COLUMNNAME_DocSubType).orElse(null);

				final I_C_DocType docType = queryBL.createQueryBuilder(I_C_DocType.class)
						.addEqualsFilter(COLUMNNAME_DocBaseType, docBaseType)
						.addEqualsFilter(COLUMNNAME_DocSubType, docSubType)
						.create()
						.firstOnlyNotNull(I_C_DocType.class);

				inOut.setC_DocType_ID(docType.getC_DocType_ID());
			});

			inOut.setDeliveryRule(row.getAsString(I_M_InOut.COLUMNNAME_DeliveryRule));
			inOut.setDeliveryViaRule(row.getAsString(I_M_InOut.COLUMNNAME_DeliveryViaRule));
			inOut.setFreightCostRule(row.getAsString(I_M_InOut.COLUMNNAME_FreightCostRule));

			row.getAsOptionalIdentifier(I_M_InOut.COLUMNNAME_M_Warehouse_ID)
					.ifPresent(warehouseIdentifier -> {
						final int warehouseId = warehouseIdentifier.lookupNotNullIn(warehouseTable).getM_Warehouse_ID();
						inOut.setM_Warehouse_ID(warehouseId);
					});

			inOut.setMovementDate(row.getAsLocalDateTimestamp(I_M_InOut.COLUMNNAME_MovementDate));
			inOut.setMovementType(row.getAsString(I_M_InOut.COLUMNNAME_MovementType));
			inOut.setPriorityRule(row.getAsString(I_M_InOut.COLUMNNAME_PriorityRule));

			InterfaceWrapperHelper.saveRecord(inOut);

			final StepDefDataIdentifier inOutIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
			inoutTable.putOrReplace(inOutIdentifier, inOut);
		});
	}

	private void locateShipmentByScheduleId(@NonNull final DataTableRow row)
	{
		final I_M_ShipmentSchedule shipmentSchedule = InterfaceWrapperHelper.create(
				row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID).lookupIn(shipmentScheduleTable),
				I_M_ShipmentSchedule.class);

		final List<I_M_ShipmentSchedule_QtyPicked> shipmentScheduleQtyPickedRecords = shipmentScheduleAllocDAO.retrieveAllQtyPickedRecords(shipmentSchedule, I_M_ShipmentSchedule_QtyPicked.class);
		final InOutLineId lineId = InOutLineId.ofRepoId(shipmentScheduleQtyPickedRecords.get(0).getM_InOutLine_ID());

		final I_M_InOut shipmentRecord = inOutDAO.retrieveInOutByLineIds(ImmutableSet.of(lineId)).get(lineId);

		final StepDefDataIdentifier shipmentIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
		inoutTable.put(shipmentIdentifier, shipmentRecord);
	}

	/**
	 * Poll for a customer return M_InOut matching a C_Order and C_DocType.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_Order_ID</b> — (required, identifier-ref) the order the return is linked to<br>
	 * <b>C_DocType_ID</b> — (required, identifier-ref) the expected doc type<br>
	 * <b>M_InOut_ID</b> — (required, identifier) alias to store the found customer return<br>
	 * @cucumber.depends StepDefData: C_Order_StepDefData, C_DocType_StepDefData, M_InOut_StepDefData
	 */
	@And("^after not more than (.*)s, Customer Return is found:$")
	public void customerReturnIsFound(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		DataTableRows.of(dataTable).forEach(row -> findCustomerReturn(timeoutSec, row));
	}

	private void findCustomerReturn(
			final int timeoutSec,
			@NonNull final DataTableRow row) throws InterruptedException
	{
		final I_M_InOut customerReturnRecord = StepDefUtil.tryAndWaitForItem(timeoutSec, 500, () -> isCustomerReturnFound(row));

		final StepDefDataIdentifier customerReturnIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
		inoutTable.put(customerReturnIdentifier, customerReturnRecord);
	}

	@And("^the (shipment|material receipt) identified by (.*) is (completed) and an exception with error-code (.*) is thrown")
	public void complete_inOut_expect_exception(
			@NonNull final String model_UNUSED,
			@NonNull final String shipmentIdentifier,
			@NonNull final String action,
			@NonNull final String errorCode)
	{
		try
		{
			processInOut(model_UNUSED, shipmentIdentifier, action);
			assertThat(1).as("An Exception should have been thrown !").isEqualTo(2);
		}
		catch (final AdempiereException exception)
		{
			assertThat(exception.getErrorCode()).as("ErrorCode of %s", exception).isEqualTo(errorCode);
		}
	}

	@NonNull
	private ItemProvider.ProviderResult<I_M_InOut> isCustomerReturnFound(@NonNull final DataTableRow row)
	{
		final I_C_Order orderRecord = row.getAsIdentifier(I_M_InOut.COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);
		final I_C_DocType docTypeRecord = row.getAsIdentifier(I_M_InOut.COLUMNNAME_C_DocType_ID).lookupNotNullIn(docTypeTable);

		final Optional<I_M_InOut> customerReturnRecord = queryBL
				.createQueryBuilder(I_M_InOut.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_InOut.COLUMNNAME_C_DocType_ID, docTypeRecord.getC_DocType_ID())
				.addEqualsFilter(I_M_InOut.COLUMNNAME_C_Order_ID, orderRecord.getC_Order_ID())
				.create()
				.firstOnlyOptional(I_M_InOut.class);

		return customerReturnRecord.map(ItemProvider.ProviderResult::resultWasFound)
				.orElseGet(() -> ItemProvider.ProviderResult.resultWasNotFound(getCurrentCustomerReturnContext(orderRecord, docTypeRecord)));
	}

	@NonNull
	private String getCurrentCustomerReturnContext(@NonNull final I_C_Order orderRecord, @NonNull final I_C_DocType docTypeRecord)
	{
		final StringBuilder message = new StringBuilder();

		message.append("Looking for customer return instance with:").append("\n")
				.append(I_M_InOut.COLUMNNAME_C_Order_ID).append(" : ").append(orderRecord.getC_Order_ID()).append("\n")
				.append(I_M_InOut.COLUMNNAME_C_DocType_ID).append(" : ").append(docTypeRecord.getC_DocType_ID()).append("\n");

		message.append("See all M_InOut records for C_Order_ID = ").append(orderRecord.getC_Order_ID()).append(" and C_DocType_ID = ")
				.append(docTypeRecord.getC_DocType_ID()).append(":\n");

		queryBL.createQueryBuilder(I_M_InOut.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_InOut.COLUMNNAME_C_DocType_ID, docTypeRecord.getC_DocType_ID())
				.addEqualsFilter(I_M_InOut.COLUMNNAME_C_Order_ID, orderRecord.getC_Order_ID())
				.create()
				.stream()
				.forEach(inOut -> message
						.append("-->").append(I_M_InOut.COLUMNNAME_C_BPartner_ID).append(" : ").append(inOut.getC_BPartner_ID()).append(" ; ")
						.append("-->").append(I_M_InOut.COLUMNNAME_C_Invoice_ID).append(" : ").append(inOut.getC_Invoice_ID()).append(" ; ")
						.append("-->").append(I_M_InOut.COLUMNNAME_M_Warehouse_ID).append(" : ").append(inOut.getM_Warehouse_ID()).append(" ; "));

		return message.toString();
	}

	/**
	 * Process a document action on a shipment/receipt and expect it to throw an error.
	 * Optionally validates the error message against an AD_Message record.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>AD_Message_ID</b> — (optional, identifier-ref) expected error message from AD_Message<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, AD_Message_StepDefData
	 */
	@And("^the (shipment|material receipt|return inOut) identified by (.*) is (completed|reactivated|reversed|voided|closed) expecting error$")
	public void shipment_action_expecting_error(@NonNull final String model_UNUSED, @NonNull final String shipmentIdentifier, @NonNull final String action, @NonNull final DataTable dataTable)
	{
		final DataTableRow row = DataTableRows.of(dataTable).getFirstRow();

		final StepDefDataIdentifier errorMessageIdentifier = row.getAsOptionalIdentifier(COLUMNNAME_AD_Message_ID).orElse(null);
		if (errorMessageIdentifier != null)
		{
			final I_AD_Message errorMessage = messageTable.get(errorMessageIdentifier);
			StepDefUtil.assertThrowsWithAdMessage(() -> processInOut(model_UNUSED, shipmentIdentifier, action), AdMessageKey.of(errorMessage.getValue()));
		}
		else
		{
			assertThat(catchThrowable(() -> processInOut(model_UNUSED, shipmentIdentifier, action))).as("error expected").isInstanceOf(Exception.class);
		}
	}

	/**
	 * Poll for the reversal M_InOut of a previously reversed shipment/receipt.
	 * Looks up by Reversal_ID pointing back to the original, validates DocStatus.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID.Identifier</b> — (required) alias to store the reversal record<br>
	 * <b>Reversal_ID.Identifier</b> — (required) alias of the original (reversed) M_InOut<br>
	 * <b>DocStatus</b> — (optional) expected doc status of the reversal<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And after not more than 60s, locate reversal M_InOut
	 *   | M_InOut_ID.Identifier | Reversal_ID.Identifier | DocStatus |
	 *   | shipment_1_reversal   | shipment_1             | RE        |
	 * </pre>
	 */
	@And("^after not more than (.*)s, locate reversal M_InOut$")
	public void find_reversal_M_InOut(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final SoftAssertions softly = new SoftAssertions();

		DataTableRows.of(dataTable).forEach(row ->
		{
			final I_M_InOut reversalInOut = StepDefUtil.tryAndWaitForItem(timeoutSec, 500, () -> load_reversal_InOut(row));

			softly.assertThat(reversalInOut).isNotNull();

			final StepDefDataIdentifier reversalInOutIdentifier = row.getAsIdentifier(COLUMNNAME_M_InOut_ID);
			inoutTable.putOrReplace(reversalInOutIdentifier, reversalInOut);
		});
		softly.assertAll();
	}

	@NonNull
	private Set<InOutLineId> getShipmentLinesForShipmentIdentifiers(@NonNull final List<StepDefDataIdentifier> shipmentIdentifiers)
	{
		final Set<Integer> shipmentIds = shipmentIdentifiers.stream()
				.map(inoutTable::get)
				.map(I_M_InOut::getM_InOut_ID)
				.collect(ImmutableSet.toImmutableSet());

		return queryBL.createQueryBuilder(I_M_InOutLine.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_InOutLine.COLUMNNAME_M_InOut_ID, shipmentIds)
				.create()
				.stream()
				.map(I_M_InOutLine::getM_InOutLine_ID)
				.map(InOutLineId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	@NonNull
	private ItemProvider.ProviderResult<I_M_InOut> load_reversal_InOut(@NonNull final DataTableRow row)
	{
		final I_M_InOut inOutToReverse = row.getAsIdentifier(I_M_InOut.COLUMNNAME_Reversal_ID).lookupNotNullIn(inoutTable);

		final I_M_InOut reversalInOutRecord = queryBL.createQueryBuilder(I_M_InOut.class)
				.addEqualsFilter(I_M_InOut.COLUMNNAME_Reversal_ID, inOutToReverse.getM_InOut_ID())
				.create()
				.firstOnlyOrNull(I_M_InOut.class);

		if (reversalInOutRecord == null)
		{
			return ItemProvider.ProviderResult.resultWasNotFound("No reversal I_M_InOut found for Reversal_ID=" + inOutToReverse.getM_InOut_ID());
		}

		return ItemProvider.ProviderResult.resultWasFound(reversalInOutRecord);
	}

	@And("^Wait until (shipment|shipments|receipt|receipts) (.*) (is|are) posted$")
	public void waitUntilPosted(
			@SuppressWarnings("unused") final String type,
			@NonNull final String commaSeparatedIdentifiers,
			@SuppressWarnings("unused") final String isOrAre) throws InterruptedException
	{
		final ImmutableSet<TableRecordReference> inoutRefs = StepDefDataIdentifier.ofCommaSeparatedString(commaSeparatedIdentifiers)
				.stream()
				.map(inoutTable::getId)
				.map(inoutId -> TableRecordReference.of(I_M_InOut.Table_Name, inoutId))
				.collect(ImmutableSet.toImmutableSet());

		AccountingCucumberHelper.waitUtilPosted(inoutRefs);
	}

	@And("^store shipment PDF endpointPath (.*) in context$")
	public void store_shipment_endpointPath_in_context(@NonNull String endpointPath)
	{
		final String regex = "@[a-zA-Z\\d_-]+@";

		final Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		final Matcher matcher = pattern.matcher(endpointPath);

		while (matcher.find())
		{
			final String shipmentIdentifierGroup = matcher.group();
			final String shipmentIdentifier = shipmentIdentifierGroup.replace("@", "");

			final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);
			assertThat(shipment).isNotNull();

			endpointPath = endpointPath.replace(shipmentIdentifierGroup, String.valueOf(shipment.getM_InOut_ID()));

			restTestContext.setEndpointPath(endpointPath);
		}
	}

	/**
	 * Create a customer return M_InOut by copying from an existing shipment.
	 * Copies lines with Return_Origin_InOutLine_ID and sets the return warehouse/locator.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) source shipment to create return from<br>
	 * <b>CustomerReturn_ID</b> — (required, identifier) alias to store the created customer return<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And generate customer return from shipment
	 *   | M_InOut_ID | CustomerReturn_ID |
	 *   | shipment_1 | customerReturn_1  |
	 * </pre>
	 */
	@And("generate customer return from shipment")
	public void generateCustomerReturnFromShipment(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final I_M_InOut shipment = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(inoutTable);

			final DocTypeId docTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
					.docBaseType(DocBaseType.MaterialReceipt)
					.isSOTrx(true)
					.adClientId(shipment.getAD_Client_ID())
					.adOrgId(shipment.getAD_Org_ID())
					.build());

			final WarehouseId warehouseId = huWarehouseDAO.retrieveFirstQualityReturnWarehouseId();
			final LocatorId locatorId = warehouseBL.getOrCreateDefaultLocatorId(warehouseId);

			final I_M_InOut customerReturn = InterfaceWrapperHelper.copy()
					.setSkipCalculatedColumns(true)
					.setFrom(shipment)
					.copyToNew(I_M_InOut.class);
			customerReturn.setC_DocType_ID(docTypeId.getRepoId());
			customerReturn.setIsSOTrx(true);
			customerReturn.setMovementType(MovementType.CustomerReturns.getCode());
			customerReturn.setReturn_Origin_InOut_ID(shipment.getM_InOut_ID());
			customerReturn.setMovementDate(SystemTime.asTimestamp());
			customerReturn.setDateAcct(SystemTime.asTimestamp());
			customerReturn.setM_Warehouse_ID(warehouseId.getRepoId());
			InterfaceWrapperHelper.save(customerReturn);

			for (final org.compiere.model.I_M_InOutLine shipmentLine : inOutBL.getLines(shipment))
			{
				final I_M_InOutLine returnLine = InterfaceWrapperHelper.copy()
						.setSkipCalculatedColumns(true)
						.setFrom(shipmentLine)
						.copyToNew(I_M_InOutLine.class);
				returnLine.setM_InOut_ID(customerReturn.getM_InOut_ID());
				returnLine.setReturn_Origin_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
				returnLine.setM_Locator_ID(locatorId.getRepoId());
				returnLine.setC_OrderLine_ID(OrderLineId.toRepoId(null));
				InterfaceWrapperHelper.save(returnLine);
			}

			final StepDefDataIdentifier returnIdentifier = row.getAsIdentifier("CustomerReturn_ID");
			inoutTable.putOrReplace(returnIdentifier, customerReturn);
		});
	}

	/**
	 * Generate a vendor return document from a completed material receipt.
	 * <p>
	 * Mirrors the {@code M_InOut_GenerateVendorReturn} UI process: creates a new M_InOut
	 * with {@code MovementType=V-} (VendorReturns), copying all lines from the receipt.
	 * The returned document is in Draft status; use the complete step to finalise it.
	 * <p>
	 * On completion the {@code VendorReturnFromReceiptHUHandler} splits the receipt HUs
	 * and reassigns them to the vendor return lines.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) completed material receipt to return from<br>
	 * <b>VendorReturn_ID</b> — (required, identifier) alias to store the created vendor return<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And generate vendor return from receipt
	 *   | M_InOut_ID      | VendorReturn_ID |
	 *   | receipt_1       | vendorReturn_1  |
	 * </pre>
	 */
	@And("generate vendor return from receipt")
	public void generateVendorReturnFromReceipt(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final I_M_InOut receipt = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(inoutTable);

			final DocTypeId docTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
					.docBaseType(DocBaseType.Shipment)
					.docSubType(DocSubType.NONE)
					.isSOTrx(false)
					.adClientId(receipt.getAD_Client_ID())
					.adOrgId(receipt.getAD_Org_ID())
					.build());

			final WarehouseId warehouseId = WarehouseId.ofRepoId(receipt.getM_Warehouse_ID());
			final LocatorId locatorId = warehouseBL.getOrCreateDefaultLocatorId(warehouseId);

			final I_M_InOut vendorReturn = InterfaceWrapperHelper.copy()
					.setSkipCalculatedColumns(true)
					.setFrom(receipt)
					.copyToNew(I_M_InOut.class);
			vendorReturn.setC_DocType_ID(docTypeId.getRepoId());
			vendorReturn.setIsSOTrx(false);
			vendorReturn.setMovementType(MovementType.VendorReturns.getCode());
			vendorReturn.setReturn_Origin_InOut_ID(receipt.getM_InOut_ID());
			vendorReturn.setMovementDate(SystemTime.asTimestamp());
			vendorReturn.setDateAcct(SystemTime.asTimestamp());
			vendorReturn.setM_Warehouse_ID(warehouseId.getRepoId());
			InterfaceWrapperHelper.save(vendorReturn);

			for (final org.compiere.model.I_M_InOutLine receiptLine : inOutBL.getLines(receipt))
			{
				final I_M_InOutLine returnLine = InterfaceWrapperHelper.copy()
						.setSkipCalculatedColumns(true)
						.setFrom(receiptLine)
						.copyToNew(I_M_InOutLine.class);
				returnLine.setM_InOut_ID(vendorReturn.getM_InOut_ID());
				returnLine.setReturn_Origin_InOutLine_ID(receiptLine.getM_InOutLine_ID());
				returnLine.setM_Locator_ID(locatorId.getRepoId());
				returnLine.setC_OrderLine_ID(OrderLineId.toRepoId(null));
				InterfaceWrapperHelper.save(returnLine);
			}

			final StepDefDataIdentifier returnIdentifier = row.getAsIdentifier("VendorReturn_ID");
			inoutTable.putOrReplace(returnIdentifier, vendorReturn);
		});
	}

	/**
	 * Create a vendor return via the real HU-producer path ({@link ReturnsServiceFacade#createVendorReturnInOutForHUs}).
	 * The producer auto-completes the return (DocStatus=CO) and stamps M_HU_PI_Item_Product_ID on each return line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) the completed vendor receipt the return is located from<br>
	 * <b>M_HU_ID</b> — (required, identifier-ref) the HU(s) to return, by identifier (comma-separated for several) — the same HU the receipt step created<br>
	 * <b>VendorReturn_ID</b> — (required, identifier) alias to store the created vendor-return M_InOut<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_HU_StepDefData (populated)
	 * @cucumber.example <pre>
	 * And generate vendor return from receipt HUs
	 *   | M_InOut_ID    | M_HU_ID  | VendorReturn_ID    |
	 *   | receipt_VR_PI | hu_VR_PI | vendorReturn_VR_PI |
	 * </pre>
	 */
	@And("generate vendor return from receipt HUs")
	public void generateVendorReturnFromReceiptHUs(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final I_M_InOut receipt = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(inoutTable);
			// Return the HU(s) the receipt step already created (by identifier), mirroring the real flow where the
			// user selects specific HUs to return — rather than re-retrieving them from the receipt.
			final List<I_M_HU> hus = row.getAsIdentifierList(I_M_HU.COLUMNNAME_M_HU_ID).stream()
					.map(huIdentifier -> huIdentifier.lookupNotNullIn(huTable))
					.collect(Collectors.toList());
			assertThat(hus)
					.as("At least one M_HU_ID identifier must be given to return via the HU path")
					.isNotEmpty();
			final List<Integer> receiptLineIds = inOutBL.getLines(receipt).stream()
					.map(org.compiere.model.I_M_InOutLine::getM_InOutLine_ID)
					.collect(Collectors.toList());
			assertThat(receiptLineIds).as("Receipt %s must have lines", receipt.getM_InOut_ID()).isNotEmpty();
			returnsServiceFacade.createVendorReturnInOutForHUs(hus, SystemTime.asTimestamp());
			final Integer vendorReturnId = queryBL.createQueryBuilder(de.metas.inout.model.I_M_InOutLine.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(de.metas.inout.model.I_M_InOutLine.COLUMNNAME_Return_Origin_InOutLine_ID, receiptLineIds)
					.orderByDescending(de.metas.inout.model.I_M_InOutLine.COLUMNNAME_M_InOut_ID)
					.create()
					.stream()
					.map(de.metas.inout.model.I_M_InOutLine::getM_InOut_ID)
					.distinct()
					.findFirst()
					.orElseThrow(() -> new AdempiereException("No vendor return found whose lines reference receipt lines: " + receiptLineIds));
			final I_M_InOut vendorReturn = inOutDAO.getById(InOutId.ofRepoId(vendorReturnId));
			assertThat(vendorReturn).as("Vendor return %d must exist", vendorReturnId).isNotNull();
			final StepDefDataIdentifier returnIdentifier = row.getAsIdentifier("VendorReturn_ID");
			inoutTable.putOrReplace(returnIdentifier, vendorReturn);
		});
	}

	/**
	 * Load the first HU assigned to an M_InOut and store it in M_HU_StepDefData.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) shipment/receipt to look up HUs for<br>
	 * <b>M_HU_ID</b> — (required, identifier) alias to store the first assigned HU<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_HU_StepDefData
	 * @cucumber.example <pre>
	 * And load HUs assigned to M_InOut
	 *   | M_InOut_ID | M_HU_ID          |
	 *   | shipment_1 | shipment_1_hu    |
	 * </pre>
	 */
	@And("load HUs assigned to M_InOut")
	public void loadHUsAssignedToInOut(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final StepDefDataIdentifier inoutIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
			final I_M_InOut inout = inoutIdentifier.lookupNotNullIn(inoutTable);
			InterfaceWrapperHelper.refresh(inout);

			final List<I_M_HU> hus = huInOutBL.retrieveHandlingUnits(inout);
			assertThat(hus).as("HUs assigned to " + inoutIdentifier).isNotEmpty();

			final StepDefDataIdentifier huIdentifier = row.getAsIdentifier(I_M_HU.COLUMNNAME_M_HU_ID);
			huTable.putOrReplace(huIdentifier, hus.get(0));
		});
	}

	/**
	 * Reads a {@code POST /api/v2/receipts} response and loads the single created document — either
	 * the {@code createdReceiptIdList} (the {@code receiptList} half of the payload) or the
	 * {@code createdReturnIdList} (the {@code returnList} half), selected by the matched step text.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier) alias to store the found receipt/return<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * Then process single receipt response
	 *   | M_InOut_ID |
	 *   | receipt_1  |
	 *
	 * Then process single return response
	 *   | M_InOut_ID |
	 *   | return_1   |
	 * </pre>
	 */
	@Then("^process single (receipt|return) response$")
	public void process_receipt_or_return_response(@NonNull final String receiptOrReturn, @NonNull final DataTable table) throws JsonProcessingException
	{
		final JsonCreateReceiptsResponse receiptsResponse = mapper.readValue(restTestContext.getApiResponse().getContent(), JsonCreateReceiptsResponse.class);
		assertThat(receiptsResponse).isNotNull();

		final List<JsonMetasfreshId> createdIdList = "receipt".equals(receiptOrReturn)
				? receiptsResponse.getCreatedReceiptIdList()
				: receiptsResponse.getCreatedReturnIdList();
		assertThat(createdIdList.size()).isEqualTo(1);

		final I_M_InOut record = inOutDAO.getById(InOutId.ofRepoId(createdIdList.get(0).getValue()));
		assertThat(record).isNotNull();

		inoutTable.putOrReplace(DataTableRow.singleRow(table).getAsIdentifier(COLUMNNAME_M_InOut_ID), record);
	}

	/**
	 * Assert that no HUs are assigned to a given M_InOut (shipment, receipt, or return).
	 * <p>
	 * Useful after a vendor return is reactivated, to confirm that the HUs have been
	 * unassigned from the return document.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_InOut_ID</b> — (required, identifier-ref) document that should have no HU assignments<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And assert no HUs assigned to M_InOut
	 *   | M_InOut_ID      |
	 *   | vendorReturn_1  |
	 * </pre>
	 */
	@And("assert no HUs assigned to M_InOut")
	public void assertNoHUsAssignedToInOut(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row ->
		{
			final StepDefDataIdentifier inoutIdentifier = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID);
			final I_M_InOut inout = inoutIdentifier.lookupNotNullIn(inoutTable);
			InterfaceWrapperHelper.refresh(inout);

			final boolean hasHUAssignments = huShipmentAssignmentBL.hasHUAssignments(inout);

			assertThat(hasHUAssignments).as("HUs assigned to " + inoutIdentifier + ", M_InOut_ID=" + inout.getM_InOut_ID()).isFalse();
		});
	}

	/**
	 * Asserts the rows of the shipment report's packing section, i.e. of the DB function
	 * {@code de_metas_endcustomer_fresh_reports.Docs_Sales_InOut_Details_HU(M_InOut_ID, AD_Language)}, filtered like the report
	 * ({@code IsPrintWhenPackingMaterial='Y'}). The report prints one row per product, so the given rows of the same product
	 * are summed first; the report rows must then be exactly those, order-independent.
	 * Plain SQL, because there is no model class for the function's result type.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_Product_ID</b> — (required, identifier-ref) expected packing-material product<br>
	 * <b>MovementQty</b> — (required) expected quantity; the quantities of rows with the same product are summed<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, M_Product_StepDefData
	 * @cucumber.example <pre>
	 * And the shipment report packing section of shipment_1 in language de_DE has exactly:
	 *   | M_Product_ID | MovementQty |
	 *   | p_pm         | 9           |
	 * </pre>
	 */
	@And("^the shipment report packing section of (.*) in language (.*) has exactly:$")
	public void shipmentReportPackingSectionHasExactly(
			@NonNull final String shipmentIdentifier,
			@NonNull final String adLanguage,
			@NonNull final DataTable dataTable)
	{
		final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);

		final ImmutableList<String> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT name, movementqty FROM de_metas_endcustomer_fresh_reports.Docs_Sales_InOut_Details_HU(?, ?) WHERE IsPrintWhenPackingMaterial='Y'",
				ImmutableList.of(shipment.getM_InOut_ID(), adLanguage),
				rs -> toReportRowString(rs.getString("name"), rs.getBigDecimal("movementqty")));

		final Map<String, BigDecimal> expectedQtyByProductName = new LinkedHashMap<>();
		DataTableRows.of(dataTable).forEach(row -> expectedQtyByProductName.merge(
				row.getAsIdentifier(I_M_InOutLine.COLUMNNAME_M_Product_ID).lookupNotNullIn(productTable).getName(),
				row.getAsBigDecimal(I_M_InOutLine.COLUMNNAME_MovementQty),
				BigDecimal::add));
		final ImmutableList<String> expectedRows = expectedQtyByProductName.entrySet()
				.stream()
				.map(entry -> toReportRowString(entry.getKey(), entry.getValue()))
				.collect(ImmutableList.toImmutableList());

		assertThat(actualRows).as("packing section of the shipment report of " + shipmentIdentifier).containsExactlyInAnyOrderElementsOf(expectedRows);
	}

	/**
	 * Asserts the lines the shipment report prints (function {@code Docs_Sales_InOut_Details}, text lines excluded): quantity and lot number per line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>QtyEntered</b> — (required) the printed quantity<br>
	 * <b>LotNo</b> — (required, may be empty) the printed lot number<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And the shipment report details of shipment_1 in language de_DE have exactly:
	 *   | QtyEntered | LotNo |
	 *   | 2          | L1    |
	 * </pre>
	 */
	@And("^the shipment report details of (.*) in language (.*) have exactly:$")
	public void shipmentReportDetailsHaveExactly(
			@NonNull final String shipmentIdentifier,
			@NonNull final String adLanguage,
			@NonNull final DataTable dataTable)
	{
		final I_M_InOut shipment = inoutTable.get(shipmentIdentifier);

		final ImmutableList<String> actualRows = DB.retrieveRowsOutOfTrx(
				"SELECT qtyEntered, lotno FROM de_metas_endcustomer_fresh_reports.Docs_Sales_InOut_Details(?, ?) WHERE IsTextLine = 'N'",
				ImmutableList.of(shipment.getM_InOut_ID(), adLanguage),
				rs -> toDetailsRowString(rs.getBigDecimal("qtyEntered"), rs.getString("lotno")));
		final ImmutableList<String> expectedRows = DataTableRows.of(dataTable).stream()
				.map(row -> toDetailsRowString(row.getAsBigDecimal("QtyEntered"), row.getAsOptionalString("LotNo").orElse(null)))
				.collect(ImmutableList.toImmutableList());

		assertThat(actualRows).as("details of the shipment report of " + shipmentIdentifier).containsExactlyInAnyOrderElementsOf(expectedRows);
	}

	private static String toDetailsRowString(@NonNull final BigDecimal qty, @Nullable final String lotNo)
	{
		return qty.stripTrailingZeros().toPlainString() + " | " + (lotNo == null ? "" : lotNo);
	}

	/**
	 * Ships a TU through the HU shipping process (the desktop action "Shipment" on a HU), completing the shipment, without invoicing.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns (none — parameters are in the step text)
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_InOut_StepDefData
	 * @cucumber.example <pre>
	 * And ship HU identified by shipped_tu via the HU shipping process as shipment_1
	 * </pre>
	 */
	@And("^ship HU identified by (.*) via the HU shipping process as (.*)$")
	public void shipHUViaHUShippingProcess(@NonNull final String huIdentifier, @NonNull final String shipmentIdentifier)
	{
		final HUShippingFacade facade = HUShippingFacade.builder()
				.hu(huTable.get(huIdentifier))
				.completeShipments(true)
				.invoiceMode(GenerateInOutFromHU.BillAssociatedInvoiceCandidates.NO)
				.failIfNoShipmentCandidatesFound(true)
				.build();
		final I_M_InOut shipment = facade.generateShippingDocuments().getInOuts().get(0);
		inoutTable.putOrReplace(shipmentIdentifier, shipment);
	}

	private static String toReportRowString(@NonNull final String productName, @NonNull final BigDecimal qty)
	{
		return productName + " x " + qty.stripTrailingZeros().toPlainString();
	}
}
