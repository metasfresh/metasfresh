package de.metas.picking.rest_api;

import de.metas.JsonObjectMapperHolder;
import de.metas.handlingunits.picking.job.massprinting.MassPrintingService;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.rest_api.HandlingUnitsService;
import de.metas.mobile.application.MobileApplicationRepoId;
import de.metas.mobile.application.repository.MobileApplicationInfoRepository;
import de.metas.mobile.application.service.MobileApplicationService;
import de.metas.picking.rest_api.json.JsonPickingEventsList;
import de.metas.picking.rest_api.json.JsonPickingStepEvent;
import de.metas.picking.rest_api.json.JsonUnpickResolveRequest;
import de.metas.picking.workflow.handlers.PickingMobileApplication;
import de.metas.security.RoleId;
import de.metas.user.UserId;
import de.metas.workflow.rest_api.controller.v2.WorkflowRestController;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.compiere.model.I_AD_Role;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_Mobile_Application;
import org.compiere.model.I_Mobile_Application_Access;
import org.compiere.model.I_Mobile_Application_Action;
import org.compiere.model.I_Mobile_Application_Action_Access;
import org.compiere.model.X_AD_Role;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The calls of the "Unpack item" flow (resolve the scanned code; a step event carrying {@code unpickProductId} / {@code unpickQty})
 * are open only to a role whose access to the picking application includes the action {@code unpickItem}
 * (granted explicitly, or by "allow all actions"). The logged-in role is the real in-memory role, built from
 * {@code Mobile_Application_Access} / {@code Mobile_Application_Action_Access} records.
 */
class PickingRestControllerUnpickItemAccessTest
{
	private static final String EVENT_HEAD = "{\"wfProcessId\":\"picking-1\",\"wfActivityId\":\"a\",\"pickingLineId\":\"l\",\"pickingStepId\":\"s\",";
	private static final String UNPICK_ITEM_EVENT = EVENT_HEAD + "\"type\":\"UNPICK\",\"huQRCode\":\"qr\",\"unpickProductId\":\"1000001\",\"unpickQty\":2}";
	private static final String PICK_EVENT = EVENT_HEAD + "\"type\":\"PICK\",\"huQRCode\":\"qr\",\"qtyPicked\":1}";
	private static final String STEP_UNPICK_EVENT = EVENT_HEAD + "\"type\":\"UNPICK\",\"huQRCode\":\"qr\"}";
	private static final String ONLY_UNPICK_QTY_EVENT = EVENT_HEAD + "\"type\":\"UNPICK\",\"huQRCode\":\"qr\",\"unpickQty\":2}";
	private static final String ONLY_UNPICK_PRODUCT_ID_EVENT = EVENT_HEAD + "\"type\":\"UNPICK\",\"huQRCode\":\"qr\",\"unpickProductId\":\"1000001\"}";
	private static final String RESOLVE_REQUEST = "{\"wfProcessId\":\"picking-1\",\"scannedCode\":\"code\"}";

	private PickingMobileApplication pickingMobileApplication;
	private PickingRestController controller;
	private I_Mobile_Application application;
	private I_Mobile_Application_Action unpickItemAction;
	private int roleCounter = 0;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		// the role's permissions are built with the client record
		AdempiereTestHelper.setupContext_AD_Client_IfNotSet();
		AdempiereTestHelper.createClientInfo();
		Env.setOrgId(Env.getCtx(), AdempiereTestHelper.createOrgWithTimeZone());

