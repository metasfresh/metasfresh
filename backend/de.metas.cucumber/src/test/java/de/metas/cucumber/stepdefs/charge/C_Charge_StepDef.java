package de.metas.cucumber.stepdefs.charge;

import de.metas.acct.Account;
import de.metas.acct.accounts.ChargeAccounts;
import de.metas.acct.api.AccountDimension;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.acct.accounts.ChargeAccountsRepository;
import de.metas.costing.ChargeId;
import de.metas.costing.impl.ChargeRepository;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDef;
import de.metas.inventory.impl.InventoryBL;
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_C_Charge;
import org.compiere.model.I_C_Charge_Acct;
import org.compiere.model.I_C_ElementValue;
import org.compiere.SpringContextHolder;
import org.compiere.util.Env;

import javax.annotation.Nullable;

/**
 * Step definitions for {@link I_C_Charge} records and their {@link I_C_Charge_Acct} accounts.
 */
@RequiredArgsConstructor
public class C_Charge_StepDef
{
	private static final ClientAndOrgId SYSTEM_LEVEL = ClientAndOrgId.ofClientAndOrg(ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);

	@NonNull private final IAcctSchemaDAO acctSchemaDAO = Services.get(IAcctSchemaDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final ChargeRepository chargeRepository = SpringContextHolder.instance.getBean(ChargeRepository.class);
	@NonNull private final ChargeAccountsRepository chargeAccountsRepository = SpringContextHolder.instance.getBean(ChargeAccountsRepository.class);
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

		// C_Charge.Name is unique per client and the test DB is not reset between scenarios: reuse the charge of an earlier scenario
		final ClientAndOrgId clientAndOrgId = Env.getClientAndOrgId();
		final ChargeId chargeId = chargeRepository.getIdByName(clientAndOrgId.getClientId(), name)
				.orElseGet(() -> chargeRepository.create(clientAndOrgId, name, taxCategoryStepDef.extractTaxCategoryIdOrDefault(row)));

		final AcctSchemaId acctSchemaId = acctSchemaDAO.getAcctSchemaIdByClientAndOrg(clientAndOrgId.getClientId(), clientAndOrgId.getOrgId());
		chargeAccountsRepository.updateAccounts(
				chargeId,
				ChargeAccounts.builder()
						.acctSchemaId(acctSchemaId)
						.Ch_Expense_Acct(getOrCreateAccount(clientAndOrgId, acctSchemaId, row, I_C_Charge_Acct.COLUMNNAME_Ch_Expense_Acct))
						.Ch_Revenue_Acct(getOrCreateAccount(clientAndOrgId, acctSchemaId, row, I_C_Charge_Acct.COLUMNNAME_Ch_Revenue_Acct))
						.build());

		chargeTable.putOrReplace(identifier, chargeRepository.getById(chargeId));
	}

	private Account getOrCreateAccount(
			@NonNull final ClientAndOrgId clientAndOrgId,
			@NonNull final AcctSchemaId acctSchemaId,
			@NonNull final DataTableRow row,
			@NonNull final String accountColumnName)
	{
		final ClientId clientId = clientAndOrgId.getClientId();
		final I_C_ElementValue elementValue = elementValueTable.get(row.getAsIdentifier(accountColumnName));
		final AccountId accountId = accountDAO.getOrCreateOutOfTrx(
				AccountDimension.builder()
						.setAcctSchemaId(acctSchemaId)
						.setC_ElementValue_ID(elementValue.getC_ElementValue_ID())
						.setAD_Client_ID(clientId.getRepoId())
						.setAD_Org_ID(OrgId.ANY.getRepoId())
						.build());
		return Account.of(accountId, accountColumnName);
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
			final String previousValue = sysConfigBL.getRecordValue(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, SYSTEM_LEVEL).orElse(null);
			if (previousValue != null && !sysConfigBL.isRecordActive(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, SYSTEM_LEVEL))
			{
				// SysConfigDAO.setValue would write into the inactive row without activating it, so the step would have no effect
				throw new AdempiereException("AD_SysConfig " + InventoryBL.SYSCONFIG_QuickInput_Charge_ID + " exists but is inactive; activate or delete it before running this scenario");
			}
			defaultChargeSysConfigBackup = new DefaultChargeSysConfigBackup(previousValue);
		}

		setDefaultChargeSysConfig(String.valueOf(charge.getC_Charge_ID()));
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
			setDefaultChargeSysConfig(backup.getPreviousValue());
		}
		else
		{
			sysConfigBL.deleteRecord(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, SYSTEM_LEVEL);
		}
	}

	private void setDefaultChargeSysConfig(@NonNull final String value)
	{
		sysConfigBL.setValue(InventoryBL.SYSCONFIG_QuickInput_Charge_ID, value, SYSTEM_LEVEL.getClientId(), SYSTEM_LEVEL.getOrgId());
	}

	@Value
	private static class DefaultChargeSysConfigBackup
	{
		@Nullable String previousValue;
	}
}
