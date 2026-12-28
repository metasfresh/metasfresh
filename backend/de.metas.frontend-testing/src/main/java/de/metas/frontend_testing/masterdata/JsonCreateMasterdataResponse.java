package de.metas.frontend_testing.masterdata;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.metas.frontend_testing.masterdata.attribute.JsonCreateAttributeResponse;
import de.metas.frontend_testing.masterdata.bpartner.JsonBPGroupResponse;
import de.metas.frontend_testing.masterdata.bpartner.JsonCreateBPartnerResponse;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCalibrationRuleResponse;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCompensationGroupSchemaResponse;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderResponse;
import de.metas.frontend_testing.masterdata.hu.JsonCreateHUResponse;
import de.metas.frontend_testing.masterdata.hu.JsonPackingInstructionsResponse;
import de.metas.frontend_testing.masterdata.hu_package.JsonPackageResponse;
import de.metas.frontend_testing.masterdata.huQRCodes.JsonGenerateHUQRCodeResponse;
import de.metas.frontend_testing.masterdata.ct_tour.JsonCTTourResponse;
import de.metas.frontend_testing.masterdata.inventory.JsonInventoryResponse;
import de.metas.frontend_testing.masterdata.mailbox.JsonMailboxResponse;
import de.metas.frontend_testing.masterdata.mobile_configuration.JsonMobileConfigResponse;
import de.metas.frontend_testing.masterdata.picking_slot.JsonPickingSlotCreateResponse;
import de.metas.frontend_testing.masterdata.pos.JsonPOSInvoiceCardSettlementResponse;
import de.metas.frontend_testing.masterdata.pos.JsonPOSTerminalResponse;
import de.metas.frontend_testing.masterdata.pp_order.JsonPPOrderResponse;
import de.metas.frontend_testing.masterdata.product.JsonCreateProductResponse;
import de.metas.frontend_testing.masterdata.product.JsonProductCategoryResponse;
import de.metas.frontend_testing.masterdata.product_planning.JsonCreateProductPlanningResponse;
import de.metas.frontend_testing.masterdata.resource.JsonCreateResourceResponse;
import de.metas.frontend_testing.masterdata.role.JsonCreateRoleResponse;
import de.metas.frontend_testing.masterdata.purchase_order.JsonPurchaseOrderCreateResponse;
import de.metas.frontend_testing.masterdata.receipt.JsonReceiptCreateResponse;
import de.metas.frontend_testing.masterdata.sales_order.JsonSalesOrderCreateResponse;
import de.metas.frontend_testing.masterdata.shipment.JsonShipmentCreateResponse;
import de.metas.frontend_testing.masterdata.invoice.JsonInvoiceCreateResponse;
import de.metas.frontend_testing.masterdata.shipper.JsonCreateShipperResponse;
import de.metas.frontend_testing.masterdata.sysconfig.JsonSysconfig;
import de.metas.frontend_testing.masterdata.user.JsonLoginUserResponse;
import de.metas.frontend_testing.masterdata.warehouse.JsonWarehouseResponse;
import de.metas.frontend_testing.masterdata.workplace.JsonWorkplaceResponse;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

@Value
@Builder
@Jacksonized
public class JsonCreateMasterdataResponse
{
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, Object> context;

	/** Previous values of every sysconfig row this request changed; restore them via {@code restoreSysconfigs}. */
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) List<JsonSysconfig> previousSysconfigs;

	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) JsonMobileConfigResponse mobileConfig;
	@NonNull Map<String, JsonLoginUserResponse> login;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCreateRoleResponse> roles;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonMailboxResponse> mailboxes;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonBPGroupResponse> bpGroups;
	@NonNull Map<String, JsonCreateBPartnerResponse> bpartners;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCompensationGroupSchemaResponse> compensationGroupSchemas;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCalibrationRuleResponse> calibrationRules;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, de.metas.frontend_testing.masterdata.vatid.JsonVATaxIDCheckLogResponse> vatIdChecks;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonProductCategoryResponse> productCategories;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCreateAttributeResponse> attributes;
	@NonNull Map<String, JsonCreateProductResponse> products;
	@Nullable Map<String, JsonPOSTerminalResponse> posTerminals;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCreateResourceResponse> resources;
	@NonNull Map<String, JsonCreateProductPlanningResponse> productPlannings;
	@NonNull Map<String, JsonPickingSlotCreateResponse> pickingSlots;
	@NonNull Map<String, JsonWarehouseResponse> warehouses;
	@NonNull Map<String, JsonWorkplaceResponse> workplaces;
	@NonNull Map<String, JsonPackingInstructionsResponse> packingInstructions;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCreateShipperResponse> shippers;
	@NonNull Map<String, JsonCreateHUResponse> handlingUnits;
	@NonNull Map<String, JsonPackageResponse> packages;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonGenerateHUQRCodeResponse> generatedHUQRCodes;
	@NonNull Map<String, JsonSalesOrderCreateResponse> salesOrders;
	@NonNull Map<String, JsonPurchaseOrderCreateResponse> purchaseOrders;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonShipmentCreateResponse> shipments;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonReceiptCreateResponse> receipts;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonInvoiceCreateResponse> invoices;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonPOSInvoiceCardSettlementResponse> posInvoiceCardSettlements;
	@NonNull Map<String, JsonDDOrderResponse> distributionOrders;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonDDOrderResponse> distributionOrdersFromCandidates;
	@NonNull Map<String, JsonPPOrderResponse> manufacturingOrders;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonInventoryResponse> inventories;
	@Nullable @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, JsonCTTourResponse> ctTours;
}
