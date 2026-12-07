package de.metas.cucumber.stepdefs.charge;

import de.metas.acct.api.AccountDimension;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.cache.CacheMgt;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDef;
import de.metas.inventory.impl.InventoryBL;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_AD_SysConfig;
import org.compiere.model.I_C_Charge;
import org.compiere.model.I_C_Charge_Acct;
import org.compiere.model.I_C_ElementValue;
import org.compiere.util.Env;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Step definitions for {@link I_C_Charge} records and their {@link I_C_Charge_Acct} accounts.
 */
@RequiredArgsConstructor
public class C_Charge_StepDef
{
	@NonNull private final IAcctSchemaDAO acctSchemaDAO = Services.get(IAcctSchemaDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);

	@NonNull private final C_Charge_StepDefData chargeTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_TaxCategory_StepDef taxCategoryStepDef;

	/** The default-charge sys config as it was before a scenario changed it; restored by {@link #restoreDefaultChargeSysConfig()}. */
	@Nullable private DefaultChargeSysConfigBackup defaultChargeSysConfigBackup;

	/**
	 * Creates a {@code C_Charge} and sets its expense and revenue accounts ({@code C_Charge_Acct.Ch_Expense_Acct},
	 * {@code C_Charge_Acct.Ch_Revenue_Acct}) for the current client's primary accounting schema.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias for cross-step reference<br>
	 *   <b>Name</b> — (optional) charge name; defaults to {@code TEST_<identifier>}; an existing charge of that name is reused (its accounts are set again)<br>
	 *   <b>C_TaxCategory_ID</b> — (optional) tax category identifier or internal name; defaults to the default tax category<br>
	 *   <b>Ch_Expense_Acct</b> — (required, identifier-ref) alias from C_ElementValue_StepDefData<br>
	 *   <b>Ch_Revenue_Acct</b> — (required, identifier-ref) alias from C_ElementValue_StepDefData<br>
	 * @cucumber.depends C_ElementValue_StepDefData, C_Charge_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And metasfresh contains C_Charge:
	 *   | Identifier | Ch_Expense_Acct | Ch_Revenue_Acct |
	 *   | charge_1   | expenseAccount  | revenueAccount  |
	 * </pre>
	 */
	@And("metasfresh contains C_Charge:")
	public void createCharges(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createCharge);
	}

	private void createCharge(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();

		final String name = row.getAsOptionalString("Name").orElseGet(() -> "TEST_" + identifier.getAsString());

		// C_Charge.Name is unique and the test DB is not reset between scenarios: reuse the charge of an earlier scenario
		final I_C_Charge charge = queryBL.createQueryBuilder(I_C_Charge.class)
				.addEqualsFilter(I_C_Charge.COLUMNNAME_Name, name)
				.create()
				.firstOnlyOptional(I_C_Charge.class)
				.orElseGet(() -> createNewCharge(name, row));

		final AcctSchema acctSchema = acctSchemaDAO.getByClientAndOrg(Env.getCtx());
		final I_C_Charge_Acct chargeAcct = queryBL.createQueryBuilder(I_C_Charge_Acct.class)
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID, charge.getC_Charge_ID())
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_AcctSchema_ID, acctSchema.getId())
				.create()
				.firstOnlyNotNull(I_C_Charge_Acct.class);
		chargeAcct.setCh_Expense_Acct(getOrCreateAccountId(acctSchema.getId(), row.getAsIdentifier(I_C_Charge_Acct.COLUMNNAME_Ch_Expense_Acct)).getRepoId());
		chargeAcct.setCh_Revenue_Acct(getOrCreateAccountId(acctSchema.getId(), row.getAsIdentifier(I_C_Charge_Acct.COLUMNNAME_Ch_Revenue_Acct)).getRepoId());
		InterfaceWrapperHelper.saveRecord(chargeAcct);

		CacheMgt.get().reset(I_C_Charge_Acct.Table_Name);

		chargeTable.putOrReplace(identifier, charge);
	}

	private I_C_Charge createNewCharge(@NonNull final String name, @NonNull final DataTableRow row)
	{
		final I_C_Charge newCharge = InterfaceWrapperHelper.newInstance(I_C_Charge.class);
		newCharge.setName(name);
		newCharge.setC_TaxCategory_ID(taxCategoryStepDef.extractTaxCategoryIdOrDefault(row).getRepoId());
		InterfaceWrapperHelper.saveRecord(newCharge); // MCharge.afterSave creates the C_Charge_Acct row
		return newCharge;
	}

	private AccountId getOrCreateAccountId(@NonNull final AcctSchemaId acctSchemaId, @NonNull final StepDefDataIdentifier elementValueIdentifier)
	{
		final I_C_ElementValue elementValue = elementValueTable.get(elementValueIdentifier);
		return accountDAO.getOrCreateOutOfTrx(
						AccountDimension.builder()
								.setAcctSchemaId(acctSchemaId)
								.setC_ElementValue_ID(elementValue.getC_ElementValue_ID())
								.setAD_Client_ID(Env.getAD_Client_ID(Env.getCtx()))
								.setAD_Org_ID(OrgId.ANY.getRepoId())
								.build());
	}

	/**
	 * Makes the given charge the default charge of internal-use inventories (the one
	 * {@code M_HU are disposed:} uses) by setting the sys config
	 * {@code de.metas.adempiere.callout.M_Inventory.QuickInput.C_Charge_ID}. The previous state is restored after the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends C_Charge_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the charge charge_1 is the default internal-use charge
	 * </pre>
	 */
	@And("^the charge (.*) is the default internal-use charge$")
	public void setDefaultInternalUseCharge(@NonNull final String chargeIdentifier)
	{
		final I_C_Charge charge = chargeTable.get(chargeIdentifier);

		if (defaultChargeSysConfigBackup == null)
		{
			final I_AD_SysConfig existing = retrieveSystemLevelSysConfig().orElse(null);
			if (existing != null && !existing.isActive())
			{
				// SysConfigDAO.setValue would write into the inactive row without activating it, so the step would have no effect
				throw new AdempiereException("AD_SysConfig " + InventoryBL.SYSCONFIG_QuickInput_Charge_ID + " exists but is inactive; activate or delete it before running this scenario");
			}
			defaultChargeSysConfigBackup = new DefaultChargeSysConfigBackup(existing != null ? existing.getValue() : null);
		}

		sysConfigBL.setValue(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, charge.getC_Charge_ID(), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		CacheMgt.get().reset(I_AD_SysConfig.Table_Name);
	}

	/**
	 * Puts the default-charge sys config back as it was before the scenario; if the scenario created the row, the row is deleted.
	 * Fires after every scenario, pass or fail.
	 */
	@After
	public void restoreDefaultChargeSysConfig()
	{
		final DefaultChargeSysConfigBackup backup = this.defaultChargeSysConfigBackup;
		this.defaultChargeSysConfigBackup = null;
		if (backup == null)
		{
			return;
		}

		if (backup.getPreviousValue() != null)
		{
			sysConfigBL.setValue(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, backup.getPreviousValue(), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		}
		else
		{
			retrieveSystemLevelSysConfig().ifPresent(InterfaceWrapperHelper::delete);
		}
		CacheMgt.get().reset(I_AD_SysConfig.Table_Name);
	}

	private Optional<I_AD_SysConfig> retrieveSystemLevelSysConfig()
	{
		return queryBL.createQueryBuilder(I_AD_SysConfig.class)
				.addEqualsFilter(I_AD_SysConfig.COLUMNNAME_Name, InventoryBL.SYSCONFIG_QuickInput_Charge_ID)
				.addEqualsFilter(I_AD_SysConfig.COLUMNNAME_AD_Client_ID, ClientId.SYSTEM)
				.addEqualsFilter(I_AD_SysConfig.COLUMNNAME_AD_Org_ID, StepDefConstants.ORG_ID_SYSTEM)
				.create()
				.firstOnlyOptional(I_AD_SysConfig.class);
	}

	@lombok.Value
	private static class DefaultChargeSysConfigBackup
	{
		@Nullable String previousValue;
	}
}
