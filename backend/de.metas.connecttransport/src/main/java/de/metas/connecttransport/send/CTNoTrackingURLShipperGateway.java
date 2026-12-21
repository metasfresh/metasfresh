package de.metas.connecttransport.send;

import de.metas.shipping.NoTrackingURLShipperGateway;
import de.metas.shipping.ShipperGatewayId;
import lombok.NonNull;
import org.springframework.stereotype.Component;

/**
 * Connect-Transport only receives the orders for its tour planning; it returns no tracking URL, so the shipment notification e-mail of a
 * Connect-Transport shipper is not held back waiting for one.
 */
@Component
public class CTNoTrackingURLShipperGateway implements NoTrackingURLShipperGateway
{
	@Override
	@NonNull
	public ShipperGatewayId getShipperGatewayId()
	{
		return CTShipperGateway.ID;
	}
}
