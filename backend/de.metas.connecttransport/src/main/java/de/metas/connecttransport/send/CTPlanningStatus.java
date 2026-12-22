package de.metas.connecttransport.send;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.X_M_Delivery_Planning;

import javax.annotation.Nullable;

/** Status of a delivery planning's stop as of Connect-Transport ({@code M_Delivery_Planning.CT_Status}); empty if the planning is in no run. */
@RequiredArgsConstructor
public enum CTPlanningStatus implements ReferenceListAwareEnum
{
	WAITING_FOR_TOUR(X_M_Delivery_Planning.CT_STATUS_O),
	PLANNED(X_M_Delivery_Planning.CT_STATUS_P),
	DELIVERED(X_M_Delivery_Planning.CT_STATUS_D),
	FAILED(X_M_Delivery_Planning.CT_STATUS_F);

	private static final ReferenceListAwareEnums.ValuesIndex<CTPlanningStatus> index = ReferenceListAwareEnums.index(values());

	@Getter
	@NonNull private final String code;

	@JsonCreator
	public static CTPlanningStatus ofCode(@NonNull final String code) {return index.ofCode(code);}

	@Nullable
	public static CTPlanningStatus ofNullableCode(@Nullable final String code) {return index.ofNullableCode(code);}

	@JsonValue
	public String toJson() {return code;}

	public boolean isDelivered() {return this == DELIVERED;}

	/** @return {@code true} if the given {@code CT_Status} value is {@link #DELIVERED}; {@code false} also for an empty value */
	public static boolean isDeliveredCode(@Nullable final String code)
	{
		final CTPlanningStatus status = ofNullableCode(code);
		return status != null && status.isDelivered();
	}
}
