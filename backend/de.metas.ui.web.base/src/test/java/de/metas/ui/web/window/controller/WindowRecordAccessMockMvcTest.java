package de.metas.ui.web.window.controller;

import com.google.common.collect.ImmutableMap;
import com.google.common.util.concurrent.UncheckedExecutionException;
import de.metas.ad_reference.ADReferenceService;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.listener.TableAttachmentListenerService;
import de.metas.ui.web.attachments.DocumentAttachmentsRestController;
import de.metas.ui.web.comments.CommentsRestController;
import de.metas.ui.web.comments.CommentsService;
import de.metas.ui.web.config.WebuiExceptionHandler;
import de.metas.ui.web.login.exceptions.NotLoggedInException;
import de.metas.ui.web.process.ProcessRestController;
import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.window.events.DocumentWebsocketPublisher;
import de.metas.ui.web.window.datatypes.DocumentId;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.datatypes.json.JSONDocumentChangeLog;
import de.metas.ui.web.window.descriptor.DetailId;
import de.metas.ui.web.window.descriptor.factory.AdvancedSearchDescriptorsProvider;
import de.metas.ui.web.window.descriptor.factory.DocumentDescriptorFactory;
import de.metas.ui.web.window.descriptor.factory.NewRecordDescriptorsProvider;
import de.metas.ui.web.window.exceptions.DocumentNotFoundException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException.DocumentPermission;
import de.metas.ui.web.window.model.DocumentChangeLogService;
import de.metas.ui.web.window.model.DocumentCollection;
import de.metas.ui.web.window.model.lookup.zoom_into.DocumentZoomIntoService;
import de.metas.document.references.zoom_into.CustomizedWindowInfoMapRepository;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.web.servlet.mvc.annotation.ResponseStatusExceptionResolver;
import org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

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
 * Sends requests through Spring's dispatching to the real window, comments and attachments controllers (their collaborators are mocks),
 * with the interceptor registered the way {@link WindowRecordAccessConfiguration} registers it.
 */
class WindowRecordAccessMockMvcTest
{
	private static final String WINDOW = WindowRestController.ENDPOINT + "/143";
	private static final String RECORD = WINDOW + "/1000123";
	private static final String ROW = RECORD + "/AD_Tab-186/2000456";
	private static final DocumentPath RECORD_PATH = DocumentPath.rootDocumentPath(WindowId.fromJson("143"), "1000123");
	private static final DocumentPath ROW_PATH = DocumentPath.singleWindowDocumentPath(WindowId.fromJson("143"), DocumentId.of("1000123"), DetailId.fromJson("AD_Tab-186"), DocumentId.of("2000456"));
	private static final String AD_LANGUAGE = "en_US";

	/** An endpoint below a record that answers asynchronously, like a download or a stream does. */
	@RestController
	static class AsyncTestController
	{
		@GetMapping(WindowRestController.ENDPOINT + "/{windowId}/{documentId}/test-async")
		public Callable<String> async()
		{
			return () -> "done";
		}
	}

	private static class ReadableInterceptorRegistry extends InterceptorRegistry
	{
		List<Object> registered()
		{
			return getInterceptors();
		}
	}

	private UserSession userSession;
	private DocumentCollection documentCollection;
	private DocumentChangeLogService documentChangeLogService;
	private CommentsService commentsService;
	private DocumentDescriptorFactory documentDescriptorFactory;
	private AttachmentEntryService attachmentEntryService;
	private MockMvc mockMvc;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		userSession = mock(UserSession.class);
		documentCollection = mock(DocumentCollection.class);
		documentChangeLogService = mock(DocumentChangeLogService.class);
		commentsService = mock(CommentsService.class);
		documentDescriptorFactory = mock(DocumentDescriptorFactory.class);
		attachmentEntryService = mock(AttachmentEntryService.class);

		when(userSession.getAD_Language()).thenReturn(AD_LANGUAGE);

		final ObjectProvider<UserSession> userSessionProvider = mock(ObjectProvider.class);
		when(userSessionProvider.getObject()).thenReturn(userSession);
		final ObjectProvider<DocumentCollection> documentCollectionProvider = mock(ObjectProvider.class);
		when(documentCollectionProvider.getObject()).thenReturn(documentCollection);

		final ReadableInterceptorRegistry registry = new ReadableInterceptorRegistry();
		new WindowRecordAccessConfiguration(userSessionProvider, documentCollectionProvider).addInterceptors(registry);
		assertThat(registry.registered()).hasSize(1);
		final MappedInterceptor registered = (MappedInterceptor)registry.registered().get(0);
		assertThat(registered.getPathPatterns()).containsExactly("/**");

