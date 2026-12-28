package de.metas.connecttransport.pickup.interceptor;

import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.callout.annotations.Callout;
import org.adempiere.ad.callout.annotations.CalloutMethod;
import org.adempiere.ad.callout.spi.IProgramaticCalloutProvider;
import org.adempiere.ad.modelvalidator.annotations.Init;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;

/**
 * Entry defaults and the edit / delete rules of a return pickup:
 * <ul>
 * <li>the original shipment line fills partner, ship-to, product and quantity; the UOM is always the product's stock UOM;</li>
 * <li>the entry fields and the active flag can be changed only while the <b>stored</b> status is open: the check locks the stored row, so it waits for a send that
 * is keying the pickup and then sees its status;</li>
 * <li>a pickup can be deleted only if it is open and was never sent (no snapshot row), so the snapshot's reference never breaks.</li>
 * </ul>
 * The callouts fill the window's fields as they are entered (the UOM is read-only and mandatory there); the save does the same for records
 * written without the window.
 */
@Interceptor(I_M_ReturnPickup.class)
@Callout(I_M_ReturnPickup.class)
@Component
@RequiredArgsConstructor
public class M_ReturnPickup
{
	private static final ImmutableSet<String> ENTRY_COLUMNS = ImmutableSet.of(
			I_M_ReturnPickup.COLUMNNAME_C_BPartner_ID,
			I_M_ReturnPickup.COLUMNNAME_C_BPartner_Location_ID,
			I_M_ReturnPickup.COLUMNNAME_M_InOutLine_ID,
			I_M_ReturnPickup.COLUMNNAME_M_Product_ID,
			I_M_ReturnPickup.COLUMNNAME_Qty,
			I_M_ReturnPickup.COLUMNNAME_C_UOM_ID,
			I_M_ReturnPickup.COLUMNNAME_Description,
			// an inactive pickup is in no file and gets no result: once sent, it stays active
			I_M_ReturnPickup.COLUMNNAME_IsActive);

	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	private final IProgramaticCalloutProvider programaticCalloutProvider = Services.get(IProgramaticCalloutProvider.class);
	@NonNull private final ReturnPickupRepository returnPickupRepository;

	@Init
	public void registerCallouts()
	{
		programaticCalloutProvider.registerAnnotatedCallout(this);
	}

