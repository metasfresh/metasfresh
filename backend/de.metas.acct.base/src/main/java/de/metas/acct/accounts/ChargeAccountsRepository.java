package de.metas.acct.accounts;

import com.google.common.collect.ImmutableMap;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.cache.CCache;
import de.metas.costing.ChargeId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import de.metas.acct.Account;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_Charge_Acct;
import org.springframework.stereotype.Repository;

/**
 * Repository Tables: C_Charge_Acct
 * Repository Cluster: ChargeAccountsRepository
 */
@Repository
public class ChargeAccountsRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private final CCache<ChargeId, ImmutableMap<AcctSchemaId, ChargeAccounts>> cache = CCache.<ChargeId, ImmutableMap<AcctSchemaId, ChargeAccounts>>builder()
			.tableName(I_C_Charge_Acct.Table_Name)
			.cacheMapType(CCache.CacheMapType.LRU)
			.initialCapacity(50)
			.build();

	public ChargeAccounts getAccounts(@NonNull final ChargeId chargeId, @NonNull final AcctSchemaId acctSchemaId)
	{
		final ImmutableMap<AcctSchemaId, ChargeAccounts> map = cache.getOrLoad(chargeId, this::retrieveAccounts);
		final ChargeAccounts accounts = map.get(acctSchemaId);
		if (accounts == null)
		{
			throw new AdempiereException("No Charge accounts defined for " + chargeId + " and " + acctSchemaId);
		}
		return accounts;
	}

	/**
	 * Sets the expense and revenue accounts of the existing {@code C_Charge_Acct} of the given charge and the accounting schema of {@code accounts}.
	 * Counterpart of {@link #getAccounts(ChargeId, AcctSchemaId)}, hence the name.
	 */
	public void updateAccounts(@NonNull final ChargeId chargeId, @NonNull final ChargeAccounts accounts)
	{
		final I_C_Charge_Acct record = queryBL.createQueryBuilder(I_C_Charge_Acct.class)
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID, chargeId)
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_AcctSchema_ID, accounts.getAcctSchemaId())
				.create()
				.firstOnlyNotNull(I_C_Charge_Acct.class);
		final AccountId expenseAccountId = accounts.getCh_Expense_Acct().getAccountId();
		final AccountId revenueAccountId = accounts.getCh_Revenue_Acct().getAccountId();
		record.setCh_Expense_Acct(expenseAccountId.getRepoId());
		record.setCh_Revenue_Acct(revenueAccountId.getRepoId());
		InterfaceWrapperHelper.saveRecord(record);

		// C_Charge_Acct has a composite key, so saving it does not reset this cache
		cache.reset();
	}

	private ImmutableMap<AcctSchemaId, ChargeAccounts> retrieveAccounts(@NonNull final ChargeId chargeId)
	{
		return queryBL.createQueryBuilder(I_C_Charge_Acct.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Charge_Acct.COLUMNNAME_C_Charge_ID, chargeId)
				.create()
				.stream()
				.map(ChargeAccountsRepository::fromRecord)
				.collect(ImmutableMap.toImmutableMap(ChargeAccounts::getAcctSchemaId, accounts -> accounts));
	}

	@NonNull
	private static ChargeAccounts fromRecord(@NonNull final I_C_Charge_Acct record)
	{
		return ChargeAccounts.builder()
				.acctSchemaId(AcctSchemaId.ofRepoId(record.getC_AcctSchema_ID()))
				.Ch_Expense_Acct(Account.of(AccountId.ofRepoId(record.getCh_Expense_Acct()), I_C_Charge_Acct.COLUMNNAME_Ch_Expense_Acct))
				.Ch_Revenue_Acct(Account.of(AccountId.ofRepoId(record.getCh_Revenue_Acct()), I_C_Charge_Acct.COLUMNNAME_Ch_Revenue_Acct))
				.build();
	}

}
