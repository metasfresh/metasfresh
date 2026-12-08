package de.metas.cucumber.stepdefs.accounting;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import de.metas.acct.AccountConceptualName;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.vatcode.VATCode;
import de.metas.acct.vatcode.VATCodeAmountType;
import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_VAT_Code_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Locator_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.acctschema.C_AcctSchema_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.util.IdentifiersResolver;
import de.metas.invoice.InvoiceId;
import de.metas.money.MoneyService;
import de.metas.product.ProductId;
import de.metas.tax.api.ITaxDAO;
import de.metas.tax.api.TaxId;
import de.metas.uom.IUOMDAO;
import io.cucumber.datatable.DataTable;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.compiere.model.I_Fact_Acct;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;

@Builder
public class FactAcctMatchersFactory
{
	@NonNull private final IUOMDAO uomDAO;
	@NonNull private final ITaxDAO taxDAO;
	@NonNull private final MoneyService moneyService;
	@NonNull private final IdentifiersResolver identifiersResolver;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_Tax_StepDefData taxTable;
	@NonNull private final C_VAT_Code_StepDefData vatCodeTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_Locator_StepDefData locatorTable;
	@NonNull private final C_Invoice_StepDefData invoiceTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_AcctSchema_StepDefData acctSchemaTable;

	public FactAcctMatchers createLineMatchers(@NonNull final DataTable table)
	{
		final ImmutableListMultimap<TableRecordReference, FactAcctLineMatcher> lineMatchersByDocumentRef = toFactAcctLineMatchers(table);

		final ArrayList<FactAcctDocMatcher> docMatchers = new ArrayList<>();
		lineMatchersByDocumentRef.asMap()
				.forEach((documentRef, lineMatchers) -> docMatchers.add(
						FactAcctDocMatcher.builder()
								.documentRef(documentRef)
								.matchers(lineMatchers)
								.build()
				));

		return new FactAcctMatchers(docMatchers);
	}

	private ImmutableListMultimap<TableRecordReference, FactAcctLineMatcher> toFactAcctLineMatchers(@NonNull final DataTable table)
	{
		return DataTableRows.of(table)
				.stream()
				.map(this::toFactAcctLineMatcher)
				.collect(ImmutableListMultimap.toImmutableListMultimap(FactAcctLineMatcher::getDocumentRef, matcher -> matcher));
	}

	private FactAcctLineMatcher toFactAcctLineMatcher(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier documentRefIdentifier = row.getAsIdentifier("Record_ID");
		final TableRecordReference documentRef = identifiersResolver.getTableRecordReference(documentRefIdentifier);

		final String accountConceptualNameStr = row.getAsString(I_Fact_Acct.COLUMNNAME_AccountConceptualName);
		final AccountConceptualName accountConceptualName = "*".equals(accountConceptualNameStr) ? null : AccountConceptualName.ofString(accountConceptualNameStr);

		// A bare `0` or `-` in the Qty column means "the fact line's Qty must be zero, UOM-agnostic" — for
		// amount-only postings (e.g. a cost revaluation) whose fact lines carry no C_UOM_ID. Any other value keeps
		// the existing "<n> <UOM>" behaviour (getAsOptionalQuantity throws without a UOM, so no existing test uses a
		// bare number here — this branch cannot hijack an existing assertion).
		final String qtyStr = row.getAsOptionalString(I_Fact_Acct.COLUMNNAME_Qty).map(String::trim).orElse(null);
		final boolean expectZeroQty = "0".equals(qtyStr) || "-".equals(qtyStr);

		return FactAcctLineMatcher.builder()
				.row(row)
				.accountConceptualName(accountConceptualName)
				.amtAcctDr(row.getAsOptionalBigDecimal(I_Fact_Acct.COLUMNNAME_AmtAcctDr).orElse(null))
				.amtAcctCr(row.getAsOptionalBigDecimal(I_Fact_Acct.COLUMNNAME_AmtAcctCr).orElse(null))
				.amtSourceDr(row.getAsOptionalMoney(I_Fact_Acct.COLUMNNAME_AmtSourceDr, moneyService::getCurrencyIdByCurrencyCode).orElse(null))
				.amtSourceCr(row.getAsOptionalMoney(I_Fact_Acct.COLUMNNAME_AmtSourceCr, moneyService::getCurrencyIdByCurrencyCode).orElse(null))
				.qty(expectZeroQty ? null : row.getAsOptionalQuantity(I_Fact_Acct.COLUMNNAME_Qty, uomDAO::getByX12DE355).orElse(null))
				.expectZeroQty(expectZeroQty)
				.documentRef(documentRef)
				.taxId(extractTaxId(row))
				.vatCode(extractVatCode(row))
				.vatCodeAmountType(extractVatCodeAmountType(row))
				.bpartnerId(extractBPartnerId(row))
				.productId(extractProductId(row))
				.invoiceId(extractInvoiceId(row))
				.accountId(extractAccountId(row))
				.locatorId(extractLocatorId(row))
				.dateAcct(row.getAsOptionalLocalDate(I_Fact_Acct.COLUMNNAME_DateAcct).orElse(null))
				.acctSchemaId(row.getAsOptionalIdentifier(I_Fact_Acct.COLUMNNAME_C_AcctSchema_ID).map(acctSchemaTable::getId).orElse(null))
				.build();
	}

	public FactAcctBalanceMatchers createBalanceMatchers(
			@NonNull final DataTable table,
			@NonNull final Set<TableRecordReference> documentRefs)
	{
		return FactAcctBalanceMatchers.builder()
				.documentRefs(documentRefs)
				.balanceMatchers(DataTableRows.of(table)
						.stream()
						.map(this::toFactAcctBalanceMacher)
						.collect(ImmutableList.toImmutableList()))
				.build();
	}

