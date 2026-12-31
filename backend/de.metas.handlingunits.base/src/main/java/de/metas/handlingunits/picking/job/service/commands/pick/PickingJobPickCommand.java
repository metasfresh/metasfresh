package de.metas.handlingunits.picking.job.service.commands.pick;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.HUContextHolder;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IMutableHUContext;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.allocation.transfer.HUTransformService.LUExtractTUsRequest;
import de.metas.handlingunits.allocation.transfer.LUTUResult;
import de.metas.handlingunits.allocation.transfer.LUTUResult.LU;
import de.metas.handlingunits.allocation.transfer.LUTUResult.TU;
import de.metas.handlingunits.allocation.transfer.LUTUResult.TUPart;
import de.metas.handlingunits.allocation.transfer.LUTUResult.TUsList;
import de.metas.handlingunits.exceptions.HUException;
import de.metas.handlingunits.grai.GRAI;
import de.metas.handlingunits.grai.GRAISet;
import de.metas.handlingunits.inventory.CreateVirtualInventoryWithQtyReq;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.picking.PackToSpec;
import de.metas.handlingunits.picking.QtyRejectedReasonCode;
import de.metas.handlingunits.picking.QtyRejectedWithReason;
import de.metas.handlingunits.picking.candidate.commands.PackToHUsProducer;
import de.metas.handlingunits.picking.config.mobileui.CUQtyEntryPolicy;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickingJobOptions;
import de.metas.handlingunits.picking.job.model.CurrentPickingTarget;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.LocatorInfo;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.handlingunits.picking.job.model.PickingJobStep;
import de.metas.handlingunits.picking.job.model.PickingJobStepId;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFrom;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFromKey;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickedTo;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickedToHU;
import de.metas.handlingunits.picking.job.model.PickingUnit;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.handlingunits.picking.job.service.PickingCULabelService;
import de.metas.handlingunits.picking.job.service.PickingJobService;
import de.metas.handlingunits.picking.job.service.PickingJobSlotService;
import de.metas.handlingunits.picking.job.service.external.bpartner.PickingJobBPartnerService;
import de.metas.handlingunits.picking.job.service.external.hu.PickingJobHUService;
import de.metas.handlingunits.picking.job.service.external.product.PickingJobProductService;
import de.metas.handlingunits.picking.job.service.external.shipmentschedule.PickingJobShipmentScheduleService;
import de.metas.handlingunits.picking.job.service.external.shipmentschedule.ShipmentScheduleInfo;
import de.metas.handlingunits.picking.job.service.external.warehouse.PickingJobWarehouseService;
import de.metas.handlingunits.picking.job.service.shelflife.PickingShelfLifeCheck;
import de.metas.handlingunits.picking.job.service.shelflife.ShelfLifeTooShortException;
import de.metas.handlingunits.picking.plan.generator.pickFromHUs.PickFromHUsGetRequest;
import de.metas.handlingunits.picking.plan.generator.pickFromHUs.PickFromHUsSupplier;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.model.IHUQRCode;
import de.metas.handlingunits.serialno.SerialNoSet;
import de.metas.handlingunits.qrcodes.special.PickOnTheFlyQRCode;
import de.metas.handlingunits.reservation.HUReservationDocRef;
import de.metas.handlingunits.shipmentschedule.api.AddQtyPickedRequest;
import de.metas.handlingunits.storage.IHUStorageFactory;
import de.metas.handlingunits.util.CatchWeightHelper;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.logging.LogManager;
import de.metas.picking.api.PickingSlotId;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.quantity.StockQtyAndUOMQty;
import de.metas.quantity.StockQtyAndUOMQtys;
import de.metas.scannable_code.ScannedCode;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.X12DE355;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.Optionals;
import de.metas.util.Services;
import de.metas.workplace.Workplace;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.IAutoCloseable;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_UOM;
import org.compiere.util.TimeUtil;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

public class PickingJobPickCommand
{
	private static final Logger logger = LogManager.getLogger(PickingJobPickCommand.class);
	private final static AdMessageKey HU_CANNOT_BE_PICKED_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.HU_CANNOT_BE_PICKED_ERROR_MSG");
	private final static AdMessageKey TU_CANNOT_BE_PICKED_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.TU_CANNOT_BE_PICKED_ERROR_MSG");
	private final static AdMessageKey PICKING_UNIT_NOT_SUPPORTED_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.PICKING_UNIT_NOT_SUPPORTED_ERROR_MSG");
	private final static AdMessageKey QTY_REJECTED_ALTERNATIVES_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.QTY_REJECTED_ALTERNATIVES_ERROR_MSG");
	private final static AdMessageKey NO_QR_CODE_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.NO_QR_CODE_ERROR_MSG");
	private final static AdMessageKey CANNOT_PACK_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.CANNOT_PACK_ERROR_MSG");
	private final static AdMessageKey INVALID_NUMBER_QR_CODES_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.INVALID_NUMBER_QR_CODES_ERROR_MSG");
	private final static AdMessageKey UNKNOWN_TARGET_LU_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.UNKNOWN_TARGET_LU_ERROR_MSG");
	private final static AdMessageKey ERR_NotEnoughTUsFound = AdMessageKey.of("de.metas.handlingunits.picking.job.NOT_ENOUGH_TUS_ERROR_MSG");
	private final static AdMessageKey ERR_LMQ_ManualCatchWeightMustBePresent = AdMessageKey.of("de.metas.handlingunits.picking.job.CATCH_WEIGHT_LM_QR_CODE_ERROR_MSG");
	private final static AdMessageKey NO_QTY_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.NO_QTY_ERROR_MSG");
	private final static AdMessageKey HU_NOT_IN_VALID_PICKING_LOCATOR_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.HU_NOT_IN_VALID_PICKING_LOCATOR");
	public static final AdMessageKey CU_NO_OPEN_TU_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.CU_NO_OPEN_TU");
	public static final AdMessageKey CU_EACH_ONLY_FOR_PIECES_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.CU_EACH_ONLY_FOR_PIECES");
	public static final AdMessageKey PICK_OVERDELIVERY_BLOCKED_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.PICK_OVERDELIVERY_BLOCKED_ERROR_MSG");

	//
	// Services
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final PickingJobProductService productService;
	@NonNull private final PickingJobBPartnerService bpartnerService;
	@NonNull private final PickingJobWarehouseService warehouseService;
	@NonNull private final PickingJobShipmentScheduleService shipmentScheduleService;
	@NonNull private final PickingJobService pickingJobService;
	@NonNull private final PickingJobRepository pickingJobRepository;
	@NonNull private final PickingJobSlotService pickingSlotService;
	@NonNull private final PickingJobHUService huService;
	@NonNull private final PickingShelfLifeCheck shelfLifeCheck;
	//
	@NonNull private final PackToHUsProducer packToHUsProducer;
	@NonNull private final PickedHUAttributesUpdater pickedHUAttributesUpdater;

	//
	// Params
	@NonNull private final PickingJobOptions pickingJobOptions;
	@NonNull private final PickingJobLineId _lineId;
	@NonNull private final PickingUnit pickingUnit;
	@NonNull private final PickingJobStepPickFromKey stepPickFromKey;
	@Nullable private final IHUQRCode pickFromHUQRCode;
	@NonNull private final Quantity qtyToPickCUs;
	@Nullable private final QtyTU qtyToPickTUs;
	@Nullable private final QtyRejectedWithReason qtyRejectedCUs;
	private final boolean isPickWholeTU;
	/** Cap for the quantity booked for a single whole TU; {@code null} if the picking profile does not cap it. */
	@Nullable private final Quantity maxQtyOfSingleTU;
	private final boolean checkIfAlreadyPacked;
	private final boolean createInventoryForMissingQty;
	private final boolean isCloseTarget;
	private final boolean isSetGrais;
	@Nullable private final GRAISet graiCodes;
	private final boolean isPickingSlotRequired;
	/** When {@code true} the picker has acknowledged the shelf-life warning; the guard is skipped. */
	private final boolean isShelfLifeConfirmed;
	/** When {@code true} the picking profile requires a shelf-life undercut warning before the pick can be confirmed. */
	private final boolean isWarnShelfLifeUndercut;
	@NonNull private final PickAttributes _manualPickAttributes;
	private final boolean serialNoPickingEnabled;
	@NonNull private final CUQtyEntryPolicy cuQtyEntryPolicy;
	@NonNull private final CULabelBooking cuLabelBooking;

