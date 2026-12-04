package de.metas.security.mobile_application;

import de.metas.cache.CacheMgt;
import de.metas.event.log.EventLogService;
import de.metas.event.log.EventLogsRepository;
import de.metas.mobile.application.MobileApplicationActionId;
import de.metas.mobile.application.MobileApplicationRepoId;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.security.RoleId;
import de.metas.security.model.interceptor.SecurityMainInterceptor;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Client;
import org.compiere.model.I_AD_ClientInfo;
import org.compiere.model.I_AD_Role;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_Mobile_Application;
import org.compiere.model.I_Mobile_Application_Access;
import org.compiere.model.I_Mobile_Application_Action;
import org.compiere.model.I_Mobile_Application_Action_Access;
import org.compiere.model.X_AD_Role;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A grant saved in the Role window (table {@code Mobile_Application_Action_Access}) must reach a role whose mobile
 * application permissions were already read: the table is a role dependent table, and the permissions cache of
 * {@link MobileApplicationPermissionsRepository} is reset together with it.
 */
class MobileApplicationPermissionsCacheTest
{
	private I_Mobile_Application application;
	private I_Mobile_Application_Action action;
	private I_AD_Role role;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		// the role's permissions are built with the client record
		final I_AD_Client client = InterfaceWrapperHelper.newInstance(I_AD_Client.class);
		client.setName("client");
		InterfaceWrapperHelper.saveRecord(client);
		final I_AD_ClientInfo clientInfo = InterfaceWrapperHelper.newInstance(I_AD_ClientInfo.class);
		InterfaceWrapperHelper.setValue(clientInfo, I_AD_ClientInfo.COLUMNNAME_AD_Client_ID, client.getAD_Client_ID());
		InterfaceWrapperHelper.saveRecord(clientInfo);
		Env.setClientId(Env.getCtx(), ClientId.ofRepoId(client.getAD_Client_ID()));
		Env.setOrgId(Env.getCtx(), AdempiereTestHelper.createOrgWithTimeZone());

		final I_AD_User user = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		user.setName("user");
		InterfaceWrapperHelper.saveRecord(user);
		Env.setLoggedUserId(Env.getCtx(), UserId.ofRepoId(user.getAD_User_ID())); // the role's UpdatedBy

		application = InterfaceWrapperHelper.newInstance(I_Mobile_Application.class);
		application.setValue("picking");
		application.setName("Picking");
		InterfaceWrapperHelper.saveRecord(application);

		action = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Action.class);
		action.setMobile_Application_ID(application.getMobile_Application_ID());
		action.setInternalName("unpickItem");
		InterfaceWrapperHelper.saveRecord(action);

		// a role with access to the application, but without allow-all-actions and without any action grant
		role = InterfaceWrapperHelper.newInstance(I_AD_Role.class);
		role.setName("role");
		role.setUserLevel(X_AD_Role.USERLEVEL_Organization);
		role.setPreferenceType(X_AD_Role.PREFERENCETYPE_Organization);
		InterfaceWrapperHelper.saveRecord(role);
		final I_Mobile_Application_Access access = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Access.class);
		access.setAD_Role_ID(role.getAD_Role_ID());
		access.setMobile_Application_ID(application.getMobile_Application_ID());
		access.setIsAllowAllActions(false);
		InterfaceWrapperHelper.saveRecord(access);
	}

	private RoleId roleId()
	{
		return RoleId.ofRepoId(role.getAD_Role_ID());
	}

	private MobileApplicationRepoId applicationId()
	{
		return MobileApplicationRepoId.ofRepoId(application.getMobile_Application_ID());
	}

	private MobileApplicationActionId actionId()
	{
		return MobileApplicationActionId.ofRepoId(action.getMobile_Application_Action_ID());
	}

	private I_Mobile_Application_Action_Access saveGrant()
	{
		final I_Mobile_Application_Action_Access grant = InterfaceWrapperHelper.newInstance(I_Mobile_Application_Action_Access.class);
		grant.setAD_Role_ID(role.getAD_Role_ID());
		grant.setMobile_Application_ID(application.getMobile_Application_ID());
		grant.setMobile_Application_Action_ID(action.getMobile_Application_Action_ID());
		InterfaceWrapperHelper.saveRecord(grant);
		return grant;
	}

	/** the role's mobile application permissions as a logged-in role gets them: through the permissions DAO */
	private boolean loggedInRoleMayUseAction()
	{
		Env.setLoggedRoleId(Env.getCtx(), roleId());
		return Env.getUserRolePermissions()
				.getMobileApplicationPermissions()
				.isAllowAction(applicationId(), actionId());
	}

	private void registerPermissionsCacheResetInterceptor()
	{
		SpringContextHolder.registerJUnitBean(new EventLogService(new EventLogsRepository()));
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new SecurityMainInterceptor());
	}

	@Test
	void actionGrantSavedAfterFirstRead_isVisibleAfterTableCacheReset()
	{
		final MobileApplicationPermissionsRepository repository = new MobileApplicationPermissionsRepository();

		assertThat(repository.getMobileApplicationPermissions(roleId()).isAllowAction(applicationId(), actionId())).isFalse();

		saveGrant();
		CacheMgt.get().reset(I_Mobile_Application_Action_Access.Table_Name);

		assertThat(repository.getMobileApplicationPermissions(roleId()).isAllowAction(applicationId(), actionId())).isTrue();
	}

	@Test
	void roleDependentTableNames_containMobileApplicationActionAccess()
	{
		assertThat(Services.get(IUserRolePermissionsDAO.class).getRoleDependentTableNames())
				.contains(I_Mobile_Application_Action_Access.Table_Name);
	}

	@Test
	void actionGrantSavedThroughTheInterceptor_reachesTheLoggedInRole()
	{
		registerPermissionsCacheResetInterceptor();

		assertThat(loggedInRoleMayUseAction()).isFalse(); // cached now

		saveGrant(); // as the Role window does; no manual cache reset

		assertThat(loggedInRoleMayUseAction()).isTrue();
	}

	@Test
	void actionGrantDeletedThroughTheInterceptor_isRevokedForTheLoggedInRole()
	{
		registerPermissionsCacheResetInterceptor();
		final I_Mobile_Application_Action_Access grant = saveGrant();

		assertThat(loggedInRoleMayUseAction()).isTrue(); // cached now

		InterfaceWrapperHelper.delete(grant);

		assertThat(loggedInRoleMayUseAction()).isFalse();
	}
}