	private FactAcctBalanceMacher toFactAcctBalanceMacher(@NonNull final DataTableRow row)
	{
		return FactAcctBalanceMacher.builder()
				.row(row)
				.accountConceptualName(AccountConceptualName.ofString(row.getAsString(I_Fact_Acct.COLUMNNAME_AccountConceptualName)))
				.taxId(extractTaxId(row))
				.bpartnerId(extractBPartnerId(row))
				.productId(extractProductId(row))
				.invoiceId(extractInvoiceId(row))
				//
				.amtAcctDr(row.getAsOptionalBigDecimal(I_Fact_Acct.COLUMNNAME_AmtAcctDr).orElse(null))
				.amtAcctCr(row.getAsOptionalBigDecimal(I_Fact_Acct.COLUMNNAME_AmtAcctCr).orElse(null))
				.acctBalance(row.getAsOptionalBigDecimal("AcctBalance").orElse(null))
				.amtSourceDr(row.getAsOptionalMoney(I_Fact_Acct.COLUMNNAME_AmtSourceDr, moneyService::getCurrencyIdByCurrencyCode).orElse(null))
				.amtSourceCr(row.getAsOptionalMoney(I_Fact_Acct.COLUMNNAME_AmtSourceCr, moneyService::getCurrencyIdByCurrencyCode).orElse(null))
				.sourceBalance(row.getAsOptionalMoney("SourceBalance", moneyService::getCurrencyIdByCurrencyCode).orElse(null))
				.qty(row.getAsOptionalQuantity(I_Fact_Acct.COLUMNNAME_Qty, uomDAO::getByX12DE355).orElse(null))
				//
				.build();
	}

	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<BPartnerId> extractBPartnerId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier("C_BPartner_ID").orElse(null);
		return identifier == null ? null : Optional.ofNullable(identifier.lookupIdIn(bpartnerTable));
	}

	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<TaxId> extractTaxId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier("C_Tax_ID").orElse(null);
		if (identifier == null)
		{
			return null;
		}

		if (identifier.isNullPlaceholder())
		{
			return Optional.empty();
		}

		TaxId taxId = taxTable.getIdOptional(identifier).orElse(null);
		if (taxId != null)
		{
			return Optional.of(taxId);
		}

		taxId = taxDAO.getIdByName(identifier.getAsString(), StepDefConstants.CLIENT_ID).orElse(null);
		if (taxId != null)
		{
			return Optional.of(taxId);
		}

		taxId = identifier.getAsId(TaxId.class);
		return Optional.of(taxId);
	}

	/**
	 * Resolves the expected {@code C_VAT_Code_ID} identifier to {@link VATCode#getCode()} via
	 * {@link C_VAT_Code_StepDefData}, mirroring
	 * {@code de.metas.cucumber.stepdefs.tax_declaration.TaxReportRowMatcher#vatCodeMatches}.
	 * Returns {@code null} (skip matching) if the column is absent, {@code Optional.empty()} for the
	 * null placeholder ({@code -} / {@code null}), or {@code Optional.of(code)} otherwise.
	 */
	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<String> extractVatCode(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier("C_VAT_Code_ID").orElse(null);
		if (identifier == null)
		{
			return null;
		}
		if (identifier.isNullPlaceholder())
		{
			return Optional.empty();
		}
		return Optional.of(vatCodeTable.get(identifier).getCode());
	}

	/**
	 * Resolves the optional {@code VATCodeAmountType} column ({@code Fact_Acct.VATCodeAmountType}): {@code N} (net), {@code T} (tax) or {@code -} (empty).
	 * Returns {@code null} (skip matching) if the column is absent, {@code Optional.empty()} for the null placeholder, same convention as {@code C_VAT_Code_ID}.
	 */
	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<VATCodeAmountType> extractVatCodeAmountType(final @NonNull DataTableRow row)
	{
		final String code = row.getAsOptionalString(I_Fact_Acct.COLUMNNAME_VATCodeAmountType).orElse(null);
		if (code == null)
		{
			return null;
		}
		if (DataTableUtil.isNullPlaceholder(code))
		{
			return Optional.empty();
		}
		return Optional.of(VATCodeAmountType.ofCode(code.trim()));
	}

	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<ProductId> extractProductId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier("M_Product_ID").orElse(null);
		return identifier == null ? null : Optional.ofNullable(identifier.lookupIdIn(productTable));
	}

	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<InvoiceId> extractInvoiceId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier("C_Invoice_ID").orElse(null);
		return identifier == null ? null : Optional.ofNullable(identifier.lookupIdIn(invoiceTable));
	}

	/**
	 * Resolves the optional {@code Account_ID} column to an {@link ElementValueId}.
	 * Returns {@code null} (skip check) when the column is absent; {@code Optional.of(id)} otherwise.
	 */
	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<ElementValueId> extractAccountId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier(I_Fact_Acct.COLUMNNAME_Account_ID).orElse(null);
		return identifier == null ? null : Optional.ofNullable(identifier.lookupIdIn(elementValueTable));
	}

	@SuppressWarnings("OptionalAssignedToNull")
	@Nullable
	private Optional<LocatorId> extractLocatorId(final @NonNull DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsOptionalIdentifier(I_Fact_Acct.COLUMNNAME_M_Locator_ID).orElse(null);
		return identifier == null ? null : Optional.ofNullable(identifier.lookupIdIn(locatorTable));
	}

}
