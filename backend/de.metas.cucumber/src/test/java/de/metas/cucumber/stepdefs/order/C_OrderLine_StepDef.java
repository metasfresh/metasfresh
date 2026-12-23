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

package de.metas.cucumber.stepdefs.order;

import de.metas.cache.CacheMgt;
import de.metas.common.util.Check;
import de.metas.common.util.StringUtils;
import de.metas.contracts.model.I_C_Flatrate_Conditions;
import de.metas.contracts.model.I_C_Flatrate_Term;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.IdentifierIds_StepDefData;
import de.metas.cucumber.stepdefs.InterfaceWrapperHelperUtils;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.attribute.M_Attribute_StepDefData;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.contract.C_Flatrate_Conditions_StepDefData;
import de.metas.cucumber.stepdefs.contract.C_Flatrate_Term_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.productCategory.M_Product_Category_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDefData;
import de.metas.cucumber.stepdefs.util.IdentifiersEvaluatee;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.currency.Currency;
import de.metas.currency.CurrencyCode;
import de.metas.currency.ICurrencyDAO;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.material.event.commons.AttributesKey;
import de.metas.order.IOrderDAO;
import de.metas.order.IOrderLineBL;
import de.metas.order.OrderLineId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.ordercandidate.model.I_C_OLCand;
import de.metas.product.ProductId;
import de.metas.project.ProjectId;
import de.metas.project.service.ProjectRepository;
import de.metas.tax.api.TaxId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.util.NumberUtils;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.expression.api.IExpressionEvaluator;
import org.adempiere.ad.expression.api.IStringExpression;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.AttributeValueType;
import org.adempiere.mm.attributes.api.Attribute;
import org.adempiere.mm.attributes.keys.AttributesKeys;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_Order_CompensationGroup;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_PO_OrderLine_Alloc;
import org.compiere.model.I_C_Project;
import org.compiere.model.I_C_TaxCategory;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_AttributeInstance;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.DB;
import org.compiere.util.Evaluatees;
import org.compiere.util.TimeUtil;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static de.metas.cucumber.stepdefs.DataTableUtil.NULL_STRING;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_C_Order.COLUMNNAME_C_Project_ID;
import static org.compiere.model.I_C_OrderLine.COLUMNNAME_C_TaxCategory_ID;
import static org.compiere.model.I_C_OrderLine.COLUMNNAME_DateOrdered;
import static org.compiere.model.I_C_OrderLine.COLUMNNAME_M_AttributeSetInstance_ID;
import static org.compiere.model.I_C_OrderLine.COLUMNNAME_M_Product_ID;

@RequiredArgsConstructor
public class C_OrderLine_StepDef
{
	private static final String COLUMNNAME_PREFIX_ATTRIBUTE = "attribute:";

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ICurrencyDAO currencyDAO = Services.get(ICurrencyDAO.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IOrderLineBL orderLineBL = Services.get(IOrderLineBL.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ProjectRepository projectsRepo = SpringContextHolder.instance.getBean(ProjectRepository.class);

	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final C_BPartner_StepDefData partnerTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_OrderLine_StepDefData orderLineTable;
	@NonNull private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	@NonNull private final C_Flatrate_Conditions_StepDefData flatrateConditionsTable;
	@NonNull private final C_Flatrate_Term_StepDefData contractTable;
	@NonNull private final C_TaxCategory_StepDefData taxCategoryTable;
	@NonNull private final M_Product_Category_StepDefData productCategoryTable;
	@NonNull private final M_HU_PI_Item_Product_StepDefData huPiItemProductTable;
	@NonNull private final M_Attribute_StepDefData attributeTable;
	@NonNull private final C_Tax_StepDefData taxTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final M_Shipper_StepDefData shipperTable;
	@NonNull private final IdentifierIds_StepDefData identifierIdsTable;
	@NonNull private final TestContext restTestContext;
	@NonNull private final C_Project_StepDefData projectTable;
	@NonNull private final C_Order_CompensationGroup_StepDefData compGroupTable;
	@NonNull private final C_CompensationGroup_CalibrationRule_StepDefData calibrationRuleTable;

	/**
	 * Creates {@code C_OrderLine} records for an existing {@code C_Order}.
	 * <p>
	 * Required columns: {@code C_Order_ID} (identifier-ref), {@code M_Product_ID} (identifier-ref), {@code QtyEntered}.<br>
	 * Selected optional columns:
	 * <ul>
	 *   <li>{@code DatePromised} (optional) — per-line promised/delivery date; when set, this line's delivery date
	 *       (and therefore its derived {@code PreparationDate}) is taken from it instead of the order header's
	 *       {@code DatePromised}. Parsed as a local date in the order line's org time zone.</li>
	 *   <li>{@code PreparationDate} (optional) — normally NOT set here: the model interceptor derives it from the
	 *       line's delivery date so the line always mirrors the shipment schedule's initial {@code PreparationDate}.
	 *       A value set here is overwritten by that derivation whenever {@code DatePromised}/{@code PresetDateShipped}
	 *       change. Preparation-date overrides belong on {@code M_ShipmentSchedule.PreparationDate_Override}. Parsed as
	 *       a local date in the order line's org time zone.</li>
	 *   <li>{@code Price} (optional) — sets a manual price on the line</li>
	 *   <li>{@code C_CompensationGroup_CalibrationRule_ID} (optional, identifier-ref) — the calibration rule the line refers to</li>
	 *   <li>{@code OPT.BPartner_QtyItemCapacity} (optional, BigDecimal) — the CUs-per-TU capacity of the line as seen by the business partner</li>
	 *   <li>{@code OPT.ExternalSeqNo} (optional, int) — sets {@code C_OrderLine.ExternalSeqNo}, i.e. the line number of the incoming ORDERS message</li>
	 * </ul>
	 */
	@Given("metasfresh contains C_OrderLines:")
	public void metasfresh_contains_c_order_lines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID)
				.forEach(this::createOrderLine);
	}

	public void createOrderLine(final DataTableRow tableRow)
	{
		final de.metas.handlingunits.model.I_C_OrderLine orderLine = newInstance(de.metas.handlingunits.model.I_C_OrderLine.class);

		// make sure all defaults are set. If not, this method might be called later, when the orderLine is saved and might then override things set in this stepdef
		final I_C_Order orderRecord = tableRow.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);
		orderLine.setC_Order_ID(orderRecord.getC_Order_ID());
		orderLineBL.setOrder(orderLine, orderRecord);

		final StepDefDataIdentifier productIdentifier = tableRow.getAsIdentifier(COLUMNNAME_M_Product_ID);
		final ProductId productId = productTable.getIdOptional(productIdentifier)
				.orElseGet(() -> productIdentifier.getAsId(ProductId.class));

		orderLine.setM_Product_ID(productId.getRepoId());
		orderLine.setQtyEntered(tableRow.getAsBigDecimal(I_C_OrderLine.COLUMNNAME_QtyEntered));

		tableRow.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(asiId -> orderLine.setM_AttributeSetInstance_ID(asiId.getRepoId()));