	//
	// State
	@NonNull private PickingJob _pickingJob;
	@Nullable private PickingJobStepId _stepId;
	@Nullable PickAttributes _pickAttributes; // lazy
	@Nullable private HUInfo _pickFromHUIdAndQRCode; // lazy
	@NonNull private final HashMap<ShipmentScheduleId, ShipmentScheduleInfo> shipmentSchedulesCache = new HashMap<>();

	@Builder
	private PickingJobPickCommand(
			final @NonNull PickingJobProductService productService,
			final @NonNull PickingJobBPartnerService bpartnerService,
			final @NonNull PickingJobWarehouseService warehouseService,
			final @NonNull PickingJobShipmentScheduleService shipmentScheduleService,
			final @NonNull MobileUIPickingUserProfileService configService,
			final @NonNull PickingJobService pickingJobService,
			final @NonNull PickingJobRepository pickingJobRepository,
			final @NonNull PickingJobSlotService pickingSlotService,
			final @NonNull PickingJobHUService huService,
			final @NonNull PickingShelfLifeCheck shelfLifeCheck,
			final @NonNull PickingCULabelService cuLabelService,
			//
			final @NonNull PickingJob pickingJob,
			//
			final @NonNull PickingJobLineId pickingJobLineId,
			final @Nullable PickingJobStepId pickingJobStepId,
			final @Nullable PickingJobStepPickFromKey pickFromKey,
			final @Nullable ScannedCode pickFromQRCode,
			final @NonNull BigDecimal qtyToPickBD,
			final @Nullable BigDecimal qtyRejectedBD,
			final @Nullable QtyRejectedReasonCode qtyRejectedReasonCode,
			final @Nullable BigDecimal catchWeightBD,
			final boolean isPickWholeTU,
			final @Nullable Boolean checkIfAlreadyPacked,
			final boolean createInventoryForMissingQty,
			final boolean isSetBestBeforeDate,
			final @Nullable LocalDate bestBeforeDate,
			final boolean isSetLotNo,
			final @Nullable String lotNo,
			final boolean isSetGrais,
			final @Nullable GRAISet graiCodes,
			final boolean isSetSerialNos,
			final @Nullable SerialNoSet serialNos,
			final boolean isCloseTarget,
			final boolean isShelfLifeConfirmed,
			final @Nullable ScannedCode cuLabel)
	{
		Check.assumeGreaterOrEqualToZero(qtyToPickBD, "qtyToPickBD");

		this.productService = productService;
		this.bpartnerService = bpartnerService;
		this.warehouseService = warehouseService;
		this.shipmentScheduleService = shipmentScheduleService;
		this.pickingJobService = pickingJobService;
		this.pickingJobRepository = pickingJobRepository;
		this.pickingSlotService = pickingSlotService;
		this.huService = huService;
		this.shelfLifeCheck = shelfLifeCheck;
		this.packToHUsProducer = huService.newPackToHUsProducer(pickingJob.getId());
		this.pickedHUAttributesUpdater = PickedHUAttributesUpdater.builder()
				.uomConversionBL(Services.get(IUOMConversionBL.class))
				.build();

		this._pickingJob = pickingJob;
		this._lineId = pickingJobLineId;
		this._stepId = pickingJobStepId;
		this.stepPickFromKey = pickFromKey != null ? pickFromKey : PickingJobStepPickFromKey.MAIN;
		this.pickFromHUQRCode = pickFromQRCode != null ? huService.parsePickFromScannedCode(pickFromQRCode) : null;

		final PickingJobLine line = getLine();
		this.pickingJobOptions = configService.getPickingJobOptions(line.getCustomerId());
		final PickingJobStep step = pickingJobStepId != null ? pickingJob.getStepById(pickingJobStepId) : null;
		final I_C_UOM uom = line.getUOM();
		this.cuQtyEntryPolicy = pickingJobOptions.getCUQtyEntryPolicy();
		this.cuLabelBooking = CULabelBooking.builder()
				.mode(pickingJobOptions.getCUQtyEntryModeOrDefault())
				.cuLabelService(cuLabelService)
				.huService(huService)
				.lineSupplier(this::getLine)
				.cuLabel(cuLabel)
				.cuLabelFormatId(pickingJobOptions.getCULabelFormatId())
				.build();
		// label-required modes always book CUs into the open TU: never a whole TU
		this.isPickWholeTU = isPickWholeTU && cuQtyEntryPolicy.isPickWholeTUAllowed();
		this.checkIfAlreadyPacked = checkIfAlreadyPacked != null ? checkIfAlreadyPacked : true;
		this.createInventoryForMissingQty = createInventoryForMissingQty;

		this.pickingUnit = line.getPickingUnit();
		if (this.pickingUnit.isTU())
		{
			final TUPickingTarget tuPickingTarget = pickingJob.getTuPickingTargetEffective(this._lineId).orElse(null);
			// Block picking into a pre-existing physical TU; a new (GRAI-based) target is materialised lazily after the pick.
			if (tuPickingTarget != null && !tuPickingTarget.isNewTU())
			{
				throw new AdempiereException(TU_CANNOT_BE_PICKED_ERROR_MSG)
						.appendParametersToMessage()
						.setParameter("pickingJobId", pickingJob.getId())
						.setParameter("pickingJobLineId", this._lineId);
			}

			this.qtyToPickTUs = QtyTU.ofBigDecimal(qtyToPickBD);

			this.qtyToPickCUs = computeQtyToPickCUs(pickingJobOptions, line, qtyToPickTUs);
			this.maxQtyOfSingleTU = pickingJobOptions.isConsiderSalesOrderCapacity()
					? (line.getQtyRemainingToPick().isPositive() ? line.getQtyRemainingToPick() : this.qtyToPickCUs)
					: null;

			if (qtyRejectedReasonCode != null)
			{
				final HUPIItemProduct packingInfo = line.getPackingInfo();

				final Quantity qtyRejectedCUs = QtyTU.optionalOfBigDecimal(qtyRejectedBD)
						.map(packingInfo::computeQtyCUsOfQtyTUs)
						.orElseGet(() -> computeQtyRejectedCUs(line, step, this.stepPickFromKey, this.qtyToPickCUs));

				this.qtyRejectedCUs = QtyRejectedWithReason.of(qtyRejectedCUs, qtyRejectedReasonCode);
			}
			else
			{
				this.qtyRejectedCUs = null;
			}
		}
		else if (this.pickingUnit.isCU())
		{
			// Scan each CU: one CU per label, whatever quantity the client sent. One CU = one unit of the line UOM, so the line must be counted in pieces
			if (cuQtyEntryPolicy.isOneCUPerLabel() && !X12DE355.EACH.equals(X12DE355.ofCode(uom.getX12DE355())))
			{
				throw new AdempiereException(CU_EACH_ONLY_FOR_PIECES_ERROR_MSG);
			}
			this.qtyToPickCUs = Quantity.of(cuQtyEntryPolicy.getQtyToPickCUs(qtyToPickBD), uom);
			this.qtyToPickTUs = null;
			this.maxQtyOfSingleTU = null;

			if (qtyRejectedReasonCode != null)
			{
				final Quantity qtyRejectedCUs = qtyRejectedBD != null
						? Quantity.of(qtyRejectedBD, uom)
						: computeQtyRejectedCUs(line, step, this.stepPickFromKey, this.qtyToPickCUs);

				this.qtyRejectedCUs = QtyRejectedWithReason.of(qtyRejectedCUs, qtyRejectedReasonCode);
			}
			else
			{
				this.qtyRejectedCUs = null;
			}
		}
		else
		{
			throw new AdempiereException(PICKING_UNIT_NOT_SUPPORTED_ERROR_MSG)
					.appendParametersToMessage()
					.setParameter("PickingUnit", pickingUnit);
		}

		this._manualPickAttributes = PickAttributes.builder()
				.catchWeight(catchWeightBD != null && line.getCatchUomId() != null
						? Quantitys.of(catchWeightBD, line.getCatchUomId())
						: null)
				.isSetBestBeforeDate(isSetBestBeforeDate).bestBeforeDate(bestBeforeDate)
				.isSetLotNo(isSetLotNo).lotNo(lotNo)
				.isSetSerialNos(isSetSerialNos).serialNos(serialNos)
				.build();

		this.serialNoPickingEnabled = productService.isSerialNoPickingEnabled(line.getProductId());

		this.isCloseTarget = isCloseTarget;
		this.isSetGrais = isSetGrais;
		this.graiCodes = graiCodes;
		this.isPickingSlotRequired = pickingJobOptions.isPickingSlotRequired();
		this.isShelfLifeConfirmed = isShelfLifeConfirmed;
		this.isWarnShelfLifeUndercut = pickingJobOptions.isWarnShelfLifeUndercut();
	}

