package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.inout.returns.ReturnedGoodsWarehouseType;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnInOutRecordFactory;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnLineCandidate;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnsWithoutHUsProducer;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.model.I_M_HU_Assignment;
import de.metas.handlingunits.model.I_M_InOutLine;
import de.metas.handlingunits.model.I_M_Warehouse;
import de.metas.handlingunits.trace.HUAccessService;
import de.metas.handlingunits.trace.HUTraceEventsService;
import de.metas.handlingunits.trace.HUTraceRepository;
import de.metas.inout.InOutId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.UomId;
import de.metas.util.Services;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_C_DocType;
import org.compiere.model.X_C_UOM;
import org.compiere.model.X_M_InOut;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Characterises the customer return that "goods received" on a return pickup will create through
 * {@link ReturnsServiceFacade#createCustomerReturnsFromCandidates}: what the producer does with exactly the data a
 * pickup has (product, qty in the stock UOM, ship-to address, no original shipment line), before any pickup code uses it.
 * <p>
 * The product is tyre-shaped: piece UOM, a gross weight, no packing instruction.
 * <p>
 * Document completion is simulated in unit tests (the plain document engine only sets the status); the real completion is
 * covered by the goods-received cucumber scenario (TC67).
 */
class ReturnPickupCustomerReturnCharacterizationTest
{
	private static final OrgId ORG_ID = OrgId.ofRepoId(1);

	private ReturnsServiceFacade returnsServiceFacade;

	private UomId pieceUomId;
	private ProductId tyreId;
	private BPartnerLocationId shipToId;

	@BeforeEach
	void beforeEach()
	{
		// the HU master data every instance has (virtual packing instruction, HU allocation beans); also inits AdempiereTestHelper
		HUTestHelper.newInstanceOutOfTrx();
		// the producer's HU listener reads the HU trace service from the context when it is first loaded
		SpringContextHolder.registerJUnitBean(new HUTraceEventsService(
				new HUTraceRepository(),
				new HUAccessService(),
				InventoryService.newInstanceForUnitTesting()));

		returnsServiceFacade = new ReturnsServiceFacade(
				new CustomerReturnsWithoutHUsProducer(new CustomerReturnInOutRecordFactory()));

		pieceUomId = createPieceUom();
		tyreId = createTyre(pieceUomId);
		shipToId = createCustomerShipTo();
		createCustomerReturnDocType();
	}

	@Test
	void completedReturnIntoQualityReturnWarehouse()
	{
		createWarehouse("Normal", false);
		final I_M_Warehouse qualityReturnWarehouse = createWarehouse("Return", true);

		final List<InOutId> returnIds = returnsServiceFacade.createCustomerReturnsFromCandidates(ImmutableList.of(pickupCandidate()));

		assertThat(returnIds).hasSize(1);
		final I_M_InOut customerReturn = load(returnIds.get(0), I_M_InOut.class);
		assertThat(customerReturn.getDocStatus()).isEqualTo(X_M_InOut.DOCSTATUS_Completed);
		assertThat(customerReturn.getMovementType()).isEqualTo(X_M_InOut.MOVEMENTTYPE_CustomerReturns);
		assertThat(customerReturn.isSOTrx()).isTrue();
		assertThat(customerReturn.getM_Warehouse_ID()).isEqualTo(qualityReturnWarehouse.getM_Warehouse_ID());
		assertThat(customerReturn.getC_BPartner_ID()).isEqualTo(shipToId.getBpartnerId().getRepoId());
		assertThat(customerReturn.getC_BPartner_Location_ID()).isEqualTo(shipToId.getRepoId());
		assertThat(customerReturn.getC_Order_ID()).isLessThanOrEqualTo(0);

		final List<I_M_InOutLine> lines = linesOf(customerReturn);
		assertThat(lines).hasSize(1);
		final I_M_InOutLine line = lines.get(0);
		assertThat(line.getM_Product_ID()).isEqualTo(tyreId.getRepoId());
		assertThat(line.getC_UOM_ID()).isEqualTo(pieceUomId.getRepoId());
		assertThat(line.getQtyEntered()).isEqualByComparingTo("2");
		assertThat(line.getMovementQty()).isEqualByComparingTo("2");
		assertThat(line.getReturn_Origin_InOutLine_ID()).isLessThanOrEqualTo(0);
		assertThat(line.getM_Locator_ID()).isGreaterThan(0);
	}

	/**
	 * A product without a packing instruction: the producer still assigns handling units to the return
	 * (virtual CUs, one per line), so the pickup needs no packing data of its own.
	 */
	@Test
	void huCreatedOrNotForProductWithoutPackingInstruction()
	{
		createWarehouse("Return", true);

		final List<InOutId> returnIds = returnsServiceFacade.createCustomerReturnsFromCandidates(ImmutableList.of(pickupCandidate()));

		final I_M_InOut customerReturn = load(returnIds.get(0), I_M_InOut.class);
		final I_M_InOutLine line = linesOf(customerReturn).get(0);
		assertThat(line.getM_HU_PI_Item_Product_ID()).isLessThanOrEqualTo(0);
		final List<I_M_HU_Assignment> huAssignments = huAssignmentsOf(line);
		assertThat(huAssignments).hasSize(1);
		assertThat(Services.get(IHandlingUnitsBL.class).isVirtual(huAssignments.get(0).getM_HU())).isTrue();
	}

	@Test
	void noQualityReturnWarehouse_fails()
	{
		createWarehouse("Normal", false);

		assertThatThrownBy(() -> returnsServiceFacade.createCustomerReturnsFromCandidates(ImmutableList.of(pickupCandidate())))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("NoQualityWarehouse");
		assertThat(POJOLookupMap.get().getRecords(I_M_InOut.class)).isEmpty();
	}

	/** exactly what a pickup can give: org, product, qty in the stock UOM, ship-to, no shipment line, no order */
	private CustomerReturnLineCandidate pickupCandidate()
	{
		return CustomerReturnLineCandidate.builder()
				.orgId(ORG_ID)
				.productId(tyreId)
				.returnedQty(Quantity.of(new BigDecimal("2"), load(pieceUomId, I_C_UOM.class)))
				.bPartnerLocationId(shipToId)
				.returnedGoodsWarehouseType(ReturnedGoodsWarehouseType.QUALITY_ISSUE)
				.build();
	}

	private static List<I_M_InOutLine> linesOf(final I_M_InOut inOut)
	{
		return POJOLookupMap.get().getRecords(I_M_InOutLine.class,
				line -> line.getM_InOut_ID() == inOut.getM_InOut_ID());
	}

	private static List<I_M_HU_Assignment> huAssignmentsOf(final I_M_InOutLine line)
	{
		final int lineTableId = InterfaceWrapperHelper.getTableId(I_M_InOutLine.class);
		return POJOLookupMap.get().getRecords(I_M_HU_Assignment.class,
				assignment -> assignment.getAD_Table_ID() == lineTableId && assignment.getRecord_ID() == line.getM_InOutLine_ID());
	}

	private static UomId createPieceUom()
	{
		final I_C_UOM uom = newInstance(I_C_UOM.class);
		uom.setName("Stück");
		uom.setX12DE355("PCE");
		uom.setUOMSymbol("Stk");
		uom.setUOMType(X_C_UOM.UOMTYPE_Other);
		uom.setStdPrecision(0);
		saveRecord(uom);
		return UomId.ofRepoId(uom.getC_UOM_ID());
	}

	private static ProductId createTyre(final UomId uomId)
	{
		final I_M_Product product = newInstance(I_M_Product.class);
		product.setValue("TYRE-205-55-R16");
		product.setName("Tyre 205/55 R16");
		product.setC_UOM_ID(uomId.getRepoId());
		product.setGrossWeight(new BigDecimal("9.5"));
		product.setIsStocked(true);
		saveRecord(product);
		return ProductId.ofRepoId(product.getM_Product_ID());
	}

	private static BPartnerLocationId createCustomerShipTo()
	{
		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue("10001");
		bpartner.setName("Customer");
		bpartner.setIsCustomer(true);
		saveRecord(bpartner);

		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		location.setIsShipTo(true);
		saveRecord(location);
		return BPartnerLocationId.ofRepoId(BPartnerId.ofRepoId(bpartner.getC_BPartner_ID()), location.getC_BPartner_Location_ID());
	}

	private static void createCustomerReturnDocType()
	{
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setName("Kundenwarenrückgabe");
		docType.setDocBaseType(X_C_DocType.DOCBASETYPE_MaterialReceipt);
		docType.setIsSOTrx(true);
		docType.setAD_Org_ID(0);
		saveRecord(docType);
	}

	private static I_M_Warehouse createWarehouse(final String value, final boolean isQualityReturnWarehouse)
	{
		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue(value);
		warehouse.setName(value);
		warehouse.setIsQualityReturnWarehouse(isQualityReturnWarehouse);
		saveRecord(warehouse);
		return warehouse;
	}
}
