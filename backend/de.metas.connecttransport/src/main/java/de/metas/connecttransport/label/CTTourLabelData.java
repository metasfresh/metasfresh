package de.metas.connecttransport.label;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * What one tour label (one piece) shows, as of one print. The label report ({@code JasperReportsJSON}) renders it from its JSON.
 */
@Value
@Builder
@Jacksonized
public class CTTourLabelData
{
	/** {@code CT_TourLabel_ID}: the record the print is archived for; not part of the report data */
	@JsonIgnore int tourLabelRepoId;

	/** the label ID, printed as barcode left and right; a reprint shows the same */
	@NonNull @JsonProperty("labelId") String labelId;

	/** Connect-Transport's tour ({@code TOUR_REF} of the last tour assignment) */
	@NonNull @JsonProperty("tourRef") String tourRef;

	/** 10, 20, 30 … in Connect-Transport's stop order as of the last tour assignment ({@code NR} × 10) */
	@JsonProperty("stopNo") int stopNo;

	/** 1, 2 … per product within the stop; the order lines of one product on the stop share it */
	@JsonProperty("positionNo") int positionNo;

	/** the piece's number on its order line (numbered after the pieces delivered before); not printed */
	@JsonProperty("pieceNo") int pieceNo;

	/** the value of the locator the piece is picked from, if a picking job knows it */
	@Nullable @JsonProperty("storagePlace") String storagePlace;

	@Nullable @JsonProperty("customerNo") String customerNo;
	@Nullable @JsonProperty("customerName") String customerName;
	@Nullable @JsonProperty("deliveryAddress") String deliveryAddress;
	@Nullable @JsonProperty("orderNo") String orderNo;
	@Nullable @JsonProperty("productNo") String productNo;
	@Nullable @JsonProperty("productName") String productName;

	/** the quantity of the label's order line on the stop: what Connect-Transport is sent for it (quantity to deliver), not the ordered one */
	@NonNull @JsonProperty("qty") BigDecimal qty;

	/** the commission text of the order line ({@code C_OrderLine.EndCustomerReference}) */
	@Nullable @JsonProperty("commission") String commission;

	/** code of the tour type (list {@code TourType}) */
	@Nullable @JsonProperty("tourType") String tourType;

	/** the time of the print, in the time zone of the label's organization */
	@NonNull @JsonProperty("printedAt") LocalDateTime printedAt;
}
