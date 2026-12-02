package de.metas.handlingunits.movement;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsItemId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.movement.api.IHUMovementBL;
import de.metas.handlingunits.movement.generate.HUMovementGenerateRequest;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.i18n.AdMessageKey;
import de.metas.scannable_code.ScannedCode;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.PlainContextAware;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.api.IWarehouseDAO;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class MoveHUCommand
{
	private final static AdMessageKey ONLY_TUS_ON_LUS = AdMessageKey.of("de.metas.handlingunits.movement.MoveHUCommand.ONLY_TUS_ON_LUS");

	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IHUMovementBL huMovementBL = Services.get(IHUMovementBL.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final HUTransformService huTransformService;
	private final HUQRCodesService huQRCodesService;

	@NonNull private final ImmutableSet<MoveHURequestItem> requestItems;
	/** {@code null} if the move target is given as an {@code M_HU_ID} */
	@Nullable private final MoveTarget target;
	@Nullable private final HuId targetHuId;

	@Builder
	private MoveHUCommand(
			@NonNull final HUQRCodesService huQRCodesService,
			@NonNull final Set<MoveHURequestItem> requestItems,
			@Nullable final ScannedCode targetQRCode,
			@Nullable final HuId targetHuId)
	{
		if ((targetQRCode == null) == (targetHuId == null))
		{
			throw new AdempiereException("Exactly one of targetQRCode and targetHuId is required, but got targetQRCode=" + targetQRCode + ", targetHuId=" + targetHuId);
		}

		this.huTransformService = HUTransformService.builder()
				.huQRCodesService(huQRCodesService)
				.build();

		this.huQRCodesService = huQRCodesService;
		this.requestItems = ImmutableSet.copyOf(requestItems);

		this.targetHuId = targetHuId;
		this.target = targetQRCode != null ? new MoveTargetResolver().resolve(targetQRCode) : null;
	}

	public ImmutableSet<HuId> execute()
	{
		if (requestItems.isEmpty())
		{
			//nothing to move
			return ImmutableSet.of();
		}

		return trxManager.callInThreadInheritedTrx(this::executeInTrx);
	}

	private ImmutableSet<HuId> executeInTrx()
	{
		if (targetHuId != null)
		{
			return getMoveToTargetHUFunction(targetHuId)
					.apply(extractHUIdsToMove());
		}
		else if (target.getLocatorId() != null)
		{
			return moveHUIdsToLocator(extractHUIdsToMove(), target.getLocatorId());
		}
		else if (target.getHuQRCode() != null)
		{
			return getMoveToTargetHUFunction(huQRCodesService.getHuIdByQRCode(target.getHuQRCode()))
					.apply(extractHUIdsToMove());
		}
		else
		{
			throw new AdempiereException("Move target not handled: " + target);
		}
	}

	@NonNull
	private Function<List<HuId>, ImmutableSet<HuId>> getMoveToTargetHUFunction(@NonNull final HuId toHuId)
	{
		final I_M_HU targetHU = handlingUnitsBL.getById(toHuId);
		if (handlingUnitsBL.isDestroyed(targetHU))
		{
			handlingUnitsBL.reactivateDestroyedHU(targetHU, PlainContextAware.newWithThreadInheritedTrx());
		}

		if (handlingUnitsBL.isLoadingUnit(targetHU))
		{
			return getMoveToLUFunction(targetHU);
		}
		else if (handlingUnitsBL.isTransportUnit(targetHU))
		{
			return getMoveToTUFunction(targetHU);
		}
		else if (handlingUnitsBL.isVirtual(targetHU))
		{
			return getMoveToCUFunction(targetHU);
		}
		else
		{
			throw new AdempiereException("Unsupported target!");
		}
	}

	@NonNull
	private Function<List<HuId>, ImmutableSet<HuId>> getMoveToCUFunction(final I_M_HU targetHU)
	{
		if (!handlingUnitsBL.isVirtual(targetHU))
		{
			throw new AdempiereException("Invalid target HU! Expecting CU type, but got=" + handlingUnitsBL.getHU_UnitType(targetHU));
		}

		final LocatorId locatorIdOfTargetHU = warehouseDAO.getLocatorIdByRepoId(targetHU.getM_Locator_ID());

		return (huIdsToMove) -> {
			final List<I_M_HU> husToMove = handlingUnitsBL.getByIds(huIdsToMove);

			if (husToMove.stream().anyMatch(tu -> !handlingUnitsBL.isVirtual(tu)))
			{
				// keep in sync with misc/services/mobile-webui/mobile-webui-frontend/src/apps/huManager/containers/HUManagerScreen.jsx, see isAllowMove
				throw new AdempiereException("Expecting only CUs to be moved");
			}

			moveHUsToLocator(husToMove, locatorIdOfTargetHU);

			huTransformService.cusToExistingCU(husToMove, targetHU);

			return ImmutableSet.copyOf(huIdsToMove);
		};
	}

	@NonNull
	private Function<List<HuId>, ImmutableSet<HuId>> getMoveToLUFunction(final I_M_HU targetHU)
	{
		if (!handlingUnitsBL.isLoadingUnit(targetHU))
		{
			throw new AdempiereException("Invalid target HU! Expecting LU type, but got=" + handlingUnitsBL.getHU_UnitType(targetHU));
		}

		final LocatorId locatorIdOfTargetHU = warehouseDAO.getLocatorIdByRepoId(targetHU.getM_Locator_ID());

		return (huIdsToMove) -> {
			final List<I_M_HU> husToMove = handlingUnitsBL.getByIds(huIdsToMove);

			if (husToMove.stream().anyMatch(tu -> !handlingUnitsBL.isTransportUnit(tu)))
			{
				throw new AdempiereException(ONLY_TUS_ON_LUS);
			}

			moveHUsToLocator(husToMove, locatorIdOfTargetHU);

			huTransformService.tusToExistingLU(husToMove, targetHU);

			return ImmutableSet.copyOf(huIdsToMove);
		};
	}

	@NonNull
	private Function<List<HuId>, ImmutableSet<HuId>> getMoveToTUFunction(final I_M_HU targetHU)
	{
		if (!handlingUnitsBL.isTransportUnit(targetHU))
		{
			throw new AdempiereException("Invalid target HU! Expecting TU type, but got=" + handlingUnitsBL.getHU_UnitType(targetHU));
		}

		final LocatorId locatorIdOfTargetHU = warehouseDAO.getLocatorIdByRepoId(targetHU.getM_Locator_ID());

		return (huIdsToMove) -> {
			final List<I_M_HU> husToMove = handlingUnitsBL.getByIds(huIdsToMove);

			if (husToMove.stream().anyMatch(tu -> !handlingUnitsBL.isVirtual(tu)))
			{
				throw new AdempiereException("Expecting only CUs to be moved");
			}

			moveHUsToLocator(husToMove, locatorIdOfTargetHU);

			huTransformService.cusToExistingTU(husToMove, targetHU);
			return ImmutableSet.copyOf(huIdsToMove);
		};
	}

	@NonNull
	private List<HuId> extractHUIdsToMove()
	{
		return requestItems.stream()
				.flatMap(this::extractHuIdsToMove)
				.collect(ImmutableList.toImmutableList());
	}

	@NonNull
	private Stream<HuId> extractHuIdsToMove(@NonNull final MoveHURequestItem requestItem)
	{
		if (requestItem.getNumberOfTUs() == null || requestItem.getNumberOfTUs().isOne())
		{
			final HuId splitHuId = huTransformService.extractToTopLevel(requestItem.getHuId(), requestItem.getHuQRCode());
			return Stream.of(splitHuId);
		}
		return huTransformService.extractFromAggregatedByQrCode(
						requestItem.getHuId(),
						requestItem.getHuQRCode(),
						requestItem.getNumberOfTUs(),
						getNewLUPackingInstructionsForAggregateSplit(requestItem.getHuId()).orElse(null))
				.stream();
	}

	@NonNull
	private ImmutableSet<HuId> moveHUIdsToLocator(@NonNull final Collection<HuId> huIds, @NonNull final LocatorId locatorId)
	{
		final List<I_M_HU> husToMove = handlingUnitsBL.getByIds(huIds);
		moveHUsToLocator(husToMove, locatorId);
		return ImmutableSet.copyOf(huIds);
	}

	private void moveHUsToLocator(final @NonNull List<I_M_HU> husToMove, @NonNull final LocatorId locatorId)
	{
		final Map<Integer, List<HuId>> diffLocatorToHuIds = husToMove.stream()
				.filter(hu -> hu.getM_Locator_ID() != locatorId.getRepoId())
				.collect(Collectors.groupingBy(I_M_HU::getM_Locator_ID,
						Collectors.mapping(hu -> HuId.ofRepoId(hu.getM_HU_ID()),
								Collectors.toList())));

		if (diffLocatorToHuIds.isEmpty())
		{
			return;
		}

		diffLocatorToHuIds.values()
				.forEach(huIdsSharingTheSameLocator -> huMovementBL.moveHUs(HUMovementGenerateRequest.builder()
						.toLocatorId(locatorId)
						.huIdsToMove(huIdsSharingTheSameLocator)
						.movementDate(SystemTime.asInstant())
						.build()));
	}

	@NonNull
	private Optional<HuPackingInstructionsItemId> getNewLUPackingInstructionsForAggregateSplit(@NonNull final HuId tuId)
	{
		if (!target.isPlaceAggTUsOnNewLUAfterMove())
		{
			return Optional.empty();
		}

		final I_M_HU_PI tuPI = handlingUnitsBL.getEffectivePI(tuId);
		if (tuPI == null)
		{
			return Optional.empty();
		}

		return handlingUnitsDAO.retrieveDefaultParentPIItemId(tuPI, X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit, null);
	}
}
