package de.metas.acct.accounts;

import com.google.common.collect.ImmutableMap;
import de.metas.acct.Account;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.cache.CCache;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_Tax_Acct;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository Tables: C_Tax_Acct
 * <p>
 * Repository Cluster: TaxAccountsRepository
 */
@Repository
public class TaxAccountsRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private final CCache<TaxId, ImmutableMap<AcctSchemaId, TaxAccounts>> cache = CCache.<TaxId, ImmutableMap<AcctSchemaId, TaxAccounts>>builder()
			.tableName(I_C_Tax_Acct.Table_Name)
			.cacheMapType(CCache.CacheMapType.LRU)
			.initialCapacity(100)
			.build();

	public TaxAccounts getAccounts(@NonNull final TaxId taxId, @NonNull final AcctSchemaId acctSchemaId)
	{
		return getAccountsIfExists(taxId, acctSchemaId)
				.orElseThrow(() -> new AdempiereException("No Tax accounts defined for " + taxId + " and " + acctSchemaId));
	}

	/**
	 * @return the tax accounts, or empty when there is no {@code C_Tax_Acct} row for the tax and the accounting schema
	 */
	public Optional<TaxAccounts> getAccountsIfExists(@NonNull final TaxId taxId, @NonNull final AcctSchemaId acctSchemaId)
	{
		final ImmutableMap<AcctSchemaId, TaxAccounts> map = cache.getOrLoad(taxId, this::retrieveAccounts);
		return Optional.ofNullable(map.get(acctSchemaId));
	}

	/**
	 * Sets {@code C_Tax_Acct.T_Due_Acct} and {@code C_Tax_Acct.T_Credit_Acct} of the existing {@code C_Tax_Acct} row of the tax and the accounting schema;
	 * the other accounts stay as they are.
	 *
	 * @throws AdempiereException if there is no {@code C_Tax_Acct} row for the tax and the accounting schema
	 */
	public void updateDueAndCreditAccounts(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@NonNull final TaxDueAndCreditAccountIds accountIds)
	{
		final I_C_Tax_Acct record = queryBL.createQueryBuilder(I_C_Tax_Acct.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Tax_Acct.COLUMNNAME_C_Tax_ID, taxId)
				.addEqualsFilter(I_C_Tax_Acct.COLUMNNAME_C_AcctSchema_ID, acctSchemaId)
				.create()
				.firstOnly(I_C_Tax_Acct.class);
		if (record == null)
		{
			throw new AdempiereException("No Tax accounts defined for " + taxId + " and " + acctSchemaId);
		}

		record.setT_Due_Acct(accountIds.getDueAccountId().getRepoId());
		record.setT_Credit_Acct(accountIds.getCreditAccountId().getRepoId());
		InterfaceWrapperHelper.saveRecord(record);

		cache.remove(taxId);
	}

	private ImmutableMap<AcctSchemaId, TaxAccounts> retrieveAccounts(@NonNull final TaxId taxId)
	{
		return queryBL.createQueryBuilder(I_C_Tax_Acct.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Tax_Acct.COLUMNNAME_C_Tax_ID, taxId)
				.create()
				.stream()
				.map(TaxAccountsRepository::fromRecord)
				.collect(ImmutableMap.toImmutableMap(TaxAccounts::getAcctSchemaId, accounts -> accounts));
	}

	@NonNull
	private static TaxAccounts fromRecord(@NonNull final I_C_Tax_Acct record)
	{
		return TaxAccounts.builder()
				.acctSchemaId(AcctSchemaId.ofRepoId(record.getC_AcctSchema_ID()))
				.T_Due_Acct(Account.of(AccountId.ofRepoId(record.getT_Due_Acct()), TaxAcctType.TaxDue))
				.T_Liability_Acct(Account.of(AccountId.ofRepoId(record.getT_Liability_Acct()), TaxAcctType.TaxLiability))
				.T_Credit_Acct(Account.of(AccountId.ofRepoId(record.getT_Credit_Acct()), TaxAcctType.TaxCredit))
				.T_Receivables_Acct(Account.of(AccountId.ofRepoId(record.getT_Receivables_Acct()), TaxAcctType.TaxReceivables))
				.T_Expense_Acct(Account.optionalOfRepoId(record.getT_Expense_Acct(), TaxAcctType.TaxExpense))
				.T_Revenue_Acct(Account.optionalOfRepoId(record.getT_Revenue_Acct(), TaxAcctType.T_Revenue_Acct))
				.T_PayDiscount_Exp_Acct(Account.optionalOfRepoId(record.getT_PayDiscount_Exp_Acct(), TaxAcctType.T_PayDiscount_Exp_Acct))
				.T_PayDiscount_Rev_Acct(Account.optionalOfRepoId(record.getT_PayDiscount_Rev_Acct(), TaxAcctType.T_PayDiscount_Rev_Acct))
				.build();
	}

}
