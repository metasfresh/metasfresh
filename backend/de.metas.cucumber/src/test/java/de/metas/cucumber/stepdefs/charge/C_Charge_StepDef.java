/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.cucumber.stepdefs.charge;

import de.metas.acct.Account;
import de.metas.acct.accounts.ChargeAccounts;
import de.metas.acct.accounts.ChargeAccountsRepository;
import de.metas.acct.api.AccountDimension;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.ChartOfAccountsId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.costing.ChargeId;
import de.metas.costing.impl.ChargeRepository;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDef;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDefData;
import de.metas.elementvalue.ElementValue;
import de.metas.elementvalue.ElementValueService;
import de.metas.inventory.impl.InventoryBL;
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.tax.api.TaxCategoryId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Charge;
import org.compiere.model.I_C_ChargeType;
import org.compiere.model.I_C_Charge_Acct;
import org.compiere.model.I_C_ElementValue;
import org.compiere.model.MAccount;
import org.compiere.util.Env;

import javax.annotation.Nullable;

/**
 * Step definitions for {@code C_Charge}, {@code C_ChargeType} master data and the {@code C_Charge_Acct}
 * per-schema account assignment (charge expense/revenue GL accounts).
 *
 * @see C_Charge_StepDefData
 */
@RequiredArgsConstructor
public class C_Charge_StepDef
{
	private static final ClientAndOrgId SYSTEM_LEVEL = ClientAndOrgId.ofClientAndOrg(ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IAcctSchemaDAO acctSchemaDAO = Services.get(IAcctSchemaDAO.class);
	@NonNull private final ElementValueService elementValueService = SpringContextHolder.instance.getBean(ElementValueService.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final ChargeRepository chargeRepository = SpringContextHolder.instance.getBean(ChargeRepository.class);
	@NonNull private final ChargeAccountsRepository chargeAccountsRepository = SpringContextHolder.instance.getBean(ChargeAccountsRepository.class);
	@NonNull private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);

	private final C_Charge_StepDefData chargeTable;
	private final C_ChargeType_StepDefData chargeTypeTable;
	private final C_TaxCategory_StepDefData taxCategoryTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_TaxCategory_StepDef taxCategoryStepDef;

	/** The default-charge sys config as it was before a scenario changed it; restored by {@link #restoreDefaultChargeSysConfig()}. */
	@Nullable private DefaultChargeSysConfigBackup defaultChargeSysConfigBackup;

	/**
	 * Creates one {@link I_C_ChargeType} record per data-table row.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias for cross-step reference<br>
	 *   <b>Value</b> — (optional) search key; auto-generated from identifier if absent<br>
	 *   <b>Name</b> — (optional) name; auto-generated from identifier if absent<br>
	 * @cucumber.depends C_ChargeType_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And metasfresh contains C_ChargeType:
	 *   | Identifier  |
	 *   | chargeType1 |
	 * </pre>
	 */
	@And("metasfresh contains C_ChargeType:")
	public void createC_ChargeTypes(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createChargeType);
	}

	private void createChargeType(@NonNull final DataTableRow row)
	{
		final ValueAndName valueAndName = row.suggestValueAndName();
		final String value = row.getAsOptionalString(I_C_ChargeType.COLUMNNAME_Value).orElseGet(valueAndName::getValue);
		final String name = row.getAsOptionalString(I_C_ChargeType.COLUMNNAME_Name).orElseGet(valueAndName::getName);

		final I_C_ChargeType chargeTypeRecord = InterfaceWrapperHelper.newInstance(I_C_ChargeType.class);
		chargeTypeRecord.setValue(value);
		chargeTypeRecord.setName(name);
		InterfaceWrapperHelper.saveRecord(chargeTypeRecord);

		row.getAsOptionalIdentifier().ifPresent(identifier -> chargeTypeTable.put(identifier, chargeTypeRecord));
	}

