package de.metas.manufacturing.job.model;

import de.metas.handlingunits.HUPIItemProductId;
import de.metas.i18n.ITranslatableString;
import de.metas.i18n.TranslatableStringBuilder;
import de.metas.i18n.TranslatableStrings;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.UomId;
import de.metas.workflow.rest_api.model.WFActivityStatus;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;
import java.util.Objects;

@Value
public class FinishedGoodsReceiveLine
{
	@NonNull FinishedGoodsReceiveLineId id;
	@NonNull ProductId productId;
	@NonNull ITranslatableString productName;
	@NonNull String productValue;
	@NonNull ImmutableAttributeSet attributes;
	@NonNull Quantity qtyToReceive;
	@NonNull Quantity qtyReceived;
	@Nullable PPOrderBOMLineId coProductBOMLineId;
	/** {@code false} if the quantity of this line is received automatically (issue method "Receive as issued"), so the operator must not receive it by hand */
	boolean allowManualReceipt;

	@Nullable ReceivingTarget receivingTarget;
	@Nullable UomId catchWeightUOMId;
	@Nullable HUPIItemProductId tuPIItemProductId;

	@NonNull WFActivityStatus status;

	@Builder(toBuilder = true)
	private FinishedGoodsReceiveLine(
			@NonNull final ProductId productId,
			@NonNull final ITranslatableString productName,
			@NonNull final String productValue,
			@NonNull final ImmutableAttributeSet attributes,
			@NonNull final Quantity qtyToReceive,
			@NonNull final Quantity qtyReceived,
			@Nullable final PPOrderBOMLineId coProductBOMLineId,
			final boolean allowManualReceipt,
			@Nullable final ReceivingTarget receivingTarget,
			@Nullable final UomId catchWeightUOMId,
			@Nullable final HUPIItemProductId tuPIItemProductId)
	{
		this.productId = productId;
		this.productName = productName;
		this.productValue = productValue;
		this.attributes = attributes;
		this.qtyToReceive = qtyToReceive;
		this.qtyReceived = qtyReceived;
		this.coProductBOMLineId = coProductBOMLineId;
		this.allowManualReceipt = allowManualReceipt;

		this.receivingTarget = receivingTarget;
		this.tuPIItemProductId = tuPIItemProductId;

		this.id = coProductBOMLineId == null
				? FinishedGoodsReceiveLineId.FINISHED_GOODS
				: FinishedGoodsReceiveLineId.ofCOProductBOMLineId(coProductBOMLineId);
		this.catchWeightUOMId = catchWeightUOMId;

		this.status = computeStatus(qtyToReceive, qtyReceived);
	}

	/**
	 * @return {@code true} for the main finished good, {@code false} for a co- or by-product line
	 */
	public boolean isMainFinishedGood() {return coProductBOMLineId == null;}

	private static WFActivityStatus computeStatus(
			@NonNull final Quantity qtyToReceive,
			@NonNull final Quantity qtyReceived)
	{
		if (qtyReceived.isZero())
		{
			return WFActivityStatus.NOT_STARTED;
		}

		final Quantity qtyToReceiveRemaining = qtyToReceive.subtract(qtyReceived);
		return qtyToReceiveRemaining.signum() != 0 ? WFActivityStatus.IN_PROGRESS : WFActivityStatus.COMPLETED;
	}

	public FinishedGoodsReceiveLine withReceivingTarget(@Nullable final ReceivingTarget receivingTarget)
	{
		return !Objects.equals(this.receivingTarget, receivingTarget)
				? toBuilder().receivingTarget(receivingTarget).build()
				: this;
	}

	public FinishedGoodsReceiveLine withTuPIItemProductId(@Nullable final HUPIItemProductId tuPIItemProductId)
	{
		return !Objects.equals(this.tuPIItemProductId, tuPIItemProductId)
				? toBuilder().tuPIItemProductId(tuPIItemProductId).build()
				: this;
	}

	public FinishedGoodsReceiveLine withQtyReceived(@NonNull final Quantity qtyReceived)
	{
		return !Objects.equals(this.qtyReceived, qtyReceived)
				? toBuilder().qtyReceived(qtyReceived).build()
				: this;
	}

	@NonNull
	public ITranslatableString getProductValueAndProductName()
	{
		final TranslatableStringBuilder message = TranslatableStrings.builder()
				.append(getProductValue())
				.append(" ")
				.append(getProductName());

		return message.build();
	}
}