	@CalloutMethod(columnNames = I_M_ReturnPickup.COLUMNNAME_M_InOutLine_ID)
	public void onShipmentLineChanged(@NonNull final I_M_ReturnPickup pickup)
	{
		final ShipmentLine shipmentLine = getShipmentLineOrNull(pickup);
		if (shipmentLine == null)
		{
			return;
		}
		final I_M_InOut shipment = shipmentLine.getShipment();
		pickup.setC_BPartner_ID(shipment.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(shipment.getC_BPartner_Location_ID());
		pickup.setM_Product_ID(shipmentLine.getLine().getM_Product_ID());
		pickup.setQty(shipmentLine.getLine().getMovementQty());
		setStockUom(pickup);
	}

	/**
	 * A shipment line of another partner does not stay on the pickup (its lookup offers only the partner's lines); an address of another partner
	 * neither: the new partner's ship-to default is proposed, without one the address is cleared.
	 */
	@CalloutMethod(columnNames = I_M_ReturnPickup.COLUMNNAME_C_BPartner_ID)
	public void onPartnerChanged(@NonNull final I_M_ReturnPickup pickup)
	{
		final ShipmentLine shipmentLine = getShipmentLineOrNull(pickup);
		if (shipmentLine != null && shipmentLine.getShipment().getC_BPartner_ID() != pickup.getC_BPartner_ID())
		{
			pickup.setM_InOutLine_ID(-1);
		}

		final BPartnerId partnerId = BPartnerId.ofRepoIdOrNull(pickup.getC_BPartner_ID());
		if (partnerId == null)
		{
			pickup.setC_BPartner_Location_ID(-1);
		}
		else if (!isLocationOfPartner(pickup))
		{
			final BPartnerLocationId shipToDefault = bpartnerDAO.getShiptoDefaultLocationIdByBpartnerId(partnerId);
			pickup.setC_BPartner_Location_ID(shipToDefault != null ? shipToDefault.getRepoId() : -1);
		}
	}

	/** A shipment line of another product does not stay on the pickup: the customer return would point at a line of another product. */
	@CalloutMethod(columnNames = I_M_ReturnPickup.COLUMNNAME_M_Product_ID)
	public void onProductChanged(@NonNull final I_M_ReturnPickup pickup)
	{
		final ShipmentLine shipmentLine = getShipmentLineOrNull(pickup);
		if (shipmentLine != null && shipmentLine.getLine().getM_Product_ID() != pickup.getM_Product_ID())
		{
			pickup.setM_InOutLine_ID(-1);
		}
		setStockUom(pickup);
	}

	/** Only an entry (new, or an entry field changed): a save of the send / result side neither validates nor defaults anything. */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE })
	public void beforeSave(@NonNull final I_M_ReturnPickup pickup)
	{
		if (!InterfaceWrapperHelper.isNew(pickup))
		{
			if (!InterfaceWrapperHelper.isValueChanged(pickup, ENTRY_COLUMNS))
			{
				return;
			}
			assertStoredStatusIsOpen(pickup, ReturnPickupConstants.MSG_ReturnPickupNotEditable);
		}

		fillFromShipmentLineIfNotSet(pickup);
		setStockUom(pickup);

		final BigDecimal qty = pickup.getQty();
		if (qty == null || qty.signum() <= 0)
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupQtyNotPositive).markAsUserValidationError();
		}

		if (!isLocationOfPartner(pickup))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupLocationOfOtherPartner).markAsUserValidationError();
		}
	}

	/** the lookup is by the pickup's partner: a location of another partner is not found */
	private boolean isLocationOfPartner(@NonNull final I_M_ReturnPickup pickup)
	{
		final BPartnerLocationId locationId = BPartnerLocationId.ofRepoIdOrNull(pickup.getC_BPartner_ID(), pickup.getC_BPartner_Location_ID());
		return locationId != null && bpartnerDAO.getBPartnerLocationByIdEvenInactive(locationId) != null;
	}

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_DELETE)
	public void beforeDelete(@NonNull final I_M_ReturnPickup pickup)
	{
		assertStoredStatusIsOpen(pickup, ReturnPickupConstants.MSG_ReturnPickupNotDeletable);
		if (returnPickupRepository.existsInSnapshot(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID())))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotDeletable).markAsUserValidationError();
		}
	}

	private void assertStoredStatusIsOpen(@NonNull final I_M_ReturnPickup pickup, @NonNull final AdMessageKey message)
	{
		final ReturnPickupStatus storedStatus = returnPickupRepository.getStoredStatusForUpdate(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()));
		if (storedStatus != ReturnPickupStatus.OPEN)
		{
			throw new AdempiereException(message).markAsUserValidationError();
		}
	}

	/** Without the window (no callout): the shipment line fills what is not entered. */
	private void fillFromShipmentLineIfNotSet(@NonNull final I_M_ReturnPickup pickup)
	{
		final ShipmentLine shipmentLine = getShipmentLineOrNull(pickup);
		if (shipmentLine == null)
		{
			return;
		}
		final I_M_InOut shipment = shipmentLine.getShipment();
		if (pickup.getC_BPartner_ID() <= 0)
		{
			pickup.setC_BPartner_ID(shipment.getC_BPartner_ID());
		}
		if (pickup.getC_BPartner_Location_ID() <= 0)
		{
			pickup.setC_BPartner_Location_ID(shipment.getC_BPartner_Location_ID());
		}
		if (pickup.getM_Product_ID() <= 0)
		{
			pickup.setM_Product_ID(shipmentLine.getLine().getM_Product_ID());
		}
		if (pickup.getQty() == null || pickup.getQty().signum() == 0)
		{
			pickup.setQty(shipmentLine.getLine().getMovementQty());
		}
	}

	private void setStockUom(@NonNull final I_M_ReturnPickup pickup)
	{
		final ProductId productId = ProductId.ofRepoIdOrNull(pickup.getM_Product_ID());
		if (productId != null)
		{
			pickup.setC_UOM_ID(productBL.getStockUOMId(productId).getRepoId());
		}
	}

	@Nullable
	private ShipmentLine getShipmentLineOrNull(@NonNull final I_M_ReturnPickup pickup)
	{
		final InOutLineId lineId = InOutLineId.ofRepoIdOrNull(pickup.getM_InOutLine_ID());
		if (lineId == null)
		{
			return null;
		}
		final I_M_InOutLine line = inOutDAO.getLineByIdInTrx(lineId);
		return new ShipmentLine(line, inOutDAO.getById(InOutId.ofRepoId(line.getM_InOut_ID())));
	}

	@Value
	private static class ShipmentLine
	{
		@NonNull I_M_InOutLine line;
		@NonNull I_M_InOut shipment;
	}
}
