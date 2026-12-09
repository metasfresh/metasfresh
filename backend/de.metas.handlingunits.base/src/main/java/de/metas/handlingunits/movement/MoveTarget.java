package de.metas.handlingunits.movement;

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.warehouse.LocatorId;

import javax.annotation.Nullable;

@Value
@Builder
class MoveTarget
{
	@Nullable LocatorId locatorId;
	@Nullable HUQRCode huQRCode;
	@Nullable HuId huId;

	boolean isPlaceAggTUsOnNewLUAfterMove;

	static MoveTarget ofHuId(@NonNull final HuId huId)
	{
		return builder()
				.huId(huId)
				.isPlaceAggTUsOnNewLUAfterMove(false)
				.build();
	}
}
