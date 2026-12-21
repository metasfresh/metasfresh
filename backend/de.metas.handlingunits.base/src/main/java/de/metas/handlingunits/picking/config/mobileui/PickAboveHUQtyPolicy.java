package de.metas.handlingunits.picking.config.mobileui;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.X_MobileUI_UserProfile_Picking;

import javax.annotation.Nullable;

/**
 * What a mobile pick does when the picker takes more than the scanned HU holds.
 * Picking profile column {@code MobileUI_UserProfile_Picking.PickAboveHUQtyPolicy}.
 */
@RequiredArgsConstructor
@Getter
public enum PickAboveHUQtyPolicy implements ReferenceListAwareEnum
{
	/** The missing qty is made up by a virtual inventory (M_Inventory+). */
	ALLOW(X_MobileUI_UserProfile_Picking.PICKABOVEHUQTYPOLICY_ALLOW),
	/** The pick is limited to the HU's qty: no more than the HU holds can be picked. */
	BLOCK(X_MobileUI_UserProfile_Picking.PICKABOVEHUQTYPOLICY_BLOCK),
	;

	@NonNull private static final ReferenceListAwareEnums.ValuesIndex<PickAboveHUQtyPolicy> index = ReferenceListAwareEnums.index(values());

	public static final PickAboveHUQtyPolicy DEFAULT = ALLOW;

	@NonNull private final String code;

	@JsonCreator
	@NonNull
	public static PickAboveHUQtyPolicy ofCode(@NonNull final String code) {return index.ofCode(code);}

	@Nullable
	public static PickAboveHUQtyPolicy ofNullableCode(@Nullable final String code) {return index.ofNullableCode(code);}

	@JsonValue
	public String toJson() {return code;}

	public boolean isBlock() {return BLOCK.equals(this);}
}
