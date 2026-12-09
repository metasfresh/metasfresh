package de.metas.picking.rest_api;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/**
 * Actions of the picking mobile application that a role can be granted separately
 * ({@code Mobile_Application_Action.InternalName} of the picking application).
 */
@RequiredArgsConstructor
@Getter
public enum PickingAction
{
	/** the "Unpack item" flow: resolve the scanned code, then unpick a product quantity out of a packed HU */
	UnpickItem("unpickItem"),
	;

	@NonNull private final String internalName;
}
