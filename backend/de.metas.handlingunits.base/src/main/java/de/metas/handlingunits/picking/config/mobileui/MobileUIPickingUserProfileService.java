package de.metas.handlingunits.picking.config.mobileui;

import de.metas.bpartner.BPartnerId;
import de.metas.handlingunits.picking.config.PickingConfigRepositoryV2;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.service.ISysConfigBL;
import org.compiere.Adempiere;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.function.UnaryOperator;

@Service
@RequiredArgsConstructor
public class MobileUIPickingUserProfileService
{
	/**
	 * {@code Y}: a mobile pick is limited to the pick-from HU's qty (no virtual inventory for a missing qty).
	 * {@code N}: a missing qty is made up by a virtual inventory.
	 */
	public static final String SYSCONFIG_BlockPickingAboveHUQty = "de.metas.handlingunits.picking.job.BlockPickingAboveHUQty";
	/** Applies when no sysconfig record exists; {@code false} keeps the virtual inventory behaviour. */
	private static final boolean DEFAULT_BlockPickingAboveHUQty = false;

	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final MobileUIPickingUserProfileRepository profileRepository;
	@NonNull private final PickingConfigRepositoryV2 pickingConfigRepositoryV2;

	@NonNull
	public static MobileUIPickingUserProfileService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		return new MobileUIPickingUserProfileService(new MobileUIPickingUserProfileRepository(), new PickingConfigRepositoryV2());
	}

	@NonNull
	public MobileUIPickingUserProfile getProfile()
	{
		return profileRepository.getProfile();
	}

	@NonNull
	public PickingJobOptions getPickingJobOptions(@Nullable final BPartnerId customerId)
	{
		return profileRepository.getPickingJobOptions(customerId);
	}

	@NonNull
	public PickingJobAggregationType getAggregationType(@Nullable final BPartnerId customerId)
	{
		return profileRepository.getAggregationType(customerId);
	}

	public boolean isConsiderAttributes()
	{
		return pickingConfigRepositoryV2.getPickingConfig().isConsiderAttributes();
	}

	/**
	 * @return {@code true} if a mobile pick is limited to the pick-from HU's qty, {@code false} if a missing qty is made up by a virtual inventory
	 */
	public boolean isLimitPickToHUQty()
	{
		return sysConfigBL.getBooleanValue(SYSCONFIG_BlockPickingAboveHUQty, DEFAULT_BlockPickingAboveHUQty);
	}

	public void update(@NonNull UnaryOperator<MobileUIPickingUserProfile> updater)
	{
		profileRepository.update(updater);
	}
}