		final WindowRestController windowRestController = new WindowRestController(
				userSession,
				documentCollection,
				mock(DocumentZoomIntoService.class),
				documentChangeLogService,
				mock(NewRecordDescriptorsProvider.class),
				mock(AdvancedSearchDescriptorsProvider.class),
				mock(ProcessRestController.class),
				mock(DocumentWebsocketPublisher.class),
				commentsService,
				mock(CustomizedWindowInfoMapRepository.class),
				mock(ADReferenceService.class));
		final CommentsRestController commentsRestController = new CommentsRestController(userSession, documentDescriptorFactory, commentsService);
		final DocumentAttachmentsRestController attachmentsRestController = new DocumentAttachmentsRestController(
				userSession,
				documentDescriptorFactory,
				mock(DocumentWebsocketPublisher.class),
				attachmentEntryService,
				mock(TableAttachmentListenerService.class));

		mockMvc = MockMvcBuilders
				.standaloneSetup(windowRestController, commentsRestController, attachmentsRestController, new AsyncTestController())
				.addMappedInterceptors(registered.getPathPatterns(), registered.getInterceptor())
				.setHandlerExceptionResolvers(new WebuiExceptionHandler(), new ResponseStatusExceptionResolver(), new DefaultHandlerExceptionResolver())
				.build();
	}

	/** MockMvc leaves the request attributes on the thread; UserSession.isWebuiThread() looks at them, so other tests would see a "web thread". */
	@AfterEach
	void afterEach()
	{
		RequestContextHolder.resetRequestAttributes();
	}

	private int status(final MockHttpServletRequestBuilder request) throws Exception
	{
		return mockMvc.perform(request).andReturn().getResponse().getStatus();
	}

	/** @return the exception the request ended with; in the application the error handling turns it into the error response */
	private Throwable failureOf(final MockHttpServletRequestBuilder request)
	{
		try
		{
			final int status = status(request);
			throw new AssertionError("expected the request to fail, but got status " + status);
		}
		catch (final Exception ex)
		{
			return ex.getCause() != null ? ex.getCause() : ex;
		}
	}

	/** Runs the request; whether the (mocked) endpoint behind the interceptor succeeds does not matter. */
	private void perform(final MockHttpServletRequestBuilder request)
	{
		try
		{
			mockMvc.perform(request);
		}
		catch (final Exception ignored)
		{
		}
	}

	private void givenRecordMayNotBeViewed()
	{
		doThrow(DocumentPermissionException.noAccess(DocumentPermission.WindowAccess))
				.when(documentCollection).assertCanViewRootDocument(any());
	}

	/** The change log is read by the table record of the addressed path. */
	private TableRecordReference givenChangeLogOf(final DocumentPath documentPath, final TableRecordReference recordRef)
	{
		when(documentCollection.getTableRecordReference(documentPath)).thenReturn(recordRef);
		when(documentChangeLogService.getJSONDocumentChangeLog(recordRef, AD_LANGUAGE)).thenReturn(new JSONDocumentChangeLog());
		return recordRef;
	}

	private static ImmutableMap<String, MockHttpServletRequestBuilder> requestsBelow(final String record)
	{
		return ImmutableMap.<String, MockHttpServletRequestBuilder>builder()
				.put("GET changeLog", get(record + "/changeLog"))
				.put("GET row changeLog", get(record + "/AD_Tab-186/2000456/changeLog"))
				.put("POST discardChanges", post(record + "/discardChanges"))
				.put("POST row discardChanges", post(record + "/AD_Tab-186/2000456/discardChanges"))
				.put("GET comments", get(record + "/comments"))
				.put("POST comments", post(record + "/comments").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"x\"}"))
				.put("GET attachments", get(record + "/attachments"))
				.put("GET attachment", get(record + "/attachments/ATT_1"))
				.put("POST attachments/addUrl", post(record + "/attachments/addUrl").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"url\":\"http://x\"}"))
				.build();
	}

	@Test
	void recordMayNotBeViewed_noEndpointBelowTheRecordIsExecuted()
	{
		givenRecordMayNotBeViewed();

		requestsBelow(RECORD).forEach((name, request) -> assertThat(failureOf(request)).as(name).isInstanceOf(DocumentPermissionException.class));

		verify(documentCollection, never()).invalidateRootDocument(any());
		verify(documentCollection, never()).getDocumentReadonly(any());
		verifyNoMoreInteractions(documentChangeLogService, commentsService, documentDescriptorFactory, attachmentEntryService);
	}

	@Test
	void recordDoesNotExist_isNotFound() throws Exception
	{
		// the document cache wraps the exception
		doThrow(new UncheckedExecutionException(new DocumentNotFoundException(RECORD_PATH)))
				.when(documentCollection).assertCanViewRootDocument(RECORD_PATH);

		for (final Map.Entry<String, MockHttpServletRequestBuilder> request : requestsBelow(RECORD).entrySet())
		{
			assertThat(status(request.getValue())).as(request.getKey()).isEqualTo(404);
		}

		verify(documentCollection, never()).invalidateRootDocument(any());
		verifyNoMoreInteractions(documentChangeLogService, commentsService, documentDescriptorFactory, attachmentEntryService);
	}

	@Test
	void notLoggedIn_noEndpointBelowTheRecordIsExecuted() throws Exception
	{
		doThrow(new NotLoggedInException()).when(userSession).assertLoggedIn();

		for (final Map.Entry<String, MockHttpServletRequestBuilder> request : requestsBelow(RECORD).entrySet())
		{
			assertThat(status(request.getValue())).as(request.getKey()).isEqualTo(401);
		}

		verifyNoMoreInteractions(documentCollection, documentChangeLogService, commentsService, documentDescriptorFactory, attachmentEntryService);
	}

	@Test
	void recordMayBeViewed_changeLogIsReturned() throws Exception
	{
		final TableRecordReference recordRef = givenChangeLogOf(RECORD_PATH, TableRecordReference.of("C_Order", 1000123));

		assertThat(status(get(RECORD + "/changeLog"))).isEqualTo(200);

		verify(documentCollection).assertCanViewRootDocument(RECORD_PATH);
		verify(documentChangeLogService).getJSONDocumentChangeLog(recordRef, AD_LANGUAGE);
	}

	@Nested
	class RowChangeLog
	{
		@Test
		void rowMayNotBeViewed_changeLogIsNotRead()
		{
			doThrow(DocumentPermissionException.noAccess(DocumentPermission.View))
					.when(documentCollection).getDocumentReadonly(ROW_PATH);

			assertThat(failureOf(get(ROW + "/changeLog"))).isInstanceOf(DocumentPermissionException.class);

			verify(documentCollection).assertCanViewRootDocument(RECORD_PATH);
			verifyNoMoreInteractions(documentChangeLogService);
		}

		@Test
		void rowDoesNotExist_isNotFound() throws Exception
		{
			doThrow(new DocumentNotFoundException(ROW_PATH))
					.when(documentCollection).getDocumentReadonly(ROW_PATH);

			assertThat(status(get(ROW + "/changeLog"))).isEqualTo(404);

			verifyNoMoreInteractions(documentChangeLogService);
		}

		@Test
		void rowMayBeViewed_changeLogIsReturned() throws Exception
		{
			final TableRecordReference rowRef = givenChangeLogOf(ROW_PATH, TableRecordReference.of("C_OrderLine", 2000456));

			assertThat(status(get(ROW + "/changeLog"))).isEqualTo(200);

			verify(documentCollection).assertCanViewRootDocument(RECORD_PATH);
			verify(documentCollection).getDocumentReadonly(ROW_PATH);
			verify(documentChangeLogService).getJSONDocumentChangeLog(rowRef, AD_LANGUAGE);
		}
	}

	/** The server continues such a request after the answer was computed; the record was checked when the request arrived. */
	@Test
	void asyncAnswer_recordIsCheckedOnce() throws Exception
	{
		final MvcResult started = mockMvc.perform(get(RECORD + "/test-async")).andExpect(request().asyncStarted()).andReturn();
		started.getAsyncResult();
		assertThat(mockMvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString()).isEqualTo("done");

		verify(userSession, times(1)).assertLoggedIn();
		verify(documentCollection, times(1)).assertCanViewRootDocument(RECORD_PATH);
	}

	/** The endpoints below a record have nothing to work on while the record does not exist yet. */
	@Test
	void newRecord_noEndpointBelowTheRecordIsExecuted()
	{
		requestsBelow(WINDOW + "/NEW").forEach((name, request) -> perform(request));

		verify(documentCollection, never()).assertCanViewRootDocument(any());
		verify(documentCollection, never()).invalidateRootDocument(any());
		verify(documentCollection, never()).getDocumentReadonly(any());
		verifyNoMoreInteractions(documentChangeLogService, commentsService, documentDescriptorFactory, attachmentEntryService);
	}

	/** A record that is about to be created cannot be viewed yet; creating it is checked by the endpoint itself. */
	@Test
	void newRecord_viewIsNotChecked()
	{
		perform(patch(WINDOW + "/NEW").contentType(MediaType.APPLICATION_JSON).content("[]"));

		verify(userSession, atLeastOnce()).assertLoggedIn();
		verify(documentCollection, never()).assertCanViewRootDocument(any());
	}

	@Test
	void requestThatAddressesNoRecord_viewIsNotChecked()
	{
		perform(get(WINDOW + "/layout"));
		perform(get(WindowRestController.ENDPOINT + "/health"));

		verify(documentCollection, never()).assertCanViewRootDocument(any());
	}
}
