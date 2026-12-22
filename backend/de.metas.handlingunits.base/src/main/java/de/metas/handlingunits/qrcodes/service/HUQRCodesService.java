package de.metas.handlingunits.qrcodes.service;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.global_qrcodes.GlobalQRCode;
import de.metas.global_qrcodes.service.GlobalQRCodeService;
import de.metas.global_qrcodes.service.QRCodePDFResource;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.attribute.storage.IAttributeStorageFactoryService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.qrcodes.custom.CustomHUQRCode;
import de.metas.handlingunits.qrcodes.ean13.EAN13HUQRCode;
import de.metas.handlingunits.qrcodes.gs1.GS1HUQRCode;
import de.metas.handlingunits.qrcodes.leich_und_mehl.LMQRCode;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.model.HUQRCodeAssignment;
import de.metas.handlingunits.qrcodes.model.HUQRCodeUniqueId;
import de.metas.handlingunits.qrcodes.model.IHUQRCode;
import de.metas.handlingunits.qrcodes.mobile.MobileQRCodeMessages;
import de.metas.handlingunits.qrcodes.special.PickOnTheFlyQRCode;
import de.metas.printing.DoNothingMassPrintingService;
import de.metas.process.AdProcessId;
import de.metas.process.PInstanceId;
import de.metas.product.IProductBL;
import de.metas.report.PrintCopies;
import de.metas.scannable_code.ScannedCode;
import de.metas.scannable_code.format.service.ScannableCodeFormatService;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.api.IAttributeDAO;
import org.adempiere.service.ISysConfigBL;
import org.compiere.SpringContextHolder;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class HUQRCodesService
{
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IProductBL productBL = Services.get(IProductBL.class);
	@NonNull private final IAttributeDAO attributeDAO = Services.get(IAttributeDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IAttributeStorageFactoryService attributeStorageFactoryService = Services.get(IAttributeStorageFactoryService.class);
	@NonNull private final HUQRCodesRepository huQRCodesRepository;
	@NonNull private final GlobalQRCodeService globalQRCodeService;
	@NonNull private final QRCodeConfigurationService qrCodeConfigurationService;
	@NonNull private final ScannableCodeFormatService scannableCodeFormatService;

	@VisibleForTesting
	static final String SYSCONFIG_GenerateQRCodeIfMissing = "de.metas.handlingunits.qrcodes.GenerateQRCodeIfMissing";

	public static HUQRCodesService newInstanceForUnitTesting()
	{
		SpringContextHolder.assertUnitTestMode();
		return SpringContextHolder.getBeanOrSupply(
				HUQRCodesService.class,
				() -> new HUQRCodesService(
						new HUQRCodesRepository(),
						new GlobalQRCodeService(DoNothingMassPrintingService.instance),
						QRCodeConfigurationService.newInstanceForUnitTesting(),
						ScannableCodeFormatService.newInstanceForUnitTesting()
				)
		);
	}

	public List<HUQRCode> generate(final HUQRCodeGenerateRequest request)
	{
		return HUQRCodeGenerateCommand.builder()
				.handlingUnitsBL(handlingUnitsBL)
				.productBL(productBL)
				.attributeDAO(attributeDAO)
				.request(request)
				.build()
				.execute();
	}

	public HUQRCodeGenerateForExistingHUsResult generateForExistingHU(final HuId huId)
	{
		return newHUQRCodeGenerateForExistingHUsCommandBuilder()
				.huId(huId)
				.build().execute();
	}

	public HUQRCodeGenerateForExistingHUsResult generateForExistingHUs(@NonNull final Set<HuId> huIds)
	{
		return newHUQRCodeGenerateForExistingHUsCommandBuilder()
				.huIds(huIds)
				.build().execute();
	}

	private HUQRCodeGenerateForExistingHUsCommand.HUQRCodeGenerateForExistingHUsCommandBuilder newHUQRCodeGenerateForExistingHUsCommandBuilder()
	{
		return HUQRCodeGenerateForExistingHUsCommand.builder()
				.handlingUnitsBL(handlingUnitsBL)
				.productBL(productBL)
				.attributeDAO(attributeDAO)
				.huQRCodesRepository(huQRCodesRepository)
				.qrCodeConfigurationService(qrCodeConfigurationService)
				.attributeStorageFactoryService(attributeStorageFactoryService);
	}

	public QRCodePDFResource createPdfForSelectionOfHUIds(@NonNull final PInstanceId selectionId)
	{
		final Set<HuId> huIds = handlingUnitsBL.getHuIdsBySelectionId(selectionId);
		return createPdfForHUIds(huIds);
	}

	public QRCodePDFResource createPdfForSelectionOfHUIds(@NonNull final PInstanceId selectionId, @Nullable final AdProcessId qrCodeProcessId)
	{
		final Set<HuId> huIds = handlingUnitsBL.getHuIdsBySelectionId(selectionId);
		return createPdfForHUIds(huIds, selectionId, qrCodeProcessId);
	}

	public QRCodePDFResource createPdfForHUIds(@NonNull final Set<HuId> huIds)
	{
		// Make sure all HUs have QR Codes assigned
		final ImmutableList<HUQRCode> qrCodes = generateForExistingHUs(huIds).toList();

		return createPDF(qrCodes);
	}

	public QRCodePDFResource createPdfForHUIds(@NonNull final Set<HuId> huIds, @NonNull final PInstanceId selectionId, @Nullable final AdProcessId qrCodeProcessId)
	{
		// Make sure all HUs have QR Codes assigned
		final ImmutableList<HUQRCode> qrCodes = generateForExistingHUs(huIds).toList();
		return createPDF(qrCodes, selectionId, qrCodeProcessId);
	}

	/*
	Creates PDF QR code using the given jasper process
	 */
	public QRCodePDFResource createPDF(@NonNull final List<HUQRCode> qrCodes,
									   @NonNull final PInstanceId pInstanceId,
									   @Nullable final AdProcessId qrCodeProcessId)
	{
		return globalQRCodeService.createPDF(
				qrCodes.stream()
						.map(HUQRCode::toPrintableQRCode)
						.collect(ImmutableList.toImmutableList()),
				pInstanceId,
				qrCodeProcessId
		);
	}

	/*
	Creates PDF QR code using the default jasper process
	 */
	public QRCodePDFResource createPDF(@NonNull final List<HUQRCode> qrCodes)
	{
		return globalQRCodeService.createPDF(
				qrCodes.stream()
						.map(HUQRCode::toPrintableQRCode)
						.collect(ImmutableList.toImmutableList()));
	}

	public void printForSelectionOfHUIds(@NonNull final PInstanceId selectionId,
										 @Nullable final AdProcessId qrCodeProcessId,
										 @NonNull final PrintCopies printCopies)
	{
		print(createPdfForSelectionOfHUIds(selectionId, qrCodeProcessId), printCopies);
	}

	public void print(@NonNull final HuId huId)
	{
		final HUQRCode qrCode = getQRCodeByHuId(huId);
		print(ImmutableList.of(qrCode));
	}

	public void print(@NonNull final List<HUQRCode> qrCodes)
	{
		print(qrCodes, PrintCopies.ONE);
	}

	public void print(@NonNull final List<HUQRCode> qrCodes, @NonNull PrintCopies copies)
	{
		print(createPDF(qrCodes), copies);
	}

	public void print(@NonNull final QRCodePDFResource pdf)
	{
		print(pdf, PrintCopies.ONE);
	}

	public void print(@NonNull final QRCodePDFResource pdf, @NonNull final PrintCopies copies)
	{
		globalQRCodeService.print(pdf, copies);
	}

	public HuId getHuIdByQRCode(@NonNull final HUQRCode qrCode)
	{
		return getHuIdByQRCodeIfExists(qrCode)
				.orElseThrow(() -> new AdempiereException(MobileQRCodeMessages.HU_NOT_FOUND)
						.setParameter("qrCode", qrCode.toDisplayableQRCode()));
	}

	public Optional<HuId> getHuIdByQRCodeIfExists(@NonNull final HUQRCode qrCode)
	{
		return getHUAssignmentByQRCode(qrCode)
				.map(HUQRCodeAssignment::getSingleHUId);
	}

	/**
	 * Variant of {@link #getHuIdByQRCodeIfExists(HUQRCode)} that also resolves through soft-deleted
	 * assignments. Use when a stale sticker scan needs to surface a more specific cause than the
	 * generic "no HU attached" exception (e.g. the HU was destroyed and the destroy interceptor
	 * deactivated the assignment).
	 */
	public Optional<HuId> getHuIdByQRCodeIncludingInactiveIfExists(@NonNull final HUQRCode qrCode)
	{
		return huQRCodesRepository.getHuIdByQRCodeIncludingInactive(qrCode);
	}

	public Optional<HUQRCodeAssignment> getHUAssignmentByQRCode(@NonNull final HUQRCode huQRCode)
	{
		return huQRCodesRepository.getHUAssignmentByQRCode(huQRCode);
	}

	@NonNull
	public List<HUQRCodeAssignment> getHUAssignmentsByQRCodeIfExist(@NonNull final Collection<HUQRCode> huQRCodes)
	{
		return huQRCodesRepository.getHUAssignmentsByQRCodeIfExist(huQRCodes);
	}

	public HUQRCode getQRCodeByHuId(@NonNull final HuId huId)
	{
		final HUQRCode existingQRCode = getFirstQRCodeByHuIdIfExists(huId).orElse(null);
		if (existingQRCode != null)
		{
			return existingQRCode;
		}
		else if (isGenerateQRCodesIfMissing())
		{
			return generateForExistingHU(huId).getSingleQRCode(huId);
		}
		else
		{
			throw new AdempiereException("No QR Code attached to HU " + huId.getRepoId());
		}
	}

	/**
	 * Batch, cache-warm-up variant of {@link #getQRCodeByHuId(HuId)}: resolves the assigned QR codes for many HUs in a
	 * single DB round-trip instead of one query per HU.
	 * <p>
	 * Returns a mapping only for HUs that have <b>exactly one</b> assigned QR code — the unambiguous, overwhelmingly
	 * common case. HUs with no assigned QR code, or with more than one, are intentionally omitted so the caller falls
	 * back to the single-HU {@link #getQRCodeByHuId(HuId)}, which preserves the exact generate-if-missing and
	 * first-QR-by-id semantics for those edge cases. Because of that fallback this method never changes behaviour; it
	 * only removes the per-HU query for the common case.
	 */
	public Map<HuId, HUQRCode> getSingleQRCodeByHuIds(@NonNull final Collection<HuId> huIds)
	{
		final ImmutableSetMultimap<HuId, HUQRCode> qrCodesByHuId = huQRCodesRepository.getQRCodeByHuIds(huIds);

		final ImmutableMap.Builder<HuId, HUQRCode> result = ImmutableMap.builder();
		for (final HuId huId : qrCodesByHuId.keySet())
		{
			final ImmutableSet<HUQRCode> qrCodes = qrCodesByHuId.get(huId);
			if (qrCodes.size() == 1)
			{
				result.put(huId, qrCodes.iterator().next());
			}
		}
		return result.build();
	}

	/**
	 * Returns the first active QR code of the given HU; if there is none and the HU is destroyed, the first deactivated one, which does not resolve to the HU.
	 * If there is neither, generates one, or fails if generating is switched off.
	 */
	@NonNull
	public HUQRCode getFirstQRCodeByHuId(@NonNull final HuId huId)
	{
		final HUQRCode existingQRCode = getFirstQRCodeByHuIdIfExists(huId).orElse(null);
		if (existingQRCode != null)
		{
			return existingQRCode;
		}

		final HUQRCode qrCodeOfDestroyedHU = getFirstQRCodeOfDestroyedHU(huId).orElse(null);
		if (qrCodeOfDestroyedHU != null)
		{
			return qrCodeOfDestroyedHU;
		}

		if (isGenerateQRCodesIfMissing())
		{
			return generateForExistingHUs(ImmutableSet.of(huId)).getFirstQRCode(huId);
		}
		else
		{
			throw new AdempiereException("No QR Code attached to HU " + huId.getRepoId());
		}
	}

	private Optional<HUQRCode> getFirstQRCodeOfDestroyedHU(@NonNull final HuId huId)
	{
		return handlingUnitsBL.isDestroyed(huId)
				? huQRCodesRepository.getFirstQRCodeByHuIdIncludingInactive(huId)
				: Optional.empty();
	}

	public Optional<HUQRCode> getSingleQRCodeByHuIdOrEmpty(@NonNull final HuId huId)
	{
		return huQRCodesRepository.getSingleQRCodeByHuIdOrEmpty(huId);
	}

	/**
	 * If the given code is the {@code M_HU.Value} of a destroyed HU, returns that HU and the QR code of its most recent assignment,
	 * also when that assignment is inactive; otherwise returns empty.
	 */
	public Optional<DestroyedHUQRCode> getDestroyedHUByValue(@NonNull final ScannedCode scannedCode)
	{
		final HuId huId = HuId.ofHUValueOrNull(scannedCode.getAsString());
		if (huId == null)
		{
			return Optional.empty();
		}

		final HUQRCode qrCode = huQRCodesRepository.getLastQRCodeByHuIdIncludingInactive(huId).orElse(null);
		if (qrCode == null || !handlingUnitsBL.isDestroyed(huId))
		{
			return Optional.empty();
		}

		return Optional.of(DestroyedHUQRCode.of(huId, qrCode));
	}

	public Optional<HUQRCode> getFirstQRCodeByHuIdIfExists(@NonNull final HuId huId)
	{
		return huQRCodesRepository.getFirstQRCodeByHuId(huId);
	}

	public void assign(@NonNull final HUQRCode qrCode, @NonNull final HuId huId, final boolean ensureSingleAssignment)
	{
		if (ensureSingleAssignment)
		{
			final boolean alreadyAssignedToDifferentHU = huQRCodesRepository.getHUAssignmentByQRCode(qrCode)
					.map(HUQRCodeAssignment::getHuIds)
					.map(assignedHUs -> assignedHUs.stream().anyMatch(assignedHuId -> !HuId.equals(assignedHuId, huId)))
					.orElse(false);

			if (alreadyAssignedToDifferentHU)
			{
				throw new AdempiereException("HUQRCode is already assigned to a different HU!")
						.appendParametersToMessage()
						.setParameter("HUQRCode", qrCode)
						.setParameter("huId", huId);
			}
		}

		huQRCodesRepository.assign(qrCode, huId);
	}

	public List<HUQRCode> getOrCreateQRCodesByHuId(@NonNull final HuId huId)
	{
		return getOrCreateQRCodesByHuId(huId, true);
	}

	public List<HUQRCode> getQRCodesByHuId(@NonNull final HuId huId)
	{
		return getOrCreateQRCodesByHuId(huId, isGenerateQRCodesIfMissing());
	}

	/**
	 * Soft-delete every active {@code M_HU_QRCode_Assignment} row pointing at the given HU.
	 * Preserves the row for audit/traceability; existing scan-time lookups already filter on {@code IsActive='Y'}.
	 */
	public void deactivateAssignmentsByHuId(@NonNull final HuId huId)
	{
		huQRCodesRepository.deactivateAssignmentsByHuId(huId);
	}

	/**
	 * Makes the given QR code resolve to the given HU again, if an inactive assignment links them and the QR code has no active assignment;
	 * otherwise does nothing. A QR code that is actively assigned to another HU keeps resolving to that HU only.
	 */
	public void reactivateAssignment(@NonNull final HUQRCode qrCode, @NonNull final HuId huId)
	{
		if (getHUAssignmentByQRCode(qrCode).isPresent())
		{
			return;
		}

		huQRCodesRepository.reactivateAssignment(qrCode, huId);
	}

	private List<HUQRCode> getOrCreateQRCodesByHuId(@NonNull final HuId huId, boolean isGenerateQRCodesIfMissing)
	{
		if (isGenerateQRCodesIfMissing)
		{
			return generateForExistingHU(huId).toList();
		}
		else
		{
			return huQRCodesRepository.getQRCodesByHuId(huId);
		}
	}

	private boolean isGenerateQRCodesIfMissing()
	{
		return sysConfigBL.getBooleanValue(SYSCONFIG_GenerateQRCodeIfMissing, true);
	}

	public void assign(@NonNull final HUQRCode qrCode, @NonNull final ImmutableSet<HuId> huIds)
	{
		huQRCodesRepository.assign(qrCode, huIds);
	}

	public void removeAssignment(@NonNull final HUQRCode qrCode, @NonNull final ImmutableSet<HuId> huIds)
	{
		huQRCodesRepository.removeAssignment(qrCode, huIds);
	}

	public void assertQRCodeAssignedToHU(@NonNull final HUQRCode qrCode, @NonNull final HuId huId)
	{
		if (!huQRCodesRepository.isQRCodeAssignedToHU(qrCode, huId))
		{
			throw new AdempiereException("QR Code " + qrCode.toDisplayableQRCode() + " is not assigned to HU " + huId
					+ " (" + huQRCodesRepository.diagnoseAssignmentFailure(qrCode, huId) + ")");
		}
	}

	@NonNull
	public Stream<HuId> streamHUIdsByDisplayableQrCode(@NonNull final String displayableQrCodePart)
	{
		return huQRCodesRepository.streamAssignmentsForDisplayableQrCode(displayableQrCodePart)
				.map(HUQRCodeAssignment::getSingleHUId);
	}

	public void propagateQrForSplitHUs(@NonNull final HuId sourceHuId, @NonNull final ImmutableList<I_M_HU> splitHUs)
	{
		propagateQrForSplitHUs(handlingUnitsBL.getById(sourceHuId), splitHUs);
	}

	public void propagateQrForSplitHUs(@NonNull final I_M_HU sourceHU, @NonNull final ImmutableList<I_M_HU> splitHUs)
	{
		final ImmutableSet<HuId> idCandidatesToShareQrCode = qrCodeConfigurationService.filterSplitHUsForSharingQr(sourceHU, splitHUs);
		if (idCandidatesToShareQrCode.isEmpty())
		{
			return;
		}
		final ImmutableSet<HuId> idsWithQrAlreadyAssigned = huQRCodesRepository.getQRCodeByHuIds(idCandidatesToShareQrCode).keySet();
		final ImmutableSet<HuId> huIdsToShareQr = idCandidatesToShareQrCode.stream()
				.filter(huId -> !idsWithQrAlreadyAssigned.contains(huId))
				.collect(ImmutableSet.toImmutableSet());

		if (!huIdsToShareQr.isEmpty())
		{
			getSingleQRCodeByHuIdOrEmpty(HuId.ofRepoId(sourceHU.getM_HU_ID()))
					.ifPresent(qrCode -> assign(qrCode, huIdsToShareQr));
		}
	}

	@NonNull
	public Map<HUQRCodeUniqueId, HuId> getHuIds(@NonNull final Collection<HUQRCode> huQrCodes)
	{
		return huQRCodesRepository.getHUAssignmentsByQRCode(huQrCodes)
				.stream()
				.collect(ImmutableMap.toImmutableMap(HUQRCodeAssignment::getId, HUQRCodeAssignment::getSingleHUId));
	}

	public IHUQRCode parse(@NonNull final String jsonString)
	{
		return parse(ScannedCode.ofString(jsonString));
	}

	public IHUQRCode parse(@NonNull final ScannedCode scannedCode)
	{
		return parseIfRecognized(scannedCode)
				.orElseThrow(() -> MobileQRCodeMessages.newNotRecognizedException(scannedCode));
	}

	/**
	 * Same as {@link #parse(ScannedCode)}, but returns empty instead of throwing when the code matches no known code format.
	 */
	private Optional<IHUQRCode> parseIfRecognized(@NonNull final ScannedCode scannedCode)
	{
		final PickOnTheFlyQRCode pickOnTheFlyQRCode = PickOnTheFlyQRCode.fromScannedCodeOrNullIfNotHandled(scannedCode);
		if (pickOnTheFlyQRCode != null)
		{
			return Optional.of(pickOnTheFlyQRCode);
		}

		final GlobalQRCode globalQRCode = scannedCode.toGlobalQRCodeIfMatching().orNullIfError();
		if (globalQRCode != null)
		{
			try
			{
				if (HUQRCode.isHandled(globalQRCode))
				{
					return Optional.of(HUQRCode.fromGlobalQRCode(globalQRCode));
				}
				else if (LMQRCode.isHandled(globalQRCode))
				{
					return Optional.of(LMQRCode.fromGlobalQRCode(globalQRCode));
				}
			}
			catch (final RuntimeException ex)
			{
				// The type prefix (HU#/LM#) matched but the payload could not be converted into a QR code. This
				// covers a long QR code split mid-stream on a slow scanner device (the head fragment keeps the valid
				// prefix but carries truncated JSON) as well as an incompatible version field - the user can fix
				// neither in the field. Surface the same user-friendly "not recognized" message as any other bad
				// code instead of leaking the raw conversion error.
				throw MobileQRCodeMessages.newNotRecognizedException(scannedCode, ex);
			}
		}

		final CustomHUQRCode customHUQRCode = scannableCodeFormatService.parse(scannedCode)
				.map(CustomHUQRCode::ofParsedScannedCode)
				.orElse(null);
		if (customHUQRCode != null)
		{
			return Optional.of(customHUQRCode);
		}

		// M_HU.Value / ExternalBarcode attribute
		{
			final HuId huId = handlingUnitsBL.getHUIdByValueOrExternalBarcode(scannedCode).orElse(null);
			if (huId != null)
			{
				return Optional.of(getFirstQRCodeByHuId(huId));
			}
		}

		final GS1HUQRCode gs1HUQRCode = GS1HUQRCode.fromScannedCodeOrNullIfNotHandled(scannedCode);
		if (gs1HUQRCode != null)
		{
			return Optional.of(gs1HUQRCode);
		}

		final EAN13HUQRCode ean13HUQRCode = EAN13HUQRCode.fromScannedCodeOrNullIfNotHandled(scannedCode);
		if (ean13HUQRCode != null)
		{
			return Optional.of(ean13HUQRCode);
		}

		if (globalQRCode != null)
		{
			throw MobileQRCodeMessages.newWrongGlobalQRTypeException(globalQRCode);
		}
		return Optional.empty();
	}

	/**
	 * Returns the {@link HUQRCode} of the handling unit that the scanned code refers to.
	 * <p>
	 * Accepted are the two code kinds that identify one specific unit: a metasfresh global QR code, and
	 * the plain {@code M_HU.Value} / {@code ExternalBarcode} printed on the unit (which
	 * {@link #parse(ScannedCode)} resolves by looking the unit up and returning <em>its</em> QR code).
	 * <p>
	 * Every other {@link IHUQRCode} that {@code parse} can return describes goods or an intent rather
	 * than a unit — {@code PickOnTheFlyQRCode}, {@code LMQRCode}, {@code CustomHUQRCode} (a configured
	 * scannable code format), {@code GS1HUQRCode}, {@code EAN13HUQRCode} — and is rejected here. Such a
	 * code is deliberately not retried as an {@code M_HU.Value} / {@code ExternalBarcode} lookup: it
	 * could coincidentally equal some unit's value, and picking from the wrong unit would be worse than
	 * a clear rejection.
	 * <p>
	 * Note that resolving a product-scoped code to a unit is possible where a product context exists —
	 * {@code PickFromHUQRCodeResolveCommand} does it for the pick-from side — but that needs a
	 * {@code ProductId}, which a caller identifying a bare target unit does not have.
	 */
	@NonNull
	public HUQRCode getQRCodeByScannedCode(@NonNull final ScannedCode scannedCode)
	{
		final IHUQRCode huQRCode = parse(scannedCode);
		if (huQRCode instanceof HUQRCode)
		{
			return (HUQRCode)huQRCode;
		}

		// huQRCodeType is the load-bearing parameter: it names WHY the code was rejected (a GS1,
		// EAN13, LM, custom-format or pick-on-the-fly code identifies no existing unit). The instance
		// alone would not convey that - every IHUQRCode reachable here renders via getAsString(),
		// which echoes back the scanned string, so it would just duplicate scannedCode.
		throw new AdempiereException("Invalid HU QR code")
				.appendParametersToMessage()
				.setParameter("scannedCode", scannedCode)
				.setParameter("huQRCodeType", huQRCode.getClass().getSimpleName())
				.setParameter("huQRCode", huQRCode);
	}

	/**
	 * Same as {@link #getQRCodeByScannedCode(ScannedCode)}, but returns empty instead of throwing when the code identifies no unit:
	 * it matches no known code format, or it parses to a code that describes goods or an intent ({@code GS1HUQRCode}, {@code EAN13HUQRCode}, ...).
	 * A global QR code of another type (e.g. a locator QR code) is still refused with an exception.
	 */
	public Optional<HUQRCode> getQRCodeByScannedCodeIfUnit(@NonNull final ScannedCode scannedCode)
	{
		return parseIfRecognized(scannedCode)
				.filter(HUQRCode.class::isInstance)
				.map(HUQRCode.class::cast);
	}
}
