package de.metas.invoicecandidate.compensationGroup;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.document.engine.DocStatus;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.InvoiceLineId;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.api.IInvoiceCandDAO;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.util.Services;
import de.metas.util.lang.Percent;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceLine;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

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

/**
 * Percentage and base amount of an invoice line that bills a percent compensation line (discount or surcharge of a compensation group).
 * <p>
 * The invoice candidate's base amount is cumulative over all its invoices; the invoice line gets only the part that is not on an earlier invoice.
 */
public class InvoiceLineCompensationPercentAndBaseService
{
	/** Max. difference between the line amount and percentage x base. */
	private static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("0.01");

	@NonNull private final IInvoiceCandDAO invoiceCandDAO = Services.get(IInvoiceCandDAO.class);
	@NonNull private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);

	/**
	 * Sets {@code GroupCompensationPercentage} and {@code GroupCompensationBaseAmt} of the invoice line, or sets both to {@code null}
	 * if they cannot be determined such that percentage x base gives the line amount. Does not save the line.
	 *
	 * @param invoiceLine new line with {@code LineNetAmt} already set and without invoice candidate allocations yet
	 * @param candidates  the invoice candidates billed by that line
	 */
	public void updateInvoiceLine(
			@NonNull final I_C_InvoiceLine invoiceLine,
			@NonNull final List<I_C_Invoice_Candidate> candidates)
	{
		final PercentAndBase percentAndBase = computeForLine(invoiceLine, candidates).orElse(null);

		invoiceLine.setGroupCompensationPercentage(percentAndBase != null ? percentAndBase.getPercentage().toBigDecimal() : null);
		invoiceLine.setGroupCompensationBaseAmt(percentAndBase != null ? percentAndBase.getBaseAmt().toBigDecimal() : null);
	}

	private Optional<PercentAndBase> computeForLine(
			@NonNull final I_C_InvoiceLine invoiceLine,
			@NonNull final List<I_C_Invoice_Candidate> candidates)
	{
		if (candidates.isEmpty())
		{
			return Optional.empty();
		}

		final I_C_Invoice_Candidate candidate = candidates.get(0);
		final CurrencyId currencyId = CurrencyId.ofRepoId(candidate.getC_Currency_ID());
		return compute(ComputeRequest.builder()
				.percentCompensationLine(PercentCompensationLineInvoicing.isPercentCompensationLine(candidate))
				.candidateCount(candidates.size())
				.priceOrDiscountOverridden(PercentCompensationLineInvoicing.isPriceOverridden(candidate))
				.candidatePercentage(Percent.ofNullable(getBigDecimalOrNull(candidate, I_C_Invoice_Candidate.COLUMNNAME_GroupCompensationPercentage)))
				.candidateCumulativeBaseAmt(Money.ofOrNull(getBigDecimalOrNull(candidate, I_C_Invoice_Candidate.COLUMNNAME_GroupCompensationBaseAmt), currencyId))
				.lineNetAmt(Money.of(invoiceLine.getLineNetAmt(), currencyId))
				.earlierLines(() -> loadEarlierLines(InvoiceCandidateId.ofRepoId(candidate.getC_Invoice_Candidate_ID())))
				.build());
	}

	/** The generated getters return zero for an empty column, but here empty and zero differ. */
	@Nullable
	private static BigDecimal getBigDecimalOrNull(@NonNull final Object model, @NonNull final String columnName)
	{
		return InterfaceWrapperHelper.isNull(model, columnName)
				? null
				: InterfaceWrapperHelper.getValueAsBigDecimalOrNull(model, columnName);
	}

	/**
	 * @return the invoice lines allocated to the given invoice candidate, without those of reversed or voided invoices
	 */
	@VisibleForTesting
	ImmutableList<EarlierLine> loadEarlierLines(@NonNull final InvoiceCandidateId invoiceCandidateId)
	{
		final ImmutableList<InvoiceLineId> invoiceLineIds = invoiceCandDAO.retrieveIlaForIc(invoiceCandidateId)
				.stream()
				.map(allocation -> InvoiceLineId.ofRepoId(allocation.getC_InvoiceLine_ID()))
				.collect(ImmutableList.toImmutableList());

		final ImmutableMap<InvoiceLineId, I_C_InvoiceLine> invoiceLines = invoiceBL.getLinesByIds(invoiceLineIds)
				.stream()
				.collect(ImmutableMap.toImmutableMap(line -> InvoiceLineId.ofRepoId(line.getC_InvoiceLine_ID()), line -> line));

		final ImmutableSet<InvoiceId> invoiceIds = invoiceLines.values()
				.stream()
				.map(line -> InvoiceId.ofRepoId(line.getC_Invoice_ID()))
				.collect(ImmutableSet.toImmutableSet());
		final ImmutableMap<InvoiceId, I_C_Invoice> invoices = invoiceBL.getByIds(invoiceIds)
				.stream()
				.collect(ImmutableMap.toImmutableMap(invoice -> InvoiceId.ofRepoId(invoice.getC_Invoice_ID()), invoice -> invoice));

		final ImmutableList.Builder<EarlierLine> result = ImmutableList.builder();
		for (final InvoiceLineId invoiceLineId : invoiceLineIds)
		{
			final I_C_InvoiceLine invoiceLine = invoiceLines.get(invoiceLineId);
			final I_C_Invoice invoice = invoices.get(InvoiceId.ofRepoId(invoiceLine.getC_Invoice_ID()));
			if (DocStatus.ofNullableCodeOrUnknown(invoice.getDocStatus()).isReversedOrVoided())
			{
				continue;
			}

			result.add(EarlierLine.builder()
					.percentage(Percent.ofNullable(getBigDecimalOrNull(invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationPercentage)))
					.baseAmt(Money.ofOrNull(
							getBigDecimalOrNull(invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationBaseAmt),
							CurrencyId.ofRepoId(invoice.getC_Currency_ID())))
					.onCreditMemo(invoiceBL.isCreditMemo(invoice))
					.build());
		}

		return result.build();
	}

	/**
	 * @return percentage and base of one invoice line, or empty if the base of this line cannot be determined reliably
	 */
	static Optional<PercentAndBase> compute(@NonNull final ComputeRequest request)
	{
		final Percent percentage = request.getCandidatePercentage();
		final Money cumulativeBaseAmt = request.getCandidateCumulativeBaseAmt();
		if (!request.isPercentCompensationLine()
				|| request.getCandidateCount() != 1
				|| request.isPriceOrDiscountOverridden()
				|| percentage == null
				|| cumulativeBaseAmt == null)
		{
			return Optional.empty();
		}

		final ImmutableList<EarlierLine> earlierLines = request.getEarlierLines().get();
		// a credit memo gives quantities back, so the earlier bases no longer add up
		if (earlierLines.stream().anyMatch(EarlierLine::isOnCreditMemo))
		{
			return Optional.empty();
		}

		Money baseAmt = cumulativeBaseAmt;
		for (final EarlierLine earlierLine : earlierLines)
		{
			if (earlierLine.getBaseAmt() == null
					|| earlierLine.getPercentage() == null
					|| earlierLine.getPercentage().compareTo(percentage) != 0)
			{
				return Optional.empty();
			}
			baseAmt = baseAmt.subtract(earlierLine.getBaseAmt());
		}

		if (baseAmt.signum() <= 0)
		{
			return Optional.empty();
		}

		// compare without signs: a discount line has a negative amount, a surcharge line a positive one
		// not Percent.computePercentageOf: it rounds, but the gap is compared unrounded
		final Money expectedAbsAmt = Money.of(percentage.toBigDecimal().multiply(baseAmt.toBigDecimal()).movePointLeft(2), baseAmt.getCurrencyId());
		if (request.getLineNetAmt().abs().subtract(expectedAbsAmt).abs().toBigDecimal().compareTo(AMOUNT_TOLERANCE) > 0)
		{
			return Optional.empty();
		}

		return Optional.of(new PercentAndBase(percentage, baseAmt));
	}

	@Value
	@Builder
	static class ComputeRequest
	{
		boolean percentCompensationLine;
		int candidateCount;
		boolean priceOrDiscountOverridden;
		@Nullable Percent candidatePercentage;
		@Nullable Money candidateCumulativeBaseAmt;
		@NonNull Money lineNetAmt;
		/** asked only if the line passes the rules that need no history */
		@NonNull Supplier<ImmutableList<EarlierLine>> earlierLines;
	}

	@Value
	@Builder
	static class EarlierLine
	{
		@Nullable Percent percentage;
		@Nullable Money baseAmt;
		boolean onCreditMemo;
	}

	@Value
	static class PercentAndBase
	{
		@NonNull Percent percentage;
		@NonNull Money baseAmt;
	}
}