	private static Quantity computeQtyRejectedCUs(
			@NonNull final PickingJobLine line,
			@Nullable final PickingJobStep step,
			@Nullable final PickingJobStepPickFromKey pickFromKey,
			@NonNull final Quantity qtyPicked)
	{
		if (step != null)
		{
			if (pickFromKey == null || pickFromKey.isMain())
			{
				return step.getQtyToPick().subtract(qtyPicked);
			}
			else
			{
				// NOTE: because, in case of alternatives, we don't know which is the qty scheduled to pick, 
				// we cannot calculate the qtyRejected
				throw new AdempiereException(QTY_REJECTED_ALTERNATIVES_ERROR_MSG);
			}
		}
		else
		{
			return line.getQtyToPick().subtract(qtyPicked);
		}
	}

	@NonNull
	private static Quantity computeQtyToPickCUs(
			@NonNull final PickingJobOptions pickingJobOptions,
			@NonNull final PickingJobLine line,
			@NonNull final QtyTU qtyTU)
	{
		final Quantity qtyToPickCUsBasedOnPackingInfo = line.getPackingInfo().computeQtyCUsOfQtyTUs(qtyTU);

		if (!pickingJobOptions.isConsiderSalesOrderCapacity())
		{
			return qtyToPickCUsBasedOnPackingInfo;
		}

		final boolean qtyLeftToBePickedIsLessThanComputedBasedOnPacking = line.getQtyRemainingToPick().signum() > 0
				&& (line.getQtyRemainingToPick().compareTo(qtyToPickCUsBasedOnPackingInfo) <= 0);

		return qtyLeftToBePickedIsLessThanComputedBasedOnPacking
				? line.getQtyRemainingToPick()
				: qtyToPickCUsBasedOnPackingInfo;
	}

	/**
	 * Server-side ordered-qty ceiling, checked before anything is taken. Refuses the pick if it would take the line's picked qty above its ordered qty,
	 * unless over-pick is allowed or nothing is picked on the line yet.
	 * <p>
	 * If the content of whole TUs is booked, only a line on which nothing is open anymore is refused here; see {@link #assertNotAboveOrderedQtyAfterPicking(Quantity)}.
	 * <p>
	 * Catches a repeated save: the already-picked qty comes from the job's steps, which the first pick saved in its transaction, so no lock is needed.
	 * Two truly concurrent requests are not caught here; the mobile client prevents them.
	 */
	private void assertNotAboveOrderedQtyBeforePicking()
	{
		final PickingJobLine line = getLine();
		if (!isContentOfTUsBooked() || line.isFullyPickedExcludingRejectedQty())
		{
			assertNotAboveOrderedQty(line.getQtyPicked(), qtyToPickCUs);
		}
	}

	/** Same ceiling for loose pieces which are packed into new TUs: they get the planned qty, so there is no need to pick first. */
	private void assertNotAboveOrderedQtyBeforePackingLoosePieces()
	{
		if (pickingUnit.isTU() && huService.isVirtual(huService.getById(getHuIdToBePicked())))
		{
			assertNotAboveOrderedQty(getLine().getQtyPicked(), qtyToPickCUs);
		}
	}

	/**
	 * Same ceiling for whole TUs: checks the qty that was actually booked on the line.
	 * Must run in the transaction of the pick, because a refusal has to roll it back.
	 */
	private void assertNotAboveOrderedQtyAfterPicking(@NonNull final Quantity qtyPickedBefore)
	{
		if (isContentOfTUsBooked())
		{
			assertNotAboveOrderedQty(qtyPickedBefore, getLine().getQtyPicked().subtract(qtyPickedBefore));
		}
	}

	/** Whole TUs can hold more or less than planned, and which TUs are taken from an LU is decided while picking. */
	private boolean isContentOfTUsBooked()
	{
		return pickingUnit.isTU() || isPickWholeTU;
	}

	private void assertNotAboveOrderedQty(@NonNull final Quantity qtyAlreadyPicked, @NonNull final Quantity qtyToBook)
	{
		final boolean isOverPickAllowed = pickingJobOptions.isShowConfirmationPromptWhenOverPick() && !cuQtyEntryPolicy.isOverPickAlwaysRefused();
		if (isOverPickAllowed || qtyToBook.signum() <= 0 || qtyAlreadyPicked.signum() <= 0)
		{
			return;
		}

		final Quantity qtyOrdered = getLine().getQtyToPick();
		final Quantity qtyAllowedToPick = qtyOrdered.subtract(qtyAlreadyPicked).toZeroIfNegative();
		if (qtyToBook.compareTo(qtyAllowedToPick) <= 0)
		{
			return;
		}

		final AdempiereException exception = new AdempiereException(PICK_OVERDELIVERY_BLOCKED_ERROR_MSG)
				.setParameter("pickingJobId", _pickingJob.getId())
				.setParameter("pickingJobLineId", getLineId())
				.setParameter("qtyToPick", qtyToBook)
				.setParameter("qtyOrdered", qtyOrdered)
				.setParameter("qtyAlreadyPicked", qtyAlreadyPicked);

		if (cuQtyEntryPolicy.isRefusalParametersShownToPicker())
		{
			throw exception.appendParametersToMessage();
		}
		logger.warn("Over-pick refused (CU quantity entry mode {}): {}", pickingJobOptions.getCUQtyEntryModeOrDefault(), exception.getParameters());
		throw exception;
	}

	public PickingJob execute()
	{
		return trxManager.callInThreadInheritedTrx(this::executeInTrx);
	}

	private PickingJob executeInTrx()
	{
		_pickingJob.assertNotProcessed();

		productService.assertPickAllowed(getProductId());

		assertCULabelBookingAllowed();

		assertNotAboveOrderedQtyBeforePicking();
		final Quantity qtyPickedBefore = getLine().getQtyPicked();

		checkOrAllocatePickingSlot();

		validatePickFromHU();

		assertNotAboveOrderedQtyBeforePackingLoosePieces();

		checkShelfLifeIfNeeded();

		final List<PickingJobStepPickedToHU> pickedHUs;
		try (final IAutoCloseable ignored = huService.temporarySetNewHContextForProcessing())
		{

			pickedHUs = splitOutPickToHUs();
			stampGraisIfRequired();
		}

		changeStep(step -> updateStepFromPickedHUs(step, pickedHUs));
		assertNotAboveOrderedQtyAfterPicking(qtyPickedBefore);

		foldPickedLineIntoHeaderCarrier();

		if (isCloseTarget)
		{
			closeLUAndTUPickingTargets();
		}

		pickingJobRepository.save(_pickingJob);

		// Try loading it again to make sure we persisted a consistent/valid model
		return pickingJobService.getById(_pickingJob.getId());
	}

	private void assertCULabelBookingAllowed()
	{
		cuLabelBooking.assertBookingAllowed(getPickingJob(), () -> getTUPickingTarget().isPresent());
	}

	private PickingJob getPickingJob()
	{
		return _pickingJob;
	}

	private PickingJobStep getStep()
	{
		final PickingJobStepId stepId = getOrCreateStepId(); // IMPORTANT: don't inline this because getOrCreateStepId() changes the current "_pickingJob"
		return _pickingJob.getStepById(stepId);
	}

	private Optional<PickingJobStep> getStepIfExists()
	{
		return getStepIdIfExists().map(_pickingJob::getStepById);
	}

