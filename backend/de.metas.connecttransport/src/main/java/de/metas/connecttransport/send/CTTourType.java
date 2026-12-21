package de.metas.connecttransport.send;

import de.metas.connecttransport.model.X_CT_Send;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/** Tour type of a run, as stored in the {@code TourType} ref-list ({@code M_Tour.TourType}, {@code C_Order.TourType} and the Connect-Transport copies {@code CT_TourType}): night tour ({@code N}) or day tour ({@code T}). */
@RequiredArgsConstructor
public enum CTTourType implements ReferenceListAwareEnum
{
	NIGHT(X_CT_Send.CT_TOURTYPE_Night),
	DAY(X_CT_Send.CT_TOURTYPE_Day);

	private static final ReferenceListAwareEnums.ValuesIndex<CTTourType> index = ReferenceListAwareEnums.index(values());

	@Getter
	@NonNull private final String code;

	public static CTTourType ofCode(@NonNull final String code) {return index.ofCode(code);}

	public boolean isNight() {return this == NIGHT;}

	public boolean isDay() {return this == DAY;}
}
