package de.metas.connecttransport.send.copy;

import de.metas.connecttransport.send.CTShipperGateway;
import de.metas.copy_with_details.CopyRecordFactory;
import de.metas.copy_with_details.OnRecordCopiedListener;
import de.metas.copy_with_details.template.CopyTemplate;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.PO;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * Copying the Connect-Transport shipper does not create a second Connect-Transport shipper: the copy loses the Connect-Transport
 * {@code ShipperGateway}; all other values follow the copy. Done here and not as {@code AD_Column.CloningStrategy} of the core column
 * {@code M_Shipper.ShipperGateway}, because a copy of a shipper of any other gateway (DHL, DPD, ...) must keep its gateway.
 */
@Component
public class CTShipperCopyListener implements OnRecordCopiedListener
{
	@PostConstruct
	public void register()
	{
		CopyRecordFactory.addOnRecordCopiedListener(this);
	}

	@Override
	public void onRecordCopied(@NonNull final PO to, @NonNull final PO from, @NonNull final CopyTemplate template)
	{
		if (!I_M_Shipper.Table_Name.equals(to.get_TableName()))
		{
			return;
		}
		resetConnectTransportGateway(InterfaceWrapperHelper.create(to, I_M_Shipper.class));
	}

	static void resetConnectTransportGateway(@NonNull final I_M_Shipper copy)
	{
		if (CTShipperGateway.isCTShipper(copy))
		{
			copy.setShipperGateway(null);
		}
	}
}
