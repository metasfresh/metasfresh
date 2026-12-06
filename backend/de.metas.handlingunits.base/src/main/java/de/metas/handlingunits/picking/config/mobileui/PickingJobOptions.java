package de.metas.handlingunits.picking.config.mobileui;

import com.fasterxml.jackson.annotation.JsonIgnore;
import de.metas.common.util.CoalesceUtil;
import de.metas.handlingunits.picking.job.service.CreateShipmentPolicy;
import de.metas.scannable_code.format.ScannableCodeFormatId;
import de.metas.util.OptionalBoolean;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;

@Value
@EqualsAndHashCode(doNotUseGetters = true)
public class PickingJobOptions
{
	@Nullable PickingJobAggregationType aggregationType;
	boolean isAllowPickingAnyHU;
	boolean isAlwaysSplitHUsEnabled;
	boolean isShipOnCloseLU;
	@NonNull AllowedPickToStructures allowedPickToStructures;
	@NonNull PickAttributesConfig pickAttributes;
	boolean isCatchWeightTUPickingEnabled;
	boolean considerSalesOrderCapacity;
	boolean isAllowSkippingRejectedReason;
	boolean isShowConfirmationPromptWhenOverPick;
	boolean isAllowCompletingPartialPickingJob;
	boolean isShowLastPickedBestBeforeDateForLines;
	boolean isAnonymousPickHUsOnTheFly;
	@NonNull OptionalBoolean pickingSlotRequired;
	/** When {@code true}, the picker is warned before confirming a pick whose HU best-before date undercuts the delivery date threshold. */
	boolean isWarnShelfLifeUndercut;
	@NonNull OptionalBoolean displayPickingSlotSuggestions;
	@NonNull CreateShipmentPolicy createShipmentPolicy;
	@NonNull OptionalBoolean completeJobAutomatically;
	@Nullable PickingLineGroupBy pickingLineGroupBy;
	@Nullable PickingLineSortBy pickingLineSortBy;
	/** null = not set (customer: use the profile's) */
	@Getter(AccessLevel.NONE) @Nullable CUQtyEntryMode cuQtyEntryMode;
	/** null = not set (customer: use the profile's) */
	@Nullable ScannableCodeFormatId cuLabelFormatId;
	/** {@code null} = not set on this level (a per-customer options record); falls back to the profile's value, see {@link #fallbackTo} */
	@Getter(AccessLevel.NONE) @Nullable PickAboveHUQtyPolicy pickAboveHUQtyPolicy;

	@Builder(toBuilder = true)
	private PickingJobOptions(
			@Nullable final PickingJobAggregationType aggregationType,
			final boolean isAllowPickingAnyHU,
			final boolean isAlwaysSplitHUsEnabled,
			final boolean isShipOnCloseLU,
			@NonNull final AllowedPickToStructures allowedPickToStructures,
			@Nullable final PickAttributesConfig pickAttributes,
			final boolean isCatchWeightTUPickingEnabled,
			final boolean considerSalesOrderCapacity,
			final boolean isAllowSkippingRejectedReason,
			final boolean isShowConfirmationPromptWhenOverPick,
			final boolean isAllowCompletingPartialPickingJob,
			final boolean isShowLastPickedBestBeforeDateForLines,
			final boolean isAnonymousPickHUsOnTheFly,
			@Nullable final OptionalBoolean pickingSlotRequired,
			final boolean isWarnShelfLifeUndercut,
			@Nullable final OptionalBoolean displayPickingSlotSuggestions,
			@NonNull final CreateShipmentPolicy createShipmentPolicy,
			@Nullable final OptionalBoolean completeJobAutomatically,
			@Nullable final PickingLineGroupBy pickingLineGroupBy,
			@Nullable final PickingLineSortBy pickingLineSortBy,
			@Nullable final CUQtyEntryMode cuQtyEntryMode,
			@Nullable final ScannableCodeFormatId cuLabelFormatId,
			@Nullable final PickAboveHUQtyPolicy pickAboveHUQtyPolicy)
	{
		this.aggregationType = aggregationType;
		this.isAllowPickingAnyHU = isAllowPickingAnyHU;
		this.isAlwaysSplitHUsEnabled = isAlwaysSplitHUsEnabled;
		this.isShipOnCloseLU = isShipOnCloseLU;
		this.allowedPickToStructures = allowedPickToStructures;
		this.pickAttributes = pickAttributes != null ? pickAttributes : PickAttributesConfig.UNKNOWN;
		this.isCatchWeightTUPickingEnabled = isCatchWeightTUPickingEnabled;
		this.considerSalesOrderCapacity = considerSalesOrderCapacity;
		this.isAllowSkippingRejectedReason = isAllowSkippingRejectedReason;
		this.isShowConfirmationPromptWhenOverPick = isShowConfirmationPromptWhenOverPick;
		this.isAllowCompletingPartialPickingJob = isAllowCompletingPartialPickingJob;
		this.isShowLastPickedBestBeforeDateForLines = isShowLastPickedBestBeforeDateForLines;
		this.isAnonymousPickHUsOnTheFly = isAnonymousPickHUsOnTheFly;
		this.pickingSlotRequired = pickingSlotRequired != null ? pickingSlotRequired : OptionalBoolean.UNKNOWN;
		this.isWarnShelfLifeUndercut = isWarnShelfLifeUndercut;
		this.displayPickingSlotSuggestions = displayPickingSlotSuggestions != null ? displayPickingSlotSuggestions : OptionalBoolean.FALSE;
		this.createShipmentPolicy = createShipmentPolicy;
		this.completeJobAutomatically = completeJobAutomatically != null ? completeJobAutomatically : OptionalBoolean.UNKNOWN;
		this.pickingLineGroupBy = pickingLineGroupBy;
		this.pickingLineSortBy = pickingLineSortBy;
		this.cuQtyEntryMode = cuQtyEntryMode;
		this.cuLabelFormatId = cuLabelFormatId;
		this.pickAboveHUQtyPolicy = pickAboveHUQtyPolicy;
	}

