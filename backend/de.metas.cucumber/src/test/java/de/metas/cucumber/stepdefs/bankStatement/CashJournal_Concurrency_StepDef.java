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
 * Step definitions that save cash journals ("Kassenbuch") from two database transactions at the same moment,
 * to check that the second one is refused (one Kassenbuch per cash box and day) instead of both succeeding.
 *
 * <p>Each transaction holds its insert uncommitted for 2 seconds, so the two overlap; the step waits for both (at most 60 seconds each).
 *
 * <p><b>Gherkin usage example</b>:
 * <pre>{@code
 * Given a new cash bank account cashAcct in EUR exists
 * When two transactions save a new C_BankStatement for bank account cashAcct and statement date 2026-12-04 at the same time
 * Then exactly one of them succeeded and the other was refused with error code CASH_JOURNAL_DUPLICATE_DAY
 * }</pre>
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
	 * The results of both parallel transactions (a and b): each is {@code OK}, or the error code of the exception the transaction failed with.
	 */
	@Value
	private static class Outcome
	{
		@NonNull String a;
		@NonNull String b;
	}

	/**
	 * Saves a new drafted Kassenbuch of the known cash bank account on that day from each of two parallel database transactions, started together,
	 * and remembers how each of them ended ({@code OK} or its error code) for the next step.
	 *
	 * @param bankAccountIdentifier identifier of the cash bank account (see {@code a new cash bank account {word} in {word} exists})
	 * @param statementDate         ISO local date, organisation time zone
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_BP_BankAccount_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * When two transactions save a new C_BankStatement for bank account cashAcct and statement date 2026-12-04 at the same time
	 * }</pre>
	 * @see #assertOneSucceededOneRefused(String)
	 */
	@When("^two transactions save a new C_BankStatement for bank account (\\S+) and statement date (\\S+) at the same time$")
	public void saveTwoStatementsAtTheSameTime(@NonNull final String bankAccountIdentifier, @NonNull final String statementDate)
	{
		final StepDefDataIdentifier identifier = StepDefDataIdentifier.ofString(bankAccountIdentifier);
		final LocalDate day = LocalDate.parse(statementDate);

		outcome = runInTwoParallelTransactions(
				() -> saveNewStatementAndHoldTrx(identifier, day, 10, "concurrent-a"),
				() -> saveNewStatementAndHoldTrx(identifier, day, 14, "concurrent-b"));
	}

	/**
	 * Asserts that, of the two transactions of the previous step, exactly one succeeded and the other one was refused with the given error code.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then exactly one of them succeeded and the other was refused with error code CASH_JOURNAL_DUPLICATE_DAY
	 * }</pre>
	 * @see #saveTwoStatementsAtTheSameTime(String, String)
	 */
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
		Throwable primaryFailure = null;
		try
		{
			final Future<String> futureA = executor.submit(inNewTrx(a, startBarrier));
			final Future<String> futureB = executor.submit(inNewTrx(b, startBarrier));
			return new Outcome(join(futureA), join(futureB));
		}
		catch (final Throwable t)
		{
			primaryFailure = t;
			throw t;
		}
		finally
		{
			executor.shutdownNow();
			final AssertionError terminationFailure = awaitTermination(executor);
			if (terminationFailure != null)
			{
				if (primaryFailure == null)
				{
					throw terminationFailure;
				}
				primaryFailure.addSuppressed(terminationFailure); // keep the original failure (e.g. the join timeout) as the primary one
			}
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

	/** @return the failure if the threads did not terminate in time, else {@code null} */
	@Nullable
	private static AssertionError awaitTermination(@NonNull final ExecutorService executor)
	{
		try
		{
			if (!executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS))
			{
				return new AssertionError("Parallel transaction threads did not terminate within " + TIMEOUT_SECONDS + "s");
			}
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
		return null;
	}
}
