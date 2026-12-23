package de.metas.banking.cashjournal;

import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.tax.api.SOPOType;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CashJournalLineChecksTest
{
	@Nested
	class directionOf
	{
		@Test
		void negativeAmount_isPurchase()
		{
			assertThat(CashJournalLineChecks.directionOf(new BigDecimal("-23.00"))).contains(TaxSOPOType.PURCHASE);
		}

		@Test
		void positiveAmount_isSales()
		{
			assertThat(CashJournalLineChecks.directionOf(new BigDecimal("23.00"))).contains(TaxSOPOType.SALES);
		}

		@Test
		void zeroAmount_hasNoDirection()
		{
			assertThat(CashJournalLineChecks.directionOf(new BigDecimal("0.00"))).isEmpty();
		}

		@Test
		void nullAmount_hasNoDirection()
		{
			assertThat(CashJournalLineChecks.directionOf(null)).isEmpty();
		}
	}

	@Nested
	class isTaxFitting
	{
		@Test
		void bothTax_fitsEveryDirection()
		{
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.BOTH, TaxSOPOType.PURCHASE)).isTrue();
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.BOTH, TaxSOPOType.SALES)).isTrue();
		}

		@Test
		void purchaseTax_fitsOnlyPurchase()
		{
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.PURCHASE_TAX, TaxSOPOType.PURCHASE)).isTrue();
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.PURCHASE_TAX, TaxSOPOType.SALES)).isFalse();
		}

		@Test
		void salesTax_fitsOnlySales()
		{
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.SALES_TAX, TaxSOPOType.SALES)).isTrue();
			assertThat(CashJournalLineChecks.isTaxFitting(SOPOType.SALES_TAX, TaxSOPOType.PURCHASE)).isFalse();
		}
	}
}