	public Optional<PickingLineGroupBy> getPickingLineGroupBy() {return Optional.ofNullable(pickingLineGroupBy);}

	public Optional<PickingLineSortBy> getPickingLineSortBy() {return Optional.ofNullable(pickingLineSortBy);}

	@NonNull
	public CUQtyEntryMode getCUQtyEntryModeOrDefault() {return CoalesceUtil.coalesceNotNull(cuQtyEntryMode, CUQtyEntryMode.DEFAULT);}

	@NonNull
	public CUQtyEntryPolicy getCUQtyEntryPolicy() {return getCUQtyEntryModeOrDefault().getPolicy();}

	public Optional<CUQtyEntryMode> getCUQtyEntryMode() {return Optional.ofNullable(cuQtyEntryMode);}

	public Optional<ScannableCodeFormatId> getCULabelFormatId() {return Optional.ofNullable(cuLabelFormatId);}

	public boolean isStrictlyAllowed(@NonNull final PickToStructure pickToStructure) {return allowedPickToStructures.isStrictlyAllowed(pickToStructure);}

	public PickingJobOptions fallbackTo(@NonNull final PickingJobOptions fallback)
	{
		final PickingJobOptions newValue = toBuilder()
				.allowedPickToStructures(this.allowedPickToStructures.fallbackTo(fallback.allowedPickToStructures))
				.pickAttributes(this.pickAttributes.fallbackTo(fallback.pickAttributes))
				.pickingSlotRequired(this.pickingSlotRequired.ifUnknown(fallback.getPickingSlotRequired()))
				.displayPickingSlotSuggestions(this.displayPickingSlotSuggestions.ifUnknown(fallback.getDisplayPickingSlotSuggestions()))
				.completeJobAutomatically(this.completeJobAutomatically.ifUnknown(fallback.getCompleteJobAutomatically()))
				.cuQtyEntryMode(CoalesceUtil.coalesce(this.cuQtyEntryMode, fallback.cuQtyEntryMode))
				.cuLabelFormatId(CoalesceUtil.coalesce(this.cuLabelFormatId, fallback.cuLabelFormatId))
				.pickAboveHUQtyPolicy(CoalesceUtil.coalesce(this.pickAboveHUQtyPolicy, fallback.pickAboveHUQtyPolicy))
				.build();

		return Objects.equals(this, newValue) ? this : newValue;
	}

	@NonNull
	@JsonIgnore
	public PickAboveHUQtyPolicy getPickAboveHUQtyPolicyOrDefault()
	{
		return CoalesceUtil.coalesceNotNull(pickAboveHUQtyPolicy, PickAboveHUQtyPolicy.DEFAULT);
	}

	/** @return {@code true} if a mobile pick is limited to the pick-from HU's qty, {@code false} if a missing qty is made up by a virtual inventory */
	@JsonIgnore
	public boolean isLimitPickToHUQty()
	{
		return getPickAboveHUQtyPolicyOrDefault().isBlock();
	}

	public boolean isStrictlyAllowed(@NonNull final PickToStructure structure)
	{
		return allowedPickToStructures.isStrictlyAllowed(structure);
	}

	@JsonIgnore
	public boolean isPickingSlotRequired()
	{
		return getPickingSlotRequired().orElse(true);
	}
}
