package de.metas.shipping;

import lombok.NonNull;

/**
 * A shipper gateway ({@code M_Shipper.ShipperGateway}) that never provides a carrier tracking URL for a shipment, e.g. one that only
 * transmits the orders to the carrier's planning system. Its shipments' notification e-mails are not held back waiting for a tracking URL.
 * <p>
 * Implementations are Spring beans of the module that owns the gateway.
 */
public interface NoTrackingURLShipperGateway
{
	@NonNull
	ShipperGatewayId getShipperGatewayId();
}
