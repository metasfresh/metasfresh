package de.metas.manufacturing.job.service;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimaps;
import de.metas.bpartner.BPartnerId;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.HUItemType;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHUPIItemProductDAO;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHUPIItemProductQuery;
import de.metas.handlingunits.model.I_C_OrderLine;
import de.metas.handlingunits.generichumodel.HUType;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_PI_Version;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueSchedule;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleService;
import de.metas.handlingunits.pporder.source_hu.PPOrderSourceHUService;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.i18n.ITranslatableString;
import de.metas.manufacturing.job.model.LocatorInfo;
import de.metas.manufacturing.job.model.ValidateLocatorInfo;
import de.metas.material.planning.pporder.BOMLineQtyToIssue;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.material.planning.pporder.PPOrderQuantities;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderLineId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.InstantAndOrgId;
import de.metas.organization.OrgId;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.adempiere.warehouse.qrcode.LocatorQRCode;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.compiere.util.Env;
import org.eevolution.api.IPPOrderRoutingRepository;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderRouting;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ManufacturingJobLoaderAndSaverSupportingServices
{
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	@NonNull private final IProductBL productBL = Services.get(IProductBL.class);
	@NonNull private final IAttributeSetInstanceBL asiBL = Services.get(IAttributeSetInstanceBL.class);
	@NonNull private final IHUPPOrderBL ppOrderBL = Services.get(IHUPPOrderBL.class);
	@NonNull private final IPPOrderBOMBL ppOrderBOMBL = Services.get(IPPOrderBOMBL.class);
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
	@NonNull private final IHUPIItemProductDAO huPIItemProductDAO = Services.get(IHUPIItemProductDAO.class);
	@NonNull private final IPPOrderRoutingRepository ppOrderRoutingRepository = Services.get(IPPOrderRoutingRepository.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final PPOrderIssueScheduleService ppOrderIssueScheduleService;
	@NonNull private final HUQRCodesService huQRCodeService;
	@NonNull private final PPOrderSourceHUService sourceHUService;

	public static ManufacturingJobLoaderAndSaverSupportingServices newInstanceForUnitTesting()
	{
		SpringContextHolder.assertUnitTestMode();
		return SpringContextHolder.getBeanOrSupply(
				ManufacturingJobLoaderAndSaverSupportingServices.class,
				() -> new ManufacturingJobLoaderAndSaverSupportingServices(
						PPOrderIssueScheduleService.newInstanceForUnitTesting(),
						HUQRCodesService.newInstanceForUnitTesting(),
						PPOrderSourceHUService.newInstanceForUnitTesting()
				)
		);
	}

	public ZoneId getTimeZone(final OrgId orgId) {return orgDAO.getTimeZone(orgId);}

	public String getLocatorName(@NonNull final LocatorId locatorId) {return warehouseBL.getLocatorNameById(locatorId);}

	public ITranslatableString getProductName(@NonNull final ProductId productId) {return productBL.getProductNameTrl(productId);}

	@NonNull
	public String getProductValue(@NonNull final ProductId productId) {return productBL.getProductValue(productId);}

	public IUOMConversionBL getUOMConversionBL() {return uomConversionBL;}

	public I_PP_Order getPPOrderRecordById(@NonNull final PPOrderId ppOrderId) {return ppOrderBL.getById(ppOrderId);}

	public PPOrderRouting getOrderRouting(@NonNull final PPOrderId ppOrderId) {return ppOrderRoutingRepository.getByOrderId(ppOrderId);}

	public void saveOrderRouting(@NonNull final PPOrderRouting routing) {ppOrderRoutingRepository.save(routing);}

	public ImmutableList<I_PP_Order_BOMLine> getOrderBOMLines(@NonNull final PPOrderId ppOrderId) {return ImmutableList.copyOf(ppOrderBOMBL.getOrderBOMLines(ppOrderId));}

	@NonNull
	public ZonedDateTime getDateStartSchedule(@NonNull final I_PP_Order ppOrder)
	{
		return InstantAndOrgId.ofTimestamp(ppOrder.getDateStartSchedule(), ppOrder.getAD_Org_ID()).toZonedDateTime(orgDAO::getTimeZone);
	}

	public PPOrderQuantities getQuantities(@NonNull final I_PP_Order order) {return ppOrderBOMBL.getQuantities(order);}

	public OrderBOMLineQuantities getQuantities(@NonNull final I_PP_Order_BOMLine orderBOMLine) {return ppOrderBOMBL.getQuantities(orderBOMLine);}

	public BOMLineQtyToIssue getTotalQtyToIssue(@NonNull final I_PP_Order_BOMLine orderBOMLine, @NonNull final List<I_PP_Order_BOMLine> orderBOMLines) {return ppOrderBOMBL.getTotalQtyToIssue(orderBOMLine, orderBOMLines);}

	public ImmutableListMultimap<PPOrderBOMLineId, PPOrderIssueSchedule> getIssueSchedules(@NonNull final PPOrderId ppOrderId)
	{
		return Multimaps.index(ppOrderIssueScheduleService.getByOrderId(ppOrderId), PPOrderIssueSchedule::getPpOrderBOMLineId);
	}

	public ImmutableAttributeSet getImmutableAttributeSet(final AttributeSetInstanceId asiId)
	{
		return asiBL.getImmutableAttributeSetById(asiId);
	}

	public Optional<HuId> getHuIdByQRCodeIfExists(@NonNull final HUQRCode qrCode)
	{
		return huQRCodeService.getHuIdByQRCodeIfExists(qrCode);
	}

	public void assignQRCodeForReceiptHU(@NonNull final HUQRCode qrCode, @NonNull final HuId huId)
	{
		final boolean ensureSingleAssignment = true;
		huQRCodeService.assign(qrCode, huId, ensureSingleAssignment);
	}

	public HUQRCode getFirstQRCodeByHuId(@NonNull final HuId huId)
	{
		return huQRCodeService.getFirstQRCodeByHuId(huId);
	}

	public Quantity getHUCapacity(
			@NonNull final HuId huId,
			@NonNull final ProductId productId,
			@NonNull final I_C_UOM uom)
	{
		final I_M_HU hu = handlingUnitsBL.getById(huId);
		return handlingUnitsBL
				.getStorageFactory()
				.getStorage(hu)
				.getQuantity(productId, uom);
	}

	@NonNull
	public ValidateLocatorInfo getValidateSourceLocatorInfo(final @NonNull PPOrderId ppOrderId)
	{
		final ImmutableList<LocatorInfo> sourceLocatorList = getSourceLocatorIds(ppOrderId)
				.stream()
				.map(locatorId -> {
					final String caption = getLocatorName(locatorId);

					return LocatorInfo.builder()
							.id(locatorId)
							.caption(caption)
							.qrCode(LocatorQRCode.builder()
									.locatorId(locatorId)
									.caption(caption)
									.build())
							.build();
				})
				.collect(ImmutableList.toImmutableList());

		return ValidateLocatorInfo.ofSourceLocatorList(sourceLocatorList);
	}

	@NonNull
	public Optional<UomId> getCatchWeightUOMId(@NonNull final ProductId productId)
	{
		return productBL.getCatchUOMId(productId);
	}

	@NonNull
	private ImmutableSet<LocatorId> getSourceLocatorIds(@NonNull final PPOrderId ppOrderId)
	{
		final ImmutableSet<HuId> huIds = sourceHUService.getSourceHUIds(ppOrderId);
		return handlingUnitsBL.getLocatorIds(huIds);
	}

	public HUPIItemProduct getTUPIItemProduct(@NonNull final HUPIItemProductId id)
	{
		return huPIItemProductDAO.getById(id);
	}

	/**
	 * @return the packing of the order itself (its LU/TU configuration, else its own packing, the sales order line's or the product's default);
	 * empty if that is only the virtual packing, i.e. the order has none
	 */
	public Optional<HUPIItemProduct> getOrderTUPacking(@NonNull final I_PP_Order ppOrder)
	{
		final I_M_HU_PI_Item_Product record = ppOrderBL.createReceiptLUTUConfigurationManager(ppOrder)
				.getM_HU_PI_Item_Product();

		final HUPIItemProductId id = HUPIItemProductId.ofRepoId(record.getM_HU_PI_Item_Product_ID());
		return id.isVirtualHU() ? Optional.empty() : Optional.of(getTUPIItemProduct(id));
	}

	/**
	 * @return the packing (CU-TU association) of the given TU for the given product.
	 * Taken from the TU record if it carries one, else from the TU's material item (a TU received on mobile does not carry it).
	 */
	public Optional<HUPIItemProduct> getTUPIItemProduct(
			@NonNull final I_M_HU tu,
			@NonNull final ProductId productId,
			@NonNull final ZonedDateTime date)
	{
		final HUPIItemProductId tuPIItemProductId = HUPIItemProductId.ofRepoIdOrNull(tu.getM_HU_PI_Item_Product_ID());
		if (tuPIItemProductId != null)
		{
			return Optional.of(getTUPIItemProduct(tuPIItemProductId));
		}

		return handlingUnitsBL.retrieveItems(tu, HUItemType.Material)
				.stream()
				.map(materialItem -> huPIItemProductDAO.retrievePIMaterialItemProduct(materialItem, productId, date))
				.filter(Objects::nonNull)
				.findFirst()
				.map(record -> getTUPIItemProduct(HUPIItemProductId.ofRepoId(record.getM_HU_PI_Item_Product_ID())));
	}

	/**
	 * @return the packing of the given TU which the app offers for that product, customer and date: only with a finite capacity,
	 * the customer's own one first, then the default one, then the latest
	 */
	public Optional<HUPIItemProduct> getFiniteTUPacking(
			@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
			@NonNull final ProductId productId,
			@Nullable final BPartnerId customerId,
			@NonNull final ZonedDateTime date)
	{
		final I_M_HU_PI_Version piVersion = handlingUnitsBL.retrievePICurrentVersion(tuPackingInstructionsId);
		return handlingUnitsBL.retrievePIItems(piVersion, customerId)
				.stream()
				.filter(item -> HUItemType.Material.getCode().equals(item.getItemType()))
				.map(item -> {
					final IHUPIItemProductQuery query = huPIItemProductDAO.createHUPIItemProductQuery();
					query.setM_HU_PI_Item_ID(item.getM_HU_PI_Item_ID());
					query.setProductId(productId);
					query.setBPartnerId(customerId);
					query.setDate(date);
					query.setAllowAnyProduct(false);
					query.setAllowInfiniteCapacity(false);
					return huPIItemProductDAO.retrieveHUItemProducts(Env.getCtx(), query, ITrx.TRXNAME_None);
				})
				.flatMap(List::stream)
				.findFirst()
				.map(record -> getTUPIItemProduct(HUPIItemProductId.ofRepoId(record.getM_HU_PI_Item_Product_ID())));
	}

	public Optional<HUPIItemProductId> getDefaultTUPIItemProductId(@NonNull final ProductId productId, @NonNull final Instant date)
	{
		final I_M_HU_PI_Item_Product defaultPIIP = huPIItemProductDAO.retrieveDefaultForProduct(productId, date.atZone(SystemTime.zoneId()));
		return defaultPIIP != null
				? Optional.of(HUPIItemProductId.ofRepoId(defaultPIIP.getM_HU_PI_Item_Product_ID()))
				: Optional.empty();
	}

	public Optional<HUPIItemProductId> getSalesOrderTUPIItemProductId(@NonNull final OrderLineId salesOrderLineId)
	{
		final I_C_OrderLine salesOrderLine = orderDAO.getOrderLineById(salesOrderLineId, I_C_OrderLine.class);
		return salesOrderLine != null
				? HUPIItemProductId.optionalOfRepoId(salesOrderLine.getM_HU_PI_Item_Product_ID())
				: Optional.empty();
	}

	/**
	 * @return {@code true} if the HU's shape (not aggregate, a {@link HUType#TransportUnit} or
	 * {@link HUType#VirtualPI} carrying at most one product storage) allows it to later be written off
	 * via the "empty (auto. inventory)" reason. The client-config gate (whether emptying is offered at
	 * all) is deliberately not applied here -- it is resolved once per request by the caller.
	 */
	public boolean isEmptyingEligible(@NonNull final HuId huId)
	{
		final I_M_HU hu = handlingUnitsBL.getById(huId);
		return isEmptyingEligible(hu);
	}

	/**
	 * Whether the issue-from HU is a free-standing, top-level HU (not nested inside another HU, e.g. a TU
	 * standing on a pallet/LU). Only such an HU is an independent issue source the operator may engage as an
	 * alternative to the FEFO-preferred HU; a nested TU is issued/emptied via its pallet, not from this line.
	 */
	public boolean isTopLevelHU(@NonNull final HuId huId)
	{
		return handlingUnitsBL.isTopLevel(handlingUnitsBL.getById(huId));
	}

	private boolean isEmptyingEligible(@NonNull final I_M_HU hu)
	{
		if (handlingUnitsBL.isAggregateHU(hu)) { return false; }          // orthogonal to unit type

		final HUType huType = HUType.ofCodeOrNull(handlingUnitsBL.getHU_UnitType(hu));
		if (huType == null) { return false; }                             // getHU_UnitType is @Nullable

		switch (huType)
		{
			case TransportUnit:
			case VirtualPI:
				return isSingleProductStorage(hu);
			case LoadLogistiqueUnit:
				return false;
		}

		// No default: case above -- every current HUType is handled explicitly. A future unit type
		// added to the enum without a matching case here fails loudly instead of silently returning false.
		throw new AdempiereException("Unhandled HUType: " + huType);
	}

	private boolean isSingleProductStorage(@NonNull final I_M_HU hu)
	{
		return handlingUnitsBL.getStorageFactory().getProductStorages(hu).size() <= 1;
	}
}
