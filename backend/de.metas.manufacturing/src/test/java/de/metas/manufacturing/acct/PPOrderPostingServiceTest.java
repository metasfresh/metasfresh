/*
 * #%L
 * de.metas.manufacturing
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

package de.metas.manufacturing.acct;

import de.metas.acct.api.DocumentPostRequest;
import de.metas.acct.api.IPostingService;
import de.metas.acct.posting.log.DocumentPostingLogService;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A posting that fails or does not finish in time leaves one posting error record on the document: the closes that tolerate
 * the error would otherwise skip the cost difference distribution with no record on the document.
 */
public class PPOrderPostingServiceTest
{
	private IPostingService postingService;
	private DocumentPostingLogService documentPostingLogService;
	private PPOrderPostingService service;
	private I_PP_Order ppOrder;

	@BeforeEach
	public void beforeEach()
	{
		AdempiereTestHelper.get().init();

		postingService = Mockito.mock(IPostingService.class);
		documentPostingLogService = Mockito.mock(DocumentPostingLogService.class);
		service = new PPOrderPostingService(postingService, duration -> {}, documentPostingLogService);

		ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		InterfaceWrapperHelper.saveRecord(ppOrder);
	}

	@Nested
	class StillBeingPosted
	{
		@Test
		public void beforeThePostAttempt_logsOnePostingError()
		{
			setProcessing();

			assertTimesOutAndLogsOnce();
			Mockito.verifyNoInteractions(postingService);
		}

		@Test
		public void afterTheAccountingServiceLockedItFirst_logsOnePostingError()
		{
			Mockito.doAnswer(invocation -> {
						setProcessing();
						throw new AdempiereException("Already locked");
					})
					.when(postingService).postNowAndThrow(Mockito.any());

			assertTimesOutAndLogsOnce();
		}
	}

	@Test
	public void postingError_logsOnePostingError()
	{
		final AdempiereException postingError = new AdempiereException("posting failed");
		Mockito.doThrow(postingError).when(postingService).postNowAndThrow(Mockito.any());

		assertThatThrownBy(() -> service.postOrderAndCostCollectorsIfNotPosted(ppOrderId())).isSameAs(postingError);

		Mockito.verify(documentPostingLogService).logPostingError(Mockito.any(), Mockito.same(postingError));
	}

	private void assertTimesOutAndLogsOnce()
	{
		final ArgumentCaptor<DocumentPostRequest> request = ArgumentCaptor.forClass(DocumentPostRequest.class);
		final ArgumentCaptor<AdempiereException> exception = ArgumentCaptor.forClass(AdempiereException.class);

		assertThatThrownBy(() -> service.postOrderAndCostCollectorsIfNotPosted(ppOrderId()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("is still being posted");

		Mockito.verify(documentPostingLogService).logPostingError(request.capture(), exception.capture());
		assertThat(request.getValue().getRecord()).isEqualTo(TableRecordReference.of(ppOrder));
		assertThat(exception.getValue()).hasMessageContaining("is still being posted");
	}

	private PPOrderId ppOrderId()
	{
		return PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
	}

	private void setProcessing()
	{
		ppOrder.setProcessing(true);
		InterfaceWrapperHelper.saveRecord(ppOrder);
	}
}
