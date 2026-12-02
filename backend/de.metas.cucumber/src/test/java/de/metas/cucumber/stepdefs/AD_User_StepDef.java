/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.cucumber.stepdefs;

import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.security.IRoleDAO;
import de.metas.security.RoleId;
import de.metas.user.UserId;
import de.metas.user.api.IUserDAO;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_AD_User_Roles;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.procurement.base.model.I_AD_User.COLUMNNAME_IsMFProcurementUser;
import static de.metas.procurement.base.model.I_AD_User.COLUMNNAME_ProcurementPassword;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_AD_User.COLUMNNAME_AD_Language;
import static org.compiere.model.I_AD_User.COLUMNNAME_AD_User_ID;
import static org.compiere.model.I_AD_User.COLUMNNAME_C_BPartner_ID;
import static org.compiere.model.I_AD_User.COLUMNNAME_C_BPartner_Location_ID;
import static org.compiere.model.I_AD_User.COLUMNNAME_EMail;
import static org.compiere.model.I_AD_User.COLUMNNAME_IsActive;
import static org.compiere.model.I_AD_User.COLUMNNAME_IsBillToContact_Default;
import static org.compiere.model.I_AD_User.COLUMNNAME_Login;
import static org.compiere.model.I_AD_User.COLUMNNAME_Name;
import static org.compiere.model.I_AD_User.COLUMNNAME_NotificationType;
import static org.compiere.model.I_AD_User.COLUMNNAME_Password;
import static org.compiere.model.I_AD_User.COLUMNNAME_Phone;

@RequiredArgsConstructor
public class AD_User_StepDef
{
	private final IUserDAO userDAO = Services.get(IUserDAO.class);
	private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private final TestContext restTestContext;

	private final AD_User_StepDefData userTable;
	private final C_BPartner_StepDefData bpartnerTable;
	private final C_BPartner_Location_StepDefData bpartnerLocationTable;

