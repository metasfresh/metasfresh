package de.metas.frontend_testing.masterdata;

import com.google.common.collect.ImmutableMap;
import de.metas.frontend_testing.masterdata.adprocess.JsonSetAdProcessFlagsRequest;
import de.metas.frontend_testing.masterdata.adprocess.SetAdProcessFlagsCommand;
import de.metas.frontend_testing.masterdata.attribute.CreateAttributeCommand;
import de.metas.frontend_testing.masterdata.attribute.JsonCreateAttributeRequest;
import de.metas.frontend_testing.masterdata.attribute.JsonCreateAttributeResponse;
import de.metas.frontend_testing.masterdata.bpartner.CreateBPGroupCommand;
import de.metas.frontend_testing.masterdata.bpartner.CreateBPartnerCommand;
import de.metas.frontend_testing.masterdata.bpartner.JsonBPGroupRequest;
import de.metas.frontend_testing.masterdata.bpartner.JsonBPGroupResponse;
import de.metas.frontend_testing.masterdata.bpartner.JsonCreateBPartnerRequest;
import de.metas.frontend_testing.masterdata.bpartner.JsonCreateBPartnerResponse;
import de.metas.frontend_testing.masterdata.compensation_group.CreateCalibrationRuleCommand;
import de.metas.frontend_testing.masterdata.compensation_group.CreateCompensationGroupSchemaCommand;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCalibrationRuleRequest;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCalibrationRuleResponse;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCompensationGroupSchemaRequest;
import de.metas.frontend_testing.masterdata.compensation_group.JsonCompensationGroupSchemaResponse;
import de.metas.frontend_testing.masterdata.custom_qrcode_format.CustomQRCodeFormatCommand;
import de.metas.frontend_testing.masterdata.dd_order.DDOrderCommand;
import de.metas.frontend_testing.masterdata.dd_order.DDOrderFromCandidatesCommand;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderFromCandidatesRequest;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderRequest;
import de.metas.frontend_testing.masterdata.dd_order.JsonDDOrderResponse;
import de.metas.frontend_testing.masterdata.hu.CreateHUCommand;
import de.metas.frontend_testing.masterdata.hu.CreatePackingInstructionsCommand;
import de.metas.frontend_testing.masterdata.hu.JsonCreateHURequest;
import de.metas.frontend_testing.masterdata.hu.JsonCreateHUResponse;
import de.metas.frontend_testing.masterdata.hu.JsonPackingInstructionsRequest;
import de.metas.frontend_testing.masterdata.hu.JsonPackingInstructionsResponse;
import de.metas.frontend_testing.masterdata.hu_package.JsonPackageRequest;
import de.metas.frontend_testing.masterdata.hu_package.JsonPackageResponse;
import de.metas.frontend_testing.masterdata.hu_package.PackageCommand;
import de.metas.frontend_testing.masterdata.huQRCodes.GenerateHUQRCodeCommand;
import de.metas.frontend_testing.masterdata.huQRCodes.JsonGenerateHUQRCodeRequest;
import de.metas.frontend_testing.masterdata.huQRCodes.JsonGenerateHUQRCodeResponse;
import de.metas.frontend_testing.masterdata.hu_label_config.CreateHULabelConfigCommand;
import de.metas.frontend_testing.masterdata.hu_label_config.JsonHULabelConfigRequest;
import de.metas.frontend_testing.masterdata.inventory.InventoryCreateCommand;
import de.metas.frontend_testing.masterdata.inventory.JsonInventoryRequest;
import de.metas.frontend_testing.masterdata.inventory.JsonInventoryResponse;
import de.metas.frontend_testing.masterdata.invoice.InvoiceCreateCommand;
import de.metas.frontend_testing.masterdata.invoice.JsonInvoiceCreateRequest;
import de.metas.frontend_testing.masterdata.invoice.JsonInvoiceCreateResponse;
import de.metas.frontend_testing.masterdata.mailbox.CreateMailboxCommand;
import de.metas.frontend_testing.masterdata.mailbox.JsonMailboxResponse;
import de.metas.frontend_testing.masterdata.mobile_configuration.JsonMobileConfigResponse;
import de.metas.frontend_testing.masterdata.mobile_configuration.MobileConfigCommand;
import de.metas.frontend_testing.masterdata.org.CreateOrgCommand;
import de.metas.frontend_testing.masterdata.org.JsonCreateOrgRequest;
import de.metas.frontend_testing.masterdata.org.JsonCreateOrgResponse;
import de.metas.frontend_testing.masterdata.orgseller.ConfigureOrgSellerCommand;
import de.metas.frontend_testing.masterdata.orgseller.JsonOrgSellerRequest;
import de.metas.frontend_testing.masterdata.picking_slot.JsonPickingSlotCreateRequest;
import de.metas.frontend_testing.masterdata.picking_slot.JsonPickingSlotCreateResponse;
import de.metas.frontend_testing.masterdata.picking_slot.PickingSlotCreateCommand;
import de.metas.frontend_testing.masterdata.pos.CreatePOSInvoiceCardSettlementCommand;
import de.metas.frontend_testing.masterdata.pos.CreatePOSTerminalCommand;
import de.metas.frontend_testing.masterdata.pos.JsonPOSInvoiceCardSettlementRequest;
import de.metas.frontend_testing.masterdata.pos.JsonPOSInvoiceCardSettlementResponse;
import de.metas.frontend_testing.masterdata.pos.JsonPOSTerminalRequest;
import de.metas.frontend_testing.masterdata.pos.JsonPOSTerminalResponse;
import de.metas.frontend_testing.masterdata.pp_order.JsonPPOrderRequest;
import de.metas.frontend_testing.masterdata.pp_order.JsonPPOrderResponse;
import de.metas.frontend_testing.masterdata.pp_order.PPOrderCommand;
import de.metas.frontend_testing.masterdata.product.ApplyUOMStdPrecisionsCommand;
import de.metas.frontend_testing.masterdata.product.CreateProductCategoryCommand;
import de.metas.frontend_testing.masterdata.product.CreateProductCommand;
import de.metas.frontend_testing.masterdata.product.JsonCreateProductRequest;
import de.metas.frontend_testing.masterdata.product.JsonCreateProductResponse;
import de.metas.frontend_testing.masterdata.product.JsonProductCategoryRequest;
import de.metas.frontend_testing.masterdata.product.JsonProductCategoryResponse;
import de.metas.frontend_testing.masterdata.product.SetProductLifeCycleStatusCommand;
import de.metas.frontend_testing.masterdata.product_planning.CreateProductPlanningCommand;
import de.metas.frontend_testing.masterdata.product_planning.JsonCreateProductPlanningRequest;
import de.metas.frontend_testing.masterdata.product_planning.JsonCreateProductPlanningResponse;
import de.metas.frontend_testing.masterdata.purchase_order.JsonPurchaseOrderCreateRequest;
import de.metas.frontend_testing.masterdata.purchase_order.JsonPurchaseOrderCreateResponse;
import de.metas.frontend_testing.masterdata.purchase_order.PurchaseOrderCreateCommand;
import de.metas.frontend_testing.masterdata.receipt.JsonReceiptCreateRequest;
import de.metas.frontend_testing.masterdata.receipt.JsonReceiptCreateResponse;
import de.metas.frontend_testing.masterdata.receipt.ReceiptCreateCommand;
import de.metas.frontend_testing.masterdata.resource.CreateResourceCommand;
import de.metas.frontend_testing.masterdata.resource.JsonCreateResourceRequest;
import de.metas.frontend_testing.masterdata.resource.JsonCreateResourceResponse;
import de.metas.frontend_testing.masterdata.role.CreateRoleCommand;
import de.metas.frontend_testing.masterdata.role.JsonCreateRoleRequest;
import de.metas.frontend_testing.masterdata.role.JsonCreateRoleResponse;
import de.metas.frontend_testing.masterdata.sales_order.JsonSalesOrderCreateRequest;
import de.metas.frontend_testing.masterdata.sales_order.JsonSalesOrderCreateResponse;
import de.metas.frontend_testing.masterdata.sales_order.SalesOrderCreateCommand;
import de.metas.frontend_testing.masterdata.shipment.JsonShipmentCreateRequest;
import de.metas.frontend_testing.masterdata.shipment.JsonShipmentCreateResponse;
import de.metas.frontend_testing.masterdata.shipment.ShipmentCreateCommand;
import de.metas.frontend_testing.masterdata.shipper.CreateShipperCommand;
import de.metas.frontend_testing.masterdata.shipper.JsonCreateShipperRequest;
import de.metas.frontend_testing.masterdata.shipper.JsonCreateShipperResponse;
import de.metas.frontend_testing.masterdata.shipment_schedule.EnsureShipmentScheduleAttributeConfigCommand;
import de.metas.frontend_testing.masterdata.sysconfig.PreviousSysconfigsCollector;
import de.metas.frontend_testing.masterdata.sysconfig.SysconfigCommand;
import de.metas.frontend_testing.masterdata.sysconfig.SystemSysconfigCommand;
import de.metas.frontend_testing.masterdata.user.JsonLoginUserRequest;
import de.metas.frontend_testing.masterdata.user.JsonLoginUserResponse;
import de.metas.frontend_testing.masterdata.user.LoginUserCommand;
import de.metas.frontend_testing.masterdata.vatid.JsonVATaxIDCheckLogRequest;
import de.metas.frontend_testing.masterdata.vatid.JsonVATaxIDCheckLogResponse;
import de.metas.frontend_testing.masterdata.vatid.VATaxIDCheckLogCreateCommand;
import de.metas.frontend_testing.masterdata.warehouse.ConfigureWarehouseReplenishmentCommand;
import de.metas.frontend_testing.masterdata.warehouse.ConfigureWarehouseEmptiesCommand;
import de.metas.frontend_testing.masterdata.warehouse.JsonWarehouseRequest;
import de.metas.frontend_testing.masterdata.warehouse.JsonWarehouseResponse;
import de.metas.frontend_testing.masterdata.warehouse.WarehouseCommand;
import de.metas.frontend_testing.masterdata.workplace.CreateWorkplaceCommand;
import de.metas.frontend_testing.masterdata.workplace.JsonWorkplaceResponse;
import de.metas.order.OrderId;
import de.metas.util.collections.CollectionUtils;
import lombok.Builder;
import lombok.NonNull;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * @implNote This class is intentionally kept as a thin orchestrator — it routes to dedicated command classes
 * and must NOT contain business logic. All domain logic (validation, resolution, defaulting) belongs in the
 * respective command classes (e.g., {@link ApplyUOMStdPrecisionsCommand}, {@link CreateProductCommand}).
 */
