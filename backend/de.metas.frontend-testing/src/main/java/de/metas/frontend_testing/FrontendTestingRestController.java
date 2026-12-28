package de.metas.frontend_testing;

import com.google.common.collect.ImmutableSet;
import de.metas.Profiles;
import de.metas.frontend_testing.describe.DescribeHUsCommand;
import de.metas.frontend_testing.describe.JsonDescribeHUsRequest;
import de.metas.frontend_testing.describe.JsonDescribeHUsResponse;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.frontend_testing.doc_outbound.SetDocOutboundLogActiveCommand;
import de.metas.frontend_testing.i18n.FormatADMessageCommand;
import de.metas.frontend_testing.expectations.AssertExpectationsCommand;
import de.metas.frontend_testing.expectations.request.JsonExpectations;
import de.metas.frontend_testing.expectations.request.JsonExpectationsResponse;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.frontend_testing.acctschema.SetAcctSchemaCostingMethodCommand;
import de.metas.frontend_testing.huQRCode.GetHUQRCodeCommand;
import de.metas.frontend_testing.hutransform.JsonTUToExistingLURequest;
import de.metas.frontend_testing.hutransform.JsonTUToExistingLUResponse;
import de.metas.frontend_testing.hutransform.TUToExistingLUCommand;
import de.metas.frontend_testing.huQRCode.JsonGetHUQRCodeRequest;
import de.metas.frontend_testing.huQRCode.JsonGetHUQRCodeResponse;
import de.metas.frontend_testing.masterdata.CreateMasterdataCommand;
import de.metas.frontend_testing.masterdata.CreateMasterdataCommandSupportingServices;
import de.metas.frontend_testing.masterdata.JsonCreateMasterdataRequest;
import de.metas.frontend_testing.masterdata.JsonCreateMasterdataResponse;
import de.metas.frontend_testing.masterdata.pp_order.SetPPOrderDateStartScheduleCommand;
import de.metas.frontend_testing.masterdata.shipment.JsonGenerateShipmentsRequest;
import de.metas.frontend_testing.masterdata.shipment.JsonGenerateShipmentsResponse;
import de.metas.frontend_testing.masterdata.shipment.GenerateShipmentsCommand;
import de.metas.frontend_testing.masterdata.shipment.JsonReverseShipmentRequest;
import de.metas.frontend_testing.masterdata.shipment.JsonReverseShipmentResponse;
import de.metas.frontend_testing.masterdata.shipment.ReverseShipmentCommand;
import de.metas.frontend_testing.masterdata.sysconfig.JsonSetSysconfigsResponse;
import de.metas.frontend_testing.masterdata.sysconfig.JsonSysconfig;
import de.metas.frontend_testing.masterdata.sysconfig.PreviousSysconfigsCollector;
import de.metas.frontend_testing.masterdata.sysconfig.RestoreSysconfigsCommand;
import de.metas.frontend_testing.masterdata.sysconfig.SysconfigCommand;
import de.metas.frontend_testing.masterdata.sysconfig.SystemSysconfigCommand;
import de.metas.frontend_testing.process.JsonRunProcessRequest;
import de.metas.frontend_testing.process.RunProcessCommand;
import de.metas.frontend_testing.wfnode.JsonSetWFNodeFlagsRequest;
import de.metas.frontend_testing.wfnode.JsonSetWFNodeFlagsResponse;
import de.metas.frontend_testing.wfnode.SetWFNodeFlagsCommand;
import de.metas.frontend_testing.pickingslot.EmptyPickingSlotsCommand;
import de.metas.frontend_testing.pickingslot.JsonEmptyPickingSlotsRequest;
import de.metas.handlingunits.picking.slot.PickingSlotService;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.i18n.ILanguageBL;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.logging.LogManager;
import de.metas.organization.OrgId;
import de.metas.picking.api.PickingSlotId;
import de.metas.security.permissions2.PermissionNotGrantedException;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.web.MetasfreshRestAPIConstants;
import de.metas.util.web.security.UserAuthTokenFilterConfiguration;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.IAutoCloseable;
import org.compiere.util.Env;
import org.slf4j.Logger;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Masterdata is created AND updated through the one createMasterdata endpoint: to update an entity created earlier,
 * send its identifier again with the changed fields (see {@code CreateBPartnerCommand}).
 * Do not add per-entity update endpoints.
 */
