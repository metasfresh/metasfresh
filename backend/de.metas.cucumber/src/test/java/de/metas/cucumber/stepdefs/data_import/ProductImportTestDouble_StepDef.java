package de.metas.cucumber.stepdefs.data_import;

import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.impexp.processing.IImportProcessFactory;
import de.metas.product.impexp.ProductImportProcess;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_I_Product;

import java.util.Map;

/**
 * Steps that make the product import fail on purpose, by registering {@link TestDoubleProductImportProcess} for
 * {@code I_Product}. The registration is undone by the step {@code the product import test double is removed} or, at
 * the latest, at the end of the scenario, so it cannot leak into other scenarios.
 */
@RequiredArgsConstructor
public class ProductImportTestDouble_StepDef
{
	@NonNull private final TestContext restTestContext;
	private final IImportProcessFactory importProcessFactory = Services.get(IImportProcessFactory.class);
	private boolean registered = false;

	private void register()
	{
		TestDoubleProductImportProcess.reset();
		if (!registered)
		{
			importProcessFactory.registerImportProcess(I_I_Product.class, TestDoubleProductImportProcess.class);
			registered = true;
		}
	}

	/**
	 * @cucumber.columns <b>Value</b> — (required) the {@code I_Product.Value} of a row whose import fails; {@code @name@} tokens are replaced by the REST context variable of that name
	 */
	@Given("the product import fails importing the rows with values:")
	public void failImportingRows(@NonNull final DataTable dataTable)
	{
		registerKeepingConfig();
		final ImmutableSet.Builder<String> values = ImmutableSet.builder();
		for (final Map<String, String> row : dataTable.asMaps())
		{
			values.add(restTestContext.resolveVariables(row.get("Value")));
		}
		TestDoubleProductImportProcess.failImportForValues(values.build());
	}

	@Given("the product import fails the whole batch number {int}")
	public void failWholeBatch(final int batchNo)
	{
		registerKeepingConfig();
		TestDoubleProductImportProcess.failWholeBatch(batchNo);
	}

	@Given("the product import fails selecting batch number {int} on every attempt")
	public void failSelectingOnEveryAttempt(final int batchNo)
	{
		registerKeepingConfig();
		TestDoubleProductImportProcess.failBatchSelection(batchNo, Integer.MAX_VALUE);
	}

	@Given("the product import fails selecting batch number {int} once")
	public void failSelectingOnce(final int batchNo)
	{
		registerKeepingConfig();
		TestDoubleProductImportProcess.failBatchSelection(batchNo, 1);
	}

	@Given("the product import fails flagging in batch number {int} once")
	public void failFlaggingOnce(final int batchNo)
	{
		registerKeepingConfig();
		TestDoubleProductImportProcess.failFlagging(batchNo, 1);
	}

	@Given("the product import fails flagging in batch number {int} twice")
	public void failFlaggingTwice(final int batchNo)
	{
		registerKeepingConfig();
		TestDoubleProductImportProcess.failFlagging(batchNo, 2);
	}

	@Given("the product import test double is removed")
	public void removeTestDouble()
	{
		restoreRegistration();
	}

	@After
	public void restoreRegistrationAfterScenario()
	{
		restoreRegistration();
	}

	/** Registers the test double on the first call of a scenario; later calls keep the failures and actions configured so far. */
	void registerKeepingConfig()
	{
		if (!registered)
		{
			register();
		}
	}

	private void restoreRegistration()
	{
		if (registered)
		{
			importProcessFactory.registerImportProcess(I_I_Product.class, ProductImportProcess.class);
			registered = false;
		}
		TestDoubleProductImportProcess.reset();
	}
}