	@NonNull
	private PickingJobLineId getLineId()
	{
		return _lineId;
	}

	private PickingJobLine getLine()
	{
		return _pickingJob.getLineById(getLineId());
	}

	private ProductId getProductId() {return getLine().getProductId();}

	private void changeLine(@NonNull final UnaryOperator<PickingJobLine> lineMapper)
	{
		_pickingJob = _pickingJob.withChangedLine(getLineId(), lineMapper);
	}

	private void addStep(@NonNull final PickingJob.AddStepRequest request)
	{
		_pickingJob = _pickingJob.withNewStep(request);
	}

	private void changeStep(@NonNull final UnaryOperator<PickingJobStep> stepMapper)
	{
		_pickingJob = _pickingJob.withChangedStep(getOrCreateStepId(), stepMapper);
	}

	private void checkOrAllocatePickingSlot()
	{
		if (!isPickingSlotRequired)
		{
			return;
		}

		if (isLineLevelPickTarget())
		{
			changeLine(line -> {
				if (!line.isPickingSlotSet())
				{
					return line.withPickingSlot(getPickingJob().getPickingSlotNotNull());
				}
				else
				{
					return line;
				}
			});
		}
		else
		{
			getPickingJob().assertPickingSlotScanned();
		}
	}

	private boolean isLineLevelPickTarget()
	{
		return getPickingJob().isLineLevelPickTarget();
	}

	private Optional<LUPickingTarget> getLUPickingTarget()
	{
		return _pickingJob.getLuPickingTargetEffective(getLineId());
	}

	private Optional<TUPickingTarget> getTUPickingTarget()
	{
		return _pickingJob.getTuPickingTargetEffective(getLineId());
	}

	private void setPickingLUTarget(@NonNull final LUPickingTarget luPickingTarget)
	{
		if (isLineLevelPickTarget())
		{
			_pickingJob = _pickingJob.withLuPickingTarget(getLineId(), luPickingTarget);
		}
		else
		{
			_pickingJob = _pickingJob.withLuPickingTarget(null, luPickingTarget);
		}
	}

	private void setPickingLUTarget(@NonNull final LU lu)
	{
		final HuId luId = lu.getId();
		final HUQRCode qrCode = getQRCode(lu);
		setPickingLUTarget(LUPickingTarget.ofExistingHU(luId, qrCode));
	}

	private void setPickingTUTarget(@NonNull final TUPickingTarget tuPickingTarget)
	{
		if (isLineLevelPickTarget())
		{
			_pickingJob = _pickingJob.withTuPickingTarget(getLineId(), tuPickingTarget);
		}
		else
		{
			_pickingJob = _pickingJob.withTuPickingTarget(null, tuPickingTarget);
		}
	}

	private void setPickingTUTarget(@NonNull final TU tu)
	{
		final HuId tuId = tu.getId();
		final HUQRCode qrCode = getQRCode(tu);
		setPickingTUTarget(TUPickingTarget.ofExistingHU(tuId, qrCode));
	}

	private void updatePickingTarget(@NonNull final LUTUResult result)
	{
		{
			final LUPickingTarget luPickingTarget = getLUPickingTarget().orElse(null);
			if (luPickingTarget != null && luPickingTarget.isNewLU())
			{
				if (result.isSingleLU())
				{
					setPickingLUTarget(result.getSingleLU());
				}
			}
		}

		{
			final TUPickingTarget tuPickingTarget = getTUPickingTarget().orElse(null);
			if (tuPickingTarget != null && tuPickingTarget.isNewTU())
			{
				if (result.isSingleTopLevelTUOnly())
				{
					final TU tu = result.getSingleTopLevelTU();
					stampGraiIfPresent(tuPickingTarget, tu.getId());
					setPickingTUTarget(tu);
				}
				else if (result.isSingleLU())
				{
					final LU lu = result.getSingleLU();
					if (lu.getTus().isSingleTU())
					{
						final TU tu = lu.getTus().getSingleTU();
						stampGraiIfPresent(tuPickingTarget, tu.getId());
						setPickingTUTarget(tu);
					}
				}
			}
		}
	}

	/**
	 * Stamps the GRAI carried by a new-TU picking target onto the physical TU that the framework just materialized,
	 * so the operator-scanned GRAI ends up on the real HU. No-op when the source target carries no GRAI.
	 */
	private void stampGraiIfPresent(@NonNull final TUPickingTarget sourceTarget, @NonNull final HuId newTuId)
	{
		final GRAI grai = sourceTarget.getGrai();
		if (grai != null)
		{
			// Must be called inside the pick transaction so the attribute write commits together with the pick.
			huService.setGrais(newTuId, GRAISet.of(grai));
		}
	}

	/**
	 * Stamps the event's {@code graiCodes} onto the picked LU's TU slots, unioned with the GRAIs already on the LU.
	 * Must be called inside the ambient pick HU context so the attribute writes commit with the pick transaction.
	 * No-op when {@code isSetGrais} is false or {@code graiCodes} is empty.
	 */
	private void stampGraisIfRequired()
	{
		if (!isSetGrais || graiCodes == null || graiCodes.isEmpty())
		{
			return;
		}

		// Resolve the picked LU via the current line's effective target (after splitOutPickToHUs → updatePickingTarget):
		// PRODUCT-agg → the line's just-materialised LU; SALES_ORDER/DELIVERY_LOCATION-agg → the header LU. Resolving
		// per current line (not findFirst over all lines) avoids stamping the wrong LU in a multi-line PRODUCT-agg job
		// where a prior line's LU is already materialised. Shares the first-existing-across-line-then-header resolution
		// with the read side (PickingJobService.getExistingLuGrais) via getExistingLuPickingTargetEffective — keeping
		// the write (stamp) and read (mirror-for-UI) paths from drifting.
		final HuId pickedLuId = _pickingJob.getExistingLuPickingTargetEffective(_lineId)
				.map(LUPickingTarget::getLuIdNotNull)
				.orElse(null);

		if (pickedLuId == null)
		{
			// No materialised LU for this line (e.g. CU-only pick without an LU target) — nothing to stamp.
			return;
		}

		// Union with the GRAIs already on the LU: setGrais treats its argument as the LU's COMPLETE desired set
		// (HUGraiSnapshot.computeDelta), so on a shared SALES_ORDER-agg LU a later product's pick would otherwise
		// WIPE an earlier product's GRAIs. Existing-first preserves each VHU's slot order; for a single-product LU
		// the existing set is empty, so the union is a no-op.
		final GRAISet existingGrais = huService.getGrais(pickedLuId);
		final GRAISet desiredGrais = existingGrais.union(graiCodes);
		huService.setGrais(pickedLuId, desiredGrais);
	}

	/**
	 * Folds the just-picked line into the header's carrier state (the header tracks the CURRENT top-level parcel).
	 * A manual pick makes the header read-only and carries its carrier onto the header (divergent manuals collapse to
	 * no single carrier); a non-manual pick leaves the header untouched (its carrier comes only from advise). Skipped
	 * for a line-level ({@code PRODUCT}) job: there the LINE is the parcel and stays at its create-time carrier, so
	 * the header is not the current parcel and must not be folded into.
	 */
	private void foldPickedLineIntoHeaderCarrier()
	{
		if (isLineLevelPickTarget())
		{
			return;
		}
		final PickingJobLine pickedLine = getLine();
		_pickingJob = _pickingJob.withHeaderCarrierFromPickedLine(pickedLine);
	}

	private void closeLUAndTUPickingTargets()
	{
		if (isLineLevelPickTarget())
		{
			this._pickingJob = pickingJobService.closeLUAndTUPickingTargets(this._pickingJob, getLineId());
		}
		else
		{
			this._pickingJob = pickingJobService.closeLUAndTUPickingTargets(this._pickingJob, null);
		}
	}

	private PickingJobStepId getOrCreateStepId()
	{
		if (this._stepId == null)
		{
			this._stepId = createStep();
		}
		return this._stepId;
	}

	private Optional<PickingJobStepId> getStepIdIfExists()
	{
		return Optional.ofNullable(this._stepId);
	}

