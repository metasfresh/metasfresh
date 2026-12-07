package de.metas.acct.gljournal_sap.callout;

import de.metas.acct.gljournal_sap.SAPGLJournalCurrencyConversionCtx;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.service.SAPGLJournalCurrencyConverter;
import de.metas.acct.gljournal_sap.service.SAPGLJournalRepository;
import de.metas.acct.gljournal_sap.service.SAPGLJournalService;
import de.metas.acct.gljournal_sap.service.SAPGLJournalTaxSOPOTypeService;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Currency;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pins that the callout takes the conversion context from the line's header ({@code SAP_GLJournal}).
 * <p>
 * Why a JUnit test and not cucumber: cucumber has no step that runs a callout; the webui callout path itself is covered by UI tests.
 */
class SAP_GLJournalLineCalloutTest
{
	private SAPGLJournalCurrencyConverter converter;
	private SAPGLJournalService service;
	private SAP_GLJournalLine callout;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		converter = mock(SAPGLJournalCurrencyConverter.class);
		service = mock(SAPGLJournalService.class);
		when(service.getCurrencyConverter()).thenReturn(converter);
		// the real repository reads the saved header from the DB, as in production
		final SAPGLJournalRepository repository = new SAPGLJournalRepository();
		when(service.getCurrencyConversionCtx(any(SAPGLJournalId.class))).thenAnswer(invocation -> repository.getCurrencyConversionCtx(invocation.getArgument(0)));
		callout = new SAP_GLJournalLine(service, mock(SAPGLJournalTaxSOPOTypeService.class));
	}

	@Test
	void onAmount_usesConversionCtxOfHeader()
	{
		final I_C_Currency currency = newInstance(I_C_Currency.class);
		saveRecord(currency);
		final I_C_Currency acctCurrency = newInstance(I_C_Currency.class);
		saveRecord(acctCurrency);

		final I_SAP_GLJournal header = newInstance(I_SAP_GLJournal.class);
		header.setC_Currency_ID(currency.getC_Currency_ID());
		header.setAcct_Currency_ID(acctCurrency.getC_Currency_ID());
		header.setCurrencyRate(BigDecimal.ZERO);
		header.setDateAcct(TimeUtil.getDay(2026, 12, 7));
		saveRecord(header);

		final I_SAP_GLJournalLine line = newInstance(I_SAP_GLJournalLine.class);
		line.setSAP_GLJournal_ID(header.getSAP_GLJournal_ID());
		line.setAmount(new BigDecimal("10"));

		when(converter.convertToAcctCurrency(any(BigDecimal.class), any()))
				.thenReturn(Money.of(new BigDecimal("12"), CurrencyId.ofRepoId(acctCurrency.getC_Currency_ID())));

		callout.onAmount(line);

		final ArgumentCaptor<SAPGLJournalCurrencyConversionCtx> ctx = ArgumentCaptor.forClass(SAPGLJournalCurrencyConversionCtx.class);
		verify(converter).convertToAcctCurrency(eq(new BigDecimal("10")), ctx.capture());
		assertThat(ctx.getValue().getCurrencyId().getRepoId()).isEqualTo(currency.getC_Currency_ID());
		assertThat(ctx.getValue().getAcctCurrencyId().getRepoId()).isEqualTo(acctCurrency.getC_Currency_ID());
		assertThat(line.getAmtAcct()).isEqualByComparingTo("12");
	}
}
