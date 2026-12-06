package de.metas.cucumber.stepdefs.connecttransport;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.cucumber.stepdefs.StepDefData;

/**
 * Identifiers of {@code CT_Send} records (the sends of a Connect-Transport run).
 * <p>
 * Having a dedicated class helps the IoC framework inject the right instance, if a step-def needs more than one.
 *
 * @see CT_Send_StepDef
 */
public class CT_StepDefData extends StepDefData<I_CT_Send>
{
	public CT_StepDefData()
	{
		super(I_CT_Send.class);
	}
}
