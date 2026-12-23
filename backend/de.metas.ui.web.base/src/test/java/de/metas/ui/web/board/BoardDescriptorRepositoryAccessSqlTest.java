package de.metas.ui.web.board;

import de.metas.i18n.TranslatableStrings;
import de.metas.security.IUserRolePermissions;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.security.RoleId;
import de.metas.security.UserRolePermissionsKey;
import de.metas.security.impl.AccessSqlStringExpression;
import de.metas.security.permissions.Access;
import de.metas.ui.web.view.descriptor.SqlAndParams;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.descriptor.LookupDescriptorProvider;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.websocket.WebsocketTopicName;
import org.adempiere.ad.expression.api.IExpressionEvaluator.OnVariableNotFound;
import org.adempiere.ad.expression.api.IStringExpression;
import org.adempiere.ad.expression.exceptions.ExpressionEvaluationException;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.Evaluatee;
import org.compiere.util.Evaluatees;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/*
 * #%L
 * de.metas.ui.web.base
 * %%
 * Copyright (C) 2026 metas GmbH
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

/**
 * Checks the text of the query that loads the records behind the cards of a board.
 */
class BoardDescriptorRepositoryAccessSqlTest
{
	private static final UserRolePermissionsKey PERMISSIONS_KEY = UserRolePermissionsKey.of(RoleId.ofRepoId(540010), UserId.ofRepoId(540011), ClientId.ofRepoId(1000000), LocalDate.parse("2026-12-23"));

	/** Stands for the query that opens the records of the board's window. */
	private static final String SQL_WindowRecords = "SELECT /*window*/ 1";

	private BoardDescriptor board;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		final IUserRolePermissions permissions = mock(IUserRolePermissions.class);
		when(permissions.addAccessSQL(anyString(), eq("C_Order"), eq(IUserRolePermissions.SQL_FULLYQUALIFIED), eq(Access.READ)))
				.thenAnswer(invocation -> invocation.getArgument(0) + " AND /*access*/ 1=1");

		final IUserRolePermissionsDAO permissionsDAO = mock(IUserRolePermissionsDAO.class);
		when(permissionsDAO.getUserRolePermissions(PERMISSIONS_KEY)).thenReturn(permissions);
		Services.registerService(IUserRolePermissionsDAO.class, permissionsDAO);

		board = BoardDescriptor.builder()
				.boardId(540000)
				.caption(TranslatableStrings.constant("board"))
				.websocketEndpoint(WebsocketTopicName.ofString("/board/540000"))
				.documentWindowId(WindowId.of(143))
				.documentLookupDescriptorProvider(mock(LookupDescriptorProvider.class))
				.tableName("C_Order")
				.tableAlias("master")
				.keyColumnName("C_Order_ID")
				.userIdColumnName("UpdatedBy")
				.build();
	}

	@Test
	void cardQuery_containsTheAccessRulesOfTheRole()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowRecords);

		final Evaluatee ctx = Evaluatees.ofSingleton(AccessSqlStringExpression.PARAM_UserRolePermissionsKey.getName(), PERMISSIONS_KEY.toPermissionsKeyString());
		final String sql = sqlExpr.evaluate(ctx, OnVariableNotFound.Fail);

		// the rules sit inside the inner select, so they apply to the records before anything is joined to them
		assertThat(sql).containsPattern(Pattern.compile("WHERE IsActive='Y'\\s+AND /\\*access\\*/ 1=1\\s*\\)"));
	}

	@Test
	void cardQuery_keepsOnlyRecordsOfTheWindow()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowRecords);

		final Evaluatee ctx = Evaluatees.ofSingleton(AccessSqlStringExpression.PARAM_UserRolePermissionsKey.getName(), PERMISSIONS_KEY.toPermissionsKeyString());
		final String sql = sqlExpr.evaluate(ctx, OnVariableNotFound.Fail);

		assertThat(sql)
				.contains("WHERE master.C_Order_ID IN (SELECT w.C_Order_ID FROM (SELECT /*window*/ 1) w)")
				.contains("WHERE IsActive='Y'");
	}

	@Test
	void cardQuery_withoutPermissionsKey_fails()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowRecords);

		assertThatThrownBy(() -> sqlExpr.evaluate(Evaluatees.empty(), OnVariableNotFound.Fail))
				.isInstanceOf(ExpressionEvaluationException.class);
	}

	@Test
	void windowRecordsQuery_withoutParameters_isUsedAsText()
	{
		assertThat(BoardDescriptorRepository.toSqlWithoutParams(SqlAndParams.of(SQL_WindowRecords))).isEqualTo(SQL_WindowRecords);
	}

	@Test
	void windowRecordsQuery_withParameters_isRefused()
	{
		// its '?' would be filled with the parameters of the card query around it
		assertThatThrownBy(() -> BoardDescriptorRepository.toSqlWithoutParams(SqlAndParams.of("SELECT 1 WHERE AD_Client_ID=?", 1000000)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("parameters");
	}
}
