/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.cucumber.stepdefs.order;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.common.util.Check;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.EmptyUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.copy_with_details.CopyRecordRequest;
import de.metas.copy_with_details.CopyRecordService;
import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.DocumentProcessingInTrx;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefDocAction;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.doctype.C_DocType_StepDefData;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.datasource.AD_InputDataSource_StepDefData;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.cucumber.stepdefs.paymentterm.C_PaymentTerm_StepDef;
import de.metas.cucumber.stepdefs.process.AD_Process_Run_StepDef;
import de.metas.cucumber.stepdefs.pricing.M_PricingSystem_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.promotioncode.C_PromotionCode_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.cucumber.stepdefs.InterfaceWrapperHelperUtils;
import de.metas.currency.CurrencyRepository;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.DocTypeId;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeDAO;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.ExternalSystemId;
import de.metas.externalsystem.ExternalSystemRepository;
import de.metas.externalsystem.ExternalSystemType;
import de.metas.externalsystem.model.I_ExternalSystem;
import de.metas.impex.api.IInputDataSourceDAO;
import de.metas.impex.model.I_AD_InputDataSource;
import de.metas.impexp.InputDataSourceId;
import de.metas.incoterms.IncotermsId;
import de.metas.incoterms.IncotermsRepository;
import de.metas.lang.SOTrx;
import de.metas.logging.LogManager;
import de.metas.money.CurrencyId;
import de.metas.order.IOrderBL;
import de.metas.order.createFrom.LegacyOrderCopyCommand;
import de.metas.order.InvoiceRule;
import de.metas.order.OrderId;
import de.metas.order.model.interceptor.C_Order;
import de.metas.order.process.C_Order_CreateFromProposal;
import de.metas.order.process.C_Order_CreatePOFromSOs;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.payment.paymentterm.PaymentTermId;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.project.ProjectId;
import de.metas.project.service.ProjectRepository;
import de.metas.security.IRoleDAO;
import de.metas.security.Role;
import de.metas.security.RoleId;
import de.metas.shipping.ShipperId;
import de.metas.user.UserId;
import de.metas.util.Optionals;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.WarehouseId;
import org.assertj.core.api.SoftAssertions;
import org.adempiere.ad.trx.api.ITrx;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_PaymentTerm;
import org.compiere.model.I_C_Project;
import org.compiere.model.I_M_PricingSystem;
import org.compiere.util.DB;
import org.compiere.model.ModelValidationEngine;
import org.compiere.model.PO;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trx;
import org.slf4j.Logger;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_C_BPartner.COLUMNNAME_C_Incoterms_Customer_ID;
import static org.compiere.model.I_C_BPartner.COLUMNNAME_IncotermLocation;
import static org.compiere.model.I_C_DocType.COLUMNNAME_DocBaseType;
import static org.compiere.model.I_C_Order.COLUMNNAME_AD_InputDataSource_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_AD_Org_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_AD_User_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_SalesRep_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_BPartnerName;
import static org.compiere.model.I_C_Order.COLUMNNAME_Bill_BPartner_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_Bill_Location_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_Bill_User_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_C_BPartner_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_C_BPartner_Location_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_C_Order_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_C_Project_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_DateOrdered;
import static org.compiere.model.I_C_Order.COLUMNNAME_DeliveryRule;
import static org.compiere.model.I_C_Order.COLUMNNAME_DeliveryViaRule;
import static org.compiere.model.I_C_Order.COLUMNNAME_DocStatus;
import static org.compiere.model.I_C_Order.COLUMNNAME_DocSubType;
import static org.compiere.model.I_C_Order.COLUMNNAME_DocumentNo;
import static org.compiere.model.I_C_Order.COLUMNNAME_DropShip_BPartner_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_DropShip_Location_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_DropShip_User_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_EMail;
import static org.compiere.model.I_C_Order.COLUMNNAME_ExternalId;
import static org.compiere.model.I_C_Order.COLUMNNAME_HandOver_Location_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_HandOver_Partner_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_HandOver_User_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_InvoiceRule;
import static org.compiere.model.I_C_Order.COLUMNNAME_IsAutoInvoice;
import static org.compiere.model.I_C_Order.COLUMNNAME_IsDropShip;
import static org.compiere.model.I_C_Order.COLUMNNAME_IsUseHandOver_Location;
import static org.compiere.model.I_C_Order.COLUMNNAME_Link_Order_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_M_PricingSystem_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_M_Shipper_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_M_Warehouse_ID;
import static org.compiere.model.I_C_Order.COLUMNNAME_POReference;
import static org.compiere.model.I_C_Order.COLUMNNAME_PaymentRule;
import static org.compiere.model.I_C_Order.COLUMNNAME_PreparationDate;
import static org.compiere.model.I_C_Order.COLUMNNAME_Description;
import static org.compiere.model.I_C_Order.COLUMNNAME_Processing;

@RequiredArgsConstructor
public class C_Order_StepDef
{
	private static final Pattern PLACEHOLDER = Pattern.compile("@[^@\\s]+@");
	private static final String COLUMNNAME_Exclude_C_Order_ID = "Exclude_" + COLUMNNAME_C_Order_ID;

	@NonNull private final Logger logger = LogManager.getLogger(C_Order_StepDef.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	@NonNull private final IOrderBL orderBL = Services.get(IOrderBL.class);
	@NonNull private final C_Order orderCallouts = SpringContextHolder.instance.getBean(C_Order.class);
	@NonNull private final CurrencyRepository currencyRepository = SpringContextHolder.instance.getBean(CurrencyRepository.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	@NonNull private final CopyRecordService copyRecordService = SpringContextHolder.instance.getBean(CopyRecordService.class);
	@NonNull private final IInputDataSourceDAO inputDataSourceDAO = Services.get(IInputDataSourceDAO.class);
	@NonNull private final ExternalSystemRepository externalSystemRepository = SpringContextHolder.instance.getBean(ExternalSystemRepository.class);
	@NonNull private final IncotermsRepository incotermsRepository = SpringContextHolder.instance.getBean(IncotermsRepository.class);
	@NonNull private final ProjectRepository projectsRepo = SpringContextHolder.instance.getBean(ProjectRepository.class);

	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_Order_MFGWarehouse_Report_StepDefData checkupReportTable;
	@NonNull private final C_OrderLine_StepDef orderLineStepDef;
	@NonNull private final AD_Process_Run_StepDef processRunStepDef;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final AD_User_StepDefData userTable;
	@NonNull private final M_PricingSystem_StepDefData pricingSystemDataTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final AD_Org_StepDefData orgTable;
	@NonNull private final AD_InputDataSource_StepDefData dataSourceTable;
	@NonNull private final TestContext restTestContext;
	@NonNull private final C_PaymentTerm_StepDef paymentTermStepDef;
	@NonNull private final M_Shipper_StepDefData shipperTable;
	@NonNull private final C_Project_StepDefData projectTable;
	@NonNull private final C_PromotionCode_StepDefData promotionCodeTable;
	@NonNull private final C_DocType_StepDefData docTypeTable;
	@NonNull private final M_Tour_StepDefData tourTable;

	@Given("simple completed order with one line")
	public void createAndCompleteSimpleOrders(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(this::createAndCompleteSimpleOrder);
	}

	private void createAndCompleteSimpleOrder(final DataTableRow row)
	{
		row.setValueIfMissing(I_C_Order.COLUMNNAME_C_Order_ID, () -> StepDefDataIdentifier.nextUnnamed("C_Order_ID").getAsString());
		row.setValueIfMissing(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID, () -> StepDefDataIdentifier.nextUnnamed("C_OrderLine_ID").getAsString());

		row.setAdditionalRowIdentifierColumnName(I_C_Order.COLUMNNAME_C_Order_ID);
		final I_C_Order order = createOrder(row);

		row.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID);
		orderLineStepDef.createOrderLine(row);

		completeOrder(order);
	}

	/**
	 * Creates {@code C_Order} records.
	 * <p>
	 * Supported optional columns include:
	 * <ul>
	 *   <li>{@code C_PromotionCode_ID} (optional) — identifier referencing a {@code C_PromotionCode} record</li>
	 *   <li>{@code C_PromotionCode2_ID} (optional) — identifier referencing a second {@code C_PromotionCode} record</li>
	 *   <li>{@code IsFixedDatePromised} (optional) — when {@code true}, holds each order line until its own
	 *       delivery date (per-line {@code M_Packageable_V.DeliveryDate}) is reached before it may be shipped</li>
	 *   <li>{@code IsFixedPreparationDate} (optional) — when {@code true}, holds each order line until its own
	 *       preparation date (per-line {@code M_Packageable_V.PreparationDate}) is reached before it may be picked</li>
	 *   <li>{@code HandOver_Partner_ID} (optional) — identifier referencing the hand-over {@code C_BPartner}</li>
	 *   <li>{@code HandOver_Location_ID} (optional) — identifier referencing the delivery/hand-over {@code C_BPartner_Location} (also sets {@code IsUseHandOver_Location})</li>
	 *   <li>{@code PriorityRule} (optional) — priority rule code (1=Urgent, 3=High, 5=Medium, 7=Low, 9=Minor);
	 *       defaults to the AD column default (5, Medium) when omitted</li>
	 *   <li>{@code IsReprintOrderCheckup} (optional) — whether a reactivate+complete cycle reprints the
	 *       Bestellkontrolle ({@code de.metas.fresh.ordercheckup}); defaults to the AD column default ({@code Y}) when omitted</li>
	 * </ul>
	 */
	@Given("metasfresh contains C_Orders:")
	public void metasfresh_contains_c_orders(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Order_ID)
				.forEach(this::createOrder);
	}

	public I_C_Order createOrder(final DataTableRow tableRow)
	{
		final String poReference = tableRow.getAsOptionalName(I_C_Order.COLUMNNAME_POReference).orElse(null);
		final StepDefDataIdentifier pricingSystemIdentifier = tableRow.getAsOptionalIdentifier(COLUMNNAME_M_PricingSystem_ID).orElse(null);
		final SOTrx soTrx = tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsSOTrx).map(SOTrx::ofBoolean).orElse(null);
		final DocBaseType docBaseType = Optionals.firstPresentOfSuppliers(
				() -> tableRow.getAsOptionalEnum(COLUMNNAME_DocBaseType, DocBaseType.class),
				() -> soTrx != null && soTrx.isPurchase() ? Optional.of(DocBaseType.PurchaseOrder) : Optional.empty() // if we don't do this, MOrder.beforeSave will automatically set IsSOTrx=true because C_DocTypeTarget_ID is not set
		).orElse(null);

		final boolean isSOTrx;
		if (soTrx != null)
		{
			isSOTrx = soTrx.toBoolean();
		}
		else if (docBaseType != null)
		{
			isSOTrx = docBaseType.isSalesOrder();
		}
		else
		{
			throw new AdempiereException("Either IsSOTrx or DocBaseType needs to be set");
		}

		final StepDefDataIdentifier bpartnerIdentifier = tableRow.getAsIdentifier(COLUMNNAME_C_BPartner_ID);
		final BPartnerId bpartnerId = bpartnerTable.getIdOptional(bpartnerIdentifier)
				.orElseGet(() -> bpartnerIdentifier.getAsId(BPartnerId.class));

		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(bpartnerId.getRepoId());
		order.setIsSOTrx(isSOTrx);
		order.setDateOrdered(tableRow.getAsLocalDateTimestamp(I_C_Order.COLUMNNAME_DateOrdered));

