package de.metas.connecttransport.send.copy;

import de.metas.connecttransport.send.CTShipperGateway;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.X_M_Shipper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Copying the Connect-Transport shipper does not create a second Connect-Transport shipper: the copy loses the Connect-Transport gateway
 * (the other settings follow the copy). Shippers of other gateways keep their gateway when copied.
 */
public class CTShipperCopyListenerTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void copyOfTheCTShipper_isNotACTShipper()
	{
		final I_M_Shipper copy = newInstance(I_M_Shipper.class);
		copy.setShipperGateway(CTShipperGateway.ID.toJson());

		CTShipperCopyListener.resetConnectTransportGateway(copy);

		assertThat(copy.getShipperGateway()).isNull();
		assertThat(CTShipperGateway.isCTShipper(copy)).isFalse();
	}

	@Test
	public void copyOfAShipperOfAnotherGateway_keepsItsGateway()
	{
		final I_M_Shipper copy = newInstance(I_M_Shipper.class);
		copy.setShipperGateway(X_M_Shipper.SHIPPERGATEWAY_DHL);

		CTShipperCopyListener.resetConnectTransportGateway(copy);

		assertThat(copy.getShipperGateway()).isEqualTo(X_M_Shipper.SHIPPERGATEWAY_DHL);
	}
}
