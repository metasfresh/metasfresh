package de.metas.invoicecandidate.compensationGroup;

import com.google.common.collect.ImmutableList;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.compensationGroup.InvoiceLineCompensationPercentAndBaseService.ComputeRequest;
import de.metas.invoicecandidate.compensationGroup.InvoiceLineCompensationPercentAndBaseService.EarlierLine;
import de.metas.invoicecandidate.compensationGroup.InvoiceLineCompensationPercentAndBaseService.PercentAndBase;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.model.I_C_Invoice_Line_Alloc;
import de.metas.invoicecandidate.model.X_C_Invoice_Candidate;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.util.lang.Percent;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Supplier;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * de.metas.swat.base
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

class InvoiceLineCompensationPercentAndBaseServiceTest
{
	private static final CurrencyId CURRENCY_ID = CurrencyId.ofRepoId(102);

	private InvoiceLineCompensationPercentAndBaseService service;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		service = new InvoiceLineCompensationPercentAndBaseService();
	}

	@Nested
	class Compute
	{
		@Test
		void firstInvoice()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("3", "550", "-16.50").build()), "3", "550");
		}

		@Test
		void partialSecondInvoice()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("3", "1664", "-15.12")
							.earlierLines(() -> ImmutableList.of(earlier("3", "1160", false)))
							.build()),
					"3", "504");
		}

		@Test
		void cartonSecondInvoice()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("0.6", "1224", "-3.02")
							.earlierLines(() -> ImmutableList.of(earlier("0.6", "720", false)))
							.build()),
					"0.6", "504");
		}

		@Test
		void catchUp()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("3", "1664", "-49.92").build()), "3", "1664");
		}

		@Test
		void roundingGap()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("0.6", "201.50", "-0.61")
							.earlierLines(() -> ImmutableList.of(earlier("0.6", "100.75", false)))
							.build()),
					"0.6", "100.75");
		}

		@Test
		void surcharge()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("3", "1000", "30").build()), "3", "1000");
		}

		@Test
		void zeroPercent()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("0", "500", "0").build()), "0", "500");
		}

		@Test
		void fixedAmount_null()
		{
			assertEmpty(request("3", "550", "-16.50").percentCompensationLine(false));
		}

		@Test
		void twoCandidates_null()
		{
			assertEmpty(request("3", "550", "-16.50").candidateCount(2));
		}

		@Test
		void override_null()
		{
			assertEmpty(request("3", "550", "-16.50").priceOrDiscountOverridden(true));
		}

		@Test
		void candidatePercentageNull_null()
		{
			assertEmpty(request("3", "550", "-16.50").candidatePercentage(null));
			assertEmpty(request("3", "550", "-16.50").candidateCumulativeBaseAmt(null));
		}

		@Test
		void percentageChanged_null()
		{
			assertEmpty(request("3", "1664", "-15.12").earlierLines(() -> ImmutableList.of(earlier("2", "1160", false))));
		}

		@Test
		void earlierBaseNull_null()
		{
			assertEmpty(request("3", "1664", "-15.12").earlierLines(() -> ImmutableList.of(earlier("3", null, false))));
		}

		@Test
		void earlierLineOnCreditMemo_null()
		{
			assertEmpty(request("3", "1664", "-15.12").earlierLines(() -> ImmutableList.of(earlier("3", "1160", true))));
		}

		@Test
		void baseNotPositive_null()
		{
			assertEmpty(request("3", "1160", "0").earlierLines(() -> ImmutableList.of(earlier("3", "1160", false))));
		}

		@Test
		void ruleViolated_null()
		{
			assertEmpty(request("3", "1160", "-40.00"));
		}

		@Test
		void cheapRulesFailed_historyNotLoaded()
		{
			final Supplier<ImmutableList<EarlierLine>> historyNotExpected = () -> {
				throw new AssertionError("earlier lines must not be loaded");
			};
			assertEmpty(request("3", "550", "-16.50").percentCompensationLine(false).earlierLines(historyNotExpected));
			assertEmpty(request("3", "550", "-16.50").candidateCount(2).earlierLines(historyNotExpected));
			assertEmpty(request("3", "550", "-16.50").priceOrDiscountOverridden(true).earlierLines(historyNotExpected));
		}

		@Test
		void gapOfExactlyOneCent()
		{
			assertResult(InvoiceLineCompensationPercentAndBaseService.compute(request("1", "101", "-1.02").build()), "1", "101");
		}

		@Test
		void gapAboveOneCent_null()
		{
			assertEmpty(request("1", "101", "-1.0201"));
		}

		@Test
		void gapIsNotRounded_null()
		{
			// 1.0149 - 1.003 = 0.0119; rounding 1.0149 to cents first would leave a gap of 0.007
			assertEmpty(request("1", "101.49", "-1.003"));
		}
	}

	@Nested
	class LoadEarlierLines
	{
		@Test
		void ignoresReversedAndReversalInvoices()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "1664");
			earlierInvoiceLine(candidate, "RE", "ARI", "3", "1160");
			earlierInvoiceLine(candidate, "RE", "ARI", null, null);
			earlierInvoiceLine(candidate, "CO", "ARI", "3", "550");

			assertThat(service.loadEarlierLines(idOf(candidate)))
					.singleElement()
					.satisfies(line -> assertThat(line.getBaseAmt()).isEqualTo(money("550")));
		}

		@Test
		void ignoresVoidedInvoice()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "1664");
			earlierInvoiceLine(candidate, "VO", "ARI", "3", "1160");

			assertThat(service.loadEarlierLines(idOf(candidate))).isEmpty();
		}

		@Test
		void flagsCreditMemo()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "1664");
			earlierInvoiceLine(candidate, "CO", "ARI", "3", "1160");
			earlierInvoiceLine(candidate, "CO", "ARC", null, null);

			final ImmutableList<EarlierLine> earlierLines = service.loadEarlierLines(idOf(candidate));

			assertThat(earlierLines).extracting(EarlierLine::isOnCreditMemo).containsExactly(false, true);
			assertThat(earlierLines.get(1).getPercentage()).isNull();
			assertThat(earlierLines.get(1).getBaseAmt()).isNull();
		}
	}

	@Nested
	class UpdateInvoiceLine
	{
		@Test
		void twoCandidatesWithDifferentPercentages_null()
		{
			final I_C_InvoiceLine invoiceLine = draftInvoiceLineWithStaleValues("-16.50");

			service.updateInvoiceLine(invoiceLine, ImmutableList.of(candidate("3", "550"), candidate("0.6", "550")));

			assertBothNull(invoiceLine);
		}

		@Test
		void setsBothOrNeither()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "1664");
			earlierInvoiceLine(candidate, "CO", "ARI", "3", "1160");

			final I_C_InvoiceLine invoiceLine = draftInvoiceLineWithStaleValues("-15.12");
			service.updateInvoiceLine(invoiceLine, ImmutableList.of(candidate));
			assertThat(invoiceLine.getGroupCompensationPercentage()).isEqualByComparingTo("3");
			assertThat(invoiceLine.getGroupCompensationBaseAmt()).isEqualByComparingTo("504");

			final I_C_InvoiceLine lineWithoutCandidatePercentage = draftInvoiceLineWithStaleValues("0");
			service.updateInvoiceLine(lineWithoutCandidatePercentage, ImmutableList.of(candidate(null, "550")));
			assertBothNull(lineWithoutCandidatePercentage);

			final I_C_Invoice_Candidate overriddenCandidate = candidate("3", "550");
			overriddenCandidate.setPriceEntered_Override(new BigDecimal("-20"));
			saveRecord(overriddenCandidate);
			final I_C_InvoiceLine lineWithOverride = draftInvoiceLineWithStaleValues("-16.50");
			service.updateInvoiceLine(lineWithOverride, ImmutableList.of(overriddenCandidate));
			assertBothNull(lineWithOverride);
		}

		@Test
		void candidateWithoutCompensationGroup_null()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "550");
			candidate.setC_Order_CompensationGroup_ID(-1);
			saveRecord(candidate);
			final I_C_InvoiceLine invoiceLine = draftInvoiceLineWithStaleValues("-16.50");

			service.updateInvoiceLine(invoiceLine, ImmutableList.of(candidate));

			assertBothNull(invoiceLine);
		}

		@Test
		void discountOverride_null()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "550");
			candidate.setDiscount_Override(new BigDecimal("10"));
			saveRecord(candidate);
			final I_C_InvoiceLine invoiceLine = draftInvoiceLineWithStaleValues("-16.50");

			service.updateInvoiceLine(invoiceLine, ImmutableList.of(candidate));

			assertBothNull(invoiceLine);
		}

		@Test
		void amountTypeNotPercent_null()
		{
			final I_C_Invoice_Candidate candidate = candidate("3", "550");
			candidate.setGroupCompensationAmtType(X_C_Invoice_Candidate.GROUPCOMPENSATIONAMTTYPE_PriceAndQty);
			saveRecord(candidate);
			final I_C_InvoiceLine invoiceLine = draftInvoiceLineWithStaleValues("-16.50");

			service.updateInvoiceLine(invoiceLine, ImmutableList.of(candidate));

			assertBothNull(invoiceLine);
		}
	}

	private static ComputeRequest.ComputeRequestBuilder request(final String percentage, final String cumulativeBaseAmt, final String lineNetAmt)
	{
		return ComputeRequest.builder()
				.percentCompensationLine(true)
				.candidateCount(1)
				.priceOrDiscountOverridden(false)
				.candidatePercentage(toPercent(percentage))
				.candidateCumulativeBaseAmt(money(cumulativeBaseAmt))
				.lineNetAmt(money(lineNetAmt))
				.earlierLines(() -> ImmutableList.of());
	}

	private static EarlierLine earlier(final String percentage, @Nullable final String baseAmt, final boolean onCreditMemo)
	{
		return EarlierLine.builder()
				.percentage(toPercent(percentage))
				.baseAmt(baseAmt != null ? money(baseAmt) : null)
				.onCreditMemo(onCreditMemo)
				.build();
	}

	private static Money money(final String value)
	{
		return Money.of(value, CURRENCY_ID);
	}

	@Nullable
	private static Percent toPercent(@Nullable final String value)
	{
		return value != null ? Percent.of(value) : null;
	}

	@Nullable
	private static BigDecimal toBigDecimal(@Nullable final String value)
	{
		return value != null ? new BigDecimal(value) : null;
	}

	private static void assertResult(final Optional<PercentAndBase> result, final String percentage, final String baseAmt)
	{
		assertThat(result).isPresent();
		assertThat(result.get().getPercentage()).isEqualByComparingTo(Percent.of(percentage));
		assertThat(result.get().getBaseAmt()).isEqualTo(money(baseAmt));
	}

	private static void assertEmpty(final ComputeRequest.ComputeRequestBuilder request)
	{
		assertThat(InvoiceLineCompensationPercentAndBaseService.compute(request.build())).isEmpty();
	}

	private static void assertBothNull(final I_C_InvoiceLine invoiceLine)
	{
		assertThat(InterfaceWrapperHelper.isNull(invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationPercentage)).isTrue();
		assertThat(InterfaceWrapperHelper.isNull(invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationBaseAmt)).isTrue();
	}

	private static InvoiceCandidateId idOf(final I_C_Invoice_Candidate candidate)
	{
		return InvoiceCandidateId.ofRepoId(candidate.getC_Invoice_Candidate_ID());
	}

	private static I_C_Invoice_Candidate candidate(@Nullable final String percentage, final String cumulativeBaseAmt)
	{
		final I_C_Invoice_Candidate candidate = newInstance(I_C_Invoice_Candidate.class);
		candidate.setC_Currency_ID(CURRENCY_ID.getRepoId());
		candidate.setIsGroupCompensationLine(true);
		candidate.setC_Order_CompensationGroup_ID(1);
		candidate.setGroupCompensationAmtType(X_C_Invoice_Candidate.GROUPCOMPENSATIONAMTTYPE_Percent);
		if (percentage != null)
		{
			candidate.setGroupCompensationPercentage(new BigDecimal(percentage));
		}
		candidate.setGroupCompensationBaseAmt(new BigDecimal(cumulativeBaseAmt));
		saveRecord(candidate);
		return candidate;
	}

	private static I_C_InvoiceLine draftInvoiceLineWithStaleValues(final String lineNetAmt)
	{
		final I_C_InvoiceLine invoiceLine = newInstance(I_C_InvoiceLine.class);
		invoiceLine.setLineNetAmt(new BigDecimal(lineNetAmt));
		invoiceLine.setGroupCompensationPercentage(new BigDecimal("99"));
		invoiceLine.setGroupCompensationBaseAmt(new BigDecimal("99"));
		return invoiceLine;
	}

	private static void earlierInvoiceLine(
			final I_C_Invoice_Candidate candidate,
			final String docStatus,
			final String docBaseType,
			@Nullable final String percentage,
			@Nullable final String baseAmt)
	{
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setDocBaseType(docBaseType);
		saveRecord(docType);

		final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
		invoice.setC_DocType_ID(docType.getC_DocType_ID());
		invoice.setDocStatus(docStatus);
		invoice.setC_Currency_ID(CURRENCY_ID.getRepoId());
		saveRecord(invoice);

		final I_C_InvoiceLine invoiceLine = newInstance(I_C_InvoiceLine.class);
		invoiceLine.setC_Invoice_ID(invoice.getC_Invoice_ID());
		invoiceLine.setGroupCompensationPercentage(toBigDecimal(percentage));
		invoiceLine.setGroupCompensationBaseAmt(toBigDecimal(baseAmt));
		saveRecord(invoiceLine);

		final I_C_Invoice_Line_Alloc allocation = newInstance(I_C_Invoice_Line_Alloc.class);
		allocation.setC_Invoice_Candidate_ID(candidate.getC_Invoice_Candidate_ID());
		allocation.setC_InvoiceLine_ID(invoiceLine.getC_InvoiceLine_ID());
		saveRecord(allocation);
	}
}
