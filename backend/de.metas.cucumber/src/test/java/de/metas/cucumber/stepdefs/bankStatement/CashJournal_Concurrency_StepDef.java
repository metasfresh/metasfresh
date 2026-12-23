/*
 * #%L
 * de.metas.cucumber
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

package de.metas.cucumber.stepdefs.bankStatement;

import com.google.common.collect.ImmutableList;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.util.Services;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BankStatement;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions that save cash journals ("Kassenbuch") from two database transactions at the same moment.
 */
@RequiredArgsConstructor
public class CashJournal_Concurrency_StepDef
{
	private static final long TIMEOUT_SECONDS = 60;
	private static final String OK = "OK";

	@NonNull private final CashJournal_StepDef cashJournalStepDef;

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@Nullable private Outcome outcome;

	/**
	 * Result of one of the two parallel transactions: {@code OK}, or the error code of the exception it failed with.
	 */
	@Value
	private static class Outcome
	{
		@NonNull String a;
		@NonNull String b;
	}

	@When("^two transactions save a new C_BankStatement for bank account (\\S+) and statement date (\\S+) at the same time$")
	public void saveTwoStatementsAtTheSameTime(@NonNull final String bankAccountIdentifier, @NonNull final String statementDate)
	{
		final StepDefDataIdentifier identifier = StepDefDataIdentifier.ofString(bankAccountIdentifier);
		final LocalDate day = LocalDate.parse(statementDate);

		outcome = runInTwoParallelTransactions(
				() -> saveNewStatementAndHoldTrx(identifier, day, 10, "concurrent-a"),
				() -> saveNewStatementAndHoldTrx(identifier, day, 14, "concurrent-b"));
	}

	@And("^exactly one of them succeeded and the other was refused with error code (\\S+)$")
	public void assertOneSucceededOneRefused(@NonNull final String errorCode)
	{
		assertThat(outcome).as("outcome of the two transactions").isNotNull();
		assertThat(ImmutableList.of(outcome.getA(), outcome.getB()))
				.as("outcomes of the two transactions (a=%s, b=%s)", outcome.getA(), outcome.getB())
				.containsExactlyInAnyOrder(OK, errorCode);
	}

	private void saveNewStatementAndHoldTrx(@NonNull final StepDefDataIdentifier bankAccountIdentifier, @NonNull final LocalDate day, final int hour, @NonNull final String name)
	{
		final I_C_BankStatement record = cashJournalStepDef.newUnsavedStatement(bankAccountIdentifier, day.atTime(hour, 0), name);
		InterfaceWrapperHelper.save(record);

		// Holds the transaction open (uncommitted) after the insert, so that the race is deterministic.
		// A barrier after save() would block the second transaction on the lock under test (it would never reach the barrier).
		try
		{
			Thread.sleep(2000);
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new AdempiereException("Interrupted while holding the transaction", e);
		}
	}

	/**
	 * Runs {@code a} and {@code b}, each in its own new transaction, started together (barrier), and waits for both (at most {@value #TIMEOUT_SECONDS}s).
	 * A transaction that fails with an {@link AdempiereException} gets its error code as outcome; any other failure fails the step.
	 */
	private Outcome runInTwoParallelTransactions(@NonNull final Runnable a, @NonNull final Runnable b)
	{
		final CyclicBarrier startBarrier = new CyclicBarrier(2);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try
		{
			final Future<String> futureA = executor.submit(inNewTrx(a, startBarrier));
			final Future<String> futureB = executor.submit(inNewTrx(b, startBarrier));
			return new Outcome(join(futureA), join(futureB));
		}
		finally
		{
			executor.shutdownNow();
			awaitTermination(executor);
		}
	}

	private Callable<String> inNewTrx(@NonNull final Runnable runnable, @NonNull final CyclicBarrier startBarrier)
	{
		return () -> {
			startBarrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
			try
			{
				trxManager.runInNewTrx(runnable);
				return OK;
			}
			catch (final AdempiereException e)
			{
				final String errorCode = e.getErrorCode();
				if (errorCode == null)
				{
					throw e; // not a refusal: surface it as a failure of the step
				}
				return errorCode;
			}
		};
	}

	private static String join(@NonNull final Future<String> future)
	{
		try
		{
			return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
		}
		catch (final ExecutionException e)
		{
			throw new AssertionError("A parallel transaction failed unexpectedly: " + e.getCause(), e.getCause());
		}
		catch (final TimeoutException e)
		{
			throw new AssertionError("A parallel transaction did not finish within " + TIMEOUT_SECONDS + "s", e);
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new AdempiereException("Interrupted while waiting for a parallel transaction", e);
		}
	}

	private static void awaitTermination(@NonNull final ExecutorService executor)
	{
		try
		{
			if (!executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS))
			{
				throw new AssertionError("Parallel transaction threads did not terminate within " + TIMEOUT_SECONDS + "s");
			}
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
	}
}