		application = InterfaceWrapperHelper.newInstance(I_Mobile_Application.class);
		application.setValue(PickingMobileApplication.APPLICATION_ID.getAsString());
		application.setName("Picking");
		InterfaceWrapperHelper.saveRecord(application);
		unpickItemAction = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Action.class);
		unpickItemAction.setMobile_Application_ID(application.getMobile_Application_ID());
		unpickItemAction.setInternalName(PickingAction.UnpickItem.getInternalName());
		InterfaceWrapperHelper.saveRecord(unpickItemAction);

		pickingMobileApplication = mock(PickingMobileApplication.class);
		controller = new PickingRestController(
				new MobileApplicationService(new MobileApplicationInfoRepository(), Optional.empty()),
				pickingMobileApplication,
				mock(WorkflowRestController.class),
				mock(HandlingUnitsService.class),
				mock(HUQRCodesService.class),
				mock(MassPrintingService.class));
	}

	private void loginWithPickingAccess(final boolean allowAllActions, @Nullable final I_Mobile_Application_Action grantedAction)
	{
		final I_AD_User user = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		user.setName("user" + (roleCounter + 1));
		InterfaceWrapperHelper.saveRecord(user);
		Env.setLoggedUserId(Env.getCtx(), UserId.ofRepoId(user.getAD_User_ID())); // the role's UpdatedBy

		final I_AD_Role role = InterfaceWrapperHelper.newInstance(I_AD_Role.class);
		role.setName("role" + (++roleCounter));
		role.setUserLevel(X_AD_Role.USERLEVEL_Organization);
		role.setPreferenceType(X_AD_Role.PREFERENCETYPE_Organization);
		InterfaceWrapperHelper.saveRecord(role);
		final I_Mobile_Application_Access access = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Access.class);
		access.setAD_Role_ID(role.getAD_Role_ID());
		access.setMobile_Application_ID(application.getMobile_Application_ID());
		access.setIsAllowAllActions(allowAllActions);
		InterfaceWrapperHelper.saveRecord(access);
		if (grantedAction != null)
		{
			final I_Mobile_Application_Action_Access actionAccess = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Action_Access.class);
			actionAccess.setAD_Role_ID(role.getAD_Role_ID());
			actionAccess.setMobile_Application_ID(application.getMobile_Application_ID());
			actionAccess.setMobile_Application_Action_ID(grantedAction.getMobile_Application_Action_ID());
			InterfaceWrapperHelper.saveRecord(actionAccess);
		}

		Env.setLoggedRoleId(Env.getCtx(), RoleId.ofRepoId(role.getAD_Role_ID()));

		// application access holds, so a refusal can only come from the action check
		assertThat(Env.getUserRolePermissions().getMobileApplicationPermissions()
				.isAllowAccess(MobileApplicationRepoId.ofRepoId(application.getMobile_Application_ID()))).isTrue();
	}

	private static JsonPickingStepEvent event(final String json) throws IOException
	{
		return JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(json, JsonPickingStepEvent.class);
	}

	private static JsonPickingEventsList eventsList(final String... eventJsons) throws IOException
	{
		return JsonObjectMapperHolder.sharedJsonObjectMapper().readValue("{\"events\":[" + String.join(",", eventJsons) + "]}", JsonPickingEventsList.class);
	}

	private static JsonUnpickResolveRequest resolveRequest() throws IOException
	{
		return JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(RESOLVE_REQUEST, JsonUnpickResolveRequest.class);
	}

	private static void assertAccessDenied(final ThrowingCallable call)
	{
		assertThatThrownBy(call)
				.isInstanceOf(AdempiereException.class)
				.hasMessage("Access denied");
	}

	/** the migration, the mobile frontend and the e2e spec use this literal */
	@Test
	void unpickItemAction_internalName_isUnpickItem()
	{
		assertThat(PickingAction.UnpickItem.getInternalName()).isEqualTo("unpickItem");
	}

	@Nested
	class ResolveUnpick
	{
		@Test
		void withoutGrant_refused() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonUnpickResolveRequest request = resolveRequest();

			assertAccessDenied(() -> controller.resolveUnpick(request));
			verify(pickingMobileApplication, never()).resolveUnpick(any(), any(), any());
		}

		@Test
		void granted_passes() throws IOException
		{
			loginWithPickingAccess(false, unpickItemAction);
			final JsonUnpickResolveRequest request = resolveRequest();

			controller.resolveUnpick(request);

			verify(pickingMobileApplication, times(1)).resolveUnpick(any(), any(), any());
		}

		@Test
		void allowAll_passes() throws IOException
		{
			loginWithPickingAccess(true, null);
			final JsonUnpickResolveRequest request = resolveRequest();

			controller.resolveUnpick(request);

			verify(pickingMobileApplication, times(1)).resolveUnpick(any(), any(), any());
		}
	}

	@Nested
	class PostEvent
	{
		@Test
		void unpickItemEvent_withoutGrant_refused() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingStepEvent event = event(UNPICK_ITEM_EVENT);

			assertAccessDenied(() -> controller.postEvent(event));
			verify(pickingMobileApplication, never()).processStepEvent(any(), any());
		}

		@Test
		void eventWithOnlyUnpickQty_withoutGrant_refused() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingStepEvent event = event(ONLY_UNPICK_QTY_EVENT);

			assertAccessDenied(() -> controller.postEvent(event));
			verify(pickingMobileApplication, never()).processStepEvent(any(), any());
		}

		@Test
		void eventWithOnlyUnpickProductId_withoutGrant_refused() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingStepEvent event = event(ONLY_UNPICK_PRODUCT_ID_EVENT);

			assertAccessDenied(() -> controller.postEvent(event));
			verify(pickingMobileApplication, never()).processStepEvent(any(), any());
		}

		@Test
		void pickEvent_withoutGrant_passes() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingStepEvent event = event(PICK_EVENT);

			controller.postEvent(event);

			verify(pickingMobileApplication, times(1)).processStepEvent(any(), any());
		}

		@Test
		void stepUnpickEvent_withoutGrant_passes() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingStepEvent event = event(STEP_UNPICK_EVENT);

			controller.postEvent(event);

			verify(pickingMobileApplication, times(1)).processStepEvent(any(), any());
		}

		@Test
		void unpickItemEvent_granted_passes() throws IOException
		{
			loginWithPickingAccess(false, unpickItemAction);
			final JsonPickingStepEvent event = event(UNPICK_ITEM_EVENT);

			controller.postEvent(event);

			verify(pickingMobileApplication, times(1)).processStepEvent(any(), any());
		}

		@Test
		void unpickItemEvent_allowAll_passes() throws IOException
		{
			loginWithPickingAccess(true, null);
			final JsonPickingStepEvent event = event(UNPICK_ITEM_EVENT);

			controller.postEvent(event);

			verify(pickingMobileApplication, times(1)).processStepEvent(any(), any());
		}
	}

	@Nested
	class PostEvents
	{
		@Test
		void listWithOneUnpickItemEvent_withoutGrant_refused() throws IOException
		{
			loginWithPickingAccess(false, null);
			final JsonPickingEventsList events = eventsList(PICK_EVENT, UNPICK_ITEM_EVENT);

			assertAccessDenied(() -> controller.postEvents(events));
			verify(pickingMobileApplication, never()).processStepEvents(any(), any());
		}

		@Test
		void listWithOneUnpickItemEvent_granted_passes() throws IOException
		{
			loginWithPickingAccess(false, unpickItemAction);
			final JsonPickingEventsList events = eventsList(PICK_EVENT, UNPICK_ITEM_EVENT);

			controller.postEvents(events);

			verify(pickingMobileApplication, times(1)).processStepEvents(any(), any());
		}

		@Test
		void listWithOneUnpickItemEvent_allowAll_passes() throws IOException
		{
			loginWithPickingAccess(true, null);
			final JsonPickingEventsList events = eventsList(PICK_EVENT, UNPICK_ITEM_EVENT);

			controller.postEvents(events);

			verify(pickingMobileApplication, times(1)).processStepEvents(any(), any());
		}
	}
}
