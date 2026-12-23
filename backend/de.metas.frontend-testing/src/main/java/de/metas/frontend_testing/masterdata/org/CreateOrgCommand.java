package de.metas.frontend_testing.masterdata.org;

import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_AD_Org;

/**
 * Creates one per-run {@link I_AD_Org} (name/value uniquified, so runs on a shared DB never collide) that no role is explicitly granted:
 * only roles with access to all organisations see it.
 */
@Builder
public class CreateOrgCommand
{
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IUserRolePermissionsDAO userRolePermissionsDAO = Services.get(IUserRolePermissionsDAO.class);

	@NonNull private final MasterdataContext context;
	@NonNull private final JsonCreateOrgRequest request;
	@NonNull private final Identifier identifier;

	public JsonCreateOrgResponse execute()
	{
		// One transaction, so that the role grants which saving the organisation creates never become visible to a login.
		final OrgId orgId = trxManager.callInThreadInheritedTrx(this::createOrgWithoutRoleAccess);
		context.putIdentifier(identifier, orgId);

		return JsonCreateOrgResponse.builder().id(orgId).build();
	}

	private OrgId createOrgWithoutRoleAccess()
	{
		final OrgId orgId = createOrg();
		removeRoleAccess(orgId);
		return orgId;
	}

	private OrgId createOrg()
	{
		final String requestName = StringUtils.trimBlankToNull(request.getName());
		final String value = requestName != null
				? Identifier.ofString(requestName).toUniqueString()
				: identifier.toUniqueString();

		final I_AD_Org record = InterfaceWrapperHelper.newInstance(I_AD_Org.class);
		record.setIsActive(true);
		record.setValue(value);
		record.setName(value);
		orgDAO.save(record);

		return OrgId.ofRepoId(record.getAD_Org_ID());
	}

	/**
	 * Saving an organisation grants it to every automatically maintained role (see {@link de.metas.security.model.interceptor.AD_Org}).
	 * A user of such a role with a single organisation would then have to choose one at login, in every other spec on the same DB.
	 */
	private void removeRoleAccess(@NonNull final OrgId orgId)
	{
		userRolePermissionsDAO.retrieveRoleOrgAccessRecordsForOrg(orgId)
				.forEach(InterfaceWrapperHelper::delete);
	}
}
