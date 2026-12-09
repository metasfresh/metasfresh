package de.metas.frontend_testing.hutransform;

import com.google.common.collect.ImmutableList;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.JsonCreateMasterdataResponse;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.allocation.transfer.LUTUResult;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;

import java.util.List;

/**
 * Packs an existing TU onto an existing LU via the same {@link HUTransformService#tuToExistingLU} the HU-editor
 * "Transform" uses. This lets a test put a SECOND TU under an LU that a picking flow created, which the picking UI
 * itself never does (it keeps filling the single open TU).
 */
public class TUToExistingLUCommand
{
	@NonNull private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);

	@NonNull private final JsonTUToExistingLURequest request;

	@Builder
	private TUToExistingLUCommand(@NonNull final JsonTUToExistingLURequest request)
	{
		this.request = request;
	}

	public JsonTUToExistingLUResponse execute()
	{
		final MasterdataContext context = buildContext();
		final HuId tuId = context.getId(request.getTu(), HuId.class);
		final HuId luId = context.getId(request.getLu(), HuId.class);

		final LUTUResult result = huTrxBL.process((final IHUContext huContext) -> {
			return HUTransformService.newInstance(huContext)
					.tuToExistingLU(handlingUnitsBL.getById(tuId), QtyTU.ONE, handlingUnitsBL.getById(luId));
		});

		final List<String> addedTuHuIds = result.getAllTURecords().stream()
				.map(I_M_HU::getM_HU_ID)
				.map(String::valueOf)
				.collect(ImmutableList.toImmutableList());

		return JsonTUToExistingLUResponse.builder()
				.luHuId(String.valueOf(luId.getRepoId()))
				.addedTuHuIds(addedTuHuIds)
				.build();
	}

	/** Same identifier resolution as {@code GetHUQRCodeCommand}: masterdata HUs + identifiers registered by earlier expectations. */
	private MasterdataContext buildContext()
	{
		final MasterdataContext context = new MasterdataContext();

		final JsonCreateMasterdataResponse masterdata = request.getMasterdata();
		if (masterdata != null)
		{
			masterdata.getHandlingUnits().forEach((identifierStr, handlingUnit) ->
					context.putIdentifier(Identifier.ofString(identifierStr), HuId.ofObject(handlingUnit.getHuId())));
		}

		context.putFromJson(request.getContext());

		return context;
	}
}
