/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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

package de.metas.cucumber.stepdefs.hu;

import de.metas.cucumber.stepdefs.api.REST_API_StepDef;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.UpdateHUQtyRequest;
import de.metas.handlingunits.impl.HUQtyService;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.SpringContextHolder;
import org.compiere.util.DB;

import javax.annotation.Nullable;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Step that runs a REST request and a count of the same HU at the same moment, with an order that does not depend on timing.
 */
@RequiredArgsConstructor
public class HU_ConcurrentCountAndRequest_StepDef
{
	private static final long LOCK_WAIT_SECONDS = 60;
	private static final long COMPLETION_WAIT_SECONDS = 2 * LOCK_WAIT_SECONDS;

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final HUQtyService huQtyService = SpringContextHolder.instance.getBean(HUQtyService.class);

	@NonNull private final M_HU_StepDefData huTable;
	@NonNull private final REST_API_StepDef restApiStepDef;

	/**
	 * Counts the HU by calling {@link HUQtyService#updateQty(UpdateHUQtyRequest)}, the service behind {@code POST /api/v2/material/handlingunits/qty},
	 * directly, not through the endpoint: the count has to be held between its HU lock and its qty change, which a REST call cannot be.
	 * The count locks the HU first; the request from context is sent; once a database transaction waits for the count's lock, the count books its qty and commits.
	 * Without a lock taken by the request before it changes the HU's storage, the request holds the storage row the count then needs: a database deadlock.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_HU_StepDefData; a request payload in the context
	 * @cucumber.example
	 * <pre>
	 * When a 'POST' request with the payload from context to the metasfresh REST-API 'api/v2/manufacturing/event' runs concurrently with a count of M_HU 'compHU' to 90 'PCE': the count locks the HU first and books its qty once the request waits for that lock, and the request fulfills with '200' status code
	 * </pre>
	 * @see HUQtyService#updateQty(UpdateHUQtyRequest)
	 */
	@When("a {string} request with the payload from context to the metasfresh REST-API {string} runs concurrently with a count of M_HU {string} to {bigdecimal} {string}: the count locks the HU first and books its qty once the request waits for that lock, and the request fulfills with {string} status code")
	public void requestRunsConcurrentlyWithCount(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String huIdentifier,
			@NonNull final BigDecimal countedQty,
			@NonNull final String uomCode,
			@NonNull final String statusCode) throws Exception
	{
		final HuId huId = huTable.getId(huIdentifier);
		final UpdateHUQtyRequest countRequest = UpdateHUQtyRequest.builder()
				.huId(huId)
				.qty(Quantity.of(countedQty, uomDAO.getByX12DE355(X12DE355.ofCode(uomCode))))
				.build();

		final CountDownLatch huLockedByCount = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try
		{
			final Future<?> count = executor.submit(() -> countHUOnceAnotherTransactionWaitsForIt(huId, countRequest, huLockedByCount));
			awaitHULockedByCount(huLockedByCount, count);

			final Future<?> request = executor.submit(() -> sendRequestWithPayloadFromContext(verb, endpointPath, statusCode));

			final Throwable countFailure = getFailure(count);
			final Throwable requestFailure = getFailure(request);
			if (countFailure != null || requestFailure != null)
			{
				fail("Count of M_HU_ID=" + huId.getRepoId() + " and request " + verb + " " + endpointPath + " did not both complete."
						+ " Count: " + (countFailure == null ? "completed" : countFailure.toString())
						+ " | Request: " + (requestFailure == null ? "completed" : requestFailure.toString()));
			}
		}
		finally
		{
			executor.shutdownNow();
			executor.awaitTermination(LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
		}
	}

	private void countHUOnceAnotherTransactionWaitsForIt(
			@NonNull final HuId huId,
			@NonNull final UpdateHUQtyRequest countRequest,
			@NonNull final CountDownLatch huLockedByCount)
	{
		// New transaction: the count has to hold the HU lock while the request waits for it in its own transaction, and to commit on its own so that the request can continue.
		// It cannot be removed as long as the step runs two competing transactions.
		trxManager.runInNewTrx(trxName -> lockHUAndCountOnceAnotherTransactionWaits(trxName, huId, countRequest, huLockedByCount));
	}

	private void lockHUAndCountOnceAnotherTransactionWaits(
			@NonNull final String trxName,
			@NonNull final HuId huId,
			@NonNull final UpdateHUQtyRequest countRequest,
			@NonNull final CountDownLatch huLockedByCount)
	{
		handlingUnitsBL.lockTopLevelHU(huId);
		final int countBackendPid = DB.getSQLValueEx(trxName, "SELECT pg_backend_pid()");
		huLockedByCount.countDown();

		awaitDatabaseTransactionWaitingFor(countBackendPid);

		huQtyService.updateQty(countRequest);
	}

	private void sendRequestWithPayloadFromContext(@NonNull final String verb, @NonNull final String endpointPath, @NonNull final String statusCode)
	{
		try
		{
			restApiStepDef.metasfresh_rest_api_endpoint_api_external_ref_receives_get_request_with_the_payload_from_context(endpointPath, verb, statusCode);
		}
		catch (final IOException e)
		{
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns once the count holds the HU lock; fails with the count's own error when the count ended before that.
	 */
	private static void awaitHULockedByCount(@NonNull final CountDownLatch huLockedByCount, @NonNull final Future<?> count) throws InterruptedException
	{
		final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LOCK_WAIT_SECONDS);
		while (!huLockedByCount.await(100, TimeUnit.MILLISECONDS))
		{
			if (count.isDone())
			{
				fail("The count ended before it locked the HU: " + getFailure(count));
			}
			assertThat(System.nanoTime() < deadline).as("the count has locked the HU within %ss", LOCK_WAIT_SECONDS).isTrue();
		}
	}

	/**
	 * Returns once another database transaction waits for a lock held by the transaction with the given backend pid.
	 */
	private static void awaitDatabaseTransactionWaitingFor(final int blockingBackendPid)
	{
		final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LOCK_WAIT_SECONDS);
		while (System.nanoTime() < deadline)
		{
			final int waiting = DB.getSQLValueEx(
					ITrx.TRXNAME_None,
					"SELECT count(*) FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))",
					blockingBackendPid);
			if (waiting > 0)
			{
				return;
			}
			try
			{
				Thread.sleep(50);
			}
			catch (final InterruptedException e)
			{
				Thread.currentThread().interrupt();
				throw new RuntimeException(e);
			}
		}
		throw new IllegalStateException("No transaction waited for the lock held by backend pid " + blockingBackendPid + " within " + LOCK_WAIT_SECONDS + "s");
	}

	@Nullable
	private static Throwable getFailure(@NonNull final Future<?> future) throws InterruptedException
	{
		try
		{
			future.get(COMPLETION_WAIT_SECONDS, TimeUnit.SECONDS);
			return null;
		}
		catch (final ExecutionException e)
		{
			return e.getCause();
		}
		catch (final TimeoutException e)
		{
			return e;
		}
	}
}
