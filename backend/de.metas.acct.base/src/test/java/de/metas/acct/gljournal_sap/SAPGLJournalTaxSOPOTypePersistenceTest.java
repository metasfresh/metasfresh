package de.metas.acct.gljournal_sap;

import de.metas.acct.Account;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.PostingType;
import de.metas.acct.gljournal_sap.service.SAPGLJournalCurrencyConverter;
import de.metas.acct.gljournal_sap.service.SAPGLJournalLineCreateRequest;
import de.metas.acct.gljournal_sap.service.SAPGLJournalRepository;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.document.dimension.Dimension;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Currency;
import org.compiere.model.ModelValidator;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pins how {@link SAPGLJournal} and the saver ({@code SAPGLJournalLoaderAndSaver}, via {@link SAPGLJournalRepository}) map
 * {@code SAP_GLJournalLine.TaxSOPOType} and {@code SAP_GLJournalLine.SAP_CalculateTax}: request to line, line to record, record back to line.
 * <p>
 * Why a JUnit test and not cucumber: the mapping is pure persistence code without a business flow; the cucumber scenarios of the VAT direction
 * assert the end result (posting) and would also fail for other reasons.
 */
class SAPGLJournalTaxSOPOTypePersistenceTest
{
	private SAPGLJournalRepository repository;
	private SAPGLJournalCurrencyConverter converter;
	private CurrencyId acctCurrencyId;
	private SAPGLJournalId journalId;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		repository = new SAPGLJournalRepository();

		final I_C_Currency currency = newInstance(I_C_Currency.class);
		saveRecord(currency);
		acctCurrencyId = CurrencyId.ofRepoId(currency.getC_Currency_ID());

		converter = mock(SAPGLJournalCurrencyConverter.class);
		when(converter.convertToAcctCurrency(any(Money.class), any()))
				.thenAnswer(invocation -> Money.of(invocation.<Money>getArgument(0).toBigDecimal(), acctCurrencyId));

		final I_SAP_GLJournal header = newInstance(I_SAP_GLJournal.class);
		header.setC_Currency_ID(acctCurrencyId.getRepoId());
		header.setAcct_Currency_ID(acctCurrencyId.getRepoId());
		header.setCurrencyRate(BigDecimal.ZERO);
		header.setDateAcct(TimeUtil.getDay(2026, 12, 7));
		header.setC_DocType_ID(1);
		header.setC_AcctSchema_ID(1);
		header.setPostingType(PostingType.Actual.getCode());
		header.setDocStatus("DR");
		header.setTotalDr(BigDecimal.ZERO);
		header.setTotalCr(BigDecimal.ZERO);
		header.setDescription("test");
		saveRecord(header);
		journalId = SAPGLJournalId.ofRepoId(header.getSAP_GLJournal_ID());
	}

	private SAPGLJournalLineCreateRequest.SAPGLJournalLineCreateRequestBuilder lineRequest()
	{
		return SAPGLJournalLineCreateRequest.builder()
				.postingSign(PostingSign.DEBIT)
				.account(Account.ofId(AccountId.ofRepoId(1)))
				.amount(new BigDecimal("100"))
				.dimension(Dimension.builder().build());
	}

	private SAPGLJournalLine addLineAndSave(final SAPGLJournalLineCreateRequest request)
	{
		final SAPGLJournal journal = repository.getById(journalId);
		journal.addLine(request, converter);
		repository.save(journal);

		final SAPGLJournal reloaded = repository.getById(journalId);
		assertThat(reloaded.getLines()).hasSize(1);
		return reloaded.getLines().get(0);
	}

	@Nested
	class CreateLine
	{
		@Test
		void roundTrip_taxSOPOType_and_explodeToNetAndTaxLines()
		{
			final SAPGLJournalLine line = addLineAndSave(lineRequest()
					.taxSOPOType(TaxSOPOType.SALES)
					.isExplodeToNetAndTaxLines(true)
					.build());

			assertThat(line.getTaxSOPOType()).isEqualTo(TaxSOPOType.SALES);
			assertThat(line.isExplodeToNetAndTaxLines()).isTrue();
		}

		@Test
		void roundTrip_withoutTaxSOPOType()
		{
			final SAPGLJournalLine line = addLineAndSave(lineRequest().build());

			assertThat(line.getTaxSOPOType()).isNull();
			assertThat(line.isExplodeToNetAndTaxLines()).isFalse();
		}

		@Test
		void mapsRequestToDomainLine()
		{
			final SAPGLJournal journal = repository.getById(journalId);
			journal.addLine(lineRequest().taxSOPOType(TaxSOPOType.PURCHASE).isExplodeToNetAndTaxLines(true).build(), converter);

			final SAPGLJournalLine line = journal.getLines().get(0);
			assertThat(line.getTaxSOPOType()).isEqualTo(TaxSOPOType.PURCHASE);
			assertThat(line.isExplodeToNetAndTaxLines()).isTrue();
		}
	}

	@Test
	void getAcctSchemaId_readsHeaderColumn()
	{
		assertThat(repository.getAcctSchemaId(journalId)).isEqualTo(AcctSchemaId.ofRepoId(1));
	}

	@Test
	void save_copiesValueSetByModelInterceptorBackToTheLine()
	{
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new SAP_GLJournalLine());

		final SAPGLJournal journal = repository.getById(journalId);
		journal.addLine(lineRequest().build(), converter);
		assertThat(journal.getLines().get(0).getTaxSOPOType()).isNull();

		repository.save(journal);

		assertThat(journal.getLines().get(0).getTaxSOPOType()).isEqualTo(TaxSOPOType.PURCHASE);
	}

	/** Stands in for the model interceptor that fills the value while the record is saved */
	@Interceptor(I_SAP_GLJournalLine.class)
	public static class SAP_GLJournalLine
	{
		@ModelChange(timings = ModelValidator.TYPE_BEFORE_NEW)
		public void fill(final I_SAP_GLJournalLine record)
		{
			record.setTaxSOPOType(TaxSOPOType.PURCHASE.getCode());
		}
	}
}
