package de.metas.cucumber.stepdefs.connecttransport;

import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.cucumber.stepdefs.StepDefData;

/**
 * Identifiers of {@code M_ReturnPickup} records (the return pickups Connect-Transport collects with a delivery).
 * <p>
 * Having a dedicated class helps the IoC framework inject the right instance, if a step-def needs more than one.
 *
 * @see CT_ReturnPickup_StepDef
 */
public class M_ReturnPickup_StepDefData extends StepDefData<I_M_ReturnPickup>
{
	public M_ReturnPickup_StepDefData()
	{
		super(I_M_ReturnPickup.class);
	}
}
