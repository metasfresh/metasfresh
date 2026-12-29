package de.metas.frontend_testing.masterdata;

import de.metas.frontend_testing.masterdata.adprocess.JsonSetAdProcessFlagsRequest;
import de.metas.frontend_testing.masterdata.attribute.JsonCreateAttributeRequest;
import de.metas.frontend_testing.masterdata.bpartner.JsonBPGroupRequest;
import de.metas.frontend_testing.masterdata.bpartner.JsonCreateBPartnerRequest;
import de.metas.frontend_testing.masterdata.org.JsonCreateOrgRequest;
import de.metas.frontend_testing.masterdata.orgseller.JsonOrgSellerRequest;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCalibrationRuleRequest;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCompensationGroupSchemaRequest;
import de.metas.frontend_testing.masterdata.custom_qrcode_format.JsonCustomQRCodeFormatRequest;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderFromCandidatesRequest;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderRequest;
import de.metas.frontend_testing.masterdata.hu.JsonCreateHURequest;
import de.metas.frontend_testing.masterdata.hu.JsonPackingInstructionsRequest;
import de.metas.frontend_testing.masterdata.hu_package.JsonPackageRequest;
import de.metas.frontend_testing.masterdata.huQRCodes.JsonGenerateHUQRCodeRequest;
import de.metas.frontend_testing.masterdata.hu_label_config.JsonHULabelConfigRequest;
import de.metas.frontend_testing.masterdata.inventory.JsonInventoryRequest;
import de.metas.frontend_testing.masterdata.mailbox.JsonMailboxRequest;
import de.metas.frontend_testing.masterdata.mobile_configuration.JsonMobileConfigRequest;
import de.metas.frontend_testing.masterdata.picking_slot.JsonPickingSlotCreateRequest;
import de.metas.frontend_testing.masterdata.pos.JsonPOSInvoiceCardSettlementRequest;
import de.metas.frontend_testing.masterdata.pos.JsonPOSTerminalRequest;
import de.metas.frontend_testing.masterdata.pp_order.JsonPPOrderRequest;
import de.metas.frontend_testing.masterdata.product.JsonCreateProductRequest;
import de.metas.frontend_testing.masterdata.product.JsonProductCategoryRequest;
import de.metas.frontend_testing.masterdata.uom.JsonUOMRequest;
import de.metas.frontend_testing.masterdata.product_planning.JsonCreateProductPlanningRequest;
import de.metas.frontend_testing.masterdata.resource.JsonCreateResourceRequest;
import de.metas.frontend_testing.masterdata.role.JsonCreateRoleRequest;
import de.metas.frontend_testing.masterdata.purchase_order.JsonPurchaseOrderCreateRequest;
import de.metas.frontend_testing.masterdata.receipt.JsonReceiptCreateRequest;
import de.metas.frontend_testing.masterdata.sales_order.JsonSalesOrderCreateRequest;
import de.metas.frontend_testing.masterdata.shipment.JsonShipmentCreateRequest;
import de.metas.frontend_testing.masterdata.invoice.JsonInvoiceCreateRequest;
import de.metas.frontend_testing.masterdata.shipper.JsonCreateShipperRequest;
import de.metas.frontend_testing.masterdata.user.JsonLoginUserRequest;
import de.metas.frontend_testing.masterdata.warehouse.JsonWarehouseRequest;
import de.metas.frontend_testing.masterdata.workplace.JsonWorkplaceRequest;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

@Value
@Builder
@Jacksonized
public class JsonCreateMasterdataRequest
{
	@Nullable Map<String, Object> context;

	@Nullable Map<String, String> sysconfigs;

	/**
	 * Sysconfigs written as SYSTEM rows (AD_Client_ID=0, AD_Org_ID=0) instead of at their declared configuration level.
	 * Use for sysconfigs that the code reads only at SYSTEM level.
	 */
	@Nullable Map<String, String> systemSysconfigs;