@RequestMapping(FrontendTestingRestController.ENDPOINT)
@RestController
@Profile(Profiles.PROFILE_App)
@RequiredArgsConstructor
public class FrontendTestingRestController
{
	public static final String ENDPOINT = MetasfreshRestAPIConstants.ENDPOINT_API_V2 + "/frontendTesting";
	private static final String SYSCONFIG_Enabled = "frontend.testing";

	@NonNull private final Logger logger = LogManager.getLogger(FrontendTestingRestController.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);
	@NonNull private final IMsgBL msgBL = Services.get(IMsgBL.class);
	@NonNull private final ILanguageBL languageBL = Services.get(ILanguageBL.class);
	@NonNull private final UserAuthTokenFilterConfiguration userAuthTokenFilterConfiguration;
	@NonNull private final CreateMasterdataCommandSupportingServices services;
	@NonNull private final HUQRCodesService huQRCodesService;
	@NonNull private final PickingSlotService pickingSlotService;

	private boolean isEnabled()
	{
		return sysConfigBL.getBooleanValue(SYSCONFIG_Enabled, false);
	}

	private void assertEnabled()
	{
		if (!isEnabled())
		{
			throw new PermissionNotGrantedException(TranslatableStrings.constant("Frontend testing REST endpoints are disabled"));
		}
	}

	@PostConstruct
	public void postConstruct()
	{
		userAuthTokenFilterConfiguration.doNotAuthenticatePathsContaining(ENDPOINT);

		if (isEnabled())
		{
			logger.warn("\n"
					+ "\n************************************************************************************************************************"
					+ "\n Frontend testing REST endpoints are active and accessible without login!"
					+ "\n************************************************************************************************************************"
			);
		}
	}

	private <T> T callInContext(@NonNull final Supplier<T> callable)
	{
		assertEnabled();

		final Properties ctx = Env.copyCtx(Env.getCtx());
		Env.setLoggedUserId(ctx, UserId.SYSTEM);
		Env.setClientId(ctx, ClientId.METASFRESH);
		Env.setOrgId(ctx, OrgId.MAIN);

		try (final IAutoCloseable ignored = Env.switchContext(ctx))
		{
			return callable.get();
		}
	}

	@PostMapping
	public JsonCreateMasterdataResponse createMasterdata(@RequestBody final JsonCreateMasterdataRequest request)
	{
		return callInContext(
				() -> CreateMasterdataCommand.builder()
						.services(services)
						.request(request)
						.build().execute()
		);
	}

	@PostMapping("expect")
	public ResponseEntity<JsonExpectationsResponse> expect(@RequestBody @NonNull final JsonExpectations jsonExpectations)
	{
		// Run in the METASFRESH client/org context (mirroring createMasterdata above; callInContext
		// also performs the assertEnabled() check). The assertion
		// queries are client-scoped — e.g. AssertHUExpectationsCommand.assertShipped uses
		// addOnlyContextClientOrSystem() (AD_Client_ID IN (ctxClient, 0)). createMasterdata creates its
		// data under ClientId.METASFRESH; without switching into that same context here the request runs
		// as system (AD_Client_ID=0), so those reads (e.g. the packed-HU → sales-shipment-line lookup)
		// filter out the METASFRESH-client rows and return empty — making shipped:true assertions fail.
		return callInContext(() -> AssertExpectationsCommand.builder()
				.services(services.assertExpectationsCommandServices)
				.expectations(jsonExpectations)
				.build()
				.execute());
	}

	@PostMapping("describeHUs")
	public JsonDescribeHUsResponse describeHUs(@RequestBody @NonNull final JsonDescribeHUsRequest request)
	{
		return callInContext(() -> DescribeHUsCommand.builder()
				.request(request)
				.build()
				.execute());
	}