	private ImmutableSet<HuId> getAllowedReservedVhuIds()
	{
		return getReservationDocRef()
				.map(huService::getVHUIdsByDocumentRef)
				.orElseGet(ImmutableSet::of);
	}

	private Optional<HUReservationDocRef> getReservationDocRef()
	{
		return Optionals.firstPresentOfSuppliers(
				() -> getStepIdIfExists().map(HUReservationDocRef::ofPickingJobStepId),
				() -> getShipmentScheduleInfo().getSalesOrderLineId().map(HUReservationDocRef::ofSalesOrderLineId)
		);
	}

	private PickingJobStepId createStep()
	{
		final PickingJobStepId newStepId = pickingJobRepository.newPickingJobStepId();

		final PickingJobLine line = getLine();
		final HUInfo pickFromHU = getPickFromHUIdAndQRCode();
		final LocatorId pickFromLocatorId = huService.getLocatorId(pickFromHU.getId());

		final PackToSpec packToSpec;
		if (pickingUnit.isTU())
		{
			packToSpec = PackToSpec.ofTUPackingInstructionsId(line.getPackingInfo().getId());
		}
		else
		{
			pickingUnit.assertIsCU();
			packToSpec = PackToSpec.VIRTUAL; // will aggregate them later
		}

		addStep(
				PickingJob.AddStepRequest.builder()
						.isGeneratedOnFly(true)
						.newStepId(newStepId)
						.lineId(line.getId())
						.qtyToPick(qtyToPickCUs)
						.pickFromLocator(LocatorInfo.builder()
								.id(pickFromLocatorId)
								.caption(warehouseService.getLocatorNameById(pickFromLocatorId))
								.build())
						.pickFromHU(pickFromHU)
						.packToSpec(packToSpec)
						.build()
		);

		return newStepId;
	}

	@Nullable
	private Quantity getCatchWeight()
	{
		return getPickAttributes().getCatchWeight();
	}

	@NonNull
	private PickAttributes getPickAttributes()
	{
		if (this._pickAttributes == null)
		{
			this._pickAttributes = computePickAttributes();
		}
		return this._pickAttributes;
	}

	@NonNull
	private PickAttributes computePickAttributes()
	{
		PickAttributes pickAttributes = cuLabelBooking.getPickAttributes(this._manualPickAttributes);
		boolean isCatchWeightRequired = false;
		if (pickFromHUQRCode != null)
		{
			isCatchWeightRequired = pickFromHUQRCode.isWeightRequired();
			pickAttributes = pickAttributes.fallbackTo(PickAttributes.ofHUQRCode(pickFromHUQRCode, getLine().getCatchUomId()));
		}

		if (isCatchWeightRequired && pickAttributes.getCatchWeight() == null)
		{
			throw new AdempiereException(ERR_LMQ_ManualCatchWeightMustBePresent)
					.appendParametersToMessage()
					.setParameter("QRCode", pickFromHUQRCode)
					.setParameter("PickAttributes", pickAttributes);
		}

		return pickAttributes;
	}

	@NonNull
	private HUInfo getPickFromHUIdAndQRCode()
	{
		if (this._pickFromHUIdAndQRCode == null)
		{
			this._pickFromHUIdAndQRCode = computePickFromHUIdAndQRCode();
		}
		return this._pickFromHUIdAndQRCode;
	}

	@NonNull
	private HUInfo computePickFromHUIdAndQRCode()
	{
		if (pickFromHUQRCode instanceof PickOnTheFlyQRCode)
		{
			return createPickFromHUOnTheFly();
		}
		else
		{
			final ProductId productId = getProductId();
			final ShipmentScheduleInfo shipmentScheduleInfo = getShipmentScheduleInfo();
			final BPartnerId customerId = shipmentScheduleInfo.getBpartnerId();
			final WarehouseId warehouseId = shipmentScheduleInfo.getWarehouseId();
			return huService.resolvePickFromHUQRCode(pickFromHUQRCode, productId, customerId, warehouseId)
					.orElseThrow();
		}
	}

	private HUInfo createPickFromHUOnTheFly()
	{
		final PickingJob pickingJob = getPickingJob();
		if (!pickingJob.isAnonymousPickHUsOnTheFly())
		{
			throw new AdempiereException("Anonymous picking HUs on the fly is not allowed");
		}

		final ShipmentScheduleInfo shipmentScheduleInfo = getShipmentScheduleInfo();

		final HuId newCUId = huService.createInventoryForMissingQty(CreateVirtualInventoryWithQtyReq.builder()
				.clientAndOrgId(shipmentScheduleInfo.getClientAndOrgId())
				.warehouseId(shipmentScheduleInfo.getWarehouseId())
				.productId(shipmentScheduleInfo.getProductId())
				.qty(qtyToPickCUs)
				.movementDate(SystemTime.asZonedDateTime())
				.attributeSetInstanceId(AttributeSetInstanceId.NONE)
				.pickingJobId(pickingJob.getId())
				.build());

		final HUQRCode huQRCode = huService.getQRCodeByHuId(newCUId);
		return HUInfo.ofHuIdAndQRCode(newCUId, huQRCode);
	}

	private ShipmentScheduleAndJobScheduleId getScheduleId()
	{
		return getStepIfExists()
				.map(PickingJobStep::getScheduleId)
				.orElseGet(() -> getLine().getScheduleId());
	}

