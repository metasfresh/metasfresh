package de.metas.connecttransport.pickup.interceptor;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.I_M_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Entry defaults and the edit / delete rules of a return pickup. */
class M_ReturnPickupInterceptorTest
{
	private M_ReturnPickup interceptor;

	private I_C_UOM pieces;
	private I_M_Product tyre;
	private I_C_BPartner customer;
	private I_C_BPartner_Location customerShipTo;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		interceptor = new M_ReturnPickup(new ReturnPickupRepository());
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(interceptor);

		pieces = uom("Stk");
		tyre = product("TYRE", pieces);
		customer = bpartner("10001");
		customerShipTo = location(customer);
	}

	@Test
	void shipmentLineSetsPartnerLocationProductQtyUom()
	{
		final I_M_InOutLine shipmentLine = shipmentLine(customer, customerShipTo, tyre, "4");

		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		interceptor.onShipmentLineChanged(pickup); // callout, as in the window

		assertThat(pickup.getC_BPartner_ID()).isEqualTo(customer.getC_BPartner_ID());
		assertThat(pickup.getC_BPartner_Location_ID()).isEqualTo(customerShipTo.getC_BPartner_Location_ID());
		assertThat(pickup.getM_Product_ID()).isEqualTo(tyre.getM_Product_ID());
		assertThat(pickup.getQty()).isEqualByComparingTo("4");
		assertThat(pickup.getC_UOM_ID()).isEqualTo(pieces.getC_UOM_ID());

		// another product: the shipment line of the first product does not stay (the customer return would point at a line of another product)
		pickup.setM_Product_ID(product("RIM", pieces).getM_Product_ID());
		interceptor.onProductChanged(pickup);
		assertThat(pickup.getM_InOutLine_ID()).isLessThanOrEqualTo(0);

		// another partner: the shipment line of the first partner does not stay
		pickup.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		interceptor.onShipmentLineChanged(pickup);
		pickup.setC_BPartner_ID(bpartner("10002").getC_BPartner_ID());
		interceptor.onPartnerChanged(pickup);
		assertThat(pickup.getM_InOutLine_ID()).isLessThanOrEqualTo(0);

		// the same defaults when the record is saved without the window (no callout)
		final I_M_ReturnPickup saved = newInstance(I_M_ReturnPickup.class);
		saved.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		saveRecord(saved);
		assertThat(saved.getC_BPartner_ID()).isEqualTo(customer.getC_BPartner_ID());
		assertThat(saved.getC_BPartner_Location_ID()).isEqualTo(customerShipTo.getC_BPartner_Location_ID());
		assertThat(saved.getM_Product_ID()).isEqualTo(tyre.getM_Product_ID());
		assertThat(saved.getQty()).isEqualByComparingTo("4");
		assertThat(saved.getC_UOM_ID()).isEqualTo(pieces.getC_UOM_ID());

		// what is entered wins over the shipment line: two of the four tyres
		final I_M_ReturnPickup partOfTheLine = newInstance(I_M_ReturnPickup.class);
		partOfTheLine.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		partOfTheLine.setQty(new BigDecimal("2"));
		saveRecord(partOfTheLine);
		assertThat(partOfTheLine.getQty()).isEqualByComparingTo("2");
	}

	@Test
	void productChange_setsStockUom()
	{
		final I_C_UOM kilo = uom("kg");
		final I_M_Product rim = product("RIM", kilo);

		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		assertThat(pickup.getC_UOM_ID()).isEqualTo(pieces.getC_UOM_ID());

		pickup.setM_Product_ID(rim.getM_Product_ID());
		interceptor.onProductChanged(pickup); // callout, as in the window
		assertThat(pickup.getC_UOM_ID()).isEqualTo(kilo.getC_UOM_ID());

		pickup.setC_UOM_ID(pieces.getC_UOM_ID());
		saveRecord(pickup);
		assertThat(pickup.getC_UOM_ID()).as("the UOM is always the product's stock UOM").isEqualTo(kilo.getC_UOM_ID());
	}

	@Test
	void qtyNotPositive_rejected()
	{
		final I_M_ReturnPickup pickup = newPickupNotSaved(tyre, "0");

		assertThatThrownBy(() -> saveRecord(pickup))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupQtyNotPositive.toAD_Message());
	}

	@Test
	void locationOfOtherPartner_rejected()
	{
		final I_C_BPartner otherCustomer = bpartner("10002");
		final I_M_ReturnPickup pickup = newPickupNotSaved(tyre, "1");
		pickup.setC_BPartner_Location_ID(location(otherCustomer).getC_BPartner_Location_ID());

		assertThatThrownBy(() -> saveRecord(pickup))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupLocationOfOtherPartner.toAD_Message());
	}

	@Test
	void entryFieldChangeInStoredStatusSent_rejected()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		saveRecord(pickup);

		pickup.setQty(new BigDecimal("3"));
		assertThatThrownBy(() -> saveRecord(pickup))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotEditable.toAD_Message());

		// what the send / result side writes is no entry field
		final I_M_ReturnPickup reloaded = load(pickup.getM_ReturnPickup_ID(), I_M_ReturnPickup.class);
		reloaded.setCT_StopKey("20261229-N-1-P-1");
		assertThatCode(() -> saveRecord(reloaded)).doesNotThrowAnyException();
	}

	@Test
	void deactivateSentPickup_rejected()
	{
		// an inactive pickup is in no file and gets no result: once sent, it must stay active
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		saveRecord(pickup);

		pickup.setIsActive(false);
		assertThatThrownBy(() -> saveRecord(pickup))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotEditable.toAD_Message());
	}

	@Test
	void entryChangeWhileBeingSent_refused()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		final I_M_ReturnPickup asReadByTheWindow = load(pickup.getM_ReturnPickup_ID(), I_M_ReturnPickup.class);

		// a send keys the pickup and commits while the window still shows it open
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		saveRecord(pickup);
		assertThat(asReadByTheWindow.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());

		asReadByTheWindow.setQty(new BigDecimal("3"));
		assertThatThrownBy(() -> saveRecord(asReadByTheWindow))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotEditable.toAD_Message());
	}

	@Test
	void entryFieldChangeInStatusOpen_allowed()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");

		pickup.setQty(new BigDecimal("3"));
		pickup.setDescription("two of the four");
		saveRecord(pickup);

		refresh(pickup);
		assertThat(pickup.getQty()).isEqualByComparingTo("3");
		assertThat(pickup.getDescription()).isEqualTo("two of the four");
	}

	@Test
	void partnerChange_proposesTheShipToDefaultOfTheNewPartner()
	{
		final I_M_ReturnPickup pickup = newPickupNotSaved(tyre, "2");
		final I_C_BPartner otherCustomer = bpartner("10002");
		location(otherCustomer);
		final I_C_BPartner_Location otherShipToDefault = location(otherCustomer);
		otherShipToDefault.setIsShipToDefault(true);
		saveRecord(otherShipToDefault);

		pickup.setC_BPartner_ID(otherCustomer.getC_BPartner_ID());
		interceptor.onPartnerChanged(pickup); // callout, as in the window

		assertThat(pickup.getC_BPartner_Location_ID()).isEqualTo(otherShipToDefault.getC_BPartner_Location_ID());
	}

	@Test
	void partnerChange_withoutShipToDefault_clearsTheAddressOfTheOldPartner()
	{
		final I_M_ReturnPickup pickup = newPickupNotSaved(tyre, "2");

		pickup.setC_BPartner_ID(bpartner("10002").getC_BPartner_ID());
		interceptor.onPartnerChanged(pickup);

		assertThat(pickup.getC_BPartner_Location_ID()).isLessThanOrEqualTo(0);
	}

	@Test
	void systemSaveOfSentPickup_keepsItsUom()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		saveRecord(pickup);

		// the product's stock UOM is changed later: a save of the send / result side does not rewrite the sent pickup's UOM
		final I_C_UOM kilo = uom("kg");
		tyre.setC_UOM_ID(kilo.getC_UOM_ID());
		saveRecord(tyre);
		final I_M_ReturnPickup reloaded = load(pickup.getM_ReturnPickup_ID(), I_M_ReturnPickup.class);
		reloaded.setCT_StopKey("20261229-N-1-P-1");
		saveRecord(reloaded);

		refresh(reloaded);
		assertThat(reloaded.getC_UOM_ID()).isEqualTo(pieces.getC_UOM_ID());
	}

	@Test
	void deleteNeverSentOpen_allowed()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");

		InterfaceWrapperHelper.delete(pickup);

		assertThat(POJOLookupMap.get().getRecords(I_M_ReturnPickup.class)).isEmpty();
	}

	@Test
	void deleteWithSnapshotRow_rejected()
	{
		final I_M_ReturnPickup pickup = newPickup(tyre, "2");
		final I_CT_Send send = newInstance(I_CT_Send.class);
		saveRecord(send);
		final I_CT_Send_Planning snapshotRow = newInstance(I_CT_Send_Planning.class);
		snapshotRow.setCT_Send_ID(send.getCT_Send_ID());
		snapshotRow.setM_ReturnPickup_ID(pickup.getM_ReturnPickup_ID());
		saveRecord(snapshotRow);
		// a CT cancel put it back to open: still not deletable, it was sent
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());

		assertThatThrownBy(() -> InterfaceWrapperHelper.delete(pickup))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotDeletable.toAD_Message());

		// not open: not deletable either
		final I_M_ReturnPickup cancelled = newPickup(tyre, "1");
		cancelled.setReturnPickupStatus(ReturnPickupStatus.CANCELLED.getCode());
		saveRecord(cancelled);
		assertThatThrownBy(() -> InterfaceWrapperHelper.delete(cancelled))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotDeletable.toAD_Message());
	}

	private I_M_ReturnPickup newPickup(final I_M_Product product, final String qty)
	{
		final I_M_ReturnPickup pickup = newPickupNotSaved(product, qty);
		saveRecord(pickup);
		return pickup;
	}

	private I_M_ReturnPickup newPickupNotSaved(final I_M_Product product, final String qty)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setC_BPartner_ID(customer.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(customerShipTo.getC_BPartner_Location_ID());
		pickup.setM_Product_ID(product.getM_Product_ID());
		pickup.setQty(new BigDecimal(qty));
		pickup.setReturnPickupStatus(ReturnPickupStatus.OPEN.getCode());
		return pickup;
	}

	private static I_M_InOutLine shipmentLine(final I_C_BPartner bpartner, final I_C_BPartner_Location location, final I_M_Product product, final String qty)
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		shipment.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		shipment.setIsSOTrx(true);
		saveRecord(shipment);

		final I_M_InOutLine line = newInstance(I_M_InOutLine.class);
		line.setM_InOut_ID(shipment.getM_InOut_ID());
		line.setM_Product_ID(product.getM_Product_ID());
		line.setMovementQty(new BigDecimal(qty));
		line.setQtyEntered(new BigDecimal(qty));
		line.setC_UOM_ID(product.getC_UOM_ID());
		saveRecord(line);
		return line;
	}

	private static I_C_UOM uom(final String symbol)
	{
		final I_C_UOM uom = newInstance(I_C_UOM.class);
		uom.setName(symbol);
		uom.setUOMSymbol(symbol);
		saveRecord(uom);
		return uom;
	}

	private static I_M_Product product(final String value, final I_C_UOM uom)
	{
		final I_M_Product product = newInstance(I_M_Product.class);
		product.setValue(value);
		product.setName(value);
		product.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(product);
		return product;
	}

	private static I_C_BPartner bpartner(final String value)
	{
		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue(value);
		bpartner.setName(value);
		saveRecord(bpartner);
		return bpartner;
	}

	private static I_C_BPartner_Location location(final I_C_BPartner bpartner)
	{
		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		location.setIsShipTo(true);
		saveRecord(location);
		return location;
	}
}
