package de.metas.frontend_testing.masterdata.role;

import com.google.common.collect.ImmutableList;
import de.metas.adempiere.model.I_AD_Role;
import de.metas.common.util.time.SystemTime;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.mobile.application.repository.MobileApplicationInfoRepository;
import de.metas.organization.OrgId;
import de.metas.security.IRoleDAO;
import de.metas.security.IUserRolePermissions;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.security.RoleId;
import de.metas.security.permissions.Access;
import de.metas.security.permissions.OrgResource;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.AbstractModelInterceptor;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.modelvalidator.IModelValidationEngine;
import org.adempiere.ad.modelvalidator.ModelChangeType;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Client;
import org.compiere.model.I_AD_ClientInfo;
import org.compiere.model.I_AD_Org;
import org.compiere.model.X_AD_Role;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins that a created role offers exactly one organisation at login, no matter how many organisations the DB has:
 * the role includes the WebUI role by default, and that one has access to all organisations.
 */
public class CreateRoleCommandLoginOrganisationTest
{
	private static final OrgId OTHER_ORG_ID = OrgId.ofRepoId(1000001);
	private static final UserId CREATOR_USER_ID = UserId.ofRepoId(1000002);

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setClientId(Env.getCtx(), MasterdataContext.CLIENT_ID);
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);

		createClient();
		createOrg(MasterdataContext.ORG_ID);
		createOrg(OTHER_ORG_ID);
		createWebUIRole();
	}

	@Test
	public void defaultIncludedRoles_onlyMainOrganisationAtLogin()
	{
		final IUserRolePermissions permissions = createRoleAndGetPermissions(JsonCreateRoleRequest.builder().build());

		assertThat(permissions.getLoginOrgs()).extracting(OrgResource::getOrgId).containsExactly(MasterdataContext.ORG_ID);

		// Only the login is limited; the access to the records of the other organisations still comes with the WebUI role.
		assertThat(permissions.getOrgAccess(null, Access.READ).contains(OTHER_ORG_ID)).isTrue();
	}

	@Test
	public void noIncludedRoles_mainOrganisationAtLogin()
	{
		final IUserRolePermissions permissions = createRoleAndGetPermissions(JsonCreateRoleRequest.builder().includedRoles(ImmutableList.of()).build());

		assertThat(permissions.getLoginOrgs()).extracting(OrgResource::getOrgId).containsExactly(MasterdataContext.ORG_ID);
	}

	/** Otherwise the specs that log in as the shared user {@code metasfresh} and take the first role would get this one. */
	@Test
	public void notAssignedToAnyUser()
	{
		assignNewRolesAutomatically();

		final RoleId roleId = createRole(JsonCreateRoleRequest.builder().build());

		assertThat(Services.get(IRoleDAO.class).retrieveUserIdsForRoleId(roleId)).isEmpty();
	}

	/** The part of {@link de.metas.security.model.interceptor.AD_Role} which matters here; the rest of it needs DB functions. */
	private static void assignNewRolesAutomatically()
	{
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new AbstractModelInterceptor()
		{
			@Override
			protected void onInit(final IModelValidationEngine engine, final I_AD_Client client)
			{
				engine.addModelChange(I_AD_Role.Table_Name, this);
			}

			@Override
			public void onModelChange(final Object model, final ModelChangeType changeType)
			{
				if (changeType.isNew() && changeType.isAfter())
				{
					final I_AD_Role role = InterfaceWrapperHelper.create(model, I_AD_Role.class);
					final RoleId roleId = RoleId.ofRepoId(role.getAD_Role_ID());
					Services.get(IRoleDAO.class).createUserRoleAssignmentIfMissing(UserId.METASFRESH, roleId);
					Services.get(IRoleDAO.class).createUserRoleAssignmentIfMissing(CREATOR_USER_ID, roleId);
				}
			}
		});
	}

	private static RoleId createRole(final JsonCreateRoleRequest request)
	{
		return CreateRoleCommand.builder()
				.context(new MasterdataContext())
				.request(request)
				.identifier(Identifier.ofString("role1"))
				.mobileApplicationInfoRepository(new MobileApplicationInfoRepository())
				.build()
				.execute()
				.getRoleId();
	}

	private static IUserRolePermissions createRoleAndGetPermissions(final JsonCreateRoleRequest request)
	{
		final RoleId roleId = createRole(request);

		// The in-memory DB applies no column defaults, but the role cannot be read without this one.
		final I_AD_Role role = InterfaceWrapperHelper.load(roleId, I_AD_Role.class);
		role.setPreferenceType(X_AD_Role.PREFERENCETYPE_Client);
		InterfaceWrapperHelper.saveRecord(role);

		return Services.get(IUserRolePermissionsDAO.class)
				.getUserRolePermissions(roleId, UserId.METASFRESH, MasterdataContext.CLIENT_ID, SystemTime.asLocalDate());
	}

	private static void createClient()
	{
		final I_AD_Client client = InterfaceWrapperHelper.newInstance(I_AD_Client.class);
		InterfaceWrapperHelper.setValue(client, I_AD_Client.COLUMNNAME_AD_Client_ID, MasterdataContext.CLIENT_ID.getRepoId());
		client.setName("client");
		InterfaceWrapperHelper.saveRecord(client);

		final I_AD_ClientInfo clientInfo = InterfaceWrapperHelper.newInstance(I_AD_ClientInfo.class);
		InterfaceWrapperHelper.setValue(clientInfo, I_AD_ClientInfo.COLUMNNAME_AD_Client_ID, MasterdataContext.CLIENT_ID.getRepoId());
		InterfaceWrapperHelper.saveRecord(clientInfo);
	}

	private static void createOrg(final OrgId orgId)
	{
		final I_AD_Org org = InterfaceWrapperHelper.newInstance(I_AD_Org.class);
		org.setAD_Org_ID(orgId.getRepoId());
		org.setValue("org" + orgId.getRepoId());
		org.setName("org" + orgId.getRepoId());
		InterfaceWrapperHelper.saveRecord(org);
	}

	/** Like the real one, see migration script {@code 5456600_sys_gh966_WebUIDefaultRole.sql}: access to all organisations, login to the main one only. */
	private static void createWebUIRole()
	{
		final I_AD_Role role = InterfaceWrapperHelper.newInstance(I_AD_Role.class);
		role.setAD_Role_ID(RoleId.WEBUI.getRepoId());
		role.setName("WebUI");
		role.setUserLevel(X_AD_Role.USERLEVEL_ClientPlusOrganization);
		role.setPreferenceType(X_AD_Role.PREFERENCETYPE_Client);
		role.setIsAccessAllOrgs(true);
		role.setIsOrgLoginMandatory(true);
		role.setLogin_Org_ID(MasterdataContext.ORG_ID.getRepoId());
		InterfaceWrapperHelper.saveRecord(role);
	}
}