@Builder
public class CreateMasterdataCommand
{
	@NonNull private final CreateMasterdataCommandSupportingServices services;
	@NonNull private final JsonCreateMasterdataRequest request;

	private final MasterdataContext context = new MasterdataContext();
	/**
	 * Previous values of every sysconfig row changed by this request (the request's {@code sysconfigs}, {@code systemSysconfigs} and those set by sub-commands).
	 */
	private final PreviousSysconfigsCollector previousSysconfigs = new PreviousSysconfigsCollector();

	public JsonCreateMasterdataResponse execute()
	{
		this.context.putFromJson(request.getContext());

		return previousSysconfigs.callAndRestoreOnFailure(() -> {
			// Apply sysconfigs early (before any masterdata creation)
			applySysconfigs();
			applySystemSysconfigs();

			return createMasterdata();
		});
	}

	private JsonCreateMasterdataResponse createMasterdata()
	{
		// Apply AD_Process flag overrides (e.g. IsPdfA3Output for the sales-invoice report process)
		applyAdProcessFlags();

		// IMPORTANT: the order is very important
		// Orgs come first, so that everything below can refer to them. No role gets access to them, see CreateOrgCommand.
		final ImmutableMap<String, JsonCreateOrgResponse> orgs = createOrgs();
		// Roles come BEFORE login: a login user may reference a role by identifier (JsonLoginUserRequest.role),
		// which must already exist in the context. Everything created below may then be reachable through that role.
		final ImmutableMap<String, JsonCreateRoleResponse> roles = createRoles();
		final ImmutableMap<String, JsonLoginUserResponse> login = createLoginUsers();
		final ImmutableMap<String, JsonMailboxResponse> mailboxes = createMailboxes();
		// BP groups come BEFORE bpartners: a bpartner joins one via JsonCreateBPartnerRequest.bpGroup.
		final ImmutableMap<String, JsonBPGroupResponse> bpGroups = createBPGroups();
		final ImmutableMap<String, JsonCreateBPartnerResponse> bpartners = createBPartners();
		configureOrgSeller();
		final ImmutableMap<String, JsonVATaxIDCheckLogResponse> vatIdChecks = createVatIdChecks();
		// Product categories (and their attribute sets) must exist BEFORE attributes (which link into a set by
		// name) and BEFORE products (which reference a category by identifier).
		final ImmutableMap<String, JsonProductCategoryResponse> productCategories = createProductCategories();
		final ImmutableMap<String, JsonCreateAttributeResponse> attributes = createAttributes();
		final ImmutableMap<String, JsonCreateProductResponse> products = createProducts();
		final ImmutableMap<String, JsonCompensationGroupSchemaResponse> compensationGroupSchemas = createCompensationGroupSchemas();
		// Post-pass: products and schemas must both be built first; this sets M_Product.C_CompensationGroup_Schema_ID
		// for products that named a schema identifier. Keep this call directly after createCompensationGroupSchemas().
		linkProductsToCompensationGroupSchemas();
		// Calibration rules reference bpartners, BP groups, products, categories and schemas: they all exist by now.
		final ImmutableMap<String, JsonCalibrationRuleResponse> calibrationRules = createCalibrationRules();
		// POS terminals: applied after bpartners (walk-in customer identifier) and products (priced into the
		// terminal's own M_PriceList_Version).
		final ImmutableMap<String, JsonPOSTerminalResponse> posTerminals = createPOSTerminals();
		final ImmutableMap<String, JsonWarehouseResponse> warehouses = createWarehouses();
		final ImmutableMap<String, JsonPickingSlotCreateResponse> pickingSlots = createPickingSlots();
		final ImmutableMap<String, JsonWorkplaceResponse> workplaces = createWorkplaces();
		// Resources must be created AFTER workplaces: a workstation resource may reference a workplace
		// by identifier (JsonCreateResourceRequest.workplace), resolved from the context populated here.
		final ImmutableMap<String, JsonCreateResourceResponse> resources = createResources();
		final ImmutableMap<String, JsonCreateProductPlanningResponse> productPlannings = createProductPlannings();
		final Map<String, JsonPackingInstructionsResponse> packingInstructions = createPackingInstructions();
		createHULabelConfigs();
		createCustomQRCodeFormats(); // before mobileConfig: the CU label format names of the mobile config refer to these formats
		final JsonMobileConfigResponse mobileConfig = createMobileConfiguration();
		final ImmutableMap<String, JsonCreateShipperResponse> shippers = createShippers();
		// Post-pass: needs every warehouse (the replenishment source is named by identifier) and the shippers
		// (the DD_NetworkDistributionLine requires one). Keep it before the sales orders, whose picking-job
		// schedules trigger the replenishment.
		configureWarehouseReplenishment();

		// Post-pass: needs every warehouse AND the shippers (a DD_NetworkDistributionLine requires one).
		configureWarehouseEmpties();
		final ImmutableMap<String, JsonCreateHUResponse> hus = createHUs();
		final ImmutableMap<String, JsonPackageResponse> packages = createPackages();
		final ImmutableMap<String, JsonGenerateHUQRCodeResponse> generatedHUQRCodes = generateHUQRCodes();
		// Before createShipments(): the shipment-line split by attribute is read when a shipment is created.
		ensureShipmentScheduleAttributeConfigs();
		final ImmutableMap<String, JsonSalesOrderCreateResponse> salesOrders = createSalesOrders();
		registerOrderIdsInContext(salesOrders);
		final ImmutableMap<String, JsonPurchaseOrderCreateResponse> purchaseOrders = createPurchaseOrders();
		registerOrderIdsInContext(purchaseOrders);
		final ImmutableMap<String, JsonShipmentCreateResponse> shipments = createShipments();
		final ImmutableMap<String, JsonReceiptCreateResponse> receipts = createReceipts();
		final ImmutableMap<String, JsonInvoiceCreateResponse> invoices = createInvoices();
		// POS invoice card settlements reference a POS terminal, an invoice and a login user: all exist by now.
		final ImmutableMap<String, JsonPOSInvoiceCardSettlementResponse> posInvoiceCardSettlements = createPOSInvoiceCardSettlements();
		final ImmutableMap<String, JsonPPOrderResponse> manufacturingOrders = createManufacturingOrders();
		final ImmutableMap<String, JsonDDOrderResponse> distributionOrders = createDistributionOrders();
		final ImmutableMap<String, JsonDDOrderResponse> distributionOrdersFromCandidates = createDistributionOrdersFromCandidates();
		final ImmutableMap<String, JsonInventoryResponse> inventories = createInventories();

		// Late pass: flip already-created products to a life-cycle status (e.g. G=Gesperrt). Runs after
		// order creation so a product can be blocked only once its order/picking-job setup exists (a
		// blocking status at creation would fail the product's own order/shipment life-cycle guards).
		applyProductLifeCycleStatuses();

		return JsonCreateMasterdataResponse.builder()
				.context(context.toJson())
				.previousSysconfigs(previousSysconfigs.isEmpty() ? null : previousSysconfigs.toList())
				.mobileConfig(mobileConfig)
				.login(login)
				.orgs(orgs.isEmpty() ? null : orgs)
				.roles(roles.isEmpty() ? null : roles)
				.mailboxes(mailboxes.isEmpty() ? null : mailboxes)
				.bpGroups(bpGroups.isEmpty() ? null : bpGroups)
				.bpartners(bpartners)
				.vatIdChecks(vatIdChecks.isEmpty() ? null : vatIdChecks)
				.compensationGroupSchemas(compensationGroupSchemas.isEmpty() ? null : compensationGroupSchemas)
				.calibrationRules(calibrationRules.isEmpty() ? null : calibrationRules)
				.productCategories(productCategories.isEmpty() ? null : productCategories)
				.attributes(attributes.isEmpty() ? null : attributes)
				.products(products)
				.posTerminals(posTerminals.isEmpty() ? null : posTerminals)
				.resources(resources)
				.productPlannings(productPlannings)
				.pickingSlots(pickingSlots)
				.warehouses(warehouses)
				.workplaces(workplaces)
				.packingInstructions(packingInstructions)
				.shippers(shippers)
				.handlingUnits(hus)
				.packages(packages)
				.generatedHUQRCodes(generatedHUQRCodes)
				.salesOrders(salesOrders)
				.purchaseOrders(purchaseOrders)
				.shipments(shipments)
				.receipts(receipts)
				.invoices(invoices)
				.posInvoiceCardSettlements(posInvoiceCardSettlements.isEmpty() ? null : posInvoiceCardSettlements)
				.distributionOrders(distributionOrders)
				.distributionOrdersFromCandidates(distributionOrdersFromCandidates)
				.manufacturingOrders(manufacturingOrders)
				.inventories(inventories)
				.build();
	}

