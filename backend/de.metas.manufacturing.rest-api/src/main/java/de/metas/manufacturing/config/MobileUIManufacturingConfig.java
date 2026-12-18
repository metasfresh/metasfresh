package de.metas.manufacturing.config;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.picking.config.mobileui.PickAttribute;
import de.metas.manufacturing.job.model.FinishedGoodsReceiveLine;
import de.metas.util.OptionalBoolean;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.api.AttributeConstants;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

@Value
@Builder(toBuilder = true)
public class MobileUIManufacturingConfig
{
	@NonNull OptionalBoolean isScanResourceRequired;
	@NonNull OptionalBoolean isAllowIssuingAnyHU;
	@Nullable ReceiveUnitType receiveUnitType;

	/**
	 * The editable-attribute list (global-only, v1 - {@code MobileUI_MFG_Config_Attribute} active rows in
	 * {@code SeqNo} order), replacing the retired per-attribute boolean flags. Empty when no config row exists
	 * or none of its child rows are active.
	 */
	@NonNull ImmutableList<AttributeCode> editableAttributeCodesInOrder;

	@NonNull OptionalBoolean isAllowFinishedGoodsReceiveToLU;
	@NonNull OptionalBoolean isAllowFinishedGoodsReceiveToTU;
	@NonNull OptionalBoolean isSkipFinishedGoodsReceiveTargetStep;
	@NonNull OptionalBoolean isCaptureCatchWeightAtReceipt;
	@NonNull OptionalBoolean isAllowReceiveWithoutPackingItem;
	@NonNull @Builder.Default OptionalBoolean isAllowEmptyingHUs = OptionalBoolean.UNKNOWN;
	@NonNull @Builder.Default OptionalBoolean isConfirmEmptyingHU = OptionalBoolean.UNKNOWN;
	@NonNull @Builder.Default OptionalBoolean isFinishedGoodsCatchWeightScanRequired = OptionalBoolean.UNKNOWN;
	@NonNull @Builder.Default OptionalBoolean isEnforceRawMaterialIssue = OptionalBoolean.UNKNOWN;

	@NonNull
	public ReceiveUnitType getReceiveUnitTypeEffective()
	{
		return receiveUnitType != null ? receiveUnitType : ReceiveUnitType.CU;
	}

	public boolean getIsAllowFinishedGoodsReceiveToLUEffective()
	{
		return isAllowFinishedGoodsReceiveToLU.orElseTrue();
	}

	public boolean getIsAllowFinishedGoodsReceiveToTUEffective()
	{
		return isAllowFinishedGoodsReceiveToTU.orElseTrue();
	}

	public boolean getIsSkipFinishedGoodsReceiveTargetStepEffective()
	{
		return isSkipFinishedGoodsReceiveTargetStep.orElseFalse();
	}

	public boolean getIsCaptureCatchWeightAtReceiptEffective()
	{
		return isCaptureCatchWeightAtReceipt.orElseTrue();
	}

	/** Opt-in, hence FALSE by default. */
	public boolean getIsAllowReceiveWithoutPackingItemEffective()
	{
		return isAllowReceiveWithoutPackingItem.orElseFalse();
	}

	public boolean getIsFinishedGoodsCatchWeightScanRequiredEffective()
	{
		return isFinishedGoodsCatchWeightScanRequired.orElseFalse();
	}

	/**
	 * Refuse finishing production when the main product was received but no raw material that has to be issued by hand was issued.
	 * Enforced unless switched off, hence TRUE by default.
	 */
	public boolean getIsEnforceRawMaterialIssueEffective()
	{
		return isEnforceRawMaterialIssue.orElseTrue();
	}

	@NonNull
	public FinishedGoodsReceiveLineConfig effectiveForReceiveLine(@NonNull final FinishedGoodsReceiveLine line)
	{
		return effectiveForReceiveLine(line.isMainFinishedGood(), line.getCatchWeightUOMId() != null);
	}