	private List<PickingJobStepPickedToHU> splitOutPickToHUs()
	{
		if (qtyToPickCUs.isZero() && !isPickWholeTU)
		{
			throw new AdempiereException("qtyToPickCUs shall not be zero if isPickWholeTU is false");
		}

		final PickingJobStep step = getStep();

		final ProductId productId = step.getProductId();
		final PickingJobStepPickFrom pickFrom = step.getPickFrom(stepPickFromKey).assertNotPicked();
		final HUInfo pickFromHU = pickFrom.getPickFromHU();
		final LocatorId pickFromLocatorId = pickFrom.getPickFromLocatorId();

		final PackToHUsProducer.PackToInfo packToInfo = packToHUsProducer.extractPackToInfo(
				productId,
				step.getPackToSpec(),
				getLUPickingTarget().orElse(null),
				getTUPickingTarget().orElse(null),
				getLine().getDeliveryBPLocationId(),
				pickFromLocatorId);

		trxManager.assertThreadInheritedTrxExists();

		final LUTUResult packedHUs;
		final boolean isWholeTUsTaken; // false if loose CUs were packed into new TUs
		if (pickingUnit.isTU())
		{
			final QtyTU qtyToPickTUs = Check.assumeNotNull(this.qtyToPickTUs, "qtyToPickTUs is set");
			Check.assume(qtyToPickTUs.isPositive(), "qtyToPickTUs is positive");

			final I_M_HU pickFromHURecord = huService.getById(pickFromHU.getId());
			if (huService.isVirtual(pickFromHURecord))
			{
				// Whole-TU pick (picked unit is the TU): pack CUs into full TUs and record the TUs, not leaf CUs.
				packedHUs = pickCUsAndPackTo(productId, pickFromHU.getId(), packToInfo, /*recordLeafCUsAsTUParts*/false);
				isWholeTUsTaken = false;
			}
			else
			{
				packedHUs = pickWholeTUs(productId, pickFromHURecord, qtyToPickTUs);
				isWholeTUsTaken = true;
			}
		}
		else
		{
			pickingUnit.assertIsCU();

			if (isPickWholeTU)
			{
				final I_M_HU pickFromHURecord = huService.getById(pickFromHU.getId());
				packedHUs = pickWholeTUs(productId, pickFromHURecord, QtyTU.ONE);
				isWholeTUsTaken = true;
			}
			else
			{
				// CU pick into a TU pick target (picked unit is the CU): record the leaf CU as a CU part so a
				// later unpick-to-floor can extract & re-activate it.
				packedHUs = pickCUsAndPackTo(productId, pickFromHU.getId(), packToInfo, /*recordLeafCUsAsTUParts*/true);
				isWholeTUsTaken = false;
			}
		}

		updatePickingTarget(packedHUs);
		addToPickingSlotQueue(packedHUs);

		// Authoritative serial-no count check: one distinct serial per picked unit (N serials for N CUs).
		// Only when the product opts into serial-no picking and the operator actually entered serials
		// (a whole-TU pick enters none); the picked CU qty is the unit count.
		if (serialNoPickingEnabled && getPickAttributes().isSetSerialNos())
		{
			final SerialNoSet serialNos = getPickAttributes().getSerialNos();
			if (serialNos.size() != qtyToPickCUs.toBigDecimal().intValueExact())
			{
				throw new AdempiereException(PickAttributes.ERR_SerialNoRequired);
			}
		}

		pickedHUAttributesUpdater.updateHUs(packedHUs, getPickAttributes(), productId, serialNoPickingEnabled);
		cuLabelBooking.stampPackId(packedHUs);

		//
		// Add shipment schedule QtyPicked records
		if (packedHUs.isEmpty())
		{
			throw new AdempiereException(CANNOT_PACK_ERROR_MSG, pickFromHU, packToInfo, qtyToPickCUs);
		}
		else if (packedHUs.isSingleFullTU())
		{
			final TU tu = packedHUs.getSingleTU();
			final Quantity qtyPicked = computeQtyPickedOfSingleTU(tu, productId, isWholeTUsTaken);
			addShipmentScheduleQtyPicked(tu, qtyPicked);

			return ImmutableList.of(toSinglePickingJobStepPickedToHU(tu, qtyPicked, getCatchWeight(), pickFrom));
		}
		else
		{
			final IHUStorageFactory huStorageFactory = HUContextHolder.getCurrent().getHUStorageFactory();
			final I_C_UOM uom = qtyToPickCUs.getUOM();
			final ImmutableList.Builder<PickingJobStepPickedToHU> result = ImmutableList.builder();
			for (final TU tu : packedHUs.getAllTUs())
			{
				if (tu.isFullTU())
				{
					final Quantity qtyPicked = huStorageFactory.getStorage(tu.toHU()).getQuantity(productId, uom);
					addShipmentScheduleQtyPicked(tu, qtyPicked);

					result.addAll(toPickingJobStepPickedToHU(tu, qtyPicked, pickFrom));
				}
				else
				{
					// Decouple the two recordings for a CU-into-TU pick (the TU now carries leaf CU parts):
					// - Shipment schedule (M_ShipmentSchedule_QtyPicked): for a CU-into-BARE-TU pick (no LU)
					//   record the destination TU (VHU_ID stays NULL; expanded into per-VHU COO candidates at
					//   shipment time), NOT the leaf CU (which would materialise a spurious VHU and change
					//   downstream shipment/reversal/DESADV handling). An LU pick keeps recording the leaf CU.
					// - Picking-job step: ALWAYS record the leaf CU(s), so a later unpick-to-floor can extract
					//   and re-activate them.
					final boolean recordTUOnShipmentSchedule = packedHUs.getLURecords().isEmpty();

					final ImmutableList<TUPart> cus = tu.getCUsNotEmpty();
					final List<Quantity> catchWeights = getCatchWeight() != null ? getCatchWeight().spreadEqually(cus.size()) : null;

					StockQtyAndUOMQty qtysPickedThisTU = null;
					for (int i = 0; i < cus.size(); i++)
					{
						final TUPart cu = cus.get(i);
						final Quantity catchWeightPerCU = catchWeights != null ? catchWeights.get(i) : null;
						final Quantity qtyPicked = huStorageFactory.getStorage(cu.toHU()).getQuantity(productId, uom);
						if (recordTUOnShipmentSchedule)
						{
							final StockQtyAndUOMQty qtysPickedThisCU = CatchWeightHelper.extractQtys(HUContextHolder.getCurrent(), productId, qtyPicked, cu.toHU());
							qtysPickedThisTU = qtysPickedThisTU == null ? qtysPickedThisCU : StockQtyAndUOMQtys.add(qtysPickedThisTU, qtysPickedThisCU);
						}
						if (!recordTUOnShipmentSchedule)
						{
							addShipmentScheduleQtyPicked(cu, qtyPicked);
						}

						result.addAll(toPickingJobStepPickedToHU(cu, qtyPicked, catchWeightPerCU, pickFrom));
					}

					if (recordTUOnShipmentSchedule && qtysPickedThisTU != null)
					{
						// Record THIS pick's qty (sum of its CU parts), NOT the container TU's cumulative
						// product storage: picking the same product more than once into one bare TU would
						// otherwise record the running total, which the shipment-schedule expansion over-counts
						// into a spurious extra per-COO line (nShiftShipment COO "mixed TUs" scenarios).
						// Likewise the catch weight is this pick's CU parts' WeightNet, not the TU's running total.
						addShipmentScheduleQtyPicked(tu.toHU(), qtysPickedThisTU);
					}
				}
			}

			return result.build();
		}
	}

	private Quantity computeQtyPickedOfSingleTU(@NonNull final TU tu, @NonNull final ProductId productId, final boolean isWholeTUsTaken)
	{
		if (isPickWholeTU)
		{
			return getStorageQty(tu, productId);
		}
		if (!isWholeTUsTaken)
		{
			return qtyToPickCUs;
		}

		final Quantity qtyInTU = getStorageQtyNotZero(tu, productId, qtyToPickCUs.getUOM());
		return maxQtyOfSingleTU != null ? qtyInTU.min(maxQtyOfSingleTU) : qtyInTU;
	}

	private void addShipmentScheduleQtyPicked(@NonNull final TU tu, @NonNull final Quantity qtyPicked)
	{
		// Record the destination TU; createCandidatesForQtyPicked expands it into per-VHU COO candidates at shipment generation time.
		addShipmentScheduleQtyPicked(tu.toHU(), qtyPicked);
	}

	private void addShipmentScheduleQtyPicked(@NonNull final TUPart cu, @NonNull final Quantity qtyPicked)
	{
		addShipmentScheduleQtyPicked(cu.toHU(), qtyPicked);
	}

	private void addShipmentScheduleQtyPicked(@NonNull final I_M_HU hu, @NonNull final Quantity qtyPicked)
	{
		addShipmentScheduleQtyPicked(hu, CatchWeightHelper.extractQtys(HUContextHolder.getCurrent(), getProductId(), qtyPicked, hu));
	}

	private void addShipmentScheduleQtyPicked(@NonNull final I_M_HU hu, @NonNull final StockQtyAndUOMQty qtyPicked)
	{
		final IMutableHUContext huContext = HUContextHolder.getCurrent();
		final ShipmentScheduleInfo shipmentScheduleInfo = getShipmentScheduleInfo();

		shipmentScheduleService.addQtyPickedAndUpdateHU(AddQtyPickedRequest.builder()
				.scheduleId(getScheduleId())
				.cachedShipmentSchedule(shipmentScheduleInfo.getRecord())
				.qtyPicked(qtyPicked)
				.hu(hu)
				.huContext(huContext)
				.anonymousHuPickedOnTheFly(false)
				.build());
	}

	private PickingJobStep updateStepFromPickedHUs(
			@NonNull final PickingJobStep step,
			@NonNull final List<PickingJobStepPickedToHU> pickedHUs)
	{
		return step.reduceWithPickedEvent(
				stepPickFromKey,
				PickingJobStepPickedTo.builder()
						.qtyRejected(qtyRejectedCUs)
						.actualPickedHUs(ImmutableList.copyOf(pickedHUs))
						.build()
		);
	}

	private PickingJobStepPickedToHU toSinglePickingJobStepPickedToHU(
			@NonNull final TU tu,
			@NonNull final Quantity qtyPicked,
			@Nullable final Quantity catchWeight,
			@NonNull final PickingJobStepPickFrom pickFrom)
	{
		return PickingJobStepPickedToHU.builder()
				.pickFromHUId(pickFrom.getPickFromHUId())
				.actualPickedHU(getSingleTUInfo(tu))
				.qtyPicked(qtyPicked)
				.catchWeight(catchWeight)
				.createdAt(SystemTime.asInstant())
				.build();
	}