	/**
	 * Creates (or re-uses an active user with the same e-mail) AD_User records.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>AD_User_ID</b> — (required, identifier) alias registered in AD_User_StepDefData<br>
	 * <b>Name</b>, <b>EMail</b>, <b>Login</b>, <b>Password</b>, <b>Phone</b>, <b>AD_Language</b>, <b>NotificationType</b> — (optional)<br>
	 * <b>C_BPartner_ID</b> / <b>C_BPartner_Location_ID</b> — (optional, identifier-ref)<br>
	 * <b>IsActive</b> — (optional) true/false — creates the contact inactive when false<br>
	 * <b>IsDefaultContact</b>, <b>IsBillToContact_Default</b>, <b>IsInvoiceEmailEnabled</b>, <b>IsMFProcurementUser</b>, <b>ProcurementPassword</b>, <b>AD_Role_ID</b> — (optional)
	 * @cucumber.depends StepDefData: C_BPartner_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example <pre>
	 * Given metasfresh contains AD_Users:
	 *   | AD_User_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | EMail                   | IsActive |
	 *   | contactA_inactive     | customer                 | customerLocation                  | contactA@contact.test   | N        |
	 * </pre>
	 */
	@Given("metasfresh contains AD_Users:")
	public void metasfresh_contains_ad_users(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_AD_User_ID)
				.forEach(this::createUser);
	}

	@And("load AD_User:")
	public void load_ad_user(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> tableRow : dataTable.asMaps())
		{
			final String login = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_Login);

			final I_AD_User userRecord = queryBL.createQueryBuilder(I_AD_User.class)
					.addEqualsFilter(COLUMNNAME_Login, login)
					.create()
					.firstOnlyNotNull(I_AD_User.class);

			final String userIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_AD_User_ID + "." + TABLECOLUMN_IDENTIFIER);
			userTable.put(userIdentifier, userRecord);
		}
	}

	/**
	 * Updates an AD_User that was registered earlier in the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>AD_User_ID</b> — (required, identifier-ref) alias from AD_User_StepDefData<br>
	 * <b>EMail</b> — (optional) new e-mail<br>
	 * <b>Phone</b> — (optional) new phone<br>
	 * <b>IsActive</b> — (optional) true/false — (de)activates the contact<br>
	 * @cucumber.depends StepDefData: AD_User_StepDefData
	 * @cucumber.example <pre>
	 * And update AD_User:
	 *   | AD_User_ID.Identifier | OPT.EMail                 | OPT.IsActive |
	 *   | contactA              | contactA_new@contact.test | false        |
	 * </pre>
	 */
	@And("update AD_User:")
	public void update_ad_user(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier userIdentifier = row.getAsIdentifier(COLUMNNAME_AD_User_ID);
			final I_AD_User user = userTable.get(userIdentifier);
			assertThat(user).isNotNull();

			row.getAsOptionalString(COLUMNNAME_EMail)
					.filter(Check::isNotBlank)
					.ifPresent(user::setEMail);

			row.getAsOptionalString(COLUMNNAME_Phone)
					.filter(Check::isNotBlank)
					.ifPresent(user::setPhone);

			row.getAsOptionalBoolean(COLUMNNAME_IsActive)
					.ifPresent(user::setIsActive);

			InterfaceWrapperHelper.saveRecord(user);
			userTable.putOrReplace(userIdentifier, user);
		});
	}

	private void createUser(@NonNull final DataTableRow tableRow)
	{
		final ValueAndName valueAndName = tableRow.suggestValueAndName();
		final String email = tableRow.getAsOptionalString(COLUMNNAME_EMail).orElse(null);

		final I_AD_User userRecord = retrieveOrCreateUserRecord(email, valueAndName);

		if (InterfaceWrapperHelper.isNew(userRecord))
		{
			tableRow.getAsOptionalInt(COLUMNNAME_AD_User_ID).ifPresent(userRecord::setAD_User_ID);
		}

		userRecord.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		userRecord.setName(valueAndName.getName());
		userRecord.setEMail(email);

		tableRow.getAsOptionalString(COLUMNNAME_Password).ifPresent(userRecord::setPassword);
		tableRow.getAsOptionalString(COLUMNNAME_AD_Language).ifPresent(userRecord::setAD_Language);
		tableRow.getAsOptionalBoolean(COLUMNNAME_IsMFProcurementUser).ifPresent(b -> {
			final de.metas.procurement.base.model.I_AD_User procurementUserRecord = InterfaceWrapperHelper.create(userRecord, de.metas.procurement.base.model.I_AD_User.class);
			procurementUserRecord.setIsMFProcurementUser(b);
		});
		tableRow.getAsOptionalString(COLUMNNAME_ProcurementPassword).ifPresent(pwd -> {
			final de.metas.procurement.base.model.I_AD_User procurementUserRecord = InterfaceWrapperHelper.create(userRecord, de.metas.procurement.base.model.I_AD_User.class);
			procurementUserRecord.setProcurementPassword(pwd);
		});

		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.map(bpartnerTable::get)
				.ifPresent(bp -> userRecord.setC_BPartner_ID(bp.getC_BPartner_ID()));

		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.map(bpartnerLocationTable::get)
				.ifPresent(loc -> userRecord.setC_BPartner_Location_ID(loc.getC_BPartner_Location_ID()));

		tableRow.getAsOptionalString(I_AD_User.COLUMNNAME_Phone).ifPresent(userRecord::setPhone);
		tableRow.getAsOptionalString(COLUMNNAME_Login).ifPresent(userRecord::setLogin);
		tableRow.getAsOptionalBoolean(COLUMNNAME_IsBillToContact_Default)
				.ifPresent(userRecord::setIsBillToContact_Default);
		tableRow.getAsOptionalBoolean(I_AD_User.COLUMNNAME_IsDefaultContact)
				.ifPresent(userRecord::setIsDefaultContact);
		tableRow.getAsOptionalString(COLUMNNAME_NotificationType).ifPresent(userRecord::setNotificationType);
		tableRow.getAsOptionalBoolean(COLUMNNAME_IsActive).ifPresent(userRecord::setIsActive);

		tableRow.getAsOptionalString(I_AD_User.COLUMNNAME_IsInvoiceEmailEnabled)
				.ifPresent(value -> userRecord.setIsInvoiceEmailEnabled(DataTableUtil.nullToken2Null(value)));

		InterfaceWrapperHelper.saveRecord(userRecord);

		tableRow.getAsOptionalInt(I_AD_User_Roles.COLUMNNAME_AD_Role_ID)
				.ifPresent(roleId -> roleDAO.createUserRoleAssignmentIfMissing(
						UserId.ofRepoId(userRecord.getAD_User_ID()), RoleId.ofRepoId(roleId)));

		tableRow.getAsOptionalIdentifier("REST.Context.AD_User_ID")
				.ifPresent(id -> restTestContext.setVariable(id.getAsString(), userRecord.getAD_User_ID()));
		tableRow.getAsIdentifier().putOrReplace(userTable, userRecord);
	}

	private I_AD_User retrieveOrCreateUserRecord(
			@Nullable final String email,
			@NonNull final ValueAndName valueAndName)
	{
		I_AD_User userRecord = null;
		{
			final UserId exitingUserIdPerMail = userDAO.retrieveUserIdByEMail(email, ClientId.METASFRESH);
			if (exitingUserIdPerMail != null)
			{
				userRecord = InterfaceWrapperHelper.load(exitingUserIdPerMail, I_AD_User.class);
			}

			if (userRecord == null)
			{
				userRecord = queryBL.createQueryBuilder(I_AD_User.class).addOnlyActiveRecordsFilter()
						.addEqualsFilter(COLUMNNAME_Name, valueAndName.getName())
						.create()
						.firstOnly(I_AD_User.class);
			}
			if (userRecord == null)
			{
				userRecord = InterfaceWrapperHelper.newInstance(I_AD_User.class);
			}
		}
		return userRecord;
	}
}