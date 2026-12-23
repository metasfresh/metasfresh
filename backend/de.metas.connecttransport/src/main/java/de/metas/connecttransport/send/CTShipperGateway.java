package de.metas.connecttransport.send;

import de.metas.shipping.ShipperGatewayId;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.X_M_Shipper;

/**
 * A shipper is a Connect-Transport shipper if and only if its {@code ShipperGateway} is {@link #ID}.
 */
@UtilityClass
public class CTShipperGateway
{
	public static final ShipperGatewayId ID = ShipperGatewayId.ofString(X_M_Shipper.SHIPPERGATEWAY_ConnectTransport);

	public static boolean isCTShipper(@NonNull final I_M_Shipper shipper)
	{
		return ID.equals(ShipperGatewayId.ofNullableString(shipper.getShipperGateway()));
	}
}