	private List<PickingJobStepPickedToHU> toPickingJobStepPickedToHU(
			@NonNull final TU tu,
			@NonNull final Quantity qtyPicked,
			@NonNull final PickingJobStepPickFrom pickFrom)
	{

		final List<HUQRCode> huQRCodes = huService.getOrCreateQRCodesByHuId(tu.getId());
		// Consumes only the first qtyTU codes; assertEnoughQRCodes tolerates a surplus (rationale in its Javadoc).
		assertEnoughQRCodes(huQRCodes, tu.getQtyTU().toInt());

		final List<Quantity> qtyPickedPerTU = qtyPicked.spreadEqually(tu.getQtyTU().toInt());

		final PickingJobStepPickedToHU.PickingJobStepPickedToHUBuilder pickedHUTemplate = PickingJobStepPickedToHU.builder()
				.pickFromHUId(pickFrom.getPickFromHUId())
				.catchWeight(null);

		final ImmutableList.Builder<PickingJobStepPickedToHU> result = ImmutableList.builder();
		for (int i = 0; i < tu.getQtyTU().toInt(); i++)
		{
			result.add(pickedHUTemplate
					.actualPickedHU(HUInfo.builder().id(tu.getId()).qrCode(huQRCodes.get(i)).build())
					.qtyPicked(qtyPickedPerTU.get(i))
					.createdAt(SystemTime.asInstant())
					.build());
		}

		return result.build();
	}

	private List<PickingJobStepPickedToHU> toPickingJobStepPickedToHU(
			@NonNull final TUPart cu,
			@NonNull final Quantity qtyPicked,
			@Nullable final Quantity catchWeight,
			@NonNull final PickingJobStepPickFrom pickFrom)
	{

		// Record the CU's OWN QR code (not the container TU's): the recorded HU here IS the leaf CU, so a
		// later unpick extracts THIS CU to top-level (extractToTopLevel asserts the QR is on the extracted
		// HU) and, on a move-to-target, re-derives the QR from the extracted CU. Recording the container
		// TU's QR left the CU un-QR'd → the unpick's extract asserted the wrong HU and the CU was stranded
		// Picked inside the TU.
		final List<HUQRCode> huQRCodes = huService.getOrCreateQRCodesByHuId(cu.getId());
		// Same surplus tolerance as the aggregate-TU path: this path uses only the first code (get(0) below),
		// tolerates a surplus (rationale in its Javadoc).
			assertEnoughQRCodes(huQRCodes, 1);
		final HUQRCode huQRCode = huQRCodes.get(0);

		return ImmutableList.of(
				PickingJobStepPickedToHU.builder()
						.pickFromHUId(pickFrom.getPickFromHUId())
						.actualPickedHU(HUInfo.ofHuIdAndQRCode(cu.getId(), huQRCode))
						.qtyPicked(qtyPicked)
						.catchWeight(catchWeight)
						.createdAt(SystemTime.asInstant())
						.build()
		);
	}

	/**
	 * The QR-code count guard for picking, shared by both {@code toPickingJobStepPickedToHU} overloads.
	 * <p>
	 * An aggregate HU can hold MORE active QR codes than its current TU count (codes are generated one-per-TU and
	 * are never trimmed when TUs are split/picked out), so the pick must TOLERATE a surplus and only ever consume
	 * the first {@code requiredCount} codes. It errors only on a DEFICIT — strictly fewer codes than needed
	 * ({@code < requiredCount}) — never on a surplus. An equality check ({@code != requiredCount}) would instead
	 * throw on a surplus with "Erwartet {0} QR-Codes, aber nur {1} erhalten".
	 * <p>
	 * Package-visible so {@code PickingJobPickCommand_QRCodeSurplusToleranceTest} exercises the real production
	 * predicate (reverting the operator here fails that test).
	 */
	@VisibleForTesting
	static void assertEnoughQRCodes(@NonNull final List<HUQRCode> huQRCodes, final int requiredCount)
	{
		if (huQRCodes.size() < requiredCount)
		{
			throw new AdempiereException(INVALID_NUMBER_QR_CODES_ERROR_MSG, requiredCount, huQRCodes.size());
		}
	}

	private LUTUResult pickWholeTUs(
			@NonNull final ProductId productId,
			@NonNull final I_M_HU pickFromHU,
			@NonNull final QtyTU qtyToPickTUs)
	{
		final HUTransformService huTransformService = HUTransformService.builder()
				.allowedReservedVhuIds(getAllowedReservedVhuIds())
				.build();

		final LUPickingTarget pickingTarget = getLUPickingTarget().orElse(null);
		final LUTUResult result;

		if (huService.isLoadingUnit(pickFromHU))
		{
			final HUTransformService.TargetLU targetLU = LUPickingTarget.apply(pickingTarget, new LUPickingTarget.CaseMapper<HUTransformService.TargetLU>()
			{
				@Override
				public HUTransformService.TargetLU noLU()
				{
					return HUTransformService.TargetLU.NONE;
				}

				@Override
				public HUTransformService.TargetLU newLU(final HuPackingInstructionsId luPackingInstructionsId)
				{
					return HUTransformService.TargetLU.ofNewLU(huService.getPI(luPackingInstructionsId));
				}

				@Override
				public HUTransformService.TargetLU existingLU(final HuId luId, final HUQRCode luQRCode)
				{
					return HUTransformService.TargetLU.ofExistingLU(huService.getById(luId));
				}
			});

			result = huTransformService.luExtractTUs(LUExtractTUsRequest.builder()
					.sourceLU(pickFromHU)
					.qtyTU(qtyToPickTUs)
					.targetLU(targetLU)
					.expectedProductId(productId) // the pick-from LU only has to contain the picked product; never move TUs of other products
					.newLUProductId(productId) // picked product: lets a new LU use its product-specific LU->TU packing item
					.isPartFilledTUsLast(true)
					.build());
			InterfaceWrapperHelper.setThreadInheritedTrxName(result.getAllTURecords()); // workaround because the returned HUs have trxName=null
		}
		else if (qtyToPickTUs.isOne() && pickingTarget == null && huService.isTransportUnit(pickFromHU))
		{
			final I_M_HU packedTU = huTransformService.splitOutTURecord(pickFromHU);
			result = LUTUResult.ofSingleTopLevelTU(packedTU);
		}
		else
		{
			if (pickingTarget == null)
			{
				final TUsList topLevelTUs = huTransformService.husToNewTUs(
						HUTransformService.HUsToNewTUsRequest.builder()
								.sourceHU(pickFromHU)
								.qtyTU(qtyToPickTUs)
								.expectedProductId(productId)
								.build());
				result = LUTUResult.ofTopLevelTUs(topLevelTUs);
			}
			else if (pickingTarget.isExistingLU())
			{
				final I_M_HU lu = huService.getById(pickingTarget.getLuIdNotNull());
				result = huTransformService.tuToExistingLU(pickFromHU, qtyToPickTUs, lu);
			}
			else if (pickingTarget.isNewLU())
			{
				result = huTransformService.tuToNewLU(pickFromHU, qtyToPickTUs, pickingTarget.getLuPIIdNotNull(), productId);
			}
			else
			{
				throw new AdempiereException(UNKNOWN_TARGET_LU_ERROR_MSG)
						.appendParametersToMessage()
						.setParameter("pickingTarget", pickingTarget);
			}
		}

		if (result.getQtyTUs().compareTo(qtyToPickTUs) != 0)
		{
			throw new AdempiereException(ERR_NotEnoughTUsFound)
					.setParameter("qtyToPickTUs", qtyToPickTUs)
					.setParameter("actuallyPickedTUsCount", result.getQtyTUs())
					.setParameter("result", result);
		}

		huService.setHUStatusPicked(result.getAllLUAndTURecords());

		return result;
	}

	private LUTUResult pickCUsAndPackTo(
			@NonNull final ProductId productId,
			@NonNull final HuId pickFromVHUId,
			@NonNull final PackToHUsProducer.PackToInfo packToInfo,
			final boolean recordLeafCUsAsTUParts)
	{
		return packToHUsProducer.packToHU(
				PackToHUsProducer.PackToHURequest.builder()
						.huContext(HUContextHolder.getCurrent())
						.pickFromHUId(pickFromVHUId)
						.packToInfo(packToInfo)
						.productId(productId)
						.qtyPicked(qtyToPickCUs)
						.catchWeight(getCatchWeight())
						.documentRef(getLineId().toTableRecordReference())
						.checkIfAlreadyPacked(checkIfAlreadyPacked)
						.createInventoryForMissingQty(createInventoryForMissingQty)
						.allowedReservedVhuIds(getAllowedReservedVhuIds())
						.recordLeafCUsAsTUParts(recordLeafCUsAsTUParts)
						.isBookAsSingleCUInTU(cuQtyEntryPolicy.isBookAsSingleCUInTU())
						.build()
		);
	}