	/** Sets sysconfigs at their configuration level (see {@code SysconfigCommand}); the response tells how to restore them. */
	@PostMapping("setSysconfigs")
	public JsonSetSysconfigsResponse setSysconfigs(@RequestBody @NonNull final Map<String, String> sysconfigs)
	{
		return callInContext(() -> setSysconfigsAndReportPrevious(previous -> SysconfigCommand.builder()
				.sysconfigs(sysconfigs)
				.previousSysconfigsCollector(previous)
				.build()
				.execute()));
	}

	/** Sets sysconfigs at SYSTEM level (see {@code SystemSysconfigCommand}); the response tells how to restore them. */
	@PostMapping("setSystemSysconfigs")
	public JsonSetSysconfigsResponse setSystemSysconfigs(@RequestBody @NonNull final Map<String, String> systemSysconfigs)
	{
		return callInContext(() -> setSysconfigsAndReportPrevious(previous -> SystemSysconfigCommand.builder()
				.systemSysconfigs(systemSysconfigs)
				.previousSysconfigsCollector(previous)
				.build()
				.execute()));
	}

	/** On failure, the rows written so far are restored here, because the error response carries no previous values. */
	private static JsonSetSysconfigsResponse setSysconfigsAndReportPrevious(@NonNull final Consumer<PreviousSysconfigsCollector> writer)
	{
		final PreviousSysconfigsCollector previous = new PreviousSysconfigsCollector();
		previous.callAndRestoreOnFailure(() -> {
			writer.accept(previous);
			return null;
		});
		return JsonSetSysconfigsResponse.builder()
				.previousSysconfigs(previous.isEmpty() ? null : previous.toList())
				.build();
	}

	/** Restores the {@code previousSysconfigs} reported by {@code setSysconfigs}, {@code setSystemSysconfigs} or the masterdata endpoint, each to its own row. */
	@PostMapping("restoreSysconfigs")
	public void restoreSysconfigs(@RequestBody @NonNull final List<JsonSysconfig> sysconfigs)
	{
		callInContext(() -> {
			RestoreSysconfigsCommand.builder()
					.sysconfigs(sysconfigs)
					.build()
					.execute();
			return null;
		});
	}

	@PostMapping("emptyPickingSlots")
	public void emptyPickingSlots(@RequestBody @NonNull final JsonEmptyPickingSlotsRequest request)
	{
		callInContext(() -> {
			EmptyPickingSlotsCommand.builder()
					.pickingSlotService(pickingSlotService)
					.pickingSlotIds(request.getPickingSlotIds().stream().map(PickingSlotId::ofRepoId).collect(ImmutableSet.toImmutableSet()))
					.build()
					.execute();
			return null;
		});
	}

	@PostMapping("getHUQRCode")
	public JsonGetHUQRCodeResponse getHUQRCode(@RequestBody @NonNull final JsonGetHUQRCodeRequest request)
	{
		return callInContext(() -> GetHUQRCodeCommand.builder()
				.huQRCodesService(huQRCodesService)
				.request(request)
				.build()
				.execute());
	}

	/** Packs an existing TU onto an existing LU (HU-editor "Transform"); see {@link TUToExistingLUCommand}. */
	@PostMapping("tuToExistingLU")
	public JsonTUToExistingLUResponse tuToExistingLU(@RequestBody @NonNull final JsonTUToExistingLURequest request)
	{
		return callInContext(() -> TUToExistingLUCommand.builder()
				.request(request)
				.build()
				.execute());
	}

	@PostMapping("reverseShipment")
	public JsonReverseShipmentResponse reverseShipment(@RequestBody @NonNull final JsonReverseShipmentRequest request)
	{
		return callInContext(() -> ReverseShipmentCommand.builder()
				.request(request)
				.build()
				.execute());
	}

	@PostMapping("generateShipments")
	public JsonGenerateShipmentsResponse generateShipments(@RequestBody @NonNull final JsonGenerateShipmentsRequest request)
	{
		return callInContext(() -> GenerateShipmentsCommand.builder()
				.request(request)
				.build()
				.execute());
	}

