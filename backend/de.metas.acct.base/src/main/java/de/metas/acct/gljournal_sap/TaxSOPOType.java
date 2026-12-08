package de.metas.acct.gljournal_sap;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.acct.model.X_SAP_GLJournalLine;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.annotation.Nullable;

/**
 * VAT direction of a SAP GL journal line ({@code SAP_GLJournalLine.TaxSOPOType}): output VAT (sales) or input VAT (purchase).
 * It decides which VAT code (sales / purchase) is booked on the line's {@code Fact_Acct} records.
 */
@RequiredArgsConstructor
@Getter
public enum TaxSOPOType implements ReferenceListAwareEnum
{
	SALES(X_SAP_GLJournalLine.TAXSOPOTYPE_Sales),
	PURCHASE(X_SAP_GLJournalLine.TAXSOPOTYPE_Purchase),
	;

	public static final int AD_REFERENCE_ID = X_SAP_GLJournalLine.TAXSOPOTYPE_AD_Reference_ID;

	private static final ReferenceListAwareEnums.ValuesIndex<TaxSOPOType> index = ReferenceListAwareEnums.index(values());

	@NonNull private final String code;

	@JsonCreator
	@NonNull
	public static TaxSOPOType ofCode(@NonNull final String code)
	{
		return index.ofCode(code);
	}

	@Nullable
	public static TaxSOPOType ofNullableCode(@Nullable final String code)
	{
		return index.ofNullableCode(code);
	}

	/**
	 * @return the code, or {@code null}. Never an empty string: the DB check constraint {@code TaxSOPOType_Check} rejects it.
	 */
	@Nullable
	public static String toCodeOrNull(@Nullable final TaxSOPOType type)
	{
		return type != null ? type.getCode() : null;
	}

	public boolean isSales() {return this == SALES;}

	public boolean isPurchase() {return this == PURCHASE;}

	@JsonValue
	public String toJson() {return code;}
}