	/**
	 * Sets flag columns on {@code AD_Process} records matched by a {@code JasperReport} substring.
	 * Used to enable {@code IsPdfA3Output=Y} on the sales-invoice report process so that the mock
	 * report service returns a valid PDF/A-3 and ZUGFeRD assembly can embed the CII XML into it.
	 * Applied in execution order before bpartner/product creation.
	 */
	@Nullable List<JsonSetAdProcessFlagsRequest> adProcessFlags;

	/**
	 * Configures an org's seller identity for ZUGFeRD / EN16931: sets
	 * {@code AD_OrgInfo.Org_BPartner_ID} + {@code OrgBP_Location_ID} to the specified
	 * BR-DE-conformant BPartner. Must appear after {@code bpartners} in execution order.
	 */
	@Nullable JsonOrgSellerRequest orgSeller;

	@Nullable JsonMobileConfigRequest mobileConfig;
	@Nullable Map<String, JsonLoginUserRequest> login;

	/**
	 * Additional organisations. No role is granted access to them, so only roles with access to all organisations see their records.
	 * See {@link de.metas.frontend_testing.masterdata.org.CreateOrgCommand}.
	 */
	@Nullable Map<String, JsonCreateOrgRequest> orgs;

	/**
	 * Purpose-built roles, applied BEFORE {@code login} so a login user can reference one by identifier
	 * ({@link de.metas.frontend_testing.masterdata.user.JsonLoginUserRequest#getRole()}); later-created
	 * masterdata may then be reachable through that role. See {@link de.metas.frontend_testing.masterdata.role.CreateRoleCommand}.
	 */
	@Nullable Map<String, JsonCreateRoleRequest> roles;

	@Nullable Map<String, JsonMailboxRequest> mailboxes;
	/**
	 * Per-run {@code C_BP_Group}s; created BEFORE {@code bpartners}, which join one via {@code bpGroup}.
	 */
	@Nullable Map<String, JsonBPGroupRequest> bpGroups;
	@Nullable Map<String, JsonCreateBPartnerRequest> bpartners;
	@Nullable Map<String, JsonWorkplaceRequest> workplaces;
	@Nullable Map<String, JsonWarehouseRequest> warehouses;
	@Nullable Map<String, JsonUOMRequest> uoms;
	@Nullable Map<String, de.metas.frontend_testing.masterdata.vatid.JsonVATaxIDCheckLogRequest> vatIdChecks;
	@Nullable Map<String, JsonCompensationGroupSchemaRequest> compensationGroupSchemas;

	/**
	 * {@code C_CompensationGroup_CalibrationRule}s. Created AFTER {@code bpartners}, {@code bpGroups},
	 * {@code productCategories}, {@code products} and {@code compensationGroupSchemas}, whose identifiers they reference.
	 */
	@Nullable Map<String, JsonCalibrationRuleRequest> calibrationRules;

	/**
	 * Creates a per-run {@code M_Product_Category} and (optionally) an {@code M_AttributeSet} as its attribute set.
	 * Applied BEFORE {@code attributes} and {@code products}, so an {@code attributes} entry can link into the
	 * category's set by name and a product can point at the category
	 * ({@link de.metas.frontend_testing.masterdata.product.JsonCreateProductRequest#getProductCategory()}). This
	 * is how a spec gets an attribute offered on the mobile mfg receive dialog, which resolves the applicable
	 * attribute set from the product's CATEGORY, not from {@code M_Product.M_AttributeSet_ID}. See
	 * {@link de.metas.frontend_testing.masterdata.product.CreateProductCategoryCommand}.
	 */
	@Nullable Map<String, JsonProductCategoryRequest> productCategories;

	/**
	 * Creates (or upserts, by {@code Value}) an {@code M_Attribute} - a LIST-type one included, with its allowed
	 * values - and optionally links it into an existing {@code M_AttributeSet} by name. Applied before
	 * {@code products}, so a product's {@code attributeSetName} can rely on the attribute already being a
	 * member of that set. See {@link de.metas.frontend_testing.masterdata.attribute.CreateAttributeCommand}.
	 */
	@Nullable Map<String, JsonCreateAttributeRequest> attributes;