	@PostMapping("serverDates")
	public JsonServerDatesResponse getServerDates()
	{
		final java.time.ZoneId zoneId = java.time.ZoneId.systemDefault();
		final java.time.LocalDate today = java.time.LocalDate.now(zoneId);
		return JsonServerDatesResponse.builder()
				.zoneId(zoneId.getId())
				.yesterdayNoon(today.minusDays(1).atTime(12, 0).atZone(zoneId).toInstant().toString())
				.todayNoon(today.atTime(12, 0).atZone(zoneId).toInstant().toString())
				.tomorrowNoon(today.plusDays(1).atTime(12, 0).atZone(zoneId).toInstant().toString())
				.build();
	}

	@PostMapping("runProcess")
	public void runProcess(@RequestBody @NonNull final JsonRunProcessRequest request)
	{
		callInContext(() -> {
			RunProcessCommand.builder()
					.request(request)
					.build()
					.execute();
			return null;
		});
	}

	@PostMapping("wfNode/flags")
	public JsonSetWFNodeFlagsResponse setWFNodeFlags(@RequestBody @NonNull final JsonSetWFNodeFlagsRequest request)
	{
		return callInContext(() -> SetWFNodeFlagsCommand.builder()
				.request(request)
				.build()
				.execute());
	}

	@PostMapping("ppOrder/dateStartSchedule")
	public void setPPOrderDateStartSchedule(@RequestBody @NonNull final SetPPOrderDateStartScheduleCommand.Request request)
	{
		callInContext(() -> {
			SetPPOrderDateStartScheduleCommand.builder()
					.request(request)
					.build()
					.execute();
			return null;
		});
	}

	@PostMapping("docOutboundLog/active")
	public void setDocOutboundLogActive(@RequestBody @NonNull final SetDocOutboundLogActiveCommand.Request request)
	{
		callInContext(() -> {
			SetDocOutboundLogActiveCommand.builder()
					.docOutboundDAO(docOutboundDAO)
					.request(request)
					.build()
					.execute();
			return null;
		});
	}

	@PostMapping("adMessage/format")
	public FormatADMessageCommand.Response formatADMessage(@RequestBody @NonNull final FormatADMessageCommand.Request request)
	{
		return callInContext(() -> FormatADMessageCommand.builder()
				.msgBL(msgBL)
				.languageBL(languageBL)
				.request(request)
				.build()
				.execute());
	}

	@PostMapping("acctSchema/costingMethod")
	public JsonSetAcctSchemaCostingMethodResponse setAcctSchemaCostingMethod(@RequestBody @NonNull final JsonSetAcctSchemaCostingMethodRequest request)
	{
		return callInContext(() -> {
			final AcctSchemaId acctSchemaId = Services.get(IAcctSchemaDAO.class).getByClientAndOrg(ClientId.METASFRESH, OrgId.MAIN).getId();
			final SetAcctSchemaCostingMethodCommand.Result result = SetAcctSchemaCostingMethodCommand.builder()
					.acctSchemaId(acctSchemaId)
					.costingMethod(request.getCostingMethod())
					.deactivateCostElementIds(request.getDeactivateCostElementIds())
					.build()
					.execute();
			return new JsonSetAcctSchemaCostingMethodResponse(result.getPreviousCostingMethod(), result.getActivatedCostElementIds());
		});
	}

	@lombok.Value
	@lombok.extern.jackson.Jacksonized
	@lombok.Builder
	public static class JsonSetAcctSchemaCostingMethodRequest
	{
		/** {@code C_AcctSchema.CostingMethod} code, e.g. {@code M} (MovingAverageInvoice) */
		@NonNull String costingMethod;
		/** cost elements to deactivate again: the {@code activatedCostElementIds} of the call being undone */
		@javax.annotation.Nullable java.util.List<Integer> deactivateCostElementIds;
	}

	@lombok.Value
	public static class JsonSetAcctSchemaCostingMethodResponse
	{
		/** the code before the change, to restore it */
		String previousCostingMethod;
		/** the cost elements this call switched from inactive to active; hand them back to restore */
		java.util.List<Integer> activatedCostElementIds;
	}
}
