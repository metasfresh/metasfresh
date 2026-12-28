package de.metas.connecttransport.pickup;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.connecttransport.model.X_M_ReturnPickup;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/** Status of a return pickup ({@code M_ReturnPickup.ReturnPickupStatus}). {@link #RECEIVED} and {@link #CANCELLED} are final. */
@RequiredArgsConstructor
public enum ReturnPickupStatus implements ReferenceListAwareEnum
{
	OPEN(X_M_ReturnPickup.RETURNPICKUPSTATUS_Open),
	SENT(X_M_ReturnPickup.RETURNPICKUPSTATUS_Sent),
	PICKED_UP(X_M_ReturnPickup.RETURNPICKUPSTATUS_PickedUp),
	RECEIVED(X_M_ReturnPickup.RETURNPICKUPSTATUS_Received),
	CANCELLED(X_M_ReturnPickup.RETURNPICKUPSTATUS_Cancelled);

	private static final ReferenceListAwareEnums.ValuesIndex<ReturnPickupStatus> index = ReferenceListAwareEnums.index(values());

	@Getter
	@NonNull private final String code;

	@JsonCreator
	public static ReturnPickupStatus ofCode(@NonNull final String code) {return index.ofCode(code);}

	@JsonValue
	public String toJson() {return code;}

	/** @return {@code true} for received and cancelled: no result, send or process changes such a pickup any more */
	public boolean isFinal() {return this == RECEIVED || this == CANCELLED;}
}