	@Nullable Map<String, JsonCreateProductRequest> products;

	/**
	 * Attribute codes ({@code M_Attribute.Value}, e.g. {@code ["Lot-Nummer", "HU_BestBeforeDate"]}) to make sure are active in
	 * {@code M_ShipmentSchedule_AttributeConfig} of the sales-order-line shipment schedule handler, so that shipment lines
	 * are split by them. An existing active row is kept as is; when none exists a new active row is inserted
	 * (inactive rows are not touched). The rows stay after the run and are global to the database:
	 * every later shipment there is split by these attributes. Applied BEFORE
	 * {@code salesOrders}. See {@link de.metas.frontend_testing.masterdata.shipment_schedule.EnsureShipmentScheduleAttributeConfigCommand}.
	 */
	@Nullable List<String> shipmentScheduleAttributeConfigs;

	/**
	 * Creates a POS terminal ({@code C_POS}) for frontend/mobile testing. Applied AFTER {@code products}
	 * (whose identifiers it may reference to price them into its own {@code M_PriceList_Version}) and
	 * {@code bpartners} (whose identifiers it may reference as the walk-in customer). See
	 * {@link de.metas.frontend_testing.masterdata.pos.CreatePOSTerminalCommand}.
	 */
	@Nullable Map<String, JsonPOSTerminalRequest> posTerminals;

	/**
	 * Updates {@code M_Product.ProductLifeCycleStatus} (BBS-Status) on already-created products:
	 * product identifier → status code ({@code O}/{@code A}/{@code G}/{@code N}). Applied late
	 * (after order creation) so a product can be flipped to a blocking status only once its
	 * order/picking-job setup exists — mirroring the real-life temporal block. See
	 * {@link de.metas.frontend_testing.masterdata.product.SetProductLifeCycleStatusCommand}.
	 */
	@Nullable Map<String, String> productLifeCycleStatuses;

	@Nullable Map<String, JsonCreateResourceRequest> resources;
	@Nullable Map<String, JsonCreateProductPlanningRequest> productPlannings;
	@Nullable Map<String, JsonPickingSlotCreateRequest> pickingSlots;
	@Nullable Map<String, JsonPackingInstructionsRequest> packingInstructions;
	@Nullable Map<String, JsonHULabelConfigRequest> huLabelConfigs;
	@Nullable Map<String, JsonCreateShipperRequest> shippers;
	@Nullable Map<String, JsonCreateHURequest> handlingUnits;
	@Nullable Map<String, JsonPackageRequest> packages;
	@Nullable Map<String, JsonGenerateHUQRCodeRequest> generatedHUQRCodes;
	@Nullable Map<String, JsonSalesOrderCreateRequest> salesOrders;
	@Nullable Map<String, JsonPurchaseOrderCreateRequest> purchaseOrders;
	@Nullable Map<String, JsonShipmentCreateRequest> shipments;
	@Nullable Map<String, JsonReceiptCreateRequest> receipts;
	@Nullable Map<String, JsonInvoiceCreateRequest> invoices;

	/**
	 * Card settlements of invoices ({@code C_POS_InvoiceCardSettlement}) in a requested status. Created AFTER
	 * {@code login}, {@code posTerminals} and {@code invoices}, whose identifiers they reference. See
	 * {@link de.metas.frontend_testing.masterdata.pos.CreatePOSInvoiceCardSettlementCommand}.
	 */
	@Nullable Map<String, JsonPOSInvoiceCardSettlementRequest> posInvoiceCardSettlements;
	@Nullable Map<String, JsonPPOrderRequest> manufacturingOrders;
	@Nullable Map<String, JsonDDOrderRequest> distributionOrders;
	@Nullable Map<String, JsonDDOrderFromCandidatesRequest> distributionOrdersFromCandidates;
	@Nullable List<JsonCustomQRCodeFormatRequest> customQRCodeFormats;
	@Nullable Map<String, JsonInventoryRequest> inventories;
}
