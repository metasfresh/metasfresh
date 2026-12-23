package de.metas.ui.web.board;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.util.concurrent.UncheckedExecutionException;
import de.metas.i18n.TranslatableStrings;
import de.metas.security.IUserRolePermissions;
import de.metas.security.RoleId;
import de.metas.security.UserRolePermissionsKey;
import de.metas.security.permissions.ElementPermission;
import de.metas.security.permissions.ElementResource;
import de.metas.ui.web.config.WebuiExceptionHandler;
import de.metas.ui.web.exceptions.EntityNotFoundException;
import de.metas.ui.web.login.exceptions.NotLoggedInException;
import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.view.IViewsRepository;
import de.metas.ui.web.window.datatypes.DocumentId;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.descriptor.LookupDescriptorProvider;
import de.metas.ui.web.window.exceptions.DocumentNotFoundException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException.DocumentPermission;
import de.metas.ui.web.window.model.DocumentCollection;
import de.metas.user.UserId;
import de.metas.websocket.WebsocketTopicName;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.mvc.annotation.ResponseStatusExceptionResolver;
import org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver;

import javax.servlet.ServletException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
 * Sends requests through Spring's dispatching to the real {@link BoardRestController}; its collaborators are mocks.
 */
class BoardRestControllerAccessMockMvcTest
{
	private static final String BOARD = BoardRestController.ENDPOINT + "/{boardId}";
	private static final String CARDS = BOARD + "/card";
	private static final String CARD = CARDS + "/{cardId}";
	private static final String NEW_CARDS_VIEW = BOARD + "/newCardsView";
	private static final String VIEW = NEW_CARDS_VIEW + "/{viewId}";
	private static final String VIEW_FILTER = VIEW + "/filter";
	private static final String VIEW_TYPEAHEAD = VIEW_FILTER + "/{filterId}/field/{parameterName}/typeahead";
	private static final String VIEW_DROPDOWN = VIEW_FILTER + "/{filterId}/field/{parameterName}/dropdown";

	private static final String GET_BOARD = "GET " + BOARD;
	private static final String GET_CARDS = "GET " + CARDS;
	private static final String ADD_CARD = "POST " + CARDS;
	private static final String GET_CARD = "GET " + CARD;
	private static final String MOVE_CARD = "PATCH " + CARD;
	private static final String REMOVE_CARD = "DELETE " + CARD;
	private static final String CREATE_VIEW = "POST " + NEW_CARDS_VIEW;
	private static final String GET_VIEW_LAYOUT = "GET " + NEW_CARDS_VIEW + "/layout";
	private static final String GET_VIEW = "GET " + VIEW;
	private static final String FILTER_VIEW = "POST " + VIEW_FILTER;
	private static final String GET_VIEW_TYPEAHEAD = "GET " + VIEW_TYPEAHEAD;
	private static final String GET_VIEW_DROPDOWN = "GET " + VIEW_DROPDOWN;

	private static final ImmutableList<String> SINGLE_CARD_CALLS = ImmutableList.of(ADD_CARD, GET_CARD, MOVE_CARD, REMOVE_CARD);
	private static final ImmutableList<String> CALLS_WITH_VIEW_ID = ImmutableList.of(GET_VIEW, FILTER_VIEW, GET_VIEW_TYPEAHEAD, GET_VIEW_DROPDOWN);
	private static final ImmutableList<String> WRITING_REPOSITORY_METHODS = ImmutableList.of("addCardForDocumentId", "changeCard", "removeCard");

	private static final int BOARD_ID = 540000;
	private static final int LANE_ID = 540001;
	private static final int CARD_ID = 1000123;
	private static final WindowId BOARD_WINDOW_ID = WindowId.of(143);
	private static final DocumentPath CARD_RECORD_PATH = DocumentPath.rootDocumentPath(BOARD_WINDOW_ID, DocumentId.of(CARD_ID));
	private static final String VIEW_ID_OfBoardWindow = "143-view1";
	private static final String VIEW_ID_OfAnotherWindow = "181-view1";
	private static final ElementResource WINDOW_RESOURCE = ElementResource.of("AD_Window", 143);

	private UserSession userSession;
	private IUserRolePermissions permissions;
	private BoardDescriptorRepository boardsRepo;
	private IViewsRepository viewsRepo;
	private DocumentCollection documentCollection;
	private MockMvc mockMvc;

	/** The (mocked) repository methods that fail, by name, each with its failure. */
	private final Map<String, RuntimeException> repositoryFailures = new HashMap<>();

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		permissions = mock(IUserRolePermissions.class);
		givenWindowPermission(ElementPermission.ofReadWriteFlag(WINDOW_RESOURCE, false)); // read-only on purpose: "may view" is enough to work with cards

