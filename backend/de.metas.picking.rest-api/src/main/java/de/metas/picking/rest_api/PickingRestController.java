/*
 * #%L
 * de.metas.picking.rest-api
 * %%
 * Copyright (C) 2021 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.picking.rest_api;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.Profiles;
import de.metas.common.handlingunits.JsonHU;
import de.metas.common.handlingunits.JsonHUList;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.picking.job.massprinting.MassPrintingResult;
import de.metas.handlingunits.picking.job.massprinting.MassPrintingScanRequest;
import de.metas.handlingunits.picking.job.massprinting.MassPrintingService;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.handlingunits.picking.job.model.PickingJobQtyAvailable;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.model.IHUQRCode;
import de.metas.handlingunits.qrcodes.mobile.MobileQRCodeMessages;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.rest_api.HandlingUnitsService;
import de.metas.handlingunits.rest_api.JsonGetByQRCodeRequest;
import de.metas.mobile.application.service.MobileApplicationService;
import de.metas.picking.rest_api.json.JsonGetHUInfoByScannedCodeRequest;
import de.metas.picking.rest_api.json.massprinting.JsonMassPrintingResult;
import de.metas.picking.rest_api.json.massprinting.JsonMassPrintingScanRequest;
import de.metas.picking.rest_api.json.JsonGetNextEligibleLineRequest;
import de.metas.picking.rest_api.json.JsonGetNextEligibleLineResponse;
import de.metas.picking.rest_api.json.JsonHUInfo;
import de.metas.picking.rest_api.json.JsonLUPickingTarget;
import de.metas.picking.rest_api.json.JsonPickingEventsList;
import de.metas.picking.rest_api.json.JsonPickingJobAvailableTargets;
import de.metas.picking.rest_api.json.JsonPickingJobQtyAvailable;
import de.metas.picking.rest_api.json.JsonPickingLineCloseRequest;
import de.metas.picking.rest_api.json.JsonPickingLineOpenRequest;
import de.metas.picking.rest_api.json.JsonPickingStepEvent;
import de.metas.picking.rest_api.json.JsonTUPickingTarget;
import de.metas.picking.rest_api.json.JsonUnpickResolveRequest;
import de.metas.picking.rest_api.json.JsonUnpickResolveResponse;
import de.metas.picking.workflow.handlers.PickingMobileApplication;
import de.metas.quantity.Quantity;
import de.metas.scannable_code.ScannedCode;
import de.metas.security.mobile_application.MobileApplicationPermissions;
import de.metas.user.UserId;
import de.metas.util.web.MetasfreshRestAPIConstants;
import de.metas.workflow.rest_api.controller.v2.WorkflowRestController;
import de.metas.workflow.rest_api.controller.v2.json.JsonWFProcess;
import de.metas.workflow.rest_api.model.WFProcess;
import de.metas.workflow.rest_api.model.WFProcessId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.util.Env;
import org.jetbrains.annotations.NotNull;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

@Slf4j
@RequestMapping(MetasfreshRestAPIConstants.ENDPOINT_API_V2 + "/picking")
@RestController
@Profile(Profiles.PROFILE_App)
@RequiredArgsConstructor
public class PickingRestController
{
	@NonNull private final MobileApplicationService mobileApplicationService;
	@NonNull private final PickingMobileApplication pickingMobileApplication;
	@NonNull private final WorkflowRestController workflowRestController;
	@NonNull private final HandlingUnitsService handlingUnitsService;
	@NonNull private final HUQRCodesService huQRCodesService;
	@NonNull private final MassPrintingService massPrintingService;

	private void assertApplicationAccess()
	{
		final MobileApplicationPermissions permissions = Env.getUserRolePermissions().getMobileApplicationPermissions();
		mobileApplicationService.assertAccess(pickingMobileApplication.getApplicationId(), permissions);
	}

	private void assertActionAccess(@NonNull final PickingAction action)
	{
		final MobileApplicationPermissions permissions = Env.getUserRolePermissions().getMobileApplicationPermissions();
		mobileApplicationService.assertActionAccess(PickingMobileApplication.APPLICATION_ID, action.getInternalName(), permissions);
	}

	private void assertUnpickItemAccessIfNeeded(@NonNull final Collection<JsonPickingStepEvent> events)
	{
		if (events.stream().anyMatch(PickingRestController::isUnpickItemEvent))
		{
			assertActionAccess(PickingAction.UnpickItem);
		}
	}

	/**
	 * An event carrying {@code unpickProductId} or {@code unpickQty} is an "Unpack item" event; one carrying neither is a plain pick or per-step unpick.
	 * Deliberately stricter than the partial-unpick condition (both set, see {@link JsonPickingStepEvent}):
	 * an event with only one of the two is also refused without the action.
	 */
	private static boolean isUnpickItemEvent(@NonNull final JsonPickingStepEvent event)
	{
		return event.getUnpickProductId() != null || event.getUnpickQty() != null;
	}

	private static @NotNull UserId getLoggedUserId() {return Env.getLoggedUserId();}

	@GetMapping("/job/{wfProcessId}/target/available")
	public JsonPickingJobAvailableTargets getAvailableTargets(
			@PathVariable("wfProcessId") final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);

		return pickingMobileApplication.getAvailableTargets(wfProcessId, lineId, getLoggedUserId());
	}

	@PostMapping("/job/{wfProcessId}/target")
	public JsonWFProcess setLUPickingTarget(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr,
			@RequestBody(required = false) @Nullable final JsonLUPickingTarget jsonTarget)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		final LUPickingTarget target = jsonTarget != null ? jsonTarget.unbox() : null;
		final WFProcess wfProcess = pickingMobileApplication.setLUPickingTarget(wfProcessId, lineId, target, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/job/{wfProcessId}/target/tu")
	public JsonWFProcess setTUPickingTarget(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr,
			@RequestBody(required = false) @Nullable final JsonTUPickingTarget jsonTarget)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);

		final WFProcess wfProcess;
		if (jsonTarget != null && jsonTarget.getGrai() != null)
		{
			// GRAI-scan flow: delegate to the mobile application to resolve + create the TU.
			wfProcess = pickingMobileApplication.setTUPickingTargetFromGRAI(wfProcessId, lineId, jsonTarget.getGrai(), getLoggedUserId());
		}
		else
		{
			final TUPickingTarget target = jsonTarget != null ? jsonTarget.unbox() : null;
			if (target != null && !target.isNewTU())
			{
				throw new AdempiereException("Only New-TU targets are allowed");
			}
			wfProcess = pickingMobileApplication.setTUPickingTarget(wfProcessId, lineId, target, getLoggedUserId());
		}
		return workflowRestController.toJson(wfProcess);
	}

	@GetMapping("/job/{wfProcessId}/has-closed-lu")
	public boolean hasClosedLUs(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		return pickingMobileApplication.hasClosedLUs(wfProcessId, lineId, getLoggedUserId());
	}

	@GetMapping("/job/{wfProcessId}/closed-lu")
	public JsonHUList getClosedLUs(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		final List<HuId> luIds = pickingMobileApplication.getClosedLUs(wfProcessId, lineId, getLoggedUserId());
		return handlingUnitsService.getFullHUsList(luIds, Env.getADLanguageOrBaseLanguage());
	}

	@PostMapping("/job/{wfProcessId}/target/close")
	public JsonWFProcess closeLUPickingTarget(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		final WFProcess wfProcess = pickingMobileApplication.closeLUPickingTarget(wfProcessId, lineId, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/job/{wfProcessId}/target/advise")
	public JsonWFProcess advisePackedHU(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		final WFProcess wfProcess = pickingMobileApplication.advisePackedHU(wfProcessId, lineId, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/job/{wfProcessId}/target/tu/close")
	public JsonWFProcess closeTUPickingTarget(
			@PathVariable("wfProcessId") @NonNull final String wfProcessIdStr,
			@RequestParam(value = "lineId", required = false) @Nullable final String lineIdStr)
	{
		assertApplicationAccess();

		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobLineId lineId = PickingJobLineId.ofNullableString(lineIdStr);
		final WFProcess wfProcess = pickingMobileApplication.closeTUPickingTarget(wfProcessId, lineId, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/events")
	public void postEvents(
			@RequestBody @NonNull final JsonPickingEventsList eventsList)
	{
		assertApplicationAccess();
		assertUnpickItemAccessIfNeeded(eventsList.getEvents());

		pickingMobileApplication.processStepEvents(eventsList, getLoggedUserId());
	}

	@PostMapping("/event")
	public JsonWFProcess postEvent(
			@RequestBody @NonNull final JsonPickingStepEvent event)
	{
		assertApplicationAccess();
		assertUnpickItemAccessIfNeeded(ImmutableList.of(event));

		final WFProcess wfProcess = pickingMobileApplication.processStepEvent(event, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/closeLine")
	public JsonWFProcess closeLine(@RequestBody @NonNull JsonPickingLineCloseRequest request)
	{
		assertApplicationAccess();

		final WFProcess wfProcess = pickingMobileApplication.closeLine(request, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/openLine")
	public JsonWFProcess openLine(@RequestBody @NonNull JsonPickingLineOpenRequest request)
	{
		assertApplicationAccess();

		final WFProcess wfProcess = pickingMobileApplication.openLine(request, getLoggedUserId());
		return workflowRestController.toJson(wfProcess);
	}

	@PostMapping("/hu/byScannedCode")
	public @NonNull JsonHUInfo getHUInfoByQRCode(@RequestBody @NonNull final JsonGetHUInfoByScannedCodeRequest request)
	{
		assertApplicationAccess();

		final ScannedCode scannedCode = ScannedCode.ofString(request.getScannedCode());
		final List<JsonHU> hus = getHUsByScannedCode(request, scannedCode);

		if (hus.isEmpty())
		{
			throw new AdempiereException(MobileQRCodeMessages.HU_NOT_FOUND);
		}
		else if (hus.size() > 1)
		{
			throw new AdempiereException(MobileQRCodeMessages.HU_AMBIGUOUS);
		}
		final JsonHU hu = hus.get(0);

		final JsonHUInfo.JsonHUInfoBuilder builder = JsonHUInfo.builder()
				.id(hu.getId())
				.unitType(hu.getUnitType())
				.qtyTUs(hu.getQtyTUs())
				.huQRCode(hu.getQrCode());

		// Return product info for overdelivery detection (see PickLineScanScreen)
		final String productNo = request.getProductNo();
		if (productNo != null)
		{
			hu.getProducts().stream()
					.filter(p -> productNo.equals(p.getProductValue()))
					.findFirst()
					.ifPresent(p -> {
						builder.productNo(p.getProductValue());
						try
						{
							builder.productQty(new BigDecimal(p.getQty()));
						}
						catch (final NumberFormatException e)
						{
							log.warn("Cannot parse HU product qty '{}' for product {}. Response omits productQty, so the mobile client rejects the whole-TU scan and nothing is picked.", p.getQty(), productNo, e);
						}
						builder.productUom(p.getUom());
						builder.productQtyInLineUom(getHUQtyInLineUOMIfPickLimitedToHUQty(request, hu));
					});
		}

		return builder.build();
	}

	@Nullable
	private BigDecimal getHUQtyInLineUOMIfPickLimitedToHUQty(
			@NonNull final JsonGetHUInfoByScannedCodeRequest request,
			@NonNull final JsonHU hu)
	{
		if (!request.isQtyInLineUomRequested() || request.getWfProcessId() == null || request.getLineId() == null || hu.getId() == null)
		{
			return null;
		}

		return pickingMobileApplication.getHUQtyInLineUOMIfPickLimitedToHUQty(request.getWfProcessId(), request.getLineId(), HuId.ofObject(hu.getId()), getLoggedUserId())
				.map(Quantity::getAsBigDecimal)
				.orElse(null);
	}

	/**
	 * A scanned code is not necessarily an {@code HUQRCode}: a custom weight label parses to a {@code CustomHUQRCode},
	 * an LMQ label to an {@code LMQRCode}, a GS1 barcode to a {@code GS1HUQRCode} — none of which {@link #toHUQRCode}
	 * accepts. Those identify their HU only relative to the picking job line, so when the caller supplies the line we
	 * resolve through the picking job (same resolution as the pick); otherwise we keep the plain-QR-code behaviour.
	 */
	private List<JsonHU> getHUsByScannedCode(
			@NonNull final JsonGetHUInfoByScannedCodeRequest request,
			@NonNull final ScannedCode scannedCode)
	{
		if (request.getWfProcessId() != null && request.getLineId() != null)
		{
			final HUInfo huInfo = pickingMobileApplication.resolvePickFromHU(
					request.getWfProcessId(),
					request.getLineId(),
					scannedCode,
					getLoggedUserId());

			return handlingUnitsService.getByIds(
					ImmutableSet.of(huInfo.getId()),
					Env.getADLanguageOrBaseLanguage(),
					huInfo.getQrCode());
		}
		else
		{
			final HUQRCode qrCode = toHUQRCode(scannedCode);
			return handlingUnitsService.getHUsByQrCode(
					JsonGetByQRCodeRequest.builder().qrCode(qrCode.toGlobalQRCodeString()).build(),
					Env.getADLanguageOrBaseLanguage()
			);
		}
	}

	private HUQRCode toHUQRCode(final @NotNull ScannedCode scannedCode)
	{
		final IHUQRCode parsedHUQRCode = huQRCodesService.parse(scannedCode);
		if (parsedHUQRCode instanceof HUQRCode)
		{
			return (HUQRCode)parsedHUQRCode;
		}
		else
		{
			throw new AdempiereException(MobileQRCodeMessages.WRONG_TYPE, parsedHUQRCode.getClass().getSimpleName());
		}
	}

	@PostMapping("/nextEligibleLineToPack")
	public JsonGetNextEligibleLineResponse getNextEligibleLineToPack(@RequestBody @NonNull final JsonGetNextEligibleLineRequest request)
	{
		assertApplicationAccess();
		return pickingMobileApplication.getNextEligibleLineToPack(request, getLoggedUserId());
	}

	/**
	 * Resolves a scanned product barcode (GTIN/EAN13/product code) against the given picking job
	 * and returns the product info plus the total packed qty for that product in the job.
	 * Read-only; does not mutate any state.
	 *
	 * <p>Request: {@code { "wfProcessId": "...", "scannedCode": "<barcode>" }}
	 * <p>Response: {@code { "productId": "123", "productName": "...", "packedQty": 5.0, "packedQtyUom": "Stk", "unpickable": true }}
	 */
	@PostMapping("/unpick/resolve")
	public @NonNull JsonUnpickResolveResponse resolveUnpick(@RequestBody @NonNull final JsonUnpickResolveRequest request)
	{
		assertApplicationAccess();
		assertActionAccess(PickingAction.UnpickItem);
		return pickingMobileApplication.resolveUnpick(request, getLoggedUserId(), Env.getADLanguageOrBaseLanguage());
	}

	@PostMapping("/massPrinting/scan")
	public @NonNull JsonMassPrintingResult massPrintingScan(@RequestBody @NonNull final JsonMassPrintingScanRequest request)
	{
		assertApplicationAccess();

		final HUQRCode luQRCode = toHUQRCode(request.getScannedCode());
		final HuId luId = huQRCodesService.getHuIdByQRCode(luQRCode);

		final MassPrintingResult result = massPrintingService.scan(
				MassPrintingScanRequest.builder()
						.luId(luId)
						.pickerId(getLoggedUserId())
						.build());

		return JsonMassPrintingResult.of(result);
	}

	@PostMapping("/job/{wfProcessId}/pickAll")
	public WFProcess pickAllAndComplete(@PathVariable("wfProcessId") final String wfProcessIdStr)
	{
		assertApplicationAccess();
		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		return pickingMobileApplication.pickAll(wfProcessId, getLoggedUserId());
	}

	@GetMapping("/job/{wfProcessId}/qtyAvailable")
	public JsonPickingJobQtyAvailable getQtyAvailable(@PathVariable("wfProcessId") final String wfProcessIdStr)
	{
		assertApplicationAccess();
		final WFProcessId wfProcessId = WFProcessId.ofString(wfProcessIdStr);
		final PickingJobQtyAvailable qtyAvailable = pickingMobileApplication.getQtyAvailable(wfProcessId, getLoggedUserId());
		return JsonPickingJobQtyAvailable.of(qtyAvailable);
	}

	@PostMapping("/job/{wfProcessId}/complete")
	public WFProcess complete(@PathVariable("wfProcessId") final String wfProcessIdStr)
	{
		assertApplicationAccess();
		return pickingMobileApplication.complete(WFProcessId.ofString(wfProcessIdStr), getLoggedUserId());
	}

}