		// dropship
		order.setIsDropShip(tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsDropShip).orElse(false));

		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsReprintOrderCheckup).ifPresent(order::setIsReprintOrderCheckup);
		tableRow.getAsOptionalIdentifier(COLUMNNAME_DropShip_BPartner_ID)
				.map(bpartnerTable::getId)
				.ifPresent(id -> order.setDropShip_BPartner_ID(id.getRepoId()));
		tableRow.getAsOptionalIdentifier(COLUMNNAME_DropShip_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(id -> order.setDropShip_Location_ID(id.getRepoId()));

		// handover partner: the hand-over party the user picks together with the location
		tableRow.getAsOptionalIdentifier(COLUMNNAME_HandOver_Partner_ID)
				.map(bpartnerTable::getId)
				.ifPresent(id -> order.setHandOver_Partner_ID(id.getRepoId()));

		// handover (delivery) location — distinct from the bill/ship location
		tableRow.getAsOptionalIdentifier(COLUMNNAME_HandOver_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(id -> {
					order.setHandOver_Location_ID(id.getRepoId());
					order.setIsUseHandOver_Location(true);
				});

		final OrgId orgId = tableRow.getAsOptionalIdentifier(COLUMNNAME_AD_Org_ID)
				.map(orgTable::getId)
				.orElse(StepDefConstants.ORG_ID);
		order.setAD_Org_ID(orgId.getRepoId());

		paymentTermStepDef.extractPaymentTermId(tableRow).ifPresent(paymentTermId -> order.setC_PaymentTerm_ID(paymentTermId.getRepoId()));

		tableRow.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_BPartner_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(bpLocationId -> order.setC_BPartner_Location_ID(bpLocationId.getRepoId()));


		tableRow.getAsOptionalIdentifier(COLUMNNAME_AD_User_ID)
				.map(userTable::get)
				.ifPresent(user -> order.setAD_User_ID(user.getAD_User_ID()));

		final String billBPartnerIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + COLUMNNAME_Bill_BPartner_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(billBPartnerIdentifier))
		{
			final I_C_BPartner billBPartner = bpartnerTable.get(billBPartnerIdentifier);
			order.setC_BPartner_ID(billBPartner.getC_BPartner_ID());
		}

		final String bpBillLocationIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + COLUMNNAME_Bill_Location_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(bpBillLocationIdentifier))
		{
			final I_C_BPartner_Location billBPartnerLocation = bpartnerLocationTable.get(bpBillLocationIdentifier);
			order.setBill_BPartner_ID(billBPartnerLocation.getC_BPartner_ID());
			order.setBill_Location_ID(billBPartnerLocation.getC_BPartner_Location_ID());
		}

		final String deliveryRule = tableRow.getAsOptionalString(I_C_Order.COLUMNNAME_DeliveryRule).orElse(null);
		if (Check.isNotBlank(deliveryRule))
		{
			// note that IF the C_BPartner has a deliveryRule set (not-mandatory there), it will overwrite this value
			order.setDeliveryRule(deliveryRule);
		}

		final String deliveryViaRule = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Order.COLUMNNAME_DeliveryViaRule);
		if (Check.isNotBlank(deliveryViaRule))
		{
			order.setDeliveryViaRule(deliveryViaRule);
		}

		tableRow.getAsOptionalEnum(I_C_Order.COLUMNNAME_InvoiceRule, InvoiceRule.class)
				.ifPresent(invoiceRule -> order.setInvoiceRule(invoiceRule.getCode()));

		final String paymentTermValue = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Order.COLUMNNAME_C_PaymentTerm_ID + ".Value");
		if (de.metas.util.Check.isNotBlank(paymentTermValue))
		{
			final I_C_PaymentTerm paymentTerm = queryBL.createQueryBuilder(I_C_PaymentTerm.class)
					.addEqualsFilter(I_C_PaymentTerm.COLUMNNAME_Value, paymentTermValue)
					.create()
					.firstOnlyNotNull(I_C_PaymentTerm.class);

			order.setC_PaymentTerm_ID(paymentTerm.getC_PaymentTerm_ID());
		}

		final String email = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_Order.COLUMNNAME_EMail);
		if (Check.isNotBlank(email))
		{
			order.setEMail(email);
		}

		final Instant preparationDate = tableRow.getAsOptionalInstant(I_C_Order.COLUMNNAME_PreparationDate).orElse(null);
		final Instant datePromised = tableRow.getAsOptionalInstant(I_C_Order.COLUMNNAME_DatePromised).orElse(null);

		if (preparationDate != null)
		{
			order.setPreparationDate(Timestamp.from(preparationDate));
		}

		final Instant datePromisedToBeSet = CoalesceUtil.coalesce(datePromised, preparationDate);
		if (datePromisedToBeSet != null)
		{
			order.setDatePromised(Timestamp.from(datePromisedToBeSet));
		}

		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsFixedDatePromised)
				.ifPresent(order::setIsFixedDatePromised);

		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsFixedPreparationDate)
				.ifPresent(order::setIsFixedPreparationDate);

		if (EmptyUtil.isNotBlank(poReference))
		{
			order.setPOReference(poReference);
		}

		if (pricingSystemIdentifier != null)
		{
			final I_M_PricingSystem pricingSystem = pricingSystemDataTable.get(pricingSystemIdentifier);
			assertThat(pricingSystem).isNotNull();
			order.setM_PricingSystem_ID(pricingSystem.getM_PricingSystem_ID());

		}

		if (docBaseType != null)
		{
			final DocSubType docSubType = tableRow.getAsOptionalEnum(COLUMNNAME_DocSubType, DocSubType.class)
					.orElseGet(() -> docBaseType.isSalesOrder() ? DocSubType.StandardOrder : DocSubType.ANY);

			final DocTypeId docTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
					.docBaseType(docBaseType)
					.docSubType(docSubType)
					.clientAndOrgId(StepDefConstants.CLIENT_ID, orgId)
					.build());

			order.setC_DocType_ID(docTypeId.getRepoId());
			order.setC_DocTypeTarget_ID(docTypeId.getRepoId());
		}

		final String paymentRule = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + COLUMNNAME_PaymentRule);
		if (Check.isNotBlank(paymentRule))
		{
			order.setPaymentRule(paymentRule);
		}

		tableRow.getAsOptionalIdentifier(COLUMNNAME_M_Warehouse_ID)
				.map(warehouseIdentifier -> warehouseTable.getIdOptional(warehouseIdentifier).orElseGet(() -> warehouseIdentifier.getAsId(WarehouseId.class)))
				.ifPresent(warehouseId -> order.setM_Warehouse_ID(warehouseId.getRepoId()));

		final String billUserIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + COLUMNNAME_Bill_User_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(billUserIdentifier))
		{
			final I_AD_User billUser = userTable.get(billUserIdentifier);
			order.setBill_User_ID(billUser.getAD_User_ID());
		}

		final String dropShipLocationIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + COLUMNNAME_DropShip_Location_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(dropShipLocationIdentifier))
		{
			final I_C_BPartner_Location dropShipLocation = bpartnerLocationTable.get(dropShipLocationIdentifier);
			order.setDropShip_Location_ID(dropShipLocation.getC_BPartner_Location_ID());
			order.setDropShip_BPartner_ID(dropShipLocation.getC_BPartner_ID());
		}

		tableRow.getAsOptionalString(COLUMNNAME_DocumentNo)
				.map(documentNo -> PLACEHOLDER.matcher(documentNo).find() ? restTestContext.resolveVariables(documentNo) : documentNo)
				.ifPresent(order::setDocumentNo);

		tableRow.getAsOptionalString(COLUMNNAME_ExternalId)
				.ifPresent(order::setExternalId);

		tableRow.getAsOptionalIdentifier(COLUMNNAME_AD_InputDataSource_ID)
				.map(dataSourceIdentifier -> dataSourceTable.getIdOptional(dataSourceIdentifier)
						.orElseGet(() -> dataSourceIdentifier.getAsId(InputDataSourceId.class)))
				.ifPresent(inputDataSourceId -> order.setAD_InputDataSource_ID(inputDataSourceId.getRepoId()));

		tableRow.getAsOptionalString(I_ExternalSystem.Table_Name + "." + I_ExternalSystem.COLUMNNAME_Value)
				.ifPresent(externalSystemValue -> {
					final ExternalSystemId externalSystemId = externalSystemRepository.getIdByType(ExternalSystemType.ofValue(externalSystemValue));
					order.setExternalSystem_ID(externalSystemId.getRepoId());
				});

		tableRow.getAsOptionalIdentifier(COLUMNNAME_M_Shipper_ID)
				.map(shipperTable::get)
				.map(shipperTable::extractIdFromRecord)
				.map(ShipperId::getRepoId)
				.ifPresent(order::setM_Shipper_ID);

		tableRow.getAsOptionalString(I_C_Order.COLUMNNAME_PriorityRule)
				.ifPresent(order::setPriorityRule);
		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_Project_ID)
				.map(projectTable::get)
				.map(projectTable::extractIdFromRecord)
				.map(ProjectId::getRepoId)
				.ifPresent(order::setC_Project_ID);

		tableRow.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_PromotionCode_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> order.setC_PromotionCode_ID(promoCode.getC_PromotionCode_ID()));
		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsPreAdviceRequired)
				.ifPresent(order::setIsPreAdviceRequired);

		tableRow.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_PromotionCode2_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> order.setC_PromotionCode2_ID(promoCode.getC_PromotionCode_ID()));

		saveRecord(order);

		//
		// Set the values again to make sure they are permanent and not overriden by some beforeSave BLs
		{
			tableRow.getAsOptionalString(I_C_Order.COLUMNNAME_DeliveryRule).map(StringUtils::trimBlankToNull).ifPresent(order::setDeliveryRule);

			saveRecord(order);
		}

		tableRow.getAsOptionalIdentifier()
				.ifPresent(identifier -> orderTable.putOrReplace(identifier, order));

		restTestContext.setIntVariableFromRow(tableRow, order::getC_Order_ID);
		tableRow.getAsOptionalIdentifier("REST.Context.DocumentNo")
				.ifPresent(id -> restTestContext.setVariable(id.getAsString(), order.getDocumentNo()));

		return order;
	}

	/**
	 * Arms a one-time DB deadlock for the next completion of the given order: that completion fails after its
	 * {@code AFTER_COMPLETE} interceptors ran, and the document engine rolls it back and retries it.
	 */
	@And("^the next completion of the order identified by (\\S+) runs into a DB deadlock once$")
	public void order_next_completion_runs_into_deadlock(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		C_Order_SimulatedDeadlockOnCompletion.arm(OrderId.ofRepoId(order.getC_Order_ID()), null);
	}

	/**
	 * Like {@link #order_next_completion_runs_into_deadlock(String)}, but the armed completion's attempts (the deadlocked one and its retry) first set
	 * the given description and save the order in {@code AFTER_COMPLETE}, like an interceptor that saves the order. In the deadlocked attempt, that
	 * save also writes the values its {@code prepareIt()} / {@code approveIt()} set (e.g. {@code C_DocType_ID}, {@code IsApproved}), and is rolled back with it.
	 */
	@And("^the next completion of the order identified by (\\S+) saves the order with the description '(.*)' and then runs into a DB deadlock once$")
	public void order_next_completion_saves_description_and_runs_into_deadlock(@NonNull final String orderIdentifier, @NonNull final String description)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		C_Order_SimulatedDeadlockOnCompletion.arm(OrderId.ofRepoId(order.getC_Order_ID()), description);
	}

	/**
	 * Arms a one-time DB deadlock for the next completion of the given order, raised when the completion's transaction is committed: after the
	 * document engine saved the completed order in that transaction. The engine rolls the attempt back, incl. that save, and retries it.
	 */
	@And("^the next completion of the order identified by (\\S+) runs into a DB deadlock once when it is committed$")
	public void order_next_completion_runs_into_deadlock_on_commit(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		C_Order_SimulatedDeadlockOnCompletion.armAtCommit(OrderId.ofRepoId(order.getC_Order_ID()));
	}

	@And("^the completion of the order identified by (.*) did run into the DB deadlock$")
	public void order_completion_did_run_into_deadlock(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		assertThat(C_Order_SimulatedDeadlockOnCompletion.isHit(OrderId.ofRepoId(order.getC_Order_ID())))
				.as("the armed DB deadlock was hit by a completion of order %s", orderIdentifier)
				.isTrue();
	}

	@After
	public void disarmSimulatedDeadlocksAfterScenario()
	{
		C_Order_SimulatedDeadlockOnCompletion.disarmAll();
	}

	/**
	 * Applies the delivery defaults of the order's ship-to location (Lieferweg = {@code M_Shipper_ID},
	 * {@code IsPreAdviceRequired}), falling back to the partner's own, and saves the order.
	 * <p>
	 * In production this happens when a user picks the ship-to location in the sales order window: the WebUI
	 * fires the {@code C_BPartner_Location_ID} callout {@link C_Order#updateDeliveryPartnerDefaults}.
	 * Callouts do not fire when {@code metasfresh contains C_Orders:} saves the order programmatically, so this step
	 * invokes that very callout method on the order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the order identified by salesOrder takes over the delivery defaults of its ship-to location
	 * </pre>
	 */
	@And("the order identified by {word} takes over the delivery defaults of its ship-to location")
	public void applyShipToLocationDeliveryDefaults(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		orderCallouts.updateDeliveryPartnerDefaults(InterfaceWrapperHelper.create(order, de.metas.adempiere.model.I_C_Order.class));
		saveRecord(order);

		orderTable.putOrReplace(orderIdentifier, order);
	}

	@And("^the order identified by (.*) is (reactivated|completed|closed|voided|reversed)$")
	public void order_action(@NonNull final String orderIdentifier, @NonNull final String action)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		switch (StepDefDocAction.valueOf(action))
		{
			case reactivated:
				order.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MOrder.completeIt() won't complete it
				DocumentProcessingInTrx.processEx(order, IDocument.ACTION_ReActivate, IDocument.STATUS_InProgress);
				logger.info("Order {} was reactivated", order);
				break;
			case completed:
				completeOrder(order);
				break;
			case closed:
				order.setDocAction(IDocument.ACTION_Complete);
				DocumentProcessingInTrx.processEx(order, IDocument.ACTION_Close, IDocument.STATUS_Closed);
				break;
			case voided:
				order.setDocAction(IDocument.ACTION_Complete);
				DocumentProcessingInTrx.processEx(order, IDocument.ACTION_Void, IDocument.STATUS_Voided);
				break;
			case reversed:
				order.setDocAction(IDocument.ACTION_Complete);
				DocumentProcessingInTrx.processEx(order, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
				break;
			default:
				throw new AdempiereException("Unhandled C_Order action")
						.appendParametersToMessage()
						.setParameter("action:", action);
		}
	}

	/**
	 * Completes a prepay order ({@code C_DocType.DocSubType}='PR'), which then waits for its payment ({@code C_Order.DocStatus}='WP').
	 *
	 * @cucumber.example
	 * <pre>
	 * And the order identified by o_1 is completed and waits for payment
	 * </pre>
	 */
	@And("^the order identified by (.*) is completed and waits for payment$")
	public void order_completed_waiting_for_payment(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		order.setDocAction(IDocument.ACTION_Complete);
		documentBL.processEx(order, IDocument.ACTION_Complete, IDocument.STATUS_WaitingPayment);
	}

	/**
	 * Puts a completed order into {@code C_Order.DocStatus}='WP' directly.
	 * <p>
	 * In production this state comes from a payment reservation: completing an order of a payment rule that needs one (e.g. PayPal) runs
	 * {@code OrderPaymentReservationService.createPaymentReservationIfNeeded}, whose {@code PayPalPaymentProcessor.canReserveMoney} needs a PayPal
	 * processor that the cucumber stack does not have. The state is the one {@code MOrder.completeIt} produces for it.
	 *
	 * @cucumber.example
	 * <pre>
	 * And the completed order identified by o_paypal is put into waiting for payment as a payment reservation would
	 * </pre>
	 */
	@And("^the completed order identified by (.*) is put into waiting for payment as a payment reservation would$")
	public void order_put_into_waiting_for_payment_like_a_payment_reservation(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		assertThat(order.getDocStatus()).as("DocStatus of %s", orderIdentifier).isEqualTo(IDocument.STATUS_Completed);
		order.setDocStatus(IDocument.STATUS_WaitingPayment);
		saveRecord(order);
	}

	/**
	 * Deactivates the order, as a user does by unticking {@code C_Order.IsActive} in the window.
	 *
	 * @cucumber.example
	 * <pre>
	 * And the order identified by o_1 is deactivated
	 * </pre>
	 */
	@And("^the order identified by (.*) is deactivated$")
	public void order_deactivated(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		order.setIsActive(false);
		saveRecord(order);
	}

	/**
	 * Clears {@code C_Order.IsSOTrx} of the order, as legacy or imported data can have it.
	 *
	 * @cucumber.example
	 * <pre>
	 * And the order identified by o_1 is flagged as no sales order
	 * </pre>
	 */
	@And("^the order identified by (.*) is flagged as no sales order$")
	public void order_flagged_as_no_sales_order(@NonNull final String orderIdentifier)
	{
		// plain SQL: saving a changed IsSOTrx would run the purchase price list lookup of the order interceptors
		final I_C_Order order = orderTable.get(orderIdentifier);
		DB.executeUpdateAndThrowExceptionOnFail("UPDATE C_Order SET IsSOTrx='N' WHERE C_Order_ID=?", new Object[] { order.getC_Order_ID() }, ITrx.TRXNAME_None);
	}

	@And("^the order identified by (.*) cannot be (reactivated|completed|closed|voided|reversed)$")
	public void order_action_not_possible(@NonNull final String orderIdentifier, @NonNull final String action)
	{
		Exception expectedException = null;
		try
		{
			order_action(orderIdentifier, action);
		}
		catch (final Exception e)
		{
			expectedException = e;
		}
		assertThat(expectedException)
				.as("Order action %s is not possible for order %s", action, orderIdentifier)
				.isNotNull();
	}

	/**
	 * Asserts that completing the given order is REFUSED, and that it is refused for the expected reason:
	 * the thrown {@link AdempiereException} must carry the given error code.
	 * <p>
	 * Unlike {@link #order_action_not_possible(String, String)}, which only asserts that <i>some</i> exception
	 * was thrown, this step pins WHY the completion failed — without the error code the assertion would also
	 * pass if the order happened to fail for an unrelated reason.
	 * <p>
	 * Parameters:<br>
	 *   <b>orderIdentifier</b> — identifier of a {@code C_Order} created earlier in the scenario<br>
	 *   <b>errorCode</b> — the expected {@code AD_Message.ErrorCode}
	 *
	 * <pre>{@code
	 * Then the order identified by blockedOrder cannot be completed because of error code M_Product_BBSStatus_ActionBlocked
	 * }</pre>
	 */
	@And("^the order identified by (.*) cannot be completed because of error code (.*)$")
	public void order_cannot_be_completed_because_of_error_code(
			@NonNull final String orderIdentifier,
			@NonNull final String errorCode)
	{
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> order_action(orderIdentifier, StepDefDocAction.completed.name()));
	}

	/**
	 * Same intent as {@link #order_cannot_be_completed_because_of_error_code(String, String)}, for a refusal
	 * whose {@link AdempiereException} has no stable {@code AD_Message.ErrorCode} to assert against — e.g. a
	 * composed, multi-part message such as {@code ProductNotOnPriceListException}'s. Asserts the thrown
	 * exception's message CONTAINS the given text instead.
	 *
	 * <pre>{@code
	 * Then the order identified by order1 cannot be completed because the error message contains bonusWareDiscount
	 * }</pre>
	 */
	@And("^the order identified by (.*) cannot be completed because the error message contains (.*)$")
	public void order_cannot_be_completed_because_message_contains(
			@NonNull final String orderIdentifier,
			@NonNull final String expectedMessagePart)
	{
		StepDefUtil.assertRefusedWithMessageContaining(expectedMessagePart, () -> order_action(orderIdentifier, StepDefDocAction.completed.name()));
	}

	/**
	 * Same intent as {@link #order_cannot_be_completed_because_of_error_code(String, String)}, for reactivation.
	 * <p>
	 * Parameters:<br>
	 *   <b>orderIdentifier</b> — identifier of a {@code C_Order} created earlier in the scenario<br>
	 *   <b>errorCode</b> — the expected {@code AD_Message.ErrorCode}
	 *
	 * <pre>{@code
	 * Then the order identified by order1 cannot be reactivated because of error code ContractCompensationGroup_ReactivateInvoiced
	 * }</pre>
	 */
	@And("^the order identified by (.*) cannot be reactivated because of error code (.*)$")
	public void order_cannot_be_reactivated_because_of_error_code(
			@NonNull final String orderIdentifier,
			@NonNull final String errorCode)
	{
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> order_action(orderIdentifier, StepDefDocAction.reactivated.name()));
	}

	public void completeOrder(final I_C_Order order)
	{
		order.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MOrder.completeIt() won't complete it
		// not via DocumentProcessingInTrx: the simulated-deadlock scenarios need the engine's own deadlock retry
		documentBL.processEx(order, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
		logger.info("Order {} was completed", order);
	}

	/**
	 * Asserts the exact number of active {@code C_OrderLine} rows the given order has — e.g. to prove that NO
	 * extra (e.g. a stray 0.00 discount) line was added beyond the expected ones.
	 *
	 * @cucumber.example
	 * <pre>
	 * Then the order identified by order1 has 2 order lines
	 * </pre>
	 */
	@And("^the order identified by (.*) has (\\d+) order lines$")
	public void order_has_n_order_lines(@NonNull final String orderIdentifier, final int expectedLineCount)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		final long actualLineCount = queryBL.createQueryBuilder(I_C_OrderLine.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.create()
				.count();

		assertThat(actualLineCount).as("Number of C_OrderLine records for order %s", orderIdentifier).isEqualTo(expectedLineCount);
	}

	/**
	 * Asserts how many orders (any doc status) the given business partner has.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_BPartner_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the business partner identified by customer has exactly 1 orders
	 * </pre>
	 */
	@Then("^the business partner identified by (.*) has exactly (\\d+) orders?$")
	public void bpartner_has_n_orders(@NonNull final String bpartnerIdentifier, final int expectedOrderCount)
	{
		final BPartnerId bpartnerId = bpartnerTable.getId(bpartnerIdentifier);

		final long actualOrderCount = orderBL.streamOrderIdsByBPartnerId(bpartnerId).count();

		assertThat(actualOrderCount).as("Number of C_Order records for partner %s", bpartnerIdentifier).isEqualTo(expectedOrderCount);
	}

	/**
	 * Completes the order identified by {@code orderIdentifier} and asserts the completion is rejected with
	 * an {@link AdempiereException} carrying the given error code. Verifies a completion-time interceptor
	 * (e.g. the dummy-GRAI PO-reference validation) blocks the order at completion.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then completing the order identified by order is rejected with error code GRAI_POREFERENCE_TOO_LONG
	 * </pre>
	 */
	@Then("^completing the order identified by (.*) is rejected with error code (.*)$")
	public void completing_order_is_rejected_with_error_code(
			@NonNull final String orderIdentifier,
			@NonNull final String expectedErrorCode)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		AdempiereException caughtException = null;
		try
		{
			completeOrder(order);
		}
		catch (final AdempiereException e)
		{
			caughtException = e;
		}

		assertThat(caughtException)
				.as("An AdempiereException should have been thrown while completing the C_Order %s", orderIdentifier)
				.isNotNull();
		assertThat(caughtException.getErrorCode()).isEqualTo(expectedErrorCode);
	}

	@Given("generate PO from SO is invoked with parameters:")
	public void generate_PO_from_SO_invoked(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			final String bpartnerIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_C_BPartner_ID + "." + TABLECOLUMN_IDENTIFIER);
			final String orderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
			final String purchaseType = DataTableUtil.extractStringForColumnName(tableRow, "PurchaseType");
			final boolean purchaseBomComponents = DataTableUtil.extractBooleanForColumnNameOr(tableRow, "IsPurchaseBOMComponents", false);

			final I_C_Order order = orderTable.get(orderIdentifier);
			final I_C_BPartner bpartner = bpartnerTable.get(bpartnerIdentifier);

			final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(C_Order_CreatePOFromSOs.class);

			final ProcessInfo.ProcessInfoBuilder processInfoBuilder = ProcessInfo.builder();
			processInfoBuilder.setAD_Process_ID(processId.getRepoId());
			processInfoBuilder.addParameter("DatePromised_From", SystemTime.asTimestamp());
			processInfoBuilder.addParameter("DatePromised_To", SystemTime.asTimestamp());
			processInfoBuilder.addParameter("C_BPartner_ID", bpartner.getC_BPartner_ID());
			processInfoBuilder.addParameter("C_Order_ID", order.getC_Order_ID());
			processInfoBuilder.addParameter("TypeOfPurchase", purchaseType);
			processInfoBuilder.addParameter("IsPurchaseBOMComponents", purchaseBomComponents);

			processInfoBuilder
					.buildAndPrepareExecution()
					.executeSync();
		}

	}

	/**
	 * Runs the {@code C_Order_MFGWarehouse_Report_Generate} AD_Process for the order -- the "Bestellkontrolle"
	 * -- as a user would from the order window once the order is completed. Registers the generated "Plant"
	 * ({@code PL}) row under {@code <orderIdentifier>_checkup} and, when one was built, the "Warehouse"
	 * ({@code WH}) row under {@code <orderIdentifier>_checkup_WH}; a {@code WH} row is not guaranteed, so that
	 * registration is optional. Runs under the {@code "WebUI"} role this feature's Background authenticates as
	 * -- the default ctx role matches none of the checkup records.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Order_StepDefData, C_Order_MFGWarehouse_Report_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the order-checkup reports are generated for the order identified by "order"
	 * </pre>
	 */
	@And("the order-checkup reports are generated for the order identified by {string}")
	public void generateOrderCheckupReports(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue("C_Order_MFGWarehouse_Report_Generate");

		// run with the order's client ctx + WebUI role; the default cucumber ctx (System client/role) would match no records
		final ClientId orderClientId = ClientId.ofRepoId(order.getAD_Client_ID());
		final UserId loggedUserId = Env.getLoggedUserId();
		final RoleId roleId = roleDAO.getUserRoles(loggedUserId)
				.stream()
				.filter(r -> "WebUI".equals(r.getName()))
				.map(Role::getId)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("WebUI role not found for user " + loggedUserId));

		ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setClientId(orderClientId)
				.setRoleId(roleId)
				.setCreateTemporaryCtx()
				.setRecord(I_C_Order.Table_Name, order.getC_Order_ID())
				.buildAndPrepareExecution()
				.switchContextWhenRunning()
				.executeSync()
				.getResult()
				.propagateErrorIfAny();

		// DocumentType='PL' (X_C_Order_MFGWarehouse_Report.DOCUMENTTYPE_Plant): one row per order, built
		// outside the per-line loop -- see OrderCheckupBL.generateReportsIfEligible. firstIdOnly() also pins
		// that invariant: it throws if more than one ACTIVE 'PL' row exists for this order. The active-only
		// filter is required, not cosmetic: voidReports() deactivates the previous row rather than deleting
		// it, so a regenerate (this step called twice for the same order) would otherwise leave two rows and
		// firstIdOnly() would throw "more than one" even though only one is current.
		final int checkupReportId = queryBL.createQueryBuilder(C_Order_MFGWarehouse_Report_StepDefData.TABLE_NAME)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Order.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.addEqualsFilter("DocumentType", "PL")
				.create()
				.firstIdOnly();
		if (checkupReportId <= 0)
		{
			throw new AdempiereException("No 'Plant' C_Order_MFGWarehouse_Report row was generated for order "
					+ orderIdentifier + " (C_Order_ID=" + order.getC_Order_ID() + "). "
					+ "Check that the order's M_Warehouse has a PP_Plant_ID and that its lines are not all packaging material.");
		}
		checkupReportTable.put(StepDefDataIdentifier.ofString(orderIdentifier + "_checkup"), checkupReportId);

		// DocumentType='WH' (X_C_Order_MFGWarehouse_Report.DOCUMENTTYPE_Warehouse): one row per (order,
		// responsible-user) grouping, built only for lines whose product has a manufacturing PP_Product_Planning
		// with a routing -- see OrderCheckupBL.generateReportsIfEligible. UNLIKE 'PL', "at most one active row"
		// is NOT a production invariant here: the builder keys 'WH' rows by Util.mkKey(order, "WH",
		// responsibleUserId), so an order whose routed lines run through workflows with DIFFERENT users-in-charge
		// legitimately produces several. firstIdOnly() below throws DBException("QueryMoreThanOneRecordsFound")
		// in that shape -- this step registers the 'WH' row only for an order whose routed lines share ONE
		// user-in-charge (or have none); a multi-user order needs an explicit selector column, not added here.
		// A missing row (no routed line at all) is not an error -- it is simply not registered.
		final int checkupReportIdWH = queryBL.createQueryBuilder(C_Order_MFGWarehouse_Report_StepDefData.TABLE_NAME)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Order.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.addEqualsFilter("DocumentType", "WH")
				.create()
				.firstIdOnly();
		if (checkupReportIdWH > 0)
		{
			checkupReportTable.put(StepDefDataIdentifier.ofString(orderIdentifier + "_checkup_WH"), checkupReportIdWH);
		}
	}

	/**
	 * Finds the order linked to the given order via {@code Link_Order_ID} (e.g. a purchase order created from a sales order) and validates it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>Identifier</b> — (optional) alias to store the found order under, in C_Order_StepDefData<br>
	 * <b>Link_Order_ID</b> — (required, identifier-ref) the order the searched order is linked to<br>
	 * <b>C_BPartner_ID</b> — (optional, identifier-ref) the searched order's business partner, to tell apart several linked orders<br>
	 * <b>IsSOTrx</b> — (required) expected sales/purchase flag<br>
	 * <b>DocBaseType</b> — (required) expected doc base type<br>
	 * <b>DocSubType</b> — (optional) expected doc sub type; when missing, the doc type must have none<br>
	 * <b>DocStatus</b> — (optional) expected doc status<br>
	 * <b>IsDropShip</b> — (optional, default false) expected dropship flag<br>
	 * <b>DropShip_BPartner_ID</b> — (optional, identifier-ref) expected dropship partner<br>
	 * <b>Exclude_C_Order_ID</b> — (optional, comma-separated identifier-refs) already registered orders that are not candidates, to tell apart
	 * several linked orders with the same partner and DocStatus (e.g. the PO created when an SO is completed again after reactivation,
	 * while the PO of its first completion stays completed)<br>
	 * @cucumber.depends StepDefData: C_Order_StepDefData, C_BPartner_StepDefData
	 * @cucumber.example <pre>
	 * Then the order is created:
	 *   | Identifier | Link_Order_ID | C_BPartner_ID | IsSOTrx | DocBaseType | DocStatus | IsDropShip |
	 *   | po_1       | so            | vendor_1      | false   | POO         | CO        | true       |
	 * And the order is created:
	 *   | Identifier | Link_Order_ID | IsSOTrx | DocBaseType | DocStatus | IsDropShip | Exclude_C_Order_ID |
	 *   | po_2       | so            | false   | POO         | CO        | true       | po_1               |
	 * </pre>
	 */
	@Then("the order is created:")
	public void thePurchaseOrderIsCreated(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::validateLinkedOrderIsCreated);
	}

	private void validateLinkedOrderIsCreated(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier linkedOrderIdentifier = row.getAsIdentifier(COLUMNNAME_Link_Order_ID);
		final OrderId linkedOrderId = linkedOrderIdentifier.lookupNotNullIdIn(orderTable);

		// Optional disambiguation by vendor, for multi-vendor SOs whose POs share the same Link_Order_ID
		final BPartnerId bpartnerId = row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.map(bpartnerTable::getId)
				.orElse(null);

		// Optional disambiguation by DocStatus: needed when the SO is re-completed (e.g. after reactivation)
		// and several POs share the same Link_Order_ID with different DocStatus values (e.g. VO for the old PO, CO for the new one)
		final String docStatusFilter = row.getAsOptionalString(COLUMNNAME_DocStatus).orElse(null);

		// Optional disambiguation by already registered orders: needed when several linked orders share partner and DocStatus
		// (e.g. the SO is completed, reactivated and completed again, and the PO of the first completion stays completed)
		final ImmutableSet<OrderId> excludedOrderIds = row.getAsIdentifierList(COLUMNNAME_Exclude_C_Order_ID)
				.stream()
				.map(identifier -> identifier.lookupNotNullIdIn(orderTable))
				.collect(ImmutableSet.toImmutableSet());

		final List<I_C_Order> purchaseOrders = orderBL.getByLinkOrderId(linkedOrderId)
				.stream()
				.filter(order -> bpartnerId == null || BPartnerId.equals(BPartnerId.ofRepoIdOrNull(order.getC_BPartner_ID()), bpartnerId))
				.filter(order -> docStatusFilter == null || docStatusFilter.equals(order.getDocStatus()))
				.filter(order -> !excludedOrderIds.contains(OrderId.ofRepoId(order.getC_Order_ID())))
				.collect(ImmutableList.toImmutableList());
		assertThat(purchaseOrders).as("purchaseOrder for Link_Order_ID=%s; Identifier=%s", linkedOrderId, linkedOrderIdentifier).hasSize(1);
		final I_C_Order purchaseOrder = purchaseOrders.get(0);
		assertThat(purchaseOrder.isSOTrx()).isEqualTo(row.getAsBoolean(I_C_Order.COLUMNNAME_IsSOTrx));

		final I_C_DocType docType = docTypeDAO.getById(DocTypeId.ofRepoId(purchaseOrder.getC_DocTypeTarget_ID()));
		assertThat(docType.getDocBaseType()).isEqualTo(row.getAsString(COLUMNNAME_DocBaseType));
		assertThat(docType.getDocSubType()).isEqualTo(row.getAsOptionalString(COLUMNNAME_DocSubType).map(DataTableUtil::nullToken2Null).orElse(null));

		row.getAsOptionalString(COLUMNNAME_DocStatus)
				.ifPresent(docStatus -> assertThat(purchaseOrder.getDocStatus()).isEqualTo(docStatus));

		assertThat(purchaseOrder.isDropShip()).isEqualTo(row.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsDropShip).orElse(false));

		row.getAsOptionalIdentifier(COLUMNNAME_DropShip_BPartner_ID)
				.map(bpartnerTable::getId)
				.ifPresent(dropShipId -> assertThat(BPartnerId.ofRepoIdOrNull(purchaseOrder.getDropShip_BPartner_ID()))
						.as("DropShip_BPartner_ID")
						.isEqualTo(dropShipId));

		row.getAsOptionalIdentifier().ifPresent(identifier -> orderTable.putOrReplace(identifier, purchaseOrder));
	}

	/**
	 * Asserts that no purchase order is linked (via {@code Link_Order_ID}) to the given sales order.
	 * <pre>
	 * Then no purchase order is linked to the order identified by so_1
	 * </pre>
	 */
	@Then("no purchase order is linked to the order identified by {string}")
	public void noPurchaseOrderIsLinkedToOrder(@NonNull final String salesOrderIdentifier)
	{
		final OrderId salesOrderId = StepDefDataIdentifier.ofString(salesOrderIdentifier).lookupNotNullIdIn(orderTable);
		final List<I_C_Order> linkedOrders = orderBL.getByLinkOrderId(salesOrderId);
		assertThat(linkedOrders)
				.as("orders linked via Link_Order_ID to the sales order %s", salesOrderIdentifier)
				.isEmpty();
	}

	@Then("the sales order identified by {string} is closed")
	public void salesOrderIsClosed(
			@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final I_C_Order salesOrder = orderBL.getById(OrderId.ofRepoId(order.getC_Order_ID()));

		assertThat(salesOrder.getDocStatus()).isEqualTo(IDocument.STATUS_Closed);
	}

	@Then("the sales order identified by {string} is reversed")
	public void salesOrderIsReversed(
			@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final I_C_Order salesOrder = orderBL.getById(OrderId.ofRepoId(order.getC_Order_ID()));

		assertThat(salesOrder.getDocStatus()).isEqualTo(IDocument.STATUS_Reversed);
	}

	@Then("the sales order identified by {string} is not closed")
	public void salesOrderIsNotClosed(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final I_C_Order salesOrder = orderBL.getById(OrderId.ofRepoId(order.getC_Order_ID()));

		assertThat(salesOrder.getDocStatus()).isNotEqualTo(IDocument.STATUS_Closed);
	}

	@Then("a PurchaseOrder with externalId {string} is created after not more than {int} seconds and has values")
	public void verifyOrder(final String externalId, final int timeoutSec,
							@NonNull final DataTable dataTable) throws InterruptedException
	{
		final DataTableRow row = DataTableRow.singleRow(dataTable);

		final Supplier<Boolean> purchaseOrderQueryExecutor = () -> {

			final I_C_Order purchaseOrderRecord = queryBL.createQueryBuilder(I_C_Order.class)
					.addEqualsFilter(I_C_Order.COLUMNNAME_ExternalId, externalId)
					.create()
					.firstOnly(I_C_Order.class);

			return purchaseOrderRecord != null;
		};

		StepDefUtil.tryAndWait(timeoutSec, 500, purchaseOrderQueryExecutor);

		final I_C_Order purchaseOrderRecord = queryBL.createQueryBuilder(I_C_Order.class)
				.addEqualsFilter(I_C_Order.COLUMNNAME_ExternalId, externalId)
				.create()
				.firstOnlyNotNull(I_C_Order.class);

		row.getAsOptionalString(I_C_Order.COLUMNNAME_ExternalPurchaseOrderURL)
				.ifPresent(externalPurchaseOrderUrl -> assertThat(purchaseOrderRecord.getExternalPurchaseOrderURL()).isEqualTo(externalPurchaseOrderUrl));

		row.getAsOptionalString(I_C_Order.COLUMNNAME_POReference)
				.ifPresent(poReference -> assertThat(purchaseOrderRecord.getPOReference()).isEqualTo(poReference));

		row.getAsOptionalIdentifier(COLUMNNAME_C_Order_ID)
				.ifPresent(orderIdentifier -> orderTable.putOrReplace(orderIdentifier, purchaseOrderRecord));
	}

	/**
	 * Validates {@code C_Order} records by identifier. Every column is an optional assertion - a column is only
	 * checked when present in the DataTable. The date columns ({@code DateOrdered}, {@code DatePromised}) are compared
	 * as {@code LocalDate} using the order org's time zone ({@code orgDAO.getTimeZone}).
	 * <p>
	 * Supported optional columns include:
	 * <ul>
	 *   <li>{@code C_PromotionCode_ID} (optional) — identifier referencing the expected {@code C_PromotionCode}</li>
	 *   <li>{@code C_PromotionCode2_ID} (optional) — identifier referencing the expected second {@code C_PromotionCode}</li>
	 *   <li>{@code Description} (optional) — expected order description text</li>
	 *   <li>{@code InvoiceRule} (optional) — expected invoice-rule code (e.g. {@code D} = AfterDelivery, {@code I} = Immediate)</li>
	 *   <li>{@code IsAutoInvoice} (optional) — expected auto-invoice flag</li>
	 *   <li>{@code DateOrdered} / {@code DatePromised} (optional) — compared as {@code LocalDate} in the order org's time zone</li>
	 *   <li>{@code InvoiceStatus} (optional) — expected invoice status: {@code O} = open, {@code PI} = partially invoiced, {@code CI} = completely invoiced;
	 *       waits up to 60s for it, because it follows the asynchronous recompute of the order's invoice candidates</li>
	 *   <li>{@code GrandTotal} (optional) — expected grand total, compared by value</li>
	 *   <li>{@code C_DocType_ID} (optional) — identifier of the expected {@code C_DocType} of the order itself; unlike {@code DocBaseType},
	 *       it does not fall back to {@code C_DocTypeTarget_ID}, so it detects an order that was completed without its {@code C_DocType_ID}</li>
	 *   <li>{@code IsApproved} (optional) — expected approval flag</li>
	 *   <li>{@code TourType} (optional) — expected tour-type override of the order</li>
	 *   <li>{@code M_Tour_ID} (optional) — identifier of the expected {@code M_Tour}; {@code null} expects the order to have no tour</li>
	 *   <li>{@code PreparationDate} (optional) — expected date as {@code LocalDate} in the org's time zone; {@code null} expects it to be empty</li>
	 * </ul>
	 */
	@And("validate the created orders")
	public void validate_created_order(@NonNull final DataTable table)
	{
		DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Order_ID)
				.forEach(this::validateOrder);
	}

	/**
	 * Updates one or more already-created {@code C_Order} records (each resolved by its identifier), then saves —
	 * so model interceptors / callouts fire on the changed columns (e.g. a shipper or order-date change triggers the
	 * tour-planning lead-time recompute).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Order_ID</b> — (required, identifier-ref) the order to update, from a prior create step<br>
	 *   <b>DocBaseType</b> + <b>DocSubType</b> — (optional, as a pair) select a new C_DocType / C_DocTypeTarget<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref) new business partner<br>
	 *   <b>C_BPartner_Location_ID</b> — (optional, identifier-ref) new partner location<br>
	 *   <b>M_Shipper_ID</b> — (optional, identifier-ref) new delivery route (Lieferweg)<br>
	 *   <b>M_Tour_ID</b> — (optional, identifier-ref) new tour; the value {@code null} clears the tour<br>
	 *   <b>DateOrdered</b> — (optional, local date yyyy-MM-dd) new order date<br>
	 *   <b>DatePromised</b> — (optional, instant) note: setting it fires the order's preparation-date interceptor,
	 *     which may recompute {@code PreparationDate}<br>
	 *   <b>PreparationDate</b> — (optional, instant) the value {@code null} sets it empty<br>
	 *   <b>LC_Date</b> — (optional, instant)<br>
	 *   <b>PaymentRule</b> — (optional, string)<br>
	 *   <b>POReference</b> — (optional, string) the customer's purchase-order reference; a {@code @Date@}
	 *     placeholder in the value is resolved to the current timestamp, so a scenario can keep it unique across
	 *     repeated local runs; the null placeholder ({@code null} or a blank cell) clears the reference<br>
	 *   <b>DescriptionBottom</b> — (optional, string) text printed at the end of the order document. Deliberately
	 *     NOT a creation-time column ({@code metasfresh contains C_Orders:} has no such field): at creation,
	 *     {@code C_DocTypeTarget_ID}/{@code C_BPartner_ID} re-derive it from the doc type's {@code DocumentNote}
	 *     ({@code C_Order} model interceptor {@code updateDescriptionFromDocType}), so a value set at creation time
	 *     is silently overwritten before the insert<br>
	 *   <b>IsReprintOrderCheckup</b> — (optional, boolean) whether completing the order reprints the Bestellkontrolle<br>
	 *   <b>IsPOReferenceBuyerOrderNo</b> — (optional, boolean) set in the same save as a {@code POReference}
	 *     change when both columns are given<br>
	 *   <b>AsUIAction</b> — (optional, boolean) {@code Y} saves the order as a user edit in the WebUI (flags the
	 *     record as a manual user action, like {@code AsUIAction} of {@code update C_OrderLine:}); default {@code N}<br>
	 *   <b>TourType</b> — (optional, string) tour-type override of the order ({@code N} night tour, {@code T} day tour)<br>
	 * @cucumber.depends StepDefData: C_Order_StepDefData, M_Shipper_StepDefData, M_Tour_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When update order
	 *   | C_Order_ID | M_Shipper_ID  |
	 *   | so         | leadTimeRoute |
	 * </pre>
	 */
	@And("update order")
	public void update_order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Order_ID)
				.forEach(this::updateOrder);
	}

	private void updateOrder(@NonNull final DataTableRow tableRow)
	{
		final OrderId orderId = tableRow.getAsIdentifier().lookupNotNullIdIn(orderTable);
		final I_C_Order order = orderBL.getById(orderId);

		final Optional<String> docBaseType = tableRow.getAsOptionalString(COLUMNNAME_DocBaseType);
		final Optional<String> docSubType = tableRow.getAsOptionalString(COLUMNNAME_DocSubType);

		if (docBaseType.isPresent() && docSubType.isPresent())
		{
			final DocTypeId docTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
					.docBaseType(docBaseType.get())
					.docSubType(DocSubType.ofNullableCode(docSubType.get()))
					.adClientId(order.getAD_Client_ID())
					.adOrgId(order.getAD_Org_ID())
					.build());

			order.setC_DocType_ID(docTypeId.getRepoId());
			order.setC_DocTypeTarget_ID(docTypeId.getRepoId());
		}

		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.map(bpartnerIdentifier -> bpartnerIdentifier.lookupNotNullIn(bpartnerTable))
				.ifPresent(bpartner -> order.setC_BPartner_ID(bpartner.getC_BPartner_ID()));
		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(bpLocationId -> order.setC_BPartner_Location_ID(bpLocationId.getRepoId()));
		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsReprintOrderCheckup)
				.ifPresent(order::setIsReprintOrderCheckup);
		tableRow.getAsOptionalString(COLUMNNAME_PaymentRule)
				.ifPresent(order::setPaymentRule);
		tableRow.getAsOptionalLocalDateTimestamp(COLUMNNAME_DateOrdered)
				.ifPresent(order::setDateOrdered);
		tableRow.getAsOptionalString(COLUMNNAME_PreparationDate)
				.ifPresent(rawValue -> order.setPreparationDate(DataTableUtil.isNullPlaceholder(rawValue) ? null : Timestamp.from(tableRow.getAsInstant(COLUMNNAME_PreparationDate))));
		tableRow.getAsOptionalInstant(I_C_Order.COLUMNNAME_DatePromised)
				.ifPresent(datePromised -> order.setDatePromised(Timestamp.from(datePromised)));
		tableRow.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_M_Tour_ID)
				.ifPresent(tourIdentifier -> order.setM_Tour_ID(tourIdentifier.isNullPlaceholder()
						? -1
						: tourIdentifier.lookupNotNullIn(tourTable).getM_Tour_ID()));
		tableRow.getAsOptionalInstant(I_C_Order.COLUMNNAME_LC_Date)
				.ifPresent(expected -> order.setLC_Date(Timestamp.from(expected)));
		// the null placeholder (the null token or a blank cell) clears the reference; getAsName resolves a @Date@ placeholder in any other value
		tableRow.getAsOptionalString(COLUMNNAME_POReference)
				.ifPresent(poReference -> order.setPOReference(
						DataTableUtil.isNullPlaceholder(poReference) ? null : tableRow.getAsName(COLUMNNAME_POReference)));
		tableRow.getAsOptionalString(I_C_Order.COLUMNNAME_DescriptionBottom)
				.ifPresent(order::setDescriptionBottom);
		tableRow.getAsOptionalIdentifier(COLUMNNAME_M_Shipper_ID)
				.map(shipperTable::get)
				.map(shipperTable::extractIdFromRecord)
				.map(ShipperId::getRepoId)
				.ifPresent(order::setM_Shipper_ID);
		tableRow.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsPOReferenceBuyerOrderNo)
				.ifPresent(order::setIsPOReferenceBuyerOrderNo);
		tableRow.getAsOptionalString(I_C_Order.COLUMNNAME_TourType)
				.ifPresent(order::setTourType);
		final boolean asUIAction = tableRow.getAsOptionalBoolean("AsUIAction").orElseFalse();
		if (asUIAction)
		{
			InterfaceWrapperHelperUtils.set_ManualUserAction(order);
		}
		try
		{
			saveRecord(order);
		}
		finally
		{
			// also on a failed save: the flag lives on the cached PO and would leak into later, non-UI saves
			if (asUIAction)
			{
				InterfaceWrapperHelperUtils.unset_ManualUserAction(order);
			}
		}

		orderTable.putOrReplace(tableRow.getAsIdentifier(), order);
	}

	@And("^after not more than (.*)s the order is found$")
	public void lookup_order(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> retrieveOrder(tableRow));
		}
	}

	/**
	 * Validates a single {@link I_C_Order} row against expected values.
	 * Called per row by {@link #validate_created_order(DataTable)}.
	 *
	 * <p>Supported DataTable columns (all optional unless noted):</p>
	 * <ul>
	 *   <li>{@code C_Order_ID} — required identifier; must have been registered in {@link C_Order_StepDefData}</li>
	 *   <li>{@code C_BPartner_ID} — optional identifier; resolved via {@link de.metas.cucumber.stepdefs.C_BPartner_StepDefData}</li>
	 *   <li>{@code C_BPartner_Location_ID} — optional identifier; resolved via C_BPartner_Location_StepDefData</li>
	 *   <li>{@code DateOrdered} — optional date (yyyy-MM-dd)</li>
	 *   <li>{@code DocBaseType} — optional string; matched against the order's document type</li>
	 *   <li>{@code currencyCode} — optional ISO-4217 currency code</li>
	 *   <li>{@code DeliveryRule} — optional string</li>
	 *   <li>{@code DeliveryViaRule} — optional string</li>
	 *   <li>{@code processed} — optional boolean</li>
	 *   <li>{@code DocStatus} — optional string</li>
	 *   <li>{@code POReference} — optional string</li>
	 *   <li>{@code InvoiceRule} — optional string</li>
	 *   <li>{@code PaymentRule} — optional string</li>
	 *   <li>{@code OPT.M_Warehouse_ID.Identifier} — optional identifier; resolved via {@link de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData};
	 *       when absent the warehouse is not validated</li>
	 *   <li>{@code IsPOReferenceBuyerOrderNo} — optional boolean</li>
	 *   <li>(plus further optional columns: AD_User_ID, Bill_BPartner_ID, Bill_Location_ID, Bill_User_ID, EMail,
	 *       ExternalId, ExternalSystem, AD_InputDataSource_ID, IsDropShip, DropShip_*, IsUseHandOver_Location,
	 *       HandOver_*, C_Incoterms, IncotermLocation, C_PromotionCode_ID, C_PromotionCode2_ID, C_Project_ID, LC_Date)</li>
	 * </ul>
	 *
	 * @cucumber.example
	 * <pre>
	 * And validate the created orders:
	 *   | C_Order_ID   | C_BPartner_ID | DateOrdered | DocBaseType | currencyCode | DeliveryRule | DeliveryViaRule | POReference | processed | DocStatus | OPT.M_Warehouse_ID.Identifier |
	 *   | order_S30235 | bp_S30235     | 2021-04-16  | SOO         | EUR          | F            | S               | S30235_01   | true      | CO        | pickingWH                     |
	 * </pre>
	 */
	/**
	 * The order's invoiced quantities are summed up when its order lines are updated by the (asynchronous) recompute of their
	 * invoice candidates; waits up to 60s for them to reach the expected status.
	 * <p>
	 * {@code InvoiceStatus} is a virtual column that a refreshed model keeps from its first read, so every attempt queries the order anew.
	 *
	 * @return the last invoice status read, for the caller's assertion
	 */
	private String awaitInvoiceStatus(@NonNull final I_C_Order order, @NonNull final String expectedInvoiceStatus)
	{
		final String[] lastInvoiceStatus = { null };
		try
		{
			StepDefUtil.tryAndWait(60, 500, () -> {
				lastInvoiceStatus[0] = queryBL.createQueryBuilderOutOfTrx(I_C_Order.class)
						.addEqualsFilter(I_C_Order.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
						.create()
						.firstOnlyNotNull(I_C_Order.class)
						.getInvoiceStatus();
				return expectedInvoiceStatus.equals(lastInvoiceStatus[0]);
			});
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw AdempiereException.wrapIfNeeded(e);
		}
		catch (final AssertionError ignored)
		{
			// not reached within the timeout: the caller's assertion reports the last status read
		}
		return lastInvoiceStatus[0];
	}

	private void validateOrder(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final String identifierStr = identifier.getAsString();
		final I_C_Order order = identifier.lookupNotNullIn(orderTable);
		InterfaceWrapperHelper.refresh(order);

		final SoftAssertions softly = new SoftAssertions();
		final OrgId orgId = OrgId.ofRepoId(order.getAD_Org_ID());

		row.getAsOptionalString(I_C_Order.COLUMNNAME_TourType)
				.ifPresent(tourType -> softly.assertThat(order.getTourType()).as("TourType for Identifier=%s", identifierStr).isEqualTo(tourType));

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpartnerIdentifier -> {
					final BPartnerId expectedBPartnerId = bpartnerTable.getIdOptional(bpartnerIdentifier)
							.orElseGet(() -> bpartnerIdentifier.getAsId(BPartnerId.class));
					softly.assertThat(order.getC_BPartner_ID()).as("C_BPartner_ID for Identifier=%s", identifierStr).isEqualTo(expectedBPartnerId.getRepoId());
				});

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.ifPresent(bpartnerLocationIdentifier -> {
					final Integer expectedBPartnerLocationId = bpartnerLocationTable.getOptional(bpartnerLocationIdentifier)
							.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
							.orElseGet(bpartnerLocationIdentifier::getAsInt);
					softly.assertThat(order.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID for Identifier=%s", identifierStr).isEqualTo(expectedBPartnerLocationId);
				});

		row.getAsOptionalLocalDate(COLUMNNAME_DateOrdered)
				.ifPresent(dateOrdered -> {
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);
					softly.assertThat(TimeUtil.asLocalDate(order.getDateOrdered(), zoneId)).as("DateOrdered for Identifier=%s", identifierStr).isEqualTo(dateOrdered);
				});

		row.getAsOptionalLocalDate(I_C_Order.COLUMNNAME_DatePromised)
				.ifPresent(datePromised -> {
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);
					softly.assertThat(TimeUtil.asLocalDate(order.getDatePromised(), zoneId)).as("DatePromised for Identifier=%s", identifierStr).isEqualTo(datePromised);
				});

		row.getAsOptionalString(COLUMNNAME_DocBaseType)
				.ifPresent(docBaseType -> {
					final int docTypeRepoId = CoalesceUtil.firstGreaterThanZero(order.getC_DocType_ID(), order.getC_DocTypeTarget_ID());
					final I_C_DocType docType = docTypeDAO.getById(DocTypeId.ofRepoId(docTypeRepoId));
					softly.assertThat(docType.getDocBaseType()).as("DocBaseType for Identifier=%s", identifierStr).isEqualTo(docBaseType);
				});

		row.getAsOptionalString(I_C_Order.COLUMNNAME_OrderType)
				.ifPresent(orderType -> softly.assertThat(order.getOrderType()).as("OrderType for Identifier=%s", identifierStr).isEqualTo(orderType));

		row.getAsOptionalCurrencyCode()
				.ifPresent(currencyCode -> {
					final CurrencyId currencyId = currencyRepository.getCurrencyIdByCurrencyCode(currencyCode);
					softly.assertThat(order.getC_Currency_ID()).as("C_Currency_ID for Identifier=%s", identifierStr).isEqualTo(currencyId.getRepoId());
				});

		row.getAsOptionalString(COLUMNNAME_DeliveryRule)
				.ifPresent(deliveryRule -> softly.assertThat(order.getDeliveryRule()).as("DeliveryRule for Identifier=%s", identifierStr).isEqualTo(deliveryRule));

		row.getAsOptionalString(COLUMNNAME_DeliveryViaRule)
				.ifPresent(deliveryViaRule -> softly.assertThat(order.getDeliveryViaRule()).as("DeliveryViaRule for Identifier=%s", identifierStr).isEqualTo(deliveryViaRule));

		row.getAsOptionalBoolean("processed")
				.ifPresent(processed -> softly.assertThat(order.isProcessed()).as("Processed for Identifier=%s", identifierStr).isEqualTo(processed));

		row.getAsOptionalString(COLUMNNAME_ExternalId)
				.ifPresent(externalId -> softly.assertThat(order.getExternalId()).as("ExternalId for Identifier=%s", identifierStr).isEqualTo(externalId));

		row.getAsOptionalString(COLUMNNAME_DocStatus)
				.ifPresent(docStatus -> softly.assertThat(order.getDocStatus()).as("DocStatus for Identifier=%s", identifierStr).isEqualTo(docStatus));

		// the order's own C_DocType_ID (not falling back to the target doc type, unlike DocBaseType above)
		row.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_DocType_ID)
				.map(docTypeTable::getId)
				.ifPresent(docTypeId -> softly.assertThat(order.getC_DocType_ID()).as("C_DocType_ID for Identifier=%s", identifierStr).isEqualTo(docTypeId.getRepoId()));

		row.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsApproved)
				.ifPresent(isApproved -> softly.assertThat(order.isApproved()).as("IsApproved for Identifier=%s", identifierStr).isEqualTo(isApproved));

		row.getAsOptionalBigDecimal(I_C_Order.COLUMNNAME_GrandTotal)
				.ifPresent(grandTotal -> softly.assertThat(order.getGrandTotal()).as("GrandTotal for Identifier=%s", identifierStr).isEqualByComparingTo(grandTotal));

		row.getAsOptionalString(I_C_Order.COLUMNNAME_InvoiceStatus)
				.ifPresent(invoiceStatus -> softly.assertThat(awaitInvoiceStatus(order, invoiceStatus)).as("InvoiceStatus for Identifier=%s", identifierStr).isEqualTo(invoiceStatus));

		row.getAsOptionalString(COLUMNNAME_BPartnerName)
				.ifPresent(bpartnerName -> softly.assertThat(order.getBPartnerName()).as("BPartnerName for Identifier=%s", identifierStr).isEqualTo(bpartnerName));

		row.getAsOptionalIdentifier(COLUMNNAME_AD_User_ID)
				.map(userTable::get)
				.ifPresent(user -> softly.assertThat(order.getAD_User_ID()).as("AD_User_ID for Identifier=%s", identifierStr).isEqualTo(user.getAD_User_ID()));

		row.getAsOptionalIdentifier(COLUMNNAME_SalesRep_ID)
				.map(userTable::get)
				.ifPresent(salesRepUser -> softly.assertThat(order.getSalesRep_ID()).as("SalesRep_ID for Identifier=%s", identifierStr).isEqualTo(salesRepUser.getAD_User_ID()));

		row.getAsOptionalIdentifier(COLUMNNAME_Bill_BPartner_ID)
				.map(bpartnerTable::get)
				.ifPresent(billBP -> softly.assertThat(order.getBill_BPartner_ID()).as("Bill_BPartner_ID for Identifier=%s", identifierStr).isEqualTo(billBP.getC_BPartner_ID()));

		row.getAsOptionalIdentifier(COLUMNNAME_Bill_Location_ID)
				.map(bpartnerLocationTable::get)
				.ifPresent(billLocation -> softly.assertThat(order.getBill_Location_ID()).as("Bill_Location_ID for Identifier=%s", identifierStr).isEqualTo(billLocation.getC_BPartner_Location_ID()));

		row.getAsOptionalIdentifier(COLUMNNAME_Bill_User_ID)
				.map(userTable::get)
				.ifPresent(billUser -> softly.assertThat(order.getBill_User_ID()).as("Bill_User_ID for Identifier=%s", identifierStr).isEqualTo(billUser.getAD_User_ID()));

		row.getAsOptionalString(COLUMNNAME_EMail)
				.ifPresent(email -> {
							if (DataTableUtil.NULL_STRING.equals(email))
							{
								softly.assertThat(order.getEMail()).as("EMail for Identifier=%s", identifierStr).isNull();
							}
							else
							{
								softly.assertThat(order.getEMail()).as("EMail for Identifier=%s", identifierStr).isEqualTo(email);
							}
						}
				);

		row.getAsOptionalString(COLUMNNAME_InvoiceRule)
				.ifPresent(invoiceRule -> softly.assertThat(order.getInvoiceRule()).as("InvoiceRule for Identifier=%s", identifierStr).isEqualTo(invoiceRule));

		row.getAsOptionalBoolean(COLUMNNAME_IsAutoInvoice)
				.ifPresent(isAutoInvoice -> softly.assertThat(order.isAutoInvoice()).as("IsAutoInvoice for Identifier=%s", identifierStr).isEqualTo(isAutoInvoice));

		paymentTermStepDef.extractPaymentTermId(row)
				.ifPresent(paymentTermId -> softly.assertThat(PaymentTermId.ofRepoIdOrNull(order.getC_PaymentTerm_ID())).as("C_PaymentTerm_ID for Identifier=%s", identifierStr).isEqualTo(paymentTermId));

		row.getAsOptionalString(COLUMNNAME_PaymentRule)
				.ifPresent(paymentRule -> softly.assertThat(order.getPaymentRule()).as("PaymentRule for Identifier=%s", identifierStr).isEqualTo(paymentRule));

		row.getAsOptionalString(COLUMNNAME_POReference)
				.ifPresent(poReference -> softly.assertThat(order.getPOReference()).as("POReference for Identifier=%s", identifierStr).isEqualTo(poReference));

		row.getAsOptionalBoolean(I_C_Order.COLUMNNAME_IsPOReferenceBuyerOrderNo)
				.ifPresent(expected -> softly.assertThat(order.isPOReferenceBuyerOrderNo()).as("IsPOReferenceBuyerOrderNo for Identifier=%s", identifierStr).isEqualTo(expected));

		row.getAsOptionalString(I_ExternalSystem.Table_Name + "." + I_ExternalSystem.COLUMNNAME_Value)
				.ifPresent(externalSystemValue -> {
					final ExternalSystemId externalSystemId = externalSystemRepository.getIdByType(ExternalSystemType.ofValue(externalSystemValue));
					softly.assertThat(order.getExternalSystem_ID()).as("ExternalSystem_ID for value=%s", externalSystemValue).isEqualTo(externalSystemId.getRepoId());
				});

		row.getAsOptionalString(I_C_Order.COLUMNNAME_AD_InputDataSource_ID + "." + I_AD_InputDataSource.COLUMNNAME_InternalName)
				.ifPresent(internalName -> {
					final I_AD_InputDataSource dataSource = inputDataSourceDAO.retrieveInputDataSource(Env.getCtx(), internalName, true, Trx.TRXNAME_None);
					softly.assertThat(order.getAD_InputDataSource_ID()).as("AD_InputDataSource_ID for Identifier=%s", identifierStr).isEqualTo(dataSource.getAD_InputDataSource_ID());
				});

		row.getAsOptionalBoolean(COLUMNNAME_IsDropShip)
				.ifPresent(isDropShip -> softly.assertThat(order.isDropShip()).as("IsDropShip for Identifier=%s", identifierStr).isEqualTo(isDropShip));

		row.getAsOptionalIdentifier(COLUMNNAME_DropShip_BPartner_ID)
				.map(bpartnerTable::getId)
				.ifPresent(bpartnerId -> softly.assertThat(order.getDropShip_BPartner_ID()).as("DropShip_BPartner_ID for Identifier=%s", identifierStr).isEqualTo(bpartnerId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_DropShip_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(locationId -> softly.assertThat(order.getDropShip_Location_ID()).as("DropShip_Location_ID for Identifier=%s", identifierStr).isEqualTo(locationId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_DropShip_User_ID)
				.map(userTable::get)
				.ifPresent(dropShipUser -> softly.assertThat(order.getDropShip_User_ID()).as("DropShip_User_ID for Identifier=%s", identifierStr).isEqualTo(dropShipUser.getAD_User_ID()));

		row.getAsOptionalBoolean(COLUMNNAME_IsUseHandOver_Location)
				.ifPresent(isHandover -> softly.assertThat(order.isUseHandOver_Location()).as("IsUseHandOver_Location for Identifier=%s", identifierStr).isEqualTo(isHandover));

		row.getAsOptionalIdentifier(COLUMNNAME_HandOver_Partner_ID)
				.map(bpartnerTable::getId)
				.ifPresent(partnerId -> softly.assertThat(order.getHandOver_Partner_ID()).as("HandOver_Partner_ID for Identifier=%s", identifierStr).isEqualTo(partnerId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_HandOver_Location_ID)
				.map(bpartnerLocationTable::getId)
				.ifPresent(locationId -> softly.assertThat(order.getHandOver_Location_ID()).as("HandOver_Location_ID for Identifier=%s", identifierStr).isEqualTo(locationId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_HandOver_User_ID)
				.map(userTable::get)
				.ifPresent(handoverUser -> softly.assertThat(order.getHandOver_User_ID()).as("HandOver_User_ID for Identifier=%s", identifierStr).isEqualTo(handoverUser.getAD_User_ID()));

		row.getAsOptionalString(COLUMNNAME_C_Incoterms_Customer_ID + ".Value")
				.ifPresent(incotermValue -> softly.assertThat(IncotermsId.equals(incotermsRepository.getByValue(incotermValue, orgId).getId(), IncotermsId.ofRepoIdOrNull(order.getC_Incoterms_ID())))
						.as("C_Incoterms_ID for value %s", incotermValue).isTrue());
		row.getAsOptionalString(COLUMNNAME_IncotermLocation).ifPresent(incotermLocation -> softly.assertThat(order.getIncotermLocation()).as(COLUMNNAME_IncotermLocation).isEqualTo(incotermLocation));

		row.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_PromotionCode_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> softly.assertThat(order.getC_PromotionCode_ID())
						.as("C_PromotionCode_ID for Identifier=%s", identifierStr)
						.isEqualTo(promoCode.getC_PromotionCode_ID()));
		row.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_C_PromotionCode2_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> softly.assertThat(order.getC_PromotionCode2_ID())
						.as("C_PromotionCode2_ID for Identifier=%s", identifierStr)
						.isEqualTo(promoCode.getC_PromotionCode_ID()));

		final StepDefDataIdentifier projectIdentifier = row.getAsIdentifierOrNull(COLUMNNAME_C_Project_ID);
		if (projectIdentifier != null)
		{
			if (projectIdentifier.isNullPlaceholder())
			{
				softly.assertThat(order.getC_Project_ID()).as("C_Project_ID for Identifier=%s", identifierStr).isLessThanOrEqualTo(0);
			}
			else if (projectTable.isPresent(projectIdentifier))
			{
				final I_C_Project project = projectTable.get(projectIdentifier);
				softly.assertThat(order.getC_Project_ID()).as("C_Project_ID for Identifier=%s", identifierStr).isEqualTo(project.getC_Project_ID());
			}
			else if (order.getC_Project_ID() > 0)
			{
				final I_C_Project project = projectsRepo.getById(ProjectId.ofRepoId(order.getC_Project_ID()));
				projectTable.put(projectIdentifier, project);
			}
			else
			{
				softly.fail("Expected C_Order.C_Project_ID to be set for C_Order_ID=%s", order.getC_Order_ID());
			}
		}

		// LC_Date: "null" in the feature means assert NULL; a date string (yyyy-MM-dd) asserts exact equality.
		row.getAsOptionalString(I_C_Order.COLUMNNAME_LC_Date)
				.ifPresent(rawValue -> {
					if (DataTableUtil.isNullPlaceholder(rawValue))
					{
						softly.assertThat(order.getLC_Date())
								.as("LC_Date should be NULL for Identifier=%s", identifierStr)
								.isNull();
					}
					else
					{
						final LocalDate expectedDate = LocalDate.parse(rawValue);
						// Wall-clock interpretation (no zoneId): matches the production read at
						// OrderPayScheduleService#toOrderSchedulingContext (TimeUtil.asLocalDate(getLC_Date())).
						// LC_Date is on a deprecation path; don't introduce a new instant-based read here.
						softly.assertThat(TimeUtil.asLocalDate(order.getLC_Date()))
								.as("LC_Date for Identifier=%s", identifierStr)
								.isEqualTo(expectedDate);
					}
				});

		row.getAsOptionalString(COLUMNNAME_PreparationDate)
				.ifPresent(rawValue -> {
					if (DataTableUtil.isNullPlaceholder(rawValue))
					{
						softly.assertThat(order.getPreparationDate())
								.as("PreparationDate should be empty for Identifier=%s", identifierStr)
								.isNull();
					}
					else
					{
						final ZoneId zoneId = orgDAO.getTimeZone(orgId);
						softly.assertThat(TimeUtil.asLocalDate(order.getPreparationDate(), zoneId))
								.as("PreparationDate for Identifier=%s", identifierStr)
								.isEqualTo(row.getAsLocalDate(COLUMNNAME_PreparationDate));
					}
				});

		row.getAsOptionalIdentifier(I_C_Order.COLUMNNAME_M_Tour_ID)
				.ifPresent(tourIdentifier -> {
					if (tourIdentifier.isNullPlaceholder())
					{
						softly.assertThat(order.getM_Tour_ID())
								.as("M_Tour_ID should be empty for Identifier=%s", identifierStr)
								.isLessThanOrEqualTo(0);
					}
					else
					{
						softly.assertThat(order.getM_Tour_ID())
								.as("M_Tour_ID for Identifier=%s", identifierStr)
								.isEqualTo(tourIdentifier.lookupNotNullIn(tourTable).getM_Tour_ID());
					}
				});

		row.getAsOptionalString(COLUMNNAME_Description)
				.ifPresent(description -> softly.assertThat(order.getDescription())
						.as("Description for Identifier=%s", identifierStr)
						.isEqualTo(description));

		row.getAsOptionalIdentifier(COLUMNNAME_M_Warehouse_ID)
				.map(warehouseIdentifier -> warehouseTable.getIdOptional(warehouseIdentifier)
						.orElseGet(() -> warehouseIdentifier.getAsId(WarehouseId.class)))
				.ifPresent(warehouseId -> softly.assertThat(order.getM_Warehouse_ID())
						.as("M_Warehouse_ID for Identifier=%s", identifierStr)
						.isEqualTo(warehouseId.getRepoId()));

		softly.assertAll();
	}

	@Then("the following group compensation order lines were created for externalHeaderId: {string}")
	public void verifyOrderLines(final String externalHeaderId,
								 @NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			final int line = DataTableUtil.extractIntForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_Line);
			final Boolean isGroupCompensationLine = DataTableUtil.extractBooleanForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_IsGroupCompensationLine);
			final BigDecimal groupCompensationPercentage = DataTableUtil.extractBigDecimalForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_GroupCompensationPercentage);
			final String groupCompensationType = DataTableUtil.extractStringForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_GroupCompensationType);
			final String groupCompensationAmtType = DataTableUtil.extractStringForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_GroupCompensationAmtType);

			final I_C_Order orderRecord = queryBL.createQueryBuilder(I_C_Order.class)
					.addEqualsFilter(I_C_Order.COLUMNNAME_ExternalId, externalHeaderId)
					.create()
					.firstOnlyNotNull(I_C_Order.class);

			final Optional<I_C_OrderLine> orderLine = queryBL.createQueryBuilder(I_C_OrderLine.class)
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, orderRecord.getC_Order_ID())
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_Line, line)
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_IsGroupCompensationLine, isGroupCompensationLine)
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_GroupCompensationPercentage, groupCompensationPercentage)
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_GroupCompensationType, groupCompensationType)
					.addEqualsFilter(I_C_OrderLine.COLUMNNAME_GroupCompensationAmtType, groupCompensationAmtType)
					.create()
					.firstOnlyOptional(I_C_OrderLine.class);

			assertThat(orderLine).isPresent();
		}
	}

	/**
	 * Runs the order window's "create sales order from proposal / quotation" action ({@code C_Order_CreateFromProposal})
	 * on a completed quotation or proposal and registers the new, drafted sales order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Order_ID</b> — (required, identifier-ref) the completed quotation or proposal<br>
	 *   <b>SalesOrder.C_Order_ID</b> — (required) identifier under which the created sales order is registered<br>
	 * @cucumber.depends StepDefData: C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When sales order is created from proposal:
	 *   | C_Order_ID | SalesOrder.C_Order_ID |
	 *   | quote_1    | order_1               |
	 * </pre>
	 */
	@When("sales order is created from proposal:")
	public void create_sales_order_from_proposal(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_Order proposal = row.getAsIdentifier(COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);

			final DocTypeId salesOrderDocTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
					.docBaseType(DocBaseType.SalesOrder)
					.docSubType(DocSubType.StandardOrder)
					.adClientId(proposal.getAD_Client_ID())
					.adOrgId(proposal.getAD_Org_ID())
					.build());

			processRunStepDef.newProcessInfoBuilder(adProcessDAO.retrieveProcessIdByClass(C_Order_CreateFromProposal.class))
					.setRecord(TableRecordReference.of(I_C_Order.Table_Name, proposal.getC_Order_ID()))
					.addParameter("C_DocType_ID", salesOrderDocTypeId.getRepoId())
					.buildAndPrepareExecution()
					.switchContextWhenRunning()
					.executeSync()
					.getResult()
					.propagateErrorIfAny();

			final I_C_Order proposalReloaded = orderBL.getById(OrderId.ofRepoId(proposal.getC_Order_ID()));
			assertThat(proposalReloaded.getRef_Order_ID()).as("Ref_Order_ID of proposal %s", proposal.getC_Order_ID()).isPositive();
			orderTable.putOrReplace(row.getAsIdentifier("SalesOrder.C_Order_ID"), orderBL.getById(OrderId.ofRepoId(proposalReloaded.getRef_Order_ID())));
		});
	}

	/**
	 * Runs the sales order window's "void with related documents and recreate" action ({@code C_Order_VoidWithRelatedDocsAndRecreate})
	 * on a completed order: the order is voided under a prefixed document number, and a copy carrying the original document number is
	 * created. The copy is registered under {@code recreatedOrderIdentifier}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When the completed order "order" is voided with related documents and recreated as "orderRecreated"
	 * </pre>
	 */
	@When("the completed order {string} is voided with related documents and recreated as {string}")
	public void voidWithRelatedDocsAndRecreate(@NonNull final String orderIdentifier, @NonNull final String recreatedOrderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		InterfaceWrapperHelper.refresh(order);
		final String originalDocumentNo = order.getDocumentNo();

		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue("C_Order_VoidWithRelatedDocsAndRecreate");
		final UserId loggedUserId = Env.getLoggedUserId();
		final RoleId roleId = roleDAO.getUserRoles(loggedUserId)
				.stream()
				.filter(r -> "WebUI".equals(r.getName()))
				.map(Role::getId)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("WebUI role not found for user " + loggedUserId));

		ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setClientId(ClientId.ofRepoId(order.getAD_Client_ID()))
				.setRoleId(roleId)
				.setCreateTemporaryCtx()
				.setRecord(I_C_Order.Table_Name, order.getC_Order_ID())
				.addParameter("VoidedOrderDocumentNoPrefix", "Voided")
				.buildAndPrepareExecution()
				.switchContextWhenRunning()
				.executeSync()
				.getResult()
				.propagateErrorIfAny();

		InterfaceWrapperHelper.refresh(order);
		final I_C_Order recreatedOrder = queryBL.createQueryBuilder(I_C_Order.class)
				.addEqualsFilter(COLUMNNAME_DocumentNo, originalDocumentNo)
				.addEqualsFilter(I_C_Order.COLUMNNAME_C_BPartner_ID, order.getC_BPartner_ID())
				.addNotEqualsFilter(I_C_Order.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.create()
				.firstOnlyNotNull(I_C_Order.class);
		orderTable.putOrReplace(recreatedOrderIdentifier, recreatedOrder);
	}

	@When("C_Order is cloned")
	public void clone_order(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			final String orderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
			final String clonedOrderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, "ClonedOrder." + COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);

			final I_C_Order order = orderTable.get(orderIdentifier);

			assertThat(order).isNotNull();

			final TableRecordReference recordReference = TableRecordReference.of(I_C_Order.Table_Name, order.getC_Order_ID());
			final CopyRecordRequest copyRecordRequest = CopyRecordRequest.builder()
					.tableRecordReference(recordReference)
					.build();

			final PO po = copyRecordService.copyRecord(copyRecordRequest);

			final I_C_Order clonedOrder = load(po.get_ID(), I_C_Order.class);
			orderTable.putOrReplace(clonedOrderIdentifier, clonedOrder);
		}
	}

	/**
	 * Copies an order header without lines, the way the subscription contract change does it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Order_ID.Identifier</b> — (required, identifier-ref) the order to copy<br>
	 *   <b>CopiedOrder.C_Order_ID.Identifier</b> — (required) alias for the copy<br>
	 * @cucumber.depends StepDefData: C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When C_Order header is copied the way a contract change does it
	 *   | C_Order_ID.Identifier | CopiedOrder.C_Order_ID.Identifier |
	 *   | order_1               | copiedOrder                       |
	 * </pre>
	 */
	@When("C_Order header is copied the way a contract change does it")
	public void copy_order_header_like_contract_change(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_Order order = row.getAsIdentifier(COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);

			final I_C_Order copiedOrder = LegacyOrderCopyCommand.builder()
					.originalOrder(order)
					.copyLines(false)
					.build()
					.execute();

			row.getAsIdentifier("CopiedOrder." + COLUMNNAME_C_Order_ID).putOrReplace(orderTable, copiedOrder);
		});
	}

	@NonNull
	private Boolean retrieveOrder(@NonNull final Map<String, String> row)
	{
		final String docStatus = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_DocStatus);

		final String orderIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_C_Order order = orderTable.get(orderIdentifier);

		final I_C_Order orderRecord = queryBL.createQueryBuilder(I_C_Order.class)
				.addEqualsFilter(COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.addEqualsFilter(COLUMNNAME_DocStatus, docStatus)
				.addEqualsFilter(COLUMNNAME_Processing, false)
				.create()
				.firstOnlyOrNull(I_C_Order.class);

		if (orderRecord == null)
		{
			return false;
		}

		orderTable.putOrReplace(orderIdentifier, orderRecord);
		return true;
	}

	/**
	 * Generates a random 5-digit document number per row and stores it in the REST context variable named in the row, so a scenario
	 * gets numbers that no earlier run left in the database, instead of hard-coded ones.
	 * A number is never used twice and never matches an existing {@code C_Order.DocumentNo} or {@code C_Invoice.DocumentNo}.
	 * The variables are used as {@code @name@} in {@code C_Orders}/{@code C_Invoice} {@code DocumentNo} and in the CAMT doc string.
	 * <pre>{@code
	 * Given generate unique 5-digit document numbers into the REST context variables:
	 *   | REST.Context |
	 *   | om_no_1      |
	 * }</pre>
	 */
	@Given("generate unique 5-digit document numbers into the REST context variables:")
	public void generateUniqueDocumentNumbers(@NonNull final DataTable dataTable)
	{
		final Set<String> usedInThisCall = new HashSet<>();
		DataTableRows.of(dataTable).forEach(row -> {
			final String variableName = row.getAsString("REST.Context");
			String documentNo;
			do
			{
				documentNo = String.valueOf(ThreadLocalRandom.current().nextInt(10_000, 100_000));
			}
			while (!usedInThisCall.add(documentNo) || isDocumentNoInUse(documentNo));
			restTestContext.setVariable(variableName, documentNo);
		});
	}

	private boolean isDocumentNoInUse(@NonNull final String documentNo)
	{
		return queryBL.createQueryBuilder(I_C_Order.class).addEqualsFilter(COLUMNNAME_DocumentNo, documentNo).create().anyMatch()
				|| queryBL.createQueryBuilder(I_C_Invoice.class).addEqualsFilter(I_C_Invoice.COLUMNNAME_DocumentNo, documentNo).create().anyMatch();
	}

	@And("store order-values in TestContext")
	public void storeValuesFromOrderInTestContext(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
							final I_C_Order order = row.getAsIdentifier(COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);

							final String column = row.getAsString("Column");
							final Object value = InterfaceWrapperHelper.getValueOrNull(order, column);

							restTestContext.setStringVariableFromRow(row, () -> value == null ? null : value.toString());
						}
				);
	}

	@And("^store sales order PDF endpointPath (.*) in context$")
	public void store_salesOrder_endpointPath_in_context(@NonNull String endpointPath)
	{
		final String regex = "@[a-zA-Z\\d_-]+@";

		final Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		final Matcher matcher = pattern.matcher(endpointPath);

		while (matcher.find())
		{
			final String orderIdentifierGroup = matcher.group();
			final String orderIdentifier = orderIdentifierGroup.replace("@", "");

			final I_C_Order order = orderTable.get(orderIdentifier);
			assertThat(order).isNotNull();

			endpointPath = endpointPath.replace(orderIdentifierGroup, String.valueOf(order.getC_Order_ID()));

			restTestContext.setEndpointPath(endpointPath);
		}
	}

	/**
	 * Asserts the relative registration order of the {@code C_Order} model interceptors listed in the
	 * given rows, using {@link ModelValidationEngine#getGlobalDocValidateListenerDescriptions}. Each row
	 * is a substring expected to identify exactly one registered interceptor (e.g. a fully-qualified or
	 * unique-suffix class name); row N must appear before row N+1 in the actual registration order.
	 *
	 * <p>Example:
	 * <pre>
	 * Then the C_Order model interceptors are registered in this order:
	 *   | de.metas.handlingunits.model.validator.C_Order                        |
	 *   | de.metas.contracts.compensationGroup.contract.interceptor.C_Order_ContractCompensationGroup |
	 *   | de.metas.freighcost.interceptor.C_Order                               |
	 * </pre>
	 */
	@Then("the C_Order model interceptors are registered in this order:")
	public void the_C_Order_model_interceptors_are_registered_in_this_order(@NonNull final DataTable dataTable)
	{
		final List<String> expectedInOrder = dataTable.asList(String.class);

		final List<String> actual = ModelValidationEngine.get().getGlobalDocValidateListenerDescriptions(I_C_Order.Table_Name);

		int searchFromIndex = 0;
		for (final String expected : expectedInOrder)
		{
			final int foundAtIndex = indexOfContaining(actual, expected, searchFromIndex);
			assertThat(foundAtIndex)
					.as("no C_Order model interceptor matching '%s' registered at or after index %s; actual registration order: %s", expected, searchFromIndex, actual)
					.isGreaterThanOrEqualTo(0);
			searchFromIndex = foundAtIndex + 1;
		}
	}

	private static int indexOfContaining(@NonNull final List<String> list, @NonNull final String fragment, final int fromIndex)
	{
		for (int i = fromIndex; i < list.size(); i++)
		{
			if (list.get(i).contains(fragment))
			{
				return i;
			}
		}
		return -1;
	}
}
