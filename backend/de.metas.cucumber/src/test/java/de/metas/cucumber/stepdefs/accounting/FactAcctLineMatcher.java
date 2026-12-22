package de.metas.cucumber.stepdefs.accounting;

import de.metas.acct.AccountConceptualName;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.vatcode.VATCodeAmountType;
import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.context.ContextAwareDescription;
import de.metas.invoice.InvoiceId;
import de.metas.money.Money;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import de.metas.util.text.tabular.Row;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.ad.table.api.impl.TableIdsCache;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.compiere.util.TimeUtil;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_Fact_Acct;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Builder
@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
public class FactAcctLineMatcher
{
	@NonNull private final DataTableRow row;

	@Nullable private final AccountConceptualName accountConceptualName;
	@Nullable private final BigDecimal amtAcctDr;
	@Nullable private final BigDecimal amtAcctCr;
	@Nullable private final Money amtSourceDr;
	@Nullable private final Money amtSourceCr;
	@Nullable private final Quantity qty;
	/**
	 * When {@code true}, assert {@code Fact_Acct.Qty} is zero UOM-agnostically (the UOM-equality check is skipped) —
	 * for amount-only postings (e.g. a cost revaluation) whose fact lines carry no {@code C_UOM_ID}.
	 * Set by a bare {@code 0} or {@code -} in the {@code Qty} column.
	 */
	private final boolean expectZeroQty;
	@NonNull @Getter private final TableRecordReference documentRef;
	@Nullable private final Optional<TaxId> taxId;
	@Nullable private final Optional<String> vatCode;
	/** Expected {@code Fact_Acct.VATCodeAmountType} ({@code N} / {@code T}); {@code Optional.empty()} = must be empty; {@code null} = skip check. */
	@Nullable private final Optional<VATCodeAmountType> vatCodeAmountType;
	@Nullable private final Optional<BPartnerId> bpartnerId;
	@Nullable private final Optional<ProductId> productId;
	@Nullable private final Optional<InvoiceId> invoiceId;
	/** Expected {@code Fact_Acct.Account_ID} (the GL account posted to); {@code null} = skip check. */
	@Nullable private final Optional<ElementValueId> accountId;
	@Nullable private final Optional<LocatorId> locatorId;
	/** Expected {@code Fact_Acct.DateAcct}, as a date in the time zone of the fact line's org; {@code null} = skip check. */
	@Nullable private final LocalDate dateAcct;
	/** Expected {@code Fact_Acct.C_AcctSchema_ID}; {@code null} = skip check. */
	@Nullable private final AcctSchemaId acctSchemaId;

	@Override
	public String toString() {return row.toTabularString();}

	Row toTabularRow() {return row.toTabularRow();}

	public boolean isWildcardMatcher()
	{
		return accountConceptualName == null;
	}

	void assertMatching(
			@NonNull final SoftAssertions softly,
			@NonNull final FactAcctRecordsToMatch records)
	{
		for (int recordIndex = 0; recordIndex < records.size(); recordIndex++)
		{
			if (records.isMatched(recordIndex))
			{
				continue;
			}

			final I_Fact_Acct record = records.get(recordIndex);

			if (isMatching(record))
			{
				records.markAsMatched(recordIndex);
				return;
			}
		}

		softly.fail("Expected Fact_Acct record was not found:"
				+ "\n" + this);
	}

	public boolean isMatching(@NonNull final I_Fact_Acct record)
	{
		final SoftAssertions recordSoftly = new SoftAssertions();
		assertMatching(record, recordSoftly, ContextAwareDescription.newInstance());
		final List<AssertionError> errors = recordSoftly.assertionErrorsCollected();
		return errors.isEmpty();
	}

