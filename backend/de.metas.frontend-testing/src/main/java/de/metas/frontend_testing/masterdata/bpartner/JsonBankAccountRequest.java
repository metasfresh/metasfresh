package de.metas.frontend_testing.masterdata.bpartner;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

/**
 * Creates a {@code C_BP_BankAccount} (bank account / IBAN) for a business partner.
 * Required by EN16931 / ZUGFeRD CII for the seller CreditorFinancialAccount.
 */
@Value
@Builder
@Jacksonized
public class JsonBankAccountRequest
{
	/**
	 * IBAN of the bank account (e.g. {@code "DE89370400440532013000"}).
	 * Required.
	 */
	@NonNull String iban;

	/**
	 * ISO currency code (e.g. {@code "EUR"}).
	 * If null, defaults to EUR.
	 */
	@Nullable String currencyCode;

	/**
	 * Caption shown in bank-account dropdowns (stored as {@code C_BP_BankAccount.Name}).
	 * If null, defaults to the IBAN, so the account can always be picked in the UI.
	 */
	@Nullable String name;
}
