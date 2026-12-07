package de.metas.cucumber.stepdefs.charge;

import de.metas.costing.ChargeId;
import de.metas.cucumber.stepdefs.StepDefData;
import de.metas.cucumber.stepdefs.StepDefDataGetIdAware;
import lombok.NonNull;
import org.compiere.model.I_C_Charge;

/**
 * Stores {@link I_C_Charge} records by identifier alias, enabling cross-step references.
 */
public class C_Charge_StepDefData extends StepDefData<I_C_Charge>
		implements StepDefDataGetIdAware<ChargeId, I_C_Charge>
{
	public C_Charge_StepDefData()
	{
		super(I_C_Charge.class);
	}

	@Override
	public ChargeId extractIdFromRecord(@NonNull final I_C_Charge record)
	{
		return ChargeId.ofRepoId(record.getC_Charge_ID());
	}
}
