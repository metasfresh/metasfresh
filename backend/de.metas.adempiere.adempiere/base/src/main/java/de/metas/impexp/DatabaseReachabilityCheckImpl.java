package de.metas.impexp;

import org.adempiere.ad.trx.api.ITrx;
import org.compiere.util.DB;
import org.springframework.stereotype.Component;

/**
 * Production {@link DatabaseReachabilityCheck}: runs a trivial query outside any transaction.
 */
@Component
public class DatabaseReachabilityCheckImpl implements DatabaseReachabilityCheck
{
	@Override
	public void assertReachable()
	{
		DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT 1");
	}
}
