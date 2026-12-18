package de.metas.handlingunits.pporder.api;

import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.HuId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Finished goods HUs received on a production order whose label was not printed yet,
 * together with the receipt candidates ({@code PP_Order_Qty}) they come from.
 */
@Value
@Builder
public class FinishedGoodsReceivedHUsToLabel
{
	/**
	 * The received HUs and their top-level HUs.
	 */
	@NonNull ImmutableSet<HuId> huIds;

	/**
	 * The receipt candidates to be marked as "label printed" once the labels of {@link #huIds} were printed.
	 */
	@NonNull ImmutableSet<PPOrderQtyId> receiptCandidateIds;

	public boolean isEmpty()
	{
		return huIds.isEmpty();
	}
}