		tableRow.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_CompensationGroup_CalibrationRule_ID)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.map(ruleIdentifier -> ruleIdentifier.lookupNotNullIn(calibrationRuleTable))
				.ifPresent(rule -> orderLine.setC_CompensationGroup_CalibrationRule_ID(rule.getC_CompensationGroup_CalibrationRule_ID()));

		tableRow.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_BPartner_ID)
				.map(partnerTable::getId)
				.ifPresent(bpartnerId -> orderLine.setC_BPartner_ID(bpartnerId.getRepoId()));

		tableRow.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_BPartner_Vendor_ID)
				.map(partnerTable::getId)
				.ifPresent(vendorBPartnerId -> orderLine.setC_BPartner_Vendor_ID(vendorBPartnerId.getRepoId()));

		final String flatrateConditionsIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_C_Flatrate_Conditions_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(flatrateConditionsIdentifier))
		{
			final I_C_Flatrate_Conditions flatrateConditions = flatrateConditionsTable.get(flatrateConditionsIdentifier);
			orderLine.setC_Flatrate_Conditions_ID(flatrateConditions.getC_Flatrate_Conditions_ID());
		}

		tableRow.getAsOptionalIdentifier(de.metas.handlingunits.model.I_C_OrderLine.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.ifPresent(itemProductIdentifier -> {
					if (itemProductIdentifier.isNullPlaceholder())
					{
						orderLine.setM_HU_PI_Item_Product_ID(-1);
					}
					else
					{
						final HUPIItemProductId huPiItemProductId = huPiItemProductTable.getIdOptional(itemProductIdentifier)
								.orElseGet(() -> itemProductIdentifier.getAsId(HUPIItemProductId.class));

						orderLine.setM_HU_PI_Item_Product_ID(huPiItemProductId.getRepoId());
					}
				});

		final BigDecimal qtyEnteredTU = DataTableUtil.extractBigDecimalOrNullForColumnName(tableRow, de.metas.handlingunits.model.I_C_OrderLine.COLUMNNAME_QtyEnteredTU);
		if (qtyEnteredTU != null)
		{
			orderLine.setQtyEnteredTU(qtyEnteredTU);
		}

		final BigDecimal qtyItemCapacity = DataTableUtil.extractBigDecimalOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_QtyItemCapacity);
		if (qtyItemCapacity != null)
		{
			orderLine.setQtyItemCapacity(qtyItemCapacity);
		}

		final BigDecimal bPartnerQtyItemCapacity = DataTableUtil.extractBigDecimalOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_BPartner_QtyItemCapacity);
		if (bPartnerQtyItemCapacity != null)
		{
			orderLine.setBPartner_QtyItemCapacity(bPartnerQtyItemCapacity);
		}

		final String warehouseIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_M_Warehouse_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(warehouseIdentifier))
		{
			final I_M_Warehouse warehouse = warehouseTable.get(warehouseIdentifier);
			assertThat(warehouse).isNotNull();

			orderLine.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
		}

		final String shipperIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_M_Shipper_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(shipperIdentifier))
		{
			final I_M_Shipper shipper = shipperTable.get(shipperIdentifier);
			assertThat(shipper).isNotNull();

			orderLine.setM_Shipper_ID(shipper.getM_Shipper_ID());
		}

		final String uomX12DE355 = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_C_UOM_ID + "." + I_C_UOM.COLUMNNAME_X12DE355);
		if (Check.isNotBlank(uomX12DE355))
		{
			final UomId uomId = queryBL.createQueryBuilder(I_C_UOM.class)
					.addEqualsFilter(I_C_UOM.COLUMNNAME_X12DE355, uomX12DE355)
					.addOnlyActiveRecordsFilter()
					.create()
					.firstIdOnly(UomId::ofRepoIdOrNull);
			assertThat(uomId).as("Found no C_UOM with X12DE355=%s", uomX12DE355).isNotNull();
			orderLine.setC_UOM_ID(UomId.toRepoId(uomId));
		}

		tableRow.getAsOptionalBigDecimal("Price")
				.ifPresent(price -> {
					orderLine.setIsManualPrice(true);
					orderLine.setPriceEntered(price);
					orderLine.setPriceActual(price);
				});

		// DatePromised accepts both a date-only cell (2023-05-10) and an ISO-instant cell (2023-05-10T00:00:00Z);
		// getAsOptionalInstant handles both, mirroring how C_Order_StepDef reads the order-header DatePromised.
		tableRow.getAsOptionalInstant(I_C_OrderLine.COLUMNNAME_DatePromised)
				.ifPresent(datePromised -> orderLine.setDatePromised(Timestamp.from(datePromised)));

		tableRow.getAsOptionalLocalDate(I_C_OrderLine.COLUMNNAME_PreparationDate)
				.ifPresent(preparationDate -> {
					final ZoneId orderLineZoneId = orgDAO.getTimeZone(OrgId.ofRepoId(orderLine.getAD_Org_ID()));
					orderLine.setPreparationDate(TimeUtil.asTimestamp(preparationDate, orderLineZoneId));
				});

		tableRow.getAsOptionalString(I_C_OrderLine.COLUMNNAME_Description)
				.ifPresent(orderLine::setDescription);

		tableRow.getAsOptionalString(I_C_OrderLine.COLUMNNAME_ExternalId)
				.ifPresent(orderLine::setExternalId);

		tableRow.getAsOptionalInt(I_C_OrderLine.COLUMNNAME_ExternalSeqNo)
				.ifPresent(orderLine::setExternalSeqNo);

		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_Project_ID)
				.map(projectTable::get)
				.map(projectTable::extractIdFromRecord)
				.map(ProjectId::getRepoId)
				.ifPresent(orderLine::setC_Project_ID);

		tableRow.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_CompensationGroup_ID)
				.ifPresent(compGroupIdentifier -> {
					final I_C_Order_CompensationGroup compGroup = compGroupTable.get(compGroupIdentifier);
					orderLine.setC_Order_CompensationGroup_ID(compGroup.getC_Order_CompensationGroup_ID());
				});

		saveRecord(orderLine);

		tableRow.getAsOptionalIdentifier()
				.ifPresent(identifier -> orderLineTable.putOrReplace(identifier, orderLine));

		restTestContext.setIntVariableFromRow(tableRow, orderLine::getC_OrderLine_ID);
	}

	/**
	 * Same assertions as {@link #thePurchaseOrderLinkedToOrderO_HasLines(String, String, DataTable)}, but additionally
	 * stores the generated purchase order under {@code orderIdentifier} so later steps can reference it.
	 */
	@Then("the purchase order {string} with document subtype {string} linked to order {string} has lines:")
	public void thePurchaseOrderLinkedToOrderO_HasLines(
			@NonNull final String orderIdentifier,
			@Nullable final String docSubType,
			@NonNull final String linkedOrderIdentifier,
			@NonNull final DataTable dataTable)
	{
		// If the order was already registered (e.g. by a preceding "the order is created:" step),
		// reuse it directly to avoid ambiguity when multiple POs share the same Link_Order_ID
		// (e.g. an older voided PO plus the current one after SO reactivation + re-completion).
		final I_C_Order purchaseOrder = orderTable.getOptional(orderIdentifier)
				.orElseGet(() -> queryPurchaseOrderFromDb(linkedOrderIdentifier, orderIdentifier));

		assertPurchaseOrderHasLines(purchaseOrder, docSubType, dataTable);
	}

	@Then("the purchase order with document subtype {string} linked to order {string} has lines:")
	public void thePurchaseOrderLinkedToOrderO_HasLines(@Nullable final String docSubType, @NonNull final String linkedOrderIdentifier, @NonNull final DataTable dataTable)
	{
		final I_C_Order purchaseOrder = queryBL
				.createQueryBuilder(I_C_Order.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Order.COLUMNNAME_Link_Order_ID, orderTable.get(linkedOrderIdentifier).getC_Order_ID())
				.create().firstOnly(I_C_Order.class);

		assertThat(purchaseOrder).isNotNull();

		assertPurchaseOrderHasLines(purchaseOrder, docSubType, dataTable);
	}

	private void assertPurchaseOrderHasLines(@NonNull final I_C_Order purchaseOrder, @Nullable final String docSubType, @NonNull final DataTable dataTable)
	{

		final I_C_DocType docType = queryBL
				.createQueryBuilder(I_C_DocType.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_DocType.COLUMN_C_DocType_ID, purchaseOrder.getC_DocTypeTarget_ID())
				.create().firstOnly(I_C_DocType.class);

		assertThat(docType).isNotNull();
		if (Check.isNotBlank(docSubType))
		{
			assertThat(docType.getDocSubType()).isEqualTo(docSubType);
		}

		final List<I_C_OrderLine> purchaseOrderLines = queryBL
				.createQueryBuilder(I_C_OrderLine.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, purchaseOrder.getC_Order_ID())
				.create()
				.list(I_C_OrderLine.class);

		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> tableRow : tableRows)
		{
			final BigDecimal qtyOrdered = DataTableUtil.extractBigDecimalForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_QtyOrdered);
			final BigDecimal netAmt = DataTableUtil.extractBigDecimalForColumnName(tableRow, I_C_OrderLine.COLUMNNAME_LineNetAmt);
			final String productIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_M_Product_ID + ".Identifier");
			final String partnerIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_C_BPartner_ID + ".Identifier");
			final int partnerId = Check.isBlank(partnerIdentifier) ? 0 : partnerTable.get(partnerIdentifier).getC_BPartner_ID();
			final String warehouseIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_M_Warehouse_ID + "." + TABLECOLUMN_IDENTIFIER);
			final ZonedDateTime datePromised = DataTableUtil.extractZonedDateTimeOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_DatePromised);

			boolean linePresent = false;

			for (final I_C_OrderLine orderLine : purchaseOrderLines)
			{
				linePresent = orderLine.getLineNetAmt().compareTo(netAmt) == 0
						&& orderLine.getQtyOrdered().compareTo(qtyOrdered) == 0
						&& orderLine.getM_Product_ID() == productTable.get(productIdentifier).getM_Product_ID();
				if (partnerId > 0)
				{
					linePresent = linePresent && orderLine.getC_BPartner_ID() == partnerId;
				}

				if (Check.isNotBlank(warehouseIdentifier))
				{
					final I_M_Warehouse warehouse = warehouseTable.get(warehouseIdentifier);
					assertThat(warehouse).isNotNull();

					linePresent = linePresent && (orderLine.getM_Warehouse_ID() == warehouse.getM_Warehouse_ID());
				}

				if (datePromised != null)
				{
					assertThat(orderLine.getDatePromised()).as(I_C_OrderLine.COLUMNNAME_DatePromised).isNotNull();
					linePresent = linePresent && (orderLine.getDatePromised().equals(TimeUtil.asTimestamp(datePromised)));
				}

				if (linePresent)
				{
					final String orderLineIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_C_OrderLine.COLUMNNAME_C_OrderLine_ID + "." + TABLECOLUMN_IDENTIFIER);
					if (Check.isNotBlank(orderLineIdentifier))
					{
						orderLineTable.putOrReplace(orderLineIdentifier, orderLine);
					}

					break;
				}
			}

			assertThat(linePresent).isTrue();
		}
	}

	/**
	 * Validates order lines by locating each one via ({@code C_Order_ID}, {@code M_Product_ID}, {@code QtyOrdered}) and
	 * asserting the remaining columns. The date columns ({@code DateOrdered}, {@code DatePromised}) are compared as a
	 * start-of-day {@code Timestamp}.
	 * <p>
	 * Required DataTable columns: {@code C_Order_ID.Identifier}, {@code M_Product_ID.Identifier}, {@code QtyOrdered}.
	 * All other columns are optional per-row assertions handled by {@code validateOrderLine} — among them
	 * {@code OPT.C_Flatrate_Conditions_ID.Identifier} (the threaded contract conditions),
	 * {@code OPT.IsGroupCompensationLine} (asserts a compensation/discount line, {@code IsGroupCompensationLine=Y}),
	 * {@code OPT.GroupCompensationPercentage} (the compensation line's discount/surcharge percentage) and
	 * {@code OPT.C_Order_CompensationGroup_ID.Identifier} (asserts the line is still in — or was moved into —
	 * this specific compensation group; a record created earlier via {@code metasfresh contains C_Order_CompensationGroups:};
	 * the literal value {@code null} instead of an identifier asserts the line is in NO compensation group at all)
	 * and {@code OPT.C_Flatrate_Term_ID.Identifier} (asserts the {@code C_Flatrate_Term_ID} of the line's OWN
	 * compensation group — resolved via the line itself, so it also works for an auto-created, e.g.
	 * contract-triggered, group that was never registered under its own identifier).
	 * {@code OPT.GroupCompensation_Product_Category_ID} (identifier of an {@code M_Product_Category}, or {@code null} for none)
	 * also narrows the lookup, so that two compensation lines with the same product and quantity can be told apart;
	 * so does {@code OPT.GroupCompensationPercentage} when given, for two such lines that share the category as well;
	 * and {@code C_Project_ID} (identifier of a {@code C_Project}, or {@code null} for no project), for lines that differ only by their position.
	 * <p>
	 * {@code OPT.Line} only asserts the {@code C_OrderLine.Line} sequence number (e.g. to pin the order of the lines); it does not narrow the lookup.
	 * <pre>
	 * And validate the created order lines
	 *   | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered | OPT.IsGroupCompensationLine | OPT.GroupCompensationPercentage |
	 *   | orderLine_discount        | order_1               | discountProduct         | 1          | true                        | 10                              |
	 * </pre>
	 */
	@And("validate the created order lines")
	public void validate_created_order_lines(@NonNull final DataTable table)
	{
		DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID)
				.forEach(row -> {
					final I_C_Order orderRecord = orderTable.get(row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID));

					final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_M_Product_ID);
					final Integer expectedProductId = productTable.getOptional(productIdentifier)
							.map(I_M_Product::getM_Product_ID)
							.orElseGet(productIdentifier::getAsInt);

					final BigDecimal qtyOrdered = DataTableUtil.extractBigDecimalForColumnName(row, I_C_OrderLine.COLUMNNAME_QtyOrdered);

					//dev-note: we assume the tests are not using the same product on different lines, unless they tell them apart by OPT.GroupCompensation_Product_Category_ID and/or OPT.GroupCompensationPercentage
					final IQueryBuilder<I_C_OrderLine> orderLineQueryBuilder = queryBL.createQueryBuilder(I_C_OrderLine.class)
							.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, orderRecord.getC_Order_ID())
							.addEqualsFilter(I_C_OrderLine.COLUMNNAME_M_Product_ID, expectedProductId)
							.addEqualsFilter(I_C_OrderLine.COLUMNNAME_QtyOrdered, qtyOrdered);
					row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_GroupCompensation_Product_Category_ID)
							.ifPresent(categoryIdentifier -> orderLineQueryBuilder.addEqualsFilter(
									I_C_OrderLine.COLUMNNAME_GroupCompensation_Product_Category_ID,
									categoryIdentifier.isNullPlaceholder() ? null : productCategoryTable.getId(categoryIdentifier)));
					row.getAsOptionalBigDecimal(I_C_OrderLine.COLUMNNAME_GroupCompensationPercentage)
							.ifPresent(percentage -> orderLineQueryBuilder.addEqualsFilter(I_C_OrderLine.COLUMNNAME_GroupCompensationPercentage, percentage));
					row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_Project_ID)
							.ifPresent(projectIdentifier -> orderLineQueryBuilder.addEqualsFilter(
									I_C_OrderLine.COLUMNNAME_C_Project_ID,
									projectIdentifier.isNullPlaceholder() ? null : projectTable.getId(projectIdentifier)));
					final I_C_OrderLine orderLineRecord = orderLineQueryBuilder
							.create()
							.firstOnlyNotNull(I_C_OrderLine.class);

					validateOrderLine(orderLineRecord, row);

					restTestContext.setIntVariableFromRow(row, orderLineRecord::getC_OrderLine_ID);

					row.getAsOptionalIdentifier()
							.ifPresent(identifier -> orderLineTable.putOrReplaceIfSameId(identifier, orderLineRecord));
				});
	}

	/**
	 * Asserts columns of order lines registered under an identifier earlier. Optional columns are handled by {@code validateOrderLine};
	 * {@code OPT.Description} asserts the exact description, a blank cell meaning the line has no description.
	 * <pre>
	 * And validate C_OrderLine:
	 *   | C_OrderLine_ID | OPT.Description |
	 *   | ol_discount    | 3% Bonus Ware   |
	 * </pre>
	 */
	@And("validate C_OrderLine:")
	public void validate_C_OrderLine(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID)
				.forEach(row -> {
					final I_C_OrderLine orderLine = orderLineTable.get(row.getAsIdentifier());
					InterfaceWrapperHelper.refresh(orderLine);
					validateOrderLine(orderLine, row);

				});
	}

	/**
	 * Asserts that a {@code C_OrderLine} still points to the exact same {@code M_AttributeSetInstance} row
	 * it was assigned (identity, not just equal attribute values).
	 * <p>
	 * Unlike {@code validate C_OrderLine:}'s {@code OPT.M_AttributeSetInstance_ID} column — which only compares
	 * the two ASIs' {@code AttributesKeys} (equal attribute *values*, e.g. an attribute-price-template ASI vs. the
	 * order line's own, distinct, DB row) — this step asserts id-equality: the line must NOT have been silently
	 * re-pointed to a cloned ASI row.
	 * <p>
	 * Required columns: {@code C_OrderLine_ID} (identifier-ref), {@code M_AttributeSetInstance_ID} (identifier-ref).
	 *
	 * @cucumber.example
	 * <pre>
	 * Then validate C_OrderLine keeps its own M_AttributeSetInstance:
	 *   | C_OrderLine_ID | M_AttributeSetInstance_ID |
	 *   | orderLine      | asi                       |
	 * </pre>
	 */
	@And("validate C_OrderLine keeps its own M_AttributeSetInstance:")
	public void validate_C_OrderLine_keeps_own_M_AttributeSetInstance(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID)
				.forEach(row -> {
					final I_C_OrderLine orderLine = orderLineTable.get(row.getAsIdentifier());
					InterfaceWrapperHelper.refresh(orderLine);

					final StepDefDataIdentifier attributeSetInstanceIdentifier = row.getAsIdentifier(COLUMNNAME_M_AttributeSetInstance_ID);
					final I_M_AttributeSetInstance expectedASI = attributeSetInstanceTable.get(attributeSetInstanceIdentifier);

					assertThat(orderLine.getM_AttributeSetInstance_ID())
							.as("M_AttributeSetInstance_ID for C_OrderLine Identifier=%s must not have been cloned", row.getAsIdentifier().getAsString())
							.isEqualTo(expectedASI.getM_AttributeSetInstance_ID());
				});
	}

	/**
	 * Polling variant of {@code validate C_OrderLine:} — retries the same assertion loop until it
	 * passes or {@code maxWaitSec} elapses. Useful when an async listener (e.g.
	 * {@code UpdateSalesOrderFromPurchaseOrderProjectListener}) needs time to push a value onto the
	 * SO line after the originating PO completes.
	 * <p>
	 * Example:
	 * <pre>
	 * And after not more than 30s, validate C_OrderLine:
	 *   | C_OrderLine_ID | C_Project_ID |
	 *   | sol_dw4_1      | proj1        |
	 * </pre>
	 */
	@And("^after not more than (.*)s, validate C_OrderLine:$")
	public void validate_C_OrderLine_polling(final int maxWaitSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final long deadline = System.currentTimeMillis() + (long) maxWaitSec * 1000L;
		while (true)
		{
			try
			{
				validate_C_OrderLine(dataTable);
				return;
			}
			catch (final AssertionError e)
			{
				if (System.currentTimeMillis() >= deadline)
				{
					throw new AssertionError("Polling validate C_OrderLine still failing after " + maxWaitSec + "s. "
							+ "Last assertion failure: " + e.getMessage(), e);
				}
				Thread.sleep(1000L);
			}
		}
	}

	/**
	 * Updates previously registered order lines, applying every value column that is present.
	 *
	 * <p>By default the save runs as a background write, i.e. the way an automatic writer such as the
	 * invoicing run saves a line. With {@code AsUIAction=Y} the line is saved as a user edit in the WebUI.</p>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_OrderLine_ID} — required, identifier of the line to update</li>
	 *     <li>{@code C_Flatrate_Term_ID}, {@code QtyEntered}, {@code M_HU_PI_Item_Product_ID},
	 *         {@code M_AttributeSetInstance_ID}, {@code QtyOrdered}, {@code C_Project_ID}, {@code Description},
	 *         {@code IsAllowSeparateInvoicing} — optional,
	 *         each is applied only when the column is present</li>
	 *     <li>{@code AsUIAction} — optional, defaults to {@code N}</li>
	 *   </ul>
	 * @cucumber.example
	 * <pre>
	 * And update C_OrderLine:
	 *   | C_OrderLine_ID.Identifier | OPT.QtyEntered |
	 *   | ol_1                      | 50             |
	 * </pre>
	 */
	@And("update C_OrderLine:")
	public void update_C_OrderLine(@NonNull final DataTable dataTable)
	{
		dataTable.asMaps().forEach(row -> updateOrderLine(row, DataTableRow.singleRow(row).getAsOptionalBoolean("AsUIAction").orElseFalse()));
	}

	/**
	 * Same as {@code update C_OrderLine:}, but the save is expected to be rejected.
	 *
	 * <p>With {@code AsUIAction} the record is flagged as a manual user action before it is saved, the
	 * way the WebUI's save handler does it — that is what makes a model interceptor apply a policy it
	 * enforces for user edits only.</p>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_OrderLine_ID} — required, identifier of the line to update</li>
	 *     <li>the value columns of {@code update C_OrderLine:} — optional</li>
	 *     <li>{@code ErrorCode} — optional, the expected error code of the thrown exception</li>
	 *     <li>{@code ErrorMessage} — optional, an expected substring of the exception message;
	 *         at least one of {@code ErrorCode} / {@code ErrorMessage} has to be given</li>
	 *     <li>{@code AsUIAction} — optional, defaults to {@code N}</li>
	 *   </ul>
	 * @cucumber.example
	 * <pre>
	 * And update C_OrderLine expecting error:
	 *   | C_OrderLine_ID.Identifier | OPT.C_Project_ID.Identifier | OPT.AsUIAction | OPT.ErrorCode        |
	 *   | ol_1                      | project_2                   | Y              | ORDER_RECEIPT_EXISTS |
	 * </pre>
	 */
	@And("update C_OrderLine expecting error:")
	public void update_C_OrderLine_expectingError(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> rowMaps = dataTable.asMaps();
		if (rowMaps.size() > 1)
		{
			throw new IllegalArgumentException("Multiple rows are not supported!");
		}
		final Map<String, String> rowMap = rowMaps.get(0);
		final DataTableRow row = DataTableRow.singleRow(rowMap);

		final String expectedErrorCode = row.getAsOptionalString("ErrorCode").orElse(null);
		final String expectedMessagePart = row.getAsOptionalString("ErrorMessage").orElse(null);
		if (Check.isBlank(expectedErrorCode) && Check.isBlank(expectedMessagePart))
		{
			throw new IllegalArgumentException("Either ErrorCode or ErrorMessage has to be given!");
		}

		try
		{
			updateOrderLine(rowMap, row.getAsOptionalBoolean("AsUIAction").orElseFalse());

			Assertions.fail("An Exception should have been thrown !");
		}
		catch (final AdempiereException exception)
		{
			if (Check.isNotBlank(expectedErrorCode))
			{
				assertThat(exception.getErrorCode()).isEqualTo(expectedErrorCode);
			}
			if (Check.isNotBlank(expectedMessagePart))
			{
				assertThat(exception.getMessage()).contains(expectedMessagePart);
			}
		}
	}

	/**
	 * Sets {@code C_OrderLine.C_Project_ID} with a plain SQL {@code UPDATE}, so no model interceptor runs.
	 *
	 * <p>Use it to build the state that a missed interceptor push leaves behind: the order line has its new
	 * project, but the push to the line's invoice candidates never happened. In production this happens when
	 * the push runs before the invoice candidate is committed. Afterwards the cached order line is reset, the way
	 * a regular save would do it.</p>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_OrderLine_ID} — required, identifier of the line to update</li>
	 *     <li>{@code C_Project_ID} — required, identifier of the project; {@code null} clears it</li>
	 *   </ul>
	 * @cucumber.example
	 * <pre>
	 * And update C_OrderLine.C_Project_ID in the DB, bypassing model interceptors:
	 *   | C_OrderLine_ID | C_Project_ID |
	 *   | ol_1           | project_1    |
	 * </pre>
	 */
	@And("update C_OrderLine.C_Project_ID in the DB, bypassing model interceptors:")
	public void update_C_OrderLine_projectId_bypassingInterceptors(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_OrderLine orderLine = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID).lookupNotNullIn(orderLineTable);
			final ProjectId projectId = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_Project_ID).lookupIdIn(projectTable);

			DB.executeUpdateAndThrowExceptionOnFail(
					"UPDATE C_OrderLine SET C_Project_ID=? WHERE C_OrderLine_ID=?",
					new Object[] { projectId != null ? projectId.getRepoId() : null, orderLine.getC_OrderLine_ID() },
					ITrx.TRXNAME_None);

			CacheMgt.get().reset(I_C_OrderLine.Table_Name, orderLine.getC_OrderLine_ID());
			InterfaceWrapperHelper.refresh(orderLine);
		});
	}

	private void updateOrderLine(@NonNull final Map<String, String> row, final boolean asUIAction)
	{
		final String olIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_OrderLine.COLUMNNAME_C_OrderLine_ID + "." + TABLECOLUMN_IDENTIFIER);
		final de.metas.handlingunits.model.I_C_OrderLine orderLine = InterfaceWrapperHelper.create(orderLineTable.get(olIdentifier), de.metas.handlingunits.model.I_C_OrderLine.class);
		// the registered record may predate changes made by the system since (e.g. a compensation group dropped on reactivation)
		InterfaceWrapperHelper.refresh(orderLine);

		final String contractIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_Flatrate_Term_ID + "." + TABLECOLUMN_IDENTIFIER);

		if (Check.isNotBlank(contractIdentifier))
		{
			final I_C_Flatrate_Term contract = contractTable.get(contractIdentifier);

			orderLine.setC_Flatrate_Term_ID(contract.getC_Flatrate_Term_ID());
		}

		final BigDecimal updatedQtyEntered = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyEntered);
		if (updatedQtyEntered != null)
		{
			orderLine.setQtyEntered(updatedQtyEntered);
		}

		final String piItemProductIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + de.metas.handlingunits.model.I_C_OrderLine.COLUMNNAME_M_HU_PI_Item_Product_ID);
		if (Check.isNotBlank(piItemProductIdentifier))
		{
			final Integer piItemProductId = huPiItemProductTable.getOptional(piItemProductIdentifier)
					.map(I_M_HU_PI_Item_Product::getM_HU_PI_Item_Product_ID)
					.orElseGet(() -> Integer.parseInt(piItemProductIdentifier));

			orderLine.setM_HU_PI_Item_Product_ID(piItemProductId);
		}

		final String attributeSetInstanceIdentifier = DataTableUtil.extractNullableStringForColumnName(row, "OPT." + COLUMNNAME_M_AttributeSetInstance_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
		if (de.metas.util.Check.isNotBlank(attributeSetInstanceIdentifier))
		{
			final String asiIdentifierValue = DataTableUtil.nullToken2Null(attributeSetInstanceIdentifier);
			if (asiIdentifierValue == null)
			{
				orderLine.setM_AttributeSetInstance_ID(-1);
			}
			else
			{
				final I_M_AttributeSetInstance attributeSetInstance = attributeSetInstanceTable.get(attributeSetInstanceIdentifier);
				assertThat(attributeSetInstance).isNotNull();

				orderLine.setM_AttributeSetInstance_ID(attributeSetInstance.getM_AttributeSetInstance_ID());
			}
		}

		final BigDecimal updatedQtyOrdered = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyOrdered);
		if (updatedQtyOrdered != null)
		{
			orderLine.setQtyOrdered(updatedQtyOrdered);
		}

		final String asiIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_M_AttributeSetInstance_ID + "." + TABLECOLUMN_IDENTIFIER);

		if (Check.isNotBlank(asiIdentifier))
		{
			final Integer asiId = attributeSetInstanceTable.getOptional(asiIdentifier)
					.map(I_M_AttributeSetInstance::getM_AttributeSetInstance_ID)
					.orElseGet(() -> Integer.parseInt(asiIdentifier));

			orderLine.setM_AttributeSetInstance_ID(asiId);
		}

		DataTableRow.singleRow(row)
				.getAsOptionalBoolean(I_C_OrderLine.COLUMNNAME_IsAllowSeparateInvoicing)
				.ifPresent(orderLine::setIsAllowSeparateInvoicing);

		final String projectIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_Project_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(projectIdentifier))
		{
			final I_C_Project project = projectTable.get(projectIdentifier);
			orderLine.setC_Project_ID(project.getC_Project_ID());
		}

		final String description = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_Description);
		if (description != null)
		{
			orderLine.setDescription(description);
		}

		if (asUIAction)
		{
			InterfaceWrapperHelperUtils.set_ManualUserAction(orderLine);
		}
		try
		{
			saveRecord(orderLine);
		}
		finally
		{
			// also on a failed save: the flag lives on the cached PO and would leak into later, non-UI saves
			if (asUIAction)
			{
				InterfaceWrapperHelperUtils.unset_ManualUserAction(orderLine);
			}
		}

		orderLineTable.putOrReplace(olIdentifier, orderLine);
	}

	@And("^delete C_OrderLine identified by (.*), but keep its id into identifierIds table$")
	public void delete_orderLine(@NonNull final String orderLineIdentifier)
	{
		final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
		identifierIdsTable.put(orderLineIdentifier, orderLine.getC_OrderLine_ID());
		InterfaceWrapperHelper.delete(orderLine);
	}

	@And("load C_Order from C_OrderLine")
	public void loadC_Order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
						.forEach(this::loadC_Order);

	}

	private void loadC_Order(@NonNull final DataTableRow row)
	{
		final I_C_OrderLine orderLine = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID).lookupNotNullIn(orderLineTable);

		final I_C_Order orderRecord = InterfaceWrapperHelper.load(orderLine.getC_Order_ID(), I_C_Order.class);
		assertThat(orderRecord).isNotNull();

		orderTable.putOrReplace(row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID), orderRecord);
	}

	/**
	 * Loads all {@link I_C_OrderLine} records that belong to the given order and registers each one
	 * in {@link C_OrderLine_StepDefData} under the provided {@code C_OrderLine_ID.Identifier} value.
	 * Useful when the order lines were auto-created (e.g. auto-PO from a dropship SO) and were not
	 * explicitly set up in the feature file.
	 *
	 * <p>Each DataTable row must supply:</p>
	 * <ul>
	 *   <li>{@code C_Order_ID} (required) — identifier of the order whose lines to load
	 *       (must have been registered previously in {@link C_Order_StepDefData})</li>
	 *   <li>{@code C_OrderLine_ID} (required) — identifier under which the <em>first matching</em> line
	 *       will be registered; when {@code M_Product_ID} is also provided only lines for that product
	 *       are considered, otherwise the first line of the order is used</li>
	 *   <li>{@code M_Product_ID} (optional) — restricts the search to lines with this product</li>
	 * </ul>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_Order_ID} — required, references a previously registered order</li>
	 *     <li>{@code C_OrderLine_ID} — required, identifier under which the loaded line is registered</li>
	 *     <li>{@code M_Product_ID} — optional, filter by product</li>
	 *   </ul>
	 * @cucumber.example
	 * <pre>
	 * And load C_OrderLines from C_Order:
	 *   | C_Order_ID | C_OrderLine_ID | OPT.M_Product_ID |
	 *   | po_dw9     | pol_dw9_1      | product_dw       |
	 * </pre>
	 */
	@And("load C_OrderLines from C_Order:")
	public void loadC_OrderLinesFromC_Order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID)
				.forEach(this::loadC_OrderLineFromC_Order);
	}

	private void loadC_OrderLineFromC_Order(@NonNull final DataTableRow row)
	{
		final I_C_Order order = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID).lookupNotNullIn(orderTable);

		final IQueryBuilder<I_C_OrderLine> queryBuilder = queryBL.createQueryBuilderOutOfTrx(I_C_OrderLine.class)
				.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, order.getC_Order_ID());

		row.getAsOptionalIdentifier(COLUMNNAME_M_Product_ID)
				.ifPresent(productIdentifier -> {
					final ProductId productId = productTable.getIdOptional(productIdentifier)
							.orElseGet(() -> productIdentifier.getAsId(ProductId.class));
					queryBuilder.addEqualsFilter(COLUMNNAME_M_Product_ID, productId.getRepoId());
				});

		final List<I_C_OrderLine> lines = queryBuilder.create().list(I_C_OrderLine.class);
		assertThat(lines).as("Expected at least one C_OrderLine for order %s", order.getC_Order_ID()).isNotEmpty();

		// Register the first matching line under the given identifier
		final I_C_OrderLine firstLine = lines.get(0);
		final StepDefDataIdentifier lineIdentifier = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID);
		orderLineTable.putOrReplace(lineIdentifier, firstLine);
	}

	/**
	 * Loads the purchase order line that is allocated to a sales order line (via {@code C_PO_OrderLine_Alloc},
	 * e.g. created by the drop-ship purchase order generation) and registers it under the given identifier.
	 * Fails unless exactly one active allocation exists for the sales order line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_SO_OrderLine_ID} — required, references a previously registered sales order line</li>
	 *     <li>{@code C_PO_OrderLine_ID} — required, identifier under which the allocated purchase order line is registered</li>
	 *     <li>{@code C_Order_ID} — optional, references the purchase order the loaded line must belong to</li>
	 *   </ul>
	 * @cucumber.depends StepDefData: C_OrderLine_StepDefData, C_Order_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And load C_OrderLines allocated to sales order lines:
	 *   | C_SO_OrderLine_ID | C_PO_OrderLine_ID | OPT.C_Order_ID |
	 *   | sol_1             | pol_1             | po_1           |
	 * </pre>
	 */
	@And("load C_OrderLines allocated to sales order lines:")
	public void loadC_OrderLinesAllocatedToSalesOrderLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_PO_OrderLine_Alloc.COLUMNNAME_C_PO_OrderLine_ID)
				.forEach(this::loadPurchaseOrderLineAllocatedToSalesOrderLine);
	}

	private void loadPurchaseOrderLineAllocatedToSalesOrderLine(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier salesOrderLineIdentifier = row.getAsIdentifier(I_C_PO_OrderLine_Alloc.COLUMNNAME_C_SO_OrderLine_ID);
		final I_C_OrderLine salesOrderLine = salesOrderLineIdentifier.lookupNotNullIn(orderLineTable);

		final List<I_C_PO_OrderLine_Alloc> allocs = queryBL.createQueryBuilderOutOfTrx(I_C_PO_OrderLine_Alloc.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_PO_OrderLine_Alloc.COLUMNNAME_C_SO_OrderLine_ID, salesOrderLine.getC_OrderLine_ID())
				.create()
				.list(I_C_PO_OrderLine_Alloc.class);
		assertThat(allocs)
				.as("Expected exactly one active C_PO_OrderLine_Alloc for sales order line %s (C_OrderLine_ID=%s) but found %s",
						salesOrderLineIdentifier.getAsString(), salesOrderLine.getC_OrderLine_ID(), allocs.size())
				.hasSize(1);

		final I_C_OrderLine purchaseOrderLine = orderDAO.getOrderLineById(OrderLineId.ofRepoId(allocs.get(0).getC_PO_OrderLine_ID()));

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.ifPresent(purchaseOrderIdentifier -> {
					final I_C_Order purchaseOrder = purchaseOrderIdentifier.lookupNotNullIn(orderTable);
					assertThat(purchaseOrderLine.getC_Order_ID())
							.as("C_Order_ID of the purchase order line allocated to sales order line %s", salesOrderLineIdentifier.getAsString())
							.isEqualTo(purchaseOrder.getC_Order_ID());
				});

		orderLineTable.putOrReplace(row.getAsIdentifier(I_C_PO_OrderLine_Alloc.COLUMNNAME_C_PO_OrderLine_ID), purchaseOrderLine);
	}

	@Given("metasfresh contains C_OrderLine expecting error:")
	public void metasfresh_contains_c_order_lines_expecting_error(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		if (tableRows.size() > 1)
		{
			throw new IllegalArgumentException("Multiple rows are not supported!");
		}

		try
		{
			metasfresh_contains_c_order_lines(dataTable);

			Assertions.fail("An Exception should have been thrown !");
		}
		catch (final AdempiereException exception)
		{
			final String errorCode = DataTableUtil.extractStringOrNullForColumnName(tableRows.get(0), "ErrorCode");

			assertThat(exception.getErrorCode()).isEqualTo(errorCode);
		}
	}

	/** {@code expected} is a number, or the literal {@code null} / {@code -} for "no value". */
	private static void assertNullableBigDecimal(
			@NonNull final SoftAssertions softly,
			@Nullable final BigDecimal actual,
			@NonNull final String expected,
			@NonNull final String columnName,
			@NonNull final String identifierStr)
	{
		if ("null".equals(expected) || "-".equals(expected))
		{
			softly.assertThat(actual).as("%s for Identifier=%s (expected: null)", columnName, identifierStr).isNull();
		}
		else
		{
			softly.assertThat(actual).as("%s for Identifier=%s", columnName, identifierStr).isEqualByComparingTo(expected);
		}
	}

	/**
	 * Validates a single {@link I_C_OrderLine} record against expected values from the DataTable row.
	 * Called per row by {@link #validate_created_order_lines(DataTable)}.
	 *
	 * <p>Supported DataTable columns (all optional unless noted):</p>
	 * <ul>
	 *   <li>{@code C_OrderLine_ID} — required identifier; must have been registered in {@link C_OrderLine_StepDefData}</li>
	 *   <li>{@code C_Order_ID} — optional identifier; validates that the line belongs to this order</li>
	 *   <li>{@code M_Product_ID} — optional identifier; resolved via M_Product_StepDefData</li>
	 *   <li>{@code QtyOrdered} — optional BigDecimal</li>
	 *   <li>{@code qtydelivered} — optional BigDecimal; maps to {@code QtyDelivered}</li>
	 *   <li>{@code qtyinvoiced} — optional BigDecimal; maps to {@code QtyInvoiced}</li>
	 *   <li>{@code price} — optional BigDecimal; maps to {@code PriceEntered}</li>
	 *   <li>{@code LineNetAmt} — optional BigDecimal</li>
	 *   <li>{@code GroupCompensationBaseAmt} — optional BigDecimal; the base a compensation line's percentage is applied to</li>
	 *   <li>{@code discount} — optional BigDecimal</li>
	 *   <li>{@code currencyCode} — optional ISO-4217 code</li>
	 *   <li>{@code processed} — optional boolean</li>
	 *   <li>{@code OPT.M_Warehouse_ID.Identifier} — optional identifier; resolved via {@link de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData};
	 *       when absent the warehouse is not validated</li>
	 *   <li>(plus further optional columns: C_UOM_BPartner_ID.X12DE355, IsManualPrice, BPartner_QtyItemCapacity,
	 *       QtyEnteredInBPartnerUOM, C_UOM_ID.X12DE355, QtyItemCapacity, DateOrdered, C_TaxCategory_ID,
	 *       C_BPartner_Vendor_ID, C_Flatrate_Conditions_ID, Price_UOM_ID.X12DE355, ProductDescription,
	 *       M_AttributeSetInstance_ID, ATT.*, M_HU_PI_Item_Product_ID, QtyEnteredTU, QtyReserved,
	 *       C_Tax_ID, ExternalId, C_Project_ID, Line (the C_OrderLine.Line number), GroupCompensationCalibrationFactor,
	 *       GroupCompensationQtyEnteredUncalibrated and C_CompensationGroup_CalibrationRule_ID — each also accepts
	 *       the literal {@code null} to assert an empty value — and GroupCompensation_Product_Category_ID
	 *       (identifier-ref to an M_Product_Category; {@code null} asserts none))</li>
	 * </ul>
	 *
	 * @cucumber.example
	 * <pre>
	 * And validate the created order lines:
	 *   | C_OrderLine_ID     | C_Order_ID   | M_Product_ID   | QtyOrdered | qtydelivered | qtyinvoiced | price | discount | currencyCode | processed | OPT.M_Warehouse_ID.Identifier |
	 *   | orderLine_S30235_1 | order_S30235 | product_S30235 | 1          | 0            | 0           | 10    | 0        | EUR          | true      | pickingWH                     |
	 * </pre>
	 */
	private void validateOrderLine(@NonNull final I_C_OrderLine orderLine, @NonNull final DataTableRow row)
	{
		final String identifierStr = row.getAsIdentifier().getAsString();
		final SoftAssertions softly = new SoftAssertions();

		final String uomBPartner355Code = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_UOM_BPartner_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(uomBPartner355Code))
		{
			final UomId bPartnerUOMId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(uomBPartner355Code));
			softly.assertThat(orderLine.getC_UOM_BPartner_ID()).isEqualTo(bPartnerUOMId.getRepoId());
		}

		final String isManualPriceStr = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_IsManualPrice);
		if (Check.isNotBlank(isManualPriceStr))
		{
			final boolean isManualPrice = StringUtils.toBoolean(isManualPriceStr);
			softly.assertThat(orderLine.isManualPrice()).isEqualTo(isManualPrice);
		}

		row.getAsOptionalBoolean(I_C_OrderLine.COLUMNNAME_IsGroupCompensationLine)
				.ifPresent(isGroupCompensationLine -> softly.assertThat(orderLine.isGroupCompensationLine()).as("IsGroupCompensationLine").isEqualTo(isGroupCompensationLine));

		row.getAsOptionalBigDecimal(I_C_OrderLine.COLUMNNAME_GroupCompensationPercentage)
				.ifPresent(groupCompensationPercentage -> softly.assertThat(orderLine.getGroupCompensationPercentage()).as("GroupCompensationPercentage").isEqualByComparingTo(groupCompensationPercentage));

		row.getAsOptionalBigDecimal(I_C_OrderLine.COLUMNNAME_GroupCompensationBaseAmt)
				.ifPresent(groupCompensationBaseAmt -> softly.assertThat(orderLine.getGroupCompensationBaseAmt()).as("GroupCompensationBaseAmt").isEqualByComparingTo(groupCompensationBaseAmt));

		row.getAsOptionalBigDecimal(I_C_OrderLine.COLUMNNAME_LineNetAmt)
				.ifPresent(lineNetAmt -> softly.assertThat(orderLine.getLineNetAmt()).as("LineNetAmt").isEqualByComparingTo(lineNetAmt));

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_GroupCompensation_Product_Category_ID)
				.ifPresent(categoryIdentifier -> softly.assertThat(orderLine.getGroupCompensation_Product_Category_ID())
						.as("GroupCompensation_Product_Category_ID")
						.isEqualTo(categoryIdentifier.isNullPlaceholder() ? 0 : productCategoryTable.getId(categoryIdentifier).getRepoId()));

		// the column being present is the trigger: a blank cell asserts that the line has no description
		if (row.asMap().containsKey("OPT." + I_C_OrderLine.COLUMNNAME_Description))
		{
			softly.assertThat(StringUtils.trimBlankToNull(orderLine.getDescription()))
					.as("Description for C_OrderLine Identifier=%s", identifierStr)
					.isEqualTo(StringUtils.trimBlankToNull(row.getAsOptionalString(I_C_OrderLine.COLUMNNAME_Description).orElse(null)));
		}

		final String bPartnerQtyItemCapacity = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_BPartner_QtyItemCapacity);
		if (Check.isNotBlank(bPartnerQtyItemCapacity))
		{
			softly.assertThat(orderLine.getBPartner_QtyItemCapacity()).isEqualByComparingTo(bPartnerQtyItemCapacity);
		}

		final BigDecimal qtyEnteredInBPartnerUOM = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyEnteredInBPartnerUOM);
		if (qtyEnteredInBPartnerUOM != null)
		{
			softly.assertThat(orderLine.getQtyEnteredInBPartnerUOM()).isEqualByComparingTo(qtyEnteredInBPartnerUOM);
		}

		final BigDecimal qtyEntered = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyEntered);
		if (qtyEntered != null)
		{
			softly.assertThat(orderLine.getQtyEntered()).isEqualByComparingTo(qtyEntered);
		}

		final String uomCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());

		if (Check.isNotBlank(uomCode))
		{
			final UomId uomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(uomCode));
			softly.assertThat(orderLine.getC_UOM_ID()).isEqualTo(uomId.getRepoId());
		}

		final BigDecimal qtyItemCapacity = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyItemCapacity);

		if (qtyItemCapacity != null)
		{
			softly.assertThat(orderLine.getQtyItemCapacity()).isEqualByComparingTo(qtyItemCapacity);
		}

		row.getAsOptionalLocalDateTimestamp(I_C_OrderLine.COLUMNNAME_DateOrdered)
				.ifPresent(dateOrdered -> softly.assertThat(orderLine.getDateOrdered()).as(COLUMNNAME_DateOrdered).isEqualTo(dateOrdered));

		row.getAsOptionalLocalDate(I_C_OrderLine.COLUMNNAME_DatePromised)
				.ifPresent(datePromised -> {
					final ZoneId zoneId = orgDAO.getTimeZone(OrgId.ofRepoId(orderLine.getAD_Org_ID()));
					softly.assertThat(TimeUtil.asLocalDate(orderLine.getDatePromised(), zoneId)).as(I_C_OrderLine.COLUMNNAME_DatePromised).isEqualTo(datePromised);
				});

		// per-line picking-date override (null => derived from the delivery date)
		row.getAsOptionalLocalDate(I_C_OrderLine.COLUMNNAME_PreparationDate)
				.ifPresent(preparationDate -> {
					final ZoneId zoneId = orgDAO.getTimeZone(OrgId.ofRepoId(orderLine.getAD_Org_ID()));
					softly.assertThat(TimeUtil.asLocalDate(orderLine.getPreparationDate(), zoneId)).as(I_C_OrderLine.COLUMNNAME_PreparationDate).isEqualTo(preparationDate);
				});

		final Optional<StepDefDataIdentifier> taxCategoryIdentifier = row.getAsOptionalIdentifier(COLUMNNAME_C_TaxCategory_ID);
		if (taxCategoryIdentifier.isPresent())
		{
			final Integer taxCategoryId = taxCategoryIdentifier.flatMap(taxCategoryTable::getOptional)
					.map(I_C_TaxCategory::getC_TaxCategory_ID)
					.orElseGet(() -> taxCategoryIdentifier.map(StepDefDataIdentifier::getAsInt).orElse(null));
			softly.assertThat(orderLine.getC_TaxCategory_ID()).as("C_TaxCategory_ID").isEqualTo(taxCategoryId);
		}

		row.getAsOptionalInt(I_C_OrderLine.COLUMNNAME_Line)
				.ifPresent(expectedLine -> softly.assertThat(orderLine.getLine()).as("Line for Identifier=%s", identifierStr).isEqualTo(expectedLine));

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_ID)
				.ifPresent(orderIdentifier -> softly.assertThat(orderLine.getC_Order_ID()).as("C_Order_ID").isEqualTo(orderTable.get(orderIdentifier).getC_Order_ID()));

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_BPartner_Vendor_ID)
				.map(partnerTable::getId)
				.ifPresent(vendorBPartnerId -> softly.assertThat(orderLine.getC_BPartner_Vendor_ID())
						.as("C_BPartner_Vendor_ID for Identifier=%s", identifierStr)
						.isEqualTo(vendorBPartnerId.getRepoId()));

		row.getAsOptionalString(I_C_OrderLine.COLUMNNAME_GroupCompensationCalibrationFactor)
				.ifPresent(expected -> assertNullableBigDecimal(softly, InterfaceWrapperHelper.<BigDecimal>getValueOrNull(orderLine, I_C_OrderLine.COLUMNNAME_GroupCompensationCalibrationFactor), expected, "GroupCompensationCalibrationFactor", identifierStr));

		row.getAsOptionalString(I_C_OrderLine.COLUMNNAME_GroupCompensationQtyEnteredUncalibrated)
				.ifPresent(expected -> assertNullableBigDecimal(softly, InterfaceWrapperHelper.<BigDecimal>getValueOrNull(orderLine, I_C_OrderLine.COLUMNNAME_GroupCompensationQtyEnteredUncalibrated), expected, "GroupCompensationQtyEnteredUncalibrated", identifierStr));

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_CompensationGroup_CalibrationRule_ID)
				.ifPresent(ruleIdentifier -> {
					if (ruleIdentifier.isNullPlaceholder())
					{
						softly.assertThat(orderLine.getC_CompensationGroup_CalibrationRule_ID())
								.as("C_CompensationGroup_CalibrationRule_ID for Identifier=%s (expected: no rule)", identifierStr)
								.isLessThanOrEqualTo(0);
					}
					else
					{
						softly.assertThat(orderLine.getC_CompensationGroup_CalibrationRule_ID())
								.as("C_CompensationGroup_CalibrationRule_ID for Identifier=%s", identifierStr)
								.isEqualTo(ruleIdentifier.lookupNotNullIn(calibrationRuleTable).getC_CompensationGroup_CalibrationRule_ID());
					}
				});

		row.getAsOptionalBigDecimal("qtydelivered")
				.ifPresent(qtyDelivered -> softly.assertThat(orderLine.getQtyDelivered()).as("QtyDelivered").isEqualByComparingTo(qtyDelivered));

		row.getAsOptionalBigDecimal("price")
				.ifPresent(price -> softly.assertThat(orderLine.getPriceEntered()).as("PriceEntered").isEqualByComparingTo(price));

		row.getAsOptionalBigDecimal("discount")
				.ifPresent(discount -> softly.assertThat(orderLine.getDiscount()).as("Discount").isEqualByComparingTo(discount));

		row.getAsOptionalBoolean("processed")
				.ifPresent(processed -> softly.assertThat(orderLine.isProcessed()).as("Processed").isEqualTo(processed));

		row.getAsOptionalIdentifier(I_C_OLCand.COLUMNNAME_M_Product_ID)
				.map(productIdentifier -> productTable.getIdOptional(productIdentifier)
						.orElseGet(() -> productIdentifier.getAsId(ProductId.class)))
				.ifPresent(productId -> softly.assertThat(orderLine.getM_Product_ID()).as("M_Product_ID").isEqualTo(productId.getRepoId()));

		row.getAsOptionalBigDecimal(I_C_OrderLine.COLUMNNAME_QtyOrdered)
				.ifPresent(qtyOrdered -> softly.assertThat(orderLine.getQtyOrdered()).as("QtyOrdered").isEqualByComparingTo(qtyOrdered));

		row.getAsOptionalBigDecimal("qtyinvoiced")
				.ifPresent(qtyInvoiced -> softly.assertThat(orderLine.getQtyInvoiced()).as("QtyInvoiced").isEqualByComparingTo(qtyInvoiced));

		row.getAsOptionalString("currencyCode")
				.map(CurrencyCode::ofThreeLetterCode)
				.ifPresent(currencyCode -> {
					final Currency currency = currencyDAO.getByCurrencyCode(currencyCode);
					softly.assertThat(orderLine.getC_Currency_ID()).isEqualTo(currency.getId().getRepoId());
				});

		final String flatrateConditionsIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_Flatrate_Conditions_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(flatrateConditionsIdentifier))
		{
			final I_C_Flatrate_Conditions flatrateConditions = flatrateConditionsTable.get(flatrateConditionsIdentifier);
			softly.assertThat(orderLine.getC_Flatrate_Conditions_ID()).isEqualTo(flatrateConditions.getC_Flatrate_Conditions_ID());
		}

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_C_Order_CompensationGroup_ID)
				.ifPresent(compGroupIdentifier -> {
					if (compGroupIdentifier.isNullPlaceholder())
					{
						// explicit "null" marker: asserts the line is NOT in any compensation group
						softly.assertThat(orderLine.getC_Order_CompensationGroup_ID())
								.as("C_Order_CompensationGroup_ID for Identifier=%s (expected: ungrouped)", identifierStr)
								.isLessThanOrEqualTo(0);
						return;
					}

					final I_C_Order_CompensationGroup compGroup = compGroupTable.get(compGroupIdentifier);
					softly.assertThat(orderLine.getC_Order_CompensationGroup_ID())
							.as("C_Order_CompensationGroup_ID for Identifier=%s", identifierStr)
							.isEqualTo(compGroup.getC_Order_CompensationGroup_ID());
				});

		// asserts the C_Flatrate_Term_ID of the order line's OWN compensation group, resolved via the order line
		// itself (not via compGroupTable) — an auto-created (e.g. contract-triggered) group is never registered
		// under its own identifier, so this is the only way to assert it carries the expected term
		row.getAsOptionalIdentifier(I_C_Order_CompensationGroup.COLUMNNAME_C_Flatrate_Term_ID)
				.ifPresent(termIdentifier -> {
					final I_C_Flatrate_Term expectedTerm = contractTable.get(termIdentifier);
					softly.assertThat(orderLine.getC_Order_CompensationGroup_ID())
							.as("C_Order_CompensationGroup_ID for Identifier=%s (needed to assert its C_Flatrate_Term_ID)", identifierStr)
							.isGreaterThan(0);
					final I_C_Order_CompensationGroup compGroup = InterfaceWrapperHelper.load(orderLine.getC_Order_CompensationGroup_ID(), I_C_Order_CompensationGroup.class);
					softly.assertThat(compGroup.getC_Flatrate_Term_ID())
							.as("C_Flatrate_Term_ID of the compensation group of Identifier=%s", identifierStr)
							.isEqualTo(expectedTerm.getC_Flatrate_Term_ID());
				});

		final String x12de355StockCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(x12de355StockCode))
		{
			final UomId stockUomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(x12de355StockCode));
			softly.assertThat(orderLine.getC_UOM_ID()).isEqualTo(stockUomId.getRepoId());
		}

		final String x12de355PriceCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_Price_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(x12de355PriceCode))
		{
			final UomId productPriceUomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(x12de355PriceCode));
			softly.assertThat(orderLine.getPrice_UOM_ID()).isEqualTo(productPriceUomId.getRepoId());
		}

		final String productDescription = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OLCand.COLUMNNAME_ProductDescription);
		if (de.metas.util.Check.isNotBlank(productDescription))
		{
			softly.assertThat(orderLine.getProductDescription()).isEqualTo(productDescription);
		}

		row.getAsOptionalIdentifier(COLUMNNAME_M_AttributeSetInstance_ID)
				.ifPresent(attributeSetInstanceIdentifier -> {
					final I_M_AttributeSetInstance expectedASI = attributeSetInstanceTable.get(attributeSetInstanceIdentifier);
					assertThat(expectedASI).isNotNull();

					final AttributesKey expectedASIKey = AttributesKeys
							.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(expectedASI.getM_AttributeSetInstance_ID()))
							.orElse(AttributesKey.NONE);

					final AttributesKey orderLineAttributesKeys = AttributesKeys
							.createAttributesKeyFromASIStorageAttributes(AttributeSetInstanceId.ofRepoId(orderLine.getM_AttributeSetInstance_ID()))
							.orElse(AttributesKey.NONE);

					softly.assertThat(orderLineAttributesKeys).isEqualTo(expectedASIKey);
				});

		row.getAsOptionalString(I_M_AttributeInstance.COLUMNNAME_M_Attribute_ID + ":" + I_M_AttributeInstance.Table_Name + "." + I_M_AttributeInstance.COLUMNNAME_Value)
				.ifPresent(asiValues -> {
					final AttributeSetInstanceId attributeSetInstanceId = AttributeSetInstanceId.ofRepoIdOrNone(orderLine.getM_AttributeSetInstance_ID());

					final String asiValuesParsed = resolveASIValueExpectationContextVars(orderLine, asiValues);

					Arrays.asList(asiValuesParsed.split(","))
							.forEach(expectation -> validateAttributeValue(softly, attributeSetInstanceId, AttributeIdentifierAndValue.parse(expectation)));
				});

		row.getColumnNames()
				.stream()
				.filter(columnName -> columnName.startsWith(COLUMNNAME_PREFIX_ATTRIBUTE))
				.forEach(columnName -> {
					final AttributeSetInstanceId attributeSetInstanceId = AttributeSetInstanceId.ofRepoIdOrNone(orderLine.getM_AttributeSetInstance_ID());
					final StepDefDataIdentifier attributeIdentifier = StepDefDataIdentifier.ofString(columnName.substring(COLUMNNAME_PREFIX_ATTRIBUTE.length()));
					@NonNull final String value = row.getAsString(columnName);
					final String valueResolved = resolveASIValueExpectationContextVars(orderLine, value);

					validateAttributeValue(softly, attributeSetInstanceId, AttributeIdentifierAndValue.of(attributeIdentifier, valueResolved));
				});

		final String huPiItemProductIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + de.metas.handlingunits.model.I_C_OrderLine.COLUMNNAME_M_HU_PI_Item_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(huPiItemProductIdentifier))
		{
			final I_M_HU_PI_Item_Product huPiItemProduct = huPiItemProductTable.get(huPiItemProductIdentifier);
			final de.metas.handlingunits.model.I_C_OrderLine orderLineHU = InterfaceWrapperHelper.load(orderLine.getC_OrderLine_ID(), de.metas.handlingunits.model.I_C_OrderLine.class);
			softly.assertThat(huPiItemProduct.getM_HU_PI_Item_Product_ID()).isEqualTo(orderLineHU.getM_HU_PI_Item_Product_ID());
		}

		row.getAsOptionalBigDecimal(de.metas.handlingunits.model.I_C_OrderLine.COLUMNNAME_QtyEnteredTU)
				.ifPresent(qtyEnteredTU -> {
					final de.metas.handlingunits.model.I_C_OrderLine orderLineHU = InterfaceWrapperHelper.load(orderLine.getC_OrderLine_ID(), de.metas.handlingunits.model.I_C_OrderLine.class);
					softly.assertThat(orderLineHU.getQtyEnteredTU()).as("QtyEnteredTU").isEqualByComparingTo(qtyEnteredTU);
				});

		final BigDecimal qtyReserved = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_QtyReserved);
		if (qtyReserved != null)
		{
			softly.assertThat(orderLine.getQtyReserved()).isEqualByComparingTo(qtyReserved);
		}

		final String taxIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_OrderLine.COLUMNNAME_C_Tax_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(taxIdentifier))
		{
			final TaxId taxId = taxTable.getId(taxIdentifier);
			softly.assertThat(orderLine.getC_Tax_ID()).isEqualTo(taxId.getRepoId());
		}

		row.getAsOptionalString(I_C_OrderLine.COLUMNNAME_ExternalId)
				.ifPresent(externalId -> softly.assertThat(orderLine.getExternalId()).isEqualTo(externalId));

		row.getAsOptionalBoolean(I_C_OrderLine.COLUMNNAME_IsWithoutCharge)
				.ifPresent(isWithoutCharge -> softly.assertThat(orderLine.isWithoutCharge()).as("IsWithoutCharge").isEqualTo(isWithoutCharge));

		row.getAsOptionalString(I_C_OrderLine.COLUMNNAME_Reason)
				.ifPresent(reason -> softly.assertThat(orderLine.getReason()).as("Reason").isEqualTo(DataTableUtil.nullToken2Null(reason)));

		final StepDefDataIdentifier projectIdentifier = row.getAsIdentifierOrNull(COLUMNNAME_C_Project_ID);
		if (projectIdentifier != null)
		{
			if (projectIdentifier.isNullPlaceholder())
			{
				softly.assertThat(orderLine.getC_Project_ID()).as("C_Project_ID for Identifier=%s", identifierStr).isLessThanOrEqualTo(0);
			}
			else if (projectTable.isPresent(projectIdentifier))
			{
				final I_C_Project project = projectTable.get(projectIdentifier);
				softly.assertThat(orderLine.getC_Project_ID()).as("C_Project_ID for Identifier=%s", identifierStr).isEqualTo(project.getC_Project_ID());
			}
			else if (orderLine.getC_Project_ID() > 0)
			{
				final I_C_Project project = projectsRepo.getById(ProjectId.ofRepoId(orderLine.getC_Project_ID()));
				projectTable.put(projectIdentifier, project);
			}
			else
			{
				softly.fail("Expected C_Order.C_Project_ID to be set for C_Order_ID=%s", orderLine.getC_Order_ID());
			}
		}

		row.getAsOptionalIdentifier(I_C_OrderLine.COLUMNNAME_M_Warehouse_ID)
				.ifPresent(warehouseIdentifier -> {
					final I_M_Warehouse warehouse = warehouseTable.get(warehouseIdentifier);
					softly.assertThat(orderLine.getM_Warehouse_ID())
							.as("M_Warehouse_ID for Identifier=%s", identifierStr)
							.isEqualTo(warehouse.getM_Warehouse_ID());
				});

		softly.assertAll();
	}

	private String resolveASIValueExpectationContextVars(final @NotNull I_C_OrderLine orderLine, final String asiValues)
	{
		return IStringExpression.compile(asiValues)
				.evaluate(
						Evaluatees.compose(
								InterfaceWrapperHelper.getEvaluatee(orderLine),
								IdentifiersEvaluatee.builder()
										.table(productTable)
										.table(orderTable)
										.build()
						),
						IExpressionEvaluator.OnVariableNotFound.Preserve);
	}

	private void validateAttributeValue(
			@NonNull final SoftAssertions softly,
			@NonNull final AttributeSetInstanceId attributeSetInstanceId,
			@NonNull final AttributeIdentifierAndValue expectation)
	{
		if (attributeSetInstanceId.isNone())
		{
			throw new AdempiereException("No ASI set on C_OrderLine");
		}

		final Attribute attribute = attributeTable.get(expectation.getAttributeIdentifier());

		final I_M_AttributeInstance attributeInstance = queryBL.createQueryBuilder(I_M_AttributeInstance.class)
				.addEqualsFilter(I_M_AttributeInstance.COLUMNNAME_M_AttributeSetInstance_ID, attributeSetInstanceId)
				.addEqualsFilter(I_M_AttributeInstance.COLUMNNAME_M_Attribute_ID, attribute.getAttributeId())
				.create()
				.firstOnlyOptional(I_M_AttributeInstance.class)
				.orElseThrow(() -> new AdempiereException("No M_AttributeInstance found for M_Attribute_ID and ASI")
						.appendParametersToMessage()
						.setParameter("M_Attribute_ID", attribute)
						.setParameter("M_AttributeSetInstance_ID", attributeSetInstanceId));

		attribute.getValueType().apply(new AttributeValueType.CaseConsumer()
		{
			@Override
			public void string()
			{
				if (expectation.isNullPlaceholder())
				{
					softly.assertThat(attributeInstance.getValue()).as(expectation.toString()).isNullOrEmpty();
				}
				else
				{
					softly.assertThat(attributeInstance.getValue()).as(expectation.toString()).isEqualTo(expectation.getValueAsString());
				}
			}

			@Override
			public void number()
			{
				if (expectation.isNullPlaceholder())
				{
					softly.assertThat(attributeInstance.getValueNumber()).as(expectation.toString()).isNotNull();
				}
				else
				{
					softly.assertThat(attributeInstance.getValueNumber()).as(expectation.toString()).isEqualTo(expectation.getValueAsBigDecimal());
				}
			}

			@Override
			public void date()
			{
				if (expectation.isNullPlaceholder())
				{
					softly.assertThat(attributeInstance.getValueDate()).as(expectation.toString()).isNotNull();
				}
				else
				{
					final LocalDate actualValue = TimeUtil.asLocalDate(attributeInstance.getValueDate());
					softly.assertThat(actualValue).as(expectation.toString()).isEqualTo(expectation.getValueAsLocalDate());
				}
			}

			@Override
			public void list()
			{
				if (expectation.isNullPlaceholder())
				{
					softly.assertThat(attributeInstance.getValue()).as(expectation.toString()).isNullOrEmpty();
				}
				else
				{
					softly.assertThat(attributeInstance.getValue()).as(expectation.toString()).isEqualTo(expectation.getValueAsString());
				}
			}
		});
	}

	//
	//
	// ------------------------------------------------------------------------
	//
	//
	@Value(staticConstructor = "of")
	private static class AttributeIdentifierAndValue
	{
		@NonNull StepDefDataIdentifier attributeIdentifier;
		@NonNull @Getter(AccessLevel.NONE) String value;

		private static final String SEPARATOR = ":";

		public static AttributeIdentifierAndValue parse(@NonNull final String string)
		{
			try
			{
				final int separatorIdx = string.indexOf(SEPARATOR);
				final StepDefDataIdentifier attributeIdentifier = StepDefDataIdentifier.ofString(string.substring(0, separatorIdx));
				final String expectedAttrValue = string.substring(separatorIdx + 1);
				return of(attributeIdentifier, expectedAttrValue);
			}
			catch (final Exception ex)
			{
				throw new AdempiereException("String not matching attributeIdentifier" + SEPARATOR + "value format: " + string, ex);
			}
		}

		@Override
		public String toString()
		{
			return attributeIdentifier + SEPARATOR + value;
		}

		public boolean isNullPlaceholder()
		{
			return value.isEmpty() || NULL_STRING.equals(value);
		}

		@Nullable
		public String getValueAsString()
		{
			return isNullPlaceholder() ? null : value;
		}

		@Nullable
		public BigDecimal getValueAsBigDecimal()
		{
			return isNullPlaceholder() ? null : NumberUtils.asBigDecimal(value);
		}

		@Nullable
		public LocalDate getValueAsLocalDate()
		{
			return isNullPlaceholder() ? null : LocalDate.parse(value);
		}

	}

	/**
	 * Queries the database for a purchase order linked to the given SO.
	 * Registers the found PO under the provided identifier and returns it.
	 */
	private I_C_Order queryPurchaseOrderFromDb(
			@NonNull final String linkedOrderIdentifier,
			@NonNull final String orderIdentifier)
	{
		final I_C_Order foundPO = queryBL
				.createQueryBuilder(I_C_Order.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Order.COLUMNNAME_Link_Order_ID, orderTable.get(linkedOrderIdentifier).getC_Order_ID())
				.create().firstOnly(I_C_Order.class);
		assertThat(foundPO).isNotNull();
		orderTable.putOrReplace(orderIdentifier, foundPO);
		return foundPO;
	}
}
