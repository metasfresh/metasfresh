package de.metas.connecttransport.send.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.metas.connecttransport.send.CTStopKey;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;

/** One stop of a {@code CT_Send}, as handed to the Connect-Transport export script. Dates are ISO ({@code yyyy-MM-dd}), times {@code HH:mm}. */
@Value
@Builder
@Jacksonized
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonCTStop
{
	@NonNull CTStopKey stopKey;

	// TOUR_NAME parts
	@NonNull String runDate;
	@NonNull String deliveryDate;
	/** {@code N} or {@code T} */
	@NonNull String tourType;
	/** {@code D} delivery or {@code P} pickup */
	@NonNull String direction;

	@NonNull BigDecimal weightKg;
	@NonNull BigDecimal space;

	// depot
	@Nullable String depotName;
	@Nullable String depotAddress1;
	@Nullable String depotAddress2;
	@Nullable String depotPostal;
	@Nullable String depotCity;
	@Nullable String depotCountryCode;
	@Nullable String depotPlaceId;
	@Nullable String depotTimeEarliest;
	@Nullable String depotTimeLatest;

	// customer + delivery address
	@NonNull String customerNo;
	@NonNull String customerName;
	@Nullable String address1;
	@Nullable String address2;
	@Nullable String postal;
	@Nullable String city;
	@Nullable String countryCode;
	@Nullable BigDecimal latitude;
	@Nullable BigDecimal longitude;
	@Nullable String email;
	/** {@code C_BPartner_Location.DeliveryInfo} */
	@Nullable String deliveryInfo;
	/** {@code Z_ASG}: the drop-off permission text (system configuration {@code de.metas.connecttransport.DropOffPermissionText}); deliveries only */
	@Nullable String dropOffPermission;

	@Singular List<String> orderNos;
	/** {@code C_BPartner.IsShipmentPricePrinted}: the price goes into the item text */
	boolean shipmentPricePrinted;

	@Singular List<JsonCTStopItem> items;
}