	/**
	 * @param isMainFinishedGood   {@code false} for a co-/by-product line. The three FinishedGoods* target flags and the
	 *                             catch-weight scan requirement exempt such a line; catch weight and
	 *                             receive-without-packing-item do not — they apply to every line.
	 * @param isCatchWeightProduct {@code true} if the line's product has a catch-weight UOM
	 */
	@NonNull
	public FinishedGoodsReceiveLineConfig effectiveForReceiveLine(final boolean isMainFinishedGood, final boolean isCatchWeightProduct)
	{
		// The three FinishedGoods* target flags exempt co-/by-products, and the polarity differs because "exempt" means the
		// opposite thing per flag: for the two allow-flags the co-/by-product must stay PERMITTED (it is
		// legitimately received into a TU, including an infinite-capacity one), whereas for the skip-flag it must
		// keep its target chooser, i.e. NOT skip. That exemption is a deliberately conservative default - those
		// co-/by-product paths keep exactly today's behaviour.
		//
		// Catch weight is deliberately NOT exempt: it applies to every line. Nothing is lost by not weighing at
		// receipt, because the weight of a catch-weight product is captured later at picking
		// (PickingJobPickCommand takes it from the operator), which is the whole point of switching it off here.
		// A product-data fallback would be meaningless: a nominal weight is exactly what a catch-weight product
		// declares untrustworthy - for anything else the kg/piece UOM conversion already answers it.
		//
		// Receive-without-packing-item is not exempt either, for the opposite reason: it is opt-in and off by
		// default, so exempting a line would force the extra target ON everywhere - what the flag exists to avoid.
		return FinishedGoodsReceiveLineConfig.builder()
				.allowReceiveToLU(!isMainFinishedGood || getIsAllowFinishedGoodsReceiveToLUEffective())
				.allowReceiveToTU(!isMainFinishedGood || getIsAllowFinishedGoodsReceiveToTUEffective())
				.captureCatchWeight(getIsCaptureCatchWeightAtReceiptEffective())
				.skipReceiveTargetStep(isMainFinishedGood && getIsSkipFinishedGoodsReceiveTargetStepEffective())
				.allowReceiveWithoutPackingItem(getIsAllowReceiveWithoutPackingItemEffective())
				// Main finished good only: co-/by-product lines keep receive-on-scan and manual input.
				// Independent of capturing the weight at receipt: without it the scan takes over lot and best-before date
				// only, and the weight is captured later at picking.
				.catchWeightScanRequired(isMainFinishedGood
						&& isCatchWeightProduct
						&& getIsFinishedGoodsCatchWeightScanRequiredEffective())
				.build();
	}

	/**
	 * @return the receipt attributes the operator cannot edit and the receipt sets itself: {@link PickAttribute#LotNo} if the
	 * lot number ({@code Lot-Nummer}) is not one of the {@link #editableAttributeCodesInOrder}, else empty. The best-before date is never in this set.
	 */
	@NonNull
	public Set<PickAttribute> getReadOnlyAttributes()
	{
		return editableAttributeCodesInOrder.contains(AttributeConstants.ATTR_LotNumber)
				? ImmutableSet.of()
				: ImmutableSet.of(PickAttribute.LotNo);
	}

	public MobileUIManufacturingConfig fallbackTo(@NonNull final MobileUIManufacturingConfig other)
	{
		final MobileUIManufacturingConfig result = MobileUIManufacturingConfig.builder()
				.isScanResourceRequired(this.isScanResourceRequired.ifUnknown(other.isScanResourceRequired))
				.isAllowIssuingAnyHU(this.isAllowIssuingAnyHU.ifUnknown(other.isAllowIssuingAnyHU))
				.receiveUnitType(this.receiveUnitType != null ? this.receiveUnitType : other.receiveUnitType)
				.editableAttributeCodesInOrder(!this.editableAttributeCodesInOrder.isEmpty() ? this.editableAttributeCodesInOrder : other.editableAttributeCodesInOrder)
				.isAllowFinishedGoodsReceiveToLU(this.isAllowFinishedGoodsReceiveToLU.ifUnknown(other.isAllowFinishedGoodsReceiveToLU))
				.isAllowFinishedGoodsReceiveToTU(this.isAllowFinishedGoodsReceiveToTU.ifUnknown(other.isAllowFinishedGoodsReceiveToTU))
				.isSkipFinishedGoodsReceiveTargetStep(this.isSkipFinishedGoodsReceiveTargetStep.ifUnknown(other.isSkipFinishedGoodsReceiveTargetStep))
				.isCaptureCatchWeightAtReceipt(this.isCaptureCatchWeightAtReceipt.ifUnknown(other.isCaptureCatchWeightAtReceipt))
				.isAllowReceiveWithoutPackingItem(this.isAllowReceiveWithoutPackingItem.ifUnknown(other.isAllowReceiveWithoutPackingItem))
				.isAllowEmptyingHUs(this.isAllowEmptyingHUs.ifUnknown(other.isAllowEmptyingHUs))
				.isConfirmEmptyingHU(this.isConfirmEmptyingHU.ifUnknown(other.isConfirmEmptyingHU))
				.isFinishedGoodsCatchWeightScanRequired(this.isFinishedGoodsCatchWeightScanRequired.ifUnknown(other.isFinishedGoodsCatchWeightScanRequired))
				.isEnforceRawMaterialIssue(this.isEnforceRawMaterialIssue.ifUnknown(other.isEnforceRawMaterialIssue))
				.build();
		if (result.equals(this))
		{
			return this;
		}
		else if (result.equals(other))
		{
			return other;
		}
		else
		{
			return result;
		}
	}

	public static Optional<MobileUIManufacturingConfig> merge(@Nullable final MobileUIManufacturingConfig... configs)
	{
		if (configs == null || configs.length <= 0)
		{
			return Optional.empty();
		}

		MobileUIManufacturingConfig result = null;
		for (final MobileUIManufacturingConfig config : configs)
		{
			if (config == null)
			{
				continue;
			}

			result = result != null ? result.fallbackTo(config) : config;
		}

		return Optional.ofNullable(result);
	}

}