	private <REQUEST, RESPONSE> ImmutableMap<String, RESPONSE> process(
			@Nullable final Map<String, REQUEST> requests,
			@NonNull final BiFunction<String, REQUEST, RESPONSE> mapper)
	{
		if (requests == null || requests.isEmpty())
		{
			return ImmutableMap.of();
		}

		return CollectionUtils.mapValues(ImmutableMap.copyOf(requests), mapper);
	}

	private ImmutableMap<String, JsonLoginUserResponse> createLoginUsers()
	{
		return process(request.getLogin(), this::createLoginUser);
	}

	private JsonLoginUserResponse createLoginUser(final String identifier, final JsonLoginUserRequest request)
	{
		return LoginUserCommand.builder()
				.userAuthTokenService(services.userAuthTokenService)
				.workplaceService(services.workplaceService)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build().execute();
	}

	private ImmutableMap<String, JsonCreateOrgResponse> createOrgs()
	{
		return process(request.getOrgs(), this::createOrg);
	}

	private JsonCreateOrgResponse createOrg(final String identifier, final JsonCreateOrgRequest request)
	{
		return CreateOrgCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateRoleResponse> createRoles()
	{
		return process(request.getRoles(), this::createRole);
	}

	private JsonCreateRoleResponse createRole(final String identifier, final JsonCreateRoleRequest request)
	{
		return CreateRoleCommand.builder()
				.mobileApplicationInfoRepository(services.mobileApplicationInfoRepository)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonBPGroupResponse> createBPGroups()
	{
		return process(request.getBpGroups(), this::createBPGroup);
	}

	private JsonBPGroupResponse createBPGroup(final String identifier, final JsonBPGroupRequest request)
	{
		return CreateBPGroupCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateBPartnerResponse> createBPartners()
	{
		return process(request.getBpartners(), this::createBPartner);
	}

	private JsonCreateBPartnerResponse createBPartner(final String identifier, final JsonCreateBPartnerRequest request)
	{
		return CreateBPartnerCommand.builder()
				.currencyRepository(services.currencyRepository)
				.priceListVersionRepository(services.priceListVersionRepository)
				.context(context)
				.request(request)
				.identifier(identifier)
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonVATaxIDCheckLogResponse> createVatIdChecks()
	{
		return process(request.getVatIdChecks(), this::createVatIdCheck);
	}

	private JsonVATaxIDCheckLogResponse createVatIdCheck(final String identifier, final JsonVATaxIDCheckLogRequest request)
	{
		return VATaxIDCheckLogCreateCommand.builder()
				.vataxIDCheckRepository(services.vataxIDCheckRepository)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCompensationGroupSchemaResponse> createCompensationGroupSchemas()
	{
		return process(request.getCompensationGroupSchemas(), this::createCompensationGroupSchema);
	}

	private JsonCompensationGroupSchemaResponse createCompensationGroupSchema(final String identifier, final JsonCompensationGroupSchemaRequest request)
	{
		return CreateCompensationGroupSchemaCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCalibrationRuleResponse> createCalibrationRules()
	{
		return process(request.getCalibrationRules(), this::createCalibrationRule);
	}

	private JsonCalibrationRuleResponse createCalibrationRule(final String identifier, final JsonCalibrationRuleRequest request)
	{
		return CreateCalibrationRuleCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	/**
	 * For every product whose request set {@link JsonCreateProductRequest#getCompensationGroupSchema()},
	 * resolves the schema identifier (now that schemas have been created) and writes the FK to
	 * {@code M_Product.C_CompensationGroup_Schema_ID}.
	 */
	private void linkProductsToCompensationGroupSchemas()
	{
		final Map<String, JsonCreateProductRequest> productRequests = request.getProducts();
		if (productRequests == null || productRequests.isEmpty())
		{
			return;
		}

		productRequests.forEach((productIdentifier, productRequest) -> {
			final Identifier schemaIdentifier = productRequest.getCompensationGroupSchema();
			if (schemaIdentifier == null)
			{
				return;
			}

			final de.metas.product.ProductId productId = context.getId(Identifier.ofString(productIdentifier), de.metas.product.ProductId.class);
			final de.metas.order.compensationGroup.GroupTemplateId schemaId = context.getId(schemaIdentifier, de.metas.order.compensationGroup.GroupTemplateId.class);

			final org.compiere.model.I_M_Product productRecord = org.adempiere.model.InterfaceWrapperHelper.load(productId, org.compiere.model.I_M_Product.class);
			productRecord.setC_CompensationGroup_Schema_ID(schemaId.getRepoId());
			org.adempiere.model.InterfaceWrapperHelper.save(productRecord);
		});
	}

	private ImmutableMap<String, JsonProductCategoryResponse> createProductCategories()
	{
		return process(request.getProductCategories(), this::createProductCategory);
	}

	private JsonProductCategoryResponse createProductCategory(final String identifier, final JsonProductCategoryRequest request)
	{
		return CreateProductCategoryCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateAttributeResponse> createAttributes()
	{
		return process(request.getAttributes(), this::createAttribute);
	}

	private JsonCreateAttributeResponse createAttribute(final String identifier, final JsonCreateAttributeRequest request)
	{
		return CreateAttributeCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateProductResponse> createProducts()
	{
		ApplyUOMStdPrecisionsCommand.of(request.getUoms(), request.getProducts()).execute();
		return process(request.getProducts(), this::createProduct);
	}

	private JsonCreateProductResponse createProduct(final String identifier, final JsonCreateProductRequest request)
	{
		return CreateProductCommand.builder()
				.productRepository(services.productRepository)
				.currentCostsRepository(services.currentCostsRepository)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPOSTerminalResponse> createPOSTerminals()
	{
		final Map<String, JsonPOSTerminalRequest> posTerminals = request.getPosTerminals();
		if (posTerminals != null)
		{
			CreatePOSTerminalCommand.assertAtMostOneWithCashWithdrawalCategories(posTerminals.values());
		}
		return process(posTerminals, this::createPOSTerminal);
	}

	private JsonPOSTerminalResponse createPOSTerminal(final String identifier, final JsonPOSTerminalRequest request)
	{
		return CreatePOSTerminalCommand.builder()
				.currencyRepository(services.currencyRepository)
				.priceListVersionRepository(services.priceListVersionRepository)
				.productPriceRepository(services.productPriceRepository)
				.mobileApplicationInfoRepository(services.mobileApplicationInfoRepository)
				.posTerminalRepository(services.posTerminalRepository)
				.chargeRepository(services.chargeRepository)
				.bankRepository(services.bankRepository)
				.sumUpConfigRepository(services.sumUpConfigRepository)
				.context(context)
				.previousSysconfigsCollector(previousSysconfigs)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPOSInvoiceCardSettlementResponse> createPOSInvoiceCardSettlements()
	{
		return process(request.getPosInvoiceCardSettlements(), this::createPOSInvoiceCardSettlement);
	}

	private JsonPOSInvoiceCardSettlementResponse createPOSInvoiceCardSettlement(final String identifier, final JsonPOSInvoiceCardSettlementRequest request)
	{
		return CreatePOSInvoiceCardSettlementCommand.builder()
				.repository(services.posInvoiceCardSettlementRepository)
				.booking(services.posInvoiceCardSettlementBooking)
				.posService(services.posService)
				.sumUpTransactionRepository(services.sumUpTransactionRepository)
				.sumUpConfigRepository(services.sumUpConfigRepository)
				.currencyRepository(services.currencyRepository)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateResourceResponse> createResources()
	{
		return process(request.getResources(), this::createResource);
	}

	private JsonCreateResourceResponse createResource(final String identifier, final JsonCreateResourceRequest request)
	{
		return CreateResourceCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonCreateProductPlanningResponse> createProductPlannings()
	{
		return process(request.getProductPlannings(), this::createProductPlanning);
	}

	private JsonCreateProductPlanningResponse createProductPlanning(final String identifier, final JsonCreateProductPlanningRequest request)
	{
		return CreateProductPlanningCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPickingSlotCreateResponse> createPickingSlots()
	{
		return process(request.getPickingSlots(), this::createPickingSlot);
	}

	private JsonPickingSlotCreateResponse createPickingSlot(final String identifier, final JsonPickingSlotCreateRequest request)
	{
		return PickingSlotCreateCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build().execute();
	}

	private ImmutableMap<String, JsonWarehouseResponse> createWarehouses()
	{
		return process(request.getWarehouses(), this::createWarehouse);
	}

	private JsonWarehouseResponse createWarehouse(final String identifier, final JsonWarehouseRequest request)
	{
		return WarehouseCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private void configureWarehouseReplenishment()
	{
		if (request.getWarehouses() == null) {return;}

		ConfigureWarehouseReplenishmentCommand.builder()
				.distributionNetworkRepository(services.distributionNetworkRepository)
				.warehouseRepository(services.warehouseRepository)
				.context(context)
				.requests(request.getWarehouses())
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonMailboxResponse> createMailboxes()
	{
		if (request.getMailboxes() == null) {return ImmutableMap.of();}

		return CreateMailboxCommand.builder()
				.context(context)
				.requests(request.getMailboxes())
				.build().execute();
	}

	/**
	 * Post-pass: needs every warehouse (the empties target is named by identifier) and the shippers
	 * (the DD_NetworkDistributionLine requires one).
	 */
	private void configureWarehouseEmpties()
	{
		if (request.getWarehouses() == null)
		{
			return;
		}

		ConfigureWarehouseEmptiesCommand.builder()
				.distributionNetworkRepository(services.distributionNetworkRepository)
				.context(context)
				.requests(request.getWarehouses())
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonWorkplaceResponse> createWorkplaces()
	{
		if (request.getWorkplaces() == null) {return ImmutableMap.of();}

		return CreateWorkplaceCommand.builder()
				.workplaceService(services.workplaceService)
				.context(context)
				.createWorkplaceRequests(request.getWorkplaces())
				.loginRequests(this.request.getLogin())
				.build().execute();
	}

	private @NonNull Map<String, JsonPackingInstructionsResponse> createPackingInstructions()
	{
		return process(request.getPackingInstructions(), this::createPackingInstruction);
	}

	private JsonPackingInstructionsResponse createPackingInstruction(final String identifier, final JsonPackingInstructionsRequest request)
	{
		return CreatePackingInstructionsCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build().execute();
	}

	private void createHULabelConfigs()
	{
		process(request.getHuLabelConfigs(), this::createHULabelConfig);
	}

	private Object createHULabelConfig(final String identifier, final JsonHULabelConfigRequest request)
	{
		CreateHULabelConfigCommand.builder()
				.huLabelConfigRepository(services.huLabelConfigRepository)
				.context(context)
				.request(request)
				.build()
				.execute();
		return identifier;
	}

	@Nullable
	private JsonMobileConfigResponse createMobileConfiguration()
	{
		if (request.getMobileConfig() == null)
		{
			return null;
		}

		return MobileConfigCommand.builder()
				.mobileConfigService(services.mobileConfigService)
				.mobilePickingConfigService(services.mobilePickingConfigService)
				.mobileDistributionConfigRepository(services.mobileDistributionConfigRepository)
				.mobileManufacturingConfigRepository(services.mobileManufacturingConfigRepository)
				.scannableCodeFormatService(services.scannableCodeFormatService)
				//
				.context(context)
				.request(request.getMobileConfig())
				//
				.build().execute();
	}

	private ImmutableMap<String, JsonCreateShipperResponse> createShippers()
	{
		return process(request.getShippers(), this::createShipper);
	}

	private JsonCreateShipperResponse createShipper(final String identifier, final JsonCreateShipperRequest request)
	{
		return CreateShipperCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build().execute();
	}

	private ImmutableMap<String, JsonCreateHUResponse> createHUs()
	{
		return process(request.getHandlingUnits(), this::createHU);
	}

	private JsonCreateHUResponse createHU(final String identifier, final JsonCreateHURequest request)
	{
		return CreateHUCommand.builder()
				.inventoryService(services.inventoryService)
				.huQRCodesService(services.huQRCodesService)
				.sourceHUsService(services.sourceHUsService)
				.context(context)
				.request(request)
				.identifier(identifier)
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPackageResponse> createPackages()
	{
		return process(request.getPackages(), this::createPackage);
	}

	private JsonPackageResponse createPackage(final String identifier, final JsonPackageRequest request)
	{
		return PackageCommand.builder()
				.inOutPackageRepository(services.inOutPackageRepository)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonGenerateHUQRCodeResponse> generateHUQRCodes()
	{
		return process(request.getGeneratedHUQRCodes(), this::generateHUQRCode);
	}

	private JsonGenerateHUQRCodeResponse generateHUQRCode(final String identifier, final JsonGenerateHUQRCodeRequest request)
	{
		return GenerateHUQRCodeCommand.builder()
				.huQRCodesService(services.huQRCodesService)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonSalesOrderCreateResponse> createSalesOrders()
	{
		return process(request.getSalesOrders(), this::createSalesOrder);
	}

	private JsonSalesOrderCreateResponse createSalesOrder(final String identifier, final JsonSalesOrderCreateRequest request)
	{
		return SalesOrderCreateCommand.builder()
				.pickingJobScheduleService(services.pickingJobScheduleService)
				.context(context)
				.identifier(Identifier.ofString(identifier))
				.request(request)
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPurchaseOrderCreateResponse> createPurchaseOrders()
	{
		return process(request.getPurchaseOrders(), this::createPurchaseOrder);
	}

	private JsonPurchaseOrderCreateResponse createPurchaseOrder(final String identifier, final JsonPurchaseOrderCreateRequest request)
	{
		return PurchaseOrderCreateCommand.builder()
				.context(context)
				.request(request)
				.build()
				.execute();
	}

	private <T> void registerOrderIdsInContext(@NonNull final ImmutableMap<String, T> orderResponses)
	{
		orderResponses.forEach((key, response) -> {
			final String id;
			if (response instanceof JsonSalesOrderCreateResponse)
			{
				id = ((JsonSalesOrderCreateResponse)response).getId();
			}
			else if (response instanceof JsonPurchaseOrderCreateResponse)
			{
				id = ((JsonPurchaseOrderCreateResponse)response).getId();
			}
			else
			{
				return;
			}
			context.putIdentifier(Identifier.ofString(key), OrderId.ofRepoId(Integer.parseInt(id)));
		});
	}

	private ImmutableMap<String, JsonShipmentCreateResponse> createShipments()
	{
		return process(request.getShipments(), this::createShipment);
	}

	private JsonShipmentCreateResponse createShipment(final String identifier, final JsonShipmentCreateRequest request)
	{
		return ShipmentCreateCommand.builder()
				.context(context)
				.request(request)
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonReceiptCreateResponse> createReceipts()
	{
		return process(request.getReceipts(), this::createReceipt);
	}

	private JsonReceiptCreateResponse createReceipt(final String identifier, final JsonReceiptCreateRequest request)
	{
		return ReceiptCreateCommand.builder()
				.huQRCodesService(services.huQRCodesService)
				.context(context)
				.request(request)
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonInvoiceCreateResponse> createInvoices()
	{
		return process(request.getInvoices(), this::createInvoice);
	}

	private JsonInvoiceCreateResponse createInvoice(final String identifier, final JsonInvoiceCreateRequest request)
	{
		return InvoiceCreateCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonDDOrderResponse> createDistributionOrders()
	{
		return process(request.getDistributionOrders(), this::createDistributionOrder);
	}

	private JsonDDOrderResponse createDistributionOrder(final String identifier, final JsonDDOrderRequest request)
	{
		return DDOrderCommand.builder()
				.ddOrderService(services.ddOrderService)
				.distributionJobLoaderSupportingServices(services.distributionJobLoaderSupportingServices)
				.captionProvider(services.distributionLauncherCaptionProvider)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonDDOrderResponse> createDistributionOrdersFromCandidates()
	{
		return process(request.getDistributionOrdersFromCandidates(), this::createDistributionOrderFromCandidates);
	}

	private JsonDDOrderResponse createDistributionOrderFromCandidates(final String identifier, final JsonDDOrderFromCandidatesRequest request)
	{
		return DDOrderFromCandidatesCommand.builder()
				.ddOrderService(services.ddOrderService)
				.ddOrderCandidateService(services.ddOrderCandidateService)
				.ddOrderCandidateAllocRepository(services.ddOrderCandidateAllocRepository)
				.distributionJobLoaderSupportingServices(services.distributionJobLoaderSupportingServices)
				.captionProvider(services.distributionLauncherCaptionProvider)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonPPOrderResponse> createManufacturingOrders()
	{
		return process(request.getManufacturingOrders(), this::createManufacturingOrder);
	}

	private JsonPPOrderResponse createManufacturingOrder(final String identifier, final JsonPPOrderRequest request)
	{
		return PPOrderCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private ImmutableMap<String, JsonInventoryResponse> createInventories()
	{
		return process(request.getInventories(), this::createInventory);
	}

	private JsonInventoryResponse createInventory(final String identifier, final JsonInventoryRequest request)
	{
		return InventoryCreateCommand.builder()
				.inventoryService(services.inventoryService)
				.context(context)
				.request(request)
				.identifier(Identifier.ofString(identifier))
				.build()
				.execute();
	}

	private void applyProductLifeCycleStatuses()
	{
		final Map<String, String> statusByProductIdentifier = request.getProductLifeCycleStatuses();
		if (statusByProductIdentifier == null || statusByProductIdentifier.isEmpty())
		{
			return;
		}

		statusByProductIdentifier.forEach((productIdentifier, statusCode) -> SetProductLifeCycleStatusCommand.builder()
				.context(context)
				.identifier(Identifier.ofString(productIdentifier))
				.statusCode(statusCode)
				.build()
				.execute());
	}

	private void createCustomQRCodeFormats()
	{
		if (request.getCustomQRCodeFormats() == null)
		{
			return;
		}

		CustomQRCodeFormatCommand.builder()
				.scannableCodeFormatService(services.scannableCodeFormatService)
				.context(context)
				.requests(request.getCustomQRCodeFormats())
				.build()
				.execute();
	}

	private void applySysconfigs()
	{
		SysconfigCommand.builder()
				.sysconfigs(request.getSysconfigs())
				.previousSysconfigsCollector(previousSysconfigs)
				.build()
				.execute();
	}

	private void ensureShipmentScheduleAttributeConfigs()
	{
		EnsureShipmentScheduleAttributeConfigCommand.builder()
				.attributeCodes(request.getShipmentScheduleAttributeConfigs())
				.build()
				.execute();
	}

	private void applySystemSysconfigs()
	{
		SystemSysconfigCommand.builder()
				.systemSysconfigs(request.getSystemSysconfigs())
				.previousSysconfigsCollector(previousSysconfigs)
				.build()
				.execute();
	}

	private void applyAdProcessFlags()
	{
		final List<JsonSetAdProcessFlagsRequest> requests = request.getAdProcessFlags();
		if (requests == null || requests.isEmpty())
		{
			return;
		}
		for (final JsonSetAdProcessFlagsRequest flagRequest : requests)
		{
			SetAdProcessFlagsCommand.builder()
					.request(flagRequest)
					.build()
					.execute();
		}
	}

	private void configureOrgSeller()
	{
		final JsonOrgSellerRequest orgSellerRequest = request.getOrgSeller();
		if (orgSellerRequest == null)
		{
			return;
		}
		ConfigureOrgSellerCommand.builder()
				.context(context)
				.request(orgSellerRequest)
				.build()
				.execute();
	}

}