	@SuppressWarnings("OptionalAssignedToNull")
	public void assertMatching(
			@NonNull final I_Fact_Acct record,
			@NonNull final SoftAssertions softly,
			@NonNull final ContextAwareDescription description)
	{
		if (accountConceptualName != null)
		{
			softly.assertThat(AccountConceptualName.ofString(record.getAccountConceptualName()))
					.as(description.newWithMessage("AccountConceptualName"))
					.isEqualTo(accountConceptualName);
		}
		if (amtAcctDr != null)
		{
			softly.assertThat(record.getAmtAcctDr())
					.as(description.newWithMessage("AmtAcctDr"))
					.isEqualByComparingTo(amtAcctDr);
			if (amtAcctDr.signum() != 0)
			{
				softly.assertThat(record.getAmtAcctCr())
						.as(description.newWithMessage("AmtAcctCr"))
						.isEqualByComparingTo(BigDecimal.ZERO);
			}
		}
		if (amtAcctCr != null)
		{
			softly.assertThat(record.getAmtAcctCr())
					.as(description.newWithMessage("AmtAcctCr"))
					.isEqualByComparingTo(amtAcctCr);
			if (amtAcctCr.signum() != 0)
			{
				softly.assertThat(record.getAmtAcctDr())
						.as(description.newWithMessage("AmtAcctDr"))
						.isEqualByComparingTo(BigDecimal.ZERO);
			}
		}
		if (amtSourceDr != null)
		{
			softly.assertThat(record.getAmtSourceDr())
					.as(description.newWithMessage("AmtSourceDr"))
					.isEqualByComparingTo(amtSourceDr.toBigDecimal());
			softly.assertThat(record.getC_Currency_ID())
					.as(description.newWithMessage("C_Currency_ID"))
					.isEqualTo(amtSourceDr.getCurrencyId().getRepoId());
			if (amtSourceDr.signum() != 0)
			{
				softly.assertThat(record.getAmtSourceCr())
						.as(description.newWithMessage("AmtSourceCr"))
						.isEqualByComparingTo(BigDecimal.ZERO);
			}
		}
		if (amtSourceCr != null)
		{
			softly.assertThat(record.getAmtSourceCr())
					.as(description.newWithMessage("AmtSourceCr"))
					.isEqualByComparingTo(amtSourceCr.toBigDecimal());
			softly.assertThat(record.getC_Currency_ID())
					.as(description.newWithMessage("C_Currency_ID"))
					.isEqualTo(amtSourceCr.getCurrencyId().getRepoId());
			if (amtSourceCr.signum() != 0)
			{
				softly.assertThat(record.getAmtSourceDr())
						.as(description.newWithMessage("AmtSourceDr"))
						.isEqualByComparingTo(BigDecimal.ZERO);
			}
		}
		if (expectZeroQty)
		{
			softly.assertThat(record.getQty())
					.as(description.newWithMessage("Qty (expected zero, UOM-agnostic)"))
					.isEqualByComparingTo(BigDecimal.ZERO);
		}
		else if (qty != null)
		{
			softly.assertThat(record.getQty())
					.as(description.newWithMessage("Qty"))
					.isEqualByComparingTo(qty.toBigDecimal());
			softly.assertThat(record.getC_UOM_ID())
					.as(description.newWithMessage("C_UOM_ID"))
					.isEqualTo(qty.getUomId().getRepoId());
		}
		//if (documentRef != null)
		{
			softly.assertThat(TableIdsCache.instance.getTableName(AdTableId.ofRepoId(record.getAD_Table_ID())))
					.as(description.newWithMessage("AD_Table_ID"))
					.isEqualTo(documentRef.getTableName());
			softly.assertThat(record.getRecord_ID())
					.as(description.newWithMessage("Record_ID"))
					.isEqualTo(documentRef.getRecord_ID());
		}
		if (taxId != null)
		{
			softly.assertThat(TaxId.ofRepoIdOrNull(record.getC_Tax_ID()))
					.as(description.newWithMessage("C_Tax_ID"))
					.isEqualTo(taxId.orElse(null));
		}
		if (vatCode != null)
		{
			softly.assertThat(record.getVATCode())
					.as(description.newWithMessage("C_VAT_Code_ID"))
					.isEqualTo(vatCode.orElse(null));
		}
		if (vatCodeAmountType != null)
		{
			softly.assertThat(VATCodeAmountType.ofNullableCode(record.getVATCodeAmountType()))
					.as(description.newWithMessage("VATCodeAmountType"))
					.isEqualTo(vatCodeAmountType.orElse(null));
		}
		if (bpartnerId != null)
		{
			softly.assertThat(BPartnerId.ofRepoIdOrNull(record.getC_BPartner_ID()))
					.as(description.newWithMessage("C_BPartner_ID"))
					.isEqualTo(bpartnerId.orElse(null));
		}
		if (productId != null)
		{
			softly.assertThat(ProductId.ofRepoIdOrNull(record.getM_Product_ID()))
					.as(description.newWithMessage("M_Product_ID"))
					.isEqualTo(productId.orElse(null));
		}
		if (invoiceId != null)
		{
			final InvoiceId actualInvoiceId = FactAcctInvoiceResolver.resolveInvoiceIdOrNull(record);
			softly.assertThat(actualInvoiceId)
					.as(description.newWithMessage("C_Invoice_ID"))
					.isEqualTo(invoiceId.orElse(null));
		}
		if (accountId != null)
		{
			softly.assertThat(ElementValueId.ofRepoIdOrNull(record.getAccount_ID()))
					.as(description.newWithMessage("Account_ID"))
					.isEqualTo(accountId.orElse(null));
		}
		if (locatorId != null)
		{
			// Fact_Acct.M_Locator_ID is a plain int column, so compare repo-ids and map "not set" to null on both sides.
			final Integer actualLocatorRepoId = record.getM_Locator_ID() > 0 ? record.getM_Locator_ID() : null;
			softly.assertThat(actualLocatorRepoId)
					.as(description.newWithMessage("M_Locator_ID"))
					.isEqualTo(locatorId.map(LocatorId::getRepoId).orElse(null));
		}
		if (dateAcct != null)
		{
			final OrgId orgId = OrgId.ofRepoIdOrAny(record.getAD_Org_ID());
			softly.assertThat(TimeUtil.asLocalDate(record.getDateAcct(), Services.get(IOrgDAO.class).getTimeZone(orgId)))
					.as(description.newWithMessage("DateAcct"))
					.isEqualTo(dateAcct);
		}
		if (acctSchemaId != null)
		{
			softly.assertThat(AcctSchemaId.ofRepoIdOrNull(record.getC_AcctSchema_ID()))
					.as(description.newWithMessage("C_AcctSchema_ID"))
					.isEqualTo(acctSchemaId);
		}
	}
}
