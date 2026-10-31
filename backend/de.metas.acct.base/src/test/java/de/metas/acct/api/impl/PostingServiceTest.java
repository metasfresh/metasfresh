package de.metas.acct.api.impl;

import com.google.common.collect.ImmutableList;
import de.metas.acct.api.DocumentPostRequest;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.acct.doc.AcctDocRegistry;
import de.metas.acct.posting.DocumentPostingUserNotificationService;
import de.metas.acct.posting.log.DocumentPostingLogService;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Invoice;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class PostingServiceTest
{
	private static final ClientId CLIENT_ID = ClientId.ofRepoId(1000000);
	private static final UserId NOTIFY_USER_ID = UserId.ofRepoId(1234);

	private AcctDocRegistry acctDocRegistry;
	private DocumentPostingLogService documentPostingLogService;
	private DocumentPostingUserNotificationService userNotificationService;

	private PostingService postingService;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final IAcctSchemaDAO acctSchemaDAO = mock(IAcctSchemaDAO.class);
		when(acctSchemaDAO.getAllByClient(any())).thenReturn(ImmutableList.of());
		Services.registerService(IAcctSchemaDAO.class, acctSchemaDAO);

		acctDocRegistry = mock(AcctDocRegistry.class);
		documentPostingLogService = mock(DocumentPostingLogService.class);
		userNotificationService = mock(DocumentPostingUserNotificationService.class);

		SpringContextHolder.registerJUnitBean(AcctDocRegistry.class, acctDocRegistry);
		SpringContextHolder.registerJUnitBean(DocumentPostingLogService.class, documentPostingLogService);
		SpringContextHolder.registerJUnitBean(DocumentPostingUserNotificationService.class, userNotificationService);

		postingService = new PostingService();
	}

	private TableRecordReference createInvoiceReference()
	{
		final I_C_Invoice invoice = InterfaceWrapperHelper.newInstance(I_C_Invoice.class);
		InterfaceWrapperHelper.save(invoice);
		return TableRecordReference.of(invoice);
	}

	@Nested
	@DisplayName("postNowAndThrow: synchronous posting that surfaces the error to the caller")
	class PostNowAndThrow
	{
		@Test
		void postsUnderTheClientsOwnContext_andRestoresTheCallersContext()
		{
			final TableRecordReference documentRef = createInvoiceReference();
			final List<ClientId> clientsSeenWhilePosting = new ArrayList<>();
			final AdempiereException postingError = new AdempiereException("stop here: Doc.post is final, so the success path cannot be stubbed");
			when(acctDocRegistry.get(any(), eq(documentRef))).thenAnswer(invocation -> {
				clientsSeenWhilePosting.add(Env.getClientId());
				throw postingError;
			});
			final ClientId callersClientId = ClientId.ofRepoId(4711);
			Env.setClientId(Env.getCtx(), callersClientId);

			assertThatThrownBy(() -> postingService.postNowAndThrow(DocumentPostRequest.builder().record(documentRef).clientId(CLIENT_ID).build()))
					.isSameAs(postingError);

			assertThat(clientsSeenWhilePosting).containsExactly(CLIENT_ID);
			assertThat(Env.getClientId()).isEqualTo(callersClientId);
		}

		@Test
		void postingError_isThrown_notLoggedNorNotified()
		{
			final TableRecordReference documentRef = createInvoiceReference();
			final AdempiereException postingError = new AdempiereException("account determination failed");
			when(acctDocRegistry.get(any(), eq(documentRef))).thenThrow(postingError);

			assertThatThrownBy(() -> postingService.postNowAndThrow(DocumentPostRequest.builder()
					.record(documentRef)
					.clientId(CLIENT_ID)
					.onErrorNotifyUserId(NOTIFY_USER_ID)
					.build()))
					.isSameAs(postingError);

			verify(documentPostingLogService, never()).logPostingOK(any());
			verify(documentPostingLogService, never()).logPostingError(any(), any());
			verify(userNotificationService, never()).notifyPostingError(any(UserId.class), any(), any(Exception.class));
		}
	}
}