	/**
	 * Throws {@link ShelfLifeTooShortException} if:
	 * <ol>
	 *   <li>the picker has NOT yet confirmed the shelf-life warning ({@code isShelfLifeConfirmed == false}), AND</li>
	 *   <li>the picking profile has the "warn on shelf-life undercut" flag set ({@link PickingJobOptions#isWarnShelfLifeUndercut()}), AND</li>
	 *   <li>the shelf-life check determines the picked HU's best-before date is too short for the delivery date.</li>
	 * </ol>
	 * The exception rolls back the transaction; no stock or schedule records are changed.
	 */
	private void checkShelfLifeIfNeeded()
	{
		if (isShelfLifeConfirmed)
		{
			return;
		}

		if (!isWarnShelfLifeUndercut)
		{
			return;
		}

		final ShipmentScheduleInfo ssi = getShipmentScheduleInfo();

		final I_M_HU pickFromHU = huService.getById(getPickFromHUIdAndQRCode().getId());
		final LocalDate bestBefore = huService.getAttributeValueIfExists(pickFromHU, AttributeConstants.ATTR_BestBeforeDate)
				.map(attrValue -> TimeUtil.asLocalDate(attrValue.getValueAsDate()))
				.orElse(null);

		final LocalDate deliveryDate = TimeUtil.asLocalDate(ssi.getRecord().getDeliveryDate_Effective());
		if (deliveryDate == null)
		{
			return;
		}

		if (shelfLifeCheck.isRemainingShelfLifeTooShort(ssi.getProductId(), ssi.getBpartnerId(), ssi.getClientAndOrgId().getOrgId(), bestBefore, deliveryDate))
		{
			throw new ShelfLifeTooShortException();
		}
	}

	private void validatePickFromHU()
	{
		final HuId huIdToBePicked = getHuIdToBePicked();

		// Accept destroyed HUs because in case of createInventoryForMissingQty we will create a new HU out of the blue
		if (huService.isDestroyed(huIdToBePicked))
		{
			return;
		}

		final ShipmentScheduleInfo shipmentScheduleInfo = getShipmentScheduleInfo();
		final WarehouseId warehouseId = shipmentScheduleInfo.getWarehouseId();
		final ImmutableSet<LocatorId> pickFromLocatorIds = warehouseService.getLocatorIdsOfTheSamePickingGroup(warehouseId);
		final LocatorId pickFromLocatorId = huService.getLocatorId(huIdToBePicked);
		if (!pickFromLocatorIds.contains(pickFromLocatorId))
		{
			throw new HUException(HU_NOT_IN_VALID_PICKING_LOCATOR_ERROR_MSG)
					.setParameter("HU_ID", huIdToBePicked)
					.setParameter("Locator", pickFromLocatorId)
					.setParameter("PickingGroupLocators", pickFromLocatorIds)
					.markAsUserValidationError();
		}
		final BPartnerId customerId = shipmentScheduleInfo.getBpartnerId();
		final PickFromHUsGetRequest request = PickFromHUsGetRequest.builder()
				.pickFromLocatorIds(pickFromLocatorIds)
				.partnerId(customerId)
				.productId(shipmentScheduleInfo.getProductId())
				.asiId(shipmentScheduleInfo.getAsiId())
				.bestBeforePolicy(shipmentScheduleInfo.getBestBeforePolicy().orElseGet(() -> bpartnerService.getBestBeforePolicy(customerId)))
				.reservationRef(Optionals.firstPresentOfSuppliers(
						() -> getStepIdIfExists().map(HUReservationDocRef::ofPickingJobStepId),
						() -> shipmentScheduleInfo.getSalesOrderLineId().map(HUReservationDocRef::ofSalesOrderLineId)
				))
				.enforceMandatoryAttributesOnPicking(true)
				.onlyHuIds(ImmutableSet.of(huIdToBePicked))
				.build();

		final PickFromHUsSupplier pickFromHUsSupplier = huService.newPickFromHUsSupplier();

		if (!pickFromHUsSupplier.hasEligiblePickFromHUs(request))
		{
			throw new AdempiereException(HU_CANNOT_BE_PICKED_ERROR_MSG)
					.setParameter("huIdToBePicked", huIdToBePicked)
					.markAsUserValidationError();
		}
	}

	@NonNull
	private HuId getHuIdToBePicked()
	{
		final PickingJobStep step = getStepIfExists().orElse(null);
		if (step != null)
		{
			return getStep()
					.getPickFrom(stepPickFromKey)
					.assertNotPicked()
					.getPickFromHUId();
		}
		else
		{
			return getPickFromHUIdAndQRCode().getId();
		}
	}

	private ShipmentScheduleInfo getShipmentScheduleInfo()
	{
		return shipmentSchedulesCache.computeIfAbsent(getScheduleId().getShipmentScheduleId(), shipmentScheduleService::getById);
	}

	private HUInfo getSingleTUInfo(@NonNull final TU tu)
	{
		tu.assertSingleTU();
		return getHUInfo(tu.getId());
	}

	private HUInfo getHUInfo(@NonNull final HuId huId)
	{
		return HUInfo.builder()
				.id(huId)
				.qrCode(huService.getQRCodeByHuId(huId))
				.build();
	}

	/**
	 * @return quantity of the product in the TU, in the given UOM; fails if the TU does not hold the product
	 */
	private Quantity getStorageQtyNotZero(@NonNull final TU tu, @NonNull final ProductId productId, @NonNull final I_C_UOM uom)
	{
		final Quantity qty = HUContextHolder.getCurrent().getHUStorageFactory().getStorage(tu.toHU()).getQuantity(productId, uom);
		if (qty.signum() <= 0)
		{
			throw new AdempiereException(NO_QTY_ERROR_MSG, tu, productId);
		}
		return qty;
	}

	public Quantity getStorageQty(@NonNull final TU tu, @NonNull final ProductId productId)
	{
		final IHUStorageFactory huStorageFactory = HUContextHolder.getCurrent().getHUStorageFactory();
		return huStorageFactory.getStorage(tu.toHU()).getQuantity(productId).orElseThrow(() -> new AdempiereException(NO_QTY_ERROR_MSG, tu, productId));
	}

	private HUQRCode getQRCode(@NonNull final LU lu) {return huService.getQRCodeByHuId(lu.getId());}

	private HUQRCode getQRCode(@NonNull final TU tu) {return huService.getQRCodeByHuId(tu.getId());}

	private void addToPickingSlotQueue(final LUTUResult packedHUs)
	{
		final PickingSlotId pickingSlotId = getPickingSlotId().orElse(null);
		if (pickingSlotId == null)
		{
			return;
		}

		final CurrentPickingTarget currentPickingTarget = getPickingJob().getCurrentPickingTarget();
		final LinkedHashSet<HuId> huIdsToAdd = new LinkedHashSet<>();

		for (final LU lu : packedHUs.getLus())
		{
			if (lu.isPreExistingLU())
			{
				continue;
			}

			// do not add it if is current picking target, we will add it when closing the picking target. 
			if (currentPickingTarget.matches(lu.getId()))
			{
				continue;
			}

			huIdsToAdd.add(lu.getId());
		}

		for (final TU tu : packedHUs.getTopLevelTUs())
		{
			// do not add it if is current picking target, we will add it when closing the picking target. 
			if (currentPickingTarget.matches(tu.getId()))
			{
				continue;
			}

			huIdsToAdd.add(tu.getId());
		}

		if (!huIdsToAdd.isEmpty())
		{
			pickingSlotService.addToPickingSlotQueue(pickingSlotId, huIdsToAdd);
		}
	}

	private Optional<PickingSlotId> getPickingSlotId()
	{
		return getPickingJob().getPickingSlotIdEffective(getLineId());
	}
}