	/**
	 * Creates charges, in one of two forms selected by the columns of the data table.
	 * <p>
	 * With a {@code C_ChargeType_ID} column: creates one {@link I_C_Charge} record per row, of the given charge type.
	 * <p>
	 * Without it: creates a {@code C_Charge} and sets its expense and revenue accounts ({@code C_Charge_Acct.Ch_Expense_Acct},
	 * {@code C_Charge_Acct.Ch_Revenue_Acct}) for the accounting schema of the current client and org; an existing charge of the
	 * same name is reused (its accounts are set again).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias for cross-step reference<br>
	 *   <b>Name</b> — (optional) name; with C_ChargeType_ID auto-generated from identifier if absent, without it defaults to {@code TEST_<identifier>}<br>
	 *   <b>C_ChargeType_ID</b> — (identifier-ref) the charge's type; selects the first form<br>
	 *   <b>OPT.C_TaxCategory_ID</b> — (optional, identifier-ref) tax category; first form only<br>
	 *   <b>C_TaxCategory_ID</b> — (optional) tax category identifier or internal name, defaults to the default tax category; second form only<br>
	 *   <b>Ch_Expense_Acct</b> — (required in the second form, identifier-ref) alias from C_ElementValue_StepDefData<br>
	 *   <b>Ch_Revenue_Acct</b> — (required in the second form, identifier-ref) alias from C_ElementValue_StepDefData<br>
	 * @cucumber.depends C_Charge_StepDefData, C_ChargeType_StepDefData, C_TaxCategory_StepDefData, C_ElementValue_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And metasfresh contains C_Charge:
	 *   | Identifier | Name                     | C_ChargeType_ID.Identifier |
	 *   | charge1    | Cash Withdrawal Charge 1 | chargeType1                |
	 *
	 * And metasfresh contains C_Charge:
	 *   | Identifier | Ch_Expense_Acct | Ch_Revenue_Acct |
	 *   | charge_1   | expenseAccount  | revenueAccount  |
	 * </pre>
	 */
	@And("metasfresh contains C_Charge:")
	public void createC_Charges(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			if (row.getAsOptionalIdentifier(I_C_Charge.COLUMNNAME_C_ChargeType_ID).isPresent())
			{
				createChargeOfType(row);
			}
			else
			{
				createChargeWithAccounts(row);
			}
		});
	}

	private void createChargeOfType(@NonNull final DataTableRow row)
	{
		final ValueAndName valueAndName = row.suggestValueAndName();
		final String name = row.getAsOptionalString(I_C_Charge.COLUMNNAME_Name).orElseGet(valueAndName::getName);

		final I_C_ChargeType chargeType = row.getAsIdentifier(I_C_Charge.COLUMNNAME_C_ChargeType_ID).lookupNotNullIn(chargeTypeTable);

		final I_C_Charge chargeRecord = InterfaceWrapperHelper.newInstance(I_C_Charge.class);
		chargeRecord.setName(name);
		chargeRecord.setC_ChargeType_ID(chargeType.getC_ChargeType_ID());

		row.getAsOptionalIdentifier(I_C_Charge.COLUMNNAME_C_TaxCategory_ID)
				.map(identifier -> identifier.lookupNotNullIdIn(taxCategoryTable))
				.map(TaxCategoryId::getRepoId)
				.ifPresent(chargeRecord::setC_TaxCategory_ID);

		InterfaceWrapperHelper.saveRecord(chargeRecord);

		row.getAsOptionalIdentifier().ifPresent(identifier -> chargeTable.put(identifier, chargeRecord));
	}

	/**
	 * Sets the expense and revenue GL accounts of an existing {@code C_Charge_Acct} row (materialized
	 * automatically from the schema's {@code C_AcctSchema_Default} accounts when the {@code C_Charge} was created) for the current
	 * client's default accounting schema. The accounts are given by {@code C_ElementValue.Value} and
	 * resolved (get-or-create the natural-account {@code C_ValidCombination}) against that schema's
	 * chart of accounts.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Charge_ID</b> — (required, identifier-ref) the charge whose accounts are set<br>
	 *   <b>Ch_Expense_Acct</b> — (required) {@code C_ElementValue.Value} of the expense account (DR side)<br>
	 *   <b>Ch_Revenue_Acct</b> — (required) {@code C_ElementValue.Value} of the revenue account (CR side)<br>
	 * @cucumber.depends C_Charge_StepDefData; the {@code C_ElementValue} rows named by
	 *   {@code Ch_Expense_Acct}/{@code Ch_Revenue_Acct} must already exist (e.g. via
	 *   {@code metasfresh contains C_ElementValues:})
	 * @cucumber.example
	 * <pre>
	 * And C_Charge_Acct is set for:
	 *   | C_Charge_ID.Identifier | Ch_Expense_Acct | Ch_Revenue_Acct |
	 *   | charge1                | 600100          | 400100          |
	 * </pre>
	 */
	@And("C_Charge_Acct is set for:")
	public void setC_Charge_Acct(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::setChargeAcct);
	}

	private void setChargeAcct(@NonNull final DataTableRow row)
	{
		final ChargeId chargeId = row.getAsIdentifier(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID).lookupNotNullIdIn(chargeTable);

		final AcctSchema acctSchema = acctSchemaDAO.getByClientAndOrg(Env.getCtx());
		final AcctSchemaId acctSchemaId = acctSchema.getId();
		final ChartOfAccountsId chartOfAccountsId = acctSchema.getChartOfAccountsId();

		final AccountId expenseAccountId = resolveAccountId(row.getAsString(I_C_Charge_Acct.COLUMNNAME_Ch_Expense_Acct), chartOfAccountsId, acctSchemaId);
		final AccountId revenueAccountId = resolveAccountId(row.getAsString(I_C_Charge_Acct.COLUMNNAME_Ch_Revenue_Acct), chartOfAccountsId, acctSchemaId);

		final I_C_Charge_Acct chargeAcctRecord = queryBL.createQueryBuilder(I_C_Charge_Acct.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID, chargeId)
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_AcctSchema_ID, acctSchemaId)
				.create()
				.firstOnlyOrNull(I_C_Charge_Acct.class);

		final I_C_Charge_Acct recordToSave;
		if (chargeAcctRecord != null)
		{
			recordToSave = chargeAcctRecord;
		}
		else
		{
			// The C_Charge_Acct row is normally auto-materialized (with the schema default accounts) when the
			// C_Charge is created; create it here as a fallback in case that materialization is absent.
			recordToSave = InterfaceWrapperHelper.newInstance(I_C_Charge_Acct.class);
			recordToSave.setC_Charge_ID(chargeId.getRepoId());
			recordToSave.setC_AcctSchema_ID(acctSchemaId.getRepoId());
		}

		recordToSave.setCh_Expense_Acct(expenseAccountId.getRepoId());
		recordToSave.setCh_Revenue_Acct(revenueAccountId.getRepoId());
		InterfaceWrapperHelper.saveRecord(recordToSave);
	}

	/**
	 * Deactivates the charge's {@code C_Charge_Acct} row of the current client's default accounting schema — as a user
	 * does by unticking "Active" on the charge's accounting tab — so the charge has no account mapping and a document
	 * posting against it fails.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends C_Charge_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the C_Charge_Acct of charge unmapped is deactivated
	 * </pre>
	 */
	@And("^the C_Charge_Acct of charge (\\S+) is deactivated$")
	public void deactivateC_Charge_Acct(@NonNull final String chargeIdentifier)
	{
		final ChargeId chargeId = chargeTable.getId(StepDefDataIdentifier.ofString(chargeIdentifier));
		final AcctSchemaId acctSchemaId = acctSchemaDAO.getByClientAndOrg(Env.getCtx()).getId();

		final I_C_Charge_Acct chargeAcctRecord = queryBL.createQueryBuilder(I_C_Charge_Acct.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID, chargeId)
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_AcctSchema_ID, acctSchemaId)
				.create()
				.firstOnlyNotNull(I_C_Charge_Acct.class);

		chargeAcctRecord.setIsActive(false);
		InterfaceWrapperHelper.saveRecord(chargeAcctRecord);
	}

	private AccountId resolveAccountId(
			@NonNull final String elementValueValue,
			@NonNull final ChartOfAccountsId chartOfAccountsId,
			@NonNull final AcctSchemaId acctSchemaId)
	{
		final ElementValueId elementValueId = elementValueService.getByAccountNo(elementValueValue, chartOfAccountsId)
				.map(ElementValue::getId)
				.orElseThrow(() -> new AdempiereException("No C_ElementValue found for Value=" + elementValueValue + " in " + chartOfAccountsId));

		final AccountDimension dimension = AccountDimension.builder()
				.setAcctSchemaId(acctSchemaId)
				.setAD_Client_ID(Env.getAD_Client_ID(Env.getCtx()))
				.setAD_Org_ID(0) // natural account combination, valid for any org
				.setC_ElementValue_ID(elementValueId.getRepoId())
				.build();

		final MAccount account = MAccount.get(Env.getCtx(), dimension);
		return AccountId.ofRepoId(account.getC_ValidCombination_ID());
	}

	private void createChargeWithAccounts(@NonNull final DataTableRow row)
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