		userSession = mock(UserSession.class);
		when(userSession.getUserRolePermissions()).thenReturn(permissions);
		when(userSession.getUserRolePermissionsKey()).thenReturn(UserRolePermissionsKey.of(RoleId.ofRepoId(540010), UserId.ofRepoId(540011), ClientId.ofRepoId(1000000), LocalDate.parse("2026-12-23")));

		boardsRepo = newBoardsRepoMock();
		viewsRepo = mock(IViewsRepository.class);
		documentCollection = mock(DocumentCollection.class);

		mockMvc = MockMvcBuilders
				.standaloneSetup(newBoardRestController())
				.setHandlerExceptionResolvers(new WebuiExceptionHandler(), new ResponseStatusExceptionResolver(), new DefaultHandlerExceptionResolver())
				.build();
	}

	/** MockMvc leaves the request attributes on the thread; UserSession.isWebuiThread() looks at them, so other tests would see a "web thread". */
	@AfterEach
	void afterEach()
	{
		RequestContextHolder.resetRequestAttributes();
	}

	/** @return the real controller, with each injected field set to the mock of the field's type */
	private BoardRestController newBoardRestController()
	{
		final ImmutableMap<Class<?>, Object> mocksByType = ImmutableMap.of(
				UserSession.class, userSession,
				BoardDescriptorRepository.class, boardsRepo,
				IViewsRepository.class, viewsRepo,
				DocumentCollection.class, documentCollection);

		final BoardRestController controller = new BoardRestController();
		ReflectionUtils.doWithFields(
				BoardRestController.class,
				field -> {
					final Object mock = mocksByType.get(field.getType());
					assertThat(mock).as("mock for " + field).isNotNull();
					ReflectionUtils.makeAccessible(field);
					ReflectionUtils.setField(field, controller, mock);
				},
				field -> field.isAnnotationPresent(Autowired.class));
		return controller;
	}

	/** @return a repository that answers each call by its return type: the board, a card of that board or an empty list */
	private BoardDescriptorRepository newBoardsRepoMock()
	{
		final BoardDescriptor board = BoardDescriptor.builder()
				.boardId(BOARD_ID)
				.caption(TranslatableStrings.constant("board"))
				.websocketEndpoint(WebsocketTopicName.ofString("/board/" + BOARD_ID))
				.documentWindowId(BOARD_WINDOW_ID)
				.documentLookupDescriptorProvider(mock(LookupDescriptorProvider.class))
				.tableName("C_Order")
				.tableAlias("master")
				.keyColumnName("C_Order_ID")
				.userIdColumnName("UpdatedBy")
				.build();
		final BoardCard card = BoardCard.builder()
				.cardId(CARD_ID)
				.laneId(LANE_ID)
				.caption(TranslatableStrings.constant("card"))
				.description(TranslatableStrings.constant("description"))
				.documentPath(CARD_RECORD_PATH)
				.build();

		return mock(BoardDescriptorRepository.class, invocation -> {
			final Method method = invocation.getMethod();
			final RuntimeException failure = repositoryFailures.get(method.getName());
			if (failure != null)
			{
				throw failure;
			}

			final Class<?> returnType = method.getReturnType();
			if (BoardDescriptor.class.equals(returnType))
			{
				return board;
			}
			else if (BoardCard.class.equals(returnType))
			{
				return card;
			}
			else if (List.class.equals(returnType))
			{
				return ImmutableList.of();
			}
			else
			{
				return Mockito.RETURNS_DEFAULTS.answer(invocation);
			}
		});
	}

	private void givenWindowPermission(final ElementPermission windowPermission)
	{
		when(permissions.checkWindowPermission(any())).thenReturn(windowPermission);
	}

	private void givenRecordMayNotBeViewed()
	{
		doThrow(DocumentPermissionException.noAccess(DocumentPermission.View))
				.when(documentCollection).assertCanViewRootDocument(any());
	}

	/** @return all board endpoints, as "&lt;METHOD&gt; &lt;uri template&gt;", each with a request for it */
	private static ImmutableMap<String, MockHttpServletRequestBuilder> boardRequests(final String viewId)
	{
		return boardRequests(viewId, String.valueOf(CARD_ID));
	}

	private static ImmutableMap<String, MockHttpServletRequestBuilder> boardRequests(final String viewId, final String addDocumentId)
	{
		return ImmutableMap.<String, MockHttpServletRequestBuilder>builder()
				.put(GET_BOARD, get(BOARD, BOARD_ID))
				.put(GET_CARDS, get(CARDS, BOARD_ID).param("cardIds", String.valueOf(CARD_ID)))
				.put(ADD_CARD, post(CARDS, BOARD_ID).contentType(MediaType.APPLICATION_JSON).content("{\"laneId\":" + LANE_ID + ",\"position\":0,\"documentId\":\"" + addDocumentId + "\"}"))
				.put(GET_CARD, get(CARD, BOARD_ID, CARD_ID))
				.put(MOVE_CARD, patch(CARD, BOARD_ID, CARD_ID).contentType(MediaType.APPLICATION_JSON).content("[{\"op\":\"replace\",\"path\":\"position\",\"value\":0}]"))
				.put(REMOVE_CARD, delete(CARD, BOARD_ID, CARD_ID))
				.put(CREATE_VIEW, post(NEW_CARDS_VIEW, BOARD_ID))
				.put(GET_VIEW_LAYOUT, get(NEW_CARDS_VIEW + "/layout", BOARD_ID))
				.put(GET_VIEW, get(VIEW, BOARD_ID, viewId).param("firstRow", "0").param("pageLength", "10"))
				.put(FILTER_VIEW, post(VIEW_FILTER, BOARD_ID, viewId).contentType(MediaType.APPLICATION_JSON).content("{\"filters\":[]}"))
				.put(GET_VIEW_TYPEAHEAD, get(VIEW_TYPEAHEAD, BOARD_ID, viewId, "filter1", "param1").param("query", "x"))
				.put(GET_VIEW_DROPDOWN, get(VIEW_DROPDOWN, BOARD_ID, viewId, "filter1", "param1"))
				.build();
	}

	/**
	 * @return how the request ended: the HTTP status, or the exception that left the controller (in the application the error handling turns it into the error response).
	 *         Any exception counts as an outcome, because behind a missing check the mocked collaborators may fail in an unrelated way.
	 */
	private Object outcomeOf(final MockHttpServletRequestBuilder request)
	{
		try
		{
			return mockMvc.perform(request).andReturn().getResponse().getStatus();
		}
		catch (final Exception ex)
		{
			return ex instanceof ServletException && ex.getCause() != null ? ex.getCause() : ex;
		}
	}

	/** @return the names of the repository methods called so far that change a board */
	private List<String> writtenCalls()
	{
		return Mockito.mockingDetails(boardsRepo).getInvocations()
				.stream()
				.map(invocation -> invocation.getMethod().getName())
				.filter(WRITING_REPOSITORY_METHODS::contains)
				.collect(Collectors.toList());
	}

	@Test
	void boardEndpoints_areAllOnTheCheckedList() throws Exception
	{
		assertThat(getEndpointsStartingWith(BoardRestController.ENDPOINT))
				.containsExactlyInAnyOrderElementsOf(boardRequests(VIEW_ID_OfBoardWindow).keySet());
	}

	@Test
	void windowMayNotBeRead_everyEndpointIsRefused()
	{
		givenWindowPermission(ElementPermission.none(WINDOW_RESOURCE));
		givenRecordMayNotBeViewed(); // as the record check does, which checks the window first

		final SoftAssertions softly = new SoftAssertions();
		boardRequests(VIEW_ID_OfBoardWindow).forEach((endpoint, request) -> softly.assertThat(outcomeOf(request)).as(endpoint).isInstanceOf(DocumentPermissionException.class));
		softly.assertAll();

		assertThat(writtenCalls()).isEmpty();
		verify(viewsRepo, never()).createView(any());
	}

	@Test
	void recordMayNotBeViewed_singleCardCallsAreRefused()
	{
		givenRecordMayNotBeViewed();

		final ImmutableMap<String, MockHttpServletRequestBuilder> requests = boardRequests(VIEW_ID_OfBoardWindow);
		final SoftAssertions softly = new SoftAssertions();
		SINGLE_CARD_CALLS.forEach(endpoint -> softly.assertThat(outcomeOf(requests.get(endpoint))).as(endpoint).isInstanceOf(DocumentPermissionException.class));
		softly.assertAll();

		assertThat(writtenCalls()).isEmpty();
	}

	@Test
	void recordDoesNotExist_isNotFound()
	{
		// the document cache wraps the exception
		doThrow(new UncheckedExecutionException(new DocumentNotFoundException(CARD_RECORD_PATH)))
				.when(documentCollection).assertCanViewRootDocument(CARD_RECORD_PATH);

		final ImmutableMap<String, MockHttpServletRequestBuilder> requests = boardRequests(VIEW_ID_OfBoardWindow);
		final SoftAssertions softly = new SoftAssertions();
		SINGLE_CARD_CALLS.forEach(endpoint -> softly.assertThat(outcomeOf(requests.get(endpoint))).as(endpoint).isEqualTo(404));
		softly.assertAll();

		assertThat(writtenCalls()).isEmpty();
	}

	@Test
	void addCard_newDocumentId_isRefused()
	{
		final MockHttpServletRequestBuilder request = boardRequests(VIEW_ID_OfBoardWindow, DocumentId.NEW_ID_STRING).get(ADD_CARD);

		assertThat(outcomeOf(request)).as("a card for a record that does not exist yet is refused").isInstanceOf(Exception.class);

		assertThat(writtenCalls()).isEmpty();
	}

	@Test
	void addCard_repositoryRefuses_isAnError()
	{
		final RuntimeException addCardFailure = new IllegalStateException("record cannot be put on the board");
		repositoryFailures.put("addCardForDocumentId", addCardFailure);

		assertThat(outcomeOf(boardRequests(VIEW_ID_OfBoardWindow).get(ADD_CARD))).isSameAs(addCardFailure);
	}

	@Test
	void cardIsNotOnTheBoard_isNotFound()
	{
		// what the repository answers when its query does not return the card
		repositoryFailures.put("getCard", new EntityNotFoundException("No card found"));

		assertThat(outcomeOf(boardRequests(VIEW_ID_OfBoardWindow).get(GET_CARD))).isEqualTo(404);
	}

	@Test
	void viewOfAnotherWindow_isRefused()
	{
		final ImmutableMap<String, MockHttpServletRequestBuilder> requests = boardRequests(VIEW_ID_OfAnotherWindow);
		final SoftAssertions softly = new SoftAssertions();
		CALLS_WITH_VIEW_ID.forEach(endpoint -> softly.assertThat(outcomeOf(requests.get(endpoint))).as(endpoint).isInstanceOf(DocumentPermissionException.class));
		softly.assertAll();

		verifyNoMoreInteractions(viewsRepo); // nothing was verified before, so: no call at all
	}

	@Test
	void notLoggedIn_isUnauthorized()
	{
		doThrow(new NotLoggedInException()).when(userSession).assertLoggedIn();

		final SoftAssertions softly = new SoftAssertions();
		boardRequests(VIEW_ID_OfBoardWindow).forEach((endpoint, request) -> softly.assertThat(outcomeOf(request)).as(endpoint).isEqualTo(401));
		softly.assertAll();
	}

	@Test
	void recordMayBeViewed_cardIsAddedMovedAndRemoved()
	{
		final ImmutableMap<String, MockHttpServletRequestBuilder> requests = boardRequests(VIEW_ID_OfBoardWindow);
		final SoftAssertions softly = new SoftAssertions();
		ImmutableList.of(ADD_CARD, MOVE_CARD, REMOVE_CARD).forEach(endpoint -> softly.assertThat(outcomeOf(requests.get(endpoint))).as(endpoint).isEqualTo(200));
		softly.assertAll();

		verify(documentCollection, times(3)).assertCanViewRootDocument(CARD_RECORD_PATH);
		assertThat(writtenCalls()).containsExactlyInAnyOrderElementsOf(WRITING_REPOSITORY_METHODS);
	}

	/** @return "&lt;METHOD&gt; &lt;uri template&gt;" of every endpoint whose uri template starts with the given prefix */
	private static TreeSet<String> getEndpointsStartingWith(final String prefix) throws ClassNotFoundException
	{
		final ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class)); // also finds @RestController

		final TreeSet<String> endpoints = new TreeSet<>();
		for (final BeanDefinition controller : scanner.findCandidateComponents("de.metas.ui.web"))
		{
			final Class<?> controllerClass = ClassUtils.forName(controller.getBeanClassName(), BoardRestControllerAccessMockMvcTest.class.getClassLoader());
			final RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(controllerClass, RequestMapping.class);
			final String[] classPaths = classMapping != null && classMapping.path().length > 0 ? classMapping.path() : new String[] { "" };

			final Map<Method, RequestMapping> methodMappings = MethodIntrospector.selectMethods(
					controllerClass,
					(MethodIntrospector.MetadataLookup<RequestMapping>)method -> AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class)); // also the inherited ones
			for (final RequestMapping methodMapping : methodMappings.values())
			{
				final String[] methodPaths = methodMapping.path().length > 0 ? methodMapping.path() : new String[] { "" };

				for (final String classPath : classPaths)
				{
					for (final String methodPath : methodPaths)
					{
						final String endpoint = classPath + methodPath;
						if (endpoint.startsWith(prefix))
						{
							for (final RequestMethod httpMethod : methodMapping.method())
							{
								endpoints.add(httpMethod + " " + endpoint);
							}
						}
					}
				}
			}
		}
		return endpoints;
	}
}
