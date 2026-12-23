package de.metas.ui.web.board;

import com.google.common.collect.ImmutableList;
import de.metas.currency.CurrencyRepository;
import de.metas.i18n.TranslatableStrings;
import de.metas.security.IUserRolePermissions;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.security.RoleId;
import de.metas.security.UserRolePermissionsKey;
import de.metas.security.impl.AccessSqlStringExpression;
import de.metas.security.permissions.Access;
import de.metas.ui.web.base.model.I_WEBUI_Board_RecordAssignment;
import de.metas.ui.web.document.filter.provider.DocumentFilterDescriptorsProvidersService;
import de.metas.ui.web.exceptions.EntityNotFoundException;
import de.metas.ui.web.view.descriptor.SqlAndParams;
import de.metas.ui.web.window.datatypes.DocumentId;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.descriptor.DocumentEntityDescriptor;
import de.metas.ui.web.window.descriptor.DocumentFieldWidgetType;
import de.metas.ui.web.window.descriptor.LookupDescriptorProvider;
import de.metas.ui.web.window.descriptor.LookupDescriptorProviders;
import de.metas.ui.web.window.descriptor.factory.DocumentDescriptorFactory;
import de.metas.ui.web.window.descriptor.sql.SqlDocumentEntityDataBindingDescriptor;
import de.metas.ui.web.window.descriptor.sql.SqlDocumentFieldDataBindingDescriptor;
import de.metas.ui.web.window.model.DocumentsRepository;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.websocket.WebsocketTopicName;
import de.metas.websocket.sender.WebsocketSender;
import org.adempiere.ad.expression.api.IExpressionEvaluator.OnVariableNotFound;
import org.adempiere.ad.expression.api.IStringExpression;
import org.adempiere.ad.expression.exceptions.ExpressionEvaluationException;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.util.Env;
import org.compiere.util.Evaluatee;
import org.compiere.util.Evaluatees;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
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

	/** Stands for the condition that the board's window puts on its records. */
	private static final String SQL_WindowWhereClause = "/*window*/ (IsSOTrx='Y')";

	private static final int BOARD_ID = 540000;
	private static final int LANE_ID = 540001;
	private static final int CARD_ID = 1000123;
	private static final int LOGGED_USER_ID = 540011;

	private BoardDescriptor board;

	/** The card queries the repository would have sent to the database. */
	private final List<String> executedSqls = new ArrayList<>();
	/** What the (absent) database answers to each card query. */
	private List<BoardCard> cardsFound = ImmutableList.of();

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
				.boardId(BOARD_ID)
				.caption(TranslatableStrings.constant("board"))
				.websocketEndpoint(WebsocketTopicName.ofString("/board/" + BOARD_ID))
				.lane(LANE_ID, BoardLaneDescriptor.builder().laneId(LANE_ID).caption(TranslatableStrings.constant("lane")).build())
				.documentWindowId(WindowId.of(143))
				.documentLookupDescriptorProvider(mock(LookupDescriptorProvider.class))
				.tableName("C_Order")
				.tableAlias("master")
				.keyColumnName("C_Order_ID")
				.userIdColumnName("UpdatedBy")
				.build();
	}

	/** @return a repository that builds its card queries as usual, but collects them in {@link #executedSqls} and answers {@link #cardsFound} instead of asking a database */
	private BoardDescriptorRepository newRepositoryWithoutDatabase()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase(mock(DocumentDescriptorFactory.class));
		doReturn(SQL_WindowWhereClause).when(repo).buildSqlWindowWhereClause(board);
		return repo;
	}

	/** @return as {@link #newRepositoryWithoutDatabase()}, but the condition of the board's window is really taken from the given window descriptors */
	private BoardDescriptorRepository newRepositoryWithoutDatabase(final DocumentDescriptorFactory documentDescriptors)
	{
		final BoardDescriptorRepository repo = spy(new BoardDescriptorRepository(
				documentDescriptors,
				mock(WebsocketSender.class),
				mock(CurrencyRepository.class),
				mock(LookupDescriptorProviders.class)));
		doReturn(board).when(repo).getBoardDescriptor(BOARD_ID);
		doReturn(IStringExpression.composer().append("/*caption*/ NULL").build()).when(repo).buildSqlCardCaption(any(), anyString());
		doAnswer(invocation -> {
			executedSqls.add(invocation.getArgument(0));
			return cardsFound;
		}).when(repo).retrieveCardsFromSql(anyString(), any(), any());
		return repo;
	}

	/** @return window descriptors in which the board's window is a real one on C_Order, with the given condition on its records */
	private static DocumentDescriptorFactory documentDescriptorsOfBoardWindow(@Nullable final String windowWhereClause)
	{
		// the window's condition is filled in from the context of the logged in user
		Env.setLoggedUserId(Env.getCtx(), UserId.ofRepoId(LOGGED_USER_ID));

		// DocumentEntityDescriptor.Builder.createFilterDescriptors() takes it from Spring
		SpringContextHolder.registerJUnitBean(new DocumentFilterDescriptorsProvidersService(ImmutableList.of()));

		final SqlDocumentEntityDataBindingDescriptor.Builder dataBinding = SqlDocumentEntityDataBindingDescriptor.builder()
				.setDocumentsRepository(mock(DocumentsRepository.class))
				.setTableName("C_Order")
				.setTableAliasFromDetailId(null)
				.addField(SqlDocumentFieldDataBindingDescriptor.builder()
						.setFieldName("C_Order_ID")
						.setTableName("C_Order")
						.setTableAlias("master")
						.setColumnName("C_Order_ID")
						.setWidgetType(DocumentFieldWidgetType.Integer)
						.setValueClass(Integer.class)
						.setSqlValueClass(Integer.class)
						.setKeyColumn(true)
						.setMandatory(true)
						.build());
		if (windowWhereClause != null)
		{
			dataBinding.setSqlWhereClause(windowWhereClause);
		}

		final DocumentEntityDescriptor entityDescriptor = DocumentEntityDescriptor.builder()
				.setDocumentType(WindowId.of(143).toAdWindowId())
				.setDataBinding(dataBinding)
				.disableDefaultTableCallouts()
				.build();

		final DocumentDescriptorFactory documentDescriptors = mock(DocumentDescriptorFactory.class);
		when(documentDescriptors.getDocumentEntityDescriptor(WindowId.of(143))).thenReturn(entityDescriptor);
		return documentDescriptors;
	}

	/** Runs the two queries that read records for cards: the one that opens the board and the one for the records offered as new cards. */
	private List<String> sqlsOfBothCardQueries(final BoardDescriptorRepository repo)
	{
		repo.getCards(BOARD_ID, PERMISSIONS_KEY);
		repo.retrieveCardCandidates(BOARD_ID, ImmutableList.of(CARD_ID), PERMISSIONS_KEY);

		assertThat(executedSqls).hasSize(2);
		return executedSqls;
	}

	private static Pattern windowConditionSubquery(final String sqlCondition)
	{
		return Pattern.compile("IN \\(SELECT master\\.C_Order_ID FROM C_Order master WHERE\\s+/\\* entity where clause \\*/ \\(" + Pattern.quote(sqlCondition) + "\\)\\)");
	}

	@Test
	void cardQueries_haveTheConditionOfTheBoardWindow()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase(documentDescriptorsOfBoardWindow("C_Order.IsSOTrx='Y'"));

		final List<String> sqls = sqlsOfBothCardQueries(repo);

		assertThat(sqls.get(0)).as("opening the board").containsPattern(windowConditionSubquery("master.IsSOTrx='Y'"));
		assertThat(sqls.get(1)).as("records offered as new cards").containsPattern(windowConditionSubquery("master.IsSOTrx='Y'"));
	}

	@Test
	void cardQueries_haveTheConditionOfTheBoardWindow_withItsContextVariablesFilledIn()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase(documentDescriptorsOfBoardWindow("C_Order.IsSOTrx='Y' AND C_Order.SalesRep_ID=@#AD_User_ID@"));

		final List<String> sqls = sqlsOfBothCardQueries(repo);

		assertThat(sqls.get(0)).as("opening the board").containsPattern(windowConditionSubquery("master.IsSOTrx='Y' AND master.SalesRep_ID=" + LOGGED_USER_ID));
		assertThat(sqls.get(1)).as("records offered as new cards").containsPattern(windowConditionSubquery("master.IsSOTrx='Y' AND master.SalesRep_ID=" + LOGGED_USER_ID));
	}

	@Test
	void cardQueries_boardWindowWithoutCondition_haveNoSubquery()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase(documentDescriptorsOfBoardWindow(null));

		for (final String sql : sqlsOfBothCardQueries(repo))
		{
			assertThat(sql).doesNotContain("C_Order_ID IN (SELECT");
		}
	}

	@Test
	void cards_areReadInTheOrderOfTheirLane()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase();

		repo.getCards(BOARD_ID, PERMISSIONS_KEY);
		repo.getCards(BOARD_ID, ImmutableList.of(CARD_ID), PERMISSIONS_KEY);

		assertThat(executedSqls).hasSize(2);
		for (final String sql : executedSqls)
		{
			// the order in which the cards of a lane are kept; without it the database is free to answer in any order
			assertThat(sql).containsPattern(Pattern.compile("ORDER BY a\\.SeqNo, a\\.WEBUI_Board_RecordAssignment_ID\\s*$"));
		}
	}

	@Test
	void getCard_queryDoesNotReturnTheRecord_isNotFound()
	{
		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase();
		cardsFound = ImmutableList.of(); // as for a card that is not on the board, or whose record is deactivated

		assertThatThrownBy(() -> repo.getCard(BOARD_ID, CARD_ID, PERMISSIONS_KEY))
				.isInstanceOf(EntityNotFoundException.class) // answered with 404
				.hasMessageContaining(String.valueOf(CARD_ID));
	}

	@Test
	void changeCard_laneOfAnotherBoard_isRefusedBeforeAnythingIsReadOrWritten()
	{
		final int laneIdOfAnotherBoard = 540999;

		final I_WEBUI_Board_RecordAssignment assignment = InterfaceWrapperHelper.newInstance(I_WEBUI_Board_RecordAssignment.class);
		assignment.setWEBUI_Board_ID(BOARD_ID);
		assignment.setWEBUI_Board_Lane_ID(LANE_ID);
		assignment.setRecord_ID(CARD_ID);
		assignment.setSeqNo(0);
		InterfaceWrapperHelper.save(assignment);

		final BoardDescriptorRepository repo = newRepositoryWithoutDatabase();
		cardsFound = ImmutableList.of(BoardCard.builder()
				.cardId(CARD_ID)
				.laneId(LANE_ID)
				.caption(TranslatableStrings.constant("card"))
				.description(TranslatableStrings.constant("description"))
				.documentPath(DocumentPath.rootDocumentPath(WindowId.of(143), DocumentId.of(CARD_ID)))
				.build());

		assertThatThrownBy(() -> repo.changeCard(BOARD_ID, CARD_ID, BoardCardChangeRequest.builder().newLaneId(laneIdOfAnotherBoard).build(), PERMISSIONS_KEY))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("Lane ID=" + laneIdOfAnotherBoard);

		assertThat(executedSqls).isEmpty();
		InterfaceWrapperHelper.refresh(assignment);
		assertThat(assignment.getWEBUI_Board_Lane_ID()).as("lane of the card").isEqualTo(LANE_ID);
	}

	@Test
	void cardQuery_containsTheAccessRulesOfTheRole()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowWhereClause);

		final Evaluatee ctx = Evaluatees.ofSingleton(AccessSqlStringExpression.PARAM_UserRolePermissionsKey.getName(), PERMISSIONS_KEY.toPermissionsKeyString());
		final String sql = sqlExpr.evaluate(ctx, OnVariableNotFound.Fail);

		// the rules sit inside the inner select, so they apply to the records before anything is joined to them
		assertThat(sql).containsPattern(Pattern.compile("WHERE IsActive='Y'\\s+AND /\\*access\\*/ 1=1\\s*\\)"));
	}

	@Test
	void cardQuery_keepsOnlyRecordsOfTheWindow()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowWhereClause);

		final Evaluatee ctx = Evaluatees.ofSingleton(AccessSqlStringExpression.PARAM_UserRolePermissionsKey.getName(), PERMISSIONS_KEY.toPermissionsKeyString());
		final String sql = sqlExpr.evaluate(ctx, OnVariableNotFound.Fail);

		// the subquery reads nothing but the key of the records that match the window's condition: no other field of the window
		assertThat(sql)
				.endsWith("WHERE master.C_Order_ID IN (SELECT master.C_Order_ID FROM C_Order master WHERE /*window*/ (IsSOTrx='Y'))")
				.contains("WHERE IsActive='Y'");
	}

	@Test
	void cardQuery_windowWithoutCondition_hasNoSubquery()
	{
		final Evaluatee ctx = Evaluatees.ofSingleton(AccessSqlStringExpression.PARAM_UserRolePermissionsKey.getName(), PERMISSIONS_KEY.toPermissionsKeyString());

		for (final String noCondition : new String[] { null, "", "  " })
		{
			final String sql = BoardDescriptorRepository.buildSqlSelectDocument(board, noCondition).evaluate(ctx, OnVariableNotFound.Fail);

			assertThat(sql)
					.as("condition <%s>", noCondition)
					.doesNotContain(" IN (")
					.containsPattern(Pattern.compile("WHERE IsActive='Y'\\s+AND /\\*access\\*/ 1=1\\s*\\) master$"));
		}
	}

	@Test
	void cardQuery_withoutPermissionsKey_fails()
	{
		final IStringExpression sqlExpr = BoardDescriptorRepository.buildSqlSelectDocument(board, SQL_WindowWhereClause);

		assertThatThrownBy(() -> sqlExpr.evaluate(Evaluatees.empty(), OnVariableNotFound.Fail))
				.isInstanceOf(ExpressionEvaluationException.class);
	}

	@Test
	void windowCondition_withoutParameters_isUsedAsText()
	{
		assertThat(BoardDescriptorRepository.toSqlWithoutParams(SqlAndParams.of(SQL_WindowWhereClause))).isEqualTo(SQL_WindowWhereClause);
		assertThat(BoardDescriptorRepository.toSqlWithoutParams(SqlAndParams.EMPTY)).isEmpty();
	}

	@Test
	void windowCondition_withParameters_isRefused()
	{
		// its '?' would be filled with the parameters of the card query around it
		assertThatThrownBy(() -> BoardDescriptorRepository.toSqlWithoutParams(SqlAndParams.of("AD_Client_ID=?", 1000000)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("parameters");
	}
}
