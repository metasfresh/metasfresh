package de.metas.banking.cashjournal;

import de.metas.i18n.AdMessageKey;
import lombok.experimental.UtilityClass;

@UtilityClass
public class CashJournalMessages
{
	public static final AdMessageKey TAX_WITHOUT_ACCOUNT = AdMessageKey.of("de.metas.banking.CashJournal.TaxWithoutAccount");
	public static final AdMessageKey ACCOUNT_WITH_OTHER_REFERENCE = AdMessageKey.of("de.metas.banking.CashJournal.AccountWithOtherReference");
	public static final AdMessageKey TAX_DIRECTION_MISMATCH = AdMessageKey.of("de.metas.banking.CashJournal.TaxDirectionMismatch");
	public static final AdMessageKey TAX_DIRECTION_MISMATCH_ON_COMPLETE = AdMessageKey.of("de.metas.banking.CashJournal.TaxDirectionMismatchOnComplete");
	public static final AdMessageKey ACCOUNT_TAX_NOT_CASH = AdMessageKey.of("de.metas.banking.CashJournal.AccountTaxNotCashJournal");
	public static final AdMessageKey DUPLICATE_DAY = AdMessageKey.of("de.metas.banking.CashJournal.DuplicateDay");
	public static final AdMessageKey DAY_COMPLETED = AdMessageKey.of("de.metas.banking.CashJournal.DayCompleted");
	public static final AdMessageKey LATER_EXISTS = AdMessageKey.of("de.metas.banking.CashJournal.LaterExists");
	public static final AdMessageKey BOX_DAY_FIXED = AdMessageKey.of("de.metas.banking.CashJournal.BoxAndDayFixed");
	public static final AdMessageKey DIRECTION_PURCHASE = AdMessageKey.of("de.metas.banking.CashJournal.Direction.Purchase");
	public static final AdMessageKey DIRECTION_SALES = AdMessageKey.of("de.metas.banking.CashJournal.Direction.Sales");
}
