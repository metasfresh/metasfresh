package de.metas.frontend_testing.masterdata.role;

import de.metas.adempiere.model.I_AD_Role;
import de.metas.organization.OrgId;
import de.metas.security.RoleId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_AD_User_Roles;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Persists what a test role needs beyond {@link de.metas.security.IRoleDAO}.
 */
class RoleMasterdataRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	void setLoginOrg(@NonNull final RoleId roleId, @NonNull final OrgId loginOrgId)
	{
		final I_AD_Role role = load(roleId, I_AD_Role.class);
		role.setLogin_Org_ID(loginOrgId.getRepoId());
		saveRecord(role);
	}

	void deleteUserAssignments(@NonNull final RoleId roleId)
	{
		queryBL.createQueryBuilder(I_AD_User_Roles.class)
				.addEqualsFilter(I_AD_User_Roles.COLUMNNAME_AD_Role_ID, roleId)
				.create()
				.delete();
	}
}
