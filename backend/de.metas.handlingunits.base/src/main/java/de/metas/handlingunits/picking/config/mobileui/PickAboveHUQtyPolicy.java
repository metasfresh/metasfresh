package de.metas.handlingunits.picking.config.mobileui;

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
public enum PickAboveHUQtyPolicy implements ReferenceListAwareEnum
{
	/** The missing qty is made up by a virtual inventory (M_Inventory+). */
	ALLOW(X_MobileUI_UserProfile_Picking.PICKABOVEHUQTYPOLICY_ALLOW),
	/** The pick is limited to the HU's qty: the backend refuses more, the app proposes and allows at most the HU qty. */
	BLOCK(X_MobileUI_UserProfile_Picking.PICKABOVEHUQTYPOLICY_BLOCK),
	;

	public static final PickAboveHUQtyPolicy DEFAULT = ALLOW;

	private static final ReferenceListAwareEnums.ValuesIndex<PickAboveHUQtyPolicy> index = ReferenceListAwareEnums.index(values());

	@Getter @NonNull private final String code;

	@NonNull
	public static PickAboveHUQtyPolicy ofCode(@NonNull final String code) {return index.ofCode(code);}

	@NonNull
	public static PickAboveHUQtyPolicy ofCodeOrName(@NonNull final String code) {return index.ofCodeOrName(code);}

	@Nullable
	public static PickAboveHUQtyPolicy ofNullableCode(@Nullable final String code) {return index.ofNullableCode(code);}

	public boolean isBlock() {return BLOCK.equals(this);}
}
