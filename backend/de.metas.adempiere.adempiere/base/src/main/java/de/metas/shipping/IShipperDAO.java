package de.metas.shipping;

import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPartnerId;
import de.metas.i18n.ExplainedOptional;
import de.metas.i18n.ITranslatableString;
import de.metas.organization.OrgId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.adempiere.service.ClientId;
import org.compiere.model.I_M_Shipper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * @author tsa
 */
public interface IShipperDAO extends ISingletonService
{

	@NonNull
	Optional<ShipperId> getShipperIdByShipperPartnerId(BPartnerId shipperPartnerId);

	ShipperId getDefault(ClientId clientId);

	ITranslatableString getShipperName(ShipperId shipperId);

	I_M_Shipper getById(ShipperId id);

	/** Like {@link #getById}, but reads in the current transaction. */
	I_M_Shipper getByIdInTrx(@NonNull ShipperId id);

	/** Like {@link #getByIds}, but reads in the current transaction and returns inactive shippers too. */
	List<I_M_Shipper> getByIdsInTrxIncludingInactive(@NonNull Set<ShipperId> shipperIds);

	Optional<ShipperId> getShipperIdByValue(String value, OrgId orgId);

	Optional<I_M_Shipper> getByName(String name);

	Map<ShipperId, I_M_Shipper> getByIds(Set<ShipperId> shipperIds);

	ImmutableMap<String, I_M_Shipper> getByInternalName(Set<String> internalNameSet);

	ExplainedOptional<ShipperGatewayId> getShipperGatewayId(ShipperId shipperId);
}